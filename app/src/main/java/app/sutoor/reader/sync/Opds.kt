package app.sutoor.reader.sync

import app.sutoor.reader.convert.Converters
import app.sutoor.reader.convert.attr
import app.sutoor.reader.convert.child
import app.sutoor.reader.convert.children
import app.sutoor.reader.data.BookFormat
import org.w3c.dom.Element

/**
 * [track-a] #120 OPDS 1.x catalogues (Atom): Calibre content server, Project Gutenberg, Standard Ebooks, public
 * libraries… Navigation feeds become folders, acquisition links become downloads. Pure parser, unit-tested.
 */
object Opds {
    data class Link(val href: String, val rel: String, val type: String, val title: String?)
    data class Entry(val id: String, val title: String, val author: String?, val summary: String?, val language: String?,
                     val navigation: Link?, val downloads: List<Link>, val cover: String?) {
        /** Best download: formats Sutoor reads natively first (EPUB, then PDF, then the rest). */
        val bestDownload: Link? get() = downloads.minByOrNull { rank(it) }
        val isBook get() = downloads.isNotEmpty()
    }
    data class Feed(val title: String, val entries: List<Entry>, val next: String?, val searchTemplate: String?, val openSearchUrl: String?)

    private val acquisition = "http://opds-spec.org/acquisition"

    fun rank(l: Link): Int = when {
        l.type.startsWith("application/epub+zip") && !l.href.contains("noimages") -> 0
        l.type.startsWith("application/epub+zip") -> 1
        l.type == "application/pdf" -> 2
        l.type.contains("fb2") -> 3
        l.type.contains("mobipocket") || l.type.contains("x-mobi") -> 4
        l.type.contains("comicbook") || l.type.contains("cbz") -> 5
        l.type.startsWith("text/") -> 7
        else -> 6
    }

    /** File extension for a download, from its media type or URL. */
    fun extension(l: Link): String = when {
        l.type.startsWith("application/epub+zip") -> "epub"
        l.type == "application/pdf" -> "pdf"
        l.type.contains("fb2") && l.type.contains("zip") -> "fb2.zip"
        l.type.contains("fb2") -> "fb2"
        l.type.contains("mobipocket") || l.type.contains("x-mobi") -> "mobi"
        l.type.contains("azw3") -> "azw3"
        l.type.contains("comicbook+zip") || l.type.contains("cbz") -> "cbz"
        l.type.contains("comicbook-rar") || l.type.contains("cbr") -> "cbr"
        l.type.contains("rtf") -> "rtf"
        l.type == "text/plain" -> "txt"
        l.type.contains("html") -> "html"
        else -> l.href.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { BookFormat.of("x.$it") != null } ?: "epub"
    }

