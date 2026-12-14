package com.example.ai

import com.example.data.telemetry.ModelCompatibility

data class CuratedModelSpec(
    val id: String,
    val displayName: String,
    val repoId: String,
    val fileName: String,
    val downloadUrl: String,
    val approximateWeightsBytes: Long,
    val estimatedCacheBytes: Long,
    val estimatedPeakRamBytes: Long,
    val quantizationSummary: String,
    val contextLength: String,
    val recommendedForFourGbRam: Boolean,
    val notes: String
) {
    val estimatedTotalDiskBytes: Long
        get() = approximateWeightsBytes + estimatedCacheBytes
}

data class InstalledModelFile(
    val fileName: String,
    val displayName: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val compatibility: ModelCompatibility,
    val sourceLabel: String
)

sealed interface DownloadState {
    data object Idle : DownloadState
    data class InProgress(
        val modelName: String,
        val fileName: String,
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : DownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Importing(
        val fileName: String,
        val bytesCopied: Long,
        val totalBytes: Long
    ) : DownloadState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }

    data class Completed(val fileName: String, val path: String) : DownloadState
    data class Failed(val message: String) : DownloadState
}

object ModelCatalog {
    val curatedModels: List<CuratedModelSpec> = listOf(
        CuratedModelSpec(
            id = "qwen3-0.6b",
            displayName = "Qwen3 0.6B (4-Bit Edge)",
            repoId = "litert-community/Qwen3-0.6B",
            fileName = "Qwen3-0.6B.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
            approximateWeightsBytes = 614_000_000L,
            estimatedCacheBytes = 380_000_000L,
            estimatedPeakRamBytes = 1_150_000_000L,
            quantizationSummary = "INT4 • 4K ctx",
            contextLength = "4,096 tokens",
            recommendedForFourGbRam = true,
            notes = "Fits comfortably inside a 1–2 GB storage budget (~1.0 GB total with compiled cache) and leaves safe RAM headroom on 4 GB phones."
        ),
        CuratedModelSpec(
            id = "gemma-4-e2b-it",
            displayName = "Gemma 4 E2B IT",
            repoId = "litert-community/gemma-4-E2B-it-litert-lm",
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            approximateWeightsBytes = 2_600_000_000L,
            estimatedCacheBytes = 420_000_000L,
            estimatedPeakRamBytes = 3_100_000_000L,
            quantizationSummary = "INT4 • Edge 2B",
            contextLength = "4,096 tokens",
            recommendedForFourGbRam = false,
            notes = "Larger 2.6 GB weights exceed the 1–2 GB storage cap and may trigger low-memory kills on 4 GB RAM devices."
        )
    )

    fun friendlyNameForFile(fileName: String): String {
        return curatedModels.firstOrNull { it.fileName.equals(fileName, ignoreCase = true) }?.displayName
            ?: fileName.removeSuffix(".litertlm").replace('_', ' ').replace('-', ' ')
    }
}
