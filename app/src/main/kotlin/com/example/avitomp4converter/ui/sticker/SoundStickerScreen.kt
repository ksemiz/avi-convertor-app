package com.example.avitomp4converter.ui.sticker

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.LocalAppStrings
import com.example.avitomp4converter.sticker.CreatedStickerItem
import com.example.avitomp4converter.sticker.SelectedMediaClip
import com.example.avitomp4converter.sticker.SoundStickerSpecs
import com.example.avitomp4converter.sticker.SoundStickerUiState
import com.example.avitomp4converter.sticker.StickerAudioMode
import com.example.avitomp4converter.sticker.StickerBuildStatus
import com.example.avitomp4converter.sticker.StickerCropMode
import com.example.avitomp4converter.ui.icons.AppIcons
import kotlinx.coroutines.delay
import java.util.Locale

private val WhatsAppGreen = Color(0xFF1B8E5A)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundStickerTabContent(
    state: SoundStickerUiState,
    modifier: Modifier = Modifier,
    onSelectVideoUri: (Uri) -> Unit,
    onSelectAudioUri: (Uri) -> Unit,
    onClearVideo: () -> Unit,
    onClearAudio: () -> Unit,
    onVideoStartChange: (Float) -> Unit,
    onAudioStartChange: (Float) -> Unit,
    onDurationChange: (Float) -> Unit,
    onCropModeChange: (StickerCropMode) -> Unit,
    onAudioModeChange: (StickerAudioMode) -> Unit,
    onLoopShortVideoChange: (Boolean) -> Unit,
    onCreateClick: () -> Unit,
    onCancelClick: () -> Unit,
    onDismissBanner: () -> Unit,
    onPlayCreated: (CreatedStickerItem) -> Unit,
    onShareCreated: (CreatedStickerItem) -> Unit,
    onOpenWhatsApp: () -> Unit,
    onRemoveCreated: (String) -> Unit,
    onClearCreated: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectVideoUri(uri)
        }
    }

    val pickAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSelectAudioUri(uri)
        }
    }

    var isPreviewPlaying by remember { mutableStateOf(false) }
    val activePlayer = remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudioPreview() {
        runCatching {
            activePlayer.value?.stop()
        }
        runCatching {
            activePlayer.value?.release()
        }
        activePlayer.value = null
        isPreviewPlaying = false
    }

    fun startAudioPreview(clip: SelectedMediaClip) {
        stopAudioPreview()
        runCatching {
            val player = MediaPlayer()
            player.setDataSource(context, clip.uri)
            player.setOnPreparedListener { mp ->
                val seekMs = (state.audioStartSec * 1000f).toInt().coerceAtLeast(0)
                if (seekMs > 0) {
                    runCatching { mp.seekTo(seekMs) }
                }
                mp.start()
                isPreviewPlaying = true
            }
            player.setOnCompletionListener {
                stopAudioPreview()
            }
            player.setOnErrorListener { _, _, _ ->
                stopAudioPreview()
                true
            }
            activePlayer.value = player
            player.prepareAsync()
        }.onFailure {
            stopAudioPreview()
        }
    }

    LaunchedEffect(state.selectedAudio?.uri) {
        stopAudioPreview()
    }

    LaunchedEffect(isPreviewPlaying, state.durationSec) {
        if (isPreviewPlaying) {
            val previewMs = (state.durationSec * 1000f).toLong().coerceIn(500L, 5000L)
            delay(previewMs)
            stopAudioPreview()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopAudioPreview()
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!state.bannerMessage.isNullOrBlank()) {
            item(key = "sticker_banner") {
                StickerFeedbackBanner(
                    message = state.bannerMessage,
                    isError = state.bannerIsError,
                    onDismiss = onDismissBanner
                )
            }
        }

        item(key = "sticker_limits_card") {
            ElevatedCard(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(WhatsAppGreen.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.SoundSticker,
                                contentDescription = null,
                                tint = WhatsAppGreen,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.stickerHeroTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.stickerLimitsTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = WhatsAppGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = strings.stickerHeroSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SpecPill(strings.stickerLimitCanvasChip)
                        SpecPill(strings.stickerLimitDurationChip)
                        SpecPill(strings.stickerLimitCodecChip)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = strings.stickerLimitsNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "sticker_video_card") {
            VideoSelectorCard(
                clip = state.selectedVideo,
                isProbing = state.isProbingVideo,
                videoStartSec = state.videoStartSec,
                enabled = !state.isBuilding,
                onPickClick = {
                    pickVideoLauncher.launch(arrayOf("video/*"))
                },
                onClearClick = onClearVideo,
                onStartChange = onVideoStartChange
            )
        }

        item(key = "sticker_audio_card") {
            AudioSelectorCard(
                clip = state.selectedAudio,
                isProbing = state.isProbingAudio,
                audioStartSec = state.audioStartSec,
                isPreviewPlaying = isPreviewPlaying,
                enabled = !state.isBuilding,
                onPickClick = {
                    pickAudioLauncher.launch(arrayOf("audio/*", "video/*"))
                },
                onClearClick = {
                    stopAudioPreview()
                    onClearAudio()
                },
                onStartChange = onAudioStartChange,
                onTogglePreview = {
                    val clip = state.selectedAudio ?: return@AudioSelectorCard
                    if (isPreviewPlaying) stopAudioPreview() else startAudioPreview(clip)
                }
            )
        }

        item(key = "sticker_options_card") {
            StickerOptionsCard(
                state = state,
                onDurationChange = onDurationChange,
                onCropModeChange = onCropModeChange,
                onAudioModeChange = onAudioModeChange,
                onLoopShortVideoChange = onLoopShortVideoChange
            )
        }

        item(key = "sticker_action_card") {
            StickerBuildActionCard(
                state = state,
                onCreateClick = {
                    stopAudioPreview()
                    onCreateClick()
                },
                onCancelClick = onCancelClick
            )
        }

        if (state.createdStickers.isNotEmpty()) {
            item(key = "sticker_results_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.stickerResultsHeader(state.createdStickers.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearCreated) {
                        Text(strings.stickerClearResults)
                    }
                }
            }

            items(state.createdStickers, key = { it.id }) { item ->
                CreatedStickerCard(
                    item = item,
                    onPlay = { onPlayCreated(item) },
                    onShare = { onShareCreated(item) },
                    onOpenWhatsApp = onOpenWhatsApp,
                    onRemove = { onRemoveCreated(item.id) }
                )
            }
        }

        item(key = "sticker_whatsapp_guide") {
            OutlinedCard(
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.stickerGuideTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    strings.stickerGuideSteps.forEach { step ->
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "sticker_bottom_spacer") {
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SpecPill(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StickerFeedbackBanner(
    message: String,
    isError: Boolean,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        WhatsAppGreen.copy(alpha = 0.14f)
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onDismiss) {
                Text(strings.dismiss)
            }
        }
    }
}

@Composable
private fun VideoSelectorCard(
    clip: SelectedMediaClip?,
    isProbing: Boolean,
    videoStartSec: Float,
    enabled: Boolean,
    onPickClick: () -> Unit,
    onClearClick: () -> Unit,
    onStartChange: (Float) -> Unit
) {
    val strings = LocalAppStrings.current
    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.stickerVideoSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (clip != null) {
                    TextButton(onClick = onPickClick, enabled = enabled && !isProbing) {
                        Text(strings.stickerChangeVideoButton)
                    }
                    IconButton(onClick = onClearClick, enabled = enabled && !isProbing) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = strings.removeQueueItem,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isProbing) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.stickerVideoProbing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (clip == null) {
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onPickClick,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.AddVideo,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.stickerPickVideoButton)
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StickerSquareThumbnail(
                        clip = clip,
                        showSpeakerBadge = true,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = clip.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val durLabel = MediaSaver.formatDuration(clip.durationMs).ifEmpty { "—" }
                        val sizeLabel = MediaSaver.formatBytes(clip.sizeBytes)
                        val resLabel = clip.resolution ?: ""
                        val meta = listOf(resLabel, durLabel, sizeLabel).filter { it.isNotBlank() }.joinToString(" • ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (clip.durationMs > 5000L) {
                            Text(
                                text = strings.stickerVideoTrimNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                val maxStart = SoundStickerSpecs.maxStartSec(clip.durationMs)
                if (maxStart >= 0.2f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.stickerVideoStartLabel(videoStartSec),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = videoStartSec.coerceIn(0f, maxStart),
                        onValueChange = onStartChange,
                        valueRange = 0f..maxStart,
                        enabled = enabled
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioSelectorCard(
    clip: SelectedMediaClip?,
    isProbing: Boolean,
    audioStartSec: Float,
    isPreviewPlaying: Boolean,
    enabled: Boolean,
    onPickClick: () -> Unit,
    onClearClick: () -> Unit,
    onStartChange: (Float) -> Unit,
    onTogglePreview: () -> Unit
) {
    val strings = LocalAppStrings.current
    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.stickerAudioSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (clip != null) {
                    TextButton(onClick = onPickClick, enabled = enabled && !isProbing) {
                        Text(strings.stickerChangeAudioButton)
                    }
                    IconButton(onClick = onClearClick, enabled = enabled && !isProbing) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = strings.removeQueueItem,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isProbing) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.stickerAudioProbing,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (clip == null) {
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onPickClick,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.stickerPickAudioButton)
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = clip.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val durLabel = MediaSaver.formatDuration(clip.durationMs).ifEmpty { "—" }
                        val sizeLabel = MediaSaver.formatBytes(clip.sizeBytes)
                        val codecLabel = clip.codec?.uppercase(Locale.ROOT).orEmpty()
                        val meta = listOf(codecLabel, durLabel, sizeLabel).filter { it.isNotBlank() }.joinToString(" • ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onTogglePreview,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) AppIcons.Stop else AppIcons.VolumeUp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPreviewPlaying) strings.stickerStopAudioButton else strings.stickerPreviewAudioButton,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                val maxStart = SoundStickerSpecs.maxStartSec(clip.durationMs)
                if (maxStart >= 0.2f) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = strings.stickerAudioStartLabel(audioStartSec),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Slider(
                        value = audioStartSec.coerceIn(0f, maxStart),
                        onValueChange = onStartChange,
                        valueRange = 0f..maxStart,
                        enabled = enabled
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StickerOptionsCard(
    state: SoundStickerUiState,
    onDurationChange: (Float) -> Unit,
    onCropModeChange: (StickerCropMode) -> Unit,
    onAudioModeChange: (StickerAudioMode) -> Unit,
    onLoopShortVideoChange: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val maxDur = state.effectiveMaxDurationSec
    val minDur = minOf(SoundStickerSpecs.MIN_DURATION_SEC, maxDur)

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = strings.stickerOptionsSectionTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WhatsAppGreen.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = strings.stickerCompliantBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = WhatsAppGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = strings.stickerDurationLabel(state.durationSec, maxDur),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold
            )

            if (maxDur > minDur + 0.05f) {
                Slider(
                    value = state.durationSec.coerceIn(minDur, maxDur),
                    onValueChange = onDurationChange,
                    valueRange = minDur..maxDur,
                    enabled = !state.isBuilding
                )
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                text = strings.stickerCropModeTitle,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StickerCropMode.entries.forEach { mode ->
                    FilterChip(
                        selected = state.cropMode == mode,
                        onClick = { onCropModeChange(mode) },
                        enabled = !state.isBuilding,
                        label = { Text(strings.stickerCropModeLabel(mode)) }
                    )
                }
            }

            if (state.selectedVideo?.hasAudio == true) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.stickerAudioModeTitle,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StickerAudioMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.audioMode == mode,
                            onClick = { onAudioModeChange(mode) },
                            enabled = !state.isBuilding,
                            label = { Text(strings.stickerAudioModeLabel(mode)) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = state.needsVideoLoopOption) {
                Column {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.stickerLoopShortVideoTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.stickerLoopShortVideoSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = state.loopShortVideo,
                            onCheckedChange = onLoopShortVideoChange,
                            enabled = !state.isBuilding
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StickerBuildActionCard(
    state: SoundStickerUiState,
    onCreateClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val animatedProgress by animateFloatAsState(
        targetValue = state.buildProgress.coerceIn(0f, 1f),
        label = "sticker_progress"
    )

    if (state.isBuilding) {
        ElevatedCard(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val statusText = when (state.buildStatus) {
                    StickerBuildStatus.PREPARING -> strings.stickerStatusPreparing
                    StickerBuildStatus.ENCODING -> strings.stickerStatusEncoding((animatedProgress * 100).toInt())
                    StickerBuildStatus.SAVING -> strings.stickerStatusSaving
                    else -> ""
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    state.buildSpeedLabel?.let { speed ->
                        Text(
                            text = speed,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onCancelClick,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(strings.stickerCancelButton)
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = onCreateClick,
                enabled = state.canCreate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = WhatsAppGreen,
                    contentColor = Color.White
                )
            ) {
                Icon(
                    imageVector = AppIcons.SoundSticker,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.stickerCreateButton,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (state.selectedVideo == null || state.selectedAudio == null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.stickerMissingInputsHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun StickerSquareThumbnail(
    clip: SelectedMediaClip?,
    showSpeakerBadge: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = clip?.previewBitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = AppIcons.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(26.dp)
            )
        }
        if (showSpeakerBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(WhatsAppGreen),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.VolumeUp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreatedStickerCard(
    item: CreatedStickerItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onOpenWhatsApp: () -> Unit,
    onRemove: () -> Unit
) {
    val strings = LocalAppStrings.current
    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = item.previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.SoundSticker,
                            contentDescription = null,
                            tint = WhatsAppGreen,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(WhatsAppGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.VolumeUp,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val secText = String.format(Locale.US, "%.1fs", item.durationMs / 1000f)
                    Text(
                        text = "${item.resolution} • $secText • ${MediaSaver.formatBytes(item.sizeBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WhatsAppGreen,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = item.outputPathLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onRemove) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = strings.removeQueueItem,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = onPlay,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(AppIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.stickerPlayButton)
                }
                OutlinedButton(
                    onClick = onShare,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(AppIcons.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.stickerShareButton)
                }
                Button(
                    onClick = onOpenWhatsApp,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WhatsAppGreen,
                        contentColor = Color.White
                    )
                ) {
                    Icon(AppIcons.SoundSticker, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.stickerOpenWhatsAppButton)
                }
            }
        }
    }
}
