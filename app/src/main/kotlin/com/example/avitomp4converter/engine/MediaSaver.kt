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
import com.example.avitomp4converter.i18n.AppStrings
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

    fun toMp4FileName(sourceName: String): String {
        val base = sourceName
            .substringBeforeLast('.', missingDelimiterValue = sourceName)
            .trim()
            .ifEmpty { "converted_video" }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return "$base.mp4"
    }

    fun saveConvertedMp4(
        context: Context,
        tempMp4File: File,
        desiredFileName: String,
        destination: OutputDestination
    ): SavedMediaResult {
        val safeName = if (desiredFileName.lowercase(Locale.ROOT).endsWith(".mp4")) {
            desiredFileName
        } else {
            "$desiredFileName.mp4"
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreApi29(context, tempMp4File, safeName, destination)
        } else {
            saveLegacyApi24To28(context, tempMp4File, safeName, destination)
        }
    }

    private fun saveViaMediaStoreApi29(
        context: Context,
        tempMp4File: File,
        fileName: String,
        destination: OutputDestination
    ): SavedMediaResult {
        val resolver = context.contentResolver
        val relativePath = when (destination) {
            OutputDestination.MOVIES -> "${Environment.DIRECTORY_MOVIES}/AVI2MP4"
            OutputDestination.DOWNLOADS -> "${Environment.DIRECTORY_DOWNLOADS}/AVI2MP4"
        }
        val collectionUri: Uri = when (destination) {
            OutputDestination.MOVIES -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            OutputDestination.DOWNLOADS -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

        val uniqueName = "${fileName.removeSuffix(".mp4")}_${System.currentTimeMillis() % 100000}.mp4"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, uniqueName)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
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
        destination: OutputDestination
    ): SavedMediaResult {
        val rootDirType = when (destination) {
            OutputDestination.MOVIES -> Environment.DIRECTORY_MOVIES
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

        val baseName = fileName.removeSuffix(".mp4")
        var outFile = File(finalFolder, fileName)
        var suffix = 1
        while (outFile.exists()) {
            outFile = File(finalFolder, "${baseName}_$suffix.mp4")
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
            arrayOf("video/mp4"),
            null
        )

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )

        return SavedMediaResult(
            uri = contentUri,
            pathLabel = "${destination.folderDisplay}/${outFile.name}",
            sizeBytes = outFile.length()
        )
    }

    fun playVideo(context: Context, uri: Uri) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, strings.noVideoPlayerToast, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareVideo(context: Context, uri: Uri, title: String) {
        val strings = AppStrings.forLanguage(AppPreferences.load(context).language)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, strings.shareChooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(chooser)
        }.onFailure {
            Toast.makeText(context, strings.shareErrorToast, Toast.LENGTH_SHORT).show()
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
