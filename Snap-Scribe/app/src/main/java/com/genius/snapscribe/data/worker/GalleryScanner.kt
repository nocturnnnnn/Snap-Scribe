package com.genius.snapscribe.data.worker

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.genius.snapscribe.data.ocr.OcrProcessor
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.repository.RoomSnapRepository
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.SnapSource
import com.genius.snapscribe.util.hasMediaPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.Instant

class GalleryScanner(
    private val context: Context,
    private val repository: RoomSnapRepository,
    private val ocrProcessor: OcrProcessor,
    private val smartClassifier: SmartClassifier,
) {
    fun hasMediaPermission(): Boolean = hasMediaPermission(context)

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
            MediaStore.Images.Media.DATE_MODIFIED,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        var indexedCount = 0
        var attempted = 0
        val checkpoint = context.getSharedPreferences("gallery_v2", 0)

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

            while (attempted < maxBatchSize && cursor.moveToNext()) {
                ensureActive()
                val mediaId = cursor.getLong(idCol)
                val bucketName = cursor.getString(bucketCol).orEmpty()
                val source = mapBucketToSource(bucketName) ?: continue
                if (source !in enabledFolders) continue
                val modified = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED))
                val key = "$mediaId-$modified"
                if (checkpoint.getInt(key,0) >= 3 || repository.existsByMediaStoreId(mediaId)) continue
                attempted++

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

                val hash = runCatching {
                    context.contentResolver.openInputStream(contentUri)?.use {
                        com.genius.snapscribe.ui.screens.camera.fingerprint(it)
                    }
                }.getOrNull()
                if (hash != null && repository.duplicate(hash) != null) {
                    checkpoint.edit().putInt(key,3).apply()
                    continue
                }
                val ocrResult = runCatching {
                    ocrProcessor.processUri(contentUri)
                }.getOrNull()
                ensureActive()
                if (ocrResult == null || ocrResult.lines.isEmpty()) {
                    checkpoint.edit().putInt(key, if (ocrResult == null) checkpoint.getInt(key,0)+1 else 3).apply()
                    continue
                }

                val snap = smartClassifier.classify(
                    lines = ocrResult.lines,
                    blocks = ocrResult.blocks,
                    image = ImageSource.Uri(contentUri.toString()),
                    source = source,
                    capturedAt = capturedAt,
                    id = "ms-$mediaId",
                    fallbackTitle = displayName.substringBeforeLast('.').ifBlank { "Screenshot" },
                )
                repository.addSnapWithMediaStoreId(snap = snap.copy(digest = hash), mediaStoreId = mediaId)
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
