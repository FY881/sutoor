package app.sutoor.reader.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningTest {
    @Test fun sm2Schedules() {
        var c = SrsCard("كتاب")
        c = Sm2.review(c, Sm2.Grade.GOOD, 100); assertEquals(1, c.intervalDays); assertEquals(101, c.dueDay)
        c = Sm2.review(c, Sm2.Grade.GOOD, 101); assertEquals(6, c.intervalDays)
        c = Sm2.review(c, Sm2.Grade.GOOD, 107); assertTrue(c.intervalDays in 14..16)
        val lapsed = Sm2.review(c, Sm2.Grade.AGAIN, 120)
        assertEquals(1, lapsed.intervalDays); assertEquals(0, lapsed.reps); assertEquals(1, lapsed.lapses); assertTrue(lapsed.ease < c.ease)
        assertTrue(Sm2.review(SrsCard("x", ease = 1.3), Sm2.Grade.AGAIN, 0).ease >= 1.3)
        val easy = Sm2.review(Sm2.review(SrsCard("y"), Sm2.Grade.EASY, 0), Sm2.Grade.EASY, 1)
        assertTrue(easy.intervalDays > 6)
    }

    @Test fun ankiExport() {
        val tsv = Sm2.ankiTsv(listOf(SrsCard("word\tone", "line\nbreak"))) { "def" }
        assertTrue(tsv.startsWith("#separator:tab"))
        assertTrue(tsv.lines().any { it == "word one\tdef\tline break" })
    }

    @Test fun dictionaryKeys() {
        assertEquals("headword" to "a definition\nline 2", DictCatalog.parseTsvLine("headword\ta definition\\nline 2"))
        assertEquals(null, DictCatalog.parseTsvLine("# comment"))
        assertTrue(DictCatalog.keys("يكتبون").contains("كتب"))
        assertTrue(DictCatalog.keys("الكتاب").contains("كتاب"))
        assertTrue(DictCatalog.keys("Books").contains("book"))
        assertEquals(10, DictCatalog.packs.size)
    }

    @Test fun parallelAlignment() {
        // translation merged chapters 2+3 of the original
        assertEquals(listOf(0, 1, 1, 2), ParallelAlign.align(listOf(100, 50, 50, 100), listOf(100, 100, 100)))
        assertEquals(listOf(0, 1, 2), ParallelAlign.align(listOf(10, 10, 10), listOf(30, 30, 30)))
    }

    @Test fun interlinearAndTranslatePrompt() {
        val html = Interlinear.ruby("The cat <sat>.") { if (it == "cat") "قطة" else null }
        assertEquals("The <ruby>cat<rt>قطة</rt></ruby> &lt;sat&gt;.", html)
        assertTrue(ContextTranslate.prompt("hello", "say hello", "ar").contains("Arabic"))
        assertTrue(ContextTranslate.prompt("بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ ﴿١﴾", null, "en").startsWith(ReligiousGuard.SYSTEM_RULES))
    }

    @Test fun scriptFontsAndJs() {
        assertEquals("Aran", ScriptFonts.forLanguage("ur").script)
        assertEquals(2.2, ScriptFonts.forLanguage("ur").lineHeight, 0.0)
        assertEquals("Latn", ScriptFonts.forLanguage(null).script)
        val js = I18nJs.script(ReaderTextOptions(diacritics = DiacriticsMode.HIDE, lang = "ar"), "{}")
        assertTrue(js.contains("\"diac\":\"HIDE\"") && js.contains("sutoor-quran") && js.contains(I18nJs.VERSE_HOST))
    }
}