    /** RFC 3986 reference resolution that tolerates OPDS templates ({searchTerms}) which java.net.URI rejects. */
    fun resolve(base: String, href: String): String {
        val h = href.trim()
        if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(h)) return h
        val scheme = base.substringBefore("://", ""); if (scheme.isEmpty()) return h
        val afterScheme = base.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val origin = "$scheme://$authority"
        val basePath = afterScheme.removePrefix(authority).substringBefore('#').substringBefore('?').ifEmpty { "/" }
        return when {
            h.startsWith("//") -> "$scheme:$h"
            h.startsWith("/") -> origin + normalizePath(h)
            h.startsWith("?") -> origin + basePath + h
            h.startsWith("#") || h.isEmpty() -> base.substringBefore('#') + h
            else -> origin + normalizePath(basePath.substringBeforeLast('/') + "/" + h)
        }
    }

    private fun normalizePath(p: String): String {
        val q = p.indexOfAny(charArrayOf('?', '#')).let { if (it < 0) p.length else it }
        val out = ArrayList<String>()
        val segs = p.substring(0, q).split('/')
        segs.forEachIndexed { i, s -> when (s) { "." -> if (i == segs.lastIndex) out += ""; ".." -> { if (out.size > 1) out.removeAt(out.size - 1); if (i == segs.lastIndex) out += "" }; else -> out += s } }
        return out.joinToString("/").let { if (it.startsWith("/")) it else "/$it" } + p.substring(q)
    }

    fun parse(xml: ByteArray, baseUrl: String): Feed {
        val root = Converters.parseXml(xml).documentElement
        if (root.localName != "feed" && root.nodeName.substringAfter(':') != "feed") throw IllegalArgumentException("not an OPDS feed")
        fun links(e: Element) = e.children("link").map { l ->
            Link(resolve(baseUrl, l.getAttribute("href")), l.getAttribute("rel"), l.getAttribute("type").lowercase().substringBefore(';').trim(), l.getAttribute("title").takeIf { it.isNotBlank() })
        }
        val feedLinks = links(root)
        val entries = root.children("entry").map { e ->
            val ls = links(e)
            val nav = ls.firstOrNull { (it.type.contains("opds-catalog") || it.type.contains("atom+xml")) && !it.rel.startsWith(acquisition) && !it.rel.contains("image") }
            val dl = ls.filter { it.rel.startsWith(acquisition) && !it.rel.endsWith("/buy") && !it.rel.endsWith("/subscribe") && !it.rel.endsWith("/sample") || it.rel == "http://opds-spec.org/acquisition/open-access" }
            val cover = (ls.firstOrNull { it.rel == "http://opds-spec.org/image/thumbnail" || it.rel == "http://opds-spec.org/thumbnail" }
                ?: ls.firstOrNull { it.rel == "http://opds-spec.org/image" || it.rel == "http://opds-spec.org/cover" })?.href
            val authors = e.children("author").mapNotNull { it.child("name")?.textContent?.trim()?.takeIf { n -> n.isNotBlank() } }
            Entry(
                e.child("id")?.textContent?.trim() ?: ls.firstOrNull()?.href ?: "",
                e.child("title")?.textContent?.trim().orEmpty(),
                authors.joinToString("، ").takeIf { it.isNotBlank() },
                (e.child("summary") ?: e.child("content"))?.textContent?.replace(Regex("<[^>]+>"), " ")?.replace(Regex("\\s+"), " ")?.trim()?.take(600),
                (e.child("language") ?: e.children("language").firstOrNull())?.textContent?.trim(),
                nav, dl.distinctBy { it.href }, cover,
            )
        }
        val search = feedLinks.firstOrNull { it.rel == "search" && it.href.contains("{searchTerms}") }?.href
        val osd = feedLinks.firstOrNull { it.rel == "search" && it.type.contains("opensearchdescription") }?.href
        return Feed(root.child("title")?.textContent?.trim().orEmpty(), entries, feedLinks.firstOrNull { it.rel == "next" }?.href, search, osd)
    }

    /** OpenSearch description → Atom search template (with {searchTerms}). */
    fun parseOpenSearch(xml: ByteArray, baseUrl: String): String? {
        val root = Converters.parseXml(xml).documentElement
        val urls = root.children("Url")
        val u = urls.firstOrNull { it.getAttribute("type").contains("atom") } ?: urls.firstOrNull() ?: return null
        return resolve(baseUrl, u.attr("template"))
    }

    fun searchUrl(template: String, q: String): String =
        template.replace("{searchTerms}", java.net.URLEncoder.encode(q.trim(), "UTF-8").replace("+", "%20"))
            .replace(Regex("\\{[a-zA-Z:]+\\?}"), "")

    /** Catalogues offered out of the box (all free and public). */
    val defaults = listOf(
        "Project Gutenberg" to "https://www.gutenberg.org/ebooks.opds/",
        "Standard Ebooks" to "https://standardebooks.org/feeds/opds",
        "Feedbooks — Public domain" to "https://catalog.feedbooks.com/catalog/public_domain.atom",
    )

    fun encodeCatalogs(list: List<Pair<String, String>>) = list.joinToString("\n") { (n, u) -> n.replace('|', ' ').replace('\n', ' ') + "|" + u.trim() }
    fun decodeCatalogs(s: String): List<Pair<String, String>> = s.lines().mapNotNull { l -> val i = l.indexOf('|'); if (i <= 0) null else l.substring(0, i) to l.substring(i + 1) }
}
