package com.genius.snapscribe.ui.screens.folders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.genius.snapscribe.R
import com.genius.snapscribe.domain.model.Snap
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
internal data class CollectionEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val note: String = "",
    val members: Set<String> = emptySet(),
)

internal class CollectionActions(
    val create: () -> Unit,
    val rows: (LazyListScope, String) -> Unit,
)

@Composable
internal fun rememberCollections(scans: List<Snap>, open: (String) -> Unit): CollectionActions {
    val prefs = LocalContext.current.getSharedPreferences("collections", 0)
    var entries by remember { mutableStateOf(prefs.all.values.filterIsInstance<String>()
        .mapNotNull { runCatching { Json.decodeFromString<CollectionEntry>(it) }.getOrNull() }
        .sortedBy { it.name }) }
    var editing by remember { mutableStateOf<CollectionEntry?>(null) }
    var deleting by remember { mutableStateOf(false) }
    editing?.let { entry ->
        val existing = entries.any { it.id == entry.id }
        val valid = entry.name.isNotBlank() && entries.none {
            it.id != entry.id && it.name.equals(entry.name.trim(), ignoreCase = true)
        }
        if (deleting) {
            AlertDialog(
                onDismissRequest = { deleting = false },
                title = { Text(stringResource(R.string.action_delete) + " “" + entry.name + "”?") },
                confirmButton = { TextButton(onClick = {
                    prefs.edit().remove(entry.id).apply()
                    entries = entries.filterNot { it.id == entry.id }
                    editing = null
                    deleting = false
                }) { Text(stringResource(R.string.action_delete)) } },
                dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.action_cancel)) } },
            )
        } else AlertDialog(
            onDismissRequest = { editing = null },
            text = {
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    item {
                        OutlinedTextField(entry.name, { editing = entry.copy(name = it) },
                            singleLine = true, isError = entry.name.isNotBlank() && !valid,
                            label = { Text(stringResource(R.string.collection_name)) })
                        OutlinedTextField(entry.note, { editing = entry.copy(note = it) },
                            label = { Text(stringResource(R.string.collection_note)) })
                        if (existing) TextButton(onClick = { deleting = true }) {
                            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                        }
                    }
                    items(scans, key = { it.id }) { scan ->
                        val checked = scan.id in entry.members
                        ListItem(
                            headlineContent = { Text(scan.title) },
                            leadingContent = { Checkbox(checked, {
                                editing = entry.copy(members = if (it) entry.members + scan.id else entry.members - scan.id)
                            }) },
                            modifier = Modifier.clickable { open(scan.id) },
                        )
                    }
                }
            },
            confirmButton = { TextButton(enabled = valid, onClick = {
                val saved = entry.copy(name = entry.name.trim())
                prefs.edit().putString(saved.id, Json.encodeToString(saved)).apply()
                entries = (entries.filterNot { it.id == saved.id } + saved).sortedBy { it.name }
                editing = null
            }) { Text(stringResource(android.R.string.ok)) } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    return CollectionActions({ editing = CollectionEntry() }) { scope, query ->
        if (entries.isEmpty()) scope.item { Text(stringResource(R.string.collection_empty)) }
        scope.items(entries.filter { it.name.contains(query.trim(), true) || it.note.contains(query.trim(), true) },
            key = { "collection-" + it.id }) { entry ->
            val members = scans.filter { it.id in entry.members }
            Card(Modifier.fillMaxWidth()) {
                ListItem(headlineContent = { Text(entry.name) },
                    supportingContent = { Text(entry.note.ifBlank { members.joinToString { it.title } }, maxLines = 2) },
                    trailingContent = { Text(members.size.toString()) },
                    modifier = Modifier.clickable { editing = entry })
            }
        }
    }
}
