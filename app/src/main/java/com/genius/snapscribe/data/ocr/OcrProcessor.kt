package com.genius.snapscribe.data.ocr

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import com.genius.snapscribe.domain.model.NormalizedRect
import com.genius.snapscribe.domain.model.OcrBlock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrResult(
    val lines: List<String>,
    val blocks: List<OcrBlock>,
)

class OcrProcessor(
    private val context: Context,
) {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun processUri(uri: Uri): OcrResult = withContext(Dispatchers.IO) {
        val (imgWidth, imgHeight) = readOrientedDimensions(uri)
        val inputImage = InputImage.fromFilePath(context, uri)
        val visionText = recognizer.awaitProcess(inputImage)

        val lines = visionText.textBlocks
            .flatMap { it.lines }
            .sortedBy { it.boundingBox?.top ?: Int.MAX_VALUE }
            .map { it.text.trim() }
            .filter { it.isNotEmpty() }

        val blocks = if (imgWidth > 0f && imgHeight > 0f) {
            visionText.textBlocks.mapNotNull { block ->
                val box = block.boundingBox ?: return@mapNotNull null
                val text = block.text.trim()
                if (text.isEmpty()) return@mapNotNull null
                OcrBlock(
                    text = text,
                    box = NormalizedRect(
                        left = (box.left / imgWidth).coerceIn(0f, 1f),
                        top = (box.top / imgHeight).coerceIn(0f, 1f),
                        right = (box.right / imgWidth).coerceIn(0f, 1f),
                        bottom = (box.bottom / imgHeight).coerceIn(0f, 1f),
                    ),
                )
            }
        } else {
            emptyList()
        }

        OcrResult(lines = lines, blocks = blocks)
    }

    private suspend fun com.google.mlkit.vision.text.TextRecognizer.awaitProcess(
        image: InputImage,
    ): Text = suspendCancellableCoroutine { cont ->
        process(image)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    private fun readOrientedDimensions(uri: Uri): Pair<Float, Float> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val rawWidth = options.outWidth.toFloat()
        val rawHeight = options.outHeight.toFloat()
        if (rawWidth <= 0f || rawHeight <= 0f) return 0f to 0f

        val orientation = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90,
            ExifInterface.ORIENTATION_ROTATE_270,
            ExifInterface.ORIENTATION_TRANSPOSE,
            ExifInterface.ORIENTATION_TRANSVERSE -> rawHeight to rawWidth

            else -> rawWidth to rawHeight
        }
    }
}
