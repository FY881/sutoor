package app.sutoor.reader

import app.sutoor.reader.stats.*
import app.sutoor.reader.tts.AudiobookController
import app.sutoor.reader.tts.AudiobookFiles
import app.sutoor.reader.tts.AudiobookModel
import app.sutoor.reader.tts.AudioChapter
import app.sutoor.reader.tts.Chunks
import app.sutoor.reader.tts.QuoteOfDay
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrackDRound2Test {
    // ---------------------------------------------------------------- #108 sessions
    @Test fun recorderKeepsActiveTimeAndDistinctPages() {
        var t = 1_000_000_000_000L
        val r = SessionRecorder(7, "ar", fixed = false) { t }
        r.begin()
        r.onPosition(10)
        repeat(5) { i -> t += 40_000; r.onPosition(11 + i) }
        t += 40_000
        val s = r.end()!!
        assertEquals(7, s.bookId)
        assertEquals(240, s.seconds)
        assertEquals(5, s.pages)
        assertEquals(5 * SessionMath.wordsPerPosition(false, "ar"), s.words)
        assertFalse(r.running)
    }

    @Test fun recorderDropsAccidentalOpensAndCapsIdle() {
        var t = 1_000_000_000_000L
        val r = SessionRecorder(1, "en", fixed = false) { t }
        r.begin(); t += 5_000
        assertNull(r.end())
        r.begin(); r.onPosition(1); t += 60 * 60_000L; r.onPosition(2) // one hour without turning a page
        val s = r.end()!!
        assertEquals((SessionMath.IDLE_MS / 6 / 1000).toInt(), s.seconds)
    }

    @Test fun samePositionIsNotAPage() {
        var t = 1_000_000_000_000L
        val r = SessionRecorder(1, "en", fixed = true) { t }
        r.onPosition(3); t += 30_000; r.onPosition(3); t += 30_000; r.onPosition(4); t += 1_000
        assertEquals(1, r.end()!!.pages)
    }

    // ---------------------------------------------------------------- #112 Hijri calendar
    @Test fun ramadanIsMonthNine() {
        val r = IslamicCalendar.ramadan(1447)!!
        val first = IslamicCalendar.of(r.first)!!
        assertEquals(9, first.month); assertEquals(1, first.day); assertEquals(1447, first.year)
        assertTrue((r.last - r.first + 1) in 29..30)
        assertEquals(10, IslamicCalendar.of(r.last + 1)!!.month)
        // 1 Ramadan 1447 falls in February 2026 (Umm al-Qura)
        val g = LocalDate.ofEpochDay(r.first)
        assertEquals(2026, g.year); assertEquals(2, g.monthValue)
    }

    @Test fun nextRamadanNeverInThePast() {
        val today = LocalDate.of(2026, 10, 12).toEpochDay()
        val r = IslamicCalendar.nextRamadan(today)!!
        assertTrue(r.last >= today)
        assertEquals(1448, IslamicCalendar.of(r.first)!!.year)
        val during = IslamicCalendar.ramadan(1447)!!.first + 3
        assertEquals(IslamicCalendar.ramadan(1447), IslamicCalendar.nextRamadan(during))
        assertEquals(0, IslamicCalendar.daysUntil(during, IslamicCalendar.nextRamadan(during)!!))
    }

    @Test fun ramadanSuggestionOnlyTwoWeeksBeforeAndOncePerYear() {
        val r = IslamicCalendar.ramadan(1448)!!
        assertNull(IslamicCalendar.shouldSuggestRamadan(r.first - 40, 0))
        assertEquals(1448, IslamicCalendar.shouldSuggestRamadan(r.first - 10, 0))
        assertNull(IslamicCalendar.shouldSuggestRamadan(r.first - 10, 1448))
    }

    @Test fun hijriYearBoundsAndFormat() {
        val b = IslamicCalendar.yearBounds(1447)!!
        assertTrue((b.last - b.first + 1) in 353..356)
        assertEquals("1 رمضان 1447 هـ", IslamicCalendar.format(IslamicCalendar.HDate(1447, 9, 1), true))
        assertEquals("1 Ramadan 1447 AH", IslamicCalendar.format(IslamicCalendar.HDate(1447, 9, 1), false))
    }

    // ---------------------------------------------------------------- stats model (#109, #111, #112)
    @Test fun statsModelFromSnapshot() {
        val today = LocalDate.of(2026, 10, 12).toEpochDay()
        val sessions = (0..9).map { i -> Session(i.toLong(), if (i % 2 == 0) 1 else 2, 0, 0, 20 * 60, 12, 2000, "ar", today - i) }
        val totals = SessionMath.totals(sessions)
        val goal = Goal("minutes", 15)
        val met = totals.values.filter { goal.met(it) }.map { it.day }.toSet()
        val snap = StatsSnapshot(today, totals, goal, Streaks.compute(met, emptySet(), today), met, emptySet(), sessions, listOf(1L to today - 2))
        val plan = Plans.yearly(2026, 12, LocalDate.of(2026, 1, 1).toEpochDay(), LocalDate.of(2026, 12, 31).toEpochDay())
        val m = StatsModels.build(snap, plus = true, titleOf = { "B$it" }, arabic = true, plans = listOf(plan)) { 1 }
        assertEquals(20, m.todayMinutes)
        assertTrue(m.goalMet)
        assertEquals(10, m.streak.current)
        assertEquals(7, m.week.size)
        assertEquals(182, m.heat.size)
        assertEquals(1, m.year.booksFinished)
        assertEquals(200, m.year.minutes)
        assertEquals(1, m.plans.size)
        assertEquals("B1", m.sessions.first().title)
        assertNotNull(m.hijriToday)
        assertEquals(snap.readingDays.size, 10)
        assertEquals(120, snap.totalPages)
    }

    // ---------------------------------------------------------------- #95 export chunks
    @Test fun chunksPackSentencesUnderLimit() {
        val s = listOf("أ".repeat(30), "ب".repeat(30), "ج".repeat(30), "")
        val c = Chunks.group(s, 70)
        assertEquals(2, c.size)
        assertTrue(c.all { it.length <= 70 })
        val long = Chunks.group(listOf(("كلمة ").repeat(50)), 60)
        assertTrue(long.size >= 4); assertTrue(long.all { it.length <= 60 })
        assertEquals("مقدمة ابن خلدون - الفصل 1", Chunks.fileName("مقدمة ابن خلدون - الفصل 1"))
        assertEquals("a b c", Chunks.fileName("a/b:c"))
        assertEquals("Sutoor", Chunks.fileName("  "))
    }

    // ---------------------------------------------------------------- #98 / #96 audiobooks, #113 widgets
    @Test fun audiobookHelpers() {
        assertEquals("Book - ", AudiobookFiles.commonPrefix(listOf("Book - 01.mp3", "Book - 02.mp3", "Book - 10.mp3")))
        val g = 2 * AudiobookController.FILE_SPAN + 12_345
        assertEquals(2 to 12_345L, AudiobookController.split(g))
        val m = AudiobookModel("t", emptyList(), listOf(AudioChapter(0, "a"), AudioChapter(60_000, "b"), AudioChapter(120_000, "c")), 0, 90_000, 200_000, true, 1f, emptyList(), null, 0, false)
        assertEquals(1, m.currentChapter)
    }

    @Test fun quoteOfDayIsStableAndInRange() {
        val d = LocalDate.of(2026, 10, 12).toEpochDay()
        assertEquals(QuoteOfDay.index(17, d), QuoteOfDay.index(17, d))
        (0 until 400).forEach { assertTrue(QuoteOfDay.index(17, d + it) in 0 until 17) }
        assertTrue((0 until 60).map { QuoteOfDay.index(5, d + it) }.toSet().size > 1)
        assertEquals(0, QuoteOfDay.index(0, d))
    }
}
