package com.example.avitomp4converter.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.avitomp4converter.downloader.DownloadStatus
import com.example.avitomp4converter.downloader.MediaKind
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.ItemStatus
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.sticker.StickerAudioMode
import com.example.avitomp4converter.sticker.StickerCropMode
import java.util.Locale

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    TURKISH("tr"),
    ENGLISH("en");

    fun isTurkish(systemLocale: Locale = Locale.getDefault()): Boolean {
        return when (this) {
            TURKISH -> true
            ENGLISH -> false
            SYSTEM -> systemLocale.language.equals("tr", ignoreCase = true)
        }
    }

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
        }
    }
}

interface AppText {
    val isTurkish: Boolean
    val appTitle: String
    val appSubtitle: String
    val signatureText: String
    val navHome: String
    val navSettings: String
    val addAviShort: String

    // Main Menu / Home
    val heroTitle: String
    val heroSubtitle: String
    val chooseAviFiles: String
    val quickFolderLabel: String
    val quickModeLabel: String
    val tapToCustomize: String
    val queueHeader: (completed: Int, total: Int) -> String
    val clearFinished: String
    val removeQueueItem: String
    val dismiss: String

    // Queue item & bottom bar
    val stepAnalyzing: String
    val stepSaving: String
    val stepConverting: (fileName: String) -> String
    val savedLabel: (path: String, size: String) -> String
    val playMp4: String
    val share: String
    val retry: String
    val addMore: String
    val convertCount: (count: Int) -> String
    val retryCount: (count: Int) -> String
    val allConverted: String
    val cancelBatch: String
    val backgroundActive: (percent: Int) -> String

    // Status pills & banners
    fun statusLabel(status: ItemStatus): String
    fun modeTitle(mode: ConversionMode): String
    fun modeSubtitle(mode: ConversionMode): String
    fun qualityLabel(preset: QualityPreset): String
    fun qualityDetail(preset: QualityPreset): String
    fun destinationLabel(destination: OutputDestination): String
    val badgeLosslessCopy: String
    val badgeVideoCopyAac: String
    fun badgeH264Encode(preset: QualityPreset): String

    val bannerAddedFiles: (count: Int) -> String
    val bannerCancelled: String
    val bannerAllSaved: (count: Int, folder: String) -> String
    val bannerMixedResult: (done: Int, failed: Int) -> String
    val bannerFailedCount: (failed: Int) -> String

    // Notifications (Conversion)
    val notifConvertingTitle: (current: Int, total: Int, name: String) -> String
    val notifPreparingTitle: String
    val notifCancelAction: String
    val notifCompleteTitle: String
    val notifFinishedMixedTitle: (done: Int, failed: Int) -> String
    val notifSavedBody: (count: Int, folder: String) -> String
    val notifInspectBody: String

    // Settings (Simple + Advanced)
    val settingsHeaderTitle: String
    val settingsHeaderSubtitle: String
    val languageSectionTitle: String
    val languageSystem: String
    val saveLocationTitle: String
    val saveLocationSubtitle: String

    val autoUpdateTitle: String
    val autoUpdateSubtitle: String
    val currentVersionLabel: (version: String) -> String
    val checkUpdatesButton: String
    val checkingUpdatesLabel: String
    val upToDateLabel: String
    val updateAvailableBannerTitle: (version: String) -> String
    val updateAvailableBannerSubtitle: String
    val updateDownloadingLabel: (version: String, percent: Int) -> String
    val updateReadyLabel: (version: String) -> String
    val updateNowButton: (version: String) -> String
    val installReadyButton: (version: String) -> String
    val grantInstallPermissionTitle: String
    val grantInstallPermissionDesc: String
    val grantInstallPermissionButton: String
    val updateCheckError: (msg: String) -> String

    // Notifications (Auto-Update)
    val notifUpdateAvailableTitle: (version: String) -> String
    val notifUpdateAutoDownloadingBody: String
    val notifUpdateTapToInstallBody: String
    val notifUpdateDownloadingTitle: (version: String, percent: Int) -> String
    val notifUpdateReadyTitle: (version: String) -> String
    val notifUpdateReadyBody: String
    val notifUpdatePermissionBody: String
    val notifUpdateSuccessTitle: (version: String) -> String
    val notifUpdateActionInstall: String

    // Advanced Settings
    val advancedSettingsTitle: String
    val advancedSettingsSubtitle: String
    val showAdvanced: String
    val hideAdvanced: String
    val conversionModeTitle: String
    val qualityPresetTitle: String
    val resetDefaultsButton: String

    // Toasts / Choosers
    val noVideoPlayerToast: String
    val shareChooserTitle: String
    val shareErrorToast: String

    // MP4 -> MP3
    val conversionTypeTitle: String
    fun conversionTypeLabel(type: ConversionType): String
    fun conversionTypeDetail(type: ConversionType): String
    val heroTitleMp3: String
    val heroSubtitleMp3: String
    val chooseMp3SourceFiles: String
    val addVideoShort: String
    val playMp3: String
    val badgeMp3Copy: String
    fun badgeMp3Encode(preset: QualityPreset): String
    fun mp3QualityDetail(preset: QualityPreset): String
    val errorNoAudioTrack: String
    val noAudioPlayerToast: String
    val shareMp3ChooserTitle: String

    // Link Downloader (SaveFrom-style)
    val navDownload: String
    val dlHeroTitle: String
    val dlHeroSubtitle: String
    val dlUrlPlaceholder: String
    val dlPasteButton: String
    val dlClipboardSuggestion: (url: String) -> String
    val dlAnalyzeButton: String
    val dlAnalyzingLabel: String
    val dlCancelAnalysis: String
    val dlSupportedTitle: String
    val dlSupportedSubtitle: String
    val dlFilterAll: String
    fun dlKindLabel(kind: MediaKind): String
    val dlRecommendedBadge: String
    val dlDownloadButton: String
    val dlDownloadAllImages: (count: Int) -> String
    val dlDownloadsHeader: (count: Int) -> String
    val dlClearFinished: String
    fun dlStatusLabel(status: DownloadStatus): String
    val dlStepDownloading: String
    val dlStepProcessing: String
    val dlStepSaving: String
    val dlOpenVideo: String
    val dlOpenImage: String
    val dlOpenAudio: String
    val dlConvertToMp3: String
    val dlNoImageViewerToast: String
    val dlShareImageChooserTitle: String
    val dlStatusCancelled: String
    val dlBannerStarted: (title: String) -> String
    val dlBannerCompleted: (path: String) -> String
    val dlErrorInvalidUrl: String
    fun dlErrorNoMedia(detail: String?): String
    fun dlErrorAnalyzeFailed(detail: String): String
    val dlEngineTitle: String
    val dlEngineSubtitle: String
    val dlEngineUpdateButton: String
    val dlEngineUpdating: String
    val dlEngineUpdated: String
    val dlEngineAlreadyUpToDate: String
    fun dlEngineUpdateFailed(detail: String): String

