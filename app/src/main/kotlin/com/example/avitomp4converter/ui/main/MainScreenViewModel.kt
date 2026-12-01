package com.example.avitomp4converter.ui.main

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.model.QueueState
import kotlinx.coroutines.flow.StateFlow

class MainScreenViewModel : ViewModel() {

    val uiState: StateFlow<QueueState> = ConversionQueueManager.state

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

    fun setMode(mode: ConversionMode) {
        ConversionQueueManager.setMode(mode)
    }

    fun setQualityPreset(preset: QualityPreset) {
        ConversionQueueManager.setQualityPreset(preset)
    }

    fun setDestination(destination: OutputDestination) {
        ConversionQueueManager.setDestination(destination)
    }

    fun dismissBanner() {
        ConversionQueueManager.dismissBanner()
    }
}
