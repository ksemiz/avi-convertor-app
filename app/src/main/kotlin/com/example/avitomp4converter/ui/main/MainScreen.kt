package com.example.avitomp4converter.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.i18n.LocalAppStrings
import com.example.avitomp4converter.model.ConversionItem
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.ItemStatus
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.model.QueueState
import com.example.avitomp4converter.ui.icons.AppIcons
import com.example.avitomp4converter.update.UpdatePhase
import com.example.avitomp4converter.update.UpdateUiState

enum class MainTab {
    HOME,
    SETTINGS
}

@Composable
fun MainScreen(
    modifier: Modifier = Modifier,
    viewModel: MainScreenViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    val pickVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addFiles(context, uris)
        }
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.startConversion(context)
    }

    fun triggerStartConversion() {
        val neededPermissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                neededPermissions += Manifest.permission.POST_NOTIFICATIONS
            }
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                neededPermissions += Manifest.permission.WRITE_EXTERNAL_STORAGE
            }
        }

        if (neededPermissions.isNotEmpty()) {
            permissionsLauncher.launch(neededPermissions.toTypedArray())
        } else {
            viewModel.startConversion(context)
        }
    }

    fun launchFilePicker() {
        val mimeTypes = when (state.conversionType) {
            ConversionType.VIDEO_TO_MP4 -> arrayOf(
                "video/x-msvideo",
                "video/avi",
                "video/msvideo",
                "video/*",
                "application/octet-stream"
            )

            ConversionType.VIDEO_TO_MP3 -> arrayOf(
                "video/mp4",
                "video/*",
                "audio/*",
                "application/octet-stream"
            )
        }
        pickVideosLauncher.launch(mimeTypes)
    }

    MainScreenContent(
        state = state,
        updateState = updateState,
        modifier = modifier,
        onAddFilesClick = ::launchFilePicker,
        onStartClick = ::triggerStartConversion,
        onCancelClick = viewModel::cancelConversion,
        onLanguageChange = { lang -> viewModel.setLanguage(lang, context) },
        onConversionTypeChange = { type -> viewModel.setConversionType(type, context) },
        onModeChange = { mode -> viewModel.setMode(mode, context) },
        onPresetChange = { preset -> viewModel.setQualityPreset(preset, context) },
        onDestinationChange = { dest -> viewModel.setDestination(dest, context) },
        onResetAdvancedDefaults = { viewModel.resetAdvancedDefaults(context) },
        onAutoUpdateToggle = { enabled -> viewModel.setAutoUpdateEnabled(context, enabled) },
        onCheckUpdatesClick = { viewModel.checkForUpdates(context) },
        onInstallUpdateClick = { viewModel.triggerUpdateInstall(context) },
        onGrantInstallPermissionClick = { viewModel.openInstallPermissionSettings(context) },
        onRemoveItem = viewModel::removeItem,
        onRetryItem = { id -> viewModel.retryItem(context, id) },
        onClearFinished = viewModel::clearFinished,
        onDismissBanner = viewModel::dismissBanner,
        onPlayItem = { item -> item.outputUri?.let { MediaSaver.playMedia(context, it, item.type) } },
        onShareItem = { item ->
            item.outputUri?.let { MediaSaver.shareMedia(context, it, item.outputFileName, item.type) }
        }
    )
}

