package nz.mega.android.bindingsample.features

import java.net.URI

/** Accept only MEGA file and folder URLs, without ever discarding their fragment keys. */
data class PublicLink(val url: String, val isFolder: Boolean) {
    companion object {
        fun parse(input: String): PublicLink? {
            val value = input.trim()
            val uri = try { URI(value) } catch (_: Exception) { return null }
            if (!uri.scheme.equals("https", true) || uri.host?.lowercase() !in setOf("mega.nz", "mega.co.nz") ||
                uri.userInfo != null || (uri.port != -1 && uri.port != 443)) return null
            val path = uri.path.orEmpty()
            val fragment = uri.rawFragment.orEmpty()
            val folder = path.startsWith("/folder/") || fragment.startsWith("F!")
            val file = path.startsWith("/file/") || fragment.startsWith("!")
            if ((!folder && !file) || fragment.isBlank()) return null
            return PublicLink(value, folder)
        }
    }
}
