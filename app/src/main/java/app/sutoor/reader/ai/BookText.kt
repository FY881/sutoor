package app.sutoor.reader.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.content

/**
 * The book as plain text units for AI (#99–#105), audio export (#95) and the retrieval index (#101).
 * Built lazily from Readium's content iterator (reflowable EPUB/FB2/DOCX… converted to EPUB); cached per publication.
 * Only on-device: nothing here leaves the phone. Capped at [MAX_UNITS] to keep memory bounded on huge books.
 */
class BookText(private val pub: Publication, private val totalPositions: () -> Int, private val chapterOf: (String) -> String?) {
    private val lock = Mutex()
    private var units: List<TextUnit>? = null
    private var index: Bm25? = null

    suspend fun units(): List<TextUnit> = lock.withLock {
        units ?: withContext(Dispatchers.Default) { extract() }.also { units = it }
    }

    suspend fun index(): Bm25 { val u = units(); return lock.withLock { index ?: Bm25(Chunker.chunk(u)).also { index = it } } }

    /** Units of one chapter (resource href, fragment ignored). */
    suspend fun chapter(href: String): List<TextUnit> { val h = href.substringBefore('#'); return units().filter { it.href == h } }

    /** Units read so far (no-spoiler rule for #102 and "previously" #104). */
    suspend fun upTo(progression: Double): List<TextUnit> = units().filter { it.progression <= progression + 0.0005 }

    /** Units around a progression (context for "explain" #99). */
    suspend fun around(progression: Double, chars: Int = 900): String {
        val u = units(); if (u.isEmpty()) return ""
        val i = u.indexOfFirst { it.progression >= progression }.let { if (it < 0) u.lastIndex else it }
        val sb = StringBuilder(); var a = i; var b = i
        while (sb.length < chars && (a > 0 || b < u.lastIndex)) { if (a > 0) a--; if (b < u.lastIndex) b++; sb.setLength(0); for (k in a..b) sb.append(u[k].text).append(' ') }
        return sb.toString().take(chars * 2)
    }

    private suspend fun extract(): List<TextUnit> {
        val content = runCatching { pub.content(null) }.getOrNull() ?: return emptyList()
        val it = content.iterator()
        val out = ArrayList<TextUnit>()
        val total = totalPositions().coerceAtLeast(1)
        var chars = 0L
        while (out.size < MAX_UNITS && chars < MAX_CHARS) {
            val el = runCatching { it.nextOrNull() }.getOrNull() ?: break
            if (el !is Content.TextElement) continue
            val text = el.segments.joinToString(" ") { s -> s.text }.replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) continue
            val loc: Locator = el.locator
            val prog = loc.locations.totalProgression ?: 0.0
            val href = loc.href.toString().substringBefore('#')
            val pos = loc.locations.position ?: (prog * total).toInt().coerceAtLeast(1)
            out += TextUnit(text, prog, pos, href, chapterOf(href) ?: loc.title)
            chars += text.length
        }
        return out
    }

    companion object {
        const val MAX_UNITS = 60_000
        const val MAX_CHARS = 6_000_000L
    }
}
