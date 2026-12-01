package com.example.avitomp4converter.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.example.avitomp4converter.model.QueueState
import org.junit.Rule
import org.junit.Test

class MainScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun emptyQueue_showsTitleAndChooseAviButton() {
        composeTestRule.setContent {
            MainScreenContent(
                state = QueueState(),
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
        composeTestRule.onNodeWithText("AVI to MP4 Converter").assertExists()
        composeTestRule.onNodeWithText("Choose AVI Files").assertExists()
    }
}
