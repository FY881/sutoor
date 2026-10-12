package app.sutoor.reader.convert

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/** Formats Sutoor converts on-device to EPUB (so highlights, TTS, themes and search work the same everywhere). */
enum class SourceFormat(vararg val extensions: String) {
    TXT("txt", "text", "log"), MARKDOWN("md", "markdown"), HTML("html", "htm", "xhtml"),
    FB2("fb2"), FB2ZIP("fb2.zip", "fbz"), DOCX("docx"), ODT("odt");

    companion object {
        fun of(fileName: String): SourceFormat? {
            val n = fileName.lowercase()
            if (n.endsWith(".fb2.zip")) return FB2ZIP
            val ext = n.substringAfterLast('.', "")
            return entries.firstOrNull { ext in it.extensions }
        }
    }
}

object Converters {

    fun convert(format: SourceFormat, bytes: ByteArray, fileName: String): BookContent {
        val baseTitle = fileName.substringBeforeLast('.').removeSuffix(".fb2").replace('_', ' ').trim()
        return when (format) {
            SourceFormat.TXT -> txt(Text.decode(bytes), baseTitle)
            SourceFormat.MARKDOWN -> markdown(Text.decode(bytes), baseTitle)
            SourceFormat.HTML -> html(Text.decode(bytes), baseTitle)
            SourceFormat.FB2 -> fb2(bytes, baseTitle)
            SourceFormat.FB2ZIP -> fb2(firstZipEntry(bytes) { it.lowercase().endsWith(".fb2") } ?: bytes, baseTitle)
            SourceFormat.DOCX -> docx(bytes, baseTitle)
            SourceFormat.ODT -> odt(bytes, baseTitle)
        }
    }

    // ---------------------------------------------------------------- TXT
    private val headingRx = Regex(
        "^\\s*((الفصل|الباب|الجزء|فصل|باب|المقدمة|مقدمة|الخاتمة|chapter|part|prologue|epilogue)(?![\\p{L}\\p{N}]).{0,60}|[*#=]{3,}.*)$",
        RegexOption.IGNORE_CASE,
    )

    fun txt(text: String, title: String): BookContent {
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        // [track-a] leading/trailing blank lines must not make a one-paragraph-per-line file look blank-separated
        val lines = normalized.split('\n').dropWhile { it.isBlank() }.dropLastWhile { it.isBlank() }
        val blankRatio = lines.count { it.isBlank() }.toDouble() / maxOf(1, lines.size)
        // Paragraphs: blank-line separated when the file uses blank lines, else one per line.
        val paragraphs = mutableListOf<String>()
        if (blankRatio > 0.15) {
            val cur = StringBuilder()
            for (l in lines) {
                if (l.isBlank()) { if (cur.isNotBlank()) paragraphs += cur.toString().trim(); cur.clear() } else { if (cur.isNotEmpty()) cur.append(' '); cur.append(l.trim()) }
            }
            if (cur.isNotBlank()) paragraphs += cur.toString().trim()
        } else lines.filter { it.isNotBlank() }.mapTo(paragraphs) { it.trim() }

        val chapters = mutableListOf<Chapter>()
        var curTitle = title
        var buf = mutableListOf<String>()
        var size = 0
        fun flush(nextTitle: String?) {
            if (buf.isNotEmpty()) chapters += Chapter(curTitle, Text.paragraphsToHtml(buf))
            buf = mutableListOf(); size = 0
            if (nextTitle != null) curTitle = nextTitle
        }
        for (p in paragraphs) {
            if (p.length <= 70 && headingRx.matches(p)) {
                flush(p.trim('*', '#', '=', ' '))
                continue
            }
            buf += p; size += p.length
            if (size > 40_000) { // keep chapters small for fast pagination
                val t = curTitle
                flush(null); curTitle = "$t (${chapters.size + 1})"
            }
        }
        flush(null)
        // headings: emit as h2 at chapter start
        val withHeads = chapters.map { if (it.title != title) it.copy(bodyHtml = "<h2>${Text.esc(it.title)}</h2>\n" + it.bodyHtml) else it }
        return BookContent(title, null, Text.guessLanguage(text), withHeads)
    }

