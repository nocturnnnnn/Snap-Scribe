package com.genius.snapscribe.ui.screens.search

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.genius.snapscribe.R
import com.genius.snapscribe.domain.model.Snap
import com.genius.snapscribe.domain.model.SnapSource
import java.time.LocalDate
import java.time.ZoneId

internal data class Filters(
    val merchant: String = "", val from: String = "", val until: String = "",
    val minimum: String = "", val maximum: String = "",
    val source: SnapSource? = null, val favorite: Boolean = false,
) {
    private val start = runCatching { LocalDate.parse(from) }.getOrNull()
    private val end = runCatching { LocalDate.parse(until) }.getOrNull()
    val valid = (from.isBlank() || start != null) && (until.isBlank() || end != null) &&
        (start == null || end == null || start <= end) &&
        (minimum.toLongOrNull() ?: 0) <= (maximum.toLongOrNull() ?: Long.MAX_VALUE)

    fun accepts(s: Snap): Boolean {
        val date = s.capturedAt.atZone(ZoneId.systemDefault()).toLocalDate()
        return (!favorite || s.favorite) && (source == null || source == s.source) &&
            (start == null || date >= start) && (end == null || date <= end) &&
            (minimum.isEmpty() || (s.amountRupiah ?: return false) >= minimum.toLong()) &&
            (maximum.isEmpty() || (s.amountRupiah ?: return false) <= maximum.toLong()) &&
            (s.merchantOrTag.contains(merchant, true) || s.tags.contains(merchant, true))
    }
}

@Composable
internal fun FilterMenu(current: Filters, apply: (Filters) -> Unit, bulk: (Boolean) -> Unit) {
    var draft by remember { mutableStateOf<Filters?>(null) }
    OutlinedButton(onClick = { draft = current }) {
        Text(stringResource(R.string.filter_scan) + if (current == Filters()) "" else " •")
    }
    val f = draft ?: return
    AlertDialog(onDismissRequest = { draft = null }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(f.merchant, { draft = f.copy(merchant = it) },
                label = { Text(stringResource(R.string.merchant) + " / " + stringResource(R.string.tags)) })
            OutlinedTextField(f.from, { draft = f.copy(from = it) }, label = { Text(stringResource(R.string.since)) })
            OutlinedTextField(f.until, { draft = f.copy(until = it) }, label = { Text(stringResource(R.string.until_date)) })
            OutlinedTextField(f.minimum, { if (it.length <= 15 && it.all(Char::isDigit)) draft = f.copy(minimum = it) },
                label = { Text(stringResource(R.string.min_value)) })
            OutlinedTextField(f.maximum, { if (it.length <= 15 && it.all(Char::isDigit)) draft = f.copy(maximum = it) },
                label = { Text(stringResource(R.string.max_value)) })
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(f.favorite, { draft = f.copy(favorite = it) })
                Text(stringResource(R.string.favorite))
            }
            Text(stringResource(R.string.source_filter))
            SnapSource.entries.forEach { source ->
                FilterChip(selected = f.source == source, onClick = { draft = f.copy(source = source.takeIf { f.source != it }) },
                    label = { Text(stringResource(when (source) {
                        SnapSource.CAMERA -> R.string.album_camera_title
                        SnapSource.SCREENSHOTS -> R.string.album_screenshots_title
                        SnapSource.WHATSAPP -> R.string.album_whatsapp_title
                        SnapSource.SCANNED -> R.string.from_scan
                    })) })
            }
            if (current == f) {
                TextButton(onClick = { bulk(true); draft = null }) { Text(stringResource(R.string.bulk_star)) }
                TextButton(onClick = { bulk(false); draft = null }) { Text(stringResource(R.string.bulk_unstar)) }
            }
            if (!f.valid) Text(stringResource(R.string.format_date), color = MaterialTheme.colorScheme.error)
        }
    }, confirmButton = { Button(enabled = f.valid, onClick = { apply(f); draft = null }) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = { TextButton(onClick = { draft = Filters() }) { Text(stringResource(R.string.reset_image)) } })
}
