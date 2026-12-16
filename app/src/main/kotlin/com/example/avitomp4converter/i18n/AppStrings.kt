package com.example.avitomp4converter.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.ItemStatus
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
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
}

object EnglishStrings : AppText {
    override val isTurkish = false
    override val appTitle = "AVI to MP4 Converter"
    override val appSubtitle = "AVI → MP4 • MP4 → MP3 Converter"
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

    override val conversionTypeTitle = "What do you want to convert?"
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
}

object TurkishStrings : AppText {
    override val isTurkish = true
    override val appTitle = "AVI MP4 Dönüştürücü"
    override val appSubtitle = "AVI → MP4 • MP4 → MP3 Dönüştürücü"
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

    override val conversionTypeTitle = "Ne dönüştürmek istiyorsunuz?"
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
}

object AppStrings {
    fun forLanguage(language: AppLanguage, systemLocale: Locale = Locale.getDefault()): AppText {
        return if (language.isTurkish(systemLocale)) TurkishStrings else EnglishStrings
    }
}

val LocalAppStrings = staticCompositionLocalOf<AppText> { EnglishStrings }
