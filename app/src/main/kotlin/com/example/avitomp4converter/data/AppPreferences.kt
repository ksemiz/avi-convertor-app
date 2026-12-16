package com.example.avitomp4converter.data

import android.content.Context
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset

data class SavedSettings(
    val language: AppLanguage = AppLanguage.SYSTEM,
    val conversionType: ConversionType = ConversionType.VIDEO_TO_MP4,
    val mode: ConversionMode = ConversionMode.SMART,
    val qualityPreset: QualityPreset = QualityPreset.BALANCED,
    val destination: OutputDestination = OutputDestination.MOVIES,
    val autoUpdateEnabled: Boolean = true
)

object AppPreferences {
    private const val PREFS_NAME = "avi_mp4_converter_prefs"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_CONVERSION_TYPE = "conversion_type"
    private const val KEY_MODE = "conversion_mode"
    private const val KEY_QUALITY = "quality_preset"
    private const val KEY_DESTINATION = "output_destination"
    private const val KEY_AUTO_UPDATE = "auto_update_enabled"
    private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"

    fun load(context: Context): SavedSettings {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val language = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code))
        val mode = prefs.getString(KEY_MODE, null)
            ?.let { name -> ConversionMode.entries.firstOrNull { it.name == name } }
            ?: ConversionMode.SMART
        val quality = prefs.getString(KEY_QUALITY, null)
            ?.let { name -> QualityPreset.entries.firstOrNull { it.name == name } }
            ?: QualityPreset.BALANCED
        val destination = prefs.getString(KEY_DESTINATION, null)
            ?.let { name -> OutputDestination.entries.firstOrNull { it.name == name } }
            ?: OutputDestination.MOVIES
        val autoUpdate = prefs.getBoolean(KEY_AUTO_UPDATE, true)
        val conversionType = prefs.getString(KEY_CONVERSION_TYPE, null)
            ?.let { name -> ConversionType.entries.firstOrNull { it.name == name } }
            ?: ConversionType.VIDEO_TO_MP4

        return SavedSettings(
            language = language,
            conversionType = conversionType,
            mode = mode,
            qualityPreset = quality,
            destination = destination,
            autoUpdateEnabled = autoUpdate
        )
    }

    fun saveLanguage(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun saveConversionType(context: Context, type: ConversionType) {
        prefs(context).edit().putString(KEY_CONVERSION_TYPE, type.name).apply()
    }

    fun saveMode(context: Context, mode: ConversionMode) {
        prefs(context).edit().putString(KEY_MODE, mode.name).apply()
    }

    fun saveQuality(context: Context, preset: QualityPreset) {
        prefs(context).edit().putString(KEY_QUALITY, preset.name).apply()
    }

    fun saveDestination(context: Context, destination: OutputDestination) {
        prefs(context).edit().putString(KEY_DESTINATION, destination.name).apply()
    }

    fun saveAutoUpdate(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_UPDATE, enabled).apply()
    }

    fun getLastNotifiedVersion(context: Context): String? {
        return prefs(context).getString(KEY_LAST_NOTIFIED_VERSION, null)
    }

    fun setLastNotifiedVersion(context: Context, version: String?) {
        prefs(context).edit().putString(KEY_LAST_NOTIFIED_VERSION, version).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