    // Dashboard (Tool List Home)
    val dashboardKicker: String
    val dashboardHeadline: String
    val dashboardSubtitle: String
    val toolLinkTitle: String
    val toolLinkSubtitle: String
    val toolLinkTags: List<String>
    val toolAviTitle: String
    val toolAviSubtitle: String
    val toolAviTags: List<String>
    val toolMp3Title: String
    val toolMp3Subtitle: String
    val toolMp3Tags: List<String>
    val dashboardSettingsTitle: String
    val dashboardActiveTasks: (count: Int) -> String
    val back: String

    // WhatsApp Sound Sticker Creator
    val toolStickerTitle: String
    val toolStickerSubtitle: String
    val toolStickerTags: List<String>
    val stickerHeroTitle: String
    val stickerHeroSubtitle: String
    val stickerLimitsTitle: String
    val stickerLimitCanvasChip: String
    val stickerLimitDurationChip: String
    val stickerLimitCodecChip: String
    val stickerLimitsNote: String
    val stickerVideoSectionTitle: String
    val stickerPickVideoButton: String
    val stickerChangeVideoButton: String
    val stickerVideoProbing: String
    val stickerVideoStartLabel: (sec: Float) -> String
    val stickerVideoTrimNote: String
    val stickerAudioSectionTitle: String
    val stickerPickAudioButton: String
    val stickerChangeAudioButton: String
    val stickerAudioProbing: String
    val stickerAudioStartLabel: (sec: Float) -> String
    val stickerPreviewAudioButton: String
    val stickerStopAudioButton: String
    val stickerOptionsSectionTitle: String
    val stickerDurationLabel: (sec: Float, maxSec: Float) -> String
    val stickerCompliantBadge: String
    val stickerCropModeTitle: String
    fun stickerCropModeLabel(mode: StickerCropMode): String
    val stickerAudioModeTitle: String
    fun stickerAudioModeLabel(mode: StickerAudioMode): String
    val stickerLoopShortVideoTitle: String
    val stickerLoopShortVideoSubtitle: String
    val stickerCreateButton: String
    val stickerMissingInputsHint: String
    val stickerCancelButton: String
    val stickerStatusPreparing: String
    val stickerStatusEncoding: (percent: Int) -> String
    val stickerStatusSaving: String
    val stickerResultsHeader: (count: Int) -> String
    val stickerClearResults: String
    val stickerPlayButton: String
    val stickerShareButton: String
    val stickerOpenWhatsAppButton: String
    val stickerWhatsAppNotInstalledToast: String
    val stickerGuideTitle: String
    val stickerGuideSteps: List<String>
    val stickerBannerCreated: (path: String) -> String
    val stickerBannerCancelled: String
    val stickerErrorMissingInputs: String
    val stickerErrorNoVideo: String
    val stickerErrorNoAudio: String
    fun stickerErrorReadFailed(detail: String): String
    fun stickerErrorBuildFailed(detail: String): String
}

object EnglishStrings : AppText {
    override val isTurkish = false
    override val appTitle = "MediaKnife"
    override val appSubtitle = "Media Swiss Knife • Convert & Save"
    override val signatureText = "by Nostraq for you"
    override val navHome = "Convert"
    override val navSettings = "Settings"
    override val addAviShort = "Add AVI"

    override val heroTitle = "Convert AVI Videos to MP4"
    override val heroSubtitle = "Select one or multiple .avi videos. Compatible streams copy in seconds; older codecs automatically convert to universal H.264 MP4."
    override val chooseAviFiles = "Choose AVI Files"
    override val quickFolderLabel = "Save Folder"
    override val quickModeLabel = "Mode & Quality"
    override val tapToCustomize = "Tap to change in Settings"
    override val queueHeader: (Int, Int) -> String = { done, total -> "Conversion Queue ($done/$total done)" }
    override val clearFinished = "Clear Finished"
    override val removeQueueItem = "Remove from queue"
    override val dismiss = "Dismiss"

    override val stepAnalyzing = "Inspecting media streams…"
    override val stepSaving = "Saving file to storage…"
    override val stepConverting: (String) -> String = { name -> "Converting → $name" }
    override val savedLabel: (String, String) -> String = { path, size -> "Saved: $path ($size)" }
    override val playMp4 = "Play MP4"
    override val share = "Share"
    override val retry = "Retry"
    override val addMore = "Add More"
    override val convertCount: (Int) -> String = { count -> "Convert ($count)" }
    override val retryCount: (Int) -> String = { count -> "Retry ($count)" }
    override val allConverted = "All Converted"
    override val cancelBatch = "Cancel Conversion"
    override val backgroundActive: (Int) -> String = { pct -> "Background service active • $pct% total" }

    override fun statusLabel(status: ItemStatus): String = when (status) {
        ItemStatus.QUEUED -> "Queued"
        ItemStatus.ANALYZING -> "Probing"
        ItemStatus.CONVERTING -> "Encoding"
        ItemStatus.SAVING -> "Saving"
        ItemStatus.COMPLETED -> "Done"
        ItemStatus.FAILED -> "Failed"
        ItemStatus.CANCELLED -> "Cancelled"
    }

    override fun modeTitle(mode: ConversionMode): String = when (mode) {
        ConversionMode.SMART -> "Smart Auto"
        ConversionMode.FORCE_H264 -> "Universal H.264"
    }

    override fun modeSubtitle(mode: ConversionMode): String = when (mode) {
        ConversionMode.SMART -> "Instant lossless copy when codecs fit MP4; H.264 + AAC otherwise"
        ConversionMode.FORCE_H264 -> "Always re-encode to H.264 + AAC for maximum device compatibility"
    }

    override fun qualityLabel(preset: QualityPreset): String = when (preset) {
        QualityPreset.HIGH -> "High"
        QualityPreset.BALANCED -> "Balanced"
        QualityPreset.COMPACT -> "Compact"
    }

    override fun qualityDetail(preset: QualityPreset): String = when (preset) {
        QualityPreset.HIGH -> "Best visual clarity (CRF 19)"
        QualityPreset.BALANCED -> "Recommended size & quality (CRF 23)"
        QualityPreset.COMPACT -> "Smaller MP4 file size (CRF 28)"
    }

