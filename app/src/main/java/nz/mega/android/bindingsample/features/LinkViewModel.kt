package nz.mega.android.bindingsample.features

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nz.mega.android.bindingsample.DemoAndroidApplication
import nz.mega.sdk.*
import java.io.File
import java.util.UUID

data class LinkState(
    val busy: Boolean = false, val url: String = "", val title: String = "", val nodes: List<MegaNode> = emptyList(),
    val folderHandle: Long? = null, val rootHandle: Long? = null, val message: String? = null,
    val bookmarks: List<LinkStore.Entry> = emptyList(), val history: List<LinkStore.Entry> = emptyList(),
    val transfer: String? = null, val quota: String? = null
)

class LinkViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app as DemoAndroidApplication
    private val account = appContext.getMegaApi()
    private val storage = LinkStore(app)
    private val folderApi: MegaApiAndroid by lazy {
        val dir = File(app.filesDir, "public-folder").apply { mkdirs() }
        MegaApiAndroid(DemoAndroidApplication.APP_KEY, DemoAndroidApplication.USER_AGENT, dir.absolutePath + "/").also(PublicSessions::register)
    }
    private var folderMode = false
    private var publicFile: MegaNode? = null
    private var generation = 0
    private var cancelToken: MegaCancelToken? = null
    private val mutable = MutableStateFlow(LinkState(bookmarks = storage.bookmarks(), history = storage.history()))
    val state = mutable.asStateFlow()

    private fun update(transform: (LinkState) -> LinkState) { mutable.value = transform(mutable.value) }
    fun dismissMessage() = update { it.copy(message = null, quota = null) }
    fun currentApi(): MegaApiAndroid = if (folderMode) folderApi else account

    fun open(raw: String) {
        if (state.value.busy) return
        val link = PublicLink.parse(raw) ?: run {
            update { it.copy(message = "Enter a supported MEGA file or folder link, including its key.") }; return
        }
        val url = link.url
        val isFolder = link.isFolder
        if (cancelToken != null) { update { it.copy(message = "Finish or cancel the current download first.") }; return }
        val serial = ++generation
        update { it.copy(busy = true, message = null, quota = null, nodes = emptyList(), title = "", url = url, folderHandle = null, rootHandle = null) }
        publicFile = null
        if (!isFolder) {
            folderMode = false
            account.getPublicNode(url, object : RequestCallback() {
                override fun onRequestFinish(api: MegaApiJava, request: MegaRequest, e: MegaError) {
                    if (serial != generation) return
                    val node = if (e.errorCode == MegaError.API_OK && !request.flag) request.publicMegaNode else null
                    if (node == null) {
                        fail(if (e.errorCode == MegaError.API_OK) "The link key is missing or invalid." else e.errorString ?: "Unable to open the link.")
                        return
                    }
                    publicFile = node
                    folderMode = false
                    storage.record(url, node.name)
                    update { it.copy(busy = false, title = node.name, nodes = listOf(node), history = storage.history()) }
                }
            })
            return
        }
        val api = folderApi
        fun login() {
            if (serial != generation) return
            api.setAccountAuth(account.accountAuth)
            api.loginToFolder(url, object : RequestCallback() {
                override fun onRequestFinish(a: MegaApiJava, request: MegaRequest, e: MegaError) {
                    if (serial != generation) return
                    if (e.errorCode != MegaError.API_OK) { fail(e.errorString ?: "Unable to open folder."); return }
                    api.fetchNodes(object : RequestCallback() {
                        override fun onRequestFinish(a: MegaApiJava, request: MegaRequest, e: MegaError) {
                            if (serial != generation) return
                            if (e.errorCode != MegaError.API_OK) { fail(e.errorString ?: "Unable to load folder."); return }
                            val root = api.rootNode ?: run { fail("Folder is unavailable."); return }
                            folderMode = true
                            storage.record(url, root.name)
                            showFolder(root, root.handle)
                        }
                    })
                }
            })
        }
        if (api.isLoggedIn() != 0) api.localLogout(object : RequestCallback() {
            override fun onRequestFinish(a: MegaApiJava, request: MegaRequest, e: MegaError) { login() }
        }) else login()
    }

    private fun fail(message: String) = update { it.copy(busy = false, message = message) }
    private fun showFolder(node: MegaNode, root: Long = state.value.rootHandle ?: node.handle) {
        val children = folderApi.getChildren(node).sortedWith(compareBy<MegaNode> { !it.isFolder }.thenBy { it.name.lowercase() })
        update { it.copy(busy = false, title = node.name, nodes = children, folderHandle = node.handle, rootHandle = root, history = storage.history()) }
    }
    fun enter(node: MegaNode) { if (folderMode && node.isFolder) showFolder(node) }
    fun up(): Boolean {
        val s = state.value
        if (!folderMode || s.folderHandle == null || s.folderHandle == s.rootHandle) return false
        val parent = folderApi.getNodeByHandle(s.folderHandle)?.let { folderApi.getParentNode(it) } ?: return false
        showFolder(parent); return true
    }
    fun saveBookmark() {
        val s = state.value
        if (s.url.isBlank() || s.busy || s.title.isBlank()) return
        storage.bookmark(s.url, s.title)
        update { it.copy(bookmarks = storage.bookmarks(), message = "Bookmark saved.") }
    }
    fun removeBookmark(url: String) { storage.removeBookmark(url); update { it.copy(bookmarks = storage.bookmarks()) } }
    fun clearHistory() { storage.clearHistory(); update { it.copy(history = emptyList()) } }
    fun export(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val error = runCatching { getApplication<Application>().contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(storage.export()) } ?: error("Cannot open destination") }.exceptionOrNull()
        withContext(Dispatchers.Main) { update { it.copy(message = error?.message ?: "Bookmarks and history exported.") } }
    }
    fun checkQuota(node: MegaNode) {
        if (!node.isFile) { update { it.copy(quota = "Select a file to estimate free transfer availability.") }; return }
        val handles = MegaHandleList.createInstance().apply { addMegaHandle(node.handle) }
        currentApi().estimateFreeTransferQuotaState(null, handles, object : RequestCallback() {
            override fun onRequestFinish(api: MegaApiJava, request: MegaRequest, e: MegaError) {
                val result = if (e.errorCode != MegaError.API_OK) "MEGA did not provide an estimate: ${e.errorString}" else when (request.number.toInt()) {
                    MegaApiJava.TRANSFER_QUOTA_STATE_GREEN -> "MEGA estimates enough transfer quota for this file."
                    MegaApiJava.TRANSFER_QUOTA_STATE_ORANGE -> "MEGA estimates this file can transfer, but little quota will remain."
                    MegaApiJava.TRANSFER_QUOTA_STATE_RED -> "MEGA estimates insufficient transfer quota for this file."
                    else -> "MEGA could not estimate transfer quota for this file."
                }
                update { it.copy(quota = result + " Guest quota is IP-based and MEGA does not expose a fixed remaining amount.") }
            }
        })
    }

    fun download(node: MegaNode, uri: Uri) {
        if (!node.isFile || cancelToken != null) return
        val app = getApplication<Application>()
        val temp = File(app.cacheDir, "download-${UUID.randomUUID()}")
        val token = MegaCancelToken.createInstance()
        cancelToken = token
        update { it.copy(transfer = "Starting download…") }
        currentApi().startDownload(node, temp.absolutePath, null, null, false, token,
            MegaTransfer.COLLISION_CHECK_ALWAYSERROR, MegaTransfer.COLLISION_RESOLUTION_NEW_WITH_N,
            object : MegaTransferListenerInterface {
                override fun onTransferStart(api: MegaApiJava, transfer: MegaTransfer) = Unit
                override fun onTransferUpdate(api: MegaApiJava, transfer: MegaTransfer) {
                    val percent = if (transfer.totalBytes > 0) (transfer.transferredBytes * 100 / transfer.totalBytes).coerceIn(0, 100) else 0
                    update { it.copy(transfer = "Downloading $percent%") }
                }
                override fun onTransferTemporaryError(api: MegaApiJava, transfer: MegaTransfer, e: MegaError) { update { it.copy(transfer = "Waiting: ${e.errorString}") } }
                override fun onTransferData(api: MegaApiJava, transfer: MegaTransfer, buffer: ByteArray) = true
                override fun onFolderTransferUpdate(api: MegaApiJava, transfer: MegaTransfer, stage: Int, folderCount: Long, createdFolderCount: Long, fileCount: Long, currentFolder: String?, currentFileLeafName: String?) = Unit
                override fun onTransferFinish(api: MegaApiJava, transfer: MegaTransfer, e: MegaError) {
                    cancelToken = null
                    if (e.errorCode != MegaError.API_OK) { temp.delete(); update { it.copy(transfer = null, message = e.errorString ?: "Download failed.") }; return }
                    update { it.copy(transfer = "Saving file…") }
                    viewModelScope.launch(Dispatchers.IO) {
                        val error = runCatching {
                            app.contentResolver.openOutputStream(uri, "w")?.use { out -> temp.inputStream().use { it.copyTo(out) } } ?: error("Cannot open destination")
                        }.exceptionOrNull()
                        temp.delete()
                        withContext(Dispatchers.Main) { update { it.copy(transfer = null, message = error?.message ?: "Download saved.") } }
                    }
                }
            })
    }
    fun cancelDownload() { cancelToken?.cancel() }
    override fun onCleared() { cancelToken?.cancel(); super.onCleared() }
}
