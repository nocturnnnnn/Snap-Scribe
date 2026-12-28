package com.genius.snapscribe.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.genius.snapscribe.R
import com.genius.snapscribe.SnapScribeApplication
import com.genius.snapscribe.data.local.db.Archive
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

@Composable
internal fun LocalVault() {
    val context = LocalContext.current
    val app = context.applicationContext as? SnapScribeApplication ?: return
    val host = androidx.activity.compose.LocalActivity.current as? com.genius.snapscribe.MainActivity
    var file by remember { mutableStateOf<android.net.Uri?>(null) }
    var restoring by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { file = it }
    val load = rememberLauncherForActivityResult(OpenDocument()) { file = it }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (host != null) {
            OutlinedButton(onClick = { host.changeLock() }) {
                Text(stringResource(if (host.lockEnabled) R.string.disable_lock else R.string.enable_lock))
            }
        }
        Text(stringResource(R.string.archive_info))
        OutlinedButton(enabled = !busy, onClick = { restoring = false; save.launch("SnapScribe.ssb") }) {
            Text(stringResource(R.string.backup))
        }
        OutlinedButton(enabled = !busy, onClick = { restoring = true; load.launch(arrayOf("*/*")) }) {
            Text(stringResource(R.string.restore))
        }
        if (busy) LinearProgressIndicator()
        if (result != 0) Text(stringResource(result))
    }
    fun close() { file = null; password = ""; confirm = "" }
    file?.let { uri ->
        AlertDialog(onDismissRequest = ::close, title = { Text(stringResource(if (restoring) R.string.restore else R.string.backup)) },
            text = {
                Column {
                    Text(stringResource(R.string.archive_warning))
                    OutlinedTextField(password, { password = it }, singleLine = true,
                        label = { Text(stringResource(R.string.auth_password_label)) },
                        visualTransformation = PasswordVisualTransformation())
                    if (!restoring) OutlinedTextField(confirm, { confirm = it }, singleLine = true,
                        label = { Text(stringResource(R.string.repeat_password)) },
                        visualTransformation = PasswordVisualTransformation())
                }
            },
            dismissButton = { TextButton(onClick = ::close) { Text(stringResource(R.string.action_cancel)) } },
            confirmButton = {
                TextButton(enabled = password.length >= 12 && (restoring || password == confirm), onClick = {
                    val secret = password.toCharArray()
                    val reading = restoring
                    close()
                    busy = true
                    result = 0
                    scope.launch {
                        result = withContext(Dispatchers.IO) {
                            try {
                                val dao = app.container.database.snapDao()
                                if (reading) {
                                    val data = ByteArrayOutputStream()
                                    checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                                        val buffer = ByteArray(8192)
                                        while (true) {
                                            val n = input.read(buffer)
                                            if (n < 0) break
                                            require(data.size() + n <= Archive.limit)
                                            data.write(buffer, 0, n)
                                        }
                                    }
                                    val rows = Archive.open(data.toByteArray(), secret)
                                    dao.merge(rows)
                                } else {
                                    val encrypted = Archive.seal(dao.snapshot(), secret)
                                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(encrypted) }
                                }
                                R.string.archive_done
                            } catch (e: Exception) { R.string.archive_failed }
                            finally { secret.fill(' ') }
                        }
                        busy = false
                    }
                }) { Text(stringResource(android.R.string.ok)) }
            })
    }
}
