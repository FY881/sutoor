package app.sutoor.reader.design

import app.sutoor.reader.data.ReaderSettings
import app.sutoor.reader.modes.*
import app.sutoor.reader.surprises.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TrackEModesSurprisesTest {
    @Test fun elevenModes() {
        assertEquals(11, ReadingMode.entries.size)
        assertEquals(listOf(ReadingMode.LEARNER), ReadingMode.entries.filter { it.tier == app.sutoor.reader.ui.design.Tier.PLUS })
    }

    @Test fun quranMode_disablesAiAmbienceCelebrationsAnimations() {
        val f = ModeRules.flags(setOf(ReadingMode.QURAN, ReadingMode.BEDTIME))
        assertFalse(f.aiAllowed); assertFalse(f.ambienceAllowed); assertFalse(f.celebrationsAllowed); assertFalse(f.pageTurnAnimations)
        assertNull("no rain in Quran mode", f.ambience)
        assertTrue(f.warmLight >= 0.7f)
    }

    @Test fun kids_wins_theme_and_excludes_study() {
        val a = ModeRules.enter(setOf(ReadingMode.STUDY, ReadingMode.NIGHT), ReadingMode.KIDS)
        assertFalse(ReadingMode.STUDY in a)
        assertEquals("kids", ModeRules.flags(a).theme)
        assertFalse(ModeRules.flags(a).deleteAllowed)
        assertTrue(ReadingMode.FOCUS in ModeRules.enter(emptySet(), ReadingMode.EXAM))
    }

    @Test fun readerOverrides_restoreExactly() {
        val orig = ReaderSettings(themeId = "paper", fontSize = 1.1, brightness = -1f, orientation = "auto", fontId = "cairo")
        val on = ModeRules.readerOverrides(setOf(ReadingMode.NIGHT, ReadingMode.KIDS, ReadingMode.QURAN, ReadingMode.COMMUTE), orig)
        assertEquals("amoled", on.themeId); assertTrue(on.fontSize > 1.3); assertEquals("portrait", on.orientation); assertFalse(on.flipAnimation)
        val snap = ModeRules.decode(ModeRules.encode(orig))
        assertEquals(orig, ModeRules.restore(on, snap))
    }

    @Test fun nightWindow_focus_exam_ramadan_bedtime_kids_quran() {
        assertTrue(NightWindow.isNight(LocalTime.of(23, 0)))
        assertTrue(NightWindow.isNight(LocalTime.of(5, 59)))
        assertFalse(NightWindow.isNight(LocalTime.of(12, 0)))
        assertTrue(FocusTimer.finished(2000, 1000)); assertFalse(FocusTimer.finished(500, 1000)); assertFalse(FocusTimer.finished(500, 0))
        val p = ExamPlanner.plan(300, LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 11), reviewDays = 1)
        assertEquals(10, p.daysLeft); assertEquals(34, p.pagesPerDay)
        assertTrue(ExamPlanner.plan(10, LocalDate.of(2026, 10, 11), LocalDate.of(2026, 10, 11)).overdue)
        assertEquals(21, RamadanPlan.pagesPerDay(1, 0))
        assertTrue(RamadanPlan.pagesPerDay(15, 300, doubleLastTen = true) < RamadanPlan.pagesPerDay(15, 300, doubleLastTen = false))
        assertEquals(0, RamadanPlan.pagesPerDay(10, 604))
        assertEquals(10, Bedtime.timerMinutes(10, 60)); assertEquals(45, Bedtime.timerMinutes(500, 60))
        val q = KidsGate.question(42); assertTrue(KidsGate.check(q, q.answer.toString())); assertFalse(KidsGate.check(q, "x"))
        assertTrue(KidsGate.limitReached(31, 30)); assertFalse(KidsGate.limitReached(100, 0))
        val verse = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ ۝ الْحَمْدُ لِلَّهِ رَبِّ الْعَالَمِينَ ۝ الرَّحْمَٰنِ الرَّحِيمِ ۝ مَالِكِ يَوْمِ الدِّينِ ۝ إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ ۝"
        assertTrue(QuranDetector.looksQuranic(verse))
        assertFalse(QuranDetector.looksQuranic("كان يا ما كان في قديم الزمان رجل يحب القراءة كثيرًا ويقرأ كل يوم."))
        assertEquals(1, StudyCards.fromQuotes(listOf("القراءة غذاء العقل والروح معًا", "قصير")).size)
    }

    @Test fun streak_freezes_badges() {
        val today = LocalDate.of(2026, 10, 12)
        val days = (0L until 14).map { today.minusDays(it) }.toSet() - today.minusDays(3)
        val s = Streak.compute(days, today)
        assertEquals("missed day frozen, not broken", 13, s.current)
        assertEquals(1, s.frozenDays)
        assertEquals(7, Streak.newBadge(6, 7)); assertNull(Streak.newBadge(7, 8)); assertEquals(30, Streak.newBadge(29, 31))
        val broken = Streak.compute(setOf(today.minusDays(5), today.minusDays(4)), today)
        assertEquals(0, broken.current); assertEquals(2, broken.longest)
        assertEquals(0, Streak.compute(emptySet(), today).current)
    }

    @Test fun surprisesLogic() {
        assertEquals(17, Surprise.entries.size)
        assertEquals((1..17).toList(), Surprise.entries.map { it.number })
        assertFalse(Surprise.PAGE_SOUND.defaultOn)
        val fin = FinishCelebration.summary(300, 12, listOf("قصير", "هذه جملة جميلة متوسطة الطول تصلح أن تكون أجمل اقتباس في الكتاب كله."), quranMode = true)
        assertFalse(fin.confetti); assertTrue(fin.showDua); assertTrue(fin.bestQuote!!.startsWith("هذه"))
        assertTrue(Milestones.thousandPages(1000, false)); assertFalse(Milestones.thousandPages(1500, true))
        val qs = listOf("a", "b", "c", "d")
        val d = LocalDate.of(2026, 10, 12)
        assertEquals(QuoteOfDay.pick(qs, d), QuoteOfDay.pick(qs, d))
        for (k in 0L..40L) assertNotEquals(QuoteOfDay.pick(qs, d.plusDays(k)), QuoteOfDay.pick(qs, d.plusDays(k + 1)))
        assertEquals(qs.toSet(), (0L until 4L).map { QuoteOfDay.pick(qs, d.plusDays(it)) }.toSet())
        assertNull(QuoteOfDay.pick(emptyList(), d))
        val year = 365L * 24 * 3600 * 1000
        assertTrue(FromPast.shouldShow(1, 1 + year)); assertFalse(FromPast.shouldShow(1, year / 2)); assertFalse(FromPast.shouldShow(0, year * 3))
        assertEquals("first", FromPast.firstQuote(listOf(5L to "second", 2L to "first")))
        assertEquals("صباح الخير", Greeting.text(8, true)); assertEquals("Good evening, Omar", Greeting.text(19, false, "Omar"))
        val now = 100L * 24 * 3600 * 1000
        val c = Comeback.pick(listOf(Comeback.Candidate(1, now - 40L * 24 * 3600 * 1000, 0.5), Comeback.Candidate(2, now - 2L * 24 * 3600 * 1000, 0.6)), now, emptySet())
        assertEquals(1L, c?.bookId)
        assertNull(Comeback.pick(listOf(Comeback.Candidate(1, now - 40L * 24 * 3600 * 1000, 0.5)), now, setOf(1L)))
        assertTrue(EasterEggs.isSearchTrigger(" سطور ")); assertTrue(EasterEggs.isSearchTrigger("Sutoor"))
        var n = 0; var last = 0L
        for (i in 1..7) { n = EasterEggs.tap(n, last, i * 300L); last = i * 300L }
        assertTrue(EasterEggs.unlocked(n)); assertEquals(1, EasterEggs.tap(6, 0, 10_000))
        assertEquals("day_book", Days.today(LocalDate.of(2027, 4, 23))); assertNull(Days.today(LocalDate.of(2027, 4, 24)))
        val recap = YearRecap.build(listOf(YearRecap.BookRead("A", "X", d), YearRecap.BookRead("B", "X", d), YearRecap.BookRead("C", "Y", d)), 90, 12, listOf("quote one is here."))
        assertEquals(5, recap.size); assertEquals("3", recap[0].value); assertEquals("1.5", recap[1].value); assertEquals("X", recap[3].value)
        assertTrue(YearRecap.isRecapTime(LocalDate.of(2026, 12, 28), hijri = false))
        assertEquals(null, SeasonalSuggest.shouldSuggest(LocalDate.of(2026, 3, 1), true) { true })
        assertNotNull(SeasonalSuggest.shouldSuggest(LocalDate.of(2026, 3, 1), true) { false })
    }

    @Test fun coverTint_and_synth() {
        val red = 0xFFC62828.toInt(); val blue = 0xFF1565C0.toInt()
        val px = IntArray(100) { if (it < 70) red else if (it < 95) blue else 0xFFFFFFFF.toInt() }
        val mesh = CoverTint.extract(px, 0xFF051E25.toInt(), darkTheme = true)
        assertEquals(3, mesh.size)
        assertTrue(app.sutoor.reader.ui.design.ColorMath.r(mesh[0]) > app.sutoor.reader.ui.design.ColorMath.b(mesh[0]))
        assertTrue(CoverTint.extract(IntArray(10) { 0xFF808080.toInt() }, 0, true).isEmpty())
        for (s in AmbientSound.entries) {
            val buf = ShortArray(4096); Synth(s, 1).fill(buf, 0.5f)
            assertTrue("${s.id} not silent", buf.any { it.toInt() != 0 })
        }
        assertEquals(Synth.RATE * 90 / 1000, PageSound.samples().size)
        assertEquals(3, AmbientSound.entries.count { !it.plus })
    }
}
