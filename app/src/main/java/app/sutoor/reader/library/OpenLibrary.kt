package app.sutoor.reader.library

import app.sutoor.reader.privacy.NetGuard
import java.net.URLEncoder

/**
 * [track-a] #11 Covers and metadata from Open Library — off by default, and only on the user's request.
 * Only the book title (and the author when the user has one) is sent; results are shown for the user to pick.
 */
object OpenLibrary {
    data class Hit(val title: String, val author: String?, val year: Int?, val coverId: Long?, val language: List<String>, val subjects: List<String>) {
        fun coverUrl(size: Char = 'L') = coverId?.let { "https://covers.openlibrary.org/b/id/$it-$size.jpg" }
    }

    fun searchUrl(title: String, author: String?): String {
        val q = StringBuilder("https://openlibrary.org/search.json?limit=8&fields=title,author_name,first_publish_year,cover_i,language,subject&title=")
        q.append(URLEncoder.encode(title.trim().take(120), "UTF-8"))
        if (!author.isNullOrBlank()) q.append("&author=").append(URLEncoder.encode(author.trim().take(80), "UTF-8"))
        return q.toString()
    }

    /** Parses the search.json response (pure, unit-tested). */
    fun parse(json: String): List<Hit> = runCatching {
        MiniJson.obj(json).maps("docs").map { d ->
            Hit(d.str("title") ?: "", d.list("author_name").filterIsInstance<String>().take(3).joinToString("، ").ifBlank { null },
                d.long("first_publish_year")?.toInt(), d.long("cover_i"), d.list("language").filterIsInstance<String>().take(5),
                d.list("subject").filterIsInstance<String>().take(6))
        }.filter { it.title.isNotBlank() }
    }.getOrDefault(emptyList())

    fun search(title: String, author: String?): List<Hit> = parse(String(NetGuard.fetch(searchUrl(title, author), "openlibrary:search", 2 * 1024 * 1024)))

    fun cover(hit: Hit): ByteArray? = hit.coverUrl()?.let { NetGuard.fetch(it, "openlibrary:cover", 8 * 1024 * 1024) }?.takeIf { it.size > 1000 }
}