    // ---------------------------------------------------------------- Markdown (CommonMark subset)
    fun markdown(text: String, title: String): BookContent {
        val lines = text.replace("\r\n", "\n").split('\n')
        val chapters = mutableListOf<Chapter>()
        var curTitle = title
        val out = StringBuilder()
        var inCode = false
        var listOpen: String? = null
        val para = mutableListOf<String>()
        fun closePara() { if (para.isNotEmpty()) { out.append("<p>").append(inline(para.joinToString(" "))).append("</p>\n"); para.clear() } }
        fun closeList() { listOpen?.let { out.append("</$it>\n") }; listOpen = null }
        fun flushChapter(next: String) {
            closePara(); closeList()
            if (out.isNotBlank()) chapters += Chapter(curTitle, out.toString())
            out.clear(); curTitle = next
        }
        for (raw in lines) {
            val l = raw.trimEnd()
            if (l.trimStart().startsWith("```")) {
                closePara(); closeList()
                out.append(if (inCode) "</code></pre>\n" else "<pre><code>"); inCode = !inCode; continue
            }
            if (inCode) { out.append(Text.esc(raw)).append('\n'); continue }
            val h = Regex("^(#{1,6})\\s+(.*)$").find(l)
            when {
                h != null -> {
                    val level = h.groupValues[1].length
                    val t = h.groupValues[2].trim().trimEnd('#').trim()
                    if (level <= 2 && (out.isNotBlank() || para.isNotEmpty())) flushChapter(t) else { closePara(); closeList(); if (level <= 2) curTitle = t }
                    out.append("<h$level>").append(inline(t)).append("</h$level>\n")
                }
                l.isBlank() -> { closePara(); closeList() }
                Regex("^\\s*[-*+]\\s+").containsMatchIn(l) -> {
                    closePara(); if (listOpen != "ul") { closeList(); out.append("<ul>\n"); listOpen = "ul" }
                    out.append("<li>").append(inline(l.replace(Regex("^\\s*[-*+]\\s+"), ""))).append("</li>\n")
                }
                Regex("^\\s*\\d+[.)]\\s+").containsMatchIn(l) -> {
                    closePara(); if (listOpen != "ol") { closeList(); out.append("<ol>\n"); listOpen = "ol" }
                    out.append("<li>").append(inline(l.replace(Regex("^\\s*\\d+[.)]\\s+"), ""))).append("</li>\n")
                }
                l.startsWith(">") -> { closePara(); closeList(); out.append("<blockquote><p>").append(inline(l.trimStart('>', ' '))).append("</p></blockquote>\n") }
                Regex("^\\s*([-*_])\\s*(\\1\\s*){2,}$").matches(l) -> { closePara(); closeList(); out.append("<hr/>\n") }
                else -> para += l.trim()
            }
        }
        if (inCode) out.append("</code></pre>\n")
        flushChapter("")
        return BookContent(title, null, Text.guessLanguage(text), chapters)
    }

    private fun inline(s: String): String {
        var t = Text.esc(s)
        t = t.replace(Regex("`([^`]+)`"), "<code>$1</code>")
        t = t.replace(Regex("\\*\\*([^*]+)\\*\\*|__([^_]+)__")) { "<strong>${it.groupValues[1].ifEmpty { it.groupValues[2] }}</strong>" }
        t = t.replace(Regex("(?<![*\\w])\\*([^*]+)\\*(?!\\*)|(?<![_\\w])_([^_]+)_(?!_)")) { "<em>${it.groupValues[1].ifEmpty { it.groupValues[2] }}</em>" }
        t = t.replace(Regex("!\\[([^\\]]*)\\]\\([^)]*\\)"), "$1")
        t = t.replace(Regex("\\[([^\\]]+)\\]\\(([^)\\s]+)[^)]*\\)"), "<a href=\"$2\">$1</a>")
        return t
    }

