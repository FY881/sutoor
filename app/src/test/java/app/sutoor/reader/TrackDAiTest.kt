package app.sutoor.reader

import app.sutoor.reader.ai.*
import org.junit.Assert.*
import org.junit.Test

class TrackDAiTest {
    private fun u(t: String, p: Double, pos: Int, href: String = "c1.xhtml") = TextUnit(t, p, pos, href, "الفصل")

    @Test fun chunkerGroupsAndNeverCrossesChapters() {
        val units = (1..20).map { u("جملة رقم $it في هذا الفصل الطويل نسبيًا.", it / 40.0, it, if (it <= 10) "a.xhtml" else "b.xhtml") }
        val ch = Chunker.chunk(units, size = 120)
        assertTrue(ch.size >= 4)
        assertTrue(ch.none { c -> c.text.contains("رقم 10 ") && c.text.contains("رقم 11 ") })
        assertEquals(ch.indices.toList(), ch.map { it.id })
        assertEquals(1, ch.first().position)
    }

    @Test fun bm25FindsArabicWithTashkeelAndArticle() {
        val chunks = Chunker.chunk(listOf(
            u("كان ابن خلدون مؤرخًا وعالم اجتماع، وكتب المقدمة الشهيرة.", 0.1, 3),
            u("تتحدث الصفحة عن الزراعة والري في وادي النيل.", 0.5, 10, "c2.xhtml"),
            u("The camel walked across the desert for days.", 0.9, 20, "c3.xhtml"),
        ), size = 50)
        val r = Bm25(chunks).search("المُقَدِّمَة لابن خلدون")
        assertEquals(3, r.first().first.position)
        assertEquals(20, Bm25(chunks).search("camel").first().first.position)
        // spoiler-free: restrict to what was read
        assertTrue(Bm25(chunks).search("camel", maxProgression = 0.6).isEmpty())
    }

    @Test fun textRankPicksCentralSentencesInOrder() {
        val s = listOf(
            "العمران البشري ضروري للإنسان لأن الإنسان مدني بالطبع.",
            "والعمران يحتاج إلى التعاون بين البشر في المدينة.",
            "وكان الطقس جميلًا في ذلك اليوم المشمس الهادئ.",
            "والتعاون بين البشر أساس العمران والمدينة والدولة.",
            "ثم ذهب الرجل إلى السوق واشترى بعض الخبز الطازج.",
            "فالإنسان مدني بالطبع ويحتاج إلى العمران والتعاون.",
        ).mapIndexed { i, t -> Sentence(t, i + 1, i / 10.0) }
        val top = TextRankSummarizer.summarize(s, 3)
        assertEquals(3, top.size)
        assertEquals(top.sortedBy { it.position }, top)
        assertTrue(top.none { it.text.contains("الطقس") })
    }

    @Test fun quranGuardDetects() {
        assertEquals(QuranGuard.Verdict.QURAN, QuranGuard.check("قال تعالى: ﴿اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ﴾"))
        assertEquals(QuranGuard.Verdict.QURAN, QuranGuard.check("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"))
        assertEquals(QuranGuard.Verdict.QURAN, QuranGuard.check("ذَٰلِكَ الْكِتَابُ لَا رَيْبَ ۛ فِيهِ ۛ هُدًى"))
        assertEquals(QuranGuard.Verdict.OK, QuranGuard.check("كان ابن خلدون مؤرخًا عظيمًا."))
        assertEquals(QuranGuard.Verdict.OK, QuranGuard.check("The history of the desert."))
    }

    @Test fun quotaIsHonestAndResetsDaily() {
        var s = AiQuota.State(day = 10, used = 0)
        // One generous fair-use limit for everyone (Sutoor is fully free).
        val lim = AiQuota.limit(ownKey = false)
        assertEquals(AiQuota.FAIR_USE_PER_DAY, lim)
        assertEquals(60, lim)
        repeat(60) { assertTrue(AiQuota.canUse(s, 10, lim)); s = AiQuota.consume(s, 10) }
        assertFalse(AiQuota.canUse(s, 10, lim))
        assertEquals(0, AiQuota.remaining(s, 10, lim))
        assertTrue(AiQuota.canUse(s, 11, lim))
        assertEquals(60, AiQuota.remaining(s, 11, lim))
        assertNull(AiQuota.limit(ownKey = true))
    }

    @Test fun citationsMapToPages() {
        val pages = Citations.pages("النقطة الأولى [1]. الثانية [2، 3]. من المقتطفات [E2]", listOf(4, 7, 9), listOf(11, 15))
        assertEquals(listOf(4, 7, 9, 15), pages)
    }

    @Test fun cardsParseAndCloze() {
        val c = Cards.parse("Q: ما العمران؟\nA: الاجتماع الإنساني\n- س: من المؤلف؟\nج: ابن خلدون")
        assertEquals(2, c.size)
        assertEquals("ابن خلدون", c[1].a)
        val z = Cards.cloze(listOf("الإنسان مدني بالطبع لا بد له من الاجتماع"))
        assertEquals(1, z.size)
        assertTrue(z[0].q.contains("_____"))
        assertFalse(z[0].q.contains(z[0].a))
    }

    @Test fun outlineMarkdownGroupsQuotesByChapter() {
        val md = Outline.markdown("المقدمة", "ابن خلدون", listOf("الباب الأول", "الباب الثاني"),
            listOf(Outline.Quote("الباب الثاني", "نص ب", null, 9, 0.6), Outline.Quote("الباب الأول", "نص أ", "ملاحظة", 3, 0.1)),
            mapOf("الباب الأول" to "عن العمران"), pageWord = "ص")
        assertTrue(md.startsWith("# المقدمة\n*ابن خلدون*"))
        assertTrue(md.indexOf("## الباب الأول") < md.indexOf("نص أ"))
        assertTrue(md.indexOf("نص أ") < md.indexOf("## الباب الثاني"))
        assertTrue(md.contains("- نص أ (ص 3)\n  - ملاحظة"))
        assertTrue(md.contains("> عن العمران"))
    }

    @Test fun mentionsOnlyFromReadPart() {
        val units = listOf(u("ظهر سليم في القرية أول مرة.", 0.1, 2), u("ثم مات سليم في النهاية.", 0.9, 80))
        val m = Mentions.find("سليم", units, maxProgression = 0.5)
        assertEquals(1, m.size)
        assertEquals(2, m[0].second)
    }

    @Test fun promptsCarryGuardrails() {
        assertTrue(Prompts.system(true, "egy").contains("Egyptian"))
        assertTrue(Prompts.system(false, "msa").contains("fatwa"))
        assertTrue(Prompts.summary(listOf(Sentence("أ", 1, 0.0))).contains("[1] أ"))
    }
}
