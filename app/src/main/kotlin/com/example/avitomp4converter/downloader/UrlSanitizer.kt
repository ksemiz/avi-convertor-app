package com.example.avitomp4converter.downloader

import java.net.URI
import java.util.Locale

object UrlSanitizer {

    private val urlRegex = Regex(
        """(https?://[^\s<>"']+|(?:www\.)?[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)+(?:/[^\s<>"']*)?)""",
        RegexOption.IGNORE_CASE
    )

    private val trailingPunctuation = setOf('.', ',', ')', ']', '>', '!', '?', ';', '"', '\'')

    fun extractFirstUrl(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        val match = urlRegex.find(trimmed) ?: return null
        var candidate = match.value.trim()
        while (candidate.isNotEmpty() && candidate.last() in trailingPunctuation) {
            candidate = candidate.dropLast(1)
        }
        return candidate.takeIf { it.contains('.') }
    }

    fun normalizeUrl(raw: String): String? {
        val extracted = extractFirstUrl(raw) ?: return null
        val withScheme = when {
            extracted.startsWith("https://", ignoreCase = true) -> "https://" + extracted.substring(8)
            extracted.startsWith("http://", ignoreCase = true) -> "https://" + extracted.substring(7)
            else -> "https://$extracted"
        }

        val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (!host.contains('.') || host.startsWith('.') || host.endsWith('.')) return null
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("https", "http")) return null
        return uri.toASCIIString()
    }

    fun detectPlatform(url: String): String {
        val host = runCatching { URI(url).host?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")

        return when {
            host == "youtu.be" || host.endsWith("youtube.com") || host.endsWith("youtube-nocookie.com") -> "YouTube"
            host.endsWith("instagram.com") || host == "instagr.am" -> "Instagram"
            host.endsWith("tiktok.com") -> "TikTok"
            host == "x.com" || host.endsWith(".x.com") || host.endsWith("twitter.com") || host == "t.co" -> "X (Twitter)"
            host.endsWith("facebook.com") || host == "fb.watch" || host == "fb.com" -> "Facebook"
            host.endsWith("reddit.com") || host == "redd.it" -> "Reddit"
            host.endsWith("pinterest.com") || host.endsWith("pinimg.com") || host == "pin.it" -> "Pinterest"
            host.endsWith("vimeo.com") -> "Vimeo"
            host.endsWith("dailymotion.com") || host == "dai.ly" -> "Dailymotion"
            host.endsWith("twitch.tv") -> "Twitch"
            host.endsWith("soundcloud.com") || host == "snd.sc" -> "SoundCloud"
            host.endsWith("imgur.com") -> "Imgur"
            host.endsWith("threads.net") -> "Threads"
            guessDirectMediaKind(url) != null -> "Direct Link"
            host.isNotBlank() -> host
            else -> "Web"
        }
    }

    fun guessDirectMediaKind(url: String): MediaKind? {
        val path = runCatching { URI(url).path?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        val ext = path.substringAfterLast('.', missingDelimiterValue = "")
        return when (ext) {
            "mp4", "webm", "mov", "mkv", "m4v", "avi", "m3u8" -> MediaKind.VIDEO
            "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp" -> MediaKind.IMAGE
            "mp3", "m4a", "aac", "ogg", "wav", "flac" -> MediaKind.AUDIO
            else -> null
        }
    }

    fun sanitizeFileName(raw: String, extension: String, fallbackBase: String = "media"): String {
        val cleanExt = extension.trim().trimStart('.').lowercase(Locale.ROOT).ifEmpty { "mp4" }
        val base = raw
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .take(80)
            .ifEmpty { fallbackBase }
        return if (base.lowercase(Locale.ROOT).endsWith(".$cleanExt")) {
            base
        } else {
            "$base.$cleanExt"
        }
    }
}