    // ---------------------------------------------------------------- HTML
    fun html(text: String, title: String): BookContent {
        val t = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(text)?.groupValues?.get(1)?.trim()
        var body = Regex("<body[^>]*>(.*)</body>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(text)?.groupValues?.get(1) ?: text
        body = body.replace(Regex("<(script|style|iframe|object|embed)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
        // Make it well-formed enough for XHTML: re-serialize via a tolerant pass
        val plain = Regex("<[^>]+>").replace(body, " ")
        val xhtml = HtmlToXhtml.convert(body)
        val name = t?.takeIf { it.isNotBlank() } ?: title
        return BookContent(name, null, Text.guessLanguage(plain), listOf(Chapter(name, xhtml)))
    }

    // ---------------------------------------------------------------- FB2
    fun fb2(bytes: ByteArray, fallbackTitle: String): BookContent {
        val doc = parseXml(bytes)
        val root = doc.documentElement
        val titleInfo = root.child("description")?.child("title-info")
        val title = titleInfo?.child("book-title")?.textContent?.trim().orEmpty().ifBlank { fallbackTitle }
        val author = titleInfo?.children("author")?.joinToString("، ") { a ->
            listOfNotNull(a.child("first-name")?.textContent, a.child("middle-name")?.textContent, a.child("last-name")?.textContent)
                .joinToString(" ") { it.trim() }.ifBlank { a.child("nickname")?.textContent?.trim().orEmpty() }
        }?.takeIf { it.isNotBlank() }
        val lang = titleInfo?.child("lang")?.textContent?.trim()?.takeIf { it.isNotBlank() }

        val resources = mutableListOf<Resource>()
        val imageMap = mutableMapOf<String, String>()
        root.children("binary").forEachIndexed { i, b ->
            val id = b.getAttribute("id"); val ct = b.getAttribute("content-type").ifBlank { "image/jpeg" }
            val ext = when { ct.contains("png") -> "png"; ct.contains("gif") -> "gif"; else -> "jpg" }
            runCatching { Base64.getMimeDecoder().decode(b.textContent.trim()) }.getOrNull()?.let {
                val p = "img/b$i.$ext"; resources += Resource(p, ct, it); imageMap[id] = p
            }
        }
        val chapters = mutableListOf<Chapter>()
        val bodies = root.children("body")
        for (body in bodies) {
            val isNotes = body.getAttribute("name").lowercase().let { it == "notes" || it == "comments" }
            val sections = body.children("section")
            if (sections.isEmpty()) {
                chapters += Chapter(if (isNotes) "الحواشي" else title, Fb2Html(imageMap, isNotes).render(body))
            } else {
                val pre = StringBuilder()
                body.childNodesList().filterIsInstance<Element>().filter { it.localNameX() != "section" }.forEach { pre.append(Fb2Html(imageMap).renderNode(it)) }
                sections.forEachIndexed { idx, s ->
                    val st = s.child("title")?.textContent?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                        .ifBlank { if (isNotes) "الحواشي" else "${idx + 1}" }
                    val html = (if (idx == 0) pre.toString() else "") + (if (isNotes) Fb2Html(imageMap, true).renderNode(s) else Fb2Html(imageMap).render(s))
                    chapters += Chapter(st, html)
                }
            }
        }
        val sample = chapters.joinToString(" ") { it.bodyHtml.take(3000) }
        return BookContent(title, author, lang ?: Text.guessLanguage(sample.replace(Regex("<[^>]+>"), " ")), NoteLinks.resolve(chapters), resources)
    }

    private class Fb2Html(val images: Map<String, String>, val notes: Boolean = false) {
        fun render(e: Element): String = buildString { e.childNodesList().forEach { append(renderNode(it)) } }
        fun renderNode(n: Node): String = when (n) {
            is Element -> {
                val inner = { render(n) }
                when (n.localNameX()) {
                    "section" -> if (notes) "<aside epub:type=\"footnote\"${idAttr(n)}>${inner()}</aside>" else "<section${idAttr(n)}>${inner()}</section>"
                    "title" -> "<h2>${inner()}</h2>"
                    "subtitle" -> "<p class=\"subtitle\">${inner()}</p>"
                    "p" -> "<p${idAttr(n)}>${inner()}</p>"
                    "v" -> "<p class=\"v\">${inner()}</p>"
                    "stanza" -> "<div class=\"stanza\">${inner()}</div><br/>"
                    "poem" -> "<div class=\"poem\">${inner()}</div>"
                    "epigraph", "cite" -> "<blockquote class=\"epigraph\">${inner()}</blockquote>"
                    "text-author" -> "<p style=\"text-align:end\"><em>${inner()}</em></p>"
                    "emphasis" -> "<em>${inner()}</em>"
                    "strong" -> "<strong>${inner()}</strong>"
                    "strikethrough" -> "<del>${inner()}</del>"
                    "sup" -> "<sup>${inner()}</sup>"; "sub" -> "<sub>${inner()}</sub>"
                    "code" -> "<code>${inner()}</code>"
                    "empty-line" -> "<br/>"
                    "a" -> {
                        val href = n.attributes?.let { a -> (0 until a.length).map { a.item(it) }.firstOrNull { it.nodeName.endsWith("href") }?.nodeValue }.orEmpty()
                        val type = n.getAttribute("type")
                        val target = if (href.startsWith("#")) "" else href
                        // [integrator] #25: FB2 note links become EPUB3 noterefs (resolved to the notes chapter file below)
                        if (type == "note") (if (href.startsWith("#") && href.length > 1) "<a epub:type=\"noteref\" href=\"#${NoteLinks.MARK}${Text.esc(href.removePrefix("#"))}\"><sup>${inner()}</sup></a>" else "<sup>${inner()}</sup>") else if (target.isNotEmpty()) "<a href=\"${Text.esc(target)}\">${inner()}</a>" else inner()
                    }
                    "image" -> {
                        val href = n.attributes?.let { a -> (0 until a.length).map { a.item(it) }.firstOrNull { it.nodeName.endsWith("href") }?.nodeValue }.orEmpty().removePrefix("#")
                        images[href]?.let { "<div style=\"text-align:center\"><img src=\"$it\" alt=\"\"/></div>" } ?: ""
                    }
                    "table" -> "<table>${inner()}</table>"; "tr" -> "<tr>${inner()}</tr>"; "td" -> "<td>${inner()}</td>"; "th" -> "<th>${inner()}</th>"
                    else -> inner()
                }
            }
            else -> if (n.nodeType == Node.TEXT_NODE || n.nodeType == Node.CDATA_SECTION_NODE) Text.esc(n.nodeValue ?: "") else ""
        }
        private fun idAttr(e: Element) = e.getAttribute("id").takeIf { it.isNotBlank() }?.let { " id=\"${Text.esc(it)}\"" } ?: ""
    }

    // ---------------------------------------------------------------- DOCX
    fun docx(bytes: ByteArray, fallbackTitle: String): BookContent {
        val files = unzipAll(bytes)
        val docXml = files["word/document.xml"] ?: error("Not a DOCX file")
        val doc = parseXml(docXml)
        val rels = files["word/_rels/document.xml.rels"]?.let { parseXml(it) }
        val relMap = mutableMapOf<String, String>()
        rels?.documentElement?.children("Relationship")?.forEach { relMap[it.getAttribute("Id")] = it.getAttribute("Target") }
        val styles = files["word/styles.xml"]?.let { parseXml(it) }
        val headingStyles = mutableMapOf<String, Int>()
        styles?.documentElement?.children("style")?.forEach { s ->
            val id = s.getAttribute("w:styleId").ifBlank { s.attr("styleId") }
            val name = s.child("name")?.attr("val").orEmpty().lowercase()
            val lvl = Regex("heading\\s*(\\d)").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: if (name == "title") 1 else null
            if (lvl != null) headingStyles[id] = lvl
        }
        val core = files["docProps/core.xml"]?.let { runCatching { parseXml(it) }.getOrNull() }
        val title = core?.documentElement?.child("title")?.textContent?.trim().orEmpty().ifBlank { fallbackTitle }
        val author = core?.documentElement?.child("creator")?.textContent?.trim()?.takeIf { it.isNotBlank() }

        val resources = mutableListOf<Resource>()
        val imgPaths = mutableMapOf<String, String>()
        fun image(rid: String): String? = imgPaths.getOrPut(rid) {
            val target = relMap[rid] ?: return null
            val path = "word/" + target.removePrefix("/word/").removePrefix("./")
            val data = files[path] ?: files[target.removePrefix("/")] ?: return null
            val ext = path.substringAfterLast('.').lowercase()
            val mt = when (ext) { "png" -> "image/png"; "gif" -> "image/gif"; "svg" -> "image/svg+xml"; "jpg", "jpeg" -> "image/jpeg"; else -> return null }
            val p = "img/d${imgPaths.size}.$ext"; resources += Resource(p, mt, data); p
        }

        val body = doc.documentElement.child("body") ?: return BookContent(title, author, "en", emptyList())
        val chapters = mutableListOf<Chapter>()
        var cur = StringBuilder(); var curTitle = title
        var plain = StringBuilder()
        val splitLevel = if (body.descendants("pStyle").any { headingStyles[it.attr("val")] == 1 }) 1 else 2

        val noteNums = mutableMapOf<String, Int>() // [integrator] #25 "fn2" → display number
        fun noteRef(key: String): String = (noteNums.getOrPut(key) { noteNums.size + 1 }).toString()
        fun runsHtml(p: Element): String = buildString {
            p.childNodesList().filterIsInstance<Element>().forEach { r ->
                when (r.localNameX()) {
                    "r" -> append(run(r, ::image, ::noteRef))
                    "hyperlink", "ins", "smartTag", "sdt", "sdtContent", "fldSimple" -> r.descendantsSelf("r").forEach { append(run(it, ::image, ::noteRef)) }
                }
            }
        }
        fun paragraph(p: Element) {
            val style = p.child("pPr")?.child("pStyle")?.attr("val").orEmpty()
            val level = headingStyles[style] ?: Regex("^(heading|Heading)(\\d)$").find(style)?.groupValues?.get(2)?.toIntOrNull()
            val bidi = p.child("pPr")?.child("bidi") != null
            val inner = runsHtml(p)
            val text = p.textContent
            plain.append(text).append(' ')
            val align = when (p.child("pPr")?.child("jc")?.attr("val")) { "center" -> " style=\"text-align:center\""; "right" -> if (bidi) "" else " style=\"text-align:right\""; "both" -> " style=\"text-align:justify\""; else -> "" }
            val dir = if (bidi) " dir=\"rtl\"" else ""
            if (level != null && text.isNotBlank()) {
                if (level <= splitLevel && cur.isNotBlank()) { chapters += Chapter(curTitle, cur.toString()); cur = StringBuilder() }
                if (level <= splitLevel) curTitle = text.trim()
                val h = level.coerceIn(1, 6)
                cur.append("<h$h$dir>$inner</h$h>\n")
            } else if (inner.isNotBlank()) cur.append("<p$dir$align>$inner</p>\n") else cur.append("<p><br/></p>\n")
        }
        for (el in body.childNodesList().filterIsInstance<Element>()) {
            when (el.localNameX()) {
                "p" -> paragraph(el)
                "tbl" -> {
                    cur.append("<table>")
                    el.children("tr").forEach { tr ->
                        cur.append("<tr>")
                        tr.children("tc").forEach { tc -> cur.append("<td>"); tc.children("p").forEach { cur.append("<p>").append(runsHtml(it)).append("</p>") }; cur.append("</td>") }
                        cur.append("</tr>")
                    }
                    cur.append("</table>\n")
                }
                "sdt" -> el.descendants("p").forEach { paragraph(it) }
            }
        }
        if (cur.isNotBlank()) chapters += Chapter(curTitle, cur.toString())
        // [integrator] #25: Word footnotes/endnotes → an EPUB3 notes chapter; references become noterefs (see run()).
        val lang = Text.guessLanguage(plain.toString())
        val notesHtml = StringBuilder()
        for ((file, tag, prefix) in listOf(Triple("word/footnotes.xml", "footnote", "fn"), Triple("word/endnotes.xml", "endnote", "en"))) {
            val x = files[file]?.let { runCatching { parseXml(it) }.getOrNull() } ?: continue
            x.documentElement.children(tag).forEach { n ->
                val t = n.attr("type")
                if (t == "separator" || t == "continuationSeparator" || t == "continuationNotice") return@forEach
                val id = n.attr("id"); val num = noteNums["$prefix$id"] ?: return@forEach
                val body = n.descendants("p").joinToString("") { p -> runsHtml(p).let { h -> if (h.isBlank()) "" else "<p>$h</p>" } }
                notesHtml.append("<aside epub:type=\"footnote\" id=\"$prefix$id\"><p><sup>$num</sup></p>$body</aside>\n")
            }
        }
        if (notesHtml.isNotEmpty()) chapters += Chapter(if (Text.isRtlLanguage(lang)) "الحواشي" else "Notes", notesHtml.toString())
        return BookContent(title, author, lang, NoteLinks.resolve(chapters), resources)
    }

    private fun run(r: Element, image: (String) -> String?, noteRef: ((String) -> String)? = null): String {
        val rPr = r.child("rPr")
        val b = rPr?.child("b")?.let { it.attr("val") != "0" && it.attr("val") != "false" } == true
        val i = rPr?.child("i")?.let { it.attr("val") != "0" && it.attr("val") != "false" } == true
        val u = rPr?.child("u")?.let { it.attr("val") != "none" } == true
        val va = rPr?.child("vertAlign")?.attr("val")
        val sb = StringBuilder()
        r.childNodesList().filterIsInstance<Element>().forEach { c ->
            when (c.localNameX()) {
                "t" -> sb.append(Text.esc(c.textContent))
                "tab" -> sb.append("&#160;&#160;&#160;&#160;")
                "br", "cr" -> sb.append("<br/>")
                "footnoteReference", "endnoteReference" -> if (noteRef != null) { // [integrator] #25
                    val key = (if (c.localNameX() == "footnoteReference") "fn" else "en") + c.attr("id")
                    sb.append("<a epub:type=\"noteref\" href=\"#${NoteLinks.MARK}$key\"><sup>${noteRef(key)}</sup></a>")
                }
                "drawing", "pict" -> c.descendants("blip").forEach { blip ->
                    val rid = blip.attr("embed"); image(rid)?.let { sb.append("<img src=\"$it\" alt=\"\"/>") }
                }
            }
        }
        var s = sb.toString()
        if (s.isEmpty()) return ""
        if (va == "superscript") s = "<sup>$s</sup>" else if (va == "subscript") s = "<sub>$s</sub>"
        if (u) s = "<u>$s</u>"; if (i) s = "<em>$s</em>"; if (b) s = "<strong>$s</strong>"
        return s
    }

    // ---------------------------------------------------------------- ODT
    fun odt(bytes: ByteArray, fallbackTitle: String): BookContent {
        val files = unzipAll(bytes)
        val content = parseXml(files["content.xml"] ?: error("Not an ODT file"))
        val meta = files["meta.xml"]?.let { runCatching { parseXml(it) }.getOrNull() }
        val title = meta?.documentElement?.descendants("title")?.firstOrNull()?.textContent?.trim().orEmpty().ifBlank { fallbackTitle }
        val author = meta?.documentElement?.descendants("initial-creator")?.firstOrNull()?.textContent?.trim()?.takeIf { it.isNotBlank() }
            ?: meta?.documentElement?.descendants("creator")?.firstOrNull()?.textContent?.trim()?.takeIf { it.isNotBlank() }
        val resources = mutableListOf<Resource>()
        val text = content.documentElement.descendants("text").firstOrNull() ?: return BookContent(title, author, "en", emptyList())
        val chapters = mutableListOf<Chapter>()
        var cur = StringBuilder(); var curTitle = title
        val plain = StringBuilder()

        fun inline(n: Node): String = when (n) {
            is Element -> when (n.localNameX()) {
                "span", "a" -> n.childNodesList().joinToString("") { inline(it) }
                "s" -> "&#160;".repeat(n.attr("c").toIntOrNull() ?: 1)
                "tab" -> "&#160;&#160;&#160;&#160;"
                "line-break" -> "<br/>"
                "frame" -> n.descendants("image").joinToString("") { img ->
                    val href = img.attr("href"); val data = files[href]
                    if (data == null) "" else {
                        val ext = href.substringAfterLast('.').lowercase()
                        val mt = when (ext) { "png" -> "image/png"; "gif" -> "image/gif"; "jpg", "jpeg" -> "image/jpeg"; else -> null }
                        if (mt == null) "" else { val p = "img/o${resources.size}.$ext"; resources += Resource(p, mt, data); "<img src=\"$p\" alt=\"\"/>" }
                    }
                }
                "note" -> n.child("note-citation")?.let { "<sup>${Text.esc(it.textContent)}</sup>" } ?: ""
                else -> n.childNodesList().joinToString("") { inline(it) }
            }
            else -> if (n.nodeType == Node.TEXT_NODE) Text.esc(n.nodeValue ?: "") else ""
        }
        fun block(e: Element) {
            when (e.localNameX()) {
                "h" -> {
                    val lvl = e.attr("outline-level").toIntOrNull() ?: 1
                    val t = e.textContent.trim(); plain.append(t).append(' ')
                    if (lvl <= 1 && cur.isNotBlank()) { chapters += Chapter(curTitle, cur.toString()); cur = StringBuilder() }
                    if (lvl <= 1) curTitle = t
                    cur.append("<h${lvl.coerceIn(1, 6)}>${e.childNodesList().joinToString("") { inline(it) }}</h${lvl.coerceIn(1, 6)}>\n")
                }
                "p" -> { plain.append(e.textContent).append(' '); val i = e.childNodesList().joinToString("") { inline(it) }; cur.append(if (i.isBlank()) "<p><br/></p>\n" else "<p>$i</p>\n") }
                "list" -> { cur.append("<ul>"); e.children("list-item").forEach { li -> cur.append("<li>"); li.childNodesList().filterIsInstance<Element>().forEach { c -> if (c.localNameX() == "p") cur.append(c.childNodesList().joinToString("") { inline(it) }) else block(c) }; cur.append("</li>") }; cur.append("</ul>\n") }
                "table" -> { cur.append("<table>"); e.descendants("table-row").forEach { tr -> cur.append("<tr>"); tr.children("table-cell").forEach { tc -> cur.append("<td>"); tc.children("p").forEach { cur.append("<p>").append(it.childNodesList().joinToString("") { n -> inline(n) }).append("</p>") }; cur.append("</td>") }; cur.append("</tr>") }; cur.append("</table>\n") }
                "section" -> e.childNodesList().filterIsInstance<Element>().forEach { block(it) }
            }
        }
        text.childNodesList().filterIsInstance<Element>().forEach { block(it) }
        if (cur.isNotBlank()) chapters += Chapter(curTitle, cur.toString())
        // [integrator] #25: Word footnotes/endnotes → an EPUB3 notes chapter; references become noterefs (see run()).
        val lang = Text.guessLanguage(plain.toString())
        val notesHtml = StringBuilder()
        for ((file, tag, prefix) in listOf(Triple("word/footnotes.xml", "footnote", "fn"), Triple("word/endnotes.xml", "endnote", "en"))) {
            val x = files[file]?.let { runCatching { parseXml(it) }.getOrNull() } ?: continue
            x.documentElement.children(tag).forEach { n ->
                val t = n.attr("type")
                if (t == "separator" || t == "continuationSeparator" || t == "continuationNotice") return@forEach
                val id = n.attr("id"); val num = noteNums["$prefix$id"] ?: return@forEach
                val body = n.descendants("p").joinToString("") { p -> runsHtml(p).let { h -> if (h.isBlank()) "" else "<p>$h</p>" } }
                notesHtml.append("<aside epub:type=\"footnote\" id=\"$prefix$id\"><p><sup>$num</sup></p>$body</aside>\n")
            }
        }
        if (notesHtml.isNotEmpty()) chapters += Chapter(if (Text.isRtlLanguage(lang)) "الحواشي" else "Notes", notesHtml.toString())
        return BookContent(title, author, lang, NoteLinks.resolve(chapters), resources)
    }

    // ---------------------------------------------------------------- helpers
    fun parseXml(bytes: ByteArray): Document {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", false) }
        runCatching { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        f.isExpandEntityReferences = false
        return f.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    fun unzipAll(bytes: ByteArray): Map<String, ByteArray> {
        val m = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) m[e.name] = z.readBytes() }
        }
        return m
    }

    fun firstZipEntry(bytes: ByteArray, accept: (String) -> Boolean): ByteArray? {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory && accept(e.name)) return z.readBytes() }
        }
        return null
    }
}

