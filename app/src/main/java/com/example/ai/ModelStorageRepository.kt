package com.example.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.telemetry.DeviceResourceSnapshot
import com.example.data.telemetry.ResourceBudgetRules
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

class ModelStorageRepository(private val context: Context) {

    private val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _downloadState = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    @Volatile
    private var activeCall: okhttp3.Call? = null

    fun listInstalledModels(snapshot: DeviceResourceSnapshot): List<InstalledModelFile> {
        val discovered = mutableListOf<InstalledModelFile>()

        // Check both filesDir/models/ (in-app downloads & imports) and filesDir/ (adb push path)
        val dirsToScan = listOf(
            modelsDir to "In-App Storage",
            context.filesDir to "App Files Root"
        )

        val seenPaths = mutableSetOf<String>()
        for ((dir, source) in dirsToScan) {
            dir.listFiles { file ->
                file.isFile && file.name.endsWith(".litertlm", ignoreCase = true) && file.length() > 0L
            }?.forEach { file ->
                if (seenPaths.add(file.absolutePath)) {
                    discovered += InstalledModelFile(
                        fileName = file.name,
                        displayName = ModelCatalog.friendlyNameForFile(file.name),
                        absolutePath = file.absolutePath,
                        sizeBytes = file.length(),
                        lastModifiedMs = file.lastModified(),
                        compatibility = ResourceBudgetRules.assessModelCompatibility(
                            modelSizeBytes = file.length(),
                            totalRamBytes = snapshot.totalRamBytes,
                            storageBudgetBytes = snapshot.storageBudgetBytes
                        ),
                        sourceLabel = source
                    )
                }
            }
        }

        return discovered.sortedByDescending { it.lastModifiedMs }
    }

