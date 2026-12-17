package com.example.avitomp4converter.sticker

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.min

data class StickerProbeInfo(
    val durationMs: Long,
    val videoCodec: String?,
    val audioCodec: String?,
    val resolution: String?,
    val hasVideo: Boolean,
    val hasAudio: Boolean
)

data class StickerBuildOutput(
    val durationMs: Long,
    val resolution: String,
    val sizeBytes: Long
)

class SoundStickerEngine {

    @Volatile
    private var currentSession: FFmpegSession? = null

    fun cancelActiveSession() {
        currentSession?.let { session ->
            FFmpegKit.cancel(session.sessionId)
        }
    }

    fun stageUriToCache(
        context: Context,
        sourceUri: Uri,
        prefix: String,
        extension: String,
        isCancelled: () -> Boolean = { false }
    ): File {
        val stagingDir = File(context.cacheDir, "sticker_staging").apply { mkdirs() }
        val safeExt = extension.lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .take(6)
            .ifEmpty { "bin" }
        val stagedFile = File(stagingDir, "${prefix}_${System.nanoTime()}.$safeExt")

        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(stagedFile).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    if (isCancelled()) {
                        throw CancellationException("Cancelled while staging media")
                    }
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IllegalArgumentException("Cannot read selected file.")

        if (stagedFile.length() == 0L) {
            runCatching { stagedFile.delete() }
            throw IllegalArgumentException("Selected file is empty (0 bytes).")
        }
        return stagedFile
    }

    fun probeMedia(file: File): StickerProbeInfo {
        val session = FFprobeKit.getMediaInformation(file.absolutePath)
        val info = session.mediaInformation ?: return StickerProbeInfo(
            durationMs = 0L,
            videoCodec = null,
            audioCodec = null,
            resolution = null,
            hasVideo = false,
            hasAudio = false
        )

        val streams = info.streams.orEmpty()
        val videoStream = streams.firstOrNull {
            it.type?.equals("video", ignoreCase = true) == true &&
                it.codec?.lowercase(Locale.ROOT) !in setOf("mjpeg", "png", "bmp")
        } ?: streams.firstOrNull { it.type?.equals("video", ignoreCase = true) == true }
        val audioStream = streams.firstOrNull { it.type?.equals("audio", ignoreCase = true) == true }

        val formatDurationSec = info.duration?.toDoubleOrNull()
        val videoDurationSec = videoStream?.getStringProperty("duration")?.toDoubleOrNull()
        val audioDurationSec = audioStream?.getStringProperty("duration")?.toDoubleOrNull()
        val resolvedSec = formatDurationSec ?: videoDurationSec ?: audioDurationSec ?: 0.0
        val durationMs = (resolvedSec * 1000.0).toLong().coerceAtLeast(0L)

        val width = videoStream?.width
        val height = videoStream?.height
        val res = if (width != null && height != null && width > 0 && height > 0) {
            "${width}x${height}"
        } else {
            null
        }

        return StickerProbeInfo(
            durationMs = durationMs,
            videoCodec = videoStream?.codec?.lowercase(Locale.ROOT),
            audioCodec = audioStream?.codec?.lowercase(Locale.ROOT),
            resolution = res,
            hasVideo = videoStream != null,
            hasAudio = audioStream != null
        )
    }

