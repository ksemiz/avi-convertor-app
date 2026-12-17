package com.example.avitomp4converter

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.example.avitomp4converter.downloader.LinkDownloadManager
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.push.PushNotificationManager
import com.example.avitomp4converter.telemetry.VersionTelemetryManager
import com.example.avitomp4converter.ui.main.MainScreen
import com.example.avitomp4converter.ui.theme.AVIToMP4ConverterTheme
import com.example.avitomp4converter.update.GitHubUpdateManager

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Optional notification permission requested so update & conversion alerts appear */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ConversionQueueManager.initialize(this)
        GitHubUpdateManager.initialize(this)
        PushNotificationManager.initializeAndSubscribe(this)
        VersionTelemetryManager.initializeAndReport(this)
        enableEdgeToEdge()

        requestNotificationPermissionIfNeeded()

        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            AVIToMP4ConverterTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainScreen()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        GitHubUpdateManager.onAppForegroundChanged(this, true)
        VersionTelemetryManager.initializeAndReport(this)
    }

    override fun onStop() {
        GitHubUpdateManager.onAppForegroundChanged(this, false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            GitHubUpdateManager.ACTION_INSTALL_READY_UPDATE -> {
                GitHubUpdateManager.startUpdateNow(this)
            }
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") == true) {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!sharedText.isNullOrBlank()) {
                        LinkDownloadManager.handleSharedLink(this, sharedText)
                    }
                } else {
                    val uri = extractSingleStreamUri(intent)
                    if (uri != null) {
                        ConversionQueueManager.addUris(this, listOf(uri), autoDetectFromShare = true)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = extractMultipleStreamUris(intent)
                if (uris.isNotEmpty()) {
                    ConversionQueueManager.addUris(this, uris, autoDetectFromShare = true)
                }
            }
        }
    }

    private fun extractSingleStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    private fun extractMultipleStreamUris(intent: Intent): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
    }
}
