package com.genius.snapscribe.ui.screens.camera

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.genius.snapscribe.R
import java.io.File
import kotlin.math.*

internal fun decodePhoto(context: Context, uri: Uri, limit: Int): Bitmap {
    require(uri.scheme in listOf("file", "content"))
    val resolver = context.contentResolver
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val sz = info.size
            val scale = min(1.0, limit.toDouble() / max(sz.width, sz.height))
            decoder.setTargetSize(max(1,(sz.width*scale).roundToInt()), max(1,(sz.height*scale).roundToInt()))
        }
    }
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
    while (max(opts.outHeight,opts.outWidth) / opts.inSampleSize > limit) opts.inSampleSize *= 2
    opts.inJustDecodeBounds = false
    val bitmap = checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) })
    val angle = runCatching { resolver.openInputStream(uri)?.use { when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1)) { 6 -> 90; 3 -> 180; 8 -> 270; else -> 0 } } }.getOrNull() ?: 0
    return Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height, Matrix().apply { postRotate(angle.toFloat()) },true)
}

internal data class Adjustment(val points: List<Offset> = emptyList(), val turn: Int = 0, val contrast: Boolean = false) {
    val valid: Boolean get() = points.isEmpty() || (points.size == 4 && points.indices.all { i ->
        val first = points[(i+1)%4] - points[i]
        val second = points[(i+2)%4] - points[(i+1)%4]
        first.x * second.y - first.y * second.x > .001f
    })

    fun render(bitmap: Bitmap, output: File) {
        require(valid)
        val rotated = Bitmap.createBitmap(bitmap,0,0,bitmap.width,bitmap.height,
            Matrix().apply { setRotate(turn * 90f) },true)
        val corners = points.ifEmpty { listOf(Offset.Zero,Offset(1f,0f),Offset(1f,1f),Offset(0f,1f)) }
            .map { Offset(it.x * rotated.width, it.y * rotated.height) }
        fun side(i: Int) = (corners[i] - corners[(i+1)%4]).getDistance()
        val width = max(side(0),side(2))
        val height = max(side(1),side(3))
        val scale = (2000f / max(width,height)).coerceIn(.5f,2f)
        val w = (width*scale).roundToInt()
        val h = (height*scale).roundToInt()
        val matrix = Matrix()
        check(matrix.setPolyToPoly(corners.flatMap { listOf(it.x,it.y) }.toFloatArray(),0,
            floatArrayOf(0f,0f,w.toFloat(),0f,w.toFloat(),h.toFloat(),0f,h.toFloat()),0,4))
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (contrast) paint.colorFilter = ColorMatrixColorFilter(floatArrayOf(
            1.4f,0f,0f,0f,-51f, 0f,1.4f,0f,0f,-51f, 0f,0f,1.4f,0f,-51f, 0f,0f,0f,1f,0f))
        val out = Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(out).drawBitmap(rotated,matrix,paint)
        output.outputStream().use { check(out.compress(Bitmap.CompressFormat.JPEG,96,it)) }
    }
}

@Composable
internal fun PhotoEditor(photo: Bitmap, cancel: () -> Unit, apply: (Adjustment) -> Unit) {
    var edit by remember { mutableStateOf(Adjustment()) }
    val rotated = remember(edit.turn) { Bitmap.createBitmap(photo,0,0,photo.width,photo.height,
        Matrix().apply { setRotate(edit.turn * 90f) },true) }
    AlertDialog(onDismissRequest = cancel, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(stringResource(R.string.adjust_hint))
            Box(Modifier.fillMaxWidth().aspectRatio(rotated.width.toFloat()/rotated.height)
                .pointerInput(rotated) {
                    detectTapGestures { p ->
                        if (edit.points.size < 4) edit = edit.copy(points = edit.points + Offset(p.x/size.width,p.y/size.height))
                    }
                }) {
                Image(rotated.asImageBitmap(), stringResource(R.string.adjust_image), Modifier.fillMaxSize())
                Canvas(Modifier.matchParentSize()) {
                    val points = edit.points.map { Offset(it.x*size.width,it.y*size.height) }
                    points.forEachIndexed { i, p ->
                        val color = androidx.compose.ui.graphics.Color(0xfffd5722)
                        drawCircle(color,8.dp.toPx(),p)
                        if (i>0 || points.size==4) drawLine(color,points[(i+3)%4],p,3.dp.toPx())
                    }
                }
            }
            Row {
                TextButton(onClick = { edit = edit.copy(turn=(edit.turn+1)%4,points=emptyList()) }) { Text(stringResource(R.string.rotate_image)) }
                TextButton(onClick = { edit = Adjustment() }) { Text(stringResource(R.string.reset_image)) }
            }
            FilterChip(edit.contrast,{ edit = edit.copy(contrast=!edit.contrast) },{ Text(stringResource(R.string.contrast)) })
        }
    },confirmButton = { Button(enabled=edit.valid,onClick={ apply(edit) }) { Text(stringResource(R.string.scan_now)) } },
        dismissButton = { TextButton(onClick=cancel) { Text(stringResource(R.string.action_cancel)) } })
}
