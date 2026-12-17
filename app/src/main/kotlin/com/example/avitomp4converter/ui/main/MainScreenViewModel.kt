package com.example.avitomp4converter.ui.main

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import com.example.avitomp4converter.downloader.AnalyzedMedia
import com.example.avitomp4converter.downloader.DownloadOption
import com.example.avitomp4converter.downloader.DownloaderUiState
import com.example.avitomp4converter.downloader.LinkDownloadManager
import com.example.avitomp4converter.downloader.MediaKind
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.model.QueueState
import com.example.avitomp4converter.sticker.SoundStickerManager
import com.example.avitomp4converter.sticker.SoundStickerUiState
import com.example.avitomp4converter.sticker.StickerAudioMode
import com.example.avitomp4converter.sticker.StickerCropMode
import com.example.avitomp4converter.update.GitHubUpdateManager
import com.example.avitomp4converter.update.UpdateUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainScreenViewModel : ViewModel() {

    val uiState: StateFlow<QueueState> = ConversionQueueManager.state
    val updateState: StateFlow<UpdateUiState> = GitHubUpdateManager.state
    val downloaderState: StateFlow<DownloaderUiState> = LinkDownloadManager.state
    val stickerState: StateFlow<SoundStickerUiState> = SoundStickerManager.state

    private val _requestedScreen = MutableStateFlow<AppScreen?>(null)
    val requestedScreen: StateFlow<AppScreen?> = _requestedScreen.asStateFlow()

    fun consumeRequestedScreen() {
        _requestedScreen.value = null
    }

    fun consumeOpenDownloadScreenRequest() {
        LinkDownloadManager.consumeOpenTabRequest()
    }

    fun consumeOpenConverterScreenRequest() {
        ConversionQueueManager.consumeOpenConverterType()
    }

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

    // Link Downloader actions
    fun updateDownloadUrl(url: String) {
        LinkDownloadManager.updateUrlInput(url)
    }

    fun clearDownloadUrl() {
        LinkDownloadManager.clearUrlInput()
    }

    fun setClipboardSuggestion(rawText: String?) {
        LinkDownloadManager.setClipboardSuggestion(rawText)
    }

    fun applyClipboardSuggestionAndAnalyze(context: Context) {
        LinkDownloadManager.applyClipboardSuggestionAndAnalyze(context)
    }

    fun analyzeDownloadLink(context: Context) {
        LinkDownloadManager.analyzeLink(context)
    }

    fun cancelLinkAnalysis() {
        LinkDownloadManager.cancelAnalysis()
    }

    fun selectDownloadFilter(kind: MediaKind?) {
        LinkDownloadManager.selectKindFilter(kind)
    }

    fun startLinkDownload(context: Context, media: AnalyzedMedia, option: DownloadOption) {
        LinkDownloadManager.startDownload(context, media, option)
    }

    fun startDownloadAllImages(context: Context, media: AnalyzedMedia) {
        LinkDownloadManager.startDownloadAllImages(context, media)
    }

    fun cancelDownloadTask(context: Context, taskId: String) {
        LinkDownloadManager.cancelTask(context, taskId)
    }

    fun retryDownloadTask(context: Context, taskId: String) {
        LinkDownloadManager.retryTask(context, taskId)
    }

    fun removeDownloadTask(taskId: String) {
        LinkDownloadManager.removeTask(taskId)
    }

    fun clearFinishedDownloads() {
        LinkDownloadManager.clearFinished()
    }

    fun dismissDownloadBanner() {
        LinkDownloadManager.dismissBanner()
    }

    fun updateDownloadEngine(context: Context) {
        LinkDownloadManager.updateExtractorEngine(context)
    }

    fun sendDownloadedVideoToMp3Converter(context: Context, uri: Uri) {
        ConversionQueueManager.setConversionType(ConversionType.VIDEO_TO_MP3, context)
        ConversionQueueManager.addUris(context, listOf(uri), type = ConversionType.VIDEO_TO_MP3)
        _requestedScreen.value = AppScreen.MP4_TO_MP3
    }

    // WhatsApp Sound Sticker actions
    fun selectStickerVideo(context: Context, uri: Uri) {
        SoundStickerManager.selectVideo(context, uri)
    }

    fun selectStickerAudio(context: Context, uri: Uri) {
        SoundStickerManager.selectAudio(context, uri)
    }

    fun clearStickerVideo() {
        SoundStickerManager.clearVideo()
    }

    fun clearStickerAudio() {
        SoundStickerManager.clearAudio()
    }

    fun setStickerVideoStart(startSec: Float) {
        SoundStickerManager.setVideoStartSec(startSec)
    }

    fun setStickerAudioStart(startSec: Float) {
        SoundStickerManager.setAudioStartSec(startSec)
    }

    fun setStickerDuration(durationSec: Float) {
        SoundStickerManager.setDurationSec(durationSec)
    }

    fun setStickerCropMode(cropMode: StickerCropMode) {
        SoundStickerManager.setCropMode(cropMode)
    }

    fun setStickerAudioMode(audioMode: StickerAudioMode) {
        SoundStickerManager.setAudioMode(audioMode)
    }

    fun setStickerLoopShortVideo(enabled: Boolean) {
        SoundStickerManager.setLoopShortVideo(enabled)
    }

    fun createSoundSticker(context: Context) {
        SoundStickerManager.createSticker(context)
    }

    fun cancelSoundStickerBuild() {
        SoundStickerManager.cancelBuild()
    }

    fun dismissStickerBanner() {
        SoundStickerManager.dismissBanner()
    }

    fun removeCreatedSticker(id: String) {
        SoundStickerManager.removeCreatedSticker(id)
    }

    fun clearCreatedStickers() {
        SoundStickerManager.clearCreatedStickers()
    }
}
