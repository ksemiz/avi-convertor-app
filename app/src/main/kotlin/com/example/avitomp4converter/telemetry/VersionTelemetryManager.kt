package com.example.avitomp4converter.telemetry

import android.content.Context
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import com.example.avitomp4converter.data.AppPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Reports anonymous app version heartbeats to Firebase Analytics and Cloud Firestore
 * so the developer can track how many devices are on each app version.
 */
object VersionTelemetryManager {

    const val COLLECTION_INSTALLATIONS = "app_installations"
    const val HEARTBEAT_INTERVAL_MS = 12L * 60L * 60L * 1000L

    internal fun shouldReport(
        currentVersionCode: Int,
        lastReportedVersionCode: Int,
        lastReportedAtMs: Long,
        nowMs: Long,
        minIntervalMs: Long = HEARTBEAT_INTERVAL_MS
    ): Boolean {
        if (lastReportedVersionCode != currentVersionCode) return true
        if (lastReportedAtMs <= 0L) return true
        if (nowMs < lastReportedAtMs) return true
        return (nowMs - lastReportedAtMs) >= minIntervalMs
    }

    internal fun buildHeartbeatPayload(
        versionName: String,
        versionCode: Int,
        androidSdk: Int,
        languageCode: String
    ): Map<String, Any> {
        val cleanName = versionName.trim().ifEmpty { "unknown" }.take(32)
        val cleanLang = languageCode.trim().ifEmpty { "en" }.take(16)
        return mapOf(
            "versionName" to cleanName,
            "versionCode" to versionCode.coerceIn(1, 100_000),
            "androidSdk" to androidSdk.coerceIn(21, 60),
            "language" to cleanLang
        )
    }

    fun initializeAndReport(context: Context) {
        val appContext = context.applicationContext
        runCatching {
            val hasFirebase = if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext) != null
            } else {
                true
            }
            if (!hasFirebase) return

            @Suppress("DEPRECATION")
            val pkgInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            val versionName = pkgInfo.versionName ?: "unknown"
            val versionCode = PackageInfoCompat.getLongVersionCode(pkgInfo).toInt().coerceAtLeast(1)

            val settings = AppPreferences.load(appContext)
            val langCode = if (settings.language.isTurkish()) "tr" else "en"

            // 1. Firebase Analytics user properties (visible in Firebase Console -> Analytics -> App Versions)
            runCatching {
                val analytics = FirebaseAnalytics.getInstance(appContext)
                analytics.setUserProperty("app_version_name", versionName.take(36))
                analytics.setUserProperty("app_version_code", versionCode.toString())
                analytics.setUserProperty("app_language", langCode)
            }

            // 2. Anonymous Firestore heartbeat (queried by scripts/user-stats.ps1)
            val nowMs = System.currentTimeMillis()
            val lastCode = AppPreferences.getLastReportedVersionCode(appContext)
            val lastAtMs = AppPreferences.getLastReportedAtMs(appContext)
            if (!shouldReport(versionCode, lastCode, lastAtMs, nowMs)) {
                return
            }

            val installId = AppPreferences.getOrCreateInstallId(appContext)
            val payload = HashMap<String, Any>(
                buildHeartbeatPayload(
                    versionName = versionName,
                    versionCode = versionCode,
                    androidSdk = Build.VERSION.SDK_INT,
                    languageCode = langCode
                )
            ).apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }

            FirebaseFirestore.getInstance()
                .collection(COLLECTION_INSTALLATIONS)
                .document(installId)
                .set(payload)
                .addOnSuccessListener {
                    AppPreferences.saveLastVersionReport(
                        context = appContext,
                        versionCode = versionCode,
                        reportedAtMs = System.currentTimeMillis()
                    )
                }
        }
    }
}
