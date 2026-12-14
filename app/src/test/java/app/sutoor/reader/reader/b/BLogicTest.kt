package app.sutoor.reader.reader.b

import android.view.KeyEvent
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Annotation
import app.sutoor.reader.data.DictWord
import app.sutoor.reader.data.ReaderSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.math.abs

class BLogicTest {

    @Test fun keyFlipRespectsDirection() {
        assertEquals(1, KeyFlip.direction(KeyEvent.KEYCODE_PAGE_DOWN, rtl = true))
        assertEquals(-1, KeyFlip.direction(KeyEvent.KEYCODE_PAGE_UP, rtl = false))
        assertEquals(1, KeyFlip.direction(KeyEvent.KEYCODE_DPAD_LEFT, rtl = true))
        assertEquals(-1, KeyFlip.direction(KeyEvent.KEYCODE_DPAD_LEFT, rtl = false))
        assertEquals(-1, KeyFlip.direction(KeyEvent.KEYCODE_DPAD_RIGHT, rtl = true))
        assertEquals(-1, KeyFlip.direction(KeyEvent.KEYCODE_SPACE, rtl = true, shift = true))
        assertEquals(1, KeyFlip.direction(KeyEvent.KEYCODE_HEADSETHOOK, rtl = true))
        assertEquals(0, KeyFlip.direction(KeyEvent.KEYCODE_A, rtl = true))
    }

    @Test fun bookStyleRoundTrip() {
        val s = ReaderSettings(fontId = "amiri", fontSize = 1.4, lineHeight = 2.0, align = "start", direction = "rtl", marginsOn = false)
        val st = BookStyle.of(s)
        val back = BookStyle.decode(st.encode(), BookStyle.of(ReaderSettings()))
        assertEquals(st, back)
        val applied = back.applyTo(ReaderSettings())
        assertEquals("amiri", applied.fontId); assertEquals(1.4, applied.fontSize, 1e-9); assertFalse(applied.marginsOn)
    }

    @Test fun bookStyleGarbageFallsBack() {
        val base = BookStyle.of(ReaderSettings())
        assertEquals(base, BookStyle.decode(null, base))
        val d = BookStyle.decode("size=abc;font=cairo;size2=9", base)
        assertEquals("cairo", d.fontId); assertEquals(base.fontSize, d.fontSize, 1e-9)
        assertTrue(BookStyle.differs(ReaderSettings(), ReaderSettings(fontSize = 2.0)))
        assertFalse(BookStyle.differs(ReaderSettings(), ReaderSettings(themeId = "night")))
    }

    @Test fun warmWindowWrapsMidnight() {
        assertTrue(WarmLight.inWindow(23 * 60, 20 * 60, 6 * 60))
        assertTrue(WarmLight.inWindow(60, 20 * 60, 6 * 60))
        assertFalse(WarmLight.inWindow(12 * 60, 20 * 60, 6 * 60))
        assertEquals(0f, WarmLight.level("off", 23 * 60, 20 * 60, 6 * 60, 0.4f), 0f)
        assertEquals(0.4f, WarmLight.level("on", 12 * 60, 20 * 60, 6 * 60, 0.4f), 0f)
        assertEquals(0.4f, WarmLight.level("schedule", 23 * 60, 20 * 60, 6 * 60, 0.4f), 1e-6f)
        assertEquals(0.2f, WarmLight.level("schedule", 20 * 60 + 15, 20 * 60, 6 * 60, 0.4f), 1e-6f) // ramping in
        assertEquals(0f, WarmLight.level("schedule", 12 * 60, 20 * 60, 6 * 60, 0.4f), 0f)
    }

    @Test fun sunTimesCairo() {
        // Cairo, 21 June: sunrise ≈ 04:54, sunset ≈ 18:59 EET (UTC+2)
        val (rise, set) = WarmLight.sunTimes(172, 30.04, 31.24, 2.0)
        assertTrue("rise $rise", abs(rise - (4 * 60 + 54)) <= 12)
        assertTrue("set $set", abs(set - (18 * 60 + 59)) <= 12)
        assertEquals(31.24 to 30.04, WarmLight.approxLonLat(2.0, "Africa/Cairo"))
        assertEquals(45.0 to 30.0, WarmLight.approxLonLat(3.0, "Nowhere/City"))
    }

