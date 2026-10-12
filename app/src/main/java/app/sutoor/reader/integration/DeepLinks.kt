package app.sutoor.reader.integration

import android.net.Uri

/**
 * [integrator] Track B #89: notes exported to Obsidian/Notion carry `sutoor://open?book=<id>&ann=<id>` links.
 * Opening one brings the reader to that book (and that quote/bookmark) when it is in this device's library.
 */
object DeepLinks {
    data class Target(val bookId: Long, val annId: Long?)

    fun parse(uri: Uri?): Target? = parse(uri?.toString())

    fun parse(s: String?): Target? {
        if (s == null || !s.startsWith("sutoor://open")) return null
        val q = s.substringAfter('?', "")
        val params = q.split('&').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        val book = params["book"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return Target(book, params["ann"]?.toLongOrNull()?.takeIf { it > 0 })
    }
}
