package com.example.avitomp4converter.sticker

import android.graphics.Bitmap
import android.net.Uri
import java.util.Locale
import kotlin.math.roundToInt

enum class StickerCropMode {
    CENTER_CROP,
    FIT_BLUR,
    FIT_BLACK
}

enum class StickerAudioMode {
    SELECTED_AUDIO_ONLY,
    MIX_WITH_VIDEO
}

enum class StickerBuildStatus {
    IDLE,
    PREPARING,
    ENCODING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class SelectedMediaClip(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val resolution: String? = null,
    val codec: String? = null,
    val hasVideo: Boolean = false,
    val hasAudio: Boolean = false,
    val previewBitmap: Bitmap? = null
)

data class CreatedStickerItem(
    val id: String,
    val fileName: String,
    val outputUri: Uri,
    val outputPathLabel: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val resolution: String,
    val previewBitmap: Bitmap? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class SoundStickerUiState(
    val selectedVideo: SelectedMediaClip? = null,
    val selectedAudio: SelectedMediaClip? = null,
    val isProbingVideo: Boolean = false,
    val isProbingAudio: Boolean = false,
    val videoStartSec: Float = 0f,
    val audioStartSec: Float = 0f,
    val durationSec: Float = SoundStickerSpecs.MAX_DURATION_SEC,
    val cropMode: StickerCropMode = StickerCropMode.CENTER_CROP,
    val audioMode: StickerAudioMode = StickerAudioMode.SELECTED_AUDIO_ONLY,
    val loopShortVideo: Boolean = true,
    val buildStatus: StickerBuildStatus = StickerBuildStatus.IDLE,
    val buildProgress: Float = 0f,
    val buildSpeedLabel: String? = null,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val createdStickers: List<CreatedStickerItem> = emptyList()
) {
    val isBuilding: Boolean
        get() = buildStatus == StickerBuildStatus.PREPARING ||
            buildStatus == StickerBuildStatus.ENCODING ||
            buildStatus == StickerBuildStatus.SAVING

    val canCreate: Boolean
        get() = selectedVideo != null &&
            selectedAudio != null &&
            !isBuilding &&
            !isProbingVideo &&
            !isProbingAudio

    val effectiveMaxDurationSec: Float
        get() = SoundStickerSpecs.maxAllowedDurationSec(
            videoDurationMs = selectedVideo?.durationMs ?: 0L,
            videoStartSec = videoStartSec,
            audioDurationMs = selectedAudio?.durationMs ?: 0L,
            audioStartSec = audioStartSec,
            loopShortVideo = loopShortVideo
        )

    val needsVideoLoopOption: Boolean
        get() {
            val videoMs = selectedVideo?.durationMs ?: return false
            if (videoMs <= 0L) return false
            return SoundStickerSpecs.remainingSec(videoMs, videoStartSec) < SoundStickerSpecs.MAX_DURATION_SEC - 0.05f
        }
}

object SoundStickerSpecs {
    const val MIN_DURATION_SEC = 0.5f
    const val MAX_DURATION_SEC = 5.0f
    const val STATIC_AUDIO_MAX_SEC = 10
    const val CANVAS_SIZE_PX = 512
    const val TARGET_FPS = 25

    fun formatSec(seconds: Float): String =
        String.format(Locale.US, "%.2f", seconds.coerceAtLeast(0f))

    fun roundToTenth(seconds: Float): Float =
        (seconds * 10f).roundToInt() / 10f

    fun maxStartSec(totalDurationMs: Long): Float {
        if (totalDurationMs <= 0L) return 0f
        val maxStart = (totalDurationMs / 1000f) - MIN_DURATION_SEC
        return roundToTenth(maxStart.coerceAtLeast(0f))
    }

    fun clampStartSec(totalDurationMs: Long, requestedStartSec: Float): Float {
        val maxStart = maxStartSec(totalDurationMs)
        return requestedStartSec.coerceIn(0f, maxStart)
    }

    fun remainingSec(totalDurationMs: Long, startSec: Float): Float {
        if (totalDurationMs <= 0L) return MAX_DURATION_SEC
        return ((totalDurationMs / 1000f) - startSec.coerceAtLeast(0f)).coerceAtLeast(0f)
    }

    fun maxAllowedDurationSec(
        videoDurationMs: Long,
        videoStartSec: Float,
        audioDurationMs: Long,
        audioStartSec: Float,
        loopShortVideo: Boolean
    ): Float {
        val audioAvail = if (audioDurationMs > 0L) {
            remainingSec(audioDurationMs, audioStartSec)
        } else {
            MAX_DURATION_SEC
        }
        val videoAvail = if (loopShortVideo || videoDurationMs <= 0L) {
            MAX_DURATION_SEC
        } else {
            remainingSec(videoDurationMs, videoStartSec)
        }
        val minAvail = minOf(MAX_DURATION_SEC, audioAvail, videoAvail)
        return if (minAvail < MIN_DURATION_SEC) {
            minAvail.coerceAtLeast(0.1f)
        } else {
            minAvail.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)
        }
    }

    fun clampDurationSec(
        requestedDurationSec: Float,
        videoDurationMs: Long,
        videoStartSec: Float,
        audioDurationMs: Long,
        audioStartSec: Float,
        loopShortVideo: Boolean
    ): Float {
        val maxAllowed = maxAllowedDurationSec(
            videoDurationMs = videoDurationMs,
            videoStartSec = videoStartSec,
            audioDurationMs = audioDurationMs,
            audioStartSec = audioStartSec,
            loopShortVideo = loopShortVideo
        )
        return if (maxAllowed <= MIN_DURATION_SEC) {
            maxAllowed
        } else {
            requestedDurationSec.coerceIn(MIN_DURATION_SEC, maxAllowed)
        }
    }

    fun buildOutputFileName(videoName: String, audioName: String): String {
        val cleanVideo = sanitizeSegment(videoName.substringBeforeLast('.', videoName), 18)
        val cleanAudio = sanitizeSegment(audioName.substringBeforeLast('.', audioName), 18)
        val parts = listOf(cleanVideo, cleanAudio).filter { it.isNotEmpty() }
        return if (parts.isEmpty()) {
            "wa_sound_sticker.mp4"
        } else {
            "wa_sticker_${parts.joinToString("_")}.mp4"
        }
    }

    private fun sanitizeSegment(raw: String, maxLen: Int): String {
        return raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(maxLen)
    }

    fun buildFfmpegArguments(
        videoPath: String,
        audioPath: String,
        outputPath: String,
        videoStartSec: Float,
        audioStartSec: Float,
        durationSec: Float,
        cropMode: StickerCropMode,
        audioMode: StickerAudioMode,
        videoHasAudio: Boolean,
        loopShortVideo: Boolean,
        videoRemainingSec: Float
    ): Array<String> {
        val safeDur = durationSec.coerceIn(MIN_DURATION_SEC, MAX_DURATION_SEC)
        val durStr = formatSec(safeDur)
        val safeVideoStart = videoStartSec.coerceAtLeast(0f)
        val safeAudioStart = audioStartSec.coerceAtLeast(0f)
        val shouldLoopVideo = loopShortVideo && videoRemainingSec < (safeDur - 0.05f)

        val args = mutableListOf("-y")

        if (shouldLoopVideo) {
            args += listOf("-stream_loop", "-1")
        }
        if (safeVideoStart > 0.01f) {
            args += listOf("-ss", formatSec(safeVideoStart))
        }
        args += listOf("-i", videoPath)

        if (safeAudioStart > 0.01f) {
            args += listOf("-ss", formatSec(safeAudioStart))
        }
        args += listOf("-t", durStr, "-i", audioPath)

        val videoFilter = when (cropMode) {
            StickerCropMode.CENTER_CROP ->
                "[0:v]scale=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX}:force_original_aspect_ratio=increase," +
                    "crop=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX},fps=${TARGET_FPS},setsar=1,format=yuv420p[vout]"

            StickerCropMode.FIT_BLACK ->
                "[0:v]scale=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX}:force_original_aspect_ratio=decrease," +
                    "pad=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX}:(ow-iw)/2:(oh-ih)/2:color=black," +
                    "fps=${TARGET_FPS},setsar=1,format=yuv420p[vout]"

            StickerCropMode.FIT_BLUR ->
                "[0:v]split=2[bg][fg];" +
                    "[bg]scale=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX}:force_original_aspect_ratio=increase," +
                    "crop=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX},boxblur=16:2[bgblur];" +
                    "[fg]scale=${CANVAS_SIZE_PX}:${CANVAS_SIZE_PX}:force_original_aspect_ratio=decrease[fgfit];" +
                    "[bgblur][fgfit]overlay=(W-w)/2:(H-h)/2,fps=${TARGET_FPS},setsar=1,format=yuv420p[vout]"
        }

        val audioFilter = if (audioMode == StickerAudioMode.MIX_WITH_VIDEO && videoHasAudio) {
            "[0:a]atrim=0:$durStr,asetpts=PTS-STARTPTS,volume=0.45[va];" +
                "[1:a]atrim=0:$durStr,asetpts=PTS-STARTPTS,volume=1.0[sa];" +
                "[va][sa]amix=inputs=2:duration=longest:dropout_transition=0,atrim=0:$durStr,aresample=44100[aout]"
        } else {
            "[1:a]atrim=0:$durStr,asetpts=PTS-STARTPTS,aresample=44100[aout]"
        }

        args += listOf("-filter_complex", "$videoFilter;$audioFilter")
        args += listOf(
            "-map", "[vout]",
            "-map", "[aout]",
            "-t", durStr,
            "-c:v", "libx264",
            "-preset", "veryfast",
            "-profile:v", "baseline",
            "-level", "3.1",
            "-crf", "24",
            "-maxrate", "1000k",
            "-bufsize", "2000k",
            "-pix_fmt", "yuv420p",
            "-c:a", "aac",
            "-b:a", "128k",
            "-ac", "2",
            "-ar", "44100",
            "-movflags", "+faststart",
            outputPath
        )
        return args.toTypedArray()
    }
}
