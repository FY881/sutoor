package app.sutoor.reader.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class QuranLangTest {
    @Test fun verseReferences() {
        fun one(s: String) = Quran.findRefs(s).single().second
        assertEquals(VerseRef(2, 255), one("قال تعالى (البقرة: 255) وكذلك"))
        assertEquals(VerseRef(3, 19), one("انظر [سورة آل عمران، الآية ١٩]"))
        assertEquals(VerseRef(2, 255), one("see (2:255)."))
        assertEquals(VerseRef(2, 255, 257), one("﴿الله لا إله إلا هو﴾ [البقرة: ٢٥٥-٢٥٧]"))
        assertEquals(VerseRef(1, 7), one("(Al-Faatiha 7)"))
        assertTrue(Quran.findRefs("(ص 45)").isEmpty())          // «page 45», not surah Sad
        assertTrue(Quran.findRefs("(الفاتحة: 9)").isEmpty())    // Al-Fatiha has 7 verses
        assertTrue(Quran.findRefs("(1:2) ratio (200:1)").none { it.second.surah > 114 })
        assertEquals(VerseRef(2, 255, 256), Quran.parseLink("https://${I18nJs.VERSE_HOST}/2/255-256"))
        assertNull(Quran.parseLink("https://example.com/2/255"))
    }

    @Test fun tanzilTextIsBundledVerbatim() {
        val f = listOf(File("src/main/assets/quran/tanzil-uthmani.txt.gz"), File("app/src/main/assets/quran/tanzil-uthmani.txt.gz")).first { it.exists() }
        val v = f.inputStream().use { Quran.load(it) }
        assertEquals(6236, v.size)
        assertTrue(v[1001L]!!.startsWith("بِسْمِ"))
        assertTrue(Quran.copyright.contains("Tanzil") && Quran.copyright.contains("Creative Commons Attribution 3.0"))
        assertEquals(114, QuranMeta.surahs.size); assertEquals(6236, QuranMeta.surahs.sumOf { it.ayas })
        assertTrue(Quran.looksQuranic(v[2255L]!!))
        assertFalse(Quran.looksQuranic("كان الجو جميلا في ذلك اليوم فخرجنا إلى الحديقة نلعب ونمرح"))
    }

    @Test fun religiousGuard() {
        assertTrue(ReligiousGuard.check("قال رسول الله صلى الله عليه وسلم: حدثنا").religious)
        assertTrue(ReligiousGuard.check("chapter one", "Fiqh, Islam").religious)
        assertFalse(ReligiousGuard.check("The cat sat on the mat and looked outside.").religious)
        assertFalse(ReligiousGuard.allowAutoDiacritics("﴿قُلْ هُوَ ٱللَّهُ أَحَدٌ﴾"))
    }

    @Test fun languageDetection() {
        assertEquals("ar", LanguageDetect.detect("كان يا ما كان في قديم الزمان مدينة جميلة على شاطئ البحر، يعيش فيها الناس في سعادة.")?.lang)
        assertEquals("fa", LanguageDetect.detect("روزی روزگاری در شهری کوچک پسری زندگی می‌کرد که کتاب خواندن را بسیار دوست داشت.")?.lang)
        assertEquals("ur", LanguageDetect.detect("ایک دفعہ کا ذکر ہے کہ ایک چھوٹے سے گاؤں میں ایک لڑکا رہتا تھا جسے کتابیں پڑھنا بہت پسند تھا۔")?.lang)
        assertEquals("ckb", LanguageDetect.detect("ڕۆژێک لە ڕۆژان لە شارێکی بچووکدا کوڕێک دەژیا کە زۆری حەز لە خوێندنەوەی کتێب بوو.")?.lang)
        assertEquals("he", LanguageDetect.detect("היה היה פעם ילד קטן שאהב מאוד לקרוא ספרים בכל ערב לפני השינה.")?.lang)
        assertEquals("en", LanguageDetect.detect("It was the best of times, it was the worst of times, it was the age of wisdom and the age of foolishness.")?.lang)
        assertEquals("fr", LanguageDetect.detect("Il était une fois une petite fille qui vivait dans une maison au bord de la forêt avec sa mère.")?.lang)
        assertEquals("de", LanguageDetect.detect("Es war einmal ein kleines Mädchen, das mit seiner Mutter in einem Haus am Rande des Waldes lebte und nicht allein war.")?.lang)
        assertEquals("ja", LanguageDetect.detect("むかしむかし、ある村に本を読むのが大好きな男の子が住んでいました。毎晩寝る前に本を読みました。")?.lang)
        assertEquals("zh", LanguageDetect.detect("从前有一个小男孩，他非常喜欢读书，每天晚上睡觉前都要读一本书，他的梦想是成为作家。")?.lang)
        assertEquals("ru", LanguageDetect.detect("Жил-был мальчик, который очень любил читать книги и каждый вечер читал перед сном.")?.lang)
        assertNull(LanguageDetect.detect("12 34"))
        assertFalse(LanguageDetect.hyphenates("ar")); assertTrue(LanguageDetect.hyphenates("de"))
        assertEquals(false, I18nReader.hyphens("he", true)); assertEquals(true, I18nReader.hyphens("en", true)); assertEquals(true, I18nReader.hyphens("ar", true, byLanguage = false))
    }
}
