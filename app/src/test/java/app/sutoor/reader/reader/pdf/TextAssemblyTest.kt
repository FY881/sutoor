package app.sutoor.reader.reader.pdf

import app.sutoor.reader.reader.pdf.TextAssembly.Glyph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextAssemblyTest {
    /** Glyphs laid out left→right in VISUAL order at [top], each 0.02 wide, with a space gap where text has ' '. */
    private fun visual(s: String, top: Float, x0: Float = 0.1f): List<Glyph> {
        val out = ArrayList<Glyph>(); var x = x0
        for (c in s) { if (c == ' ') { x += 0.02f; continue }; out += Glyph(c.toString(), x, top, x + 0.02f, top + 0.03f); x += 0.02f }
        return out
    }

    @Test fun latinLinesInOrderWithSpaces() {
        val t = TextAssembly.assemble(0, visual("Hello world", 0.5f) + visual("First line", 0.1f))
        assertEquals("First line\nHello world", t.text)
        assertEquals(t.text.length * 4, t.boxes.size)
    }

    @Test fun arabicVisualOrderBecomesLogical() {
        // logical "سلام عليكم" stored visually (reversed)
        val logical = "سلام عليكم"
        val t = TextAssembly.assemble(0, visual(logical.reversed(), 0.2f))
        assertEquals(logical, t.text)
        // the first logical letter sits on the right
        val first = t.box(0)!!; val last = t.box(t.text.lastIndex)!!
        assertTrue(first.left > last.left)
    }

    @Test fun digitsInsideArabicStayLtr() {
        val logical = "صفحة 125 من الكتاب"
        val vis = logical.reversed().replace("521", "125") // visual order keeps the number left-to-right
        val t = TextAssembly.assemble(0, visual(vis, 0.2f))
        assertEquals(logical, t.text)
    }

    @Test fun presentationFormsNormalised() {
        // ﻻ (U+FEFB lam-alef isolated) + ﺏ (U+FE8F beh isolated) in visual order: beh is on the left
        val g = listOf(Glyph("\uFE8F", 0.1f, 0.1f, 0.12f, 0.13f), Glyph("\uFEFB", 0.12f, 0.1f, 0.14f, 0.13f))
        val t = TextAssembly.assemble(0, g)
        assertEquals("لاب", t.text)
        assertEquals(1, PdfTextLogic.find(t.text, "لاب").size)
    }

    @Test fun overlappingGlyphsShareLine() {
        val g = listOf(Glyph("b", 0.2f, 0.101f, 0.22f, 0.131f), Glyph("a", 0.18f, 0.1f, 0.2f, 0.13f))
        assertEquals(1, TextAssembly.lines(g).size)
        assertEquals("ab", TextAssembly.assemble(0, g).text)
    }
}