    @Test fun motion() {
        assertTrue(Motion.reduce("system", 0f)); assertFalse(Motion.reduce("system", 1f)); assertTrue(Motion.reduce("on", 1f)); assertFalse(Motion.reduce("off", 0f))
        assertEquals("fade", Motion.pageAnim("curl", true)); assertEquals("none", Motion.pageAnim("none", true)); assertEquals("curl", Motion.pageAnim("curl", false))
    }

    @Test fun palette() {
        assertEquals(HlPalette.safe[2], HlPalette.display(HlPalette.readEra[2], true))
        assertEquals(HlPalette.readEra[2], HlPalette.display(HlPalette.readEra[2], false))
        assertEquals(0x123456, HlPalette.display(0x123456, true))
        assertEquals("▲", HlPalette.symbolOf(HlPalette.readEra[1]))
        assertEquals("highlight", HlPalette.normalise("bogus")); assertEquals("strike", HlPalette.normalise("strike"))
    }

    @Test fun autoScrollAccumulates() {
        assertTrue(AutoScroll.pxPerSecond(10) > AutoScroll.pxPerSecond(1))
        var carry = 0f; var total = 0
        repeat(100) { val (px, c) = AutoScroll.step(1, 16, carry); total += px; carry = c }
        assertEquals((AutoScroll.pxPerSecond(1) * 1.6f).toInt(), total)
        // on-device OCR is free and unlimited for everyone
        assertEquals(Int.MAX_VALUE, OcrQuota.remaining(0)); assertEquals(Int.MAX_VALUE, OcrQuota.remaining(99))
    }
}

class NotesExportTest {
    private val notes = listOf(
        Annotation(1, 7, AnnKind.HIGHLIGHT, "{\"href\":\"b.pdf\",\"locations\":{\"position\":12}}", "الإنسان مدنيّ بالطبع", "فكرة \"محورية\"", 0xFFFFD54F.toInt(), 0, "الباب الأول", 0.2),
        Annotation(2, 7, AnnKind.NOTE, "{}", "Second <quote>", null, 0xFF81D4FA.toInt(), 86_400_000L, null, 0.5),
        Annotation(3, 7, AnnKind.BOOKMARK, "{}", null, null, 0, 0, "الباب الثاني", 0.3),
    )
    private val doc = NotesExport.Doc(7, "مقدمة ابن خلدون", "ابن خلدون", notes, listOf(DictWord(1, "العمران", "علم العمران", 7, 0)))

    @Test fun pageRefs() {
        assertEquals(12, NotesExport.pageOf(notes[0].locator))
        assertEquals("ص 12", NotesExport.ref(notes[0], true)); assertEquals("p. 12", NotesExport.ref(notes[0], false))
        assertEquals("50%", NotesExport.ref(notes[1], true))
    }

    @Test fun textFormats() {
        val md = NotesExport.markdown(doc)
        assertTrue(md.contains("> الإنسان مدنيّ بالطبع")); assertTrue(md.contains("🔖 الباب الثاني"))
        assertTrue(md.indexOf("الإنسان") < md.indexOf("Second"))
        val html = NotesExport.html(doc)
        assertTrue(html.contains("dir=\"rtl\"")); assertTrue(html.contains("Second &lt;quote&gt;")); assertTrue(html.contains("--c:#FFD54F"))
        val txt = NotesExport.txt(doc, ar = false)
        assertTrue(txt.contains("Note: فكرة")); assertTrue(txt.contains("Bookmarks"))
    }

    @Test fun obsidianNotionAnki() {
        val o = NotesExport.obsidian(doc)
        assertTrue(o.startsWith("---\ntitle: \"مقدمة ابن خلدون\""))
        assertTrue(o.contains("sutoor://open?book=7&ann=1")); assertTrue(o.contains("^q2"))
        val n = NotesExport.notion(doc, ar = false)
        assertTrue(n.contains("**Author:** ابن خلدون")); assertTrue(n.contains("1970-01-02"))
        val a = NotesExport.anki(doc)
        assertTrue(a.contains("\"العمران\",\"علم العمران\",\"sutoor vocab\""))
        assertTrue(a.contains("فكرة \"\"محورية\"\""))
    }