    override fun destinationLabel(destination: OutputDestination): String = when (destination) {
        OutputDestination.MOVIES -> "Gallery & Music"
        OutputDestination.DOWNLOADS -> "Downloads"
    }

    override val badgeLosslessCopy = "Lossless Fast Copy"
    override val badgeVideoCopyAac = "Video Copy + AAC"
    override fun badgeH264Encode(preset: QualityPreset) = "H.264 + AAC (${qualityLabel(preset)})"

    override val bannerAddedFiles: (Int) -> String = { count ->
        "Added $count file${if (count > 1) "s" else ""} to queue"
    }
    override val bannerCancelled = "Conversion cancelled"
    override val bannerAllSaved: (Int, String) -> String = { count, folder ->
        "All $count file${if (count > 1) "s" else ""} saved to $folder"
    }
    override val bannerMixedResult: (Int, Int) -> String = { done, failed ->
        "Completed $done, failed $failed"
    }
    override val bannerFailedCount: (Int) -> String = { failed ->
        "Conversion failed ($failed file${if (failed > 1) "s" else ""})"
    }

    override val notifConvertingTitle: (Int, Int, String) -> String = { cur, total, name ->
        "Converting $cur of $total • $name"
    }
    override val notifPreparingTitle = "Preparing conversion…"
    override val notifCancelAction = "Cancel"
    override val notifCompleteTitle = "Conversion complete"
    override val notifFinishedMixedTitle: (Int, Int) -> String = { done, failed ->
        "Conversion finished ($done done, $failed failed)"
    }
    override val notifSavedBody: (Int, String) -> String = { count, folder ->
        "Saved $count file${if (count > 1) "s" else ""} to $folder"
    }
    override val notifInspectBody = "Tap to inspect conversion details"

    override val settingsHeaderTitle = "Simple Settings"
    override val settingsHeaderSubtitle = "Language, save folder, and automatic GitHub updates"
    override val languageSectionTitle = "App Language"
    override val languageSystem = "System"
    override val saveLocationTitle = "Save Folder"
    override val saveLocationSubtitle = "Where converted MP4 videos (Movies) and MP3 files (Music) are saved"

    override val autoUpdateTitle = "Automatic Updates"
    override val autoUpdateSubtitle = "Notify when a new version is pushed to GitHub and update the app automatically"
    override val currentVersionLabel: (String) -> String = { v -> "Installed version: v$v" }
    override val checkUpdatesButton = "Check for Updates"
    override val checkingUpdatesLabel = "Checking GitHub for updates…"
    override val upToDateLabel = "You are on the latest version"
    override val updateAvailableBannerTitle: (String) -> String = { v -> "New Version v$v Available" }
    override val updateAvailableBannerSubtitle = "A new version was pushed to GitHub."
    override val updateDownloadingLabel: (String, Int) -> String = { v, pct -> "Downloading update v$v… $pct%" }
    override val updateReadyLabel: (String) -> String = { v -> "Update v$v downloaded and ready" }
    override val updateNowButton: (String) -> String = { v -> "Update to v$v" }
    override val installReadyButton: (String) -> String = { v -> "Install v$v Now" }
    override val grantInstallPermissionTitle = "Allow App Self-Updates"
    override val grantInstallPermissionDesc = "Enable 'Install unknown apps' once so updates pushed to GitHub can install automatically."
    override val grantInstallPermissionButton = "Allow Auto-Install"
    override val updateCheckError: (String) -> String = { msg -> "Update check failed: $msg" }

    override val notifUpdateAvailableTitle: (String) -> String = { v -> "New Version Available: v$v" }
    override val notifUpdateAutoDownloadingBody = "Pushed on GitHub • Downloading update automatically…"
    override val notifUpdateTapToInstallBody = "New version on GitHub • Tap to download and update"
    override val notifUpdateDownloadingTitle: (String, Int) -> String = { v, pct -> "Downloading Update v$v ($pct%)" }
    override val notifUpdateReadyTitle: (String) -> String = { v -> "Update v$v Ready to Install" }
    override val notifUpdateReadyBody = "Tap to complete installation"
    override val notifUpdatePermissionBody = "Tap once to allow automatic app updates"
    override val notifUpdateSuccessTitle: (String) -> String = { v -> "Updated to v$v successfully" }
    override val notifUpdateActionInstall = "Update Now"

    override val advancedSettingsTitle = "Advanced Settings"
    override val advancedSettingsSubtitle = "Codec mode & video quality options (optional)"
    override val showAdvanced = "Show"
    override val hideAdvanced = "Hide"
    override val conversionModeTitle = "Conversion Engine Mode"
    override val qualityPresetTitle = "Quality (H.264 video & MP3 audio)"
    override val resetDefaultsButton = "Reset to Recommended Defaults"

    override val noVideoPlayerToast = "No video player app found to open MP4."
    override val shareChooserTitle = "Share MP4 video"
    override val shareErrorToast = "Unable to open Share menu."

    override val conversionTypeTitle = "What do you need today?"
    override fun conversionTypeLabel(type: ConversionType): String = when (type) {
        ConversionType.VIDEO_TO_MP4 -> "AVI → MP4"
        ConversionType.VIDEO_TO_MP3 -> "MP4 → MP3"
    }
    override fun conversionTypeDetail(type: ConversionType): String = when (type) {
        ConversionType.VIDEO_TO_MP4 -> "Convert AVI videos into universal MP4 videos"
        ConversionType.VIDEO_TO_MP3 -> "Extract the sound of MP4 (or any) videos as MP3 music"
    }
    override val heroTitleMp3 = "Convert MP4 Videos to MP3"
    override val heroSubtitleMp3 = "Select one or more videos (MP4, MKV, MOV, AVI, 3GP…). The audio track is saved as an MP3 file to your Music folder."
    override val chooseMp3SourceFiles = "Choose MP4 Videos"
    override val addVideoShort = "Add MP4"
    override val playMp3 = "Play MP3"
    override val badgeMp3Copy = "Lossless MP3 Copy"
    override fun badgeMp3Encode(preset: QualityPreset) = "MP3 ${preset.mp3Bitrate.removeSuffix("k")} kbps"
    override fun mp3QualityDetail(preset: QualityPreset): String =
        "MP3 audio: ${preset.mp3Bitrate.removeSuffix("k")} kbps"
    override val errorNoAudioTrack = "This video has no audio track, so no MP3 can be created."
    override val noAudioPlayerToast = "No music player app found to open MP3."
    override val shareMp3ChooserTitle = "Share MP3 audio"

