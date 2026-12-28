package com.genius.snapscribe.ui.screens.folders

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.genius.snapscribe.R
import com.genius.snapscribe.domain.model.Snap
import kotlinx.coroutines.*
import java.io.OutputStream

internal fun csvCell(value: String): String {
    val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

internal fun writeCsv(out: OutputStream, scans: List<Snap>) {
    val writer = out.bufferedWriter()
    writer.write("\uFEFFDate,Category,Title,Merchant,IDR,Summary,OCR\r\n")
    for (scan in scans) {
        writer.write(listOf(scan.capturedAt.toString(), scan.category.name, scan.title, scan.merchantOrTag,
            scan.amountRupiah?.toString().orEmpty(), scan.summary, scan.fullText.joinToString("\n"))
            .joinToString(",", transform = ::csvCell) + "\r\n")
    }
    writer.flush()
}

private fun writePdf(out: OutputStream, scans: List<Snap>) {
    val doc = PdfDocument()
    try {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f }
        var number = 0
        fun page() = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
        var current = page()
        var y = 40f
        for (scan in scans) {
            val lines = listOf(scan.title, scan.capturedAt.toString() +
                (scan.amountRupiah?.let { "    IDR $it" } ?: "")) + scan.fullText
            for ((index, line) in lines.withIndex()) {
                paint.isFakeBoldText = index == 0
                var offset = 0
                while (offset < line.length) {
                    if (y > 800f) {
                        doc.finishPage(current)
                        current = page()
                        y = 40f
                    }
                    val count = paint.breakText(line, offset, line.length, true, 515f, null).coerceAtLeast(1)
                    current.canvas.drawText(line, offset, offset + count, 40f, y, paint)
                    offset += count
                    y += 16f
                }
            }
            y += 18f
        }
        doc.finishPage(current)
        doc.writeTo(out)
    } finally {
        doc.close()
    }
}

@Composable
internal fun rememberExport(scans: List<Snap>, category: String, message: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<List<Snap>>(emptyList()) }
    fun save(uri: Uri?, pdf: Boolean) {
        val report = pending
        pending = emptyList()
        if (uri == null) return
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    check(report.isNotEmpty())
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use {
                        if (pdf) writePdf(it, report) else writeCsv(it, report)
                    }
                }.isSuccess
            }
            message(resources.getString(if (ok) R.string.export_saved else R.string.export_failed))
        }
    }
    val pdf = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { save(it, true) }
    val csv = rememberLauncherForActivityResult(CreateDocument("text/csv")) { save(it, false) }
    if (show) AlertDialog(
        onDismissRequest = { show = false },
        title = { Text("$category · ${scans.size}") },
        text = { Text(stringResource(R.string.export_hint)) },
        confirmButton = {
            TextButton(onClick = { show = false; pending = scans; pdf.launch("SnapScribe-$category.pdf") }) { Text("PDF") }
            TextButton(onClick = { show = false; pending = scans; csv.launch("SnapScribe-$category.csv") }) { Text("CSV") }
        },
        dismissButton = { TextButton(onClick = { show = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
    return { show = true }
}