    @Test fun docxIsValidZip() {
        val bytes = NotesExport.docx(doc)
        val names = mutableListOf<String>(); var document = ""
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; names += e.name; if (e.name == "word/document.xml") document = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml")))
        assertTrue(document.contains("<w:bidi/>")); assertTrue(document.contains("Second &lt;quote&gt;"))
    }

    @Test fun localizedLabels() {
        val fr = NotesExport.Labels("fr", false, "Signets", "Note : %1\$s", "Auteur", "Ouvrir dans Sutoor", "p. %1\$d")
        val txt = NotesExport.txt(doc, fr)
        assertTrue(txt.contains("Note : فكرة")); assertTrue(txt.contains("Signets")); assertTrue(txt.contains("p. 12"))
        assertTrue(!txt.contains("Bookmarks"))
        val zh = NotesExport.Labels("zh-CN", false, "书签", "笔记：%1\$s", "作者", "在 Sutoor 中打开", "第 %1\$d 页")
        assertEquals("第 12 页", NotesExport.ref(notes[0], zh))
        assertTrue(NotesExport.html(doc, zh).contains("lang=\"zh-CN\" dir=\"ltr\""))
        assertTrue(NotesExport.notion(doc, zh).contains("**作者:** ابن خلدون"))
        assertTrue(NotesExport.obsidian(doc, zh).contains("[在 Sutoor 中打开](sutoor://open?book=7&ann=1)"))
        assertTrue(NotesExport.markdown(doc, zh).contains("## 书签"))
        val he = NotesExport.Labels("he", true, "סימניות", "הערה: %1\$s", "מחבר", "פתיחה ב-Sutoor", "עמ' %1\$d")
        var document = ""
        ZipInputStream(ByteArrayInputStream(NotesExport.docx(doc, he))).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (e.name == "word/document.xml") document = z.readBytes().toString(Charsets.UTF_8) }
        }
        assertTrue(document.contains("<w:bidi/>")); assertTrue(document.contains("עמ&apos; 12"))
        assertTrue(NotesExport.html(doc, he).contains("dir=\"rtl\""))
        // a broken template never crashes the export
        val bad = NotesExport.Labels("xx", false, "B", "N", "A", "O", "page")
        assertEquals("page 12", NotesExport.ref(notes[0], bad)); assertTrue(NotesExport.txt(doc, bad).contains("N فكرة"))
    }

    /** The in-code AR/EN defaults equal the string resources, and every locale has every b_nx_* key with the right placeholder. */
    @Test fun labelResourcesInAllLocales() {
        val res = listOf(java.io.File("src/main/res"), java.io.File("app/src/main/res")).first { it.isDirectory }
        fun read(dir: String): Map<String, String> {
            val f = java.io.File(res, "$dir/strings_b.xml"); if (!f.exists()) return emptyMap()
            return Regex("<string name=\"(b_nx_[a-z]+)\">(.*?)</string>").findAll(f.readText()).associate { it.groupValues[1] to it.groupValues[2].replace("\\'", "'") }
        }
        val ar = read("values"); val en = read("values-en")
        assertEquals(NotesExport.Labels.AR.bookmarks, ar["b_nx_bookmarks"]); assertEquals(NotesExport.Labels.AR.page, ar["b_nx_page"])
        assertEquals(NotesExport.Labels.AR.note, ar["b_nx_note"]); assertEquals(NotesExport.Labels.EN.openIn, en["b_nx_open"])
        assertEquals(NotesExport.Labels.EN.author, en["b_nx_author"])
        val dirs = res.listFiles()!!.map { it.name }.filter { it == "values" || (it.startsWith("values-") && java.io.File(res, "$it/strings_b.xml").exists()) }
        assertEquals(17, dirs.size)
        dirs.forEach { d ->
            val m = read(d)
            assertEquals(d, setOf("b_nx_bookmarks", "b_nx_note", "b_nx_author", "b_nx_open", "b_nx_page"), m.keys)
            assertTrue(d, m["b_nx_page"]!!.contains("%1\$d")); assertTrue(d, m["b_nx_note"]!!.contains("%1\$s"))
        }
    }

    @Test fun fileNames() {
        assertEquals("a b.md", NotesExport.fileName("a/b", NotesExport.Format.MD))
        assertEquals("Book (Anki).csv", NotesExport.fileName("Book", NotesExport.Format.ANKI))
        assertEquals("sutoor-notes.txt", NotesExport.fileName("  ", NotesExport.Format.TXT))
    }
}
