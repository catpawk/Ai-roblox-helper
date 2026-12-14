package com.example.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

private const val VISION_TAG = "GameScreenWatcher"
private const val CHANNEL_ID = "gemai_copilot_vision"
private const val NOTIFICATION_ID = 4401

sealed interface ScreenWatcherEvent {
    data class FrameCaptured(val bitmap: Bitmap, val timestampMs: Long) : ScreenWatcherEvent
    data class SessionStopped(val reason: String) : ScreenWatcherEvent
    data class Error(val message: String) : ScreenWatcherEvent
}

object GameVisionSessionBus {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _events = MutableSharedFlow<ScreenWatcherEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ScreenWatcherEvent> = _events.asSharedFlow()

    internal fun setRunning(running: Boolean) {
        _isRunning.value = running
    }

    internal fun emit(event: ScreenWatcherEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Google Play-compliant Foreground Service (foregroundServiceType="mediaProjection")
 * that samples low-resolution snapshots of the user's selected game window or display
 * while Co-Pilot mode is active, triggering live tactical callouts without overlays.
 */
class GameScreenWatcherService : Service() {

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var lastSampleTimestampMs = 0L
    private var captureWidth = 360
    private var captureHeight = 640
    private var captureDensityDpi = 160

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(VISION_TAG, "MediaProjection stopped by system or user status chip")
            stopWatchingInternal("Screen watch stopped.")
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                val scale = minOf(1f, 360f / maxOf(width, height).toFloat())
                val targetW = (width * scale).toInt().coerceAtLeast(120)
                val targetH = (height * scale).toInt().coerceAtLeast(120)
                if (targetW != captureWidth || targetH != captureHeight) {
                    captureWidth = targetW
                    captureHeight = targetH
                    mainHandler.post { recreateVirtualDisplaySurface() }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopWatchingInternal("Co-Pilot screen watch stopped.")
                return START_NOT_STICKY
            }
            ACTION_UPDATE_CALLOUT -> {
                val callout = intent.getStringExtra(EXTRA_CALLOUT_TEXT).orEmpty()
                if (callout.isNotBlank() && GameVisionSessionBus.isRunning.value) {
                    val mgr = getSystemService(NotificationManager::class.java)
                    mgr?.notify(NOTIFICATION_ID, buildNotification(callout))
                }
                return START_NOT_STICKY
            }
            ACTION_START -> {
                createNotificationChannel()
                val notification = buildNotification("Watching your game for live Co-Pilot callouts…")
                // Android 14+ requires startForeground with MEDIA_PROJECTION type BEFORE getMediaProjection
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Int.MIN_VALUE)
                @Suppress("DEPRECATION")
                val dataIntent: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode == Int.MIN_VALUE || dataIntent == null) {
                    GameVisionSessionBus.emit(ScreenWatcherEvent.Error("Screen capture permission was not granted."))
                    stopSelf()
                    return START_NOT_STICKY
                }

                startProjection(resultCode, dataIntent)
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startProjection(resultCode: Int, dataIntent: Intent) {
        releaseCaptureResources()

        val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val projection = try {
            projectionManager.getMediaProjection(resultCode, dataIntent)
        } catch (e: Exception) {
            Log.e(VISION_TAG, "getMediaProjection failed", e)
            GameVisionSessionBus.emit(
                ScreenWatcherEvent.Error(e.localizedMessage ?: "Failed to start MediaProjection.")
            )
            stopSelf()
            return
        }

        if (projection == null) {
            GameVisionSessionBus.emit(ScreenWatcherEvent.Error("MediaProjection returned null."))
            stopSelf()
            return
        }

        val metrics = computeScaledDisplaySize()
        captureWidth = metrics.first
        captureHeight = metrics.second
        captureDensityDpi = metrics.third

        captureThread = HandlerThread("GemAiVisionCapture").apply { start() }
        captureHandler = Handler(captureThread!!.looper)

        mediaProjection = projection
        projection.registerCallback(projectionCallback, mainHandler)

        recreateVirtualDisplaySurface()
        GameVisionSessionBus.setRunning(true)
    }

    private fun recreateVirtualDisplaySurface() {
        val projection = mediaProjection ?: return
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null

        val reader = ImageReader.newInstance(captureWidth, captureHeight, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ ir ->
            val now = System.currentTimeMillis()
            val image = try {
                ir.acquireLatestImage()
            } catch (_: Exception) {
                null
            } ?: return@setOnImageAvailableListener

            try {
                // Sample once every 1.6s to protect 4 GB phone RAM & CPU budget while staying responsive
                if (now - lastSampleTimestampMs < 1_600L) return@setOnImageAvailableListener
                lastSampleTimestampMs = now

                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * image.width
                val bitmapWidth = image.width + rowPadding / pixelStride
                val fullBitmap = Bitmap.createBitmap(bitmapWidth, image.height, Bitmap.Config.ARGB_8888)
                fullBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (bitmapWidth != image.width) {
                    Bitmap.createBitmap(fullBitmap, 0, 0, image.width, image.height).also {
                        fullBitmap.recycle()
                    }
                } else {
                    fullBitmap
                }
                GameVisionSessionBus.emit(ScreenWatcherEvent.FrameCaptured(cropped, now))
            } catch (e: Exception) {
                Log.w(VISION_TAG, "Frame read warning: ${e.message}")
            } finally {
                image.close()
            }
        }, captureHandler)
        imageReader = reader

        virtualDisplay = projection.createVirtualDisplay(
            "GemAiCoPilotDisplay",
            captureWidth,
            captureHeight,
            captureDensityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            captureHandler
        )
    }

