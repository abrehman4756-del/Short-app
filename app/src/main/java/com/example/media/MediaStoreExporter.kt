package com.example.media

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.model.ExportFps
import com.example.model.ExportResolution
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class DeviceExportCapabilities(
    val supports2K: Boolean,
    val supports4K: Boolean,
    val supports60Fps: Boolean
)

data class SavedMediaResult(
    val contentUri: Uri,
    val displayPath: String,
    val fileName: String,
    val fileSizeBytes: Long
)

object MediaStoreExporter {

    fun queryDeviceCapabilities(): DeviceExportCapabilities {
        var maxArea = 1920 * 1080
        var maxFps = 30
        runCatching {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            for (info in codecs) {
                if (!info.isEncoder) continue
                for (type in info.supportedTypes) {
                    if (type.equals("video/avc", ignoreCase = true) ||
                        type.equals("video/hevc", ignoreCase = true)
                    ) {
                        val caps = info.getCapabilitiesForType(type).videoCapabilities ?: continue
                        val w = caps.supportedWidths.upper
                        val h = caps.supportedHeights.upper
                        maxArea = maxOf(maxArea, w * h)
                        if (caps.isSizeSupported(1920, 1080)) {
                            val fpsRange = caps.getSupportedFrameRatesFor(1920, 1080)
                            maxFps = maxOf(maxFps, fpsRange.upper.toInt())
                        }
                    }
                }
            }
        }
        return DeviceExportCapabilities(
            supports2K = maxArea >= 2560 * 1440,
            supports4K = maxArea >= 3840 * 2160,
            supports60Fps = maxFps >= 60
        )
    }

    fun isResolutionSupported(res: ExportResolution, caps: DeviceExportCapabilities): Boolean = when (res) {
        ExportResolution.P480, ExportResolution.P720, ExportResolution.P1080 -> true
        ExportResolution.QHD_2K -> caps.supports2K
        ExportResolution.UHD_4K -> caps.supports4K
    }

    fun isFpsSupported(fps: ExportFps, caps: DeviceExportCapabilities): Boolean = when (fps) {
        ExportFps.FPS_24, ExportFps.FPS_30 -> true
        ExportFps.FPS_60 -> caps.supports60Fps
    }

    suspend fun saveVideoToGallery(
        context: Context,
        sourceFile: File,
        fileName: String
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        require(sourceFile.exists() && sourceFile.length() > 0L) {
            "Exported video file is empty or missing."
        }
        val sizeBytes = sourceFile.length()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ShortApp")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore failed to allocate video entry.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream.")
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                SavedMediaResult(
                    contentUri = uri,
                    displayPath = "Movies/ShortApp/$fileName",
                    fileName = fileName,
                    fileSizeBytes = sizeBytes
                )
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "ShortApp").apply { mkdirs() }
            val destFile = File(outDir, fileName)
            sourceFile.copyTo(destFile, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf("video/mp4"), null)
            val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
            SavedMediaResult(
                contentUri = providerUri,
                displayPath = destFile.absolutePath,
                fileName = fileName,
                fileSizeBytes = destFile.length()
            )
        }
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        asPng: Boolean = false
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val mime = if (asPng) "image/png" else "image/jpeg"
        val format = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (asPng) 100 else 95

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ShortApp")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("MediaStore failed to allocate image entry.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(format, quality, out)) {
                        throw IllegalStateException("Bitmap compression failed.")
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream.")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)

                val size = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
                SavedMediaResult(
                    contentUri = uri,
                    displayPath = "Pictures/ShortApp/$fileName",
                    fileName = fileName,
                    fileSizeBytes = size.coerceAtLeast(1024L)
                )
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            val outDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "ShortApp").apply { mkdirs() }
            val destFile = File(outDir, fileName)
            FileOutputStream(destFile).use { out ->
                bitmap.compress(format, quality, out)
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mime), null)
            val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
            SavedMediaResult(
                contentUri = providerUri,
                displayPath = destFile.absolutePath,
                fileName = fileName,
                fileSizeBytes = destFile.length()
            )
        }
    }

    fun launchShareIntent(context: Context, uri: Uri, mimeType: String, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