    override val navDownload = "Link Saver"
    override val dlHeroTitle = "Download Video & Image from Link"
    override val dlHeroSubtitle = "Paste any link from YouTube, Instagram, TikTok, X, Pinterest, Reddit, or a direct media URL to preview and save in HD."
    override val dlUrlPlaceholder = "Paste video or image link (https://…)"
    override val dlPasteButton = "Paste"
    override val dlClipboardSuggestion: (String) -> String = { url -> "Paste from clipboard: $url" }
    override val dlAnalyzeButton = "Find Media & Qualities"
    override val dlAnalyzingLabel = "Inspecting link & extracting media…"
    override val dlCancelAnalysis = "Cancel"
    override val dlSupportedTitle = "Works with popular platforms & direct links"
    override val dlSupportedSubtitle = "YouTube, Instagram, TikTok, X (Twitter), Facebook, Pinterest, Reddit, Vimeo, SoundCloud, and direct .mp4 / .jpg / .png / .m3u8 URLs."
    override val dlFilterAll = "All"
    override fun dlKindLabel(kind: MediaKind): String = when (kind) {
        MediaKind.VIDEO -> "Video"
        MediaKind.IMAGE -> "Image"
        MediaKind.AUDIO -> "Audio"
    }
    override val dlRecommendedBadge = "Best"
    override val dlDownloadButton = "Download"
    override val dlDownloadAllImages: (Int) -> String = { count -> "Download All Images ($count)" }
    override val dlDownloadsHeader: (Int) -> String = { count -> "Downloads ($count)" }
    override val dlClearFinished = "Clear Finished"
    override fun dlStatusLabel(status: DownloadStatus): String = when (status) {
        DownloadStatus.QUEUED -> "Queued"
        DownloadStatus.DOWNLOADING -> "Downloading"
        DownloadStatus.PROCESSING -> "Merging"
        DownloadStatus.SAVING -> "Saving"
        DownloadStatus.COMPLETED -> "Saved"
        DownloadStatus.FAILED -> "Failed"
        DownloadStatus.CANCELLED -> "Cancelled"
    }
    override val dlStepDownloading = "Downloading media…"
    override val dlStepProcessing = "Processing & merging streams…"
    override val dlStepSaving = "Saving to gallery / folder…"
    override val dlOpenVideo = "Play"
    override val dlOpenImage = "View"
    override val dlOpenAudio = "Play"
    override val dlConvertToMp3 = "To MP3"
    override val dlNoImageViewerToast = "No image viewer app found to open this image."
    override val dlShareImageChooserTitle = "Share image"
    override val dlStatusCancelled = "Download cancelled"
    override val dlBannerStarted: (String) -> String = { title -> "Downloading: $title" }
    override val dlBannerCompleted: (String) -> String = { path -> "Saved to $path" }
    override val dlErrorInvalidUrl = "Please enter a valid http/https link."
    override fun dlErrorNoMedia(detail: String?): String =
        if (!detail.isNullOrBlank()) "No downloadable video or image found at this link. ($detail)"
        else "No downloadable video or image found at this link."
    override fun dlErrorAnalyzeFailed(detail: String): String = "Could not inspect link: $detail"
    override val dlEngineTitle = "Link Extractor Engine (yt-dlp)"
    override val dlEngineSubtitle = "Update extractor rules if a social platform changes its format"
    override val dlEngineUpdateButton = "Update Extractor Engine"
    override val dlEngineUpdating = "Updating extractor engine…"
    override val dlEngineUpdated = "Extractor engine updated successfully"
    override val dlEngineAlreadyUpToDate = "Extractor engine is already up to date"
    override fun dlEngineUpdateFailed(detail: String): String = "Extractor update failed: $detail"

    override val dashboardKicker = "MEDIA SWISS KNIFE"
    override val dashboardHeadline = "What do you need today?"
    override val dashboardSubtitle = "Pick a tool and get it done in seconds."
    override val toolLinkTitle = "Download Video & Image"
    override val toolLinkSubtitle = "Save HD videos, photos & audio from YouTube, Instagram, TikTok, X & direct links"
    override val toolLinkTags = listOf("HD Video", "Photos", "MP3 Audio")
    override val toolAviTitle = "Convert AVI to MP4"
    override val toolAviSubtitle = "Convert AVI videos into universal H.264 MP4 with fast lossless copy or encode"
    override val toolAviTags = listOf("Lossless Copy", "Batch Queue")
    override val toolMp3Title = "Extract MP3 Audio"
    override val toolMp3Subtitle = "Extract audio tracks from MP4, MKV & MOV into crisp MP3 up to 320 kbps"
    override val toolMp3Tags = listOf("320 kbps", "Music Folder")
    override val dashboardSettingsTitle = "Settings & Preferences"
    override val dashboardActiveTasks: (Int) -> String = { count -> "$count active" }
    override val back = "Back"