    private fun computeScaledDisplaySize(): Triple<Int, Int, Int> {
        val densityDpi = resources.displayMetrics.densityDpi
        val (rawW, rawH) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val wm = getSystemService(WindowManager::class.java)
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(320) to bounds.height().coerceAtLeast(320)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(320)
        }
        val scale = minOf(1f, 360f / maxOf(rawW, rawH).toFloat())
        val w = (rawW * scale).toInt().coerceAtLeast(160)
        val h = (rawH * scale).toInt().coerceAtLeast(160)
        return Triple(w, h, densityDpi)
    }

    private fun stopWatchingInternal(reason: String) {
        releaseCaptureResources()
        GameVisionSessionBus.setRunning(false)
        GameVisionSessionBus.emit(ScreenWatcherEvent.SessionStopped(reason))
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseCaptureResources() {
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { captureThread?.quitSafely() }
        captureThread = null
        captureHandler = null
    }

    override fun onDestroy() {
        releaseCaptureResources()
        GameVisionSessionBus.setRunning(false)
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            val existing = mgr.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "GemAI Game Co-Pilot Vision",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows live tactical callout status while GemAI watches your game."
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(latestCallout: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            stopServiceIntent(this),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("GemAI Co-Pilot Watching Game")
            .setContentText(latestCallout)
            .setStyle(NotificationCompat.BigTextStyle().bigText(latestCallout))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val ACTION_START = "com.example.ai.action.START_WATCH"
        private const val ACTION_STOP = "com.example.ai.action.STOP_WATCH"
        private const val ACTION_UPDATE_CALLOUT = "com.example.ai.action.UPDATE_CALLOUT"
        private const val EXTRA_RESULT_CODE = "extra_result_code"
        private const val EXTRA_RESULT_DATA = "extra_result_data"
        private const val EXTRA_CALLOUT_TEXT = "extra_callout_text"

        fun startServiceIntent(context: Context, resultCode: Int, data: Intent): Intent {
            return Intent(context, GameScreenWatcherService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
        }

        fun stopServiceIntent(context: Context): Intent {
            return Intent(context, GameScreenWatcherService::class.java).apply {
                action = ACTION_STOP
            }
        }

        fun updateCalloutNotification(context: Context, calloutText: String) {
            val intent = Intent(context, GameScreenWatcherService::class.java).apply {
                action = ACTION_UPDATE_CALLOUT
                putExtra(EXTRA_CALLOUT_TEXT, calloutText)
            }
            runCatching { context.startService(intent) }
        }
    }
}
