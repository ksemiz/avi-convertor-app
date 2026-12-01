package com.example.avitomp4converter.ui.main

import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import junit.framework.TestCase.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MainScreenViewModelTest {

    @Test
    fun toMp4FileName_replacesAviExtensionAndSanitizes() {
        assertEquals("holiday_clip.mp4", MediaSaver.toMp4FileName("holiday_clip.AVI"))
        assertEquals("camera.2026.mp4", MediaSaver.toMp4FileName("camera.2026.avi"))
    }

    @Test
    fun viewModel_updatesSettingsCleanly() = runTest {
        val viewModel = MainScreenViewModel()
        viewModel.setMode(ConversionMode.FORCE_H264)
        viewModel.setQualityPreset(QualityPreset.HIGH)
        viewModel.setDestination(OutputDestination.DOWNLOADS)

        assertEquals(ConversionMode.FORCE_H264, viewModel.uiState.value.mode)
        assertEquals(QualityPreset.HIGH, viewModel.uiState.value.qualityPreset)
        assertEquals(OutputDestination.DOWNLOADS, viewModel.uiState.value.destination)

        // Reset defaults
        viewModel.setMode(ConversionMode.SMART)
        viewModel.setQualityPreset(QualityPreset.BALANCED)
        viewModel.setDestination(OutputDestination.MOVIES)
    }
}
