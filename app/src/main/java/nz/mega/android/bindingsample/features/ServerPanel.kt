package nz.mega.android.bindingsample.features

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ServerPanel(handle: Long, onClose: () -> Unit) {
    val context = LocalContext.current
    val state by ServerStatus.state.collectAsStateWithLifecycle()
    var lan by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<String?>(null) }
    fun start(command: String) {
        val intent = Intent(context, ServerService::class.java).setAction(command).putExtra("handle", handle).putExtra("lan", lan)
        context.startForegroundService(intent)
    }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> pending?.let(::start); pending = null }
    fun launch(command: String) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pending = command; notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else start(command)
    }
    fun copy(value: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("MEGA server link", value))
    }
    AlertDialog(onDismissRequest = onClose, title = { Text("Serve this folder") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row { Checkbox(checked = lan, onCheckedChange = { lan = it }); Text("Allow access from other devices") }
            Text(if (lan) "Warning: the new server will listen on all interfaces. These links provide access without a password and traffic is unencrypted. Use only a trusted network." else "New servers will accept connections only from this device.")
            if (state.webdavLan || state.ftpLan) Text("A running server is accessible from other devices without a password and uses unencrypted traffic.")
            TextButton(onClick = { launch("webdav") }) { Text("Start WebDAV on port 8080") }
            TextButton(onClick = { launch("ftp") }) { Text("Start FTP on port 2121") }
            state.webdav?.let { Text("WebDAV (${if (state.webdavLan) "network" else "local"}): $it"); TextButton(onClick = { copy(it) }) { Text("Copy WebDAV link") } }
            state.ftp?.let { Text("FTP (${if (state.ftpLan) "network" else "local"}): $it"); TextButton(onClick = { copy(it) }) { Text("Copy FTP link") } }
            state.error?.let { Text(it) }
            if (state.webdav != null || state.ftp != null) TextButton(onClick = { context.startService(Intent(context, ServerService::class.java).setAction("stop")) }) { Text("Stop servers") }
        }
    }, confirmButton = { TextButton(onClick = onClose) { Text("Close") } })
}
