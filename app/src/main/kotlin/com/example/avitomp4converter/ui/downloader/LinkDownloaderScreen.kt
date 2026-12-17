package com.example.avitomp4converter.ui.downloader

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.avitomp4converter.downloader.AnalyzedMedia
import com.example.avitomp4converter.downloader.DownloadOption
import com.example.avitomp4converter.downloader.DownloadStatus
import com.example.avitomp4converter.downloader.DownloadTaskItem
import com.example.avitomp4converter.downloader.DownloaderUiState
import com.example.avitomp4converter.downloader.MediaKind
import com.example.avitomp4converter.engine.MediaSaver
import com.example.avitomp4converter.i18n.LocalAppStrings
import com.example.avitomp4converter.ui.icons.AppIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private object ThumbnailMemoryCache {
    private val cache = LruCache<String, ImageBitmap>(36)

    fun get(url: String): ImageBitmap? = cache.get(url)
    fun put(url: String, bmp: ImageBitmap) {
        cache.put(url, bmp)
    }
}

@Composable
fun NetworkThumbnailImage(
    url: String?,
    contentDescription: String?,
    fallbackIcon: ImageVector,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(url) {
        mutableStateOf(url?.let { ThumbnailMemoryCache.get(it) })
    }

    LaunchedEffect(url) {
        if (url.isNullOrBlank() || !url.startsWith("https://", ignoreCase = true)) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = ThumbnailMemoryCache.get(url)
        if (cached != null) {
            bitmap = cached
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sampleSize = 1
                    while (bounds.outWidth / sampleSize > 1080 || bounds.outHeight / sampleSize > 1080) {
                        sampleSize *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (loaded != null) {
            ThumbnailMemoryCache.put(url, loaded)
            bitmap = loaded
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LinkDownloaderTabContent(
    state: DownloaderUiState,
    modifier: Modifier = Modifier,
    onUrlChange: (String) -> Unit,
    onClearUrl: () -> Unit,
    onPasteClick: () -> Unit,
    onClipboardSuggestionClick: () -> Unit,
    onAnalyzeClick: () -> Unit,
    onCancelAnalysisClick: () -> Unit,
    onFilterSelect: (MediaKind?) -> Unit,
    onDownloadOptionClick: (AnalyzedMedia, DownloadOption) -> Unit,
    onDownloadAllImagesClick: (AnalyzedMedia) -> Unit,
    onOpenTaskClick: (DownloadTaskItem) -> Unit,
    onShareTaskClick: (DownloadTaskItem) -> Unit,
    onConvertToMp3Click: (DownloadTaskItem) -> Unit,
    onCancelTaskClick: (String) -> Unit,
    onRetryTaskClick: (String) -> Unit,
    onRemoveTaskClick: (String) -> Unit,
    onClearFinishedClick: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val strings = LocalAppStrings.current
    val keyboard = LocalSoftwareKeyboardController.current

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Optional banner
        state.statusBanner?.let { bannerText ->
            item(key = "dl_banner") {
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
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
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

        // 1. SaveFrom-style Hero Link Input Card
        item(key = "dl_hero_card") {
            ElevatedCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.Download,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.dlHeroTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.dlHeroSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedTextField(
                        value = state.urlInput,
                        onValueChange = onUrlChange,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = {
                            Text(
                                text = strings.dlUrlPlaceholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Link,
                                contentDescription = null
                            )
                        },
                        trailingIcon = {
                            if (state.urlInput.isNotBlank()) {
                                IconButton(onClick = onClearUrl) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = strings.dismiss
                                    )
                                }
                            } else {
                                TextButton(onClick = onPasteClick) {
                                    Icon(
                                        imageVector = AppIcons.Paste,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.dlPasteButton)
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboard?.hide()
                                onAnalyzeClick()
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Clipboard one-tap suggestion pill
                    state.clipboardSuggestionUrl?.let { suggested ->
                        Spacer(modifier = Modifier.height(8.dp))
                        AssistChip(
                            onClick = {
                                keyboard?.hide()
                                onClipboardSuggestionClick()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = AppIcons.Paste,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = strings.dlClipboardSuggestion(suggested),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (state.isAnalyzing) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.dlAnalyzingLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onCancelAnalysisClick) {
                                Text(strings.dlCancelAnalysis)
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                keyboard?.hide()
                                onAnalyzeClick()
                            },
                            enabled = state.urlInput.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 13.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = AppIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.dlAnalyzeButton,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 2. Analyze Error Card
        state.analyzeError?.let { err ->
            item(key = "dl_error_card") {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(onClick = onAnalyzeClick) {
                            Text(strings.retry)
                        }
                    }
                }
            }
        }

        // 3. Supported Platforms Guide (when idle)
        if (state.analyzedMedia == null && !state.isAnalyzing && state.analyzeError == null) {
            item(key = "dl_supported_card") {
                OutlinedCard(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = strings.dlSupportedTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.dlSupportedSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val badges = listOf(
                            "YouTube",
                            "Instagram",
                            "TikTok",
                            "X / Twitter",
                            "Pinterest",
                            "Reddit",
                            "Facebook",
                            "MP4 / JPG / PNG"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            badges.forEach { badge ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Analyzed Media Preview & Quality Selector Card
        state.analyzedMedia?.let { media ->
            item(key = "dl_analyzed_card") {
                AnalyzedMediaCard(
                    media = media,
                    selectedFilter = state.selectedKindFilter,
                    onFilterSelect = onFilterSelect,
                    onDownloadOptionClick = { opt -> onDownloadOptionClick(media, opt) },
                    onDownloadAllImagesClick = { onDownloadAllImagesClick(media) }
                )
            }
        }

        // 5. Downloads History & Active Tasks
        if (state.tasks.isNotEmpty()) {
            item(key = "dl_tasks_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.dlDownloadsHeader(state.tasks.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    val hasFinished = state.tasks.any {
                        it.status == DownloadStatus.COMPLETED ||
                            it.status == DownloadStatus.FAILED ||
                            it.status == DownloadStatus.CANCELLED
                    }
                    if (hasFinished) {
                        TextButton(onClick = onClearFinishedClick) {
                            Text(strings.dlClearFinished)
                        }
                    }
                }
            }

            items(
                items = state.tasks,
                key = { it.id }
            ) { task ->
                DownloadTaskCard(
                    task = task,
                    onOpenClick = { onOpenTaskClick(task) },
                    onShareClick = { onShareTaskClick(task) },
                    onConvertToMp3Click = { onConvertToMp3Click(task) },
                    onCancelClick = { onCancelTaskClick(task.id) },
                    onRetryClick = { onRetryTaskClick(task.id) },
                    onRemoveClick = { onRemoveTaskClick(task.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnalyzedMediaCard(
    media: AnalyzedMedia,
    selectedFilter: MediaKind?,
    onFilterSelect: (MediaKind?) -> Unit,
    onDownloadOptionClick: (DownloadOption) -> Unit,
    onDownloadAllImagesClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val availableKinds = media.options.map { it.kind }.distinct()
    val filteredOptions = if (selectedFilter == null || selectedFilter !in availableKinds) {
        media.options
    } else {
        media.options.filter { it.kind == selectedFilter }
    }
    val imageCount = media.options.count { it.kind == MediaKind.IMAGE }

    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Preview Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
            ) {
                val primaryKind = media.options.firstOrNull()?.kind ?: MediaKind.VIDEO
                val fallbackIcon = when (primaryKind) {
                    MediaKind.VIDEO -> AppIcons.Movie
                    MediaKind.IMAGE -> AppIcons.Image
                    MediaKind.AUDIO -> AppIcons.MusicNote
                }
                NetworkThumbnailImage(
                    url = media.thumbnailUrl,
                    contentDescription = media.title,
                    fallbackIcon = fallbackIcon,
                    modifier = Modifier.fillMaxSize()
                )

                // Platform badge
                Surface(
                    color = Color.Black.copy(alpha = 0.68f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = media.platformName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Duration badge
                media.durationSec?.takeIf { it > 0L }?.let { sec ->
                    Surface(
                        color = Color.Black.copy(alpha = 0.68f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = MediaSaver.formatDuration(sec * 1000L),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = media.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            media.author?.takeIf { it.isNotBlank() }?.let { author ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (availableKinds.size > 1) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { onFilterSelect(null) },
                        label = { Text(strings.dlFilterAll) }
                    )
                    availableKinds.forEach { kind ->
                        FilterChip(
                            selected = selectedFilter == kind,
                            onClick = { onFilterSelect(kind) },
                            label = { Text(strings.dlKindLabel(kind)) }
                        )
                    }
                }
            }

            if (imageCount > 1 && (selectedFilter == null || selectedFilter == MediaKind.IMAGE)) {
                Spacer(modifier = Modifier.height(8.dp))
                FilledTonalButton(
                    onClick = onDownloadAllImagesClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = AppIcons.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.dlDownloadAllImages(imageCount))
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredOptions.forEach { option ->
                    DownloadOptionRow(
                        option = option,
                        onClick = { onDownloadOptionClick(option) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadOptionRow(
    option: DownloadOption,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val containerColor = if (option.isRecommended) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (option.kind == MediaKind.IMAGE && !option.previewImageUrl.isNullOrBlank()) {
                NetworkThumbnailImage(
                    url = option.previewImageUrl,
                    contentDescription = option.label,
                    fallbackIcon = AppIcons.Image,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                val icon = when (option.kind) {
                    MediaKind.VIDEO -> AppIcons.Movie
                    MediaKind.IMAGE -> AppIcons.Image
                    MediaKind.AUDIO -> AppIcons.MusicNote
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (option.isRecommended) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = strings.dlRecommendedBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val sizePart = option.fileSizeBytes?.takeIf { it > 0L }?.let { " • ${MediaSaver.formatBytes(it)}" }.orEmpty()
                Text(
                    text = "${option.detail}$sizePart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (option.isRecommended) {
                Button(
                    onClick = onClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.dlDownloadButton)
                }
            } else {
                FilledTonalButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.dlDownloadButton)
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskCard(
    task: DownloadTaskItem,
    onOpenClick: () -> Unit,
    onShareClick: () -> Unit,
    onConvertToMp3Click: () -> Unit,
    onCancelClick: () -> Unit,
    onRetryClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val animatedProgress by animateFloatAsState(
        targetValue = task.progress.coerceIn(0f, 1f),
        label = "dl_task_progress"
    )
    val isActive = task.status == DownloadStatus.QUEUED ||
        task.status == DownloadStatus.DOWNLOADING ||
        task.status == DownloadStatus.PROCESSING ||
        task.status == DownloadStatus.SAVING

    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val icon = when (task.kind) {
                    MediaKind.VIDEO -> AppIcons.Movie
                    MediaKind.IMAGE -> AppIcons.Image
                    MediaKind.AUDIO -> AppIcons.MusicNote
                }
                NetworkThumbnailImage(
                    url = task.thumbnailUrl,
                    contentDescription = task.title,
                    fallbackIcon = icon,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${task.platformName} • ${task.qualityLabel} • ${task.extension.uppercase()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                DownloadStatusPill(status = task.status)

                if (isActive) {
                    IconButton(
                        onClick = onCancelClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = strings.dlCancelAnalysis,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onRemoveClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = strings.removeQueueItem,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (isActive) {
                Spacer(modifier = Modifier.height(10.dp))
                if (task.status == DownloadStatus.PROCESSING && task.progress <= 0.25f) {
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
                    val step = when (task.status) {
                        DownloadStatus.PROCESSING -> strings.dlStepProcessing
                        DownloadStatus.SAVING -> strings.dlStepSaving
                        else -> strings.dlStepDownloading
                    }
                    Text(
                        text = step,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
                    val right = if (!task.progressDetail.isNullOrBlank()) "$pct% • ${task.progressDetail}" else "$pct%"
                    Text(
                        text = right,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (task.status == DownloadStatus.COMPLETED) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.savedLabel(
                        task.outputPathLabel ?: task.title,
                        MediaSaver.formatBytes(task.outputSizeBytes)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = onOpenClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (task.kind == MediaKind.IMAGE) AppIcons.Image else AppIcons.Play,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = when (task.kind) {
                                MediaKind.VIDEO -> strings.dlOpenVideo
                                MediaKind.IMAGE -> strings.dlOpenImage
                                MediaKind.AUDIO -> strings.dlOpenAudio
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = onShareClick,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(strings.share)
                    }
                    if (task.kind == MediaKind.VIDEO && task.outputUri != null) {
                        OutlinedButton(
                            onClick = onConvertToMp3Click,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.MusicNote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.dlConvertToMp3)
                        }
                    }
                }
            }

            if (task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED) {
                task.errorMessage?.let { msg ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onRetryClick,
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
    }
}

@Composable
private fun DownloadStatusPill(status: DownloadStatus) {
    val strings = LocalAppStrings.current
    val (bg, fg) = when (status) {
        DownloadStatus.QUEUED -> Pair(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        DownloadStatus.DOWNLOADING,
        DownloadStatus.PROCESSING,
        DownloadStatus.SAVING -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        DownloadStatus.COMPLETED -> Pair(
            Color(0xFF1B5E20).copy(alpha = 0.16f),
            Color(0xFF2E7D32)
        )
        DownloadStatus.FAILED -> Pair(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer
        )
        DownloadStatus.CANCELLED -> Pair(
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
            text = strings.dlStatusLabel(status),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
