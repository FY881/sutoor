package app.sutoor.reader.data

/**
 * Which name a book shows (Omar recording 2026-12-14: a PDF novel showed «a8» by «9ofe», its embedded metadata, instead
 * of its file name). Embedded metadata is used only when it reads like a real title/author; otherwise the cleaned file
 * name wins. A title the user typed in «حول المستند» is never replaced (books.title_user = 1). Pure; JVM-tested.
 */
object BookTitles {
    private val junkExact = setOf(
        "untitled", "untitled document", "unknown", "document", "book", "title", "no title", "none", "null", "pdf", "epub",
        "new document", "doc", "default", "word", "microsoft word", "adobe", "acrobat", "pdftex", "latex", "calibre",
        "author", "admin", "administrator", "user", "owner", "unknown author", "anonymous", "كتاب", "مستند", "بدون عنوان",
        "مجهول", "غير معروف",
    )
    private val producer = Regex("""^(microsoft\s*word|adobe|acrobat|pdf\s*(creator|tex|xchange)|libreoffice|openoffice|writer|quark|indesign|wps|calibre|scribus|ghostscript|cairo|skia|itext)\b""", RegexOption.IGNORE_CASE)
    private val fileLike = Regex("""\.(pdf|epub|docx?|rtf|txt|indd|qxd|tmp|html?|xml|fb2|mobi|azw3?|cb[zr7])$""", RegexOption.IGNORE_CASE)
    private val hexLike = Regex("""^[0-9a-f\-]{8,}$""", RegexOption.IGNORE_CASE)
    private val shortMixed = Regex("""^[A-Za-z0-9_\-.]{1,7}$""")
    private val letter = Regex("""\p{L}""")

    /** True when embedded metadata looks like a real title (not «a8», «untitled», «Microsoft Word - x.doc», a hash). */
    fun meaningfulTitle(raw: String?): Boolean {
        val s = raw?.trim()?.replace(Regex("\\s+"), " ") ?: return false
        if (s.length < 3) return false
        if (!letter.containsMatchIn(s)) return false
        val l = s.lowercase()
        if (l in junkExact) return false
        if (producer.containsMatchIn(s) || fileLike.containsMatchIn(s) || hexLike.matches(s)) return false
        // one short Latin token that mixes digits and letters reads like an id («a8x», «9ofe1»), not a name
        if (shortMixed.matches(s) && s.any { it.isDigit() } && s.any { it.isLetter() }) return false
        // mostly digits/punctuation (scanner ids such as «IMG_2034», «scan 0001»)
        val letters = s.count { it.isLetter() }
        if (letters * 2 < s.count { !it.isWhitespace() } && !s.contains(' ')) return false
        return true
    }

    /** Same rule for authors, slightly looser on length (two-letter Arabic/CJK names exist). */
    fun meaningfulAuthor(raw: String?): Boolean {
        val s = raw?.trim()?.replace(Regex("\\s+"), " ") ?: return false
        if (s.length < 2 || !letter.containsMatchIn(s)) return false
        val l = s.lowercase()
        if (l in junkExact || producer.containsMatchIn(s) || fileLike.containsMatchIn(s) || hexLike.matches(s)) return false
        if (shortMixed.matches(s) && s.any { it.isDigit() }) return false
        if (s.length <= 4 && s.all { it.isLetterOrDigit() } && s.any { it in 'a'..'z' || it in 'A'..'Z' } && s.none { it.isUpperCase() } && s.any { it.isDigit() }) return false
        return true
    }

    /** File name → readable title: no extension(s), «_»/«-»/«.» → spaces, collapsed whitespace. Never blank. */
    fun fromFileName(fileName: String): String {
        var n = fileName.substringAfterLast('/').trim()
        n = n.substringBeforeLast('.', n)
        if (n.endsWith(".fb2", true) || n.endsWith(".tar", true)) n = n.substringBeforeLast('.')
        val cleaned = n.replace('_', ' ').replace(Regex("""(?<=\S)[-.](?=\S)"""), " ").replace(Regex("\\s+"), " ").trim()
        return cleaned.ifBlank { fileName.ifBlank { "—" } }
    }

    fun pickTitle(meta: String?, fileName: String): String =
        if (meaningfulTitle(meta)) meta!!.trim().replace(Regex("\\s+"), " ") else fromFileName(fileName)

    fun pickAuthor(meta: String?): String? = meta?.trim()?.replace(Regex("\\s+"), " ")?.takeIf { meaningfulAuthor(it) }

    /** What to show for a stored title: never blank (falls back to the file name). */
    fun display(title: String?, fileName: String): String = title?.trim()?.takeIf { it.isNotEmpty() } ?: fromFileName(fileName)
}
