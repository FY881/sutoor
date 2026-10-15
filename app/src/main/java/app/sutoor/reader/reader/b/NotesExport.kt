package app.sutoor.reader.reader.b

import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Annotation
import app.sutoor.reader.data.DictWord
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * #88 #89 Notes export (pure, unit-tested). Free: TXT, Markdown, HTML. Plus: DOCX (built here as a real OOXML zip),
 * PDF (rendered on device by NotesPdf), Obsidian / Notion Markdown and Anki CSV.
 * Every quote carries its page reference ("p. 12" for fixed layout, "42%" otherwise) and, for Obsidian, a deep link
 * back into Sutoor (sutoor://open?book=<id>&ann=<id>).
 */
object NotesExport {

    enum class Format(val ext: String, val mime: String, val plus: Boolean) {
        TXT("txt", "text/plain", false), MD("md", "text/markdown", false), HTML("html", "text/html", false),
        PDF("pdf", "application/pdf", true), DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", true),
        OBSIDIAN("md", "text/markdown", true), NOTION("md", "text/markdown", true), ANKI("csv", "text/csv", true),
    }

    /**
     * Localized headings for the export (from string resources b_nx_* in all 17 UI languages; see ReaderB.exportLabels).
     * [page] and [note] are printf templates ("p. %1\$d", "Note: %1\$s"); [rtl] drives HTML dir / DOCX bidi / PDF direction.
     */
    data class Labels(
        val lang: String, val rtl: Boolean, val bookmarks: String, val note: String, val author: String, val openIn: String, val page: String,
    ) {
        fun pageRef(p: Int): String = if ('%' in page) runCatching { String.format(Locale.ROOT, page, p) }.getOrDefault("$page $p") else "$page $p"
        fun noteLine(n: String): String = if ('%' in note) runCatching { String.format(Locale.ROOT, note, n) }.getOrDefault("$note $n") else "$note $n"
        companion object {
            val AR = Labels("ar", true, "العلامات", "ملاحظة: %1\$s", "المؤلف", "افتح في سطور", "ص %1\$d")
            val EN = Labels("en", false, "Bookmarks", "Note: %1\$s", "Author", "Open in Sutoor", "p. %1\$d")
            fun of(ar: Boolean) = if (ar) AR else EN
        }
    }

    data class Doc(val bookId: Long, val title: String, val author: String?, val notes: List<Annotation>, val words: List<DictWord> = emptyList())

    /** Page number from a Readium locator JSON ("position":N), without org.json. */
    fun pageOf(locatorJson: String): Int? = Regex("\"position\"\\s*:\\s*(\\d+)").find(locatorJson)?.groupValues?.get(1)?.toIntOrNull()

    fun ref(a: Annotation, ar: Boolean): String = ref(a, Labels.of(ar))

    fun ref(a: Annotation, l: Labels): String {
        val p = pageOf(a.locator)
        return if (p != null && p > 0) l.pageRef(p) else "${(a.progression * 100).toInt()}%"
    }

    private fun quotes(d: Doc) = d.notes.filter { it.kind != AnnKind.BOOKMARK }.sortedBy { it.progression }
    private fun bookmarks(d: Doc) = d.notes.filter { it.kind == AnnKind.BOOKMARK }.sortedBy { it.progression }

    fun txt(d: Doc, ar: Boolean = true): String = txt(d, Labels.of(ar))

    fun txt(d: Doc, l: Labels): String = buildString {
        append(d.title).append('\n'); d.author?.let { append(it).append('\n') }; append("\n")
        quotes(d).forEach { a ->
            append("— ").append(ref(a, l)); a.chapter?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }; append('\n')
            a.text?.let { append("«").append(it.trim()).append("»\n") }
            a.note?.takeIf { it.isNotBlank() }?.let { append(l.noteLine(it.trim())).append('\n') }
            append('\n')
        }
        if (bookmarks(d).isNotEmpty()) {
            append(l.bookmarks).append('\n')
            bookmarks(d).forEach { append("• ").append(it.chapter ?: "").append(" (").append(ref(it, l)).append(")\n") }
        }
    }

    fun markdown(d: Doc, ar: Boolean = true): String = markdown(d, Labels.of(ar))

    fun markdown(d: Doc, l: Labels): String = buildString {
        append("# ").append(d.title).append("\n\n"); d.author?.let { append("_").append(it).append("_\n\n") }
        quotes(d).forEach { a ->
            append("> ").append(a.text.orEmpty().trim().replace("\n", "\n> ")).append("\n\n")
            append("— ").append(ref(a, l)); a.chapter?.takeIf { it.isNotBlank() }?.let { append(" · **").append(it).append("**") }; append("\n\n")
            a.note?.takeIf { it.isNotBlank() }?.let { append(it.trim()).append("\n\n") }
            append("---\n\n")
        }
        if (bookmarks(d).isNotEmpty()) {
            append("## ").append(l.bookmarks).append("\n\n")
            bookmarks(d).forEach { append("- 🔖 ").append(it.chapter ?: "").append(" (").append(ref(it, l)).append(")\n") }
        }
    }

    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun html(d: Doc, ar: Boolean = true): String = html(d, Labels.of(ar))

    fun html(d: Doc, l: Labels): String = buildString {
        val dir = if (l.rtl) "rtl" else "ltr"
        append("<!doctype html><html lang=\"").append(esc(l.lang)).append("\" dir=\"").append(dir).append("\"><head><meta charset=\"utf-8\"><title>")
        append(esc(d.title)).append("</title><style>body{font-family:'Noto Naskh Arabic',serif;max-width:46rem;margin:2rem auto;padding:0 1rem;line-height:1.8}")
        append("blockquote{border-inline-start:4px solid var(--c,#FFD54F);margin:0;padding:.4rem 1rem;background:#fafafa}.ref{color:#777;font-size:.9em}.note{margin:.4rem 0 1.4rem}</style></head><body>")
        append("<h1>").append(esc(d.title)).append("</h1>"); d.author?.let { append("<p><em>").append(esc(it)).append("</em></p>") }
        quotes(d).forEach { a ->
            append("<blockquote style=\"--c:#").append(String.format(Locale.ROOT, "%06X", a.color and 0xFFFFFF)).append("\">").append(esc(a.text.orEmpty().trim())).append("</blockquote>")
            append("<div class=\"ref\">").append(esc(ref(a, l))); a.chapter?.takeIf { it.isNotBlank() }?.let { append(" · ").append(esc(it)) }; append("</div>")
            a.note?.takeIf { it.isNotBlank() }?.let { append("<p class=\"note\">").append(esc(it.trim())).append("</p>") }
        }
        append("</body></html>")
    }

    private fun isoDate(ms: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    /** Obsidian: YAML front matter, one callout per quote with a block id and a deep link back to the page. */
    fun obsidian(d: Doc, ar: Boolean = true): String = obsidian(d, Labels.of(ar))

    fun obsidian(d: Doc, l: Labels): String = buildString {
        append("---\ntitle: \"").append(d.title.replace("\"", "'")).append("\"\n")
        d.author?.let { append("author: \"").append(it.replace("\"", "'")).append("\"\n") }
        append("source: sutoor\ntags: [book, sutoor]\n---\n\n# ").append(d.title).append("\n\n")
        quotes(d).forEach { a ->
            append("> [!quote] ").append(ref(a, l)); a.chapter?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }; append('\n')
            append("> ").append(a.text.orEmpty().trim().replace("\n", "\n> ")).append('\n')
            a.note?.takeIf { it.isNotBlank() }?.let { append(">\n> ").append(it.trim().replace("\n", "\n> ")).append('\n') }
            append("> [").append(l.openIn).append("](sutoor://open?book=").append(d.bookId).append("&ann=").append(a.id).append(")\n")
            append("^q").append(a.id).append("\n\n")
        }
    }

    /** Notion: plain Markdown that Notion's importer turns into quote + toggle blocks. */
    fun notion(d: Doc, ar: Boolean = true): String = notion(d, Labels.of(ar))

    fun notion(d: Doc, l: Labels): String = buildString {
        append("# ").append(d.title).append("\n\n"); d.author?.let { append("**").append(l.author).append(":** ").append(it).append("\n\n") }
        quotes(d).forEach { a ->
            append("> ").append(a.text.orEmpty().trim().replace("\n", " ")).append("\n\n")
            append("- ").append(ref(a, l)); a.chapter?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            append(" · ").append(isoDate(a.createdAt)).append('\n')
            a.note?.takeIf { it.isNotBlank() }?.let { append("    - ").append(it.trim().replace("\n", " ")).append('\n') }
            append('\n')
        }
    }

    private fun csv(s: String) = "\"" + s.replace("\"", "\"\"").replace("\r", " ").replace("\n", "<br>") + "\""

    /** Anki CSV: vocabulary (word ; context) plus quotes as cloze-free cards (quote ; reference + note). */
    fun anki(d: Doc, ar: Boolean = true): String = anki(d, Labels.of(ar))

    fun anki(d: Doc, l: Labels): String = buildString {
        append("#separator:Comma\n#html:true\n#columns:Front,Back,Tags\n")
        d.words.forEach { w -> append(csv(w.word)).append(',').append(csv(w.context.orEmpty())).append(',').append(csv("sutoor vocab")).append('\n') }
        quotes(d).forEach { a ->
            val back = buildString { append(d.title).append(" · ").append(ref(a, l)); a.note?.takeIf { it.isNotBlank() }?.let { append("<br>").append(it.trim()) } }
            append(csv(a.text.orEmpty().trim())).append(',').append(csv(back)).append(',').append(csv("sutoor quote")).append('\n')
        }
    }

    /** DOCX (OOXML) with right-to-left paragraphs when [ar]. */
    fun docx(d: Doc, ar: Boolean = true): ByteArray = docx(d, Labels.of(ar))

    fun docx(d: Doc, l: Labels): ByteArray {
        fun x(s: String) = esc(s).replace("'", "&apos;")
        fun para(text: String, style: String? = null, italic: Boolean = false, color: String? = null): String = buildString {
            append("<w:p><w:pPr>"); style?.let { append("<w:pStyle w:val=\"").append(it).append("\"/>") }
            if (l.rtl) append("<w:bidi/>"); append("</w:pPr><w:r><w:rPr>"); if (l.rtl) append("<w:rtl/>")
            if (italic) append("<w:i/>"); color?.let { append("<w:color w:val=\"").append(it).append("\"/>") }
            append("</w:rPr><w:t xml:space=\"preserve\">").append(x(text)).append("</w:t></w:r></w:p>")
        }
        val body = buildString {
            append(para(d.title, "Title")); d.author?.let { append(para(it, italic = true)) }
            quotes(d).forEach { a ->
                append(para("«" + a.text.orEmpty().trim() + "»", "Quote"))
                append(para(ref(a, l) + (a.chapter?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), color = "777777"))
                a.note?.takeIf { it.isNotBlank() }?.let { append(para(it.trim())) }
            }
        }
        val document = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>$body<w:sectPr/></w:body></w:document>"
        val styles = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><w:styles xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">" +
            "<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Arial\" w:hAnsi=\"Arial\" w:cs=\"Arial\"/><w:sz w:val=\"24\"/><w:szCs w:val=\"24\"/></w:rPr></w:rPrDefault></w:docDefaults>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Title\"><w:name w:val=\"Title\"/><w:rPr><w:b/><w:sz w:val=\"40\"/><w:szCs w:val=\"40\"/></w:rPr></w:style>" +
            "<w:style w:type=\"paragraph\" w:styleId=\"Quote\"><w:name w:val=\"Quote\"/><w:pPr><w:spacing w:before=\"240\"/><w:ind w:start=\"360\"/></w:pPr><w:rPr><w:sz w:val=\"26\"/><w:szCs w:val=\"26\"/></w:rPr></w:style></w:styles>"
        val types = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">" +
            "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/>" +
            "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>" +
            "<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/></Types>"
        val rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>"
        val docRels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>"
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            fun put(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", types); put("_rels/.rels", rels); put("word/document.xml", document); put("word/_rels/document.xml.rels", docRels); put("word/styles.xml", styles)
        }
        return bos.toByteArray()
    }

    fun text(f: Format, d: Doc, ar: Boolean): String? = text(f, d, Labels.of(ar))

    fun text(f: Format, d: Doc, l: Labels): String? = when (f) {
        Format.TXT -> txt(d, l); Format.MD -> markdown(d, l); Format.HTML -> html(d, l); Format.OBSIDIAN -> obsidian(d, l)
        Format.NOTION -> notion(d, l); Format.ANKI -> anki(d, l); Format.PDF, Format.DOCX -> null
    }

    /** File name safe on every file system. */
    fun fileName(title: String, f: Format): String {
        val base = title.replace(Regex("[\\\\/:*?\"<>|\\n\\r\\t]"), " ").trim().take(60).ifBlank { "sutoor-notes" }
        val suffix = when (f) { Format.OBSIDIAN -> " (Obsidian)"; Format.NOTION -> " (Notion)"; Format.ANKI -> " (Anki)"; else -> "" }
        return "$base$suffix.${f.ext}"
    }
}
