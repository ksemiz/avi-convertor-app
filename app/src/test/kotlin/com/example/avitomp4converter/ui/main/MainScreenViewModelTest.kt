package com.example.avitomp4converter.ui.main

import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.push.PushNotificationManager
import com.example.avitomp4converter.update.GitHubUpdateChecker
import com.example.avitomp4converter.update.RemoteVersionInfo
import com.example.avitomp4converter.update.VersionComparator
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNotNull
import junit.framework.TestCase.assertNull
import junit.framework.TestCase.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.util.Locale

class MainScreenViewModelTest {

    @Test
    fun toMp4FileName_replacesAviExtensionAndSanitizes() {
        assertEquals("holiday_clip.mp4", MediaSaver.toMp4FileName("holiday_clip.AVI"))
        assertEquals("camera.2026.mp4", MediaSaver.toMp4FileName("camera.2026.avi"))
    }

    @Test
    fun toMp3FileName_andOutputDestinations_workForMp3() {
        assertEquals("concert.mp3", MediaSaver.toMp3FileName("concert.MP4"))
        assertEquals(
            "podcast_ep1.mp3",
            MediaSaver.toOutputFileName("podcast_ep1.mkv", ConversionType.VIDEO_TO_MP3)
        )
        assertEquals(
            "Music/AVI2MP4",
            OutputDestination.MOVIES.folderFor(ConversionType.VIDEO_TO_MP3)
        )
        assertEquals(
            "Download/AVI2MP4",
            OutputDestination.DOWNLOADS.folderFor(ConversionType.VIDEO_TO_MP3)
        )
    }

    @Test
    fun viewModel_updatesLanguageAndAdvancedSettingsAndResets() = runTest {
        val viewModel = MainScreenViewModel()
        viewModel.setConversionType(ConversionType.VIDEO_TO_MP3)
        viewModel.setLanguage(AppLanguage.TURKISH)
        viewModel.setMode(ConversionMode.FORCE_H264)
        viewModel.setQualityPreset(QualityPreset.HIGH)
        viewModel.setDestination(OutputDestination.DOWNLOADS)

        assertEquals(ConversionType.VIDEO_TO_MP3, viewModel.uiState.value.conversionType)
        assertEquals(AppLanguage.TURKISH, viewModel.uiState.value.language)
        assertEquals(ConversionMode.FORCE_H264, viewModel.uiState.value.mode)
        assertEquals(QualityPreset.HIGH, viewModel.uiState.value.qualityPreset)
        assertEquals(OutputDestination.DOWNLOADS, viewModel.uiState.value.destination)

        viewModel.resetAdvancedDefaults()
        assertEquals(ConversionMode.SMART, viewModel.uiState.value.mode)
        assertEquals(QualityPreset.BALANCED, viewModel.uiState.value.qualityPreset)

        // Reset defaults
        viewModel.setConversionType(ConversionType.VIDEO_TO_MP4)
        viewModel.setLanguage(AppLanguage.SYSTEM)
        viewModel.setDestination(OutputDestination.MOVIES)
    }

    @Test
    fun localization_resolvesTurkishAndEnglishCorrectly() {
        val trStrings = AppStrings.forLanguage(AppLanguage.TURKISH)
        val enStrings = AppStrings.forLanguage(AppLanguage.ENGLISH)
        val sysTrStrings = AppStrings.forLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("tr-TR"))

        assertTrue(trStrings.isTurkish)
        assertEquals("AVI MP4 Dönüştürücü", trStrings.appTitle)
        assertEquals("Gelişmiş Ayarlar", trStrings.advancedSettingsTitle)
        assertEquals("Otomatik Güncelleme", trStrings.autoUpdateTitle)

        assertFalse(enStrings.isTurkish)
        assertEquals("AVI to MP4 Converter", enStrings.appTitle)