    fun isUnmeteredWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    fun hasNetworkConnection(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun downloadModel(
        url: String,
        fileName: String,
        displayName: String,
        expectedBytes: Long,
        snapshot: DeviceResourceSnapshot,
        enforceBudgetGuard: Boolean
    ): Result<InstalledModelFile> = withContext(Dispatchers.IO) {
        val sanitizedName = sanitizeModelFileName(fileName)
        if (!hasNetworkConnection()) {
            val msg = "No internet connection detected. Connect to Wi-Fi or import a local .litertlm file."
            _downloadState.value = DownloadState.Failed(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        if (enforceBudgetGuard && expectedBytes > 0L) {
            val canFit = ResourceBudgetRules.canFitInBudget(
                additionalBytes = expectedBytes,
                currentAppStorageBytes = snapshot.totalAppStorageBytes,
                budgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
            if (!canFit) {
                val msg = "Download (${ResourceBudgetRules.formatBytes(expectedBytes)}) exceeds your ${ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)} storage cap or free phone space. Delete unused models or adjust the cap in Resources."
                _downloadState.value = DownloadState.Failed(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }
        }

        val targetFile = File(modelsDir, sanitizedName)
        val partFile = File(modelsDir, "$sanitizedName.part")
        if (partFile.exists()) partFile.delete()

        try {
            val request = Request.Builder()
                .url(url.trim())
                .header("User-Agent", "GemAI-Android/1.0")
                .build()

            val call = httpClient.newCall(request)
            activeCall = call

            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Repository requires authentication or license acceptance (HTTP ${response.code})."
                        404 -> "Model file not found at URL (HTTP 404)."
                        else -> "Download failed with HTTP ${response.code}."
                    }
                    _downloadState.value = DownloadState.Failed(msg)
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val body = response.body ?: run {
                    val msg = "Server returned an empty response body."
                    _downloadState.value = DownloadState.Failed(msg)
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val contentLength = body.contentLength().takeIf { it > 0L } ?: expectedBytes
                if (enforceBudgetGuard && contentLength > 0L) {
                    val canFit = ResourceBudgetRules.canFitInBudget(
                        additionalBytes = contentLength,
                        currentAppStorageBytes = snapshot.totalAppStorageBytes,
                        budgetBytes = snapshot.storageBudgetBytes,
                        deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
                    )
                    if (!canFit) {
                        val msg = "Remote file size (${ResourceBudgetRules.formatBytes(contentLength)}) exceeds your ${ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)} storage cap."
                        _downloadState.value = DownloadState.Failed(msg)
                        return@withContext Result.failure(IllegalStateException(msg))
                    }
                }

                var downloaded = 0L
                val buffer = ByteArray(64 * 1024)
                var lastEmitTime = System.currentTimeMillis()
                var lastEmitBytes = 0L
                var currentSpeed = 0L

                _downloadState.value = DownloadState.InProgress(
                    modelName = displayName,
                    fileName = sanitizedName,
                    bytesDownloaded = 0L,
                    totalBytes = contentLength,
                    speedBytesPerSec = 0L
                )

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            if (enforceBudgetGuard &&
                                (snapshot.totalAppStorageBytes + downloaded) > snapshot.storageBudgetBytes
                            ) {
                                throw IllegalStateException(
                                    "Download aborted: exceeded ${ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)} app storage cap."
                                )
                            }

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastEmitTime
                            if (elapsedMs >= 300L) {
                                currentSpeed = ((downloaded - lastEmitBytes) * 1000L) / elapsedMs.coerceAtLeast(1L)
                                lastEmitTime = now
                                lastEmitBytes = downloaded
                                _downloadState.value = DownloadState.InProgress(
                                    modelName = displayName,
                                    fileName = sanitizedName,
                                    bytesDownloaded = downloaded,
                                    totalBytes = contentLength,
                                    speedBytesPerSec = currentSpeed
                                )
                            }
                        }
                        output.flush()
                    }
                }

                // Sanity check: avoid saving tiny HTML error pages as .litertlm models
                if (downloaded < 1_000_000L) {
                    partFile.delete()
                    val msg = "Downloaded file was too small (${ResourceBudgetRules.formatBytes(downloaded)}). Verify the .litertlm URL."
                    _downloadState.value = DownloadState.Failed(msg)
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    partFile.copyTo(targetFile, overwrite = true)
                    partFile.delete()
                }

                _downloadState.value = DownloadState.Completed(sanitizedName, targetFile.absolutePath)
                val installed = InstalledModelFile(
                    fileName = targetFile.name,
                    displayName = displayName,
                    absolutePath = targetFile.absolutePath,
                    sizeBytes = targetFile.length(),
                    lastModifiedMs = targetFile.lastModified(),
                    compatibility = ResourceBudgetRules.assessModelCompatibility(
                        modelSizeBytes = targetFile.length(),
                        totalRamBytes = snapshot.totalRamBytes,
                        storageBudgetBytes = snapshot.storageBudgetBytes
                    ),
                    sourceLabel = "In-App Storage"
                )
                return@withContext Result.success(installed)
            }
        } catch (e: CancellationException) {
            partFile.delete()
            _downloadState.value = DownloadState.Idle
            throw e
        } catch (e: Exception) {
            partFile.delete()
            val msg = if (activeCall?.isCanceled() == true) {
                "Download cancelled."
            } else {
                e.localizedMessage ?: "Model download failed."
            }
            _downloadState.value = if (activeCall?.isCanceled() == true) DownloadState.Idle else DownloadState.Failed(msg)
            return@withContext Result.failure(e)
        } finally {
            activeCall = null
        }
    }

    suspend fun importModelFromUri(
        uri: Uri,
        snapshot: DeviceResourceSnapshot,
        enforceBudgetGuard: Boolean
    ): Result<InstalledModelFile> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = "imported_model.litertlm"
        var declaredSize = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIndex >= 0) {
                    fileName = cursor.getString(nameIndex) ?: fileName
                }
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                    declaredSize = cursor.getLong(sizeIndex)
                }
            }
        }

        if (!fileName.endsWith(".litertlm", ignoreCase = true)) {
            val msg = "Unsupported file '$fileName'. Select a .litertlm model package."
            _downloadState.value = DownloadState.Failed(msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }

        val sanitizedName = sanitizeModelFileName(fileName)
        if (enforceBudgetGuard && declaredSize > 0L) {
            val canFit = ResourceBudgetRules.canFitInBudget(
                additionalBytes = declaredSize,
                currentAppStorageBytes = snapshot.totalAppStorageBytes,
                budgetBytes = snapshot.storageBudgetBytes,
                deviceFreeStorageBytes = snapshot.deviceFreeStorageBytes
            )
            if (!canFit) {
                val msg = "Selected model (${ResourceBudgetRules.formatBytes(declaredSize)}) exceeds your ${ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)} storage cap."
                _downloadState.value = DownloadState.Failed(msg)
                return@withContext Result.failure(IllegalStateException(msg))
            }
        }

        val targetFile = File(modelsDir, sanitizedName)
        val partFile = File(modelsDir, "$sanitizedName.part")
        if (partFile.exists()) partFile.delete()

        try {
            val input = resolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Could not open selected file."))

            var copied = 0L
            val buffer = ByteArray(64 * 1024)
            var lastEmit = 0L

            _downloadState.value = DownloadState.Importing(
                fileName = sanitizedName,
                bytesCopied = 0L,
                totalBytes = declaredSize
            )

            input.use { stream ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = stream.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        copied += read

                        if (enforceBudgetGuard &&
                            (snapshot.totalAppStorageBytes + copied) > snapshot.storageBudgetBytes
                        ) {
                            throw IllegalStateException(
                                "Import aborted: exceeded ${ResourceBudgetRules.formatBytes(snapshot.storageBudgetBytes)} storage cap."
                            )
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastEmit >= 250L) {
                            lastEmit = now
                            _downloadState.value = DownloadState.Importing(
                                fileName = sanitizedName,
                                bytesCopied = copied,
                                totalBytes = declaredSize
                            )
                        }
                    }
                    output.flush()
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }

            _downloadState.value = DownloadState.Completed(sanitizedName, targetFile.absolutePath)
            val installed = InstalledModelFile(
                fileName = targetFile.name,
                displayName = ModelCatalog.friendlyNameForFile(targetFile.name),
                absolutePath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                lastModifiedMs = targetFile.lastModified(),
                compatibility = ResourceBudgetRules.assessModelCompatibility(
                    modelSizeBytes = targetFile.length(),
                    totalRamBytes = snapshot.totalRamBytes,
                    storageBudgetBytes = snapshot.storageBudgetBytes
                ),
                sourceLabel = "Imported Local"
            )
            Result.success(installed)
        } catch (e: CancellationException) {
            partFile.delete()
            _downloadState.value = DownloadState.Idle
            throw e
        } catch (e: Exception) {
            partFile.delete()
            val msg = e.localizedMessage ?: "Failed to import model."
            _downloadState.value = DownloadState.Failed(msg)
            Result.failure(e)
        }
    }

    fun cancelActiveTransfer(transferJob: Job?) {
        activeCall?.cancel()
        transferJob?.cancel()
        _downloadState.value = DownloadState.Idle
    }

    fun dismissTransferBanner() {
        if (_downloadState.value is DownloadState.Completed || _downloadState.value is DownloadState.Failed) {
            _downloadState.value = DownloadState.Idle
        }
    }

    fun deleteModel(absolutePath: String): Boolean {
        val file = File(absolutePath)
        return if (file.exists()) file.delete() else false
    }

    private fun sanitizeModelFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringBefore('?')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
        return if (base.endsWith(".litertlm", ignoreCase = true)) base else "$base.litertlm"
    }
}
