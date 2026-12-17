package com.example.avitomp4converter.sticker

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.avitomp4converter.downloader.MediaKind
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.i18n.AppText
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
import java.util.UUID

object SoundStickerManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = SoundStickerEngine()

    private val _state = MutableStateFlow(SoundStickerUiState())
    val state: StateFlow<SoundStickerUiState> = _state.asStateFlow()

    @Volatile
    private var buildJob: Job? = null

    @Volatile
    private var cancelRequested: Boolean = false

    private fun currentStrings(): AppText =
        AppStrings.forLanguage(ConversionQueueManager.state.value.language)

    fun selectVideo(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        ConversionQueueManager.initialize(appContext)
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        _state.update { it.copy(isProbingVideo = true, bannerMessage = null, bannerIsError = false) }

        scope.launch {
            var tempProbeFile: File? = null
            try {
                val meta = MediaSaver.querySourceMetadata(appContext, uri)
                val ext = MediaSaver.sourceExtension(meta.displayName).ifEmpty { "mp4" }
                tempProbeFile = engine.stageUriToCache(appContext, uri, "probe_vid", ext)
                val probe = engine.probeMedia(tempProbeFile)

                if (!probe.hasVideo) {
                    _state.update {
                        it.copy(
                            isProbingVideo = false,
                            bannerMessage = currentStrings().stickerErrorNoVideo,
                            bannerIsError = true
                        )
                    }
                    return@launch
                }

                val thumb = engine.extractSquareThumbnailFromFile(tempProbeFile, 0L)
                    ?: engine.extractSquareThumbnail(appContext, uri, 0L)

                val clip = SelectedMediaClip(
                    uri = uri,
                    displayName = meta.displayName,
                    sizeBytes = meta.sizeBytes.takeIf { it > 0L } ?: tempProbeFile.length(),
                    durationMs = probe.durationMs,
                    resolution = probe.resolution,
                    codec = probe.videoCodec,
                    hasVideo = true,
                    hasAudio = probe.hasAudio,
                    previewBitmap = thumb
                )

                _state.update { current ->
                    val newVideoStart = 0f
                    val nextAudioMode = if (!clip.hasAudio && current.audioMode == StickerAudioMode.MIX_WITH_VIDEO) {
                        StickerAudioMode.SELECTED_AUDIO_ONLY
                    } else {
                        current.audioMode
                    }
                    val clampedDuration = SoundStickerSpecs.clampDurationSec(
                        requestedDurationSec = current.durationSec,
                        videoDurationMs = clip.durationMs,
                        videoStartSec = newVideoStart,
                        audioDurationMs = current.selectedAudio?.durationMs ?: 0L,
                        audioStartSec = current.audioStartSec,
                        loopShortVideo = current.loopShortVideo
                    )
                    current.copy(
                        selectedVideo = clip,
                        isProbingVideo = false,
                        videoStartSec = newVideoStart,
                        durationSec = clampedDuration,
                        audioMode = nextAudioMode
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isProbingVideo = false,
                        bannerMessage = currentStrings().stickerErrorReadFailed(t.message ?: "Error"),
                        bannerIsError = true
                    )
                }
            } finally {
                tempProbeFile?.let { runCatching { it.delete() } }
            }
        }
    }

    fun selectAudio(context: Context, uri: Uri) {
        val appContext = context.applicationContext
        ConversionQueueManager.initialize(appContext)
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }

        _state.update { it.copy(isProbingAudio = true, bannerMessage = null, bannerIsError = false) }

        scope.launch {
            var tempProbeFile: File? = null
            try {
                val meta = MediaSaver.querySourceMetadata(appContext, uri)
                val ext = MediaSaver.sourceExtension(meta.displayName).ifEmpty { "mp3" }
                tempProbeFile = engine.stageUriToCache(appContext, uri, "probe_aud", ext)
                val probe = engine.probeMedia(tempProbeFile)

                if (!probe.hasAudio) {
                    _state.update {
                        it.copy(
                            isProbingAudio = false,
                            bannerMessage = currentStrings().stickerErrorNoAudio,
                            bannerIsError = true
                        )
                    }
                    return@launch
                }

                val clip = SelectedMediaClip(
                    uri = uri,
                    displayName = meta.displayName,
                    sizeBytes = meta.sizeBytes.takeIf { it > 0L } ?: tempProbeFile.length(),
                    durationMs = probe.durationMs,
                    codec = probe.audioCodec,
                    hasVideo = probe.hasVideo,
                    hasAudio = true
                )

                _state.update { current ->
                    val newAudioStart = 0f
                    val clampedDuration = SoundStickerSpecs.clampDurationSec(
                        requestedDurationSec = current.durationSec,
                        videoDurationMs = current.selectedVideo?.durationMs ?: 0L,
                        videoStartSec = current.videoStartSec,
                        audioDurationMs = clip.durationMs,
                        audioStartSec = newAudioStart,
                        loopShortVideo = current.loopShortVideo
                    )
                    current.copy(
                        selectedAudio = clip,
                        isProbingAudio = false,
                        audioStartSec = newAudioStart,
                        durationSec = clampedDuration
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isProbingAudio = false,
                        bannerMessage = currentStrings().stickerErrorReadFailed(t.message ?: "Error"),
                        bannerIsError = true
                    )
                }
            } finally {
                tempProbeFile?.let { runCatching { it.delete() } }
            }
        }
    }

    fun clearVideo() {
        _state.update { current ->
            val clampedDuration = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = current.durationSec,
                videoDurationMs = 0L,
                videoStartSec = 0f,
                audioDurationMs = current.selectedAudio?.durationMs ?: 0L,
                audioStartSec = current.audioStartSec,
                loopShortVideo = current.loopShortVideo
            )
            current.copy(
                selectedVideo = null,
                videoStartSec = 0f,
                durationSec = clampedDuration,
                audioMode = StickerAudioMode.SELECTED_AUDIO_ONLY
            )
        }
    }

    fun clearAudio() {
        _state.update { current ->
            val clampedDuration = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = current.durationSec,
                videoDurationMs = current.selectedVideo?.durationMs ?: 0L,
                videoStartSec = current.videoStartSec,
                audioDurationMs = 0L,
                audioStartSec = 0f,
                loopShortVideo = current.loopShortVideo
            )
            current.copy(
                selectedAudio = null,
                audioStartSec = 0f,
                durationSec = clampedDuration
            )
        }
    }

    fun setVideoStartSec(startSec: Float) {
        _state.update { current ->
            val videoMs = current.selectedVideo?.durationMs ?: 0L
            val clampedStart = SoundStickerSpecs.roundToTenth(
                SoundStickerSpecs.clampStartSec(videoMs, startSec)
            )
            val clampedDuration = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = current.durationSec,
                videoDurationMs = videoMs,
                videoStartSec = clampedStart,
                audioDurationMs = current.selectedAudio?.durationMs ?: 0L,
                audioStartSec = current.audioStartSec,
                loopShortVideo = current.loopShortVideo
            )
            current.copy(videoStartSec = clampedStart, durationSec = clampedDuration)
        }
    }

    fun setAudioStartSec(startSec: Float) {
        _state.update { current ->
            val audioMs = current.selectedAudio?.durationMs ?: 0L
            val clampedStart = SoundStickerSpecs.roundToTenth(
                SoundStickerSpecs.clampStartSec(audioMs, startSec)
            )
            val clampedDuration = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = current.durationSec,
                videoDurationMs = current.selectedVideo?.durationMs ?: 0L,
                videoStartSec = current.videoStartSec,
                audioDurationMs = audioMs,
                audioStartSec = clampedStart,
                loopShortVideo = current.loopShortVideo
            )
            current.copy(audioStartSec = clampedStart, durationSec = clampedDuration)
        }
    }

    fun setDurationSec(durationSec: Float) {
        _state.update { current ->
            val rounded = SoundStickerSpecs.roundToTenth(durationSec)
            val clamped = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = rounded,
                videoDurationMs = current.selectedVideo?.durationMs ?: 0L,
                videoStartSec = current.videoStartSec,
                audioDurationMs = current.selectedAudio?.durationMs ?: 0L,
                audioStartSec = current.audioStartSec,
                loopShortVideo = current.loopShortVideo
            )
            current.copy(durationSec = clamped)
        }
    }

    fun setCropMode(cropMode: StickerCropMode) {
        _state.update { it.copy(cropMode = cropMode) }
    }

    fun setAudioMode(audioMode: StickerAudioMode) {
        _state.update { it.copy(audioMode = audioMode) }
    }

    fun setLoopShortVideo(enabled: Boolean) {
        _state.update { current ->
            val clampedDuration = SoundStickerSpecs.clampDurationSec(
                requestedDurationSec = current.durationSec,
                videoDurationMs = current.selectedVideo?.durationMs ?: 0L,
                videoStartSec = current.videoStartSec,
                audioDurationMs = current.selectedAudio?.durationMs ?: 0L,
                audioStartSec = current.audioStartSec,
                loopShortVideo = enabled
            )
            current.copy(loopShortVideo = enabled, durationSec = clampedDuration)
        }
    }

    fun dismissBanner() {
        _state.update { it.copy(bannerMessage = null, bannerIsError = false) }
    }

    fun removeCreatedSticker(id: String) {
        _state.update { current ->
            current.copy(createdStickers = current.createdStickers.filterNot { it.id == id })
        }
    }

    fun clearCreatedStickers() {
        _state.update { it.copy(createdStickers = emptyList()) }
    }

    fun createSticker(context: Context) {
        val snapshot = _state.value
        val videoClip = snapshot.selectedVideo
        val audioClip = snapshot.selectedAudio
        if (videoClip == null || audioClip == null) {
            _state.update {
                it.copy(
                    bannerMessage = currentStrings().stickerErrorMissingInputs,
                    bannerIsError = true
                )
            }
            return
        }
        if (snapshot.isBuilding || buildJob?.isActive == true) return

        val appContext = context.applicationContext
        ConversionQueueManager.initialize(appContext)
        cancelRequested = false

        _state.update {
            it.copy(
                buildStatus = StickerBuildStatus.PREPARING,
                buildProgress = 0.05f,
                buildSpeedLabel = null,
                bannerMessage = null,
                bannerIsError = false
            )
        }

        buildJob = scope.launch {
            var stagedVideo: File? = null
            var stagedAudio: File? = null
            var stagedOutput: File? = null
            try {
                val videoExt = MediaSaver.sourceExtension(videoClip.displayName).ifEmpty { "mp4" }
                val audioExt = MediaSaver.sourceExtension(audioClip.displayName).ifEmpty { "mp3" }
                stagedVideo = engine.stageUriToCache(
                    context = appContext,
                    sourceUri = videoClip.uri,
                    prefix = "vid",
                    extension = videoExt,
                    isCancelled = { cancelRequested }
                )
                stagedAudio = engine.stageUriToCache(
                    context = appContext,
                    sourceUri = audioClip.uri,
                    prefix = "aud",
                    extension = audioExt,
                    isCancelled = { cancelRequested }
                )

                val stagingDir = File(appContext.cacheDir, "sticker_staging").apply { mkdirs() }
                stagedOutput = File(stagingDir, "out_${System.nanoTime()}.mp4")

                _state.update {
                    it.copy(
                        buildStatus = StickerBuildStatus.ENCODING,
                        buildProgress = 0.1f
                    )
                }

                val videoRemainingSec = SoundStickerSpecs.remainingSec(
                    totalDurationMs = videoClip.durationMs,
                    startSec = snapshot.videoStartSec
                )

                val buildOut = engine.createSoundSticker(
                    stagedVideo = stagedVideo,
                    stagedAudio = stagedAudio,
                    stagedOutput = stagedOutput,
                    videoStartSec = snapshot.videoStartSec,
                    audioStartSec = snapshot.audioStartSec,
                    durationSec = snapshot.durationSec,
                    cropMode = snapshot.cropMode,
                    audioMode = snapshot.audioMode,
                    videoHasAudio = videoClip.hasAudio,
                    loopShortVideo = snapshot.loopShortVideo,
                    videoRemainingSec = videoRemainingSec
                ) { progress, speedText ->
                    _state.update { cur ->
                        if (cur.buildStatus == StickerBuildStatus.ENCODING) {
                            cur.copy(buildProgress = progress, buildSpeedLabel = speedText)
                        } else {
                            cur
                        }
                    }
                }

                _state.update {
                    it.copy(
                        buildStatus = StickerBuildStatus.SAVING,
                        buildProgress = 0.99f,
                        buildSpeedLabel = null
                    )
                }

                val desiredName = SoundStickerSpecs.buildOutputFileName(
                    videoName = videoClip.displayName,
                    audioName = audioClip.displayName
                )
                val destination = ConversionQueueManager.state.value.destination
                val saved = MediaSaver.saveDownloadedMedia(
                    context = appContext,
                    tempFile = stagedOutput,
                    desiredFileName = desiredName,
                    mimeType = "video/mp4",
                    kind = MediaKind.VIDEO,
                    destination = destination
                )

                val previewThumb = engine.extractSquareThumbnailFromFile(stagedOutput, 0L)
                    ?: videoClip.previewBitmap

                val createdItem = CreatedStickerItem(
                    id = UUID.randomUUID().toString(),
                    fileName = saved.pathLabel.substringAfterLast('/'),
                    outputUri = saved.uri,
                    outputPathLabel = saved.pathLabel,
                    sizeBytes = saved.sizeBytes,
                    durationMs = buildOut.durationMs,
                    resolution = buildOut.resolution,
                    previewBitmap = previewThumb
                )

                _state.update { cur ->
                    cur.copy(
                        buildStatus = StickerBuildStatus.COMPLETED,
                        buildProgress = 1f,
                        buildSpeedLabel = null,
                        bannerMessage = currentStrings().stickerBannerCreated(saved.pathLabel),
                        bannerIsError = false,
                        createdStickers = listOf(createdItem) + cur.createdStickers
                    )
                }
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        buildStatus = StickerBuildStatus.CANCELLED,
                        buildProgress = 0f,
                        buildSpeedLabel = null,
                        bannerMessage = currentStrings().stickerBannerCancelled,
                        bannerIsError = false
                    )
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        buildStatus = StickerBuildStatus.FAILED,
                        buildProgress = 0f,
                        buildSpeedLabel = null,
                        bannerMessage = currentStrings().stickerErrorBuildFailed(t.message ?: "Unknown error"),
                        bannerIsError = true
                    )
                }
            } finally {
                stagedVideo?.let { runCatching { it.delete() } }
                stagedAudio?.let { runCatching { it.delete() } }
                stagedOutput?.let { runCatching { it.delete() } }
            }
        }
    }

    fun cancelBuild() {
        cancelRequested = true
        engine.cancelActiveSession()
        buildJob?.cancel()
    }
}
