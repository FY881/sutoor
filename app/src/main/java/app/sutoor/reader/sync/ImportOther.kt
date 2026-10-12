package app.sutoor.reader.sync

import android.content.ContentValues
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Book
import app.sutoor.reader.data.Repo
import app.sutoor.reader.formats.Archives
import app.sutoor.reader.library.ArabicText
import app.sutoor.reader.library.MiniJson

/**
 * [track-a] #121 Best-effort import of reading progress and quotes from other readers' backup files.
 * Their formats are undocumented, so this does not depend on one layout: it opens the archive and recognises
 *  - Moon+ Reader position files (`*.po`: "time*chapter@pos#…:12.3%") named after the book file, and
 *  - any JSON document (ReadEra and others) whose objects carry a book name/title plus a progress/percent field,
 *    and quote-like objects (text + book reference).
 * Books are matched to Sutoor's library by file name, then by normalised title. Nothing is overwritten when the
 * Sutoor position is already further.
 */
object ImportOther {
    data class Progress(val name: String, val percent: Double)
    data class Quote(val bookName: String, val text: String, val note: String?)
    data class Found(val source: String, val progress: List<Progress>, val quotes: List<Quote>)
    data class Result(val matched: Int, val quotes: Int, val unmatched: List<String>)

    private val poPercent = Regex(":(\\d{1,3}(?:\\.\\d+)?)%")

    fun parseMoonPo(fileName: String, content: String): Progress? {
        val pct = poPercent.find(content)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        val name = fileName.substringAfterLast('/').removeSuffix(".po")
        return Progress(name, (pct / 100.0).coerceIn(0.0, 1.0))
    }

    private val nameKeys = listOf("filename", "file_name", "fileName", "doc_file_name", "path", "file", "title", "doc_title", "name", "book")
    private val pctKeys = listOf("percent", "progress", "progression", "read_percent", "position_percent", "doc_position_percent")
    private val textKeys = listOf("text", "quote", "citation", "selection", "highlight", "content")
    private val noteKeys = listOf("note", "comment", "annotation")

    /** Walks any JSON value collecting progress-like and quote-like objects. */
    fun scanJson(v: Any?, out: MutableList<Progress>, quotes: MutableList<Quote>, parentName: String? = null, depth: Int = 0) {
        if (depth > 12) return
        when (v) {
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST") val m = v as Map<String, Any?>
                val name = nameKeys.firstNotNullOfOrNull { k -> (m[k] as? String)?.takeIf { it.isNotBlank() } }
                val pct = pctKeys.firstNotNullOfOrNull { k -> (m[k] as? Number)?.toDouble() ?: (m[k] as? String)?.trimEnd('%')?.toDoubleOrNull() }
                val text = textKeys.firstNotNullOfOrNull { k -> (m[k] as? String)?.takeIf { it.length in 2..5000 } }
                if (name != null && pct != null && text == null) out += Progress(name, if (pct > 1.0) (pct / 100.0).coerceAtMost(1.0) else pct.coerceAtLeast(0.0))
                val owner = name ?: parentName
                if (text != null && owner != null && text != owner) quotes += Quote(owner, text, noteKeys.firstNotNullOfOrNull { k -> (m[k] as? String)?.takeIf { it.isNotBlank() } })
                m.values.forEach { scanJson(it, out, quotes, owner, depth + 1) }
            }
            is List<*> -> v.forEach { scanJson(it, out, quotes, parentName, depth + 1) }
        }
    }

    fun scan(bytes: ByteArray): Found {
        val files: Map<String, ByteArray> = if (Archives.isArchive(bytes)) Archives.extract(bytes) { n ->
            val l = n.lowercase(); l.endsWith(".po") || l.endsWith(".json") || l.endsWith(".txt") && l.contains("note") || !l.contains('.')
        } else mapOf("data.json" to bytes)
        val progress = mutableListOf<Progress>(); val quotes = mutableListOf<Quote>()
        var source = "unknown"
        files.forEach { (n, b) ->
            if (b.size > 20_000_000) return@forEach
            val text = runCatching { String(b, Charsets.UTF_8) }.getOrNull() ?: return@forEach
            when {
                n.lowercase().endsWith(".po") -> parseMoonPo(n, text)?.let { progress += it; source = "moon+" }
                text.trimStart().startsWith("{") || text.trimStart().startsWith("[") -> runCatching { MiniJson.parse(text) }.getOrNull()?.let {
                    val before = progress.size + quotes.size
                    scanJson(it, progress, quotes)
                    if (progress.size + quotes.size > before && source == "unknown") source = "json"
                }
            }
        }
        return Found(source, progress.distinctBy { it.name.lowercase() }, quotes.distinctBy { it.bookName + "|" + it.text })
    }

    /** Library book for a name from another app: exact file name, then file name without extension, then title. */
    fun match(name: String, books: List<Book>): Book? {
        val n = name.substringAfterLast('/').substringAfterLast('\\')
        books.firstOrNull { it.fileName.equals(n, true) }?.let { return it }
        val base = ArabicText.normalize(n.substringBeforeLast('.'))
        books.firstOrNull { ArabicText.normalize(it.fileName.substringBeforeLast('.')) == base }?.let { return it }
        return books.firstOrNull { ArabicText.normalize(it.title) == base || ArabicText.normalize(it.title) == ArabicText.normalize(n) }
    }

    fun apply(found: Found, repo: Repo): Result {
        val books = repo.books.value.filter { !it.inTrash }
        val db = repo.sql
        var matched = 0; var q = 0; val unmatched = mutableListOf<String>()
        db.beginTransaction()
        try {
            found.progress.forEach { p ->
                val b = match(p.name, books) ?: run { unmatched += p.name; return@forEach }
                matched++
                if (p.percent > b.progression) db.update("books", ContentValues().apply {
                    put("progression", p.percent); put("last_read_at", maxOf(b.lastReadAt, System.currentTimeMillis()))
                    if (p.percent >= 0.98) put("have_read", 1)
                }, "id=?", arrayOf("${b.id}"))
            }
            found.quotes.forEach { qt ->
                val b = match(qt.bookName, books) ?: return@forEach
                val exists = db.rawQuery("SELECT 1 FROM annotations WHERE book_id=? AND text=?", arrayOf("${b.id}", qt.text)).use { it.moveToFirst() }
                if (exists) return@forEach
                db.insert("annotations", null, ContentValues().apply {
                    put("book_id", b.id); put("kind", if (qt.note.isNullOrBlank()) AnnKind.HIGHLIGHT.name else AnnKind.NOTE.name)
                    // no position survives the import: the quote is kept in the Quotes section and can be searched
                    put("locator", "{}"); put("text", qt.text); put("note", qt.note); put("color", 0); put("created_at", System.currentTimeMillis()); put("progression", 0.0)
                })
                q++
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        repo.refresh()
        return Result(matched, q, unmatched)
    }
}
