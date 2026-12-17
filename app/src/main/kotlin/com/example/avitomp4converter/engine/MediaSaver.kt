package com.example.avitomp4converter.engine

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.avitomp4converter.data.AppPreferences
import com.example.avitomp4converter.downloader.MediaKind
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.model.ConversionType
import com.example.avitomp4converter.model.OutputDestination
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

data class SourceFileMetadata(
    val displayName: String,
    val sizeBytes: Long
)

data class SavedMediaResult(
    val uri: Uri,
    val pathLabel: String,
    val sizeBytes: Long
)

object MediaSaver {

    fun querySourceMetadata(context: Context, uri: Uri): SourceFileMetadata {
        var name: String? = null
        var size = 0L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val resolvedName = name?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "video_${System.currentTimeMillis()}.avi"

        return SourceFileMetadata(
            displayName = resolvedName,
            sizeBytes = size
        )
    }

    fun toMp4FileName(sourceName: String): String = toOutputFileName(sourceName, ConversionType.VIDEO_TO_MP4)

    fun toMp3FileName(sourceName: String): String = toOutputFileName(sourceName, ConversionType.VIDEO_TO_MP3)

    fun toOutputFileName(sourceName: String, type: ConversionType): String {
        val base = sourceName
            .substringBeforeLast('.', missingDelimiterValue = sourceName)
            .trim()
            .ifEmpty { if (type == ConversionType.VIDEO_TO_MP3) "converted_audio" else "converted_video" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return "$base.${type.outputExtension}"
    }

    fun sourceExtension(sourceName: String): String =
        sourceName.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)

    fun saveConvertedMp4(
        context: Context,
        tempMp4File: File,
        desiredFileName: String,
        destination: OutputDestination
    ): SavedMediaResult = saveConvertedFile(context, tempMp4File, desiredFileName, destination, ConversionType.VIDEO_TO_MP4)

    fun saveConvertedFile(
        context: Context,
        tempFile: File,
        desiredFileName: String,
        destination: OutputDestination,
        type: ConversionType
    ): SavedMediaResult {
        val ext = ".${type.outputExtension}"
        val safeName = if (desiredFileName.lowercase(Locale.ROOT).endsWith(ext)) {
            desiredFileName
        } else {
            "$desiredFileName$ext"
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreApi29(context, tempFile, safeName, destination, type)
        } else {
            saveLegacyApi24To28(context, tempFile, safeName, destination, type)
        }
    }

