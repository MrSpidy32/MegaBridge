package nz.mega.sdk

/** Access the SDK's generated APIs that are not exposed by MegaApiJava. */
object LocalServerBridge {
    fun webdav(api: MegaApiAndroid, node: MegaNode, localOnly: Boolean): String? {
        val raw = api.getMegaApi()
        if (raw.httpServerIsRunning() != 0) raw.httpServerStop()
        if (!raw.httpServerStart(localOnly, 8080)) return null
        raw.httpServerEnableFileServer(true)
        raw.httpServerEnableFolderServer(true)
        return raw.httpServerGetLocalWebDavLink(node).also { if (it == null) raw.httpServerStop() }
    }
    fun ftp(api: MegaApiAndroid, node: MegaNode, localOnly: Boolean): String? {
        val raw = api.getMegaApi()
        if (raw.ftpServerIsRunning() != 0) raw.ftpServerStop()
        if (!raw.ftpServerStart(localOnly, 2121, 20000, 20019)) return null
        return raw.ftpServerGetLocalLink(node).also { if (it == null) raw.ftpServerStop() }
    }
    fun stopWebdav(api: MegaApiAndroid) = api.getMegaApi().httpServerStop()
    fun stopFtp(api: MegaApiAndroid) = api.getMegaApi().ftpServerStop()
}
