package nz.mega.android.bindingsample.features

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Public links contain their decryption keys. Keep these records app-private. */
class LinkStore(context: Context) {
    private val preferences = context.getSharedPreferences("saved_links", Context.MODE_PRIVATE)

    data class Entry(val url: String, val name: String, val openedAt: Long)

    private fun read(key: String): List<Entry> = try {
        val array = JSONArray(preferences.getString(key, "[]"))
        (0 until array.length()).mapNotNull { i ->
            val item = array.optJSONObject(i) ?: return@mapNotNull null
            val url = item.optString("url")
            if (url.isBlank()) null else Entry(url, item.optString("name"), item.optLong("openedAt"))
        }
    } catch (_: Exception) { emptyList() }

    private fun write(key: String, entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { entry -> array.put(JSONObject().put("url", entry.url).put("name", entry.name).put("openedAt", entry.openedAt)) }
        preferences.edit().putString(key, array.toString()).apply()
    }

    fun bookmarks(): List<Entry> = read("bookmarks")
    fun history(): List<Entry> = read("history")
    fun record(url: String, name: String) = write("history", (listOf(Entry(url, name, System.currentTimeMillis())) + history()).take(500))
    fun bookmark(url: String, name: String) = write("bookmarks", listOf(Entry(url, name, System.currentTimeMillis())) + bookmarks().filterNot { it.url == url })
    fun removeBookmark(url: String) = write("bookmarks", bookmarks().filterNot { it.url == url })
    fun clearHistory() = write("history", emptyList())
    fun export(): String = JSONObject().put("format", 1).put("bookmarks", JSONArray(preferences.getString("bookmarks", "[]"))).put("history", JSONArray(preferences.getString("history", "[]"))).toString(2)
}
