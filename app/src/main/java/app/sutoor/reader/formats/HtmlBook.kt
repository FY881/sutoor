package app.sutoor.reader.formats

import app.sutoor.reader.convert.Chapter
import app.sutoor.reader.convert.Resource
import app.sutoor.reader.convert.Text
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Entities

/** Shared HTML → EPUB-chapter cleaning for the MOBI/AZW3/CHM readers (keeps images that resolve to resources). */
object HtmlBook {

    /** Sniffs an image record / file. Returns media type and extension, or null when the bytes are not an image. */
    fun imageType(b: ByteArray): Pair<String, String>? {
        if (b.size < 4) return null
        val u0 = b[0].toInt() and 0xFF; val u1 = b[1].toInt() and 0xFF; val u2 = b[2].toInt() and 0xFF; val u3 = b[3].toInt() and 0xFF
        return when {
            u0 == 0xFF && u1 == 0xD8 -> "image/jpeg" to "jpg"
            u0 == 0x89 && u1 == 0x50 && u2 == 0x4E && u3 == 0x47 -> "image/png" to "png"
            u0 == 0x47 && u1 == 0x49 && u2 == 0x46 -> "image/gif" to "gif"
            u0 == 0x42 && u1 == 0x4D -> "image/bmp" to "bmp"
            b.size > 12 && u0 == 0x52 && u1 == 0x49 && u2 == 0x46 && u3 == 0x46 && b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() -> "image/webp" to "webp"
            else -> null
        }
    }

    /**
     * Cleans an HTML fragment/document into an XHTML body fragment. [resolveImage] maps an <img src> (or recindex)
     * to a resource path inside the EPUB, or null to drop the image. Links that point inside the source book are kept
     * as plain text (their targets do not survive the conversion).
     */
    fun clean(html: String, resolveImage: (Element) -> String?): String {
        val doc = Jsoup.parse(html)
        doc.select("script,style,iframe,object,embed,form,input,button,head,link,meta,title").remove()
        doc.select("img").forEach { img ->
            val p = resolveImage(img)
            if (p == null) img.remove() else {
                val alt = img.attr("alt")
                img.clearAttributes(); img.attr("src", p); img.attr("alt", alt)
            }
        }
        doc.select("a").forEach { a ->
            val href = a.attr("href")
            if (href.startsWith("http://") || href.startsWith("https://") || href.startsWith("mailto:")) { a.clearAttributes(); a.attr("href", href) }
            else a.unwrap()
        }
        // MOBI-specific tags and attributes
        doc.select("mbp|pagebreak, mbp|nu, mbp|section, mbp|frameset, mbp|slave-frame").unwrap()
        doc.getAllElements().forEach { e ->
            val keep = e.attributes().asList().filter { it.key in setOf("src", "alt", "href", "dir", "lang", "colspan", "rowspan") || (it.key == "id" && e.tagName() != "body") }
            val align = e.attr("align").lowercase()
            e.clearAttributes()
            keep.forEach { e.attr(it.key, it.value) }
            if (align in setOf("center", "right", "left", "justify")) e.attr("style", "text-align:$align")
            when (e.tagName().lowercase()) {
                "font" -> e.tagName("span")
                "center" -> { e.tagName("div"); e.attr("style", "text-align:center") }
                "big" -> e.tagName("strong")
                "u", "b", "i", "em", "strong", "p", "div", "span", "br", "hr", "img", "a", "h1", "h2", "h3", "h4", "h5", "h6",
                "ul", "ol", "li", "blockquote", "table", "tr", "td", "th", "tbody", "thead", "sup", "sub", "pre", "code", "small",
                "html", "body", "dl", "dt", "dd", "section", "figure", "figcaption", "s", "del", "ins", "cite", "q", "abbr" -> Unit
                else -> if (e.tagName().contains(':') || e.tagName() !in setOf("#root")) e.tagName("span")
            }
        }
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml).escapeMode(Entities.EscapeMode.xhtml).prettyPrint(false).charset("UTF-8")
        return doc.body().html()
    }

    fun plain(xhtml: String): String = Jsoup.parse(xhtml).text()

    /** First heading text, for chapter titles. */
    fun firstHeading(xhtml: String): String? = Jsoup.parse(xhtml).selectFirst("h1,h2,h3")?.text()?.trim()?.takeIf { it.isNotBlank() && it.length < 140 }

    /** Splits a list of cleaned bodies into chapters, merging tiny pieces (cover pages, blank breaks) into the next one. */
    fun chapters(bodies: List<String>, fallbackTitle: String): List<Chapter> {
        val out = mutableListOf<Chapter>()
        val pending = StringBuilder()
        bodies.forEachIndexed { idx, body ->
            pending.append(body).append('\n')
            val text = plain(pending.toString())
            val hasImage = pending.contains("<img")
            if (text.length >= 200 || idx == bodies.lastIndex || (hasImage && text.isBlank() && out.isEmpty())) {
                val html = pending.toString()
                if (Text.esc(text).isNotBlank() || hasImage) out += Chapter(firstHeading(html) ?: if (out.isEmpty()) fallbackTitle else "${out.size + 1}", html)
                pending.clear()
            }
        }
        return out
    }

    /** Very small resource registry so the same image is stored once. */
    class Images {
        val resources = mutableListOf<Resource>()
        private val byKey = HashMap<String, String>()
        fun add(key: String, bytes: ByteArray?): String? {
            byKey[key]?.let { return it }
            val b = bytes ?: return null
            val (mt, ext) = imageType(b) ?: if (key.endsWith(".svg", true)) ("image/svg+xml" to "svg") else return null
            val p = "img/i${resources.size}.$ext"
            resources += Resource(p, mt, b); byKey[key] = p
            return p
        }
    }
}
