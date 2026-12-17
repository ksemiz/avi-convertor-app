package com.example.avitomp4converter.downloader

import android.content.Context
import com.example.avitomp4converter.data.AppPreferences
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.i18n.AppText
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object LinkDownloadManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(DownloaderUiState())
    val state: StateFlow<DownloaderUiState> = _state.asStateFlow()

    private var analyzeJob: Job? = null
    private val downloadJobs = ConcurrentHashMap<String, Job>()
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()

    private fun currentStrings(context: Context): AppText {
        val lang = ConversionQueueManager.state.value.language
        return AppStrings.forLanguage(lang)
    }

    fun updateUrlInput(value: String) {
        _state.update {
            it.copy(
                urlInput = value,
                analyzeError = null
            )
        }
    }

    fun clearUrlInput() {
        _state.update {
            it.copy(
                urlInput = "",
                analyzeError = null,
                analyzedMedia = null,
                selectedKindFilter = null
            )
        }
    }

    fun setClipboardSuggestion(rawText: String?) {
        val normalized = rawText?.let(UrlSanitizer::normalizeUrl)
        _state.update { current ->
            if (normalized != null && normalized != current.urlInput.trim() &&
                normalized != current.analyzedMedia?.sourceUrl
            ) {
                current.copy(clipboardSuggestionUrl = normalized)
            } else if (rawText == null) {
                current.copy(clipboardSuggestionUrl = null)
            } else {
                current
            }
        }
    }

    fun applyClipboardSuggestionAndAnalyze(context: Context) {
        val suggested = _state.value.clipboardSuggestionUrl ?: return
        _state.update { it.copy(urlInput = suggested, clipboardSuggestionUrl = null) }
        analyzeLink(context, suggested)
    }

    fun handleSharedLink(context: Context, sharedText: String) {
        val extracted = UrlSanitizer.extractFirstUrl(sharedText) ?: sharedText.trim()
        _state.update {
            it.copy(
                urlInput = extracted,
                clipboardSuggestionUrl = null,
                openTabRequested = true
            )
        }
        analyzeLink(context, extracted)
    }

    fun consumeOpenTabRequest() {
        _state.update { it.copy(openTabRequested = false) }
    }

    fun selectKindFilter(kind: MediaKind?) {
        _state.update { it.copy(selectedKindFilter = kind) }
    }

    fun dismissBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    fun cancelAnalysis() {
        analyzeJob?.cancel()
        analyzeJob = null
        _state.update { it.copy(isAnalyzing = false) }
    }

    fun analyzeLink(context: Context, rawOverride: String? = null) {
        val appContext = context.applicationContext
        val input = (rawOverride ?: _state.value.urlInput).trim()
        val strings = currentStrings(appContext)

        if (input.isBlank()) {
            _state.update { it.copy(analyzeError = strings.dlErrorInvalidUrl) }
            return
        }

        analyzeJob?.cancel()
        _state.update {
            it.copy(
                urlInput = input,
                clipboardSuggestionUrl = null,
                isAnalyzing = true,
                analyzeError = null,
                analyzedMedia = null,
                selectedKindFilter = null
            )
        }

        analyzeJob = scope.launch {
            try {
                val result = MediaLinkAnalyzer.analyze(appContext, input)
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = null,
                        analyzedMedia = result,
                        selectedKindFilter = null
                    )
                }
            } catch (_: CancellationException) {
                _state.update { it.copy(isAnalyzing = false) }
            } catch (_: InvalidLinkException) {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = currentStrings(appContext).dlErrorInvalidUrl
                    )
                }
            } catch (e: NoMediaFoundException) {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = currentStrings(appContext).dlErrorNoMedia(e.message)
                    )
                }
            } catch (e: Throwable) {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = currentStrings(appContext).dlErrorAnalyzeFailed(e.message ?: "Error")
                    )
                }
            }
        }
    }

    fun startDownload(context: Context, media: AnalyzedMedia, option: DownloadOption) {
        val appContext = context.applicationContext
        val taskId = UUID.randomUUID().toString().take(10)
        val task = DownloadTaskItem(
            id = taskId,
            title = media.title,
            platformName = media.platformName,
            qualityLabel = option.label,
            kind = option.kind,
            extension = option.extension,
            mimeType = option.mimeType,
            thumbnailUrl = option.previewImageUrl ?: media.thumbnailUrl,
            sourceUrl = media.normalizedUrl,
            option = option,
            status = DownloadStatus.QUEUED
        )

        _state.update { current ->
            val strings = currentStrings(appContext)
            current.copy(
                tasks = listOf(task) + current.tasks,
                statusBanner = strings.dlBannerStarted(media.title)
            )
        }

        launchTask(appContext, task)
    }

    fun startDownloadAllImages(context: Context, media: AnalyzedMedia) {
        val imageOptions = media.options.filter { it.kind == MediaKind.IMAGE }
        imageOptions.forEachIndexed { idx, opt ->
            val titledMedia = if (imageOptions.size > 1) {
                media.copy(title = "${media.title} (${idx + 1})")
            } else {
                media
            }
            startDownload(context, titledMedia, opt)
        }
    }

    fun retryTask(context: Context, taskId: String) {
        val appContext = context.applicationContext
        val existing = _state.value.tasks.firstOrNull { it.id == taskId } ?: return
        if (existing.status != DownloadStatus.FAILED && existing.status != DownloadStatus.CANCELLED) return

        val reset = existing.copy(
            status = DownloadStatus.QUEUED,
            progress = 0f,
            progressDetail = null,
            errorMessage = null
        )
        updateTask(taskId) { reset }
        launchTask(appContext, reset)
    }

    fun cancelTask(context: Context, taskId: String) {
        cancelledIds += taskId
        downloadJobs.remove(taskId)?.cancel()
        YtDlpMediaExtractor.cancelProcess(taskId)
        val strings = currentStrings(context)
        updateTask(taskId) {
            it.copy(
                status = DownloadStatus.CANCELLED,
                progressDetail = null,
                errorMessage = strings.dlStatusCancelled
            )
        }
    }

    fun removeTask(taskId: String) {
        cancelledIds.remove(taskId)
        downloadJobs.remove(taskId)?.cancel()
        _state.update { current ->
            val target = current.tasks.firstOrNull { it.id == taskId } ?: return@update current
            if (target.status == DownloadStatus.DOWNLOADING ||
                target.status == DownloadStatus.PROCESSING ||
                target.status == DownloadStatus.SAVING
            ) {
                return@update current
            }
            current.copy(tasks = current.tasks.filterNot { it.id == taskId })
        }
    }

    fun clearFinished() {
        _state.update { current ->
            current.copy(
                tasks = current.tasks.filter {
                    it.status == DownloadStatus.QUEUED ||
                        it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.PROCESSING ||
                        it.status == DownloadStatus.SAVING
                },
                statusBanner = null
            )
        }
    }

    fun updateExtractorEngine(context: Context) {
        val appContext = context.applicationContext
        if (_state.value.isEngineUpdating) return
        val strings = currentStrings(appContext)
        _state.update {
            it.copy(
                isEngineUpdating = true,
                engineUpdateMessage = strings.dlEngineUpdating
            )
        }
        scope.launch {
            val resultMsg = runCatching {
                val status = YtDlpMediaExtractor.updateEngine(appContext)
                val s = currentStrings(appContext)
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> s.dlEngineUpdated
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> s.dlEngineAlreadyUpToDate
                    else -> s.dlEngineAlreadyUpToDate
                }
            }.getOrElse { err ->
                currentStrings(appContext).dlEngineUpdateFailed(err.message ?: "Error")
            }
            _state.update {
                it.copy(
                    isEngineUpdating = false,
                    engineUpdateMessage = resultMsg
                )
            }
        }
    }

    private fun launchTask(appContext: Context, task: DownloadTaskItem) {
        cancelledIds.remove(task.id)
        val job = scope.launch {
            val stagingDir = File(appContext.cacheDir, "link_downloads").apply { mkdirs() }
            val stagedFile = File(stagingDir, "dl_${task.id}.${task.extension}")
            try {
                updateTask(task.id) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0.02f,
                        errorMessage = null
                    )
                }

                when (task.option.strategy) {
                    DownloadStrategy.DIRECT_HTTP -> {
                        val url = task.option.directUrl
                            ?: throw IllegalStateException("Missing download URL")
                        downloadDirectHttp(
                            url = url,
                            headers = task.option.httpHeaders,
                            targetFile = stagedFile,
                            isCancelled = { task.id in cancelledIds },
                            onProgress = { pct, detail ->
                                updateTask(task.id) {
                                    it.copy(
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = pct,
                                        progressDetail = detail
                                    )
                                }
                            }
                        )
                    }

                    DownloadStrategy.YTDLP_SINGLE -> {
                        YtDlpMediaExtractor.downloadSingle(
                            context = appContext,
                            url = task.sourceUrl,
                            formatId = task.option.formatId,
                            outputFile = stagedFile,
                            processId = task.id,
                            onProgress = { pct, eta ->
                                updateTask(task.id) {
                                    it.copy(
                                        status = DownloadStatus.DOWNLOADING,
                                        progress = pct,
                                        progressDetail = eta
                                    )
                                }
                            }
                        )
                    }

                    DownloadStrategy.YTDLP_MERGE_FFMPEG -> {
                        val vId = task.option.videoFormatId ?: throw IllegalStateException("Missing video format")
                        val aId = task.option.audioFormatId ?: "bestaudio/best"
                        YtDlpMediaExtractor.downloadAndMergeWithFfmpeg(
                            context = appContext,
                            url = task.sourceUrl,
                            videoFormatId = vId,
                            audioFormatId = aId,
                            stagingDir = stagingDir,
                            finalMp4File = stagedFile,
                            processId = task.id,
                            onProgress = { pct, eta ->
                                updateTask(task.id) {
                                    it.copy(progress = pct, progressDetail = eta)
                                }
                            },
                            onMergingStage = {
                                updateTask(task.id) {
                                    it.copy(status = DownloadStatus.PROCESSING, progressDetail = null)
                                }
                            }
                        )
                    }

                    DownloadStrategy.YTDLP_AUDIO_MP3 -> {
                        YtDlpMediaExtractor.downloadAsMp3(
                            context = appContext,
                            url = task.sourceUrl,
                            audioFormatId = task.option.audioFormatId,
                            stagingDir = stagingDir,
                            finalMp3File = stagedFile,
                            processId = task.id,
                            onProgress = { pct, eta ->
                                updateTask(task.id) {
                                    it.copy(progress = pct, progressDetail = eta)
                                }
                            },
                            onProcessingStage = {
                                updateTask(task.id) {
                                    it.copy(status = DownloadStatus.PROCESSING, progressDetail = null)
                                }
                            }
                        )
                    }

                    DownloadStrategy.HLS_FFMPEG -> {
                        val hlsUrl = task.option.directUrl ?: task.sourceUrl
                        updateTask(task.id) {
                            it.copy(status = DownloadStatus.PROCESSING, progress = 0.25f)
                        }
                        YtDlpMediaExtractor.remuxHlsToMp4(
                            hlsUrl = hlsUrl,
                            finalMp4File = stagedFile,
                            processId = task.id
                        )
                    }
                }

                if (task.id in cancelledIds) throw CancellationException("Cancelled")

                updateTask(task.id) {
                    it.copy(status = DownloadStatus.SAVING, progress = 0.98f, progressDetail = null)
                }

                val destination = AppPreferences.load(appContext).destination
                val desiredName = UrlSanitizer.sanitizeFileName(task.title, task.extension)
                val saved = MediaSaver.saveDownloadedMedia(
                    context = appContext,
                    tempFile = stagedFile,
                    desiredFileName = desiredName,
                    mimeType = task.mimeType,
                    kind = task.kind,
                    destination = destination
                )

                val strings = currentStrings(appContext)
                updateTask(task.id) {
                    it.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        progressDetail = null,
                        outputUri = saved.uri,
                        outputPathLabel = saved.pathLabel,
                        outputSizeBytes = saved.sizeBytes
                    )
                }
                _state.update { it.copy(statusBanner = strings.dlBannerCompleted(saved.pathLabel)) }
            } catch (_: CancellationException) {
                val strings = currentStrings(appContext)
                updateTask(task.id) {
                    it.copy(
                        status = DownloadStatus.CANCELLED,
                        progressDetail = null,
                        errorMessage = strings.dlStatusCancelled
                    )
                }
            } catch (t: Throwable) {
                updateTask(task.id) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        progressDetail = null,
                        errorMessage = t.message ?: "Download failed"
                    )
                }
            } finally {
                downloadJobs.remove(task.id)
                cancelledIds.remove(task.id)
                runCatching { stagedFile.delete() }
            }
        }
        downloadJobs[task.id] = job
    }

    private fun downloadDirectHttp(
        url: String,
        headers: Map<String, String>,
        targetFile: File,
        isCancelled: () -> Boolean,
        onProgress: (Float, String?) -> Unit
    ) {
        var currentUrl = url
        var conn: HttpURLConnection? = null
        try {
            repeat(6) {
                val httpsUrl = if (currentUrl.startsWith("http://", ignoreCase = true)) {
                    "https://" + currentUrl.substring(7)
                } else {
                    currentUrl
                }
                val nextConn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                val code = nextConn.responseCode
                if (code in 300..399) {
                    val loc = nextConn.getHeaderField("Location")
                    nextConn.disconnect()
                    if (loc.isNullOrBlank()) throw IllegalStateException("Redirect error")
                    currentUrl = URI(httpsUrl).resolve(loc).toASCIIString()
                } else {
                    conn = nextConn
                    return@repeat
                }
            }

            val activeConn = conn ?: throw IllegalStateException("Too many redirects")
            val code = activeConn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }

            val totalBytes = activeConn.contentLengthLong
            var downloaded = 0L
            var lastReportAt = 0L

            activeConn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        if (isCancelled()) throw CancellationException("Cancelled")
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= 200L) {
                            lastReportAt = now
                            val pct = if (totalBytes > 0L) {
                                (downloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0.02f, 0.96f)
                            } else {
                                0.35f
                            }
                            val detail = if (totalBytes > 0L) {
                                "${MediaSaver.formatBytes(downloaded)} / ${MediaSaver.formatBytes(totalBytes)}"
                            } else {
                                MediaSaver.formatBytes(downloaded)
                            }
                            onProgress(pct, detail)
                        }
                    }
                }
            }

            if (!targetFile.exists() || targetFile.length() == 0L) {
                throw IllegalStateException("Downloaded file is empty")
            }
        } finally {
            conn?.disconnect()
        }
    }

    private fun updateTask(id: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        _state.update { current ->
            current.copy(
                tasks = current.tasks.map { if (it.id == id) transform(it) else it }
            )
        }
    }
}
