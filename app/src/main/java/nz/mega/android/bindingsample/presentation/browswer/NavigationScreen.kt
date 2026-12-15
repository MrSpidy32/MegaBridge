/**
 * NavigationScreen.kt
 * Compose screen for file browser navigation
 *
 * (c) 2013-2014 by Mega Limited, Auckland, New Zealand
 *
 * This file is part of the MEGA SDK - Client Access Engine.
 *
 * Applications using the MEGA API must present a valid application key
 * and comply with the the rules set forth in the Terms of Service.
 *
 * The MEGA SDK is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 * @copyright Simplified (2-clause) BSD License.
 *
 * You should have received a copy of the license along with this
 * program.
 */
package nz.mega.android.bindingsample.presentation.browswer

import android.app.Application
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel as composeViewModel
import nz.mega.android.bindingsample.R
import nz.mega.sdk.LocalServerBridge
import nz.mega.sdk.MegaNode
import nz.mega.sdk.MegaShare
import nz.mega.sdk.MegaApiJava
import nz.mega.sdk.MegaError
import nz.mega.sdk.MegaRequest
import nz.mega.android.bindingsample.DemoAndroidApplication
import nz.mega.android.bindingsample.features.LinkActivity
import nz.mega.android.bindingsample.features.LinkViewModel
import nz.mega.android.bindingsample.features.MediaLauncher
import nz.mega.android.bindingsample.features.RequestCallback
import nz.mega.android.bindingsample.features.ServerPanel
import nz.mega.android.bindingsample.features.ServerService
import nz.mega.android.bindingsample.features.PublicSessions

