package com.example.avitomp4converter.downloader

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaLinkAnalyzer {

    suspend fun analyze(context: Context, rawInput: String): AnalyzedMedia {
        val normalized = UrlSanitizer.normalizeUrl(rawInput)
            ?: throw InvalidLinkException()

        return withContext(Dispatchers.IO) {
            // 1. Direct media link (mp4/jpg/png/webp/gif/mp3/m3u8)
            WebMediaExtractor.probeDirectMedia(normalized)?.let { return@withContext it }

            val platform = UrlSanitizer.detectPlatform(normalized)

            // 2. X / Twitter: fxtwitter handles photos, multi-photo tweets, and videos cleanly
            if (platform == "X (Twitter)") {
                WebMediaExtractor.extractTwitterMedia(normalized)?.let { return@withContext it }
            }

            // 3. Reddit: JSON API handles galleries, images, and reddit_video
            var redditPartial: AnalyzedMedia? = null
            if (platform == "Reddit") {
                redditPartial = runCatching { WebMediaExtractor.extractRedditMedia(normalized) }.getOrNull()
                if (redditPartial != null && redditPartial.options.none { it.kind == MediaKind.VIDEO }) {
                    return@withContext redditPartial
                }
            }

            // 4. Primary universal video/audio extractor (yt-dlp: YouTube, TikTok, Instagram Reels, Facebook, Vimeo, etc.)
            var ytDlpError: Throwable? = null
            val ytResult = try {
                YtDlpMediaExtractor.analyzeUrl(context, normalized)
            } catch (t: Throwable) {
                ytDlpError = t
                null
            }
            if (ytResult != null && ytResult.options.isNotEmpty()) {
                return@withContext ytResult
            }

            if (redditPartial != null && redditPartial.options.isNotEmpty()) {
                return@withContext redditPartial
            }

            // 5. Fallback to HTML OpenGraph / JSON-LD / <img> / <video> extraction (Instagram photos, Pinterest pins, web pages)
            WebMediaExtractor.extractFromHtml(normalized)?.let { return@withContext it }

            if (ytDlpError != null) {
                throw NoMediaFoundException(ytDlpError.message)
            }
            throw NoMediaFoundException()
        }
    }
}

class InvalidLinkException : IllegalArgumentException("Invalid URL")
class NoMediaFoundException(detail: String? = null) :
    IllegalStateException(detail ?: "No downloadable media found")
