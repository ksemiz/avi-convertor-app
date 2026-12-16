package com.example.avitomp4converter.update

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.avitomp4converter.MainActivity
import com.example.avitomp4converter.R
import com.example.avitomp4converter.data.AppPreferences
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.i18n.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

object GitHubUpdateManager {

    const val UPDATE_CHANNEL_ID = "avi_mp4_update_channel"
    const val UPDATE_NOTIFICATION_ID = 2001
    const val ACTION_INSTALL_READY_UPDATE = "com.example.avitomp4converter.action.INSTALL_READY_UPDATE"

    private const val AUTO_CHECK_COOLDOWN_MS = 5 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    @Volatile
    private var isAppInForeground: Boolean = false

    @Volatile
    private var activeOperation: Boolean = false

    @Volatile
    private var pendingConfirmIntent: Intent? = null

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        ConversionQueueManager.initialize(appContext)
        ensureUpdateChannel(appContext)

        val (verName, verCode) = readInstalledVersion(appContext)
        val saved = AppPreferences.load(appContext)

        _state.update {
            it.copy(
                currentVersionName = verName,
                currentVersionCode = verCode,
                autoUpdateEnabled = saved.autoUpdateEnabled
            )
        }

        if (saved.autoUpdateEnabled) {
            UpdateCheckJobService.schedulePeriodic(appContext)
        } else {
            UpdateCheckJobService.cancelPeriodic(appContext)
        }
    }

    fun onAppForegroundChanged(context: Context, inForeground: Boolean) {
        val appContext = context.applicationContext
        isAppInForeground = inForeground
        if (!inForeground) return

        initialize(appContext)

        // 1. If Android PackageInstaller requested confirmation while backgrounded, launch it immediately
        pendingConfirmIntent?.let { confirm ->
            pendingConfirmIntent = null
            runCatching {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                appContext.startActivity(confirm)
                return
            }
        }

        // 2. If user just returned from granting "Install unknown apps" permission, resume install automatically
        val snap = _state.value
        if (snap.phase == UpdatePhase.PERMISSION_REQUIRED && canInstallPackages(appContext)) {
            val apkPath = snap.downloadedApkPath
            val ver = snap.availableVersion?.versionName
            if (apkPath != null && ver != null && File(apkPath).exists()) {
                scope.launch {
                    installApkFile(appContext, File(apkPath), ver)
                }
                return
            }
        }

        // 3. Automatic startup/foreground update check
        if (snap.autoUpdateEnabled) {
            val now = System.currentTimeMillis()
            if (now - snap.lastCheckedAtMs >= AUTO_CHECK_COOLDOWN_MS) {
                checkForUpdates(appContext, manual = false)
            }
        }
    }

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        val appContext = context.applicationContext
        ConversionQueueManager.setAutoUpdateEnabled(enabled, appContext)
        _state.update { it.copy(autoUpdateEnabled = enabled) }

        if (enabled) {
            UpdateCheckJobService.schedulePeriodic(appContext)
            checkForUpdates(appContext, manual = false)
        } else {
            UpdateCheckJobService.cancelPeriodic(appContext)
        }
    }

    fun checkForUpdates(
        context: Context,
        manual: Boolean = false,
        onComplete: (() -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        initialize(appContext)

        if (activeOperation) {
            onComplete?.invoke()
            return
        }

        activeOperation = true
        _state.update {
            it.copy(
                phase = UpdatePhase.CHECKING,
                errorMessage = null
            )
        }

        scope.launch {
            try {
                val remote = GitHubUpdateChecker.fetchLatestRemoteVersion()
                val now = System.currentTimeMillis()
                val snap = _state.value

                if (remote != null && VersionComparator.isRemoteNewer(
                        currentVersionName = snap.currentVersionName,
                        currentVersionCode = snap.currentVersionCode,
                        remote = remote
                    )
                ) {
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.UPDATE_AVAILABLE,
                            availableVersion = remote,
                            lastCheckedAtMs = now,
                            errorMessage = null
                        )
                    }

                    val lastNotified = AppPreferences.getLastNotifiedVersion(appContext)
                    if (manual || lastNotified != remote.versionName || snap.autoUpdateEnabled) {
                        AppPreferences.setLastNotifiedVersion(appContext, remote.versionName)
                        postNewVersionNotification(appContext, remote, snap.autoUpdateEnabled)
                    }

                    if (snap.autoUpdateEnabled) {
                        downloadAndInstallInternal(appContext, remote)
                    }
                } else {
                    _state.update {
                        it.copy(
                            phase = UpdatePhase.UP_TO_DATE,
                            availableVersion = null,
                            lastCheckedAtMs = now,
                            errorMessage = null
                        )
                    }
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        phase = if (manual) UpdatePhase.ERROR else UpdatePhase.IDLE,
                        errorMessage = if (manual) (t.message ?: "Network error") else null,
                        lastCheckedAtMs = System.currentTimeMillis()
                    )
                }
            } finally {
                activeOperation = false
                onComplete?.invoke()
            }
        }
    }

    fun startUpdateNow(context: Context) {
        val appContext = context.applicationContext
        val snap = _state.value
        val remote = snap.availableVersion ?: run {
            checkForUpdates(appContext, manual = true)
            return
        }

        val existingApk = snap.downloadedApkPath?.let { File(it) }
        if (existingApk != null && existingApk.exists() && isValidMatchingApk(appContext, existingApk)) {
            scope.launch {
                installApkFile(appContext, existingApk, remote.versionName)
            }
            return
        }

        if (activeOperation) return
        activeOperation = true
        scope.launch {
            try {
                downloadAndInstallInternal(appContext, remote)
            } finally {
                activeOperation = false
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    internal fun onInstallerPendingUserAction(
        context: Context,
        confirmIntent: Intent,
        versionName: String
    ) {
        val appContext = context.applicationContext
        confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        _state.update { it.copy(phase = UpdatePhase.READY_TO_INSTALL) }

        if (isAppInForeground) {
            runCatching {
                appContext.startActivity(confirmIntent)
                return
            }
        }

        // App is in background: save for instant launch on foreground AND attach to high-priority notification
        pendingConfirmIntent = confirmIntent
        val strings = currentStrings(appContext)
        val pendingConfirm = PendingIntent.getActivity(
            appContext,
            4020,
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.notifUpdateReadyTitle(versionName))
            .setContentText(strings.notifUpdateReadyBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingConfirm)
            .addAction(
                android.R.drawable.stat_sys_download_done,
                strings.notifUpdateActionInstall,
                pendingConfirm
            )
            .build()

        notifySafely(appContext, notification)
    }

    internal fun onInstallerFinished(
        context: Context,
        success: Boolean,
        versionName: String,
        apkPath: String?,
        errorMessage: String?
    ) {
        val appContext = context.applicationContext
        val strings = currentStrings(appContext)
        if (success) {
            apkPath?.let { runCatching { File(it).delete() } }
            _state.update {
                it.copy(
                    phase = UpdatePhase.UP_TO_DATE,
                    availableVersion = null,
                    downloadedApkPath = null
                )
            }
            val notification = NotificationCompat.Builder(appContext, UPDATE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(strings.notifUpdateSuccessTitle(versionName))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()
            notifySafely(appContext, notification)
        } else {
            // Fallback to standard VIEW package installer if session install was rejected by OEM ROM
            val apkFile = apkPath?.let { File(it) }
            if (apkFile != null && apkFile.exists()) {
                _state.update { it.copy(phase = UpdatePhase.READY_TO_INSTALL) }
                if (isAppInForeground) {
                    launchFallbackApkViewIntent(appContext, apkFile)
                }
            } else {
                _state.update {
                    it.copy(
                        phase = UpdatePhase.ERROR,
                        errorMessage = errorMessage ?: "Installation failed"
                    )
                }
            }
        }
    }

    private fun downloadAndInstallInternal(context: Context, remote: RemoteVersionInfo) {
        val strings = currentStrings(context)
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeVer = remote.versionName.replace(Regex("[^0-9A-Za-z._-]"), "_")
        val finalApk = File(updatesDir, "avi-converter-v$safeVer.apk")
        val partApk = File(updatesDir, "avi-converter-v$safeVer.apk.part")

        if (finalApk.exists() && isValidMatchingApk(context, finalApk)) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.READY_TO_INSTALL,
                    downloadProgress = 1f,
                    downloadedApkPath = finalApk.absolutePath
                )
            }
            installApkFile(context, finalApk, remote.versionName)
            return
        }

        _state.update {
            it.copy(
                phase = UpdatePhase.DOWNLOADING,
                downloadProgress = 0.02f,
                errorMessage = null
            )
        }

        val conn = GitHubUpdateChecker.openConnectionWithRedirects(
            urlString = remote.apkDownloadUrl,
            isGitHubApi = false
        )

        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("APK download HTTP $code")
            }
            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            var lastNotifTime = 0L

            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                FileOutputStream(partApk).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read

                        val progress = if (totalBytes > 0L) {
                            (downloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0.02f, 0.99f)
                        } else {
                            0.5f
                        }
                        _state.update { it.copy(downloadProgress = progress) }

                        val now = System.currentTimeMillis()
                        if (now - lastNotifTime >= 500L) {
                            lastNotifTime = now
                            postDownloadProgressNotification(
                                context = context,
                                strings = strings,
                                versionName = remote.versionName,
                                percent = (progress * 100f).toInt().coerceIn(0, 99),
                                indeterminate = totalBytes <= 0L
                            )
                        }
                    }
                    output.fd.sync()
                }
            }

            val expectedSha256 = remote.sha256
            if (expectedSha256 != null) {
                val actualSha256 = digest.digest().joinToString("") { b ->
                    String.format(Locale.ROOT, "%02x", b)
                }
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    partApk.delete()
                    throw IllegalStateException("APK SHA-256 verification failed")
                }
            }

            if (!isValidMatchingApk(context, partApk)) {
                partApk.delete()
                throw IllegalStateException("Downloaded APK package verification failed")
            }

            if (finalApk.exists()) finalApk.delete()
            if (!partApk.renameTo(finalApk)) {
                partApk.copyTo(finalApk, overwrite = true)
                partApk.delete()
            }

            // Clean up older cached APKs
            updatesDir.listFiles()?.forEach { f ->
                if (f != finalApk) runCatching { f.delete() }
            }

            _state.update {
                it.copy(
                    phase = UpdatePhase.READY_TO_INSTALL,
                    downloadProgress = 1f,
                    downloadedApkPath = finalApk.absolutePath
                )
            }

            installApkFile(context, finalApk, remote.versionName)
        } catch (t: Throwable) {
            runCatching { partApk.delete() }
            _state.update {
                it.copy(
                    phase = UpdatePhase.UPDATE_AVAILABLE,
                    errorMessage = t.message ?: "Download failed"
                )
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun installApkFile(context: Context, apkFile: File, versionName: String) {
        val strings = currentStrings(context)
        if (!canInstallPackages(context)) {
            _state.update {
                it.copy(
                    phase = UpdatePhase.PERMISSION_REQUIRED,
                    downloadedApkPath = apkFile.absolutePath
                )
            }
            postPermissionRequiredNotification(context, strings, versionName)
            if (isAppInForeground) {
                openInstallPermissionSettings(context)
            }
            return
        }

        _state.update {
            it.copy(
                phase = UpdatePhase.INSTALLING,
                downloadedApkPath = apkFile.absolutePath
            )
        }

        runCatching {
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    setRequestUpdateOwnership(true)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            packageInstaller.openSession(sessionId).use { session ->
                session.openWrite("avi_mp4_self_update", 0, apkFile.length()).use { sessionOut ->
                    FileInputStream(apkFile).use { fileIn ->
                        fileIn.copyTo(sessionOut, bufferSize = 256 * 1024)
                    }
                    session.fsync(sessionOut)
                }

                val callbackIntent = Intent(context, UpdateInstallReceiver::class.java).apply {
                    action = UpdateInstallReceiver.ACTION_INSTALL_COMMIT
                    setPackage(context.packageName)
                    putExtra(UpdateInstallReceiver.EXTRA_VERSION_NAME, versionName)
                    putExtra(UpdateInstallReceiver.EXTRA_APK_PATH, apkFile.absolutePath)
                }

                val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }

                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    4010,
                    callbackIntent,
                    pendingFlags
                )
                session.commit(pendingIntent.intentSender)
            }
        }.onFailure {
            _state.update { it.copy(phase = UpdatePhase.READY_TO_INSTALL) }
            if (isAppInForeground) {
                launchFallbackApkViewIntent(context, apkFile)
            } else {
                postReadyFallbackNotification(context, strings, versionName)
            }
        }
    }

    internal fun launchFallbackApkViewIntent(context: Context, apkFile: File) {
        runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
        }
    }

    private fun isValidMatchingApk(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || apkFile.length() < 100_000L) return false
        return runCatching {
            val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            archiveInfo?.packageName == context.packageName
        }.getOrDefault(false)
    }

    private fun readInstalledVersion(context: Context): Pair<String, Int> {
        return runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            val verName = pkgInfo.versionName ?: "1.1.0"
            val verCode = PackageInfoCompat.getLongVersionCode(pkgInfo).toInt()
            verName to verCode
        }.getOrDefault("1.1.0" to 2)
    }

    private fun currentStrings(context: Context): AppText {
        return AppStrings.forLanguage(AppPreferences.load(context).language)
    }

    private fun buildOpenAppPendingIntent(context: Context, triggerInstall: Boolean = false): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (triggerInstall) {
                action = ACTION_INSTALL_READY_UPDATE
            }
        }
        return PendingIntent.getActivity(
            context,
            if (triggerInstall) 4002 else 4001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postNewVersionNotification(
        context: Context,
        remote: RemoteVersionInfo,
        autoDownloading: Boolean
    ) {
        val strings = currentStrings(context)
        val openPending = buildOpenAppPendingIntent(context, triggerInstall = !autoDownloading)
        val body = if (autoDownloading) {
            strings.notifUpdateAutoDownloadingBody
        } else {
            strings.notifUpdateTapToInstallBody
        }
        val notes = if (strings.isTurkish) {
            remote.notesTr ?: remote.notesEn
        } else {
            remote.notesEn ?: remote.notesTr
        }
        val expandedText = if (!notes.isNullOrBlank()) "$body\n$notes" else body

        val builder = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(strings.notifUpdateAvailableTitle(remote.versionName))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(!autoDownloading)
            .setContentIntent(openPending)

        if (!autoDownloading) {
            builder.addAction(
                android.R.drawable.stat_sys_download_done,
                strings.notifUpdateActionInstall,
                openPending
            )
        }

        notifySafely(context, builder.build())
    }

    private fun postDownloadProgressNotification(
        context: Context,
        strings: AppText,
        versionName: String,
        percent: Int,
        indeterminate: Boolean
    ) {
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(strings.notifUpdateDownloadingTitle(versionName, percent))
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(buildOpenAppPendingIntent(context))
            .build()

        notifySafely(context, notification)
    }

    private fun postPermissionRequiredNotification(
        context: Context,
        strings: AppText,
        versionName: String
    ) {
        val permPending = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val settingsIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            PendingIntent.getActivity(
                context,
                4003,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            buildOpenAppPendingIntent(context, triggerInstall = true)
        }

        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.notifUpdateReadyTitle(versionName))
            .setContentText(strings.notifUpdatePermissionBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(permPending)
            .addAction(
                android.R.drawable.ic_menu_preferences,
                strings.grantInstallPermissionButton,
                permPending
            )
            .build()

        notifySafely(context, notification)
    }

    private fun postReadyFallbackNotification(
        context: Context,
        strings: AppText,
        versionName: String
    ) {
        val installPending = buildOpenAppPendingIntent(context, triggerInstall = true)
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(strings.notifUpdateReadyTitle(versionName))
            .setContentText(strings.notifUpdateReadyBody)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(installPending)
            .addAction(
                android.R.drawable.stat_sys_download_done,
                strings.notifUpdateActionInstall,
                installPending
            )
            .build()

        notifySafely(context, notification)
    }

    private fun ensureUpdateChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                UPDATE_CHANNEL_ID,
                context.getString(R.string.channel_update_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_update_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun notifySafely(context: Context, notification: android.app.Notification) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(UPDATE_NOTIFICATION_ID, notification) }
    }
}
