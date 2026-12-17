package com.example.avitomp4converter.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.example.avitomp4converter.data.AppPreferences
import com.example.avitomp4converter.i18n.AppLanguage
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.i18n.AppText
import com.example.avitomp4converter.model.ConversionItem
import com.example.avitomp4converter.model.ConversionMode
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.ItemStatus
import com.example.avitomp4converter.model.OutputDestination
import com.example.avitomp4converter.model.QualityPreset
import com.example.avitomp4converter.model.QueueState
import com.example.avitomp4converter.service.ConversionForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

object ConversionQueueManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val engine = SmartConversionEngine()

    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    @Volatile
    private var initialized: Boolean = false

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var cancelRequested: Boolean = false

    fun initialize(context: Context) {
        if (initialized) return
        val saved = AppPreferences.load(context)
        _state.update { current ->
            current.copy(
                language = saved.language,
                conversionType = saved.conversionType,
                mode = saved.mode,
                qualityPreset = saved.qualityPreset,
                destination = saved.destination,
                autoUpdateEnabled = saved.autoUpdateEnabled
            )
        }
        initialized = true
    }

    private fun currentStrings(): AppText = AppStrings.forLanguage(_state.value.language)

    fun addUris(
        context: Context,
        uris: List<Uri>,
        type: ConversionType? = null,
        autoDetectFromShare: Boolean = false
    ) {
        if (uris.isEmpty()) return
        val appContext = context.applicationContext
        initialize(appContext)
        val fallbackType = type ?: _state.value.conversionType

        scope.launch {
            val existingKeys = _state.value.items
                .filter {
                    it.status == ItemStatus.QUEUED ||
                        it.status == ItemStatus.CONVERTING ||
                        it.status == ItemStatus.ANALYZING
                }
                .map { it.sourceUri to it.type }
                .toSet()

            val newItems = mutableListOf<ConversionItem>()
            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val meta = MediaSaver.querySourceMetadata(appContext, uri)
                val targetType = if (autoDetectFromShare && type == null) {
                    detectConversionTypeFromExtension(meta.displayName, fallbackType)
                } else {
                    fallbackType
                }
                if ((uri to targetType) in existingKeys) continue
                newItems += ConversionItem(
                    id = UUID.randomUUID().toString().take(10),
                    type = targetType,
                    sourceUri = uri,
                    displayName = meta.displayName,
                    outputFileName = MediaSaver.toOutputFileName(meta.displayName, targetType),
                    sourceSizeBytes = meta.sizeBytes
                )
            }

            if (newItems.isNotEmpty()) {
                val strings = currentStrings()
                val detectedType = newItems.first().type
                _state.update { current ->
                    current.copy(
                        conversionType = if (autoDetectFromShare) detectedType else current.conversionType,
                        items = current.items + newItems,
                        statusBanner = strings.bannerAddedFiles(newItems.size),
                        openConverterType = if (autoDetectFromShare) detectedType else current.openConverterType
                    )
                }
            }
        }
    }

    fun consumeOpenConverterType() {
        _state.update { it.copy(openConverterType = null) }
    }

    fun setLanguage(language: AppLanguage, context: Context? = null) {
        context?.let { AppPreferences.saveLanguage(it, language) }
        _state.update { it.copy(language = language, statusBanner = null) }
    }

    fun setConversionType(type: ConversionType, context: Context? = null) {
        context?.let { AppPreferences.saveConversionType(it, type) }
        _state.update { it.copy(conversionType = type) }
    }

    fun setMode(mode: ConversionMode, context: Context? = null) {
        context?.let { AppPreferences.saveMode(it, mode) }
        _state.update { it.copy(mode = mode) }
    }

    fun setQualityPreset(preset: QualityPreset, context: Context? = null) {
        context?.let { AppPreferences.saveQuality(it, preset) }
        _state.update { it.copy(qualityPreset = preset) }
    }

    fun setDestination(destination: OutputDestination, context: Context? = null) {
        context?.let { AppPreferences.saveDestination(it, destination) }
        _state.update { it.copy(destination = destination) }
    }

    fun setAutoUpdateEnabled(enabled: Boolean, context: Context? = null) {
        context?.let { AppPreferences.saveAutoUpdate(it, enabled) }
        _state.update { it.copy(autoUpdateEnabled = enabled) }
    }

    fun resetAdvancedDefaults(context: Context? = null) {
        context?.let {
            AppPreferences.saveMode(it, ConversionMode.SMART)
            AppPreferences.saveQuality(it, QualityPreset.BALANCED)
        }
        _state.update {
            it.copy(
                mode = ConversionMode.SMART,
                qualityPreset = QualityPreset.BALANCED
            )
        }
    }

    fun dismissBanner() {
        _state.update { it.copy(statusBanner = null) }
    }

    fun removeItem(id: String) {
        _state.update { current ->
            val target = current.items.firstOrNull { it.id == id } ?: return@update current
            if (target.status == ItemStatus.ANALYZING ||
                target.status == ItemStatus.CONVERTING ||
                target.status == ItemStatus.SAVING
            ) {
                return@update current
            }
            current.copy(items = current.items.filterNot { it.id == id })
        }
    }

    fun retryFailedOrCancelled(context: Context, id: String? = null) {
        _state.update { current ->
            val updated = current.items.map { item ->
                val shouldReset = if (id != null) {
                    item.id == id && (item.status == ItemStatus.FAILED || item.status == ItemStatus.CANCELLED)
                } else {
                    item.status == ItemStatus.FAILED || item.status == ItemStatus.CANCELLED
                }
                if (shouldReset) {
                    item.copy(
                        status = ItemStatus.QUEUED,
                        progress = 0f,
                        speedText = null,
                        errorMessage = null
                    )
                } else {
                    item
                }
            }
            current.copy(items = updated, statusBanner = null)
        }
        startQueue(context)
    }

    fun clearFinished() {
        _state.update { current ->
            current.copy(
                items = current.items.filter {
                    it.status == ItemStatus.QUEUED ||
                        it.status == ItemStatus.ANALYZING ||
                        it.status == ItemStatus.CONVERTING ||
                        it.status == ItemStatus.SAVING
                },
                statusBanner = null
            )
        }
    }

    fun startQueue(context: Context) {
        val appContext = context.applicationContext
        initialize(appContext)
        if (_state.value.isRunning) return
        if (_state.value.items.none { it.status == ItemStatus.QUEUED }) return

        cancelRequested = false
        _state.update { it.copy(isRunning = true, statusBanner = null) }

        val serviceIntent = Intent(appContext, ConversionForegroundService::class.java).apply {
            action = ConversionForegroundService.ACTION_START
        }
        runCatching {
            ContextCompat.startForegroundService(appContext, serviceIntent)
        }

        activeJob = scope.launch {
            try {
                processQueuedItems(appContext)
            } finally {
                val snap = _state.value
                val strings = AppStrings.forLanguage(snap.language)
                val doneCount = snap.items.count { it.status == ItemStatus.COMPLETED }
                val failCount = snap.items.count { it.status == ItemStatus.FAILED }
                val summary = when {
                    cancelRequested -> strings.bannerCancelled
                    failCount == 0 && doneCount > 0 ->
                        strings.bannerAllSaved(doneCount, snap.completedFoldersLabel)
                    doneCount > 0 && failCount > 0 ->
                        strings.bannerMixedResult(doneCount, failCount)
                    failCount > 0 ->
                        strings.bannerFailedCount(failCount)
                    else -> null
                }
                _state.update {
                    it.copy(
                        isRunning = false,
                        statusBanner = summary
                    )
                }
            }
        }
    }

    fun cancelQueue() {
        cancelRequested = true
        engine.cancelActiveSession()
        activeJob?.cancel()
        val strings = currentStrings()
        _state.update { current ->
            val updated = current.items.map { item ->
                when (item.status) {
                    ItemStatus.QUEUED,
                    ItemStatus.ANALYZING,
                    ItemStatus.CONVERTING,
                    ItemStatus.SAVING -> item.copy(
                        status = ItemStatus.CANCELLED,
                        speedText = null,
                        errorMessage = strings.bannerCancelled
                    )
                    else -> item
                }
            }
            current.copy(
                items = updated,
                isRunning = false,
                statusBanner = strings.bannerCancelled
            )
        }
    }

    private suspend fun processQueuedItems(appContext: Context) {
        while (!cancelRequested) {
            val nextItem = _state.value.items.firstOrNull { it.status == ItemStatus.QUEUED } ?: break
            val snap = _state.value
            val mode = snap.mode
            val preset = snap.qualityPreset
            val destination = snap.destination
            val strings = AppStrings.forLanguage(snap.language)

            var stagedInput: File? = null
            var stagedOutput: File? = null

            try {
                updateItem(nextItem.id) {
                    it.copy(
                        status = ItemStatus.ANALYZING,
                        progress = 0.02f,
                        errorMessage = null,
                        speedText = null
                    )
                }

                stagedInput = engine.stageInputToCache(
                    context = appContext,
                    sourceUri = nextItem.sourceUri,
                    itemId = nextItem.id,
                    isCancelled = { cancelRequested },
                    sourceExtension = MediaSaver.sourceExtension(nextItem.displayName)
                )

                val probe = engine.probeFile(stagedInput)
                val stagingDir = File(appContext.cacheDir, "avi_staging").apply { mkdirs() }
                stagedOutput = File(stagingDir, "out_${nextItem.id}.${nextItem.type.outputExtension}")

                updateItem(nextItem.id) {
                    it.copy(
                        status = ItemStatus.CONVERTING,
                        durationMs = probe.durationMs,
                        videoCodec = probe.videoCodec?.uppercase(),
                        audioCodec = probe.audioCodec?.uppercase() ?: if (!probe.hasAudio) "NONE" else null,
                        resolution = probe.resolution,
                        progress = 0.05f
                    )
                }

                val onStrategy: (String) -> Unit = { badge ->
                    updateItem(nextItem.id) { it.copy(strategyBadge = badge) }
                }
                val onProgressUpdate: (Float, String?) -> Unit = { progress, speed ->
                    updateItem(nextItem.id) {
                        it.copy(
                            progress = progress,
                            speedText = speed
                        )
                    }
                }

                when (nextItem.type) {
                    ConversionType.VIDEO_TO_MP4 -> engine.convertStagedAviToMp4(
                        stagedInput = stagedInput,
                        stagedOutput = stagedOutput,
                        probe = probe,
                        mode = mode,
                        preset = preset,
                        strings = strings,
                        onStrategyChosen = onStrategy,
                        onProgress = onProgressUpdate
                    )

                    ConversionType.VIDEO_TO_MP3 -> engine.convertStagedToMp3(
                        stagedInput = stagedInput,
                        stagedOutput = stagedOutput,
                        probe = probe,
                        preset = preset,
                        strings = strings,
                        onStrategyChosen = onStrategy,
                        onProgress = onProgressUpdate
                    )
                }

                if (cancelRequested) {
                    throw CancellationException("Cancelled before saving")
                }

                updateItem(nextItem.id) {
                    it.copy(status = ItemStatus.SAVING, progress = 0.98f, speedText = null)
                }

                val saved = MediaSaver.saveConvertedFile(
                    context = appContext,
                    tempFile = stagedOutput,
                    desiredFileName = nextItem.outputFileName,
                    destination = destination,
                    type = nextItem.type
                )

                updateItem(nextItem.id) {
                    it.copy(
                        status = ItemStatus.COMPLETED,
                        progress = 1f,
                        speedText = null,
                        outputUri = saved.uri,
                        outputPathLabel = saved.pathLabel,
                        outputSizeBytes = saved.sizeBytes
                    )
                }
            } catch (ce: CancellationException) {
                updateItem(nextItem.id) {
                    it.copy(
                        status = ItemStatus.CANCELLED,
                        speedText = null,
                        errorMessage = strings.bannerCancelled
                    )
                }
                throw ce
            } catch (e: Throwable) {
                updateItem(nextItem.id) {
                    it.copy(
                        status = ItemStatus.FAILED,
                        speedText = null,
                        errorMessage = e.message ?: "Conversion failed"
                    )
                }
            } finally {
                runCatching { stagedInput?.delete() }
                runCatching { stagedOutput?.delete() }
            }
        }
    }

    private fun detectConversionTypeFromExtension(
        displayName: String,
        fallback: ConversionType
    ): ConversionType {
        return when (MediaSaver.sourceExtension(displayName)) {
            "avi" -> ConversionType.VIDEO_TO_MP4
            "mp4", "m4v", "mkv", "mov", "webm" -> ConversionType.VIDEO_TO_MP3
            else -> fallback
        }
    }

    private fun updateItem(id: String, transform: (ConversionItem) -> ConversionItem) {
        _state.update { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id == id) transform(item) else item
                }
            )
        }
    }
}
