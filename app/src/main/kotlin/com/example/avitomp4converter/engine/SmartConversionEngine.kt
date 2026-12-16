package com.example.avitomp4converter.engine

import android.content.Context
import android.net.Uri
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.FFprobeKit
import com.arthenica.ffmpegkit.ReturnCode
import com.example.avitomp4converter.i18n.AppText
import com.example.avitomp4converter.i18n.EnglishStrings
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.QualityPreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume

data class ProbeSummary(
    val durationMs: Long,
    val videoCodec: String?,
    val pixFmt: String?,
    val audioCodec: String?,
    val resolution: String?,
    val hasAudio: Boolean
)

class SmartConversionEngine {

    @Volatile
    private var currentSession: FFmpegSession? = null

    fun cancelActiveSession() {
        currentSession?.let { session ->
            FFmpegKit.cancel(session.sessionId)
        }
    }

    fun stageInputToCache(
        context: Context,
        sourceUri: Uri,
        itemId: String,
        isCancelled: () -> Boolean,
        sourceExtension: String = "avi"
    ): File {
        val stagingDir = File(context.cacheDir, "avi_staging").apply { mkdirs() }
        val safeExt = sourceExtension.lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .take(5)
            .ifEmpty { "bin" }
        val stagedFile = File(stagingDir, "in_${itemId}.$safeExt")

        context.contentResolver.openInputStream(sourceUri)?.use { input ->
            FileOutputStream(stagedFile).use { output ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    if (isCancelled()) {
                        throw CancellationException("Cancelled while staging input file")
                    }
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IllegalArgumentException("Cannot read selected file. Please re-select the file.")

        if (stagedFile.length() == 0L) {
            throw IllegalArgumentException("Selected video file is empty (0 bytes).")
        }
        return stagedFile
    }

    fun probeFile(stagedInput: File): ProbeSummary {
        val session = FFprobeKit.getMediaInformation(stagedInput.absolutePath)
        val info = session.mediaInformation ?: return ProbeSummary(
            durationMs = 0L,
            videoCodec = null,
            pixFmt = null,
            audioCodec = null,
            resolution = null,
            hasAudio = true
        )

        val streams = info.streams.orEmpty()
        val videoStream = streams.firstOrNull { it.type?.equals("video", ignoreCase = true) == true }
        val audioStream = streams.firstOrNull { it.type?.equals("audio", ignoreCase = true) == true }

        val formatDurationSec = info.duration?.toDoubleOrNull()
        val streamDurationSec = videoStream?.getStringProperty("duration")?.toDoubleOrNull()
        val durationMs = (((formatDurationSec ?: streamDurationSec) ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)

        val width = videoStream?.width
        val height = videoStream?.height
        val res = if (width != null && height != null && width > 0 && height > 0) {
            "${width}x${height}"
        } else {
            null
        }

        return ProbeSummary(
            durationMs = durationMs,
            videoCodec = videoStream?.codec?.lowercase(Locale.ROOT),
            pixFmt = videoStream?.format?.lowercase(Locale.ROOT),
            audioCodec = audioStream?.codec?.lowercase(Locale.ROOT),
            resolution = res,
            hasAudio = audioStream != null
        )
    }

    suspend fun convertStagedAviToMp4(
        stagedInput: File,
        stagedOutput: File,
        probe: ProbeSummary,
        mode: ConversionMode,
        preset: QualityPreset,
        strings: AppText = EnglishStrings,
        onStrategyChosen: (String) -> Unit,
        onProgress: (progress: Float, speedText: String?) -> Unit
    ) {
        val canCopyVideo = mode == ConversionMode.SMART &&
            probe.videoCodec in setOf("h264", "avc1", "hevc", "h265") &&
            (probe.pixFmt == null || probe.pixFmt == "yuv420p" || probe.pixFmt == "yuvj420p")

        val canCopyAudio = !probe.hasAudio || probe.audioCodec in setOf("aac", "mp3")

        if (canCopyVideo) {
            val fastBadge = if (!probe.hasAudio || canCopyAudio) {
                strings.badgeLosslessCopy
            } else {
                strings.badgeVideoCopyAac
            }
            onStrategyChosen(fastBadge)

            val remuxArgs = buildRemuxArguments(
                inputPath = stagedInput.absolutePath,
                outputPath = stagedOutput.absolutePath,
                probe = probe,
                canCopyAudio = canCopyAudio,
                audioBitrate = preset.audioBitrate
            )

            val remuxOutcome = runFfmpegSuspend(
                args = remuxArgs,
                durationMs = probe.durationMs,
                onProgress = onProgress
            )

            if (remuxOutcome.isSuccess && stagedOutput.exists() && stagedOutput.length() > 0L) {
                return
            }
            // If fast copy fails due to non-standard AVI timestamps/packets, clean up & auto-fallback to H.264 re-encode!
            runCatching { stagedOutput.delete() }
        }

        onStrategyChosen(strings.badgeH264Encode(preset))
        val encodeArgs = buildEncodeArguments(
            inputPath = stagedInput.absolutePath,
            outputPath = stagedOutput.absolutePath,
            probe = probe,
            preset = preset
        )

        val encodeOutcome = runFfmpegSuspend(
            args = encodeArgs,
            durationMs = probe.durationMs,
            onProgress = onProgress
        )

        if (!encodeOutcome.isSuccess || !stagedOutput.exists() || stagedOutput.length() == 0L) {
            throw IllegalStateException(encodeOutcome.errorSummary ?: "FFmpeg conversion failed")
        }
    }

    /**
     * Extracts the first audio track of a video (MP4, MKV, AVI, MOV, 3GP, WEBM...) into an MP3 file.
     * - Source audio already MP3  -> lossless stream copy (instant)
     * - Anything else (AAC, AC3, Opus, PCM...) -> LAME MP3 encode at the preset bitrate
     */
    suspend fun convertStagedToMp3(
        stagedInput: File,
        stagedOutput: File,
        probe: ProbeSummary,
        preset: QualityPreset,
        strings: AppText = EnglishStrings,
        onStrategyChosen: (String) -> Unit,
        onProgress: (progress: Float, speedText: String?) -> Unit
    ) {
        if (!probe.hasAudio) {
            throw IllegalStateException(strings.errorNoAudioTrack)
        }

        if (probe.audioCodec == "mp3") {
            onStrategyChosen(strings.badgeMp3Copy)
            val copyOutcome = runFfmpegSuspend(
                args = buildMp3Arguments(stagedInput.absolutePath, stagedOutput.absolutePath, copy = true, bitrate = preset.mp3Bitrate),
                durationMs = probe.durationMs,
                onProgress = onProgress
            )
            if (copyOutcome.isSuccess && stagedOutput.exists() && stagedOutput.length() > 0L) {
                return
            }
            runCatching { stagedOutput.delete() }
        }

        onStrategyChosen(strings.badgeMp3Encode(preset))
        val encodeOutcome = runFfmpegSuspend(
            args = buildMp3Arguments(stagedInput.absolutePath, stagedOutput.absolutePath, copy = false, bitrate = preset.mp3Bitrate),
            durationMs = probe.durationMs,
            onProgress = onProgress
        )
        if (!encodeOutcome.isSuccess || !stagedOutput.exists() || stagedOutput.length() == 0L) {
            throw IllegalStateException(encodeOutcome.errorSummary ?: "MP3 conversion failed")
        }
    }

    private fun buildMp3Arguments(
        inputPath: String,
        outputPath: String,
        copy: Boolean,
        bitrate: String
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-i", inputPath,
            "-map", "0:a:0",
            "-vn", "-sn", "-dn",
            "-map_metadata", "0"
        )
        if (copy) {
            args += listOf("-c:a", "copy")
        } else {
            args += listOf("-c:a", "libmp3lame", "-b:a", bitrate)
        }
        args += listOf("-id3v2_version", "3", "-f", "mp3", outputPath)
        return args.toTypedArray()
    }

    private fun buildRemuxArguments(
        inputPath: String,
        outputPath: String,
        probe: ProbeSummary,
        canCopyAudio: Boolean,
        audioBitrate: String
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-fflags", "+genpts",
            "-i", inputPath,
            "-map", "0:v:0"
        )
        if (probe.hasAudio) {
            args += listOf("-map", "0:a:0?")
        }
        args += listOf("-c:v", "copy")
        if (probe.videoCodec in setOf("hevc", "h265")) {
            args += listOf("-tag:v", "hvc1")
        }

        if (!probe.hasAudio) {
            args += "-an"
        } else if (canCopyAudio) {
            args += listOf("-c:a", "copy")
            if (probe.audioCodec == "aac") {
                args += listOf("-bsf:a", "aac_adtstoasc")
            }
        } else {
            args += listOf("-c:a", "aac", "-b:a", audioBitrate, "-ac", "2")
        }

        args += listOf("-movflags", "+faststart", outputPath)
        return args.toTypedArray()
    }

    private fun buildEncodeArguments(
        inputPath: String,
        outputPath: String,
        probe: ProbeSummary,
        preset: QualityPreset
    ): Array<String> {
        val args = mutableListOf(
            "-y",
            "-fflags", "+genpts",
            "-i", inputPath,
            "-map", "0:v:0"
        )
        if (probe.hasAudio) {
            args += listOf("-map", "0:a:0?")
        }

        // Enforce even dimensions and yuv420p so Honor 90 hardware decoder, Gallery & social apps play 100% of files
        args += listOf(
            "-vf", "scale=trunc(iw/2)*2:trunc(ih/2)*2,format=yuv420p",
            "-c:v", "libx264",
            "-preset", "veryfast",
            "-crf", preset.crf.toString()
        )

        if (probe.hasAudio) {
            args += listOf("-c:a", "aac", "-b:a", preset.audioBitrate, "-ac", "2")
        } else {
            args += "-an"
        }

        args += listOf("-movflags", "+faststart", outputPath)
        return args.toTypedArray()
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
                            cont.cancel(CancellationException("Conversion cancelled"))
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
                            ?.takeLast(3)
                            ?.joinToString(" | ")
                            ?.take(220)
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
            { /* log callback handled via session logs on error */ },
            { statistics ->
                val encodedTimeMs = statistics.time
                val progress = if (durationMs > 0L && encodedTimeMs > 0.0) {
                    (encodedTimeMs / durationMs.toDouble()).toFloat().coerceIn(0.02f, 0.99f)
                } else {
                    0.15f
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
