package app.sutoor.reader

import app.sutoor.reader.stats.*
import org.junit.Assert.*
import org.junit.Test

class TrackDStatsTest {
    private fun s(day: Long, sec: Int, pages: Int = 5, words: Int = 800, book: Long = 1, lang: String? = "ar") =
        Session(0, book, 0, 0, sec, pages, words, lang, day)

    @Test fun activeTimeIgnoresIdleGaps() {
        val start = 0L
        val events = listOf(30_000L, 60_000L, 60_000L + 10 * 60_000L)
        val ms = SessionMath.activeMs(events, start, 60_000L + 10 * 60_000L + 20_000L)
        assertEquals(60_000L + SessionMath.IDLE_MS / 6 + 20_000L, ms)
    }

    @Test fun wpmNeedsEnoughSessionsPerLanguage() {
        val l = listOf(s(1, 600, words = 1500), s(2, 600, words = 1500), s(3, 600, words = 1500), s(4, 600, words = 6000, lang = "en"))
        assertEquals(150, SessionMath.wpm(l, "ar"))
        assertNull(SessionMath.wpm(l, "en"))
        assertEquals(7, SessionMath.minutesLeft(6, 165, 150))
        assertEquals(0, SessionMath.minutesLeft(0, 165, 150))
        assertEquals(3, SessionMath.positionsLeftInChapter(listOf("a", "a", "b", "b", "b", "b"), 3))
    }

    @Test fun goalMetByMinutesOrPages() {
        assertTrue(Goal("minutes", 15).met(DayTotal(1, 15 * 60, 1)))
        assertFalse(Goal("minutes", 15).met(DayTotal(1, 14 * 60, 99)))
        assertTrue(Goal("pages", 10).met(DayTotal(1, 10, 10)))
        assertEquals(0.5f, Goal("pages", 10).progress(DayTotal(1, 0, 5)), 1e-6f)
    }

    @Test fun streakCountsMetAndFrozenDaysAndTodayDoesNotBreak() {
        val met = setOf(1L, 2L, 3L, 5L, 6L)
        val r = Streaks.compute(met, frozen = setOf(4L), today = 7)
        assertEquals(6, r.current) // 1..6, today (7) not yet met
        assertFalse(r.todayMet)
        val r2 = Streaks.compute(met, frozen = emptySet(), today = 7)
        assertEquals(2, r2.current)
        assertEquals(3, r2.best)
    }

    @Test fun freezesAreEarnedAndSpentOnlyWhenTheyCoverTheGap() {
        val met = (1L..14L).toSet()            // 14 goal days → 2 freezes earned
        assertEquals(2, Streaks.bank(met, emptySet()))
        assertEquals(setOf(15L, 16L), Streaks.autoFreeze(met, emptySet(), today = 17))
        assertEquals(emptySet<Long>(), Streaks.autoFreeze(met, emptySet(), today = 18)) // 3 missed > bank
        assertEquals(emptySet<Long>(), Streaks.autoFreeze(met, emptySet(), today = 15)) // nothing missed yet
        assertEquals(1, Streaks.bank(met, setOf(15L)))
        assertEquals(0, Streaks.bank((1L..6L).toSet(), emptySet()))
    }

    @Test fun heatmapLevels() {
        val t = mapOf(1L to DayTotal(1, 90, 1), 2L to DayTotal(2, 400, 1), 4L to DayTotal(4, 250, 1))
        val l = Heatmap.levels(t, 1, 4).toMap()
        assertEquals(1, l[1L]); assertEquals(4, l[2L]); assertEquals(0, l[3L]); assertEquals(3, l[4L])
    }

    @Test fun planStatusSpreadsRemainingWork() {
        val p = Plan("x", "ramadan", "كتاب", target = 300, bookId = 1, startDay = 100, endDay = 129) // 30 days
        val st = Plans.status(p, done = 100, today = 109) // day 10
        assertEquals(21, st.daysLeft) // days 109..129 inclusive
        assertEquals(10, st.dailyTarget)
        assertEquals(100, st.expectedByToday)
        assertTrue(st.onTrack)
        assertFalse(st.finished)
        assertEquals(p, Plans.decode(Plans.encode(p)))
        assertNull(Plans.decode("bad"))
        val y = Plans.status(Plans.yearly(2026, 24, 0, 364), done = 24, today = 200)
        assertTrue(y.finished)
    }

    @Test fun bookStatsEta() {
        val l = listOf(s(1, 600, pages = 10), s(2, 600, pages = 10))
        val b = BookMath.stats(l, progression = 0.5, totalPositions = 100)
        assertEquals(1200, b.seconds)
        assertEquals(5, b.etaDays)
        assertEquals(1L, b.firstDay)
        assertNull(BookMath.stats(emptyList(), 0.0, 100).etaDays)
    }

    @Test fun yearSummaryAndWeek() {
        val l = listOf(s(1, 600, book = 1), s(2, 1200, book = 2), s(400, 60, book = 3))
        val y = YearMath.summary(2026, l, listOf(9L to 2L), { d -> if (d < 365) 2026 else 2027 }, bestStreak = 2)
        assertEquals(30, y.minutes)
        assertEquals(2L, y.topBookId)
        assertEquals(1, y.booksFinished)
        assertEquals(2, y.activeDays)
        val w = weekMinutes(SessionMath.totals(l), today = 2)
        assertEquals(7, w.size)
        assertEquals(20, w.last().second)
    }
}
