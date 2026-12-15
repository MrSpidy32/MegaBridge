package nz.mega.android.bindingsample.features

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import nz.mega.sdk.MegaApiAndroid
import nz.mega.sdk.MegaNode

object MediaLauncher {
    private val fallbackMimeTypes = mapOf(
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png",
        "gif" to "image/gif", "webp" to "image/webp", "bmp" to "image/bmp",
        "heic" to "image/heic", "heif" to "image/heif", "avif" to "image/avif",
        "mp4" to "video/mp4", "m4v" to "video/x-m4v", "mkv" to "video/x-matroska",
        "webm" to "video/webm", "3gp" to "video/3gpp", "mov" to "video/quicktime",
        "avi" to "video/x-msvideo", "ts" to "video/mp2ts"
    )

    fun mime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return fallbackMimeTypes[ext]
            ?: MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    fun open(context: Context, api: MegaApiAndroid, node: MegaNode): String? {
        val type = mime(node.name)
        if (!type.startsWith("image/") && !type.startsWith("video/")) return "Only image and video previews are supported. Download other files to open them."
        if (api.httpServerIsRunning() == 0 && !api.httpServerStart(true, 0)) return "Could not start the local stream."
        api.httpServerEnableFileServer(true)
        val url = api.httpServerGetLocalLink(node) ?: return "Could not create a stream link."
        context.startActivity(Intent(context, MediaViewerActivity::class.java).putExtra("url", url).putExtra("name", node.name).putExtra("video", type.startsWith("video/")))
        return null
    }
}
