package com.example.avitomp4converter.downloader

import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.i18n.AppStrings
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import org.junit.Test

class LinkDownloaderTest {

    @Test
    fun urlSanitizer_extractsNormalizesAndDetectsPlatforms() {
        val messyShare = "Bu videoyu izle! https://youtu.be/dQw4w9WgXcQ?si=abc123."
        assertEquals("https://youtu.be/dQw4w9WgXcQ?si=abc123", UrlSanitizer.extractFirstUrl(messyShare))
        assertEquals("https://youtu.be/dQw4w9WgXcQ?si=abc123", UrlSanitizer.normalizeUrl(messyShare))

        // Upgrades http -> https and adds missing scheme
        assertEquals("https://instagram.com/reel/xyz", UrlSanitizer.normalizeUrl("http://instagram.com/reel/xyz"))
        assertEquals("https://vm.tiktok.com/ZM12345/", UrlSanitizer.normalizeUrl("vm.tiktok.com/ZM12345/"))
        assertNull(UrlSanitizer.normalizeUrl("not a url at all"))

        // Platform detection
        assertEquals("YouTube", UrlSanitizer.detectPlatform("https://www.youtube.com/watch?v=123"))
        assertEquals("Instagram", UrlSanitizer.detectPlatform("https://www.instagram.com/p/abc/"))
        assertEquals("TikTok", UrlSanitizer.detectPlatform("https://www.tiktok.com/@user/video/1"))
        assertEquals("X (Twitter)", UrlSanitizer.detectPlatform("https://x.com/user/status/999"))
        assertEquals("Pinterest", UrlSanitizer.detectPlatform("https://pin.it/abc"))
        assertEquals("Reddit", UrlSanitizer.detectPlatform("https://www.reddit.com/r/pics/comments/1/x/"))
        assertEquals("Direct Link", UrlSanitizer.detectPlatform("https://cdn.example.com/clip.mp4"))

        // Direct media extensions
        assertEquals(MediaKind.VIDEO, UrlSanitizer.guessDirectMediaKind("https://cdn.example.com/a/b.mp4?token=1"))
        assertEquals(MediaKind.IMAGE, UrlSanitizer.guessDirectMediaKind("https://cdn.example.com/photo.WEBP"))
        assertEquals(MediaKind.AUDIO, UrlSanitizer.guessDirectMediaKind("https://cdn.example.com/track.mp3"))
        assertNull(UrlSanitizer.guessDirectMediaKind("https://example.com/page.html"))

        // File name sanitization
        assertEquals(
            "My Cool Video 2026.mp4",
            UrlSanitizer.sanitizeFileName("My: Cool/Video* 2026?", "mp4")
        )
    }

    @Test
    fun webMediaExtractor_parsesOpenGraphAndImgTags() {
        val html = """
            <html>
              <head>
                <title>Fallback Title</title>
                <meta property="og:site_name" content="Pinterest" />
                <meta property="og:title" content="Sunset Photo &amp; Art" />
                <meta property="og:image:secure_url" content="https://i.pinimg.com/564x/aa/bb/cc.jpg" />
                <meta property="og:video" content="https://cdn.example.com/video/clip.mp4?a=1&amp;b=2" />
              </head>
              <body>
                <img src="/assets/logo.svg" width="32" height="32" />
                <img src="https://cdn.example.com/gallery/photo2.png" width="800" height="600" />
              </body>
            </html>
        """.trimIndent()

        val parsed = WebMediaExtractor.parseHtmlForMedia(html, "https://www.pinterest.com/pin/123/")
        assertNotNull(parsed)
        assertEquals("Pinterest", parsed?.platformName)
        assertEquals("Sunset Photo & Art", parsed?.title)
        assertEquals("https://i.pinimg.com/originals/aa/bb/cc.jpg", parsed?.thumbnailUrl)

        val videoOpt = parsed?.options?.firstOrNull { it.kind == MediaKind.VIDEO }
        assertNotNull(videoOpt)
        assertEquals("https://cdn.example.com/video/clip.mp4?a=1&b=2", videoOpt?.directUrl)

        val imageUrls = parsed?.options?.filter { it.kind == MediaKind.IMAGE }?.mapNotNull { it.directUrl }.orEmpty()
        assertTrue(imageUrls.contains("https://i.pinimg.com/originals/aa/bb/cc.jpg"))
        assertTrue(imageUrls.contains("https://cdn.example.com/gallery/photo2.png"))
        assertTrue(imageUrls.none { it.endsWith(".svg") })
    }

    @Test
    fun webMediaExtractor_parsesFxTwitterAndRedditJson() {
        val twitterJson = """
            {
              "code": 200,
              "tweet": {
                "text": "Amazing sunset view!",
                "author": { "name": "NASA" },
                "media": {
                  "photos": [
                    { "url": "https://pbs.twimg.com/media/Abc123.jpg", "width": 2048, "height": 1152 }
                  ],
                  "videos": [
                    {
                      "thumbnail_url": "https://pbs.twimg.com/ext_tw_video_thumb/1/img/thumb.jpg",
                      "variants": [
                        { "content_type": "video/mp4", "bitrate": 832000, "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/640x360/low.mp4" },
                        { "content_type": "video/mp4", "bitrate": 2176000, "url": "https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/hd.mp4" }
                      ]
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val xParsed = WebMediaExtractor.parseFxTwitterJson(twitterJson, "https://x.com/nasa/status/1")
        assertNotNull(xParsed)
        assertEquals("X (Twitter)", xParsed?.platformName)
        assertEquals("Amazing sunset view!", xParsed?.title)
        assertEquals(3, xParsed?.options?.size)
        assertEquals(
            "https://video.twimg.com/ext_tw_video/1/pu/vid/1280x720/hd.mp4",
            xParsed?.options?.first()?.directUrl
        )
        assertEquals(
            "https://pbs.twimg.com/media/Abc123.jpg?name=orig",
            xParsed?.options?.last()?.directUrl
        )

        val redditJson = """
            [
              {
                "data": {
                  "children": [
                    {
                      "data": {
                        "title": "Cool Wallpaper",
                        "author": "artist",
                        "url_overridden_by_dest": "https://i.redd.it/sample123.png"
                      }
                    }
                  ]
                }
              }
            ]
        """.trimIndent()

        val rParsed = WebMediaExtractor.parseRedditJson(redditJson, "https://www.reddit.com/r/wallpaper/comments/1/cool/")
        assertNotNull(rParsed)
        assertEquals("Reddit", rParsed?.platformName)
        assertEquals("Cool Wallpaper", rParsed?.title)
        assertEquals("https://i.redd.it/sample123.png", rParsed?.options?.first()?.directUrl)
    }

    @Test
    fun appStrings_hasTurkishAndEnglishDownloaderLabels() {
        val tr = AppStrings.forLanguage(AppLanguage.TURKISH)
        val en = AppStrings.forLanguage(AppLanguage.ENGLISH)

        assertEquals("Link İndir", tr.navDownload)
        assertEquals("Linkten Video ve Resim İndir", tr.dlHeroTitle)
        assertEquals("İndir", tr.dlDownloadButton)

        assertEquals("Link Saver", en.navDownload)
        assertEquals("Download Video & Image from Link", en.dlHeroTitle)
        assertEquals("Download", en.dlDownloadButton)
    }
}
