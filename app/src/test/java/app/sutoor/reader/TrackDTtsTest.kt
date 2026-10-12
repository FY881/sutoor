package app.sutoor.reader

import app.sutoor.reader.tts.*
import org.junit.Assert.*
import org.junit.Test

class TrackDTtsTest {

    @Test fun speedsGoUpToThreeAndWrap() {
        assertEquals(3f, TtsSpeeds.steps.last())
        assertEquals(1.25f, TtsSpeeds.next(1f))
        assertEquals(0.5f, TtsSpeeds.next(3f))
        assertEquals("1.5×", TtsSpeeds.label(1.5f))
        assertEquals("2×", TtsSpeeds.label(2f))
    }

    @Test fun normalizeIgnoresTashkeelAndHamza() {
        assertEquals(ArabicText.normalize("الكتاب"), ArabicText.normalize("الْكِتَابُ"))
        assertEquals("احمد", ArabicText.normalize("أحمد"))
        assertEquals("مدرسه", ArabicText.normalize("مدرسة"))
        assertEquals("علي", ArabicText.normalize("على"))
    }

    @Test fun lexiconReplacesWholeWordsAndKeepsPrefixes() {
        val lex = Lexicon(listOf(LexEntry("عمر", "عُمَر"), LexEntry("GPU", "جي بي يو")))
        assertEquals("قال عُمَر كلمته", lex.apply("قال عمر كلمته"))
        assertEquals("وعُمَر حاضر", lex.apply("وعمر حاضر"))
        assertEquals("عمرو ليس عمر", lex.apply("عمرو ليس عمر").let { it.replace("عُمَر", "عمر") }) // عمرو untouched
        assertTrue(lex.apply("عمرو").startsWith("عمرو"))
        assertEquals("كرت جي بي يو", lex.apply("كرت GPU"))
    }

    @Test fun lexiconParseAndFormatRoundTrip() {
        val e = Lexicon.parse("عمر = عُمَر\nبلا علامة\nمصر=مِصْر")
        assertEquals(2, e.size)
        assertEquals("مِصْر", e[1].say)
        assertEquals(e, Lexicon.parse(Lexicon.format(e)))
    }

    @Test fun sentenceRangesSplitArabicAndLatin() {
        val t = "هذا أول. وهذا ثانٍ؟ Third one! «رابع»."
        val r = Sentences.ranges(t).map { t.substring(it.first, it.last + 1) }
        assertEquals(listOf("هذا أول.", "وهذا ثانٍ؟", "Third one!", "«رابع»."), r)
    }

    @Test fun sentenceRangesRespectMaxLength() {
        val t = ("كلمة ".repeat(200)).trim()
        val r = Sentences.ranges(t, max = 100)
        assertTrue(r.size > 5)
        assertTrue(r.all { it.last - it.first + 1 <= 100 })
    }

    @Test fun languageByParagraph() {
        assertEquals("ar", LangSwitch.languageFor("هذه فقرة عربية", "en"))
        assertEquals("en", LangSwitch.languageFor("This is English text", "ar"))
        assertEquals("fr", LangSwitch.languageFor("C'est un texte", "fr"))
        assertEquals("fa", LangSwitch.languageFor("این یک متن است", "fa"))
        assertEquals("he", LangSwitch.languageFor("שלום עולם", "ar"))
        assertEquals("ar", LangSwitch.languageFor("123 ...", "ar"))
    }

    @Test fun voiceRankingPrefersInstalledOfflineHighQuality() {
        val v = listOf(
            VoiceInfo("net-hi", "ar-SA", 500, networkRequired = true, installed = true),
            VoiceInfo("local-mid", "ar-EG", 300, networkRequired = false, installed = true),
            VoiceInfo("missing", "ar-EG", 500, networkRequired = false, installed = false),
            VoiceInfo("en", "en-US", 500, networkRequired = false, installed = true),
        )
        val r = VoiceRanker.rank(v, "ar", "EG")
        assertEquals(listOf("local-mid", "net-hi", "missing"), r.map { it.name })
    }

    @Test fun audioSyncInterpolates() {
        val m = AudioSyncMap(listOf(0L to 0.0, 60_000L to 0.1, 120_000L to 0.3))
        assertEquals(0.05, m.progressionAt(30_000)!!, 1e-9)
        assertEquals(0.2, m.progressionAt(90_000)!!, 1e-9)
        assertEquals(90_000L, m.msAt(0.2))
        val back = AudioSyncMap.decode(m.encode())
        assertEquals(m.anchors, back.anchors)
        assertNull(AudioSyncMap(emptyList()).progressionAt(5))
    }

    @Test fun m4bNeroChaptersParse() {
        fun box(type: String, body: ByteArray): ByteArray {
            val size = 8 + body.size
            return byteArrayOf((size shr 24).toByte(), (size shr 16).toByte(), (size shr 8).toByte(), size.toByte()) + type.toByteArray(Charsets.ISO_8859_1) + body
        }
        fun long(v: Long) = ByteArray(8) { i -> (v shr (56 - 8 * i)).toByte() }
        val t1 = "المقدمة".toByteArray(Charsets.UTF_8); val t2 = "Chapter 2".toByteArray(Charsets.UTF_8)
        val chplBody = byteArrayOf(1, 0, 0, 0) + byteArrayOf(0, 0, 0, 0) + byteArrayOf(2) +
            long(0) + byteArrayOf(t1.size.toByte()) + t1 + long(65_000L * 10_000) + byteArrayOf(t2.size.toByte()) + t2
        val file = box("ftyp", "M4B ".toByteArray()) + box("moov", box("mvhd", ByteArray(4)) + box("udta", box("chpl", chplBody)))
        val ch = M4bChapters.parse(file)
        assertEquals(2, ch.size)
        assertEquals(AudioChapter(0, "المقدمة"), ch[0])
        assertEquals(65_000L, ch[1].startMs)
        assertTrue(M4bChapters.parse(ByteArray(10)).isEmpty())
    }

    @Test fun wavMergeConcatenatesData() {
        fun wav(vararg samples: Byte) = Wav.header(16000, 1, 16, samples.size) + samples
        val merged = Wav.merge(listOf(wav(1, 2, 3, 4), wav(5, 6)))!!
        val info = Wav.parse(merged)!!
        assertEquals(16000, info.sampleRate)
        assertEquals(6, info.dataSize)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6), merged.copyOfRange(info.dataOffset, info.dataOffset + 6))
        assertNull(Wav.merge(listOf(ByteArray(3))))
    }

    @Test fun naturalOrderAndDuration() {
        assertEquals(listOf("1.mp3", "2.mp3", "10.mp3"), listOf("10.mp3", "2.mp3", "1.mp3").sortedWith(NaturalOrder))
        assertEquals("4:07", formatDuration(247_000))
        assertEquals("1:02:05", formatDuration(3_725_000))
    }
}