    fun saveDownloadedMedia(
        context: Context,
        tempFile: File,
        desiredFileName: String,
        mimeType: String,
        kind: MediaKind,
        destination: OutputDestination
    ): SavedMediaResult {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveDownloadedViaMediaStoreApi29(context, tempFile, desiredFileName, mimeType, kind, destination)
        } else {
            saveDownloadedLegacyApi24To28(context, tempFile, desiredFileName, mimeType, kind, destination)
        }
    }

    private fun saveDownloadedViaMediaStoreApi29(
        context: Context,
        tempFile: File,
        fileName: String,
        mimeType: String,
        kind: MediaKind,
        destination: OutputDestination
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val relativePath = when (destination) {
            OutputDestination.MOVIES -> when (kind) {
                MediaKind.VIDEO -> "${Environment.DIRECTORY_MOVIES}/AVI2MP4"
                MediaKind.IMAGE -> "${Environment.DIRECTORY_PICTURES}/AVI2MP4"
                MediaKind.AUDIO -> "${Environment.DIRECTORY_MUSIC}/AVI2MP4"
            }
            OutputDestination.DOWNLOADS -> "${Environment.DIRECTORY_DOWNLOADS}/AVI2MP4"
        }
        val collectionUri: Uri = when (destination) {
            OutputDestination.MOVIES -> when (kind) {
                MediaKind.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                MediaKind.IMAGE -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                MediaKind.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            OutputDestination.DOWNLOADS -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

        val dotIdx = fileName.lastIndexOf('.')
        val uniqueName = if (dotIdx > 0) {
            "${fileName.substring(0, dotIdx)}_${System.currentTimeMillis() % 100000}${fileName.substring(dotIdx)}"
        } else {
            "${fileName}_${System.currentTimeMillis() % 100000}"
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collectionUri, values)
            ?: throw IllegalStateException("Could not create output entry in $relativePath")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(tempFile).use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            } ?: throw IllegalStateException("Could not open output stream for $uniqueName")

            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)

            return SavedMediaResult(
                uri = itemUri,
                pathLabel = "$relativePath/$uniqueName",
                sizeBytes = tempFile.length()
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveDownloadedLegacyApi24To28(
        context: Context,
        tempFile: File,
        fileName: String,
        mimeType: String,
        kind: MediaKind,
        destination: OutputDestination
    ): SavedMediaResult {
        val rootDirType = when (destination) {
            OutputDestination.MOVIES -> when (kind) {
                MediaKind.VIDEO -> Environment.DIRECTORY_MOVIES
                MediaKind.IMAGE -> Environment.DIRECTORY_PICTURES
                MediaKind.AUDIO -> Environment.DIRECTORY_MUSIC
            }
            OutputDestination.DOWNLOADS -> Environment.DIRECTORY_DOWNLOADS
        }
        val publicBase = Environment.getExternalStoragePublicDirectory(rootDirType)
        val targetFolder = File(publicBase, "AVI2MP4")
        val finalFolder = if (targetFolder.exists() || targetFolder.mkdirs()) {
            targetFolder
        } else {
            File(context.getExternalFilesDir(rootDirType), "AVI2MP4").apply { mkdirs() }
        }

        val dotIdx = fileName.lastIndexOf('.')
        val base = if (dotIdx > 0) fileName.substring(0, dotIdx) else fileName
        val ext = if (dotIdx > 0) fileName.substring(dotIdx) else ""
        var outFile = File(finalFolder, fileName)
        var suffix = 1
        while (outFile.exists()) {
            outFile = File(finalFolder, "${base}_$suffix$ext")
            suffix++
        }

        FileInputStream(tempFile).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output, bufferSize = 256 * 1024)
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf(mimeType),
            null
        )

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        return SavedMediaResult(
            uri = contentUri,
            pathLabel = "$rootDirType/AVI2MP4/${outFile.name}",
            sizeBytes = outFile.length()
        )
    }

    private fun saveViaMediaStoreApi29(
        context: Context,
        tempMp4File: File,
        fileName: String,
        destination: OutputDestination,
        type: ConversionType
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val isAudio = type == ConversionType.VIDEO_TO_MP3
        val ext = ".${type.outputExtension}"
        val relativePath = when (destination) {
            OutputDestination.MOVIES ->
                if (isAudio) "${Environment.DIRECTORY_MUSIC}/AVI2MP4" else "${Environment.DIRECTORY_MOVIES}/AVI2MP4"
            OutputDestination.DOWNLOADS -> "${Environment.DIRECTORY_DOWNLOADS}/AVI2MP4"
        }
        val collectionUri: Uri = when (destination) {
            OutputDestination.MOVIES ->
                if (isAudio) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
            OutputDestination.DOWNLOADS -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

        val uniqueName = "${fileName.removeSuffix(ext)}_${System.currentTimeMillis() % 100000}$ext"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
            put(MediaStore.MediaColumns.MIME_TYPE, type.outputMimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val itemUri = resolver.insert(collectionUri, values)
            ?: throw IllegalStateException("Could not create output entry in $relativePath")

        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                FileInputStream(tempMp4File).use { input ->
                    input.copyTo(out, bufferSize = 256 * 1024)
                }
            } ?: throw IllegalStateException("Could not open output stream for $uniqueName")

            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, publishValues, null, null)

            return SavedMediaResult(
                uri = itemUri,
                pathLabel = "$relativePath/$uniqueName",
                sizeBytes = tempMp4File.length()
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun saveLegacyApi24To28(
        context: Context,
        tempMp4File: File,
        fileName: String,
        destination: OutputDestination,
        type: ConversionType
    ): SavedMediaResult {
        val isAudio = type == ConversionType.VIDEO_TO_MP3
        val ext = ".${type.outputExtension}"
        val rootDirType = when (destination) {
            OutputDestination.MOVIES -> if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            OutputDestination.DOWNLOADS -> Environment.DIRECTORY_DOWNLOADS
        }
        val publicBase = Environment.getExternalStoragePublicDirectory(rootDirType)
        val targetFolder = File(publicBase, "AVI2MP4")
        val finalFolder = if (targetFolder.exists() || targetFolder.mkdirs()) {
            targetFolder
        } else {
            // Fallback to app-specific external media folder if storage permission was denied on API 24-28
            File(context.getExternalFilesDir(rootDirType), "AVI2MP4").apply { mkdirs() }
        }

        val baseName = fileName.removeSuffix(ext)
        var outFile = File(finalFolder, fileName)
        var suffix = 1
        while (outFile.exists()) {
            outFile = File(finalFolder, "${baseName}_$suffix$ext")
            suffix++
        }

        FileInputStream(tempMp4File).use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output, bufferSize = 256 * 1024)
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(outFile.absolutePath),
            arrayOf(type.outputMimeType),
            null
        )

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        return SavedMediaResult(
            uri = contentUri,
            pathLabel = "${destination.folderFor(type)}/${outFile.name}",
            sizeBytes = outFile.length()
        )
    }

    fun playVideo(context: Context, uri: Uri) = playMedia(context, uri, ConversionType.VIDEO_TO_MP4)

    fun playMedia(context: Context, uri: Uri, type: ConversionType) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, type.outputMimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val msg = if (type == ConversionType.VIDEO_TO_MP3) strings.noAudioPlayerToast else strings.noVideoPlayerToast
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareVideo(context: Context, uri: Uri, title: String) =
        shareMedia(context, uri, title, ConversionType.VIDEO_TO_MP4)

    fun shareMedia(context: Context, uri: Uri, title: String, type: ConversionType) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            this.type = type.outputMimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = if (type == ConversionType.VIDEO_TO_MP3) strings.shareMp3ChooserTitle else strings.shareChooserTitle
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, strings.shareErrorToast, Toast.LENGTH_SHORT).show()
        }
    }

    fun openDownloadedMedia(context: Context, uri: Uri, mimeType: String, kind: MediaKind) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val msg = when (kind) {
                MediaKind.VIDEO -> strings.noVideoPlayerToast
                MediaKind.AUDIO -> strings.noAudioPlayerToast
                MediaKind.IMAGE -> strings.dlNoImageViewerToast
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareDownloadedMedia(context: Context, uri: Uri, title: String, mimeType: String, kind: MediaKind) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            this.type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = when (kind) {
            MediaKind.VIDEO -> strings.shareChooserTitle
            MediaKind.AUDIO -> strings.shareMp3ChooserTitle
            MediaKind.IMAGE -> strings.dlShareImageChooserTitle
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, strings.shareErrorToast, Toast.LENGTH_SHORT).show()
        }
    }

    fun openWhatsApp(context: Context): Boolean {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val pm = context.packageManager
        val launchIntent = pm.getLaunchIntentForPackage("com.whatsapp")
            ?: pm.getLaunchIntentForPackage("com.whatsapp.w4b")
        if (launchIntent == null) {
            Toast.makeText(context, strings.stickerWhatsAppNotInstalledToast, Toast.LENGTH_SHORT).show()
            return false
        }
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrElse {
            Toast.makeText(context, strings.stickerWhatsAppNotInstalledToast, Toast.LENGTH_SHORT).show()
            false
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "—"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
