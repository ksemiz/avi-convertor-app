package com.example.avitomp4converter.ui.main

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.model.QueueState
import com.example.avitomp4converter.update.GitHubUpdateManager
import com.example.avitomp4converter.update.UpdateUiState
import kotlinx.coroutines.flow.StateFlow

class MainScreenViewModel : ViewModel() {

    val uiState: StateFlow<QueueState> = ConversionQueueManager.state
    val updateState: StateFlow<UpdateUiState> = GitHubUpdateManager.state

    fun addFiles(context: Context, uris: List<Uri>) {
        ConversionQueueManager.addUris(context, uris)
    }

    fun startConversion(context: Context) {
        ConversionQueueManager.startQueue(context)
    }

    fun cancelConversion() {
        ConversionQueueManager.cancelQueue()
    }

    fun removeItem(id: String) {
        ConversionQueueManager.removeItem(id)
    }

    fun retryItem(context: Context, id: String? = null) {
        ConversionQueueManager.retryFailedOrCancelled(context, id)
    }

    fun clearFinished() {
        ConversionQueueManager.clearFinished()
    }

    fun setLanguage(language: AppLanguage, context: Context? = null) {
        ConversionQueueManager.setLanguage(language, context)
    }

    fun setConversionType(type: ConversionType, context: Context? = null) {
        ConversionQueueManager.setConversionType(type, context)
    }

    fun setMode(mode: ConversionMode, context: Context? = null) {
        ConversionQueueManager.setMode(mode, context)
    }

    fun setQualityPreset(preset: QualityPreset, context: Context? = null) {
        ConversionQueueManager.setQualityPreset(preset, context)
    }

    fun setDestination(destination: OutputDestination, context: Context? = null) {
        ConversionQueueManager.setDestination(destination, context)
    }

    fun resetAdvancedDefaults(context: Context? = null) {
        ConversionQueueManager.resetAdvancedDefaults(context)
    }

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        GitHubUpdateManager.setAutoUpdateEnabled(context, enabled)
    }

    fun checkForUpdates(context: Context) {
        GitHubUpdateManager.checkForUpdates(context, manual = true)
    }

    fun triggerUpdateInstall(context: Context) {
        GitHubUpdateManager.startUpdateNow(context)
    }

    fun openInstallPermissionSettings(context: Context) {
        GitHubUpdateManager.openInstallPermissionSettings(context)
    }

    fun dismissBanner() {
        ConversionQueueManager.dismissBanner()
    }
}
