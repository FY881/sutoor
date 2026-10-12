package app.sutoor.reader.formats

import app.sutoor.reader.convert.BookContent
import app.sutoor.reader.convert.Chapter
import app.sutoor.reader.convert.Converters
import app.sutoor.reader.convert.Text
import app.sutoor.reader.convert.attr
import app.sutoor.reader.convert.child
import app.sutoor.reader.convert.childNodesList
import app.sutoor.reader.convert.children
import app.sutoor.reader.convert.localNameX
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * [track-a] FB3 (#52): an OPC zip (like DOCX) with fb3/description.xml + fb3/body.xml and images linked through
 * fb3/_rels/body.xml.rels. Rendered with the same element vocabulary as FB2 (section/title/p/strong/em/epigraph/poem…).
 */
object Fb3 {

    fun isFb3(files: Collection<String>) = files.any { it.endsWith("body.xml") } && files.any { it.endsWith("description.xml") }

    fun convert(bytes: ByteArray, fallbackTitle: String): BookContent {
        val files = Converters.unzipAll(bytes)
        val bodyPath = files.keys.filter { it.endsWith("body.xml") && "_rels" !in it }.minByOrNull { it.length } ?: throw FormatRouter.Unsupported("corrupt")
        val descPath = files.keys.firstOrNull { it.endsWith("description.xml") && "_rels" !in it }

        var title = fallbackTitle; var author: String? = null; var lang: String? = null
        descPath?.let { p ->
            val d = Converters.parseXml(files.getValue(p)).documentElement
            d.child("title")?.child("main")?.textContent?.trim()?.takeIf { it.isNotBlank() }?.let { title = it }
            author = d.child("fb3-relations")?.children("subject")?.filter { it.getAttribute("link") == "author" }
                ?.joinToString("، ") { s ->
                    s.child("title")?.child("main")?.textContent?.trim()
                        ?: listOfNotNull(s.child("first-name")?.textContent, s.child("last-name")?.textContent).joinToString(" ") { it.trim() }
                }?.takeIf { it.isNotBlank() }
            lang = d.child("lang")?.textContent?.trim()?.takeIf { it.isNotBlank() }
        }

        // images: rId → resource path
        val bodyDir = bodyPath.substringBeforeLast('/', "")
        val relsPath = (if (bodyDir.isEmpty()) "" else "$bodyDir/") + "_rels/" + bodyPath.substringAfterLast('/') + ".rels"
        val imgs = HtmlBook.Images()
        val rels = HashMap<String, String>()
        files[relsPath]?.let { r ->
            Converters.parseXml(r).documentElement.children("Relationship").forEach { e ->
                val target = resolve(bodyDir, e.getAttribute("Target"))
                files[target]?.let { b -> imgs.add(target, b)?.let { rels[e.getAttribute("Id")] = it } }
            }
        }

        val body = Converters.parseXml(files.getValue(bodyPath)).documentElement
        val r = Render(rels)
        val chapters = mutableListOf<Chapter>()
        val sections = body.children("section")
        if (sections.isEmpty()) chapters += Chapter(title, r.render(body))
        else {
            val pre = body.childNodesList().filterIsInstance<Element>().filter { it.localNameX() != "section" }.joinToString("") { r.node(it) }
            sections.forEachIndexed { i, s ->
                val st = s.child("title")?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty().ifBlank { "${i + 1}" }
                chapters += Chapter(st, (if (i == 0) pre else "") + r.render(s))
            }
        }
        val sample = chapters.take(3).joinToString(" ") { it.bodyHtml.take(3000) }.replace(Regex("<[^>]+>"), " ")
        return BookContent(title, author, lang ?: Text.guessLanguage(sample), chapters, imgs.resources)
    }

    private fun resolve(dir: String, target: String): String {
        if (target.startsWith("/")) return target.trimStart('/')
        val parts = (if (dir.isEmpty()) emptyList() else dir.split('/')).toMutableList()
        target.split('/').forEach { if (it == "..") { if (parts.isNotEmpty()) parts.removeAt(parts.size - 1) } else if (it != ".") parts += it }
        return parts.joinToString("/")
    }

    private class Render(val images: Map<String, String>) {
        fun render(e: Element): String = buildString { e.childNodesList().forEach { append(node(it)) } }
        fun node(n: Node): String = when (n) {
            is Element -> {
                val inner = { render(n) }
                when (n.localNameX()) {
                    "section" -> "<section>${inner()}</section>"
                    "title" -> "<h2>${inner()}</h2>"
                    "subtitle" -> "<p class=\"subtitle\">${inner()}</p>"
                    "p" -> "<p>${inner()}</p>"
                    "br" -> "<br/>"
                    "ul" -> "<ul>${inner()}</ul>"; "ol" -> "<ol>${inner()}</ol>"; "li" -> "<li>${inner()}</li>"
                    "poem" -> "<div class=\"poem\">${inner()}</div>"; "stanza" -> "<div class=\"stanza\">${inner()}</div><br/>"
                    "epigraph", "blockquote" -> "<blockquote class=\"epigraph\">${inner()}</blockquote>"
                    "subscription", "text-author" -> "<p style=\"text-align:end\"><em>${inner()}</em></p>"
                    "em", "emphasis" -> "<em>${inner()}</em>"; "strong" -> "<strong>${inner()}</strong>"
                    "underline" -> "<u>${inner()}</u>"; "strikethrough" -> "<del>${inner()}</del>"
                    "sup" -> "<sup>${inner()}</sup>"; "sub" -> "<sub>${inner()}</sub>"; "code" -> "<code>${inner()}</code>"
                    "note" -> "<sup>${inner()}</sup>"
                    "img" -> images[n.attr("src")]?.let { "<div style=\"text-align:center\"><img src=\"$it\" alt=\"\"/></div>" } ?: ""
                    "table" -> "<table>${inner()}</table>"; "tr" -> "<tr>${inner()}</tr>"; "td" -> "<td>${inner()}</td>"; "th" -> "<th>${inner()}</th>"
                    "notes" -> "<section><h2>الحواشي</h2>${inner()}</section>"
                    else -> inner()
                }
            }
            else -> if (n.nodeType == Node.TEXT_NODE || n.nodeType == Node.CDATA_SECTION_NODE) Text.esc(n.nodeValue ?: "") else ""
        }
    }
}