@Composable
fun MainScreenContent(
    state: QueueState,
    modifier: Modifier = Modifier,
    updateState: UpdateUiState = UpdateUiState(),
    onAddFilesClick: () -> Unit,
    onStartClick: () -> Unit,
    onCancelClick: () -> Unit,
    onLanguageChange: (AppLanguage) -> Unit = {},
    onConversionTypeChange: (ConversionType) -> Unit = {},
    onModeChange: (ConversionMode) -> Unit,
    onPresetChange: (QualityPreset) -> Unit,
    onDestinationChange: (OutputDestination) -> Unit,
    onResetAdvancedDefaults: () -> Unit = {},
    onAutoUpdateToggle: (Boolean) -> Unit = {},
    onCheckUpdatesClick: () -> Unit = {},
    onInstallUpdateClick: () -> Unit = {},
    onGrantInstallPermissionClick: () -> Unit = {},
    onRemoveItem: (String) -> Unit,
    onRetryItem: (String?) -> Unit,
    onClearFinished: () -> Unit,
    onDismissBanner: () -> Unit,
    onPlayItem: (ConversionItem) -> Unit,
    onShareItem: (ConversionItem) -> Unit
) {
    val strings = AppStrings.forLanguage(state.language)
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }

    val hasPendingUpdate = updateState.phase in setOf(
        UpdatePhase.UPDATE_AVAILABLE,
        UpdatePhase.DOWNLOADING,
        UpdatePhase.READY_TO_INSTALL,
        UpdatePhase.PERMISSION_REQUIRED
    )

    CompositionLocalProvider(LocalAppStrings provides strings) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopMainHeader(
                    versionName = updateState.currentVersionName,
                    isTurkish = strings.isTurkish,
                    showAddAvi = selectedTab == MainTab.HOME && state.items.isNotEmpty(),
                    addLabel = if (state.conversionType == ConversionType.VIDEO_TO_MP3) {
                        strings.addVideoShort
                    } else {
                        strings.addAviShort
                    },
                    onQuickLanguageToggle = {
                        val next = if (strings.isTurkish) AppLanguage.ENGLISH else AppLanguage.TURKISH
                        onLanguageChange(next)
                    },
                    onAddFilesClick = onAddFilesClick
                )
            },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (selectedTab == MainTab.HOME && state.items.isNotEmpty()) {
                        BottomBatchControlBar(
                            state = state,
                            onStartClick = onStartClick,
                            onCancelClick = onCancelClick,
                            onRetryAllClick = { onRetryItem(null) },
                            onAddMoreClick = onAddFilesClick
                        )
                    }
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == MainTab.HOME,
                            onClick = { selectedTab = MainTab.HOME },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (state.items.isNotEmpty()) {
                                            Badge { Text("${state.items.size}") }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Home,
                                        contentDescription = strings.navHome
                                    )
                                }
                            },
                            label = { Text(strings.navHome) }
                        )
                        NavigationBarItem(
                            selected = selectedTab == MainTab.SETTINGS,
                            onClick = { selectedTab = MainTab.SETTINGS },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (hasPendingUpdate) {
                                            Badge()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Settings,
                                        contentDescription = strings.navSettings
                                    )
                                }
                            },
                            label = { Text(strings.navSettings) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            when (selectedTab) {
                MainTab.HOME -> {
                    HomeTabContent(
                        state = state,
                        updateState = updateState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        onAddFilesClick = onAddFilesClick,
                        onConversionTypeChange = onConversionTypeChange,
                        onOpenSettings = { selectedTab = MainTab.SETTINGS },
                        onInstallUpdateClick = onInstallUpdateClick,
                        onGrantInstallPermissionClick = onGrantInstallPermissionClick,
                        onRemoveItem = onRemoveItem,
                        onRetryItem = onRetryItem,
                        onClearFinished = onClearFinished,
                        onDismissBanner = onDismissBanner,
                        onPlayItem = onPlayItem,
                        onShareItem = onShareItem
                    )
                }

                MainTab.SETTINGS -> {
                    SettingsTabContent(
                        state = state,
                        updateState = updateState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        onLanguageChange = onLanguageChange,
                        onDestinationChange = onDestinationChange,
                        onAutoUpdateToggle = onAutoUpdateToggle,
                        onCheckUpdatesClick = onCheckUpdatesClick,
                        onInstallUpdateClick = onInstallUpdateClick,
                        onGrantInstallPermissionClick = onGrantInstallPermissionClick,
                        onModeChange = onModeChange,
                        onPresetChange = onPresetChange,
                        onResetAdvancedDefaults = onResetAdvancedDefaults
                    )
                }
            }
        }
    }
}

