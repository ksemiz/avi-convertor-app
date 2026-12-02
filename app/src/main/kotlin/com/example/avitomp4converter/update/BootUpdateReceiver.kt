package com.example.avitomp4converter.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.avitomp4converter.data.AppPreferences

class BootUpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val settings = AppPreferences.load(context)
            if (settings.autoUpdateEnabled) {
                UpdateCheckJobService.schedulePeriodic(context)
            }
        }
    }
}
