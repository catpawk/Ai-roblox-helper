package com.example.data.telemetry

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.StatFs
import java.io.File
import kotlin.math.roundToInt

enum class RamHealthLevel {
    OPTIMAL,
    TIGHT,
    CRITICAL
}

enum class ModelCompatibility {
    OPTIMAL_4GB,
    TIGHT_4GB,
    EXCEEDS_4GB_OR_BUDGET
}

data class DeviceResourceSnapshot(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemoryWarning: Boolean,
    val lowMemoryThresholdBytes: Long,
    val appNativeHeapBytes: Long,
    val appDalvikHeapBytes: Long,
    val deviceFreeStorageBytes: Long,
    val deviceTotalStorageBytes: Long,
    val modelWeightsBytes: Long,
    val compiledCacheBytes: Long,
    val databaseBytes: Long,
    val storageBudgetBytes: Long
) {
    val totalAppStorageBytes: Long
        get() = modelWeightsBytes + compiledCacheBytes + databaseBytes

    val isFourGbClassOrLower: Boolean
        get() = totalRamBytes in 1L..4_800_000_000L

    val ramUsedPercent: Float
        get() = if (totalRamBytes > 0L) {
            ((totalRamBytes - availableRamBytes).toFloat() / totalRamBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

    val storageBudgetProgress: Float
        get() = if (storageBudgetBytes > 0L) {
            (totalAppStorageBytes.toFloat() / storageBudgetBytes.toFloat()).coerceIn(0f, 1.25f)
        } else 0f

    val isWithinStorageBudget: Boolean
        get() = totalAppStorageBytes <= storageBudgetBytes

    /** Half (50%) of the total storage budget is reserved for Roblox Q&A & Game Knowledge. */
    val robloxQaBudgetBytes: Long
        get() = storageBudgetBytes / 2L

    val modelAndCacheBudgetBytes: Long
        get() = storageBudgetBytes - robloxQaBudgetBytes

    val remainingBudgetBytes: Long
        get() = (storageBudgetBytes - totalAppStorageBytes).coerceAtLeast(0L)

    val ramHealth: RamHealthLevel
        get() = when {
            lowMemoryWarning || availableRamBytes < 550_000_000L -> RamHealthLevel.CRITICAL
            availableRamBytes < 1_100_000_000L -> RamHealthLevel.TIGHT
            else -> RamHealthLevel.OPTIMAL
        }
}

object ResourceBudgetRules {
    const val MIN_BUDGET_MB = 1024
    const val MAX_BUDGET_MB = 2048
    const val DEFAULT_BUDGET_MB = 1800
    const val SAFE_4GB_MODEL_MAX_BYTES = 1_450_000_000L

    fun canFitInBudget(
        additionalBytes: Long,
        currentAppStorageBytes: Long,
        budgetBytes: Long,
        deviceFreeStorageBytes: Long
    ): Boolean {
        val fitsCap = (currentAppStorageBytes + additionalBytes) <= budgetBytes
        // Keep at least 400 MB breathing room on the phone filesystem
        val fitsDisk = (deviceFreeStorageBytes - additionalBytes) >= 400_000_000L
        return fitsCap && fitsDisk
    }

    fun canFitInRobloxQaHalfBudget(
        additionalBytes: Long,
        currentDatabaseBytes: Long,
        totalBudgetBytes: Long,
        deviceFreeStorageBytes: Long
    ): Boolean {
        val halfCap = totalBudgetBytes / 2L
        val fitsHalf = (currentDatabaseBytes + additionalBytes) <= halfCap
        val fitsDisk = (deviceFreeStorageBytes - additionalBytes) >= 400_000_000L
        return fitsHalf && fitsDisk
    }

    fun assessModelCompatibility(
        modelSizeBytes: Long,
        totalRamBytes: Long,
        storageBudgetBytes: Long
    ): ModelCompatibility {
        val estimatedPeakWorkingSet = (modelSizeBytes * 1.45).toLong() + 350_000_000L
        val estimatedTotalStorage = modelSizeBytes + 380_000_000L
        val isFourGbPhone = totalRamBytes in 1L..4_800_000_000L

        return when {
            estimatedTotalStorage > storageBudgetBytes -> ModelCompatibility.EXCEEDS_4GB_OR_BUDGET
            isFourGbPhone && modelSizeBytes > SAFE_4GB_MODEL_MAX_BYTES -> ModelCompatibility.EXCEEDS_4GB_OR_BUDGET
            isFourGbPhone && estimatedPeakWorkingSet > 1_650_000_000L -> ModelCompatibility.TIGHT_4GB
            else -> ModelCompatibility.OPTIMAL_4GB
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val gb = bytes / 1_000_000_000.0
        return if (gb >= 1.0) {
            String.format("%.2f GB", gb)
        } else {
            val mb = (bytes / 1_000_000.0).roundToInt()
            "$mb MB"
        }
    }
}

class DeviceResourceMonitor(private val context: Context) {

    fun captureSnapshot(storageBudgetMb: Int): DeviceResourceSnapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val runtime = Runtime.getRuntime()
        val dalvikUsed = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val nativeHeap = Debug.getNativeHeapAllocatedSize().coerceAtLeast(0L)

        val statFs = StatFs(context.filesDir.absolutePath)
        val deviceFree = statFs.availableBytes
        val deviceTotal = statFs.totalBytes

        val modelsDir = File(context.filesDir, "models")
        val rootModelFiles = context.filesDir.listFiles { file ->
            file.isFile && (file.name.endsWith(".litertlm") || file.name.endsWith(".part"))
        }?.sumOf { it.length() } ?: 0L
        val nestedModelFiles = directorySize(modelsDir)

        val cacheBytes = directorySize(context.cacheDir)
        val dbBytes = directorySize(context.getDatabasePath("pocketlm.db").parentFile)

        return DeviceResourceSnapshot(
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            lowMemoryWarning = memInfo.lowMemory,
            lowMemoryThresholdBytes = memInfo.threshold,
            appNativeHeapBytes = nativeHeap,
            appDalvikHeapBytes = dalvikUsed,
            deviceFreeStorageBytes = deviceFree,
            deviceTotalStorageBytes = deviceTotal,
            modelWeightsBytes = rootModelFiles + nestedModelFiles,
            compiledCacheBytes = cacheBytes,
            databaseBytes = dbBytes,
            storageBudgetBytes = storageBudgetMb.toLong() * 1_000_000L
        )
    }

    fun clearCompiledCache(): Long {
        val before = directorySize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            child.deleteRecursively()
        }
        val after = directorySize(context.cacheDir)
        return (before - after).coerceAtLeast(0L)
    }

    private fun directorySize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) directorySize(file) else file.length()
        }
        return total
    }
}