    override val toolStickerTitle = "WhatsApp Sound Sticker"
    override val toolStickerSubtitle = "Combine a video and audio clip within WhatsApp's 5s & 512×512 limits"
    override val toolStickerTags = listOf("Max 5s", "512×512", "Video + Audio")
    override val stickerHeroTitle = "Create Sound Sticker"
    override val stickerHeroSubtitle = "Pick a video and an audio clip. Both are trimmed, cropped to 512×512, and encoded to WhatsApp's native sound sticker limits."
    override val stickerLimitsTitle = "WhatsApp Sound Sticker Limits"
    override val stickerLimitCanvasChip = "512×512 (1:1)"
    override val stickerLimitDurationChip = "Max 5.0s"
    override val stickerLimitCodecChip = "H.264 + AAC"
    override val stickerLimitsNote = "Video sound stickers support up to 5.0s in WhatsApp (static photo stickers allow up to 10s)."
    override val stickerVideoSectionTitle = "1. Select Video"
    override val stickerPickVideoButton = "Choose Video"
    override val stickerChangeVideoButton = "Change"
    override val stickerVideoProbing = "Inspecting video…"
    override val stickerVideoStartLabel: (Float) -> String = { sec -> String.format(Locale.US, "Video start: %.1fs", sec) }
    override val stickerVideoTrimNote = "Longer videos are trimmed to fit the 5.0s limit."
    override val stickerAudioSectionTitle = "2. Select Audio"
    override val stickerPickAudioButton = "Choose Audio"
    override val stickerChangeAudioButton = "Change"
    override val stickerAudioProbing = "Inspecting audio…"
    override val stickerAudioStartLabel: (Float) -> String = { sec -> String.format(Locale.US, "Audio start: %.1fs", sec) }
    override val stickerPreviewAudioButton = "Preview Audio"
    override val stickerStopAudioButton = "Stop"
    override val stickerOptionsSectionTitle = "3. Sticker Limits & Format"
    override val stickerDurationLabel: (Float, Float) -> String = { sec, maxSec ->
        String.format(Locale.US, "Sticker duration: %.1fs (max %.1fs)", sec, maxSec)
    }
    override val stickerCompliantBadge = "Within WhatsApp limits ✓"
    override val stickerCropModeTitle = "Square Framing (512×512)"
    override fun stickerCropModeLabel(mode: StickerCropMode): String = when (mode) {
        StickerCropMode.CENTER_CROP -> "Fill & Crop (1:1)"
        StickerCropMode.FIT_BLUR -> "Blur Background"
        StickerCropMode.FIT_BLACK -> "Fit (Black Bars)"
    }
    override val stickerAudioModeTitle = "Audio Mix"
    override fun stickerAudioModeLabel(mode: StickerAudioMode): String = when (mode) {
        StickerAudioMode.SELECTED_AUDIO_ONLY -> "Selected Audio Only"
        StickerAudioMode.MIX_WITH_VIDEO -> "Mix with Video Audio"
    }
    override val stickerLoopShortVideoTitle = "Loop short video"
    override val stickerLoopShortVideoSubtitle = "Repeat short clips seamlessly to match the audio duration"
    override val stickerCreateButton = "Create Sound Sticker"
    override val stickerMissingInputsHint = "Select both a video and an audio file to continue"
    override val stickerCancelButton = "Cancel"
    override val stickerStatusPreparing = "Preparing media files…"
    override val stickerStatusEncoding: (Int) -> String = { pct -> "Encoding 512×512 sound sticker… $pct%" }
    override val stickerStatusSaving = "Saving sticker to Gallery…"
    override val stickerResultsHeader: (Int) -> String = { count -> "Ready Sound Stickers ($count)" }
    override val stickerClearResults = "Clear List"
    override val stickerPlayButton = "Preview"
    override val stickerShareButton = "Share"
    override val stickerOpenWhatsAppButton = "Open WhatsApp"
    override val stickerWhatsAppNotInstalledToast = "WhatsApp is not installed on this device."
    override val stickerGuideTitle = "How to add in WhatsApp?"
    override val stickerGuideSteps = listOf(
        "1. Open any chat in WhatsApp → Stickers → Create (+).",
        "2. Pick the saved 512×512 sticker video from your Gallery.",
        "3. WhatsApp keeps the 5s sound automatically — tap Send!"
    )
    override val stickerBannerCreated: (String) -> String = { path -> "Sound sticker saved: $path" }
    override val stickerBannerCancelled = "Sticker creation cancelled"
    override val stickerErrorMissingInputs = "Please select both a video and an audio file."
    override val stickerErrorNoVideo = "Selected file does not contain a video stream."
    override val stickerErrorNoAudio = "Selected file does not contain an audio track."
    override fun stickerErrorReadFailed(detail: String) = "Could not inspect selected file: $detail"
    override fun stickerErrorBuildFailed(detail: String) = "Failed to create sound sticker: $detail"
}

object TurkishStrings : AppText {
    override val isTurkish = true
    override val appTitle = "NeLazım?"
    override val appSubtitle = "Medya İsviçre Çakısı • Dönüştür & İndir"
    override val signatureText = "by Nostraq for you"
    override val navHome = "Ana Menü"
    override val navSettings = "Ayarlar"
    override val addAviShort = "AVI Ekle"

    override val heroTitle = "AVI Videolarını MP4'e Dönüştür"
    override val heroSubtitle = "Tek veya birden fazla .avi dosyası seçin. Uyumlu videolar saniyeler içinde kayıpsız kopyalanır; eski formatlar otomatik olarak H.264 MP4'e çevrilir."
    override val chooseAviFiles = "AVI Dosyalarını Seç"
    override val quickFolderLabel = "Kayıt Klasörü"
    override val quickModeLabel = "Mod ve Kalite"
    override val tapToCustomize = "Değiştirmek için dokunun"
    override val queueHeader: (Int, Int) -> String = { done, total -> "Dönüştürme Listesi ($done/$total tamamlandı)" }
    override val clearFinished = "Bitenleri Temizle"
    override val removeQueueItem = "Listeden kaldır"
    override val dismiss = "Kapat"

    override val stepAnalyzing = "Medya akışları inceleniyor…"
    override val stepSaving = "Dosya cihaza kaydediliyor…"
    override val stepConverting: (String) -> String = { name -> "Dönüştürülüyor → $name" }
    override val savedLabel: (String, String) -> String = { path, size -> "Kaydedildi: $path ($size)" }
    override val playMp4 = "MP4 Oynat"
    override val share = "Paylaş"
    override val retry = "Tekrar Dene"
    override val addMore = "Video Ekle"
    override val convertCount: (Int) -> String = { count -> "Dönüştür ($count)" }
    override val retryCount: (Int) -> String = { count -> "Tekrar Dene ($count)" }
    override val allConverted = "Tümü Tamamlandı"
    override val cancelBatch = "Dönüştürmeyi İptal Et"
    override val backgroundActive: (Int) -> String = { pct -> "Arka plan servisi aktif • Toplam %$pct" }

    override fun statusLabel(status: ItemStatus): String = when (status) {
        ItemStatus.QUEUED -> "Sırada"
        ItemStatus.ANALYZING -> "Analiz"
        ItemStatus.CONVERTING -> "Çevriliyor"
        ItemStatus.SAVING -> "Kaydediliyor"
        ItemStatus.COMPLETED -> "Tamamlandı"
        ItemStatus.FAILED -> "Hata"
        ItemStatus.CANCELLED -> "İptal"
    }

    override fun modeTitle(mode: ConversionMode): String = when (mode) {
        ConversionMode.SMART -> "Akıllı Otomatik"
        ConversionMode.FORCE_H264 -> "Evrensel H.264"
    }

    override fun modeSubtitle(mode: ConversionMode): String = when (mode) {
        ConversionMode.SMART -> "MP4 uyumlu videoları saniyeler içinde kayıpsız kopyalar; diğerlerini H.264 + AAC yapar"
        ConversionMode.FORCE_H264 -> "Maksimum cihaz uyumluluğu için her zaman H.264 + AAC olarak yeniden kodlar"
    }

    override fun qualityLabel(preset: QualityPreset): String = when (preset) {
        QualityPreset.HIGH -> "Yüksek"
        QualityPreset.BALANCED -> "Dengeli"
        QualityPreset.COMPACT -> "Küçük Boyut"
    }

