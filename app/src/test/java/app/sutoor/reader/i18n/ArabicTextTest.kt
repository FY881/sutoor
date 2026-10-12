package app.sutoor.reader.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArabicTextTest {
    @Test fun normalizeFoldsHamzaAlefYaTaMarbutaAndMarks() {
        assertEquals(ArabicText.normalize("إسلام"), ArabicText.normalize("اسلام"))
        assertEquals(ArabicText.normalize("مُسْتَشْفَى"), ArabicText.normalize("مستشفي"))
        assertEquals(ArabicText.normalize("مدرسة"), ArabicText.normalize("مدرسه"))
        assertEquals("كتاب", ArabicText.normalize("كـتـاب"))
        assertEquals("123", ArabicText.normalize("١٢٣"))
        assertEquals(ArabicText.normalize("کتاب"), ArabicText.normalize("كتاب")) // Persian kaf
    }

    @Test fun findHighlightsOriginalText() {
        val t = "قالَ الشّاعرُ: أَحمدُ يقرأ، وأحمد يكتب."
        val r = ArabicText.find(t, "احمد")
        assertEquals(2, r.size)
        assertEquals("أَحمدُ", t.substring(r[0].first, r[0].last + 1))
        assertEquals("أحمد", t.substring(r[1].first, r[1].last + 1))
        assertTrue(ArabicText.find(t, "").isEmpty())
    }

    @Test fun diacriticsModes() {
        val s = "كُتِبَ الدَّرْسُ"
        assertEquals("كتب الدرس", ArabicText.stripDiacritics(s))
        assertEquals("كُتب الدّرس", ArabicText.lightDiacritics(s))
        assertEquals(s, ArabicText.applyDiacritics(s, DiacriticsMode.SHOW))
        assertTrue(ArabicText.diacriticDensity("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ") > 0.5)
        assertTrue(ArabicText.diacriticDensity("بسم الله") == 0.0)
    }

    @Test fun stemmerFindsRoot() {
        for (w in listOf("الكتاب", "يكتبون", "كتابه", "كاتب", "مكتوب", "كتب")) assertEquals(w, "كتب", ArabicMorph.stem(w))
        assertEquals("درس", ArabicMorph.stem("المدرسة").let { ArabicMorph.root("مدرسة") ?: it })
        assertEquals("علم", ArabicMorph.root("معلوم"))
    }

    @Test fun morphSearch() {
        val t = "قرأ الكتاب ثم رأى الكتّاب يكتبون، وكتابه على المكتب."
        val words = ArabicMorph.findByRoot(t, "كتب").map { t.substring(it) }
        assertTrue(words.toString(), words.containsAll(listOf("الكتاب", "يكتبون", "وكتابه")))
    }

    @Test fun pattern() {
        assertEquals("مفعول", ArabicMorph.pattern("مكتوب"))
        assertEquals("فاعل", ArabicMorph.pattern("كاتب"))
        val sib = ArabicMorph.siblings("الكاتب كتب كتابا في المكتبة ومكتوب", "كتاب")
        assertTrue(sib.toString(), sib.contains("كتب") && sib.contains("الكاتب"))
    }
}