/**
 * Main navigation screen composable that manages ViewModel and handles navigation logic.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NavigationScreen(
    onLogout: () -> Unit,
    savedParentHandle: Long? = null,
    modifier: Modifier = Modifier
) {
    val application = androidx.compose.ui.platform.LocalContext.current.applicationContext as Application
    val viewModel: NavigationViewModel = composeViewModel(
        factory = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                return NavigationViewModel(application) as T
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val usage by viewModel.usage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val api = (application as DemoAndroidApplication).getMegaApi()
    val downloads: LinkViewModel = composeViewModel()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf<MegaNode?>(null) }
    var pendingDownload by remember { mutableStateOf<MegaNode?>(null) }
    var serverHandle by remember { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val node = pendingDownload; pendingDownload = null
        if (uri != null && node != null) downloads.download(node, uri)
    }
    serverHandle?.let { handle -> ServerPanel(handle) { serverHandle = null } }
    if (downloadState.message != null) {
        AlertDialog(onDismissRequest = downloads::dismissMessage, title = { Text("Download") },
            text = { Text(downloadState.message.orEmpty()) },
            confirmButton = { TextButton(onClick = downloads::dismissMessage) { Text("OK") } })
    }
    if (downloadState.transfer != null) {
        AlertDialog(onDismissRequest = {}, title = { Text("Download") }, text = { Text(downloadState.transfer.orEmpty()) },
            confirmButton = { TextButton(onClick = downloads::cancelDownload) { Text("Cancel") } })
    }

    if (usage != null) {
        AlertDialog(onDismissRequest = viewModel::clearUsage, title = { Text("Account usage") },
            text = { Text(usage.orEmpty()) },
            confirmButton = { TextButton(onClick = viewModel::clearUsage) { Text("Close") } })
    }

    if (dialog == "actions" && selected != null) {
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(selected?.name ?: "File") },
            text = { Column {
                val node = selected
                if (node != null && node.isFile) {
                    TextButton(onClick = { pendingDownload = node; dialog = null; saveFile.launch(node.name) }) { Text("Download…") }
                    TextButton(onClick = { dialog = null; MediaLauncher.open(context, api, node)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }) { Text("View image or video") }
                }
                if (node != null && api.isLoggedIn() != 0 && api.getAccess(node) == MegaShare.ACCESS_OWNER) {
                    TextButton(onClick = { name = node.name; dialog = "rename" }) { Text("Rename") }
                    TextButton(onClick = { dialog = "trash" }) { Text("Move to rubbish bin") }
                    if (node.isFolder) TextButton(onClick = { serverHandle = node.handle; dialog = null }) { Text("Serve with WebDAV or FTP") }
                    TextButton(onClick = {
                        dialog = null
                        api.exportNode(node, object : RequestCallback() {
                            override fun onRequestFinish(a: MegaApiJava, request: MegaRequest, e: MegaError) {
                                val link = request.link
                                if (e.errorCode != MegaError.API_OK || link.isNullOrBlank()) {
                                    Toast.makeText(context, e.errorString ?: "Unable to create link", Toast.LENGTH_LONG).show()
                                } else context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), "Share MEGA link"))
                            }
                        })
                    }) { Text("Create and share link") }
                }
            } },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text("Close") } }
        )
    }
    if (dialog == "rename" || dialog == "create") {
        val creating = dialog == "create"
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(if (creating) "New folder" else "Rename") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") }) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = {
                if (creating) viewModel.createFolder(name) else selected?.let { viewModel.rename(it, name) }
                dialog = null
            }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
    }
    if (dialog == "trash" && selected != null) {
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text("Move to rubbish bin?") },
            text = { Text(selected?.name.orEmpty()) },
            confirmButton = { TextButton(onClick = { selected?.let(viewModel::moveToRubbish); dialog = null }) { Text("Move") } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
    }

    // Handle initial load and saved state restoration
    LaunchedEffect(Unit) {
        if (uiState is NavigationUiState.Initial) {
            if (savedParentHandle != null) {
                viewModel.handleSavedState(savedParentHandle)
            } else {
                viewModel.loadNodes(-1)
            }
        }
    }

    // Handle logout success - trigger navigation callback
    LaunchedEffect(uiState) {
        if (uiState is NavigationUiState.LogoutSuccess) {
            onLogout()
        }
    }

    // Handle back button navigation
    // We can navigate up if we're not at root
    val currentUiStateForBack = uiState
    val canNavigateUp = when (currentUiStateForBack) {
        is NavigationUiState.Content -> currentUiStateForBack.parentHandle != -1L
        is NavigationUiState.Empty -> currentUiStateForBack.parentHandle != -1L
        else -> false
    }

    BackHandler(enabled = canNavigateUp) {
        viewModel.navigateUp()
    }

    NavigationActivityTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        val currentState = uiState
                        Text(
                            text = when (currentState) {
                                is NavigationUiState.Content -> currentState.parentName
                                is NavigationUiState.Empty -> currentState.parentName
                                is NavigationUiState.Error -> currentState.parentName.ifEmpty { stringResource(R.string.cloud_drive) }
                                else -> stringResource(R.string.cloud_drive)
                            }
                        )
                    },
                    actions = {
                        Box {
                            TextButton(onClick = { menuOpen = true }) { Text("Menu") }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(text = { Text("Open MEGA links") }, onClick = { menuOpen = false; context.startActivity(Intent(context, LinkActivity::class.java)) })
                                DropdownMenuItem(text = { Text("Account usage") }, onClick = { menuOpen = false; viewModel.loadUsage() })
                                val folder = when (val state = uiState) {
                                    is NavigationUiState.Content -> state.parentHandle
                                    is NavigationUiState.Empty -> state.parentHandle
                                    else -> null
                                }
                                val owned = api.isLoggedIn() != 0 && folder?.let { api.getNodeByHandle(it) }?.let { api.getAccess(it) == MegaShare.ACCESS_OWNER } == true
                                if (owned) {
                                    DropdownMenuItem(text = { Text("New folder") }, onClick = { menuOpen = false; name = ""; dialog = "create" })
                                    DropdownMenuItem(text = { Text("WebDAV / FTP") }, onClick = { menuOpen = false; serverHandle = folder })
                                }
                                DropdownMenuItem(text = { Text("Sign out") }, onClick = { menuOpen = false; context.stopService(Intent(context, ServerService::class.java)); LocalServerBridge.stopWebdav(api); LocalServerBridge.stopFtp(api); PublicSessions.clearAccountAuth(); viewModel.logout() })
                            }
                        }
                    }
                )
            }
        ) { paddingValues ->
            val currentState = uiState
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (currentState) {
                    is NavigationUiState.Initial -> {
                        // Initial state - show loading
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    is NavigationUiState.Loading -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    is NavigationUiState.Content -> {
                        if (currentState.nodes.isEmpty()) {
                            EmptyFolderView()
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(
                                    items = currentState.nodes,
                                    key = { it.node.handle }
                                ) { nodeInfo ->
                                    NodeListItem(
                                        nodeInfo = nodeInfo,
                                        onNodeClick = {
                                            if (nodeInfo.node.isFolder) viewModel.navigateToFolder(nodeInfo.node)
                                            else MediaLauncher.open(context, api, nodeInfo.node)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
                                        },
                                        onActionsClick = { selected = it.node; dialog = "actions" }
                                    )
                                }
                            }
                        }
                    }

                    is NavigationUiState.Empty -> {
                        EmptyFolderView()
                    }

                    is NavigationUiState.Error -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = currentState.errorMessage, color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = { viewModel.loadNodes(currentState.parentHandle) }) { Text("Retry") }
                            }
                        }
                    }

                    is NavigationUiState.LoggingOut -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    is NavigationUiState.LogoutSuccess -> {
                        // This state should trigger navigation, handled by LaunchedEffect above
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun NavigationActivityTheme(content: @Composable () -> Unit) {
    MaterialTheme {
        content()
    }
}
