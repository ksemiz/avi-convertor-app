package com.example.avitomp4converter.update

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

object GitHubUpdateChecker {

    const val GITHUB_OWNER = "ksemiz"
    const val GITHUB_REPO = "avi-convertor-app"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    fun fetchLatestRemoteVersion(): RemoteVersionInfo? {
        val candidates = mutableListOf<RemoteVersionInfo>()
        val cacheBuster = System.currentTimeMillis()

        // 1. Check root version.json on main branch (instant detection after git push)
        runCatching {
            val rawUrl = "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/version.json?cb=$cacheBuster"
            val text = httpGetText(rawUrl, isGitHubApi = false)
            parseVersionJson(text)?.let { candidates += it }
        }

        // 2. Check GitHub Releases API (/releases/latest)
        runCatching {
            val releaseUrl = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
            val text = httpGetText(releaseUrl, isGitHubApi = true)
            parseGitHubReleaseJson(text)?.let { candidates += it }
        }

        // 3. Fallback: inspect repository root for pushed .apk files + app/build.gradle.kts
        if (candidates.isEmpty()) {
            runCatching {
                val contentsUrl = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/contents?ref=main"
                val contentsJson = httpGetText(contentsUrl, isGitHubApi = true)
                val buildGradleText = runCatching {
                    httpGetText(
                        "https://raw.githubusercontent.com/$GITHUB_OWNER/$GITHUB_REPO/main/app/build.gradle.kts?cb=$cacheBuster",
                        isGitHubApi = false
                    )
                }.getOrNull()
                parseGitHubContentsJson(contentsJson, buildGradleText)?.let { candidates += it }
            }
        }

        return VersionComparator.pickNewest(candidates)
    }

    internal fun parseVersionJson(jsonText: String): RemoteVersionInfo? {
        val obj = SimpleJson.parseObject(jsonText) ?: return null
        val versionName = (obj["versionName"] as? String)
            ?.let { VersionComparator.normalizeVersion(it) }
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val versionCode = (obj["versionCode"] as? Number)?.toInt()
        val apkUrl = (obj["apkUrl"] as? String)
            ?.trim()
            ?.takeIf { isTrustedGitHubUrl(it) }
            ?: "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/raw/main/AVI-to-MP4-Converter-v$versionName.apk"
        val sha256 = (obj["sha256"] as? String)
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' } }
        val notesEn = (obj["notesEn"] as? String)?.takeIf { it.isNotBlank() }
        val notesTr = (obj["notesTr"] as? String)?.takeIf { it.isNotBlank() }

        return RemoteVersionInfo(
            versionName = versionName,
            versionCode = versionCode,
            apkDownloadUrl = apkUrl,
            sha256 = sha256,
            notesEn = notesEn,
            notesTr = notesTr
        )
    }

    internal fun parseGitHubReleaseJson(jsonText: String): RemoteVersionInfo? {
        val obj = SimpleJson.parseObject(jsonText) ?: return null
        val tagName = (obj["tag_name"] as? String)
            ?.let { VersionComparator.normalizeVersion(it) }
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val body = (obj["body"] as? String)?.takeIf { it.isNotBlank() }
        val assets = obj["assets"] as? List<*> ?: emptyList<Any?>()

        var apkDownloadUrl: String? = null
        var versionFromAsset: String? = null

        for (asset in assets) {
            val map = asset as? Map<*, *> ?: continue
            val name = (map["name"] as? String).orEmpty()
            val url = (map["browser_download_url"] as? String).orEmpty()
            if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                apkDownloadUrl = url
                versionFromAsset = VersionComparator.extractVersionFromApkFileName(name)
                break
            }
        }

        val finalUrl = apkDownloadUrl ?: return null
        val resolvedVersion = if (tagName.firstOrNull()?.isDigit() == true) {
            tagName
        } else {
            versionFromAsset ?: return null
        }

