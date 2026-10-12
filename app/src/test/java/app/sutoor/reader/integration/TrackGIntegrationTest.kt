package app.sutoor.reader.integration

import app.sutoor.reader.convert.Chapter
import app.sutoor.reader.convert.NoteLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [integrator] pure logic of the cross-track glue. */
class TrackGIntegrationTest {
    @Test fun deepLinkParsing() {
        assertEquals(DeepLinks.Target(12, 34), DeepLinks.parse("sutoor://open?book=12&ann=34"))
        assertEquals(DeepLinks.Target(5, null), DeepLinks.parse("sutoor://open?book=5"))
        assertNull(DeepLinks.parse("sutoor://open?ann=3"))
        assertNull(DeepLinks.parse("https://example.com/?book=1"))
        assertNull(DeepLinks.parse("sutoor://open?book=-2"))
    }

    @Test fun noteLinksResolveAcrossChapters() {
        val ch = listOf(
            Chapter("1", "<p>text<a epub:type=\"noteref\" href=\"#${NoteLinks.MARK}n1\"><sup>1</sup></a> <a epub:type=\"noteref\" href=\"#${NoteLinks.MARK}zz\">2</a></p>"),
            Chapter("notes", "<aside epub:type=\"footnote\" id=\"n1\"><p>note</p></aside>"),
        )
        val out = NoteLinks.resolve(ch)
        assertTrue(out[0].bodyHtml.contains("href=\"ch1.xhtml#n1\""))
        assertTrue(out[0].bodyHtml.contains("href=\"#zz\"")) // unknown target stays a local fragment
        assertFalse(out[0].bodyHtml.contains(NoteLinks.MARK))
        assertEquals(ch[1], out[1])
    }

    @Test fun pageTurnDetection() {
        assertTrue(ReaderGLogic.isPageTurn(10, 11, 5000))
        assertTrue(ReaderGLogic.isPageTurn(10, 9, 5000))
        assertFalse(ReaderGLogic.isPageTurn(10, 40, 5000)) // jump
        assertFalse(ReaderGLogic.isPageTurn(10, 11, 200))  // right after a programmatic jump
        assertFalse(ReaderGLogic.isPageTurn(-1, 3, 5000))  // first locator
        assertTrue(ReaderGLogic.reachedEnd(0.999)); assertFalse(ReaderGLogic.reachedEnd(0.98))
    }

    @Test fun kidsBridgeDecisions() {
        assertEquals(true, KidsBridge.decide(null, kids = true, modeOn = false))
        assertEquals(true, KidsBridge.decide(true, kids = true, modeOn = false)) // left KIDS without the PIN → back on
        assertEquals(false, KidsBridge.decide(true, kids = false, modeOn = true)) // PIN exit ends KIDS
        assertNull(KidsBridge.decide(false, kids = false, modeOn = true)) // Track E's own kids mode is left alone
        assertNull(KidsBridge.decide(null, kids = false, modeOn = true))
    }

    @Test fun rootSearchEligibilityAndQuote() {
        assertTrue(RootSearch.eligible("كتب")); assertFalse(RootSearch.eligible("كتب جديدة")); assertFalse(RootSearch.eligible("book"))
        val t = "ذهب الولد إلى المكتبة ليقرأ الكتاب"
        val r = t.indexOf("الكتاب").let { it until it + "الكتاب".length }
        val q = RootSearch.quote(t, r, 5)
        assertEquals("الكتاب", q.highlight); assertEquals("ليقرأ ".takeLast(5), q.before); assertEquals("", q.after)
    }

    @Test fun gatesFailOpen() {
        Gates.allowed = { throw IllegalStateException() }
        assertTrue(Gates.on("ai"))
        Gates.allowed = { it != "ocr" }
        assertFalse(Gates.on("ocr")); assertTrue(Gates.on("sync"))
        Gates.allowed = { true }
    }

    @Test fun licencesIncludeTanzilAndNewDeps() {
        val names = Licences.all.joinToString { it.name + " " + it.licence }
        listOf("Tanzil", "CC BY 3.0", "Media3", "Commons Compress", "ZXing", "Tesseract", "PdfBox").forEach { assertTrue(it, names.contains(it)) }
    }
}
