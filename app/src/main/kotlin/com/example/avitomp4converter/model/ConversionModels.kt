package com.example.avitomp4converter.model

import android.net.Uri
import com.example.avitomp4converter.i18n.AppLanguage

enum class ConversionMode(val title: String, val subtitle: String) {
    SMART(
        title = "Smart Auto",
        subtitle = "Instant lossless copy when codecs fit MP4; H.264 + AAC otherwise"
    ),
    FORCE_H264(
        title = "Universal H.264",
        subtitle = "Always re-encode to H.264 + AAC for maximum device compatibility"
    )
}

enum class QualityPreset(val label: String, val crf: Int, val audioBitrate: String, val detail: String) {
    HIGH(label = "High", crf = 19, audioBitrate = "192k", detail = "Best visual clarity"),
    BALANCED(label = "Balanced", crf = 23, audioBitrate = "160k", detail = "Recommended size & quality"),
    COMPACT(label = "Compact", crf = 28, audioBitrate = "128k", detail = "Smaller MP4 file size")
}

enum class OutputDestination(val label: String, val folderDisplay: String) {
    MOVIES(label = "Movies (Gallery)", folderDisplay = "Movies/AVI2MP4"),
    DOWNLOADS(label = "Downloads", folderDisplay = "Download/AVI2MP4")
}

enum class ItemStatus {
    QUEUED,
    ANALYZING,
    CONVERTING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class ConversionItem(
    val id: String,
    val sourceUri: Uri,
    val displayName: String,
    val outputFileName: String,
    val sourceSizeBytes: Long,
    val durationMs: Long = 0L,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val resolution: String? = null,
    val strategyBadge: String? = null,
    val status: ItemStatus = ItemStatus.QUEUED,
    val progress: Float = 0f,
    val speedText: String? = null,
    val outputUri: Uri? = null,
    val outputPathLabel: String? = null,
    val outputSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

data class QueueState(
    val items: List<ConversionItem> = emptyList(),
    val isRunning: Boolean = false,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val mode: ConversionMode = ConversionMode.SMART,
    val qualityPreset: QualityPreset = QualityPreset.BALANCED,
    val destination: OutputDestination = OutputDestination.MOVIES,
    val autoUpdateEnabled: Boolean = true,
    val statusBanner: String? = null
) {
    val queuedCount: Int
        get() = items.count { it.status == ItemStatus.QUEUED }

    val completedCount: Int
        get() = items.count { it.status == ItemStatus.COMPLETED }

    val activeItem: ConversionItem?
        get() = items.firstOrNull {
            it.status == ItemStatus.ANALYZING ||
                it.status == ItemStatus.CONVERTING ||
                it.status == ItemStatus.SAVING
        }

    val overallProgress: Float
        get() {
            if (items.isEmpty()) return 0f
            val total = items.sumOf { item ->
                when (item.status) {
                    ItemStatus.COMPLETED -> 1.0
                    ItemStatus.ANALYZING -> 0.05
                    ItemStatus.CONVERTING -> item.progress.toDouble().coerceIn(0.05, 0.96)
                    ItemStatus.SAVING -> 0.98
                    else -> 0.0
                }
            }
            return (total / items.size.toDouble()).toFloat().coerceIn(0f, 1f)
        }
}
