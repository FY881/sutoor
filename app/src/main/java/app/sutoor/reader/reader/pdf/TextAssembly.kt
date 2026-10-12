package app.sutoor.reader.reader.pdf

import app.sutoor.reader.reader.b.PageText
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Builds a searchable, logically-ordered text layer from positioned glyphs (pure, unit-tested).
 * PDFs store Arabic as visual-order glyphs, often presentation forms (U+FB50–U+FEFF); this groups glyphs into lines,
 * orders each line left→right, reverses right-to-left lines while keeping Latin/digit runs readable, normalises
 * presentation forms with NFKC (lam-alef → لا) and keeps one box per output character for highlights and selection.
 */
object TextAssembly {

    /** One glyph: text and its box in page fractions (top-left origin). */
    data class Glyph(val text: String, val l: Float, val t: Float, val r: Float, val b: Float) {
        val h get() = b - t
        val cy get() = (t + b) / 2
    }

    fun isRtlChar(c: Char): Boolean {
        val d = Character.getDirectionality(c)
        return d == Character.DIRECTIONALITY_RIGHT_TO_LEFT || d == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC
    }

    private fun isLtrRunChar(c: Char) = c.isDigit() || (c.isLetter() && !isRtlChar(c))

    fun lines(glyphs: List<Glyph>): List<List<Glyph>> {
        val sorted = glyphs.filter { it.text.isNotEmpty() && it.r >= it.l && it.b >= it.t }.sortedBy { it.t }
        val lines = ArrayList<MutableList<Glyph>>()
        val tops = ArrayList<Float>(); val bottoms = ArrayList<Float>()
        for (g in sorted) {
            var idx = -1
            for (i in lines.indices.reversed()) {
                val overlap = min(bottoms[i], g.b) - max(tops[i], g.t)
                val minH = min(bottoms[i] - tops[i], g.h).coerceAtLeast(1e-6f)
                if (overlap > minH * 0.5f) { idx = i; break }
                if (bottoms[i] < g.t - g.h * 2) break
            }
            if (idx < 0) { lines += mutableListOf(g); tops += g.t; bottoms += g.b }
            else { lines[idx] += g; tops[idx] = min(tops[idx], g.t); bottoms[idx] = max(bottoms[idx], g.b) }
        }
        return lines.sortedBy { l -> l.minOf { it.t } }.map { l -> l.sortedBy { it.l } }
    }

    fun assemble(page: Int, glyphs: List<Glyph>, source: String = "pdf"): PageText {
        val sb = StringBuilder(); val boxes = ArrayList<Float>()
        fun put(c: Char, l: Float, t: Float, r: Float, b: Float) { sb.append(c); boxes += l; boxes += t; boxes += r; boxes += b }
        val ls = lines(glyphs)
        ls.forEachIndexed { li, line ->
            if (li > 0) put('\n', 0f, 0f, 0f, 0f)
            // visual order with inserted spaces
            val avgW = line.map { (it.r - it.l) / it.text.length.coerceAtLeast(1) }.average().toFloat().coerceAtLeast(1e-4f)
            val visual = ArrayList<Glyph>()
            line.forEachIndexed { i, g ->
                if (i > 0) {
                    val p = line[i - 1]
                    val gap = g.l - p.r
                    if (gap > avgW * 0.28f && !p.text.isBlank() && !g.text.isBlank()) visual += Glyph(" ", p.r, min(p.t, g.t), g.l, max(p.b, g.b))
                }
                visual += g
            }
            val rtl = line.sumOf { g -> g.text.count { isRtlChar(it) } } > line.sumOf { g -> g.text.count { isLtrRunChar(it) } }
            val ordered: List<Glyph> = if (!rtl) visual else {
                val rev = visual.reversed().toMutableList()
                // re-reverse runs of Latin letters / digits (and the spaces/punctuation between them) back to LTR
                var i = 0
                while (i < rev.size) {
                    if (rev[i].text.any { isLtrRunChar(it) }) {
                        var j = i
                        while (j + 1 < rev.size && (rev[j + 1].text.any { isLtrRunChar(it) } ||
                                (rev[j + 1].text.all { it in " .,:-/%" } && j + 2 < rev.size && rev[j + 2].text.any { isLtrRunChar(it) }))) j++
                        rev.subList(i, j + 1).reverse()
                        i = j + 1
                    } else i++
                }
                rev
            }
            for (g in ordered) {
                val norm = Normalizer.normalize(g.text, Normalizer.Form.NFKC).filter { it != '\u200F' && it != '\u200E' }.ifEmpty { g.text }
                val n = norm.length
                norm.forEachIndexed { k, c ->
                    // split the glyph box among the produced characters (RTL: first logical char on the right)
                    val w = (g.r - g.l) / n
                    val (l, r) = if (rtl) (g.r - (k + 1) * w) to (g.r - k * w) else (g.l + k * w) to (g.l + (k + 1) * w)
                    put(c, l, g.t, r, g.b)
                }
            }
        }
        return PageText(page, sb.toString(), boxes.toFloatArray(), source)
    }
}
