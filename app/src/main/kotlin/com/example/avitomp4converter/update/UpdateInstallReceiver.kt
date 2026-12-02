package com.example.avitomp4converter.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

class UpdateInstallReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_INSTALL_COMMIT = "com.example.avitomp4converter.action.UPDATE_INSTALL_COMMIT"
        const val EXTRA_VERSION_NAME = "extra_version_name"
        const val EXTRA_APK_PATH = "extra_apk_path"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME).orEmpty().ifEmpty { "latest" }
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    GitHubUpdateManager.onInstallerPendingUserAction(context, confirmIntent, versionName)
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                GitHubUpdateManager.onInstallerFinished(
                    context = context,
                    success = true,
                    versionName = versionName,
                    apkPath = apkPath,
                    errorMessage = null
                )
            }

            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                GitHubUpdateManager.onInstallerFinished(
                    context = context,
                    success = false,
                    versionName = versionName,
                    apkPath = apkPath,
                    errorMessage = msg
                )
            }
        }
    }
}
