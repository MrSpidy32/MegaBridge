package nz.mega.android.bindingsample.features

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import nz.mega.sdk.MegaApiAndroid
import nz.mega.sdk.MegaNode

object MediaLauncher {
    fun mime(name: String): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase()) ?: "application/octet-stream"
    fun open(context: Context, api: MegaApiAndroid, node: MegaNode): String? {
        val type = mime(node.name)
        if (!type.startsWith("image/") && !type.startsWith("video/")) return "Only image and video previews are supported. Download other files to open them."
        if (api.httpServerIsRunning() == 0 && !api.httpServerStart(true, 0)) return "Could not start the local stream."
        val url = api.httpServerGetLocalLink(node) ?: return "Could not create a stream link."
        context.startActivity(Intent(context, MediaViewerActivity::class.java).putExtra("url", url).putExtra("name", node.name).putExtra("video", type.startsWith("video/")))
        return null
    }
}
