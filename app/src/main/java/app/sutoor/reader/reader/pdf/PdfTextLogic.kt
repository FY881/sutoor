package app.sutoor.reader.reader.pdf

import app.sutoor.reader.reader.b.PageText
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Text-layer logic for PDF pages (pure, unit-tested): hit testing, word selection, line rectangles for highlights,
 * and search that ignores Arabic diacritics/tatweel and hamza forms while mapping matches back to the original text.
 */
object PdfTextLogic {

    /** Index of the character whose box contains (x, y) (page fractions), or the nearest one on the same line. */
    fun charAt(t: PageText, x: Float, y: Float, slop: Float = 0.012f): Int {
        var best = -1; var bestD = Float.MAX_VALUE
        val n = t.boxes.size / 4
        for (i in 0 until n) {
            val l = t.boxes[i * 4]; val tp = t.boxes[i * 4 + 1]; val r = t.boxes[i * 4 + 2]; val b = t.boxes[i * 4 + 3]
            if (r <= l || b <= tp) continue
            if (x >= l - slop && x <= r + slop && y >= tp - slop && y <= b + slop) {
                val d = abs((l + r) / 2 - x) + abs((tp + b) / 2 - y) * 2
                if (d < bestD) { bestD = d; best = i }
            }
        }
        return best
    }

    fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\u0640' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    /** The word around index [i]. */
    fun wordAt(text: String, i: Int): IntRange {
        if (i !in text.indices) return IntRange.EMPTY
        if (!isWordChar(text[i])) return i..i
        var s = i; var e = i
        while (s > 0 && isWordChar(text[s - 1])) s--
        while (e < text.lastIndex && isWordChar(text[e + 1])) e++
        return s..e
    }

    /** Selection between two character indices, inclusive, in reading order. */
    fun between(a: Int, b: Int): IntRange = min(a, b)..max(a, b)

    /** Merges character boxes of [range] into one rectangle per text line (for highlights / search marks). */
    fun lineRects(t: PageText, range: IntRange): List<FRect> {
        val out = ArrayList<FRect>()
        var cur: FloatArray? = null
        for (i in range) {
            val bx = t.box(i) ?: continue
            if (!bx.isValid()) continue
            val c = cur
            val sameLine = c != null && abs((c[1] + c[3]) / 2 - (bx.top + bx.bottom) / 2) < (c[3] - c[1]) * 0.6f
            if (c != null && sameLine) {
                c[0] = min(c[0], bx.left); c[1] = min(c[1], bx.top); c[2] = max(c[2], bx.right); c[3] = max(c[3], bx.bottom)
            } else {
                c?.let { out += FRect(it[0], it[1], it[2], it[3]) }
                cur = floatArrayOf(bx.left, bx.top, bx.right, bx.bottom)
            }
        }
        cur?.let { out += FRect(it[0], it[1], it[2], it[3]) }
        return out
    }

    /** Folding for search: case, Arabic diacritics & tatweel removed, hamza/alef/yaa/taa-marbuta unified. */
    fun fold(c: Char): Char? = when (c) {
        in '\u064B'..'\u065F', '\u0670', '\u0640', '\u06D6', '\u06D7', '\u06D8', '\u06D9', '\u06DA', '\u06DB', '\u06DC', '\u06DF', '\u06E0', '\u06E1', '\u06E2', '\u06E3', '\u06E4', '\u06E7', '\u06E8', '\u06EA', '\u06EB', '\u06EC', '\u06ED' -> null
        'أ', 'إ', 'آ', 'ٱ' -> 'ا'
        'ى' -> 'ي'
        'ة' -> 'ه'
        'ؤ' -> 'و'
        'ئ' -> 'ي'
        else -> c.lowercaseChar()
    }

    /** Folded string plus, for every folded char, the index of its original char. */
    fun folded(s: String): Pair<String, IntArray> {
        val sb = StringBuilder(s.length); val map = IntArray(s.length); var n = 0
        s.forEachIndexed { i, c -> fold(c)?.let { sb.append(if (it.isWhitespace()) ' ' else it); map[n++] = i } }
        return sb.toString() to map.copyOf(n)
    }

    /** All occurrences of [query] in [text] as ranges of the ORIGINAL text. */
    fun find(text: String, query: String, limit: Int = 500): List<IntRange> {
        val (fq, _) = folded(query.trim())
        if (fq.isBlank()) return emptyList()
        val (ft, map) = folded(text)
        val out = ArrayList<IntRange>()
        var from = 0
        while (out.size < limit) {
            val i = ft.indexOf(fq, from)
            if (i < 0) break
            out += map[i]..map[i + fq.length - 1]
            from = i + 1
        }
        return out
    }

    /** Context snippet around a match (before, match, after), used for search result lists. */
    fun snippet(text: String, r: IntRange, around: Int = 40): Triple<String, String, String> {
        val s = max(0, r.first - around); val e = min(text.length, r.last + 1 + around)
        return Triple(text.substring(s, r.first), text.substring(r.first, r.last + 1), text.substring(r.last + 1, e))
    }

    /** Encodes rectangles for a Readium Locator ("l,t,r,b;l,t,r,b"). */
    fun encodeRects(rects: List<FRect>): String = rects.joinToString(";") { "%.4f,%.4f,%.4f,%.4f".format(java.util.Locale.ROOT, it.left, it.top, it.right, it.bottom) }

    fun decodeRects(s: String?): List<FRect> = s.orEmpty().split(';').mapNotNull { part ->
        val v = part.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (v.size == 4) FRect(v[0], v[1], v[2], v[3]) else null
    }

    /** Splits a page into paragraphs for reflow (#43 #45): breaks on blank gaps or when a line is short. */
    fun paragraphs(t: PageText): List<String> {
        if (t.text.isBlank()) return emptyList()
        val lines = t.text.split('\n')
        val out = ArrayList<String>(); val cur = StringBuilder()
        val maxLen = lines.maxOfOrNull { it.trim().length } ?: 0
        for (raw in lines) {
            val l = raw.trim()
            if (l.isEmpty()) { if (cur.isNotEmpty()) { out += cur.toString(); cur.clear() }; continue }
            if (cur.isNotEmpty()) {
                if (cur.endsWith("-") && l.first().isLetter() && !l.first().isArabic()) cur.setLength(cur.length - 1) else cur.append(' ')
            }
            cur.append(l)
            if (maxLen > 0 && l.length < maxLen * 0.6 && (l.last() in ".!?؟:»\"”" )) { out += cur.toString(); cur.clear() }
        }
        if (cur.isNotEmpty()) out += cur.toString()
        return out
    }

    private fun Char.isArabic() = this in '\u0600'..'\u06FF' || this in '\u0750'..'\u077F'
}