    override fun qualityDetail(preset: QualityPreset): String = when (preset) {
        QualityPreset.HIGH -> "En net görüntü kalitesi (CRF 19)"
        QualityPreset.BALANCED -> "Önerilen kalite ve dosya boyutu (CRF 23)"
        QualityPreset.COMPACT -> "Daha az yer kaplayan MP4 boyutu (CRF 28)"
    }

    override fun destinationLabel(destination: OutputDestination): String = when (destination) {
        OutputDestination.MOVIES -> "Galeri ve Müzik"
        OutputDestination.DOWNLOADS -> "İndirilenler"
    }

    override val badgeLosslessCopy = "Kayıpsız Hızlı Kopya"
    override val badgeVideoCopyAac = "Video Kopya + AAC"
    override fun badgeH264Encode(preset: QualityPreset) = "H.264 + AAC (${qualityLabel(preset)})"

    override val bannerAddedFiles: (Int) -> String = { count ->
        "$count video sıraya eklendi"
    }
    override val bannerCancelled = "Dönüştürme iptal edildi"
    override val bannerAllSaved: (Int, String) -> String = { count, folder ->
        "$count dosya $folder klasörüne kaydedildi"
    }
    override val bannerMixedResult: (Int, Int) -> String = { done, failed ->
        "$done tamamlandı, $failed başarısız oldu"
    }
    override val bannerFailedCount: (Int) -> String = { failed ->
        "Dönüştürme başarısız oldu ($failed dosya)"
    }

    override val notifConvertingTitle: (Int, Int, String) -> String = { cur, total, name ->
        "Dönüştürülüyor ($cur/$total) • $name"
    }
    override val notifPreparingTitle = "Dönüştürme hazırlanıyor…"
    override val notifCancelAction = "İptal"
    override val notifCompleteTitle = "Dönüştürme tamamlandı"
    override val notifFinishedMixedTitle: (Int, Int) -> String = { done, failed ->
        "İşlem bitti ($done tamamlandı, $failed hatalı)"
    }
    override val notifSavedBody: (Int, String) -> String = { count, folder ->
        "$count dosya $folder klasörüne kaydedildi"
    }
    override val notifInspectBody = "Detayları görmek için dokunun"

    override val settingsHeaderTitle = "Temel Ayarlar"
    override val settingsHeaderSubtitle = "Dil, kayıt yeri ve otomatik GitHub güncellemesi"
    override val languageSectionTitle = "Uygulama Dili"
    override val languageSystem = "Sistem"
    override val saveLocationTitle = "Kayıt Klasörü"
    override val saveLocationSubtitle = "MP4 videoların (Filmler) ve MP3 dosyalarının (Müzik) kaydedileceği yer"

    override val autoUpdateTitle = "Otomatik Güncelleme"
    override val autoUpdateSubtitle = "GitHub'a yeni sürüm yüklendiğinde bildirim gönderir ve uygulamayı otomatik günceller"
    override val currentVersionLabel: (String) -> String = { v -> "Yüklü sürüm: v$v" }
    override val checkUpdatesButton = "Güncellemeleri Kontrol Et"
    override val checkingUpdatesLabel = "GitHub üzerinden yeni sürüm kontrol ediliyor…"
    override val upToDateLabel = "En güncel sürümü kullanıyorsunuz"
    override val updateAvailableBannerTitle: (String) -> String = { v -> "Yeni Sürüm Mevcut: v$v" }
    override val updateAvailableBannerSubtitle = "GitHub üzerinde yeni bir güncelleme yayınlandı."
    override val updateDownloadingLabel: (String, Int) -> String = { v, pct -> "Yeni sürüm (v$v) indiriliyor… %$pct" }
    override val updateReadyLabel: (String) -> String = { v -> "Güncelleme (v$v) indirildi ve kuruluma hazır" }
    override val updateNowButton: (String) -> String = { v -> "v$v Sürümüne Güncelle" }
    override val installReadyButton: (String) -> String = { v -> "v$v Sürümünü Şimdi Kur" }
    override val grantInstallPermissionTitle = "Otomatik Kurulum İzni Gerekli"
    override val grantInstallPermissionDesc = "Uygulamanın kendini otomatik güncelleyebilmesi için 'Bilinmeyen uygulamaları yükle' iznini bir kez açın."
    override val grantInstallPermissionButton = "Otomatik Kuruluma İzin Ver"
    override val updateCheckError: (String) -> String = { msg -> "Güncelleme kontrolü başarısız: $msg" }

    override val notifUpdateAvailableTitle: (String) -> String = { v -> "Yeni Güncelleme Mevcut: v$v" }
    override val notifUpdateAutoDownloadingBody = "GitHub'da yeni sürüm yayınlandı • Otomatik indiriliyor…"
    override val notifUpdateTapToInstallBody = "GitHub'da yeni sürüm var • İndirmek ve güncellemek için dokunun"
    override val notifUpdateDownloadingTitle: (String, Int) -> String = { v, pct -> "Güncelleme İndiriliyor: v$v (%$pct)" }
    override val notifUpdateReadyTitle: (String) -> String = { v -> "Güncelleme Hazır: v$v" }
    override val notifUpdateReadyBody = "Kurulumu tamamlamak için dokunun"
    override val notifUpdatePermissionBody = "Otomatik güncelleme iznini açmak için bir kez dokunun"
    override val notifUpdateSuccessTitle: (String) -> String = { v -> "Uygulama v$v sürümüne güncellendi" }
    override val notifUpdateActionInstall = "Şimdi Güncelle"

    override val advancedSettingsTitle = "Gelişmiş Ayarlar"
    override val advancedSettingsSubtitle = "Çözücü modu ve video kalitesi seçenekleri (isteğe bağlı)"
    override val showAdvanced = "Göster"
    override val hideAdvanced = "Gizle"
    override val conversionModeTitle = "Dönüştürme Motoru Modu"
    override val qualityPresetTitle = "Kalite (H.264 video ve MP3 ses)"
    override val resetDefaultsButton = "Önerilen Varsayılanlara Sıfırla"

    override val noVideoPlayerToast = "MP4 açmak için video oynatıcı bulunamadı."
    override val shareChooserTitle = "MP4 videoyu paylaş"
    override val shareErrorToast = "Paylaşım menüsü açılamadı."

