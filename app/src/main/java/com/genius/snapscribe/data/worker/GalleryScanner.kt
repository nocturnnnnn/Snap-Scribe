package com.genius.snapscribe.data.worker

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.genius.snapscribe.data.ocr.OcrProcessor
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.repository.RoomSnapRepository
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.SnapSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

class GalleryScanner(
    private val context: Context,
    private val repository: RoomSnapRepository,
    private val ocrProcessor: OcrProcessor,
    private val smartClassifier: SmartClassifier,
) {
    fun hasMediaPermission(): Boolean {
        val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanNewImages(
        enabledFolders: Set<SnapSource>,
        maxBatchSize: Int = 25,
    ): Int = withContext(Dispatchers.IO) {
        if (enabledFolders.isEmpty() || !hasMediaPermission()) {
            return@withContext 0
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DISPLAY_NAME,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        var indexedCount = 0

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)

            while (cursor.moveToNext() && indexedCount < maxBatchSize) {
                val mediaId = cursor.getLong(idCol)
                val bucketName = cursor.getString(bucketCol).orEmpty()
                val source = mapBucketToSource(bucketName) ?: continue
                if (source !in enabledFolders) continue
                if (repository.existsByMediaStoreId(mediaId)) continue

                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    mediaId,
                )
                val dateAddedSec = cursor.getLong(dateCol)
                val capturedAt = if (dateAddedSec > 0L) {
                    Instant.ofEpochSecond(dateAddedSec)
                } else {
                    Instant.now()
                }
                val displayName = cursor.getString(nameCol).orEmpty()

                val ocrResult = runCatching {
                    ocrProcessor.processUri(contentUri)
                }.getOrNull() ?: continue

                if (ocrResult.lines.isEmpty()) continue

                val snap = smartClassifier.classify(
                    lines = ocrResult.lines,
                    blocks = ocrResult.blocks,
                    image = ImageSource.Uri(contentUri.toString()),
                    source = source,
                    capturedAt = capturedAt,
                    id = "ms-$mediaId",
                    fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Screenshot" },
                )
                repository.addSnapWithMediaStoreId(snap = snap, mediaStoreId = mediaId)
                indexedCount++
            }
        }

        indexedCount
    }

    private fun mapBucketToSource(bucketName: String): SnapSource? {
        val lower = bucketName.lowercase()
        return when {
            lower.contains("screenshot") -> SnapSource.SCREENSHOTS
            lower.contains("whatsapp") -> SnapSource.WHATSAPP
            lower.contains("camera") || lower == "dcim" -> SnapSource.CAMERA
            else -> null
        }
    }
}
