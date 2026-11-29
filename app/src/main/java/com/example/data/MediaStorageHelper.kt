package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

data class UriFileInfo(
    val displayName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val extension: String
)

sealed interface SaveResult {
    data class SavedToGallery(val uri: Uri) : SaveResult
    data class NeedsSafCreateDocument(val file: File, val mimeType: String, val suggestedName: String) : SaveResult
    data class Error(val message: String) : SaveResult
}

object MediaStorageHelper {

    fun queryFileInfo(context: Context, uri: Uri): UriFileInfo {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri).orEmpty()
        var displayName = "media_${System.currentTimeMillis()}"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

        if (sizeBytes <= 0L) {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0) sizeBytes = afd.length
                }
            }
        }

        val extFromName = displayName.substringAfterLast('.', "").uppercase(Locale.US)
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.uppercase(Locale.US)
        val ext = extFromName.ifBlank { extFromMime ?: "MEDIA" }

        return UriFileInfo(
            displayName = displayName,
            sizeBytes = sizeBytes,
            mimeType = mimeType,
            extension = ext
        )
    }

    suspend fun saveImageToGallery(
        context: Context,
        sourceFile: File,
        displayName: String
    ): SaveResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext SaveResult.NeedsSafCreateDocument(
                file = sourceFile,
                mimeType = "image/jpeg",
                suggestedName = displayName
            )
        }

        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/WA Story HD"
                )
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: error("Gagal membuat entri MediaStore")

            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Gagal membuka stream penyimpanan")

            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            SaveResult.SavedToGallery(itemUri)
        }.getOrElse { err ->
            SaveResult.Error(err.localizedMessage ?: "Gagal menyimpan foto")
        }
    }

    suspend fun saveVideoToGallery(
        context: Context,
        sourceFile: File,
        displayName: String
    ): SaveResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext SaveResult.NeedsSafCreateDocument(
                file = sourceFile,
                mimeType = "video/mp4",
                suggestedName = displayName
            )
        }

        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/WA Story HD"
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val itemUri = resolver.insert(collection, values)
                ?: error("Gagal membuat entri MediaStore")

            resolver.openOutputStream(itemUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Gagal membuka stream penyimpanan")

            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(itemUri, values, null, null)
            SaveResult.SavedToGallery(itemUri)
        }.getOrElse { err ->
            SaveResult.Error(err.localizedMessage ?: "Gagal menyimpan video")
        }
    }

    suspend fun copyFileToSafUri(
        context: Context,
        sourceFile: File,
        destUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            } ?: error("Tidak dapat menulis ke tujuan")
            Unit
        }
    }

    fun shareMediaFile(context: Context, file: File, mimeType: String) {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, file)
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

        // Prefer direct WhatsApp or WhatsApp Business if installed, fallback to chooser
        val waPackage = listOf("com.whatsapp", "com.whatsapp.w4b").firstOrNull { pkg ->
            isPackageInstalled(context, pkg)
        }

        if (waPackage != null) {
            val directIntent = Intent(baseIntent).apply {
                setPackage(waPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolved = context.packageManager.resolveActivity(directIntent, PackageManager.MATCH_DEFAULT_ONLY)
            if (resolved != null) {
                context.startActivity(directIntent)
                return
            }
        }

        val chooser = Intent.createChooser(baseIntent, "Bagikan Media HD ke WhatsApp")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val unit = 1024.0
        val exp = (ln(bytes.toDouble()) / ln(unit)).toInt().coerceIn(0, 3)
        val pre = arrayOf("B", "KB", "MB", "GB")[exp]
        val value = bytes / unit.pow(exp.toDouble())
        return if (exp == 0) {
            "$bytes B"
        } else {
            String.format(Locale.US, "%.2f %s", value, pre)
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val minutes = totalSec / 60L
        val seconds = totalSec % 60L
        return if (minutes > 0L) {
            "${minutes}m ${seconds}d"
        } else {
            "${seconds} detik"
        }
    }
}