    fun extractSquareThumbnail(context: Context, uri: Uri, timeUs: Long = 0L): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            cropAndScaleSquare(raw, 256)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun extractSquareThumbnailFromFile(file: File, timeUs: Long = 0L): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            cropAndScaleSquare(raw, 256)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun cropAndScaleSquare(source: Bitmap, sizePx: Int): Bitmap {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val x = ((source.width - side) / 2).coerceAtLeast(0)
        val y = ((source.height - side) / 2).coerceAtLeast(0)
        val cropped = if (source.width == side && source.height == side) {
            source
        } else {
            Bitmap.createBitmap(source, x, y, side, side)
        }
        val scaled = if (cropped.width == sizePx && cropped.height == sizePx) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
        }
        if (cropped !== source && cropped !== scaled) {
            cropped.recycle()
        }
        if (source !== scaled && source !== cropped) {
            source.recycle()
        }
        return scaled
    }

    suspend fun createSoundSticker(
        stagedVideo: File,
        stagedAudio: File,
        stagedOutput: File,
        videoStartSec: Float,
        audioStartSec: Float,
        durationSec: Float,
        cropMode: StickerCropMode,
        audioMode: StickerAudioMode,
        videoHasAudio: Boolean,
        loopShortVideo: Boolean,
        videoRemainingSec: Float,
        onProgress: (progress: Float, speedText: String?) -> Unit
    ): StickerBuildOutput {
        val safeDur = durationSec.coerceIn(SoundStickerSpecs.MIN_DURATION_SEC, SoundStickerSpecs.MAX_DURATION_SEC)
        val targetMs = (safeDur * 1000f).toLong().coerceAtLeast(500L)

        val args = SoundStickerSpecs.buildFfmpegArguments(
            videoPath = stagedVideo.absolutePath,
            audioPath = stagedAudio.absolutePath,
            outputPath = stagedOutput.absolutePath,
            videoStartSec = videoStartSec,
            audioStartSec = audioStartSec,
            durationSec = safeDur,
            cropMode = cropMode,
            audioMode = audioMode,
            videoHasAudio = videoHasAudio,
            loopShortVideo = loopShortVideo,
            videoRemainingSec = videoRemainingSec
        )

        val outcome = runFfmpegSuspend(
            args = args,
            durationMs = targetMs,
            onProgress = onProgress
        )

        if (!outcome.isSuccess || !stagedOutput.exists() || stagedOutput.length() == 0L) {
            throw IllegalStateException(outcome.errorSummary ?: "Sound sticker encoding failed")
        }

        val outProbe = probeMedia(stagedOutput)
        return StickerBuildOutput(
            durationMs = outProbe.durationMs.takeIf { it > 0L } ?: targetMs,
            resolution = outProbe.resolution ?: "${SoundStickerSpecs.CANVAS_SIZE_PX}x${SoundStickerSpecs.CANVAS_SIZE_PX}",
            sizeBytes = stagedOutput.length()
        )
    }

    private data class FfmpegOutcome(
        val isSuccess: Boolean,
        val errorSummary: String? = null
    )

    private suspend fun runFfmpegSuspend(
        args: Array<String>,
        durationMs: Long,
        onProgress: (Float, String?) -> Unit
    ): FfmpegOutcome = suspendCancellableCoroutine { cont ->
        val session = FFmpegKit.executeWithArgumentsAsync(
            args,
            { finishedSession ->
                currentSession = null
                val rc = finishedSession.returnCode
                when {
                    ReturnCode.isCancel(rc) -> {
                        if (cont.isActive) {
                            cont.cancel(CancellationException("Sticker build cancelled"))
                        }
                    }

                    ReturnCode.isSuccess(rc) -> {
                        if (cont.isActive) {
                            cont.resume(FfmpegOutcome(isSuccess = true))
                        }
                    }

                    else -> {
                        val tailLog = finishedSession.allLogsAsString
                            ?.lineSequence()
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.toList()
                            ?.takeLast(4)
                            ?.joinToString(" | ")
                            ?.take(240)
                        if (cont.isActive) {
                            cont.resume(
                                FfmpegOutcome(
                                    isSuccess = false,
                                    errorSummary = tailLog ?: "Encoding failed (code ${rc?.value})"
                                )
                            )
                        }
                    }
                }
            },
            { /* logs captured via finishedSession */ },
            { statistics ->
                val encodedTimeMs = statistics.time
                val progress = if (durationMs > 0L && encodedTimeMs > 0.0) {
                    (encodedTimeMs / durationMs.toDouble()).toFloat().coerceIn(0.05f, 0.98f)
                } else {
                    0.2f
                }
                val speed = statistics.speed
                val speedLabel = if (speed > 0.01) {
                    String.format(Locale.US, "%.1fx", speed)
                } else {
                    null
                }
                onProgress(progress, speedLabel)
            }
        )
        currentSession = session

        cont.invokeOnCancellation {
            FFmpegKit.cancel(session.sessionId)
            currentSession = null
        }
    }
}
