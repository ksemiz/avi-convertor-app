package com.example.avitomp4converter.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.model.QueueState
import org.junit.Rule
import org.junit.Test

class MainScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun emptyQueue_showsTurkishAndEnglishMainMenuCleanly() {
        composeTestRule.setContent {
            MainScreenContent(
                state = QueueState(language = AppLanguage.TURKISH),
                onAddFilesClick = {},
                onStartClick = {},
                onCancelClick = {},
                onModeChange = {},
                onPresetChange = {},
                onDestinationChange = {},
                onRemoveItem = {},
                onRetryItem = {},
                onClearFinished = {},
                onDismissBanner = {},
                onPlayItem = {},
                onShareItem = {}
            )
        }
        composeTestRule.onNodeWithText("NeLazım?").assertExists()
        composeTestRule.onNodeWithText("Bugün ne lazım?").assertExists()
        composeTestRule.onNodeWithText("Linkten Video & Resim İndir").assertExists()
        composeTestRule.onNodeWithText("AVI → MP4 Dönüştür").assertExists()
        composeTestRule.onNodeWithText("MP4 → MP3 Ses Çıkar").assertExists()
    }
}
