package com.genius.snapscribe.ui.screens.detail

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.genius.snapscribe.R
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.ocr.reviewedTitle
import com.genius.snapscribe.domain.model.*
import com.genius.snapscribe.util.formatRupiah
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun RevealGate(snap: Snap, back: () -> Unit): Boolean {
    var revealed by remember(snap.id) { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { revealed = false }
    if (revealed || !snap.isPrivate()) return true
    AlertDialog(onDismissRequest = back, title = { Text(stringResource(R.string.reveal)) },
        confirmButton = { Button(onClick = { revealed = true }) { Text(stringResource(R.string.reveal)) } },
        dismissButton = { TextButton(onClick = back) { Text(stringResource(R.string.action_back)) } })
    return false
}

@Composable
internal fun ReviewBar(snap: Snap, save: (Snap) -> Unit, favorite: () -> Unit) {
    val context = LocalContext.current
    var edit by remember { mutableStateOf(false) }
    var missing by remember(snap.image) { mutableStateOf(false) }
    val image = snap.image as? ImageSource.Uri
    var revision by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    LaunchedEffect(image, revision) {
        if (image != null) missing = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openInputStream(Uri.parse(image.uriString))?.use { it.read() } == null }.getOrDefault(true)
        }
    }
    val picker = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            save(snap.copy(image = ImageSource.Uri(uri.toString()), blocks = emptyList(), digest = null, verified = false))
        }.onFailure { android.widget.Toast.makeText(context, R.string.no_image, android.widget.Toast.LENGTH_LONG).show() }
    }
    if (missing) {
        Text(stringResource(R.string.no_image))
        OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }) { Text(stringResource(R.string.relink)) }
    }
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        OutlinedButton(onClick = { edit = true }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.review)) }
        Checkbox(checked = snap.favorite, onCheckedChange = { favorite() })
        Text(stringResource(R.string.favorite))
    }
    if (snap.tags.isNotBlank()) Text(snap.tags)
    if (!edit) return
    var title by remember { mutableStateOf(snap.title) }
    var text by remember { mutableStateOf(snap.fullText.joinToString("\n")) }
    var shop by remember { mutableStateOf(snap.merchantOrTag) }
    var amount by remember { mutableStateOf(snap.amountRupiah?.toString().orEmpty()) }
    var tags by remember { mutableStateOf(snap.tags) }
    AlertDialog(onDismissRequest = { edit = false },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.review_hint))
                OutlinedTextField(title, { title = it }, label = { Text(stringResource(R.string.title_scan)) })
                OutlinedTextField(text, { text = it }, minLines = 3, maxLines = 8,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = com.genius.snapscribe.ui.theme.CodeFamily),
                    label = { Text(stringResource(R.string.detail_all_extracted)) })
                OutlinedTextField(shop, { shop = it }, label = { Text(stringResource(R.string.merchant)) })
                if (snap.category == SnapCategory.RECEIPTS) OutlinedTextField(amount,
                    { if (it.all(Char::isDigit) && it.length <= 15) amount = it }, label = { Text(stringResource(R.string.amount)) })
                OutlinedTextField(tags, { tags = it }, label = { Text(stringResource(R.string.tags)) })
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && text.isNotBlank(), onClick = {
                val lines = text.lines()
                val parsed = SmartClassifier().classify(lines, emptyList(), snap.image, snap.source)
                val total = amount.toLongOrNull()?.takeIf { snap.category == SnapCategory.RECEIPTS }
                val entities = parsed.entities.filterNot { it.type == EntityType.AMOUNT }
                val money = total?.let { DetectedEntity(EntityType.AMOUNT, formatRupiah(it)) }
                save(snap.copy(title = snap.reviewedTitle(title, lines, total), fullText = lines, summary = parsed.summary, tags = tags.trim(),
                    merchantOrTag = shop.trim(), amountRupiah = total, entities = listOfNotNull(money) + entities,
                    verified = true, blocks = if (lines == snap.fullText) snap.blocks else emptyList()))
                edit = false
            }) { Text(stringResource(R.string.confirm_scan)) }
        }, dismissButton = { TextButton(onClick = { edit = false }) { Text(stringResource(R.string.action_cancel)) } })
}