        assertTrue(sysTrStrings.isTurkish)
    }

    @Test
    fun versionComparator_detectsNewerVersionsAndApkNames() {
        val remoteNewerSemver = RemoteVersionInfo(
            versionName = "v1.2.0",
            versionCode = 3,
            apkDownloadUrl = "https://example.com/app.apk"
        )
        val remoteSameVersion = RemoteVersionInfo(
            versionName = "1.1.0",
            versionCode = 2,
            apkDownloadUrl = "https://example.com/app.apk"
        )
        val remoteHigherCode = RemoteVersionInfo(
            versionName = "1.1.0",
            versionCode = 3,
            apkDownloadUrl = "https://example.com/app.apk"
        )

        assertTrue(VersionComparator.isRemoteNewer("1.1.0", 2, remoteNewerSemver))
        assertFalse(VersionComparator.isRemoteNewer("1.1.0", 2, remoteSameVersion))
        assertTrue(VersionComparator.isRemoteNewer("1.1.0", 2, remoteHigherCode))
        assertEquals(
            "1.2.0",
            VersionComparator.extractVersionFromApkFileName("AVI-to-MP4-Converter-v1.2.0.apk")
        )
    }

    @Test
    fun gitHubUpdateChecker_parsesVersionJsonReleasesAndContents() {
        val sampleSha = "a".repeat(64)
        val versionJson = """
            {
              "versionCode": 3,
              "versionName": "1.2.0",
              "apkUrl": "https://github.com/ksemiz/avi-convertor-app/raw/main/AVI-to-MP4-Converter-v1.2.0.apk",
              "sha256": "$sampleSha",
              "notesTr": "Yeni Türkçe dil ve otomatik güncelleme"
            }
        """.trimIndent()
        val parsedVersion = GitHubUpdateChecker.parseVersionJson(versionJson)
        assertNotNull(parsedVersion)
        assertEquals("1.2.0", parsedVersion?.versionName)
        assertEquals(3, parsedVersion?.versionCode)
        assertEquals(sampleSha, parsedVersion?.sha256)

        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://github.com/ksemiz/avi-convertor-app/raw/main/app.apk"))
        assertTrue(GitHubUpdateChecker.isTrustedGitHubUrl("https://objects.githubusercontent.com/github-production-release-asset/123"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("http://github.com/ksemiz/avi-convertor-app/raw/main/app.apk"))
        assertFalse(GitHubUpdateChecker.isTrustedGitHubUrl("https://evil.example.com/app.apk"))

        val releaseJson = """
            {
              "tag_name": "v1.3.0",
              "body": "Faster conversion",
              "assets": [
                {
                  "name": "AVI-to-MP4-Converter-v1.3.0.apk",
                  "browser_download_url": "https://github.com/ksemiz/avi-convertor-app/releases/download/v1.3.0/AVI-to-MP4-Converter-v1.3.0.apk"
                }
              ]
            }
        """.trimIndent()
        val parsedRelease = GitHubUpdateChecker.parseGitHubReleaseJson(releaseJson)
        assertNotNull(parsedRelease)
        assertEquals("1.3.0", parsedRelease?.versionName)

        val contentsJson = """
            [
              {
                "name": "AVI-to-MP4-Converter-v1.4.0.apk",
                "download_url": "https://raw.githubusercontent.com/ksemiz/avi-convertor-app/main/AVI-to-MP4-Converter-v1.4.0.apk"
              }
            ]
        """.trimIndent()
        val parsedContents = GitHubUpdateChecker.parseGitHubContentsJson(contentsJson, null)
        assertNotNull(parsedContents)
        assertEquals("1.4.0", parsedContents?.versionName)
    }

    @Test
    fun pushNotificationManager_resolvesLocalizedPayloadsAndUpdateTriggers() {
        val localizedData = mapOf(
            "type" to "update",
            "titleTr" to "Yeni Sürüm",
            "bodyTr" to "Hemen güncelleyin",
            "titleEn" to "New Version",
            "bodyEn" to "Update now"
        )
        val trResolved = PushNotificationManager.resolvePayload(localizedData, null, null, isTurkish = true)
        assertNotNull(trResolved)
        assertEquals("Yeni Sürüm", trResolved?.title)
        assertEquals("Hemen güncelleyin", trResolved?.body)
        assertTrue(trResolved?.isUpdateTrigger == true)

        val enResolved = PushNotificationManager.resolvePayload(localizedData, null, null, isTurkish = false)
        assertNotNull(enResolved)
        assertEquals("New Version", enResolved?.title)
        assertEquals("Update now", enResolved?.body)
        assertTrue(enResolved?.isUpdateTrigger == true)

        val genericFallback = PushNotificationManager.resolvePayload(
            data = mapOf("title" to "Duyuru", "body" to "Merhaba"),
            fallbackTitle = null,
            fallbackBody = null,
            isTurkish = false
        )
        assertNotNull(genericFallback)
        assertEquals("Duyuru", genericFallback?.title)
        assertEquals("Merhaba", genericFallback?.body)
        assertFalse(genericFallback?.isUpdateTrigger == true)

        val empty = PushNotificationManager.resolvePayload(emptyMap(), null, null, isTurkish = true)
        assertNull(empty)
    }
}
