package app.sutoor.reader.reader.pdf

import app.sutoor.reader.reader.b.PageText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PdfLayoutTest {

    @Test fun virtualPagesWithoutSplitKeepsOnePerPage() {
        val v = PdfLayout.virtualPages(3, null, split = false, rtl = true) { true }
        assertEquals(3, v.size)
        assertTrue(v.all { it.src == FRect.FULL && it.half == 0 })
    }

    @Test fun splitRtlReadsRightHalfFirst() {
        val v = PdfLayout.virtualPages(2, null, split = true, rtl = true) { it == 1 }
        assertEquals(3, v.size)
        assertEquals(VirtualPage(1, FRect(0.5f, 0f, 1f, 1f), 1), v[1])
        assertEquals(VirtualPage(1, FRect(0f, 0f, 0.5f, 1f), 2), v[2])
    }

    @Test fun splitLtrReadsLeftHalfFirstInsideCrop() {
        val crop = FRect(0.1f, 0.1f, 0.9f, 0.9f)
        val v = PdfLayout.virtualPages(1, crop, split = true, rtl = false) { true }
        assertEquals(0.5f, v[0].src.right, 1e-5f); assertEquals(0.1f, v[0].src.left, 1e-5f)
        assertEquals(0.5f, v[1].src.left, 1e-5f); assertEquals(0.9f, v[1].src.right, 1e-5f)
    }

    @Test fun invalidCropFallsBackToFullPage() {
        val v = PdfLayout.virtualPages(1, FRect(0.5f, 0.5f, 0.2f, 0.2f), split = false, rtl = false) { false }
        assertEquals(FRect.FULL, v[0].src)
    }

    @Test fun spreadsRtlCoverAloneAndReversedPairs() {
        val s = PdfLayout.spreads(5, twoUp = true, rtl = true)
        assertEquals(listOf(listOf(0), listOf(2, 1), listOf(4, 3)), s)
        assertEquals(2, PdfLayout.spreadOf(s, 3))
    }

    @Test fun spreadsLtrAndSingle() {
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3)), PdfLayout.spreads(4, twoUp = true, rtl = false))
        assertEquals(listOf(listOf(0), listOf(1)), PdfLayout.spreads(2, twoUp = false, rtl = true))
    }

    @Test fun helpers() {
        assertTrue(PdfLayout.looksDouble(1200f, 800f))
        assertTrue(!PdfLayout.looksDouble(600f, 800f))
        assertTrue(PdfLayout.useTwoUp(true, 2000, 1000))
        assertTrue(!PdfLayout.useTwoUp(true, 1000, 2000))
        assertEquals(2f, PdfLayout.clampZoom(4f, locked = true, lockedValue = 2f), 0f)
        assertEquals(5f, PdfLayout.clampZoom(9f, locked = false, lockedValue = 2f), 0f)
        val pages = PdfLayout.virtualPages(3, null, true, true) { it == 0 }
        assertEquals(2, PdfLayout.virtualIndexOf(pages, 1))
    }

    @Test fun rectInnerRelativeRoundTrip() {
        val box = FRect(0.1f, 0.2f, 0.9f, 0.8f)
        val r = FRect(0.25f, 0.25f, 0.75f, 0.75f)
        val back = box.relative(box.inner(r))
        assertEquals(r.left, back.left, 1e-5f); assertEquals(r.bottom, back.bottom, 1e-5f)
    }
}

class PdfTextLogicTest {
    // "سلام عليكم" laid out as one line, each char 0.05 wide (visual order irrelevant for these tests).
    private fun line(text: String, top: Float = 0.1f): PageText {
        val b = FloatArray(text.length * 4)
        text.indices.forEach { i -> b[i * 4] = i * 0.05f; b[i * 4 + 1] = top; b[i * 4 + 2] = i * 0.05f + 0.05f; b[i * 4 + 3] = top + 0.03f }
        return PageText(0, text, b)
    }

    @Test fun findIgnoresDiacriticsAndHamza() {
        val text = "قالَ أحمدُ: إنّ المدرسةَ جميلة"
        val r = PdfTextLogic.find(text, "احمد")
        assertEquals(1, r.size)
        assertEquals("أحمدُ".trimEnd('ُ'), text.substring(r[0].first, r[0].last + 1))
        assertEquals(1, PdfTextLogic.find(text, "المدرسه").size)
        assertEquals(1, PdfTextLogic.find(text, "جميله").size)
        assertTrue(PdfTextLogic.find(text, "  ").isEmpty())
    }

    @Test fun findCaseInsensitiveLatin() {
        assertEquals(2, PdfTextLogic.find("Book and BOOK", "book").size)
    }