    override val conversionTypeTitle = "Bugün ne lazım?"
    override fun conversionTypeLabel(type: ConversionType): String = when (type) {
        ConversionType.VIDEO_TO_MP4 -> "AVI → MP4"
        ConversionType.VIDEO_TO_MP3 -> "MP4 → MP3"
    }
    override fun conversionTypeDetail(type: ConversionType): String = when (type) {
        ConversionType.VIDEO_TO_MP4 -> "AVI videoları her cihazda açılan MP4 videoya çevirir"
        ConversionType.VIDEO_TO_MP3 -> "MP4 (veya herhangi bir) videonun sesini MP3 müzik olarak kaydeder"
    }
    override val heroTitleMp3 = "MP4 Videoları MP3'e Dönüştür"
    override val heroSubtitleMp3 = "Bir veya birden fazla video seçin (MP4, MKV, MOV, AVI, 3GP…). Videonun sesi MP3 dosyası olarak Müzik klasörüne kaydedilir."
    override val chooseMp3SourceFiles = "MP4 Videolarını Seç"
    override val addVideoShort = "MP4 Ekle"
    override val playMp3 = "MP3 Çal"
    override val badgeMp3Copy = "Kayıpsız MP3 Kopya"
    override fun badgeMp3Encode(preset: QualityPreset) = "MP3 ${preset.mp3Bitrate.removeSuffix("k")} kbps"
    override fun mp3QualityDetail(preset: QualityPreset): String =
        "MP3 ses kalitesi: ${preset.mp3Bitrate.removeSuffix("k")} kbps"
    override val errorNoAudioTrack = "Bu videoda ses yok, bu yüzden MP3 oluşturulamaz."
    override val noAudioPlayerToast = "MP3 açmak için müzik çalar bulunamadı."
    override val shareMp3ChooserTitle = "MP3 sesi paylaş"

    override val navDownload = "Link İndir"
    override val dlHeroTitle = "Linkten Video ve Resim İndir"
    override val dlHeroSubtitle = "YouTube, Instagram, TikTok, X, Pinterest, Reddit veya doğrudan medya bağlantısı yapıştırın; kaliteleri görüp tek dokunuşla indirin."
    override val dlUrlPlaceholder = "Video veya resim linkini yapıştırın (https://…)"
    override val dlPasteButton = "Yapıştır"
    override val dlClipboardSuggestion: (String) -> String = { url -> "Panodan yapıştır: $url" }
    override val dlAnalyzeButton = "Medyayı Bul ve Listele"
    override val dlAnalyzingLabel = "Bağlantı inceleniyor, medya seçenekleri hazırlanıyor…"
    override val dlCancelAnalysis = "İptal"
    override val dlSupportedTitle = "Desteklenen platformlar ve doğrudan linkler"
    override val dlSupportedSubtitle = "YouTube, Instagram, TikTok, X (Twitter), Facebook, Pinterest, Reddit, Vimeo, SoundCloud ve doğrudan .mp4 / .jpg / .png / .m3u8 bağlantıları."
    override val dlFilterAll = "Tümü"
    override fun dlKindLabel(kind: MediaKind): String = when (kind) {
        MediaKind.VIDEO -> "Video"
        MediaKind.IMAGE -> "Resim"
        MediaKind.AUDIO -> "Ses"
    }
    override val dlRecommendedBadge = "Önerilen"
    override val dlDownloadButton = "İndir"
    override val dlDownloadAllImages: (Int) -> String = { count -> "Tüm Resimleri İndir ($count)" }
    override val dlDownloadsHeader: (Int) -> String = { count -> "İndirilenler ($count)" }
    override val dlClearFinished = "Bitenleri Temizle"
    override fun dlStatusLabel(status: DownloadStatus): String = when (status) {
        DownloadStatus.QUEUED -> "Sırada"
        DownloadStatus.DOWNLOADING -> "İndiriliyor"
        DownloadStatus.PROCESSING -> "Birleştiriliyor"
        DownloadStatus.SAVING -> "Kaydediliyor"
        DownloadStatus.COMPLETED -> "Kaydedildi"
        DownloadStatus.FAILED -> "Hata"
        DownloadStatus.CANCELLED -> "İptal"
    }
    override val dlStepDownloading = "Medya indiriliyor…"
    override val dlStepProcessing = "Video ve ses birleştiriliyor…"
    override val dlStepSaving = "Galeriye / klasöre kaydediliyor…"
    override val dlOpenVideo = "Oynat"
    override val dlOpenImage = "Aç"
    override val dlOpenAudio = "Çal"
    override val dlConvertToMp3 = "MP3 Yap"
    override val dlNoImageViewerToast = "Resmi açacak bir uygulama bulunamadı."
    override val dlShareImageChooserTitle = "Resmi paylaş"
    override val dlStatusCancelled = "İndirme iptal edildi"
    override val dlBannerStarted: (String) -> String = { title -> "İndiriliyor: $title" }
    override val dlBannerCompleted: (String) -> String = { path -> "Kaydedildi: $path" }
    override val dlErrorInvalidUrl = "Lütfen geçerli bir http/https bağlantısı girin."
    override fun dlErrorNoMedia(detail: String?): String =
        if (!detail.isNullOrBlank()) "Bu bağlantıda indirilebilir video veya resim bulunamadı. ($detail)"
        else "Bu bağlantıda indirilebilir video veya resim bulunamadı."
    override fun dlErrorAnalyzeFailed(detail: String): String = "Bağlantı incelenemedi: $detail"
    override val dlEngineTitle = "Link Çözücü Motoru (yt-dlp)"
    override val dlEngineSubtitle = "Sosyal medya siteleri değişirse indirme motorunu güncelleyin"
    override val dlEngineUpdateButton = "İndirme Motorunu Güncelle"
    override val dlEngineUpdating = "İndirme motoru güncelleniyor…"
    override val dlEngineUpdated = "İndirme motoru başarıyla güncellendi"
    override val dlEngineAlreadyUpToDate = "İndirme motoru zaten en güncel sürümde"
    override fun dlEngineUpdateFailed(detail: String): String = "Motor güncellenemedi: $detail"