        return RemoteVersionInfo(
            versionName = resolvedVersion,
            versionCode = null,
            apkDownloadUrl = finalUrl,
            notesEn = body,
            notesTr = body
        )
    }

    internal fun parseGitHubContentsJson(
        contentsJson: String,
        buildGradleText: String?
    ): RemoteVersionInfo? {
        val items = SimpleJson.parseArray(contentsJson) ?: return null
        val gradleVersionName = buildGradleText?.let {
            Regex("""versionName\s*=\s*"([^"]+)"""").find(it)?.groupValues?.getOrNull(1)
        }
        val gradleVersionCode = buildGradleText?.let {
            Regex("""versionCode\s*=\s*(\d+)""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        val candidates = mutableListOf<RemoteVersionInfo>()
        for (entry in items) {
            val map = entry as? Map<*, *> ?: continue
            val name = (map["name"] as? String).orEmpty()
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val downloadUrl = (map["download_url"] as? String)?.takeIf { it.startsWith("https://") }
                ?: "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/raw/main/$name"
            val fileVer = VersionComparator.extractVersionFromApkFileName(name)
                ?: gradleVersionName
                ?: continue
            val code = if (fileVer == gradleVersionName) gradleVersionCode else null
            candidates += RemoteVersionInfo(
                versionName = VersionComparator.normalizeVersion(fileVer),
                versionCode = code,
                apkDownloadUrl = downloadUrl
            )
        }

        return VersionComparator.pickNewest(candidates)
    }

    private val trustedGitHubHosts = setOf(
        "github.com",
        "raw.githubusercontent.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "codeload.github.com"
    )

    internal fun isTrustedGitHubUrl(urlString: String): Boolean {
        return runCatching {
            val uri = URI(urlString.trim())
            val schemeOk = uri.scheme.equals("https", ignoreCase = true)
            val host = uri.host?.lowercase(Locale.ROOT) ?: return@runCatching false
            schemeOk && host in trustedGitHubHosts
        }.getOrDefault(false)
    }

    fun openConnectionWithRedirects(urlString: String, isGitHubApi: Boolean): HttpURLConnection {
        var currentUrl = urlString
        if (!isTrustedGitHubUrl(currentUrl)) {
            throw SecurityException("Untrusted update URL host: $currentUrl")
        }
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                useCaches = false
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", "AVIToMP4Converter-Android-AutoUpdater")
                if (isGitHubApi && currentUrl.contains("api.github.com")) {
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                }
                val nextUrl = URL(URL(currentUrl), location).toString()
                if (!isTrustedGitHubUrl(nextUrl)) {
                    throw SecurityException("Untrusted redirect URL host: $nextUrl")
                }
                currentUrl = nextUrl
                redirects++
                continue
            }
            return conn
        }
        throw IllegalStateException("Too many HTTP redirects")
    }

    private fun httpGetText(urlString: String, isGitHubApi: Boolean): String {
        val conn = openConnectionWithRedirects(urlString, isGitHubApi)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code for $urlString")
            }
            return BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

internal object SimpleJson {

    fun parseObject(text: String): Map<String, Any?>? {
        val parser = Parser(text)
        parser.skipWhitespace()
        return if (parser.peek() == '{') parser.readObject() else null
    }

    fun parseArray(text: String): List<Any?>? {
        val parser = Parser(text)
        parser.skipWhitespace()
        return if (parser.peek() == '[') parser.readArray() else null
    }

    private class Parser(private val src: String) {
        private var pos = 0

        fun peek(): Char? = if (pos < src.length) src[pos] else null

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWhitespace()
            return when (peek()) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                null -> null
                else -> readNumber()
            }
        }

        fun readObject(): Map<String, Any?> {
            val result = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return result
            }
            while (pos < src.length) {
                skipWhitespace()
                if (peek() != '"') break
                val key = readString()
                skipWhitespace()
                if (peek() == ':') pos++
                val value = readValue()
                result[key] = value
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return result
                    }
                    else -> break
                }
            }
            return result
        }

        fun readArray(): List<Any?> {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWhitespace()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                list += readValue()
                skipWhitespace()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> break
                }
            }
            return list
        }

        fun readString(): String {
            pos++ // '"'
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                if (c == '"') break
                if (c == '\\' && pos < src.length) {
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= src.length) {
                                val hex = src.substring(pos, pos + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun readBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else {
                pos = (pos + 5).coerceAtMost(src.length)
                false
            }
        }

        private fun readNull(): Any? {
            pos = (pos + 4).coerceAtMost(src.length)
            return null
        }

        private fun readNumber(): Number? {
            val start = pos
            while (pos < src.length && src[pos] in "0123456789+-.eE") pos++
            val token = src.substring(start, pos)
            return if ('.' in token || 'e' in token || 'E' in token) {
                token.toDoubleOrNull()
            } else {
                token.toLongOrNull()
            }
        }
    }
}