    @Test fun charAtAndWord() {
        val t = line("ab cd")
        assertEquals(3, PdfTextLogic.charAt(t, 0.17f, 0.11f))
        assertEquals(-1, PdfTextLogic.charAt(t, 0.17f, 0.9f))
        assertEquals(3..4, PdfTextLogic.wordAt(t.text, 3))
        assertEquals(2..2, PdfTextLogic.wordAt(t.text, 2))
        assertTrue(PdfTextLogic.wordAt(t.text, 99).isEmpty())
        assertEquals(1..4, PdfTextLogic.between(4, 1))
    }

    @Test fun lineRectsMergesPerLine() {
        val a = line("abc", 0.1f); val b = line("de", 0.5f)
        val t = PageText(0, "abcde", a.boxes + b.boxes)
        val rects = PdfTextLogic.lineRects(t, 0..4)
        assertEquals(2, rects.size)
        assertEquals(0.15f, rects[0].right, 1e-5f)
        assertEquals(0.5f, rects[1].top, 1e-5f)
    }

    @Test fun encodeDecodeRects() {
        val r = listOf(FRect(0.1f, 0.2f, 0.3f, 0.4f), FRect(0.5f, 0.6f, 0.7f, 0.8f))
        val d = PdfTextLogic.decodeRects(PdfTextLogic.encodeRects(r))
        assertEquals(2, d.size); assertEquals(0.7f, d[1].right, 1e-4f)
        assertTrue(PdfTextLogic.decodeRects(null).isEmpty())
    }

    @Test fun snippetAroundMatch() {
        val (b, m, a) = PdfTextLogic.snippet("0123456789", 4..5, around = 2)
        assertEquals("23", b); assertEquals("45", m); assertEquals("67", a)
    }

    @Test fun paragraphsJoinHyphenatedLatinLines() {
        val t = PageText(0, "This is a long line of text that wraps here and con-\ntinues on the next line.\n\nNew one.", FloatArray(0))
        val p = PdfTextLogic.paragraphs(t)
        assertEquals(2, p.size)
        assertTrue(p[0].contains("continues"))
    }
}

class ScanImageTest {
    private val white = 0xFFFFFFFF.toInt(); private val black = 0xFF000000.toInt()

    private fun page(w: Int, h: Int, ink: (Int, Int) -> Boolean) = IntArray(w * h) { i -> if (ink(i % w, i / w)) black else white }

    @Test fun contentBoxFindsTextBlock() {
        val w = 200; val h = 300
        val px = page(w, h) { x, y -> x in 40..159 && y in 60..239 && (y / 6) % 2 == 0 }
        val box = ScanImage.contentBox(px, w, h, margin = 0f)
        assertNotNull(box)
        assertEquals(0.2f, box!!.left, 0.01f); assertEquals(0.8f, box.right, 0.01f)
        assertEquals(0.2f, box.top, 0.01f); assertEquals(0.78f, box.bottom, 0.01f)
    }

    @Test fun blankPageHasNoBox() {
        assertNull(ScanImage.contentBox(IntArray(100 * 100) { white }, 100, 100))
    }

    @Test fun unionOfBoxes() {
        val u = ScanImage.unionBoxes(listOf(FRect(0.2f, 0.1f, 0.7f, 0.8f), null, FRect(0.1f, 0.2f, 0.8f, 0.9f)))
        assertEquals(FRect(0.1f, 0.1f, 0.8f, 0.9f), u)
        assertNull(ScanImage.unionBoxes(listOf(null)))
    }

    @Test fun despeckleRemovesIsolatedDots() {
        val w = 20; val h = 20
        val px = page(w, h) { x, y -> (x == 5 && y == 5) || (x in 10..14 && y in 10..14) }
        val out = ScanImage.despeckle(px, w, h)
        assertEquals(white, out[5 * w + 5])
        assertEquals(black, out[12 * w + 12])
    }

    @Test fun autoContrastStretchesGreys() {
        val grey = 0xFF808080.toInt(); val light = 0xFFC0C0C0.toInt()
        val px = IntArray(1000) { if (it < 500) grey else light }
        val out = ScanImage.autoContrast(px)
        assertTrue(ScanImage.luma(out[0]) < 30)
        assertTrue(ScanImage.luma(out[999]) > 225)
    }

    @Test fun deskewDetectsRotatedLines() {
        val w = 300; val h = 300
        val straight = page(w, h) { x, y -> x in 30..270 && (y % 20) in 0..2 && y in 30..270 }
        assertTrue(abs(ScanImage.deskewAngle(straight, w, h)) < 0.3f)
        val skewed = ScanImage.rotate(straight, w, h, 3f)
        val a = ScanImage.deskewAngle(skewed, w, h)
        assertTrue("angle $a", abs(abs(a) - 3f) <= 0.6f)
        val fixed = ScanImage.rotate(skewed, w, h, -a)
        assertTrue(abs(ScanImage.deskewAngle(fixed, w, h)) < 0.6f)
    }
}