    override val dashboardKicker = "MEDYA İSVİÇRE ÇAKISI"
    override val dashboardHeadline = "Bugün ne lazım?"
    override val dashboardSubtitle = "Bir araç seçin, saniyeler içinde halledin."
    override val toolLinkTitle = "Linkten Video & Resim İndir"
    override val toolLinkSubtitle = "YouTube, Instagram, TikTok, X, Pinterest ve doğrudan linklerden HD kaydet"
    override val toolLinkTags = listOf("HD Video", "Resim", "MP3 Ses")
    override val toolAviTitle = "AVI → MP4 Dönüştür"
    override val toolAviSubtitle = "AVI videoları her cihazda açılan H.264 MP4 formatına kayıpsız veya yüksek kalitede çevir"
    override val toolAviTags = listOf("Kayıpsız Kopya", "Toplu İşlem")
    override val toolMp3Title = "MP4 → MP3 Ses Çıkar"
    override val toolMp3Subtitle = "Videoların sesini 320 kbps'ye kadar kaliteli MP3 müzik dosyası olarak kaydet"
    override val toolMp3Tags = listOf("320 kbps", "Müzik Klasörü")
    override val dashboardSettingsTitle = "Ayarlar ve Tercihler"
    override val dashboardActiveTasks: (Int) -> String = { count -> "$count aktif işlem" }
    override val back = "Geri"

    override val toolStickerTitle = "WhatsApp Sesli Sticker"
    override val toolStickerSubtitle = "Video ve sesi WhatsApp 5 sn & 512×512 sınırlarında birleştir"
    override val toolStickerTags = listOf("Maks. 5 sn", "512×512", "Video + Ses")
    override val stickerHeroTitle = "Sesli Sticker Oluştur"
    override val stickerHeroSubtitle = "Bir video ve bir ses dosyası seçin. WhatsApp sesli çıkartma kurallarına göre 512×512 kareye kırpılıp 5 saniye sınırında birleştirilir."
    override val stickerLimitsTitle = "WhatsApp Sesli Sticker Sınırları"
    override val stickerLimitCanvasChip = "512×512 (1:1)"
    override val stickerLimitDurationChip = "Maks. 5.0 sn"
    override val stickerLimitCodecChip = "H.264 + AAC"
    override val stickerLimitsNote = "Videolu sesli çıkartmalarda WhatsApp sınırı en fazla 5.0 saniyedir (sabit fotoğraflarda 10 sn)."
    override val stickerVideoSectionTitle = "1. Video Seç"
    override val stickerPickVideoButton = "Video Seç"
    override val stickerChangeVideoButton = "Değiştir"
    override val stickerVideoProbing = "Video inceleniyor…"
    override val stickerVideoStartLabel: (Float) -> String = { sec -> String.format(Locale.US, "Video başlangıcı: %.1f sn", sec) }
    override val stickerVideoTrimNote = "Uzun videolar 5.0 sn sınırına göre kesilir."
    override val stickerAudioSectionTitle = "2. Ses Seç"
    override val stickerPickAudioButton = "Ses Seç"
    override val stickerChangeAudioButton = "Değiştir"
    override val stickerAudioProbing = "Ses inceleniyor…"
    override val stickerAudioStartLabel: (Float) -> String = { sec -> String.format(Locale.US, "Ses başlangıcı: %.1f sn", sec) }
    override val stickerPreviewAudioButton = "Sesi Dinle"
    override val stickerStopAudioButton = "Durdur"
    override val stickerOptionsSectionTitle = "3. Sınırlar ve Görünüm"
    override val stickerDurationLabel: (Float, Float) -> String = { sec, maxSec ->
        String.format(Locale.US, "Sticker süresi: %.1f sn (maks. %.1f sn)", sec, maxSec)
    }
    override val stickerCompliantBadge = "WhatsApp limitine uygun ✓"
    override val stickerCropModeTitle = "Kare Kadraj (512×512)"
    override fun stickerCropModeLabel(mode: StickerCropMode): String = when (mode) {
        StickerCropMode.CENTER_CROP -> "Kırp (1:1)"
        StickerCropMode.FIT_BLUR -> "Blur Arka Plan"
        StickerCropMode.FIT_BLACK -> "Siyah Sığdır"
    }
    override val stickerAudioModeTitle = "Ses Karışımı"
    override fun stickerAudioModeLabel(mode: StickerAudioMode): String = when (mode) {
        StickerAudioMode.SELECTED_AUDIO_ONLY -> "Sadece Seçilen Ses"
        StickerAudioMode.MIX_WITH_VIDEO -> "Video Sesi + Seçilen Ses"
    }
    override val stickerLoopShortVideoTitle = "Kısa videoyu döngüle"
    override val stickerLoopShortVideoSubtitle = "Video sesten kısaysa ses süresi boyunca başa sarar"
    override val stickerCreateButton = "Sesli Sticker Oluştur"
    override val stickerMissingInputsHint = "Devam etmek için hem video hem de ses seçin"
    override val stickerCancelButton = "İptal Et"
    override val stickerStatusPreparing = "Medya dosyaları hazırlanıyor…"
    override val stickerStatusEncoding: (Int) -> String = { pct -> "512×512 sesli sticker hazırlanıyor… %$pct" }
    override val stickerStatusSaving = "Galeriye kaydediliyor…"
    override val stickerResultsHeader: (Int) -> String = { count -> "Hazır Sesli Stickerlar ($count)" }
    override val stickerClearResults = "Listeyi Temizle"
    override val stickerPlayButton = "Önizle"
    override val stickerShareButton = "Paylaş"
    override val stickerOpenWhatsAppButton = "WhatsApp'ı Aç"
    override val stickerWhatsAppNotInstalledToast = "Bu cihazda WhatsApp yüklü değil."
    override val stickerGuideTitle = "WhatsApp'a Nasıl Eklenir?"
    override val stickerGuideSteps = listOf(
        "1. WhatsApp'ta bir sohbet açın → Çıkartmalar → Oluştur (+) dokunun.",
        "2. Galeriden oluşturduğunuz 512×512 videoyu seçin.",
        "3. WhatsApp 5 saniyelik sesi otomatik ekler — Gönder'e dokunun!"
    )
    override val stickerBannerCreated: (String) -> String = { path -> "Sesli sticker kaydedildi: $path" }
    override val stickerBannerCancelled = "Sesli sticker oluşturma iptal edildi"
    override val stickerErrorMissingInputs = "Lütfen hem bir video hem de bir ses dosyası seçin."
    override val stickerErrorNoVideo = "Seçilen dosyada video akışı bulunamadı."
    override val stickerErrorNoAudio = "Seçilen dosyada ses parçası bulunamadı."
    override fun stickerErrorReadFailed(detail: String) = "Seçilen dosya okunamadı: $detail"
    override fun stickerErrorBuildFailed(detail: String) = "Sesli sticker oluşturulamadı: $detail"
}

object AppStrings {
    fun forLanguage(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): AppText {
        return if (language.isTurkish(systemLocale)) TurkishStrings else EnglishStrings
    }
}

val LocalAppStrings = staticCompositionLocalOf<AppText> { EnglishStrings }
