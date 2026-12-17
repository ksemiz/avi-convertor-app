package com.example.avitomp4converter.downloader

import android.net.Uri

enum class MediaKind {
    VIDEO,
    IMAGE,
    AUDIO
}

enum class DownloadStrategy {
    DIRECT_HTTP,
    YTDLP_SINGLE,
    YTDLP_MERGE_FFMPEG,
    YTDLP_AUDIO_MP3,
    HLS_FFMPEG
}

data class DownloadOption(
    val id: String,
    val kind: MediaKind,
    val label: String,
    val detail: String,
    val extension: String,
    val mimeType: String,
    val fileSizeBytes: Long? = null,
    val resolution: String? = null,
    val formatId: String? = null,
    val videoFormatId: String? = null,
    val audioFormatId: String? = null,
    val directUrl: String? = null,
    val httpHeaders: Map<String, String> = emptyMap(),
    val previewImageUrl: String? = null,
    val strategy: DownloadStrategy,
    val isRecommended: Boolean = false
)

data class AnalyzedMedia(
    val sourceUrl: String,
    val normalizedUrl: String,
    val platformName: String,
    val title: String,
    val author: String? = null,
    val durationSec: Long? = null,
    val thumbnailUrl: String? = null,
    val options: List<DownloadOption>
)

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PROCESSING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadTaskItem(
    val id: String,
    val title: String,
    val platformName: String,
    val qualityLabel: String,
    val kind: MediaKind,
    val extension: String,
    val mimeType: String,
    val thumbnailUrl: String? = null,
    val sourceUrl: String,
    val option: DownloadOption,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val progressDetail: String? = null,
    val outputUri: Uri? = null,
    val outputPathLabel: String? = null,
    val outputSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

data class DownloaderUiState(
    val urlInput: String = "",
    val clipboardSuggestionUrl: String? = null,
    val isAnalyzing: Boolean = false,
    val analyzeError: String? = null,
    val analyzedMedia: AnalyzedMedia? = null,
    val selectedKindFilter: MediaKind? = null,
    val tasks: List<DownloadTaskItem> = emptyList(),
    val statusBanner: String? = null,
    val isEngineUpdating: Boolean = false,
    val engineUpdateMessage: String? = null,
    val openTabRequested: Boolean = false
) {
    val activeDownloadCount: Int
        get() = tasks.count {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PROCESSING ||
                it.status == DownloadStatus.SAVING
        }
}
