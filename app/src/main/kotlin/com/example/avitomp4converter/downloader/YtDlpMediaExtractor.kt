package com.example.avitomp4converter.downloader

import android.content.Context
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

object YtDlpMediaExtractor {

    private val initMutex = Mutex()

    @Volatile
    private var initialized: Boolean = false

    private val activeFfmpegSessions = ConcurrentHashMap<String, Long>()

    suspend fun ensureInitialized(context: Context) {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().init(context.applicationContext)
                initialized = true
            }
        }
    }

    suspend fun analyzeUrl(context: Context, url: String): AnalyzedMedia? {
        ensureInitialized(context)
        return withContext(Dispatchers.IO) {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--socket-timeout", "20")
            }
            val info: VideoInfo = YoutubeDL.getInstance().getInfo(request)
            mapVideoInfo(url, info)
        }
    }

    private fun mapVideoInfo(sourceUrl: String, info: VideoInfo): AnalyzedMedia? {
        val rawFormats = info.formats.orEmpty().filterNotNull()
        val usableFormats = rawFormats.filter { fmt ->
            val ext = fmt.ext.orEmpty().lowercase(Locale.ROOT)
            val note = fmt.formatNote.orEmpty().lowercase(Locale.ROOT)
            val fid = fmt.formatId.orEmpty().lowercase(Locale.ROOT)
            ext != "mhtml" &&
                !note.contains("storyboard") &&
                !note.contains("drm") &&
                !fid.startsWith("sb")
        }

        val options = mutableListOf<DownloadOption>()

        val progressiveVideo = usableFormats.filter { fmt ->
            val vcodec = fmt.vcodec.orEmpty().lowercase(Locale.ROOT)
            val acodec = fmt.acodec.orEmpty().lowercase(Locale.ROOT)
            vcodec.isNotEmpty() && vcodec != "none" &&
                acodec.isNotEmpty() && acodec != "none"
        }

        val videoOnly = usableFormats.filter { fmt ->
            val vcodec = fmt.vcodec.orEmpty().lowercase(Locale.ROOT)
            val acodec = fmt.acodec.orEmpty().lowercase(Locale.ROOT)
            vcodec.isNotEmpty() && vcodec != "none" &&
                (acodec.isEmpty() || acodec == "none")
        }

        val audioOnly = usableFormats.filter { fmt ->
            val vcodec = fmt.vcodec.orEmpty().lowercase(Locale.ROOT)
            val acodec = fmt.acodec.orEmpty().lowercase(Locale.ROOT)
            (vcodec.isEmpty() || vcodec == "none") &&
                acodec.isNotEmpty() && acodec != "none"
        }

        val bestM4aAudio = audioOnly
            .filter { it.ext.equals("m4a", ignoreCase = true) || it.acodec.orEmpty().contains("mp4a", ignoreCase = true) }
            .maxByOrNull { it.abr }
            ?: audioOnly.maxByOrNull { it.abr }

        // Group progressive formats by height, preferring mp4
        val progressiveByHeight = progressiveVideo
            .groupBy { it.height }
            .mapNotNull { (height, group) ->
                if (height <= 0 && progressiveVideo.size > 1) return@mapNotNull null
                group.sortedWith(
                    compareByDescending<VideoFormat> { it.ext.equals("mp4", ignoreCase = true) }
                        .thenByDescending { it.tbr }
                ).firstOrNull()
            }
            .sortedByDescending { it.height }

        val coveredHeights = mutableSetOf<Int>()
        for (fmt in progressiveByHeight) {
            val h = fmt.height
            if (h > 0) coveredHeights += h
            val ext = fmt.ext?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: "mp4"
            val qLabel = if (h > 0) "${h}p" else (fmt.formatNote?.takeIf { it.isNotBlank() } ?: ext.uppercase(Locale.ROOT))
            val res = if (fmt.width > 0 && fmt.height > 0) "${fmt.width}x${fmt.height}" else null
            val size = fmt.fileSize.takeIf { it > 0L }
            options += DownloadOption(
                id = "yt_prog_${fmt.formatId}",
                kind = MediaKind.VIDEO,
                label = "$qLabel ${ext.uppercase(Locale.ROOT)}",
                detail = buildString {
                    append(ext.uppercase(Locale.ROOT))
                    if (res != null) append(" • $res")
                    if (fmt.fps > 30) append(" • ${fmt.fps}fps")
                },
                extension = ext,
                mimeType = if (ext == "webm") "video/webm" else "video/mp4",
                fileSizeBytes = size,
                resolution = res,
                formatId = fmt.formatId,
                strategy = DownloadStrategy.YTDLP_SINGLE
            )
        }

        // Add merged high-res DASH options (e.g., 1080p, 1440p, 2160p, 720p) when not covered progressively
        if (bestM4aAudio != null) {
            val videoOnlyByHeight = videoOnly
                .filter { it.height >= 360 && it.height !in coveredHeights }
                .groupBy { it.height }
                .mapValues { (_, group) ->
                    group.sortedWith(
                        compareByDescending<VideoFormat> { it.ext.equals("mp4", ignoreCase = true) }
                            .thenByDescending { it.vcodec.orEmpty().startsWith("avc1", ignoreCase = true) }
                            .thenByDescending { it.tbr }
                    ).first()
                }
                .entries
                .sortedByDescending { it.key }
                .take(5)

            for ((height, vFmt) in videoOnlyByHeight) {
                val res = if (vFmt.width > 0 && vFmt.height > 0) "${vFmt.width}x${vFmt.height}" else null
                val combinedSize = if (vFmt.fileSize > 0L && bestM4aAudio.fileSize > 0L) {
                    vFmt.fileSize + bestM4aAudio.fileSize
                } else {
                    vFmt.fileSize.takeIf { it > 0L }
                }
                options += DownloadOption(
                    id = "yt_merge_${vFmt.formatId}_${bestM4aAudio.formatId}",
                    kind = MediaKind.VIDEO,
                    label = "${height}p MP4 (HD)",
                    detail = buildString {
                        append("MP4")
                        if (res != null) append(" • $res")
                        if (vFmt.fps > 30) append(" • ${vFmt.fps}fps")
                    },
                    extension = "mp4",
                    mimeType = "video/mp4",
                    fileSizeBytes = combinedSize,
                    resolution = res,
                    videoFormatId = vFmt.formatId,
                    audioFormatId = bestM4aAudio.formatId,
                    strategy = DownloadStrategy.YTDLP_MERGE_FFMPEG
                )
            }
        }

        // Fallback if platform exposed only uncategorized formats or a single direct url
        if (options.isEmpty()) {
            val fallbackFmt = usableFormats.lastOrNull()
            val direct = info.url?.takeIf { it.startsWith("https://") } ?: fallbackFmt?.url?.takeIf { it.startsWith("https://") }
            val ext = info.ext?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: "mp4"
            if (fallbackFmt != null && !fallbackFmt.formatId.isNullOrBlank()) {
                options += DownloadOption(
                    id = "yt_best_${fallbackFmt.formatId}",
                    kind = MediaKind.VIDEO,
                    label = "Best Quality (${ext.uppercase(Locale.ROOT)})",
                    detail = ext.uppercase(Locale.ROOT),
                    extension = ext,
                    mimeType = if (ext == "webm") "video/webm" else "video/mp4",
                    fileSizeBytes = fallbackFmt.fileSize.takeIf { it > 0L },
                    formatId = fallbackFmt.formatId,
                    strategy = DownloadStrategy.YTDLP_SINGLE
                )
            } else if (direct != null) {
                options += DownloadOption(
                    id = "yt_direct",
                    kind = MediaKind.VIDEO,
                    label = "Best Quality (${ext.uppercase(Locale.ROOT)})",
                    detail = ext.uppercase(Locale.ROOT),
                    extension = ext,
                    mimeType = "video/mp4",
                    directUrl = direct,
                    strategy = DownloadStrategy.DIRECT_HTTP
                )
            }
        }

        // Sort video options cleanly by height descending and tag best <= 1080p MP4 as recommended
        val sortedVideos = options
            .filter { it.kind == MediaKind.VIDEO }
            .sortedByDescending { parseHeight(it.resolution, it.label) }
            .toMutableList()

        if (sortedVideos.isNotEmpty()) {
            val recIndex = sortedVideos.indexOfFirst {
                it.extension == "mp4" && parseHeight(it.resolution, it.label) in 480..1080
            }.takeIf { it >= 0 } ?: 0
            sortedVideos[recIndex] = sortedVideos[recIndex].copy(isRecommended = true)
        }

        val finalOptions = mutableListOf<DownloadOption>()
        finalOptions += sortedVideos

        // Audio extraction / direct audio options if there is audio or video present
        if (bestM4aAudio != null || sortedVideos.isNotEmpty()) {
            val audioFmtId = bestM4aAudio?.formatId ?: "bestaudio/best"
            finalOptions += DownloadOption(
                id = "yt_mp3",
                kind = MediaKind.AUDIO,
                label = "MP3 (192 kbps)",
                detail = "MP3 • 192 kbps",
                extension = "mp3",
                mimeType = "audio/mpeg",
                fileSizeBytes = bestM4aAudio?.fileSize?.takeIf { it > 0L },
                audioFormatId = audioFmtId,
                strategy = DownloadStrategy.YTDLP_AUDIO_MP3
            )
            if (bestM4aAudio != null && !bestM4aAudio.formatId.isNullOrBlank()) {
                val aExt = bestM4aAudio.ext?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() } ?: "m4a"
                finalOptions += DownloadOption(
                    id = "yt_audio_${bestM4aAudio.formatId}",
                    kind = MediaKind.AUDIO,
                    label = "${aExt.uppercase(Locale.ROOT)} Audio",
                    detail = buildString {
                        append(aExt.uppercase(Locale.ROOT))
                        if (bestM4aAudio.abr > 0) append(" • ${bestM4aAudio.abr} kbps")
                    },
                    extension = aExt,
                    mimeType = if (aExt == "m4a") "audio/mp4" else "audio/webm",
                    fileSizeBytes = bestM4aAudio.fileSize.takeIf { it > 0L },
                    formatId = bestM4aAudio.formatId,
                    strategy = DownloadStrategy.YTDLP_SINGLE
                )
            }
        }

        // Cover / Thumbnail image option
        val thumbUrl = info.thumbnail?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
        if (thumbUrl != null) {
            finalOptions += DownloadOption(
                id = "yt_thumb",
                kind = MediaKind.IMAGE,
                label = "HD Thumbnail",
                detail = "JPG",
                extension = "jpg",
                mimeType = "image/jpeg",
                directUrl = thumbUrl,
                previewImageUrl = thumbUrl,
                strategy = DownloadStrategy.DIRECT_HTTP
            )
        }

        if (finalOptions.isEmpty()) return null

        return AnalyzedMedia(
            sourceUrl = sourceUrl,
            normalizedUrl = sourceUrl,
            platformName = UrlSanitizer.detectPlatform(sourceUrl),
            title = info.title?.takeIf { it.isNotBlank() } ?: "Media",
            author = info.uploader?.takeIf { it.isNotBlank() },
            durationSec = info.duration.toLong().takeIf { it > 0L },
            thumbnailUrl = thumbUrl,
            options = finalOptions
        )
    }

    suspend fun downloadSingle(
        context: Context,
        url: String,
        formatId: String?,
        outputFile: File,
        processId: String,
        onProgress: (Float, String?) -> Unit
    ) {
        ensureInitialized(context)
        withContext(Dispatchers.IO) {
            val request = YoutubeDLRequest(url).apply {
                addOption("--no-playlist")
                addOption("--no-part")
                addOption("--no-mtime")
                addOption("--no-warnings")
                if (!formatId.isNullOrBlank()) {
                    addOption("-f", formatId)
                }
                addOption("-o", outputFile.absolutePath)
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, _ ->
                val pct = (progress / 100f).coerceIn(0f, 1f)
                val eta = if (etaInSeconds > 0) "${etaInSeconds}s" else null
                onProgress(pct, eta)
            }

            if (!outputFile.exists() || outputFile.length() == 0L) {
                throw IllegalStateException("Downloaded file is empty")
            }
        }
    }

    suspend fun downloadAndMergeWithFfmpeg(
        context: Context,
        url: String,
        videoFormatId: String,
        audioFormatId: String,
        stagingDir: File,
        finalMp4File: File,
        processId: String,
        onProgress: (Float, String?) -> Unit,
        onMergingStage: () -> Unit
    ) {
        ensureInitialized(context)
        val tempVideo = File(stagingDir, "${processId}_v.mp4")
        val tempAudio = File(stagingDir, "${processId}_a.m4a")
        try {
            downloadSingle(
                context = context,
                url = url,
                formatId = videoFormatId,
                outputFile = tempVideo,
                processId = "${processId}_v",
                onProgress = { p, eta -> onProgress((p * 0.65f).coerceIn(0.02f, 0.65f), eta) }
            )
            downloadSingle(
                context = context,
                url = url,
                formatId = audioFormatId,
                outputFile = tempAudio,
                processId = "${processId}_a",
                onProgress = { p, eta -> onProgress(0.65f + (p * 0.20f).coerceIn(0f, 0.20f), eta) }
            )

            onMergingStage()
            onProgress(0.88f, null)

            val copySuccess = runFfmpegSuspend(
                processId = processId,
                args = arrayOf(
                    "-y",
                    "-i", tempVideo.absolutePath,
                    "-i", tempAudio.absolutePath,
                    "-map", "0:v:0",
                    "-map", "1:a:0",
                    "-c:v", "copy",
                    "-c:a", "aac",
                    "-b:a", "192k",
                    "-movflags", "+faststart",
                    finalMp4File.absolutePath
                )
            )

            if (!copySuccess || !finalMp4File.exists() || finalMp4File.length() == 0L) {
                runCatching { finalMp4File.delete() }
                val reencodeSuccess = runFfmpegSuspend(
                    processId = processId,
                    args = arrayOf(
                        "-y",
                        "-i", tempVideo.absolutePath,
                        "-i", tempAudio.absolutePath,
                        "-map", "0:v:0",
                        "-map", "1:a:0",
                        "-c:v", "libx264",
                        "-preset", "veryfast",
                        "-crf", "23",
                        "-pix_fmt", "yuv420p",
                        "-c:a", "aac",
                        "-b:a", "192k",
                        "-movflags", "+faststart",
                        finalMp4File.absolutePath
                    )
                )
                if (!reencodeSuccess || !finalMp4File.exists() || finalMp4File.length() == 0L) {
                    throw IllegalStateException("FFmpeg merge failed")
                }
            }
        } finally {
            runCatching { tempVideo.delete() }
            runCatching { tempAudio.delete() }
        }
    }

    suspend fun downloadAsMp3(
        context: Context,
        url: String,
        audioFormatId: String?,
        stagingDir: File,
        finalMp3File: File,
        processId: String,
        onProgress: (Float, String?) -> Unit,
        onProcessingStage: () -> Unit
    ) {
        ensureInitialized(context)
        val tempAudio = File(stagingDir, "${processId}_raw.m4a")
        try {
            downloadSingle(
                context = context,
                url = url,
                formatId = audioFormatId ?: "bestaudio/best",
                outputFile = tempAudio,
                processId = "${processId}_a",
                onProgress = { p, eta -> onProgress((p * 0.72f).coerceIn(0.02f, 0.72f), eta) }
            )

            onProcessingStage()
            onProgress(0.80f, null)

            val ok = runFfmpegSuspend(
                processId = processId,
                args = arrayOf(
                    "-y",
                    "-i", tempAudio.absolutePath,
                    "-vn",
                    "-c:a", "libmp3lame",
                    "-b:a", "192k",
                    "-id3v2_version", "3",
                    finalMp3File.absolutePath
                )
            )
            if (!ok || !finalMp3File.exists() || finalMp3File.length() == 0L) {
                throw IllegalStateException("MP3 conversion failed")
            }
        } finally {
            runCatching { tempAudio.delete() }
        }
    }

    suspend fun remuxHlsToMp4(
        hlsUrl: String,
        finalMp4File: File,
        processId: String
    ) {
        val ok = runFfmpegSuspend(
            processId = processId,
            args = arrayOf(
                "-y",
                "-i", hlsUrl,
                "-c", "copy",
                "-bsf:a", "aac_adtstoasc",
                "-movflags", "+faststart",
                finalMp4File.absolutePath
            )
        )
        if (!ok || !finalMp4File.exists() || finalMp4File.length() == 0L) {
            throw IllegalStateException("HLS download failed")
        }
    }

    fun cancelProcess(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
        runCatching { YoutubeDL.getInstance().destroyProcessById("${processId}_v") }
        runCatching { YoutubeDL.getInstance().destroyProcessById("${processId}_a") }
        activeFfmpegSessions.remove(processId)?.let { sessionId ->
            runCatching { FFmpegKit.cancel(sessionId) }
        }
    }

    suspend fun updateEngine(context: Context): YoutubeDL.UpdateStatus? {
        ensureInitialized(context)
        return withContext(Dispatchers.IO) {
            YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
        }
    }

    private suspend fun runFfmpegSuspend(
        processId: String,
        args: Array<String>
    ): Boolean = suspendCancellableCoroutine { cont ->
        val session = FFmpegKit.executeWithArgumentsAsync(
            args,
            { finished ->
                activeFfmpegSessions.remove(processId)
                val rc = finished.returnCode
                when {
                    ReturnCode.isCancel(rc) -> {
                        if (cont.isActive) cont.cancel(CancellationException("Cancelled"))
                    }
                    ReturnCode.isSuccess(rc) -> {
                        if (cont.isActive) cont.resume(true)
                    }
                    else -> {
                        if (cont.isActive) cont.resume(false)
                    }
                }
            },
            { /* logs unused */ },
            { /* stats unused */ }
        )
        activeFfmpegSessions[processId] = session.sessionId
        cont.invokeOnCancellation {
            activeFfmpegSessions.remove(processId)
            FFmpegKit.cancel(session.sessionId)
        }
    }

    private fun parseHeight(resolution: String?, label: String): Int {
        val fromRes = resolution?.substringAfter('x')?.toIntOrNull()
        if (fromRes != null && fromRes > 0) return fromRes
        val match = Regex("""(\d{3,4})p""").find(label)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }
}
