package nz.mega.android.bindingsample.features

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nz.mega.sdk.MegaNode

class LinkActivity : ComponentActivity() {
    private val model: LinkViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) incoming(intent)?.let(model::open)
        setContent { MaterialTheme { LinkScreen(model) } }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); incoming(intent)?.let(model::open) }
    private fun incoming(intent: Intent?): String? = when (intent?.action) {
        Intent.ACTION_VIEW -> intent.dataString
        Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkScreen(model: LinkViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var link by remember { mutableStateOf("") }
    var page by remember { mutableStateOf("browse") }
    var selected by remember { mutableStateOf<MegaNode?>(null) }
    var pendingDownload by remember { mutableStateOf<MegaNode?>(null) }
    var confirmExport by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val node = pendingDownload; pendingDownload = null
        if (uri != null && node != null) model.download(node, uri)
    }
    val saveExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> if (uri != null) model.export(uri) }
    BackHandler(enabled = page != "browse" || (state.folderHandle != null && state.folderHandle != state.rootHandle)) {
        if (page != "browse") page = "browse" else model.up()
    }
    if (state.message != null || state.quota != null) {
        AlertDialog(onDismissRequest = model::dismissMessage, title = { Text(if (state.quota != null) "Transfer quota" else "MegaBridge") },
            text = { Text(state.quota ?: state.message.orEmpty()) }, confirmButton = { TextButton(onClick = model::dismissMessage) { Text("OK") } })
    }
    selected?.let { node ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(node.name) }, text = {
            Column {
                TextButton(onClick = {
                    val error = MediaLauncher.open(context, model.currentApi(), node)
                    selected = null
                    if (error != null) android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show()
                }) { Text("View image or video") }
                TextButton(enabled = state.transfer == null, onClick = { pendingDownload = node; selected = null; saveFile.launch(node.name) }) { Text("Download…") }
                TextButton(onClick = { selected = null; model.checkQuota(node) }) { Text("Estimate free transfer quota") }
            }
        }, confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
    if (confirmExport) AlertDialog(onDismissRequest = { confirmExport = false }, title = { Text("Export links?") },
        text = { Text("The exported file contains MEGA links and their decryption keys. Anyone with the file may be able to access them.") },
        confirmButton = { TextButton(onClick = { confirmExport = false; saveExport.launch("megabridge-links.json") }) { Text("Export") } },
        dismissButton = { TextButton(onClick = { confirmExport = false }) { Text("Cancel") } })
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false }, title = { Text("Clear link history?") },
        confirmButton = { TextButton(onClick = { confirmClear = false; model.clearHistory() }) { Text("Clear") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } })

    Scaffold(topBar = { TopAppBar(title = { Text("MEGA links") }, navigationIcon = { TextButton(onClick = { (context as? ComponentActivity)?.finish() }) { Text("Back") } }) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(12.dp)) {
            OutlinedTextField(value = link, onValueChange = { link = it }, label = { Text("MEGA file or folder link") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = !state.busy, onClick = { page = "browse"; model.open(link) }) { Text("Open") }
                TextButton(onClick = { page = "bookmarks" }) { Text("Bookmarks") }
                TextButton(onClick = { page = "history" }) { Text("History") }
                TextButton(onClick = { confirmExport = true }) { Text("Export") }
            }
            state.transfer?.let { transfer -> Row { Text(transfer, modifier = Modifier.weight(1f)); TextButton(onClick = model::cancelDownload) { Text("Cancel") } } }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            when (page) {
                "browse" -> {
                    Row {
                        if (state.folderHandle != null && state.folderHandle != state.rootHandle) TextButton(onClick = { model.up() }) { Text("Up") }
                        if (state.url.isNotBlank() && !state.busy && state.title.isNotBlank()) TextButton(onClick = model::saveBookmark) { Text("Bookmark link") }
                    }
                    Text(state.title, style = MaterialTheme.typography.titleMedium)
                    if (!state.busy && state.folderHandle != null && state.nodes.isEmpty()) Text("This folder is empty.")
                    LazyColumn { items(state.nodes, key = { it.handle }) { node ->
                        Row(Modifier.fillMaxWidth().clickable { if (node.isFolder) model.enter(node) else selected = node }.padding(vertical = 12.dp)) {
                            Text(if (node.isFolder) "📁  " else "📄  "); Text(node.name, Modifier.weight(1f))
                        }
                    } }
                }
                else -> {
                    if (page == "history") TextButton(onClick = { confirmClear = true }) { Text("Clear history") }
                    val entries = if (page == "bookmarks") state.bookmarks else state.history
                    if (entries.isEmpty()) Text(if (page == "bookmarks") "No bookmarks yet." else "No links opened yet.")
                    LazyColumn { itemsIndexed(entries, key = { index, entry -> "${entry.openedAt}-$index-${entry.url}" }) { _, entry ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(Modifier.weight(1f).clickable { link = entry.url; page = "browse"; model.open(entry.url) }.padding(vertical = 8.dp)) {
                                Text(entry.name.ifBlank { "MEGA link" }); Text(entry.url.substringBefore('#'), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                if (page == "history") Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(entry.openedAt)), style = MaterialTheme.typography.bodySmall)
                            }
                            if (page == "bookmarks") TextButton(onClick = { model.removeBookmark(entry.url) }) { Text("Remove") }
                        }
                    } }
                }
            }
        }
    }
}
