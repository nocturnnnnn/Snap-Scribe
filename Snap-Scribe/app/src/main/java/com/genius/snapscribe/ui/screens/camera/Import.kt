package com.genius.snapscribe.ui.screens.camera

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.genius.snapscribe.R
import com.genius.snapscribe.SnapScribeApplication
import com.genius.snapscribe.data.local.db.toEntity
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.SnapSource
import kotlinx.coroutines.*
import java.io.File

internal fun fingerprint(input: java.io.InputStream): String {
    val hash = java.security.MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(65536)
    while (true) {
        val n = input.read(buffer)
        if (n == -1) break
        hash.update(buffer,0,n)
    }
    return android.util.Base64.encodeToString(hash.digest(), android.util.Base64.NO_WRAP)
}

private suspend fun importImage(context: Context, uri: Uri, edit: Adjustment?): Pair<String,Boolean> = withContext(Dispatchers.IO) {
    val app = (context.applicationContext as SnapScribeApplication).container
    val dao = app.database.snapDao()
    val file = File.createTempFile("image_", ".jpg", File(context.filesDir,"snaps").apply { mkdirs() })
    var saved = false
    try {
        if (edit == null) {
            checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                file.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    var bytes = 0L
                    while (true) {
                        ensureActive()
                        val n = input.read(buffer)
                        if (n == -1) break
                        bytes += n
                        require(bytes <= 64L*1024*1024)
                        out.write(buffer,0,n)
                    }
                }
            }
        } else edit.render(decodePhoto(context,uri,2600), file)
        val digest = file.inputStream().use(::fingerprint)
        dao.duplicate(digest)?.let { return@withContext it to false }
        val image = Uri.fromFile(file)
        val result = app.ocrProcessor.processUri(image)
        require(result.lines.isNotEmpty())
        val snap = app.smartClassifier.classify(result.lines,result.blocks,ImageSource.Uri(image.toString()),SnapSource.SCANNED)
        // Pre-0.9 rows have no digest. Match OCR first, then verify original bytes.
        for (old in dao.legacyCandidates(snap.toEntity().fullTextJson)) {
            val actual = runCatching {
                context.contentResolver.openInputStream(Uri.parse(old.imageUri))?.use(::fingerprint)
            }.getOrNull() ?: continue
            dao.recordDigest(old.id, actual)
            if (actual == digest) return@withContext old.id to false
        }
        ensureActive()
        withContext(NonCancellable) { saved = dao.insert(snap.copy(digest = digest).toEntity()) != -1L }
        (if (saved) snap.id else checkNotNull(dao.duplicate(digest))) to saved
    } finally {
        if (!saved) file.delete()
    }
}

@Composable
internal fun ImportDialog(images: List<Uri>, done: (String?) -> Unit) {
    val context = LocalContext.current
    var queue by remember(images) { mutableStateOf(images) }
    var editing by remember { mutableStateOf(false) }
    var adjustment by remember { mutableStateOf<Adjustment?>(null) }
    var running by remember { mutableStateOf(false) }
    var complete by remember { mutableStateOf(false) }
    var position by remember { mutableIntStateOf(0) }
    var saved by remember { mutableIntStateOf(0) }
    var duplicate by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(emptyList<Uri>()) }
    var preview by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var error by remember { mutableStateOf(false) }
    if (editing) {
        LaunchedEffect(queue) {
            preview = withContext(Dispatchers.IO) {
                runCatching { decodePhoto(context,queue.first(),960) }.getOrNull()
            }
            if (preview == null) { editing = false; error = true }
        }
        preview?.let { PhotoEditor(it,{ editing = false }) { adjustment = it; editing = false; running = true } }
            ?: LinearProgressIndicator()
        return
    }
    if (running) LaunchedEffect(queue) {
        val failures = mutableListOf<Uri>()
        for ((i,uri) in queue.withIndex()) {
            position = i+1
            try {
                val (id, inserted) = importImage(context,uri,adjustment)
                if (inserted) saved++ else duplicate++
                if (images.size == 1) { done(id); return@LaunchedEffect }
            } catch (cancel: CancellationException) { throw cancel }
            catch (_: Exception) { failures.add(uri) }
        }
        failed = failures
        complete = true
        running = false
    }
    AlertDialog(onDismissRequest = { done(null) }, text = {
        Column {
            when {
                running -> {
                    Text(stringResource(R.string.batch_progress,position,queue.size))
                    LinearProgressIndicator()
                }
                complete -> Text(stringResource(R.string.batch_done,saved,duplicate,failed.size))
                else -> Text(stringResource(R.string.batch_prompt,images.size))
            }
            if (error) Text(stringResource(R.string.no_image))
            if (!running && images.size == 1) OutlinedButton(onClick = { editing = true }) {
                Text(stringResource(R.string.adjust_image))
            }
        }
    }, confirmButton = {
        if (!running && (!complete || failed.isNotEmpty())) Button(onClick = {
            if (complete) queue = failed
            running = true
        }) { Text(stringResource(if (complete) R.string.retry_scan else R.string.scan_now)) }
    }, dismissButton = {
        TextButton(onClick = { done(null) }) { Text(stringResource(if (complete) android.R.string.ok else R.string.action_cancel)) }
    })
}