@Composable
private fun TopMainHeader(
    versionName: String,
    isTurkish: Boolean,
    showAddAvi: Boolean,
    addLabel: String,
    onQuickLanguageToggle: () -> Unit,
    onAddFilesClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(25.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = strings.appTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "v$versionName",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = strings.appSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedButton(
                onClick = onQuickLanguageToggle,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Language,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isTurkish) "TR" else "EN",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (showAddAvi) {
                Spacer(modifier = Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onAddFilesClick,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.AddVideo,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(addLabel)
                }
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    state: QueueState,
    updateState: UpdateUiState,
    modifier: Modifier = Modifier,
    onAddFilesClick: () -> Unit,
    onConversionTypeChange: (ConversionType) -> Unit,
    onOpenSettings: () -> Unit,
    onInstallUpdateClick: () -> Unit,
    onGrantInstallPermissionClick: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onRetryItem: (String?) -> Unit,
    onClearFinished: () -> Unit,
    onDismissBanner: () -> Unit,
    onPlayItem: (ConversionItem) -> Unit,
    onShareItem: (ConversionItem) -> Unit
) {
    val strings = LocalAppStrings.current
    val isMp3 = state.conversionType == ConversionType.VIDEO_TO_MP3

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // AVI -> MP4  /  MP4 -> MP3 selector
        item(key = "conversion_type_selector") {
            ConversionTypeSelector(
                selected = state.conversionType,
                enabled = true,
                onSelect = onConversionTypeChange
            )
        }
        // Active GitHub Auto-Update Alert Card on Main Menu
        if (updateState.phase in setOf(
                UpdatePhase.UPDATE_AVAILABLE,
                UpdatePhase.DOWNLOADING,
                UpdatePhase.READY_TO_INSTALL,
                UpdatePhase.PERMISSION_REQUIRED,
                UpdatePhase.INSTALLING
            )
        ) {
            item(key = "update_alert_card") {
                LiveUpdateCard(
                    updateState = updateState,
                    onInstallUpdateClick = onInstallUpdateClick,
                    onGrantInstallPermissionClick = onGrantInstallPermissionClick
                )
            }
        }

        // Optional status banner
        state.statusBanner?.let { bannerText ->
            item(key = "status_banner") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismissBanner,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = strings.dismiss,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (state.items.isEmpty()) {
            // Redesigned Clean Main Menu Hero Card
            item(key = "main_menu_hero") {
                ElevatedCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 30.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isMp3) AppIcons.MusicNote else AppIcons.AddVideo,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(38.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(18.dp))
                        Text(
                            text = if (isMp3) strings.heroTitleMp3 else strings.heroTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isMp3) strings.heroSubtitleMp3 else strings.heroSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(
                            onClick = onAddFilesClick,
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = AppIcons.AddVideo,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isMp3) strings.chooseMp3SourceFiles else strings.chooseAviFiles,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Simple 2-tile Main Menu Quick Summary (tapping navigates to Settings)
            item(key = "main_menu_quick_tiles") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedCard(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.quickFolderLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.destinationLabel(state.destination),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = state.destination.folderFor(state.conversionType),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedCard(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.quickModeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isMp3) "MP3" else strings.modeTitle(state.mode),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isMp3) {
                                    "${strings.qualityLabel(state.qualityPreset)} • ${state.qualityPreset.mp3Bitrate.removeSuffix("k")} kbps"
                                } else {
                                    strings.qualityLabel(state.qualityPreset)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            item(key = "queue_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.queueHeader(state.completedCount, state.items.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    val hasFinished = state.items.any {
                        it.status == ItemStatus.COMPLETED ||
                            it.status == ItemStatus.FAILED ||
                            it.status == ItemStatus.CANCELLED
                    }
                    if (hasFinished && !state.isRunning) {
                        TextButton(onClick = onClearFinished) {
                            Text(strings.clearFinished)
                        }
                    }
                }
            }

            items(
                items = state.items,
                key = { it.id }
            ) { item ->
                ConversionItemCard(
                    item = item,
                    isQueueRunning = state.isRunning,
                    onRemove = { onRemoveItem(item.id) },
                    onRetry = { onRetryItem(item.id) },
                    onPlay = { onPlayItem(item) },
                    onShare = { onShareItem(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTabContent(
    state: QueueState,
    updateState: UpdateUiState,
    modifier: Modifier = Modifier,
    onLanguageChange: (AppLanguage) -> Unit,
    onDestinationChange: (OutputDestination) -> Unit,
    onAutoUpdateToggle: (Boolean) -> Unit,
    onCheckUpdatesClick: () -> Unit,
    onInstallUpdateClick: () -> Unit,
    onGrantInstallPermissionClick: () -> Unit,
    onModeChange: (ConversionMode) -> Unit,
    onPresetChange: (QualityPreset) -> Unit,
    onResetAdvancedDefaults: () -> Unit
) {
    val strings = LocalAppStrings.current
    var advancedExpanded by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Simple Settings Card (Language + Save Folder)
        item(key = "simple_settings_card") {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.settingsHeaderTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.settingsHeaderSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(14.dp))

                    // Language Picker
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.Language,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.languageSectionTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = state.language == AppLanguage.SYSTEM,
                            onClick = { onLanguageChange(AppLanguage.SYSTEM) },
                            label = { Text(strings.languageSystem) }
                        )
                        FilterChip(
                            selected = state.language == AppLanguage.TURKISH,
                            onClick = { onLanguageChange(AppLanguage.TURKISH) },
                            label = { Text("Türkçe") }
                        )
                        FilterChip(
                            selected = state.language == AppLanguage.ENGLISH,
                            onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                            label = { Text("English") }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Save Folder Picker
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = AppIcons.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.saveLocationTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = strings.saveLocationSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutputDestination.entries.forEach { dest ->
                            FilterChip(
                                selected = state.destination == dest,
                                enabled = !state.isRunning,
                                onClick = { onDestinationChange(dest) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(strings.destinationLabel(dest)) }
                            )
                        }
                    }
                }
            }
        }

        // 2. GitHub Automatic Update Card
        item(key = "auto_update_card") {
            ElevatedCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.autoUpdateTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.autoUpdateSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = state.autoUpdateEnabled,
                            onCheckedChange = onAutoUpdateToggle
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider()
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = strings.currentVersionLabel(updateState.currentVersionName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val statusText = when (updateState.phase) {
                        UpdatePhase.CHECKING -> strings.checkingUpdatesLabel
                        UpdatePhase.UP_TO_DATE -> strings.upToDateLabel
                        UpdatePhase.UPDATE_AVAILABLE -> {
                            val ver = updateState.availableVersion?.versionName ?: ""
                            strings.updateAvailableBannerTitle(ver)
                        }
                        UpdatePhase.DOWNLOADING -> {
                            val ver = updateState.availableVersion?.versionName ?: ""
                            val pct = (updateState.downloadProgress * 100f).toInt().coerceIn(0, 99)
                            strings.updateDownloadingLabel(ver, pct)
                        }
                        UpdatePhase.READY_TO_INSTALL,
                        UpdatePhase.INSTALLING -> {
                            val ver = updateState.availableVersion?.versionName ?: ""
                            strings.updateReadyLabel(ver)
                        }
                        UpdatePhase.PERMISSION_REQUIRED -> strings.grantInstallPermissionDesc
                        UpdatePhase.ERROR -> strings.updateCheckError(updateState.errorMessage ?: "")
                        UpdatePhase.IDLE -> null
                    }

                    statusText?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (updateState.phase == UpdatePhase.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    if (updateState.phase == UpdatePhase.CHECKING || updateState.phase == UpdatePhase.DOWNLOADING) {
                        if (updateState.phase == UpdatePhase.CHECKING) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(
                                progress = { updateState.downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    when (updateState.phase) {
                        UpdatePhase.PERMISSION_REQUIRED -> {
                            Button(
                                onClick = onGrantInstallPermissionClick,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.grantInstallPermissionButton)
                            }
                        }

                        UpdatePhase.READY_TO_INSTALL -> {
                            val ver = updateState.availableVersion?.versionName ?: ""
                            Button(
                                onClick = onInstallUpdateClick,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = AppIcons.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.installReadyButton(ver))
                            }
                        }

                        UpdatePhase.UPDATE_AVAILABLE -> {
                            val ver = updateState.availableVersion?.versionName ?: ""
                            Button(
                                onClick = onInstallUpdateClick,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = AppIcons.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.updateNowButton(ver))
                            }
                        }

                        else -> {
                            OutlinedButton(
                                onClick = onCheckUpdatesClick,
                                enabled = updateState.phase != UpdatePhase.CHECKING &&
                                    updateState.phase != UpdatePhase.DOWNLOADING,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = AppIcons.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.checkUpdatesButton)
                            }
                        }
                    }
                }
            }
        }

        // 3. Optional Collapsible Advanced Settings Card
        item(key = "advanced_settings_card") {
            OutlinedCard(
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { advancedExpanded = !advancedExpanded }
                    ) {
                        Icon(
                            imageVector = AppIcons.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.advancedSettingsTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = strings.advancedSettingsSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { advancedExpanded = !advancedExpanded }) {
                            Text(if (advancedExpanded) strings.hideAdvanced else strings.showAdvanced)
                        }
                    }

                    AnimatedVisibility(visible = advancedExpanded) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            HorizontalDivider(modifier = Modifier.padding(bottom = 14.dp))

                            Text(
                                text = strings.conversionModeTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ConversionMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = state.mode == mode,
                                        enabled = !state.isRunning,
                                        onClick = { onModeChange(mode) },
                                        label = { Text(strings.modeTitle(mode)) }
                                    )
                                }
                            }
                            Text(
                                text = strings.modeSubtitle(state.mode),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                            )

                            Text(
                                text = strings.qualityPresetTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                QualityPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = state.qualityPreset == preset,
                                        enabled = !state.isRunning,
                                        onClick = { onPresetChange(preset) },
                                        label = { Text(strings.qualityLabel(preset)) }
                                    )
                                }
                            }
                            Text(
                                text = strings.qualityDetail(state.qualityPreset) + "\n" +
                                    strings.mp3QualityDetail(state.qualityPreset),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp, bottom = 14.dp)
                            )

                            OutlinedButton(
                                onClick = onResetAdvancedDefaults,
                                enabled = !state.isRunning,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.resetDefaultsButton)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveUpdateCard(
    updateState: UpdateUiState,
    onInstallUpdateClick: () -> Unit,
    onGrantInstallPermissionClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val ver = updateState.availableVersion?.versionName ?: ""

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = AppIcons.Download,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (updateState.phase == UpdatePhase.PERMISSION_REQUIRED) {
                        strings.grantInstallPermissionTitle
                    } else {
                        strings.updateAvailableBannerTitle(ver)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            val sub = when (updateState.phase) {
                UpdatePhase.DOWNLOADING -> {
                    val pct = (updateState.downloadProgress * 100f).toInt().coerceIn(0, 99)
                    strings.updateDownloadingLabel(ver, pct)
                }
                UpdatePhase.READY_TO_INSTALL,
                UpdatePhase.INSTALLING -> strings.updateReadyLabel(ver)
                UpdatePhase.PERMISSION_REQUIRED -> strings.grantInstallPermissionDesc
                else -> strings.updateAvailableBannerSubtitle
            }

            Text(
                text = sub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            if (updateState.phase == UpdatePhase.DOWNLOADING || updateState.phase == UpdatePhase.INSTALLING) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { updateState.downloadProgress.coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = if (updateState.phase == UpdatePhase.PERMISSION_REQUIRED) {
                        onGrantInstallPermissionClick
                    } else {
                        onInstallUpdateClick
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = when (updateState.phase) {
                            UpdatePhase.PERMISSION_REQUIRED -> strings.grantInstallPermissionButton
                            UpdatePhase.READY_TO_INSTALL -> strings.installReadyButton(ver)
                            else -> strings.updateNowButton(ver)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ConversionItemCard(
    item: ConversionItem,
    isQueueRunning: Boolean,
    onRemove: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onShare: () -> Unit
) {
    val strings = LocalAppStrings.current
    val animatedProgress by animateFloatAsState(
        targetValue = item.progress.coerceIn(0f, 1f),
        label = "item_progress"
    )

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val metaParts = buildList {
                        add(strings.conversionTypeLabel(item.type))
                        add(MediaSaver.formatBytes(item.sourceSizeBytes))
                        item.resolution?.let { add(it) }
                        if (item.videoCodec != null) {
                            val audioPart = item.audioCodec?.let { "/$it" } ?: ""
                            add("${item.videoCodec}$audioPart")
                        }
                        val dur = MediaSaver.formatDuration(item.durationMs)
                        if (dur.isNotEmpty()) add(dur)
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                StatusPill(status = item.status)

                if (item.status == ItemStatus.QUEUED ||
                    (!isQueueRunning && item.status != ItemStatus.CONVERTING)
                ) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = strings.removeQueueItem,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item.strategyBadge?.let { badge ->
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            when (item.status) {
                ItemStatus.ANALYZING,
                ItemStatus.CONVERTING,
                ItemStatus.SAVING -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (item.status == ItemStatus.ANALYZING) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val stepText = when (item.status) {
                            ItemStatus.ANALYZING -> strings.stepAnalyzing
                            ItemStatus.SAVING -> strings.stepSaving
                            else -> strings.stepConverting(item.outputFileName)
                        }
                        Text(
                            text = stepText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val pct = (item.progress * 100f).toInt().coerceIn(0, 100)
                        val rightText = if (item.speedText != null) "$pct% • ${item.speedText}" else "$pct%"
                        Text(
                            text = rightText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                ItemStatus.COMPLETED -> {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.savedLabel(
                            item.outputPathLabel ?: item.outputFileName,
                            MediaSaver.formatBytes(item.outputSizeBytes)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = onPlay,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Play,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (item.type == ConversionType.VIDEO_TO_MP3) strings.playMp3 else strings.playMp4)
                        }
                        OutlinedButton(
                            onClick = onShare,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Share,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.share)
                        }
                    }
                }

                ItemStatus.FAILED,
                ItemStatus.CANCELLED -> {
                    item.errorMessage?.let { msg ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!isQueueRunning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.retry)
                        }
                    }
                }

                ItemStatus.QUEUED -> Unit
            }
        }
    }
}

@Composable
private fun ConversionTypeSelector(
    selected: ConversionType,
    enabled: Boolean,
    onSelect: (ConversionType) -> Unit
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = strings.conversionTypeTitle,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ConversionType.entries.forEach { type ->
                val isSelected = type == selected
                val container = if (isSelected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                }
                val content = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                OutlinedCard(
                    onClick = { onSelect(type) },
                    enabled = enabled,
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = container, contentColor = content),
                    border = androidx.compose.foundation.BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (type == ConversionType.VIDEO_TO_MP3) AppIcons.MusicNote else AppIcons.AddVideo,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = strings.conversionTypeLabel(type),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Text(
                                text = strings.conversionTypeDetail(type),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: ItemStatus) {
    val strings = LocalAppStrings.current
    val (bg, fg) = when (status) {
        ItemStatus.QUEUED -> Pair(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        ItemStatus.ANALYZING,
        ItemStatus.CONVERTING,
        ItemStatus.SAVING -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        ItemStatus.COMPLETED -> Pair(
            Color(0xFF1B5E20).copy(alpha = 0.16f),
            Color(0xFF2E7D32)
        )
        ItemStatus.FAILED -> Pair(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        ItemStatus.CANCELLED -> Pair(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = Modifier.padding(horizontal = 6.dp)
    ) {
        Text(
            text = strings.statusLabel(status),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BottomBatchControlBar(
    state: QueueState,
    onStartClick: () -> Unit,
    onCancelClick: () -> Unit,
    onRetryAllClick: () -> Unit,
    onAddMoreClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val overallProgress by animateFloatAsState(
        targetValue = state.overallProgress,
        label = "overall_progress"
    )

    Surface(
        tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (state.isRunning) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.backgroundActive((overallProgress * 100).toInt()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${state.completedCount}/${state.items.size}",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { overallProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onCancelClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.cancelBatch)
                }
            } else {
                val queuedCount = state.queuedCount
                val retryableCount = state.items.count {
                    it.status == ItemStatus.FAILED || it.status == ItemStatus.CANCELLED
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onAddMoreClick,
                        modifier = Modifier.weight(0.42f)
                    ) {
                        Text(strings.addMore)
                    }

                    if (queuedCount > 0) {
                        Button(
                            onClick = onStartClick,
                            modifier = Modifier.weight(0.58f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.convertCount(queuedCount))
                        }
                    } else if (retryableCount > 0) {
                        Button(
                            onClick = onRetryAllClick,
                            modifier = Modifier.weight(0.58f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.retryCount(retryableCount))
                        }
                    } else {
                        Button(
                            onClick = onAddMoreClick,
                            modifier = Modifier.weight(0.58f)
                        ) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.allConverted)
                        }
                    }
                }
            }
        }
    }
}
