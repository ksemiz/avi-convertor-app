package com.example.avitomp4converter.ui.main

import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.update.GitHubUpdateChecker
import com.example.avitomp4converter.update.RemoteVersionInfo
import com.example.avitomp4converter.update.VersionComparator
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertNotNull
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
    fun viewModel_updatesLanguageAndAdvancedSettingsAndResets() = runTest {
        val viewModel = MainScreenViewModel()
        viewModel.setLanguage(AppLanguage.TURKISH)
        viewModel.setMode(ConversionMode.FORCE_H264)
        viewModel.setQualityPreset(QualityPreset.HIGH)
        viewModel.setDestination(OutputDestination.DOWNLOADS)

        assertEquals(AppLanguage.TURKISH, viewModel.uiState.value.language)
        assertEquals(ConversionMode.FORCE_H264, viewModel.uiState.value.mode)
        assertEquals(QualityPreset.HIGH, viewModel.uiState.value.qualityPreset)
        assertEquals(OutputDestination.DOWNLOADS, viewModel.uiState.value.destination)

        viewModel.resetAdvancedDefaults()
        assertEquals(ConversionMode.SMART, viewModel.uiState.value.mode)
        assertEquals(QualityPreset.BALANCED, viewModel.uiState.value.qualityPreset)

        // Reset defaults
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
        val versionJson = """
            {
              "versionCode": 3,
              "versionName": "1.2.0",
              "apkUrl": "https://github.com/ksemiz/avi-convertor-app/raw/main/AVI-to-MP4-Converter-v1.2.0.apk",
              "notesTr": "Yeni Türkçe dil ve otomatik güncelleme"
            }
        """.trimIndent()
        val parsedVersion = GitHubUpdateChecker.parseVersionJson(versionJson)
        assertNotNull(parsedVersion)
        assertEquals("1.2.0", parsedVersion?.versionName)
        assertEquals(3, parsedVersion?.versionCode)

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
}