// DOM helpers (namespace-agnostic by local name)
internal fun Node.localNameX(): String = (localName ?: nodeName).substringAfter(':')
internal fun Node.childNodesList(): List<Node> = (0 until childNodes.length).map { childNodes.item(it) }
internal fun Element.children(name: String): List<Element> = childNodesList().filterIsInstance<Element>().filter { it.localNameX() == name }
internal fun Element.child(name: String): Element? = children(name).firstOrNull()
internal fun Element.descendants(name: String): List<Element> {
    val nl = getElementsByTagNameNS("*", name)
    val r = (0 until nl.length).map { nl.item(it) as Element }
    if (r.isNotEmpty()) return r
    val nl2 = getElementsByTagName("*")
    return (0 until nl2.length).map { nl2.item(it) as Element }.filter { it.localNameX() == name }
}
internal fun Element.descendantsSelf(name: String): List<Element> = if (localNameX() == name) listOf(this) else descendants(name)
internal fun Element.attr(local: String): String {
    val a = attributes ?: return ""
    for (i in 0 until a.length) { val n = a.item(i); if ((n.localName ?: n.nodeName).substringAfter(':') == local) return n.nodeValue ?: "" }
    return ""
}


/** [integrator] #25 resolves note links across chapter files: `#@note:ID` → `chK.xhtml#ID` (EpubWriter names chapters ch0…chN). */
object NoteLinks {
    const val MARK = "@note:"
    fun resolve(chapters: List<Chapter>): List<Chapter> {
        if (chapters.none { it.bodyHtml.contains(MARK) }) return chapters
        val where = HashMap<String, Int>()
        val idRe = Regex("\\bid=\"([^\"]+)\"")
        chapters.forEachIndexed { i, ch -> idRe.findAll(ch.bodyHtml).forEach { where.putIfAbsent(it.groupValues[1], i) } }
        val ref = Regex("href=\"#" + Regex.escape(MARK) + "([^\"]*)\"")
        return chapters.map { ch ->
            if (!ch.bodyHtml.contains(MARK)) ch
            else ch.copy(bodyHtml = ref.replace(ch.bodyHtml) { m ->
                val id = m.groupValues[1]
                val k = where[id]
                if (k == null) "href=\"#$id\"" else "href=\"ch$k.xhtml#$id\""
            })
        }
    }
}
