package app.sutoor.reader.integration

import app.sutoor.reader.i18n.ArabicMorph
import app.sutoor.reader.i18n.ArabicText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.content

/**
 * [integrator] Track C #56 in the reader's in-book search: a single Arabic word also finds the other words built on
 * the same root/stem («كتب» → «الكتاب، يكتبون، مكتوب…»). Readium's own search stays the first pass (exact,
 * diacritic-insensitive); root matches it did not find are appended. Text comes from Readium's content iterator,
 * so each hit carries a precise element locator + text quote that the navigator can highlight.
 */
object RootSearch {
    const val MAX_HITS = 400

    fun eligible(query: String): Boolean {
        val q = query.trim()
        return q.length >= 3 && q.none { it.isWhitespace() } && ArabicText.hasArabic(q)
    }

    suspend fun search(pub: Publication, query: String): List<Locator> = withContext(Dispatchers.Default) {
        val content = runCatching { pub.content(null) }.getOrNull() ?: return@withContext emptyList()
        val it = content.iterator()
        val out = ArrayList<Locator>()
        while (out.size < MAX_HITS) {
            val el = runCatching { it.nextOrNull() }.getOrNull() ?: break
            if (el !is Content.TextElement) continue
            val text = el.segments.joinToString("") { s -> s.text }
            if (text.isBlank()) continue
            for (r in ArabicMorph.findByRoot(text, query)) {
                out += el.locator.copy(text = quote(text, r))
                if (out.size >= MAX_HITS) break
            }
        }
        out
    }

    fun quote(text: String, r: IntRange, ctx: Int = 40): Locator.Text = Locator.Text(
        before = text.substring((r.first - ctx).coerceAtLeast(0), r.first),
        highlight = text.substring(r.first, r.last + 1),
        after = text.substring(r.last + 1, (r.last + 1 + ctx).coerceAtMost(text.length)),
    )

    /** Root hits whose highlighted word Readium already returned in the same resource are dropped. */
    fun merge(exact: List<Locator>, root: List<Locator>): List<Locator> {
        fun key(l: Locator) = l.href.toString().substringBefore('#') + "|" + (l.text.before?.takeLast(12) ?: "") + (l.text.highlight ?: "")
        val seen = exact.mapTo(HashSet()) { key(it) }
        val extra = root.filter { key(it) !in seen }
        return (exact + extra).sortedBy { it.locations.totalProgression ?: 0.0 }
    }
}
