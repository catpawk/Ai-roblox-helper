package com.example.ai

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import kotlin.math.abs
import kotlin.math.sin

object CoPilotOrbControlBus {
    private val _isSystemOverlayShowing = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isSystemOverlayShowing: kotlinx.coroutines.flow.StateFlow<Boolean> = _isSystemOverlayShowing

    private val _closeRequests = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val closeRequests: kotlinx.coroutines.flow.SharedFlow<Unit> = _closeRequests

    internal fun setOverlayShowing(showing: Boolean) {
        _isSystemOverlayShowing.value = showing
    }

    fun requestCloseAi() {
        _closeRequests.tryEmit(Unit)
    }
}

/**
 * Manages a lightweight WindowManager floating glowing orb over other apps (when user grants
 * "Display over other apps" in Android Settings). Uses FLAG_NOT_FOCUSABLE so touches outside
 * the orb pass directly to Roblox or the active game, and tapping the orb closes Co-Pilot AI.
 */
object CoPilotOrbOverlayManager {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var orbView: CoPilotFloatingOrbView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun canDrawOverlay(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showOrUpdate(
        context: Context,
        sizeDp: Float,
        alpha: Float,
        onTapCloseAi: () -> Unit = { CoPilotOrbControlBus.requestCloseAi() }
    ) {
        val appContext = context.applicationContext
        if (!canDrawOverlay(appContext)) {
            hide(appContext)
            return
        }

        mainHandler.post {
            val wm = (windowManager ?: appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                .also { windowManager = it }
            val density = appContext.resources.displayMetrics.density
            // Add extra padding around the orb for soft outer glow aura
            val viewSizePx = ((sizeDp + 18f) * density).toInt().coerceAtLeast(96)

            val existingView = orbView
            val existingParams = layoutParams
            if (existingView != null && existingParams != null) {
                existingView.updateStyle(sizeDp = sizeDp, orbAlpha = alpha)
                existingParams.width = viewSizePx
                existingParams.height = viewSizePx
                runCatching { wm.updateViewLayout(existingView, existingParams) }
                CoPilotOrbControlBus.setOverlayShowing(true)
                return@post
            }

            val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                viewSizePx,
                viewSizePx,
                overlayType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (24f * density).toInt()
                y = (220f * density).toInt()
            }

            val view = CoPilotFloatingOrbView(appContext).apply {
                updateStyle(sizeDp = sizeDp, orbAlpha = alpha)
                contentDescription = "GemAI Co-Pilot glowing orb. Tap to close AI or drag to move."
            }

            val touchSlop = ViewConfiguration.get(appContext).scaledTouchSlop
            var startX = 0
            var startY = 0
            var startRawX = 0f
            var startRawY = 0f
            var moved = false

            view.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = params.x
                        startY = params.y
                        startRawX = event.rawX
                        startRawY = event.rawY
                        moved = false
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (event.rawX - startRawX).toInt()
                        val dy = (event.rawY - startRawY).toInt()
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                            moved = true
                        }
                        if (moved) {
                            params.x = startX + dx
                            params.y = startY + dy
                            runCatching { wm.updateViewLayout(view, params) }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved) {
                            onTapCloseAi()
                        }
                        true
                    }
                    else -> false
                }
            }

            runCatching {
                wm.addView(view, params)
                orbView = view
                layoutParams = params
                CoPilotOrbControlBus.setOverlayShowing(true)
            }
        }
    }

    fun hide(context: Context? = null) {
        mainHandler.post {
            val view = orbView
            val wm = windowManager ?: context?.applicationContext
                ?.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            if (view != null && wm != null) {
                runCatching { wm.removeViewImmediate(view) }
            }
            view?.stopAnimation()
            orbView = null
            layoutParams = null
            CoPilotOrbControlBus.setOverlayShowing(false)
        }
    }
}

private class CoPilotFloatingOrbView(context: Context) : View(context) {

    private val orbColors = intArrayOf(
        Color.parseColor("#38BDF8"), // Sky Cyan
        Color.parseColor("#4285F4"), // Royal Blue
        Color.parseColor("#8B5CF6"), // Violet
        Color.parseColor("#EC4899"), // Magenta Glow
        Color.parseColor("#38BDF8")  // Seamless loop
    )

    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val closeGlyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val shaderMatrix = Matrix()
    private var sweepShader: SweepGradient? = null
    private var sweepRadius = 0f

    private var angleDeg = 0f
    private var targetOrbDp = 58f
    private var targetAlpha = 0.85f

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angleDeg = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        animator.start()
    }

    fun updateStyle(sizeDp: Float, orbAlpha: Float) {
        targetOrbDp = sizeDp
        targetAlpha = orbAlpha.coerceIn(0.15f, 1f)
        alpha = targetAlpha
        invalidate()
    }

    fun stopAnimation() {
        animator.cancel()
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val density = resources.displayMetrics.density
        val orbRadius = ((targetOrbDp * density) / 2f).coerceAtMost(minOf(cx, cy) * 0.82f)
        val pulse = 1f + 0.06f * sin(Math.toRadians((angleDeg * 2f).toDouble())).toFloat()
        val auraRadius = (orbRadius * 1.24f * pulse).coerceAtMost(minOf(cx, cy))

        // 1. Soft multi-color outer glow aura
        auraPaint.shader = RadialGradient(
            cx,
            cy,
            auraRadius.coerceAtLeast(4f),
            intArrayOf(
                Color.argb(180, 66, 133, 244),
                Color.argb(115, 139, 92, 246),
                Color.TRANSPARENT
            ),
            floatArrayOf(0.45f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, auraRadius, auraPaint)

        // 2. Rotating vibrant fluid color orb
        if (sweepShader == null || abs(sweepRadius - orbRadius) > 1f) {
            sweepRadius = orbRadius
            sweepShader = SweepGradient(cx, cy, orbColors, null)
        }
        shaderMatrix.setRotate(angleDeg, cx, cy)
        sweepShader?.setLocalMatrix(shaderMatrix)
        ringPaint.shader = sweepShader
        canvas.drawCircle(cx, cy, orbRadius, ringPaint)

        // 3. Translucent luminous inner core so colors glow smoothly from center outward
        corePaint.shader = RadialGradient(
            cx - orbRadius * 0.18f,
            cy - orbRadius * 0.18f,
            orbRadius.coerceAtLeast(4f),
            intArrayOf(
                Color.argb(235, 255, 255, 255),
                Color.argb(150, 96, 165, 250),
                Color.argb(30, 139, 92, 246)
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(cx, cy, orbRadius * 0.78f, corePaint)

        // 4. Crisp subtle 'X' tap-to-close indicator at center
        val crossHalf = orbRadius * 0.24f
        closeGlyphPaint.strokeWidth = (orbRadius * 0.11f).coerceAtLeast(2.2f)
        canvas.drawLine(cx - crossHalf, cy - crossHalf, cx + crossHalf, cy + crossHalf, closeGlyphPaint)
        canvas.drawLine(cx - crossHalf, cy + crossHalf, cx + crossHalf, cy - crossHalf, closeGlyphPaint)
    }
}
