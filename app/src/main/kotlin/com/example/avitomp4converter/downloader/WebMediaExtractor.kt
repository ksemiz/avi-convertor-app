package com.example.avitomp4converter.downloader

import com.example.avitomp4converter.update.SimpleJson
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

object WebMediaExtractor {

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_REDIRECTS = 5
    private const val MAX_HTML_BYTES = 1_500_000

    private val tweetIdRegex = Regex("""/(?:status|statuses)/(\d+)""", RegexOption.IGNORE_CASE)
    private val metaTagRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val attrRegex = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
    private val titleTagRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val videoSourceRegex = Regex("""<(?:video|source)\b[^>]*\bsrc\s*=\s*(?:"([^"]+)"|'([^']+)')[^>]*>""", RegexOption.IGNORE_CASE)
    private val imgTagRegex = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val jsonLdRegex = Regex("""<script\b[^>]*type\s*=\s*["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val pinimgResizeRegex = Regex("""(https?://i\.pinimg\.com/)(?:236x|474x|564x|736x|originals)/(.+)""", RegexOption.IGNORE_CASE)

    fun probeDirectMedia(url: String): AnalyzedMedia? {
        val normalized = UrlSanitizer.normalizeUrl(url) ?: return null
        val pathLower = runCatching { URI(normalized).path?.lowercase(Locale.ROOT).orEmpty() }.getOrDefault("")
        if (pathLower.endsWith(".m3u8")) {
            return buildHlsResult(normalized, normalized)
        }

        val headResult = runCatching { probeConnection(normalized, method = "HEAD") }.getOrNull()
        val probe = if (headResult == null || headResult.code in setOf(403, 405, 501)) {
            runCatching {
                probeConnection(
                    normalized,
                    method = "GET",
                    extraHeaders = mapOf("Range" to "bytes=0-1023")
                )
            }.getOrNull()
        } else {
            headResult
        } ?: return null

        if (probe.code !in 200..299) return null
        val contentType = probe.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
        val finalUrl = probe.finalUrl
        val contentLength = probe.contentLength.takeIf { it > 0L }

        if (contentType in setOf("application/vnd.apple.mpegurl", "application/x-mpegurl") ||
            finalUrl.substringBefore('?').lowercase(Locale.ROOT).endsWith(".m3u8")
        ) {
            return buildHlsResult(normalized, finalUrl)
        }

        val mediaKind = when {
            contentType.startsWith("video/") -> MediaKind.VIDEO
            contentType.startsWith("image/") && contentType != "image/svg+xml" -> MediaKind.IMAGE
            contentType.startsWith("audio/") -> MediaKind.AUDIO
            else -> null
        } ?: return null

        val ext = guessExtensionFromMimeOrUrl(contentType, finalUrl, mediaKind)
        val fileName = guessTitleFromUrl(finalUrl, mediaKind)
        val option = DownloadOption(
            id = "direct_0",
            kind = mediaKind,
            label = when (mediaKind) {
                MediaKind.VIDEO -> "MP4 / Video"
                MediaKind.IMAGE -> ext.uppercase(Locale.ROOT)
                MediaKind.AUDIO -> ext.uppercase(Locale.ROOT)
            },
            detail = ext.uppercase(Locale.ROOT),
            extension = ext,
            mimeType = contentType.ifEmpty { defaultMimeForKind(mediaKind, ext) },
            fileSizeBytes = contentLength,
            directUrl = finalUrl,
            previewImageUrl = if (mediaKind == MediaKind.IMAGE) finalUrl else null,
            strategy = DownloadStrategy.DIRECT_HTTP,
            isRecommended = true
        )

        return AnalyzedMedia(
            sourceUrl = url,
            normalizedUrl = finalUrl,
            platformName = UrlSanitizer.detectPlatform(finalUrl),
            title = fileName,
            thumbnailUrl = if (mediaKind == MediaKind.IMAGE) finalUrl else null,
            options = listOf(option)
        )
    }

    fun extractTwitterMedia(url: String): AnalyzedMedia? {
        val normalized = UrlSanitizer.normalizeUrl(url) ?: return null
        val tweetId = tweetIdRegex.find(normalized)?.groupValues?.getOrNull(1) ?: return null
        val apiUrl = "https://api.fxtwitter.com/status/$tweetId"
        val body = runCatching { httpGetText(apiUrl) }.getOrNull() ?: return null
        return parseFxTwitterJson(body, normalized)
    }

    internal fun parseFxTwitterJson(jsonText: String, sourceUrl: String): AnalyzedMedia? {
        val root = SimpleJson.parseObject(jsonText) ?: return null
        val tweet = root["tweet"] as? Map<*, *> ?: return null
        val authorMap = tweet["author"] as? Map<*, *>
        val authorName = (authorMap?.get("name") as? String)?.takeIf { it.isNotBlank() }
        val tweetText = (tweet["text"] as? String)?.trim().orEmpty()
        val title = tweetText.lineSequence().firstOrNull()?.take(80)?.takeIf { it.isNotBlank() }
            ?: authorName?.let { "$it - X" }
            ?: "X Media"

        val media = tweet["media"] as? Map<*, *> ?: return null
        val options = mutableListOf<DownloadOption>()
        var thumb: String? = null

        val videos = (media["videos"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        videos.forEachIndexed { idx, videoMap ->
            val thumbUrl = (videoMap["thumbnail_url"] as? String)?.takeIf { it.startsWith("https://") }
            if (thumb == null) thumb = thumbUrl
            val variants = (videoMap["variants"] as? List<*>).orEmpty()
                .mapNotNull { it as? Map<*, *> }
                .filter {
                    val ct = (it["content_type"] as? String).orEmpty()
                    val vUrl = (it["url"] as? String).orEmpty()
                    ct.contains("mp4", ignoreCase = true) && vUrl.startsWith("https://")
                }
                .sortedByDescending { (it["bitrate"] as? Number)?.toLong() ?: 0L }

            if (variants.isNotEmpty()) {
                variants.forEachIndexed { vIdx, variant ->
                    val vUrl = variant["url"] as String
                    val bitrate = (variant["bitrate"] as? Number)?.toLong()
                    val res = extractResolutionFromUrl(vUrl)
                    val qLabel = res ?: if (vIdx == 0) "HD" else "SD #${vIdx + 1}"
                    options += DownloadOption(
                        id = "x_vid_${idx}_$vIdx",
                        kind = MediaKind.VIDEO,
                        label = if (videos.size > 1) "Video #${idx + 1} ($qLabel)" else qLabel,
                        detail = buildString {
                            append("MP4")
                            if (res != null) append(" • $res")
                            if (bitrate != null && bitrate > 0) append(" • ${bitrate / 1000} kbps")
                        },
                        extension = "mp4",
                        mimeType = "video/mp4",
                        resolution = res,
                        directUrl = vUrl,
                        previewImageUrl = thumbUrl,
                        strategy = DownloadStrategy.DIRECT_HTTP,
                        isRecommended = idx == 0 && vIdx == 0
                    )
                }
            } else {
                val direct = (videoMap["url"] as? String)?.takeIf { it.startsWith("https://") }
                if (direct != null) {
                    val width = (videoMap["width"] as? Number)?.toInt()
                    val height = (videoMap["height"] as? Number)?.toInt()
                    val res = if (width != null && height != null && width > 0 && height > 0) "${width}x$height" else null
                    options += DownloadOption(
                        id = "x_vid_$idx",
                        kind = MediaKind.VIDEO,
                        label = if (videos.size > 1) "Video #${idx + 1}" else "HD Video",
                        detail = if (res != null) "MP4 • $res" else "MP4",
                        extension = "mp4",
                        mimeType = "video/mp4",
                        resolution = res,
                        directUrl = direct,
                        previewImageUrl = thumbUrl,
                        strategy = DownloadStrategy.DIRECT_HTTP,
                        isRecommended = idx == 0
                    )
                }
            }
        }

        val photos = (media["photos"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }
        photos.forEachIndexed { idx, photoMap ->
            val rawUrl = (photoMap["url"] as? String)?.takeIf { it.startsWith("https://") } ?: return@forEachIndexed
            val origUrl = upgradeTwitterImageUrl(rawUrl)
            if (thumb == null) thumb = origUrl
            val width = (photoMap["width"] as? Number)?.toInt()
            val height = (photoMap["height"] as? Number)?.toInt()
            val res = if (width != null && height != null && width > 0 && height > 0) "${width}x$height" else null
            val ext = guessExtensionFromMimeOrUrl("", rawUrl, MediaKind.IMAGE)
            options += DownloadOption(
                id = "x_img_$idx",
                kind = MediaKind.IMAGE,
                label = if (photos.size > 1) "Image #${idx + 1}" else "Original Image",
                detail = buildString {
                    append(ext.uppercase(Locale.ROOT))
                    if (res != null) append(" • $res")
                },
                extension = ext,
                mimeType = defaultMimeForKind(MediaKind.IMAGE, ext),
                resolution = res,
                directUrl = origUrl,
                previewImageUrl = rawUrl,
                strategy = DownloadStrategy.DIRECT_HTTP,
                isRecommended = options.none { it.isRecommended }
            )
        }

        if (options.isEmpty()) return null
        return AnalyzedMedia(
            sourceUrl = sourceUrl,
            normalizedUrl = sourceUrl,
            platformName = "X (Twitter)",
            title = title,
            author = authorName,
            thumbnailUrl = thumb,
            options = options
        )
    }

    fun extractRedditMedia(url: String): AnalyzedMedia? {
        val normalized = UrlSanitizer.normalizeUrl(url) ?: return null
        val cleanBase = normalized.substringBefore('?').substringBefore('#').trimEnd('/')
        if (!cleanBase.contains("reddit.com", ignoreCase = true)) return null
        val jsonUrl = "$cleanBase.json?raw_json=1"
        val body = runCatching { httpGetText(jsonUrl) }.getOrNull() ?: return null
        return parseRedditJson(body, normalized)
    }

    internal fun parseRedditJson(jsonText: String, sourceUrl: String): AnalyzedMedia? {
        val rootArray = SimpleJson.parseArray(jsonText) ?: return null
        val firstListing = rootArray.firstOrNull() as? Map<*, *> ?: return null
        val listingData = firstListing["data"] as? Map<*, *> ?: return null
        val children = listingData["children"] as? List<*> ?: return null
        val postWrapper = children.firstOrNull() as? Map<*, *> ?: return null
        val post = postWrapper["data"] as? Map<*, *> ?: return null

        val title = (post["title"] as? String)?.trim().takeIf { !it.isNullOrBlank() } ?: "Reddit Media"
        val author = (post["author"] as? String)?.takeIf { it.isNotBlank() }?.let { "u/$it" }
        val options = mutableListOf<DownloadOption>()
        var thumb = (post["thumbnail"] as? String)?.takeIf { it.startsWith("https://") }

        val media = post["media"] as? Map<*, *>
        val secureMedia = post["secure_media"] as? Map<*, *>
        val redditVideo = (secureMedia?.get("reddit_video") ?: media?.get("reddit_video")) as? Map<*, *>
        if (redditVideo != null) {
            val hlsUrl = (redditVideo["hls_url"] as? String)?.takeIf { it.startsWith("https://") }
            val fallbackUrl = (redditVideo["fallback_url"] as? String)?.takeIf { it.startsWith("https://") }
            val height = (redditVideo["height"] as? Number)?.toInt()
            val width = (redditVideo["width"] as? Number)?.toInt()
            val res = if (width != null && height != null && width > 0 && height > 0) "${width}x$height" else null

            if (hlsUrl != null) {
                options += DownloadOption(
                    id = "reddit_hls",
                    kind = MediaKind.VIDEO,
                    label = if (height != null) "${height}p (Video + Audio)" else "MP4 (Video + Audio)",
                    detail = if (res != null) "MP4 • $res" else "MP4",
                    extension = "mp4",
                    mimeType = "video/mp4",
                    resolution = res,
                    directUrl = hlsUrl,
                    previewImageUrl = thumb,
                    strategy = DownloadStrategy.HLS_FFMPEG,
                    isRecommended = true
                )
            } else if (fallbackUrl != null) {
                options += DownloadOption(
                    id = "reddit_vid",
                    kind = MediaKind.VIDEO,
                    label = if (height != null) "${height}p MP4" else "MP4 Video",
                    detail = if (res != null) "MP4 • $res" else "MP4",
                    extension = "mp4",
                    mimeType = "video/mp4",
                    resolution = res,
                    directUrl = fallbackUrl,
                    previewImageUrl = thumb,
                    strategy = DownloadStrategy.DIRECT_HTTP,
                    isRecommended = true
                )
            }
        }

        val mediaMetadata = post["media_metadata"] as? Map<*, *>
        if (mediaMetadata != null && mediaMetadata.isNotEmpty()) {
            var idx = 0
            mediaMetadata.values.forEach { entry ->
                val map = entry as? Map<*, *> ?: return@forEach
                val source = map["s"] as? Map<*, *> ?: return@forEach
                val imgUrl = (source["u"] as? String ?: source["gif"] as? String)
                    ?.let(::unescapeHtml)
                    ?.takeIf { it.startsWith("https://") }
                    ?: return@forEach
                if (thumb == null) thumb = imgUrl
                val ext = guessExtensionFromMimeOrUrl("", imgUrl, MediaKind.IMAGE)
                val w = (source["x"] as? Number)?.toInt()
                val h = (source["y"] as? Number)?.toInt()
                val res = if (w != null && h != null && w > 0 && h > 0) "${w}x$h" else null
                options += DownloadOption(
                    id = "reddit_gal_$idx",
                    kind = MediaKind.IMAGE,
                    label = "Gallery #${idx + 1}",
                    detail = if (res != null) "${ext.uppercase(Locale.ROOT)} • $res" else ext.uppercase(Locale.ROOT),
                    extension = ext,
                    mimeType = defaultMimeForKind(MediaKind.IMAGE, ext),
                    resolution = res,
                    directUrl = imgUrl,
                    previewImageUrl = imgUrl,
                    strategy = DownloadStrategy.DIRECT_HTTP,
                    isRecommended = options.none { it.isRecommended }
                )
                idx++
            }
        }

        val directUrl = (post["url_overridden_by_dest"] as? String ?: post["url"] as? String)
            ?.takeIf { it.startsWith("https://") }
        if (directUrl != null && UrlSanitizer.guessDirectMediaKind(directUrl) == MediaKind.IMAGE &&
            options.none { it.directUrl == directUrl }
        ) {
            if (thumb == null) thumb = directUrl
            val ext = guessExtensionFromMimeOrUrl("", directUrl, MediaKind.IMAGE)
            options += DownloadOption(
                id = "reddit_img",
                kind = MediaKind.IMAGE,
                label = "Original Image",
                detail = ext.uppercase(Locale.ROOT),
                extension = ext,
                mimeType = defaultMimeForKind(MediaKind.IMAGE, ext),
                directUrl = directUrl,
                previewImageUrl = directUrl,
                strategy = DownloadStrategy.DIRECT_HTTP,
                isRecommended = options.none { it.isRecommended }
            )
        }

        if (options.isEmpty()) return null
        return AnalyzedMedia(
            sourceUrl = sourceUrl,
            normalizedUrl = sourceUrl,
            platformName = "Reddit",
            title = title,
            author = author,
            thumbnailUrl = thumb,
            options = options
        )
    }

    fun extractFromHtml(url: String): AnalyzedMedia? {
        val normalized = UrlSanitizer.normalizeUrl(url) ?: return null
        val page = runCatching { fetchHtml(normalized) }.getOrNull() ?: return null
        return parseHtmlForMedia(page.html, page.finalUrl, sourceUrl = normalized)
    }

    internal fun parseHtmlForMedia(
        html: String,
        finalUrl: String,
        sourceUrl: String = finalUrl
    ): AnalyzedMedia? {
        val metaMap = LinkedHashMap<String, String>()
        metaTagRegex.findAll(html).forEach { match ->
            val attrs = parseAttributes(match.value)
            val key = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])
                ?.lowercase(Locale.ROOT)
                ?.trim()
            val content = attrs["content"]?.let(::unescapeHtml)?.trim()
            if (!key.isNullOrBlank() && !content.isNullOrBlank() && !metaMap.containsKey(key)) {
                metaMap[key] = content
            }
        }

        val pageTitle = metaMap["og:title"]
            ?: metaMap["twitter:title"]
            ?: titleTagRegex.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeHtml)?.trim()
            ?: guessTitleFromUrl(finalUrl, MediaKind.IMAGE)

        val platform = metaMap["og:site_name"]?.takeIf { it.isNotBlank() }
            ?: UrlSanitizer.detectPlatform(finalUrl)

        val seenUrls = LinkedHashSet<String>()
        val options = mutableListOf<DownloadOption>()

        fun addCandidate(rawUrl: String?, kind: MediaKind, label: String, isRecommended: Boolean = false) {
            val resolved = resolveHttpsUrl(finalUrl, rawUrl) ?: return
            if (isLikelyJunkImage(resolved, kind)) return
            val finalCandidate = if (kind == MediaKind.IMAGE) upgradeKnownImageHost(resolved) else resolved
            if (!seenUrls.add(finalCandidate)) return

            val isHls = finalCandidate.substringBefore('?').lowercase(Locale.ROOT).endsWith(".m3u8")
            val ext = if (isHls) "mp4" else guessExtensionFromMimeOrUrl("", finalCandidate, kind)
            val strategy = if (isHls) DownloadStrategy.HLS_FFMPEG else DownloadStrategy.DIRECT_HTTP
            options += DownloadOption(
                id = "web_${options.size}",
                kind = kind,
                label = label,
                detail = ext.uppercase(Locale.ROOT),
                extension = ext,
                mimeType = defaultMimeForKind(kind, ext),
                directUrl = finalCandidate,
                httpHeaders = mapOf("Referer" to finalUrl, "User-Agent" to USER_AGENT),
                previewImageUrl = if (kind == MediaKind.IMAGE) finalCandidate else null,
                strategy = strategy,
                isRecommended = isRecommended
            )
        }

        // 1. OpenGraph & Twitter Card video URLs
        listOf("og:video:secure_url", "og:video:url", "og:video", "twitter:player:stream").forEach { key ->
            val v = metaMap[key]
            if (!v.isNullOrBlank()) {
                val lower = v.lowercase(Locale.ROOT)
                if (lower.contains(".mp4") || lower.contains(".m3u8") || lower.contains(".webm") || lower.contains(".mov") ||
                    UrlSanitizer.guessDirectMediaKind(v) == MediaKind.VIDEO
                ) {
                    addCandidate(v, MediaKind.VIDEO, "Video", isRecommended = options.none { it.isRecommended })
                }
            }
        }

        // 2. HTML <video> and <source> tags
        videoSourceRegex.findAll(html).forEach { match ->
            val src = (match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: match.groupValues.getOrNull(2))
            addCandidate(src, MediaKind.VIDEO, "Video", isRecommended = options.none { it.isRecommended })
        }

        // 3. JSON-LD contentUrl / embedUrl / image
        jsonLdRegex.findAll(html).forEach { match ->
            val json = match.groupValues.getOrNull(1)?.trim().orEmpty()
            val obj = SimpleJson.parseObject(json)
            if (obj != null) {
                val contentUrl = obj["contentUrl"] as? String
                if (!contentUrl.isNullOrBlank()) {
                    val kind = UrlSanitizer.guessDirectMediaKind(contentUrl) ?: MediaKind.VIDEO
                    addCandidate(contentUrl, kind, if (kind == MediaKind.VIDEO) "Video" else "Image", isRecommended = options.none { it.isRecommended })
                }
                when (val img = obj["image"]) {
                    is String -> addCandidate(img, MediaKind.IMAGE, "Featured Image")
                    is Map<*, *> -> addCandidate(img["url"] as? String, MediaKind.IMAGE, "Featured Image")
                    is List<*> -> img.take(6).forEachIndexed { i, item ->
                        val u = when (item) {
                            is String -> item
                            is Map<*, *> -> item["url"] as? String
                            else -> null
                        }
                        addCandidate(u, MediaKind.IMAGE, "Image #${i + 1}")
                    }
                }
            }
        }

        // 4. OpenGraph & Twitter Card images
        val ogImage = metaMap["og:image:secure_url"] ?: metaMap["og:image"] ?: metaMap["twitter:image"] ?: metaMap["twitter:image:src"]
        if (!ogImage.isNullOrBlank()) {
            addCandidate(ogImage, MediaKind.IMAGE, "HD Image", isRecommended = options.none { it.isRecommended })
        }

        // 5. Large page <img> tags (up to 12)
        var imgCount = 0
        for (match in imgTagRegex.findAll(html)) {
            if (imgCount >= 12) break
            val attrs = parseAttributes(match.value)
            val src = attrs["data-src"] ?: attrs["data-original"] ?: attrs["src"] ?: continue
            val width = attrs["width"]?.toIntOrNull()
            val height = attrs["height"]?.toIntOrNull()
            if ((width != null && width < 96) || (height != null && height < 96)) continue
            val before = options.size
            addCandidate(src, MediaKind.IMAGE, "Image #${imgCount + 1}", isRecommended = options.none { it.isRecommended })
            if (options.size > before) imgCount++
        }

        if (options.isEmpty()) return null

        val thumb = resolveHttpsUrl(finalUrl, ogImage)
            ?.let(::upgradeKnownImageHost)
            ?: options.firstOrNull { it.kind == MediaKind.IMAGE }?.previewImageUrl

        return AnalyzedMedia(
            sourceUrl = sourceUrl,
            normalizedUrl = finalUrl,
            platformName = platform,
            title = pageTitle,
            thumbnailUrl = thumb,
            options = options
        )
    }

    private fun buildHlsResult(sourceUrl: String, hlsUrl: String): AnalyzedMedia {
        val title = guessTitleFromUrl(hlsUrl, MediaKind.VIDEO)
        return AnalyzedMedia(
            sourceUrl = sourceUrl,
            normalizedUrl = hlsUrl,
            platformName = UrlSanitizer.detectPlatform(hlsUrl),
            title = title,
            options = listOf(
                DownloadOption(
                    id = "hls_mp4",
                    kind = MediaKind.VIDEO,
                    label = "MP4 Video (HLS)",
                    detail = "MP4 Stream",
                    extension = "mp4",
                    mimeType = "video/mp4",
                    directUrl = hlsUrl,
                    strategy = DownloadStrategy.HLS_FFMPEG,
                    isRecommended = true
                )
            )
        )
    }

    private data class ProbeResult(
        val code: Int,
        val finalUrl: String,
        val contentType: String?,
        val contentLength: Long
    )

    private fun probeConnection(
        urlString: String,
        method: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): ProbeResult {
        val conn = openConnectionWithRedirects(urlString, method, extraHeaders)
        try {
            val code = conn.responseCode
            val contentType = conn.contentType
            val len = conn.contentLengthLong
            return ProbeResult(
                code = code,
                finalUrl = conn.url.toString(),
                contentType = contentType,
                contentLength = len
            )
        } finally {
            conn.disconnect()
        }
    }

    private data class HtmlPageResult(val finalUrl: String, val html: String)

    private fun fetchHtml(urlString: String): HtmlPageResult {
        val conn = openConnectionWithRedirects(urlString, "GET")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val ct = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
            if (ct.isNotBlank() && !ct.contains("html") && !ct.contains("xml") && !ct.contains("text")) {
                throw IllegalStateException("Not an HTML page: $ct")
            }
            val bytes = readLimitedBytes(conn.inputStream, MAX_HTML_BYTES)
            return HtmlPageResult(
                finalUrl = conn.url.toString(),
                html = bytes.toString(Charsets.UTF_8)
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetText(urlString: String): String {
        val conn = openConnectionWithRedirects(urlString, "GET")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return readLimitedBytes(conn.inputStream, MAX_HTML_BYTES).toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionWithRedirects(
        startUrl: String,
        method: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS + 1) {
            if (!currentUrl.startsWith("https://", ignoreCase = true)) {
                if (currentUrl.startsWith("http://", ignoreCase = true)) {
                    currentUrl = "https://" + currentUrl.substring(7)
                } else {
                    throw IllegalArgumentException("Unsupported URL scheme")
                }
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location")
                val resolved = URI(currentUrl).resolve(loc).toASCIIString()
                currentUrl = if (resolved.startsWith("http://", ignoreCase = true)) {
                    "https://" + resolved.substring(7)
                } else {
                    resolved
                }
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun readLimitedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        input.use { stream ->
            while (total < maxBytes) {
                val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
        }
        return out.toByteArray()
    }

    private fun parseAttributes(tag: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        attrRegex.findAll(tag).forEach { match ->
            val key = match.groupValues[1].lowercase(Locale.ROOT)
            val value = match.groupValues[2].ifEmpty {
                match.groupValues[3].ifEmpty { match.groupValues[4] }
            }
            result[key] = value
        }
        return result
    }

    private fun resolveHttpsUrl(baseUrl: String, candidate: String?): String? {
        val raw = candidate?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (raw.startsWith("data:", ignoreCase = true) || raw.startsWith("javascript:", ignoreCase = true)) {
            return null
        }
        val resolved = runCatching {
            val withProto = if (raw.startsWith("//")) "https:$raw" else raw
            URI(baseUrl).resolve(withProto).toASCIIString()
        }.getOrNull() ?: return null

        return when {
            resolved.startsWith("https://", ignoreCase = true) -> resolved
            resolved.startsWith("http://", ignoreCase = true) -> "https://" + resolved.substring(7)
            else -> null
        }
    }

    private fun isLikelyJunkImage(url: String, kind: MediaKind): Boolean {
        if (kind != MediaKind.IMAGE) return false
        val lower = url.substringBefore('?').lowercase(Locale.ROOT)
        return lower.endsWith(".svg") ||
            lower.endsWith(".ico") ||
            lower.contains("favicon") ||
            lower.contains("sprite") ||
            lower.contains("1x1") ||
            lower.contains("pixel.")
    }

    internal fun upgradeKnownImageHost(url: String): String {
        val pinMatch = pinimgResizeRegex.matchEntire(url)
        if (pinMatch != null) {
            return "${pinMatch.groupValues[1]}originals/${pinMatch.groupValues[2]}"
        }
        return upgradeTwitterImageUrl(url)
    }

    private fun upgradeTwitterImageUrl(url: String): String {
        if (!url.contains("pbs.twimg.com/media/", ignoreCase = true)) return url
        return if (url.contains("name=")) {
            url.replace(Regex("name=[a-zA-Z0-9_]+"), "name=orig")
        } else if (url.contains('?')) {
            "$url&name=orig"
        } else {
            "$url?name=orig"
        }
    }

    private fun extractResolutionFromUrl(url: String): String? {
        val match = Regex("""/(\d{3,4}x\d{3,4})/""").find(url)
        return match?.groupValues?.getOrNull(1)
    }

    private fun guessExtensionFromMimeOrUrl(mimeType: String, url: String, kind: MediaKind): String {
        when (mimeType) {
            "video/mp4" -> return "mp4"
            "video/webm" -> return "webm"
            "video/quicktime" -> return "mov"
            "video/x-matroska" -> return "mkv"
            "image/jpeg", "image/jpg" -> return "jpg"
            "image/png" -> return "png"
            "image/webp" -> return "webp"
            "image/gif" -> return "gif"
            "image/avif" -> return "avif"
            "audio/mpeg" -> return "mp3"
            "audio/mp4", "audio/aac" -> return "m4a"
            "audio/ogg" -> return "ogg"
        }
        val pathExt = runCatching {
            URI(url).path?.substringAfterLast('.', "")?.lowercase(Locale.ROOT).orEmpty()
        }.getOrDefault("")
        if (pathExt in setOf("mp4", "webm", "mov", "mkv", "jpg", "jpeg", "png", "webp", "gif", "mp3", "m4a", "ogg", "wav")) {
            return if (pathExt == "jpeg") "jpg" else pathExt
        }
        return when (kind) {
            MediaKind.VIDEO -> "mp4"
            MediaKind.IMAGE -> "jpg"
            MediaKind.AUDIO -> "mp3"
        }
    }

    private fun defaultMimeForKind(kind: MediaKind, ext: String): String = when (kind) {
        MediaKind.VIDEO -> when (ext) {
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            else -> "video/mp4"
        }
        MediaKind.IMAGE -> when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            else -> "image/jpeg"
        }
        MediaKind.AUDIO -> when (ext) {
            "m4a" -> "audio/mp4"
            else -> "audio/mpeg"
        }
    }

    private fun guessTitleFromUrl(url: String, kind: MediaKind): String {
        val segment = runCatching {
            URI(url).path?.substringAfterLast('/')?.substringBeforeLast('.')
        }.getOrNull()?.trim()
        return if (!segment.isNullOrBlank() && segment.length >= 2) {
            segment.take(60)
        } else {
            when (kind) {
                MediaKind.VIDEO -> "Video"
                MediaKind.IMAGE -> "Image"
                MediaKind.AUDIO -> "Audio"
            }
        }
    }

    private fun unescapeHtml(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}
