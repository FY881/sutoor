package app.sutoor.reader.stats

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Pure statistics logic (no Android types) — JVM unit-tested in TrackDStatsTest.
 * Days are "epoch days" in the user's local zone (LocalDate.toEpochDay()).
 * #108 sessions · #109 goal + streak with freeze days · #110 personal time left · #111 heatmap/year ·
 * #112 plans (yearly books, Ramadan khatma, by-date plans) · #114 per-book stats.
 */

data class Session(
    val id: Long, val bookId: Long, val start: Long, val end: Long, val seconds: Int, val pages: Int, val words: Int,
    val lang: String?, val day: Long,
)

data class DayTotal(val day: Long, val seconds: Int, val pages: Int)

object SessionMath {
    /** Shortest session kept (ReadEra-style accidental opens are ignored). */
    const val MIN_SECONDS = 20
    /** No page change for longer than this = idle; idle time is not counted. */
    const val IDLE_MS = 3 * 60_000L

    /** Words per Readium position: EPUB positions are ~1024 chars; fixed layout = one page. */
    fun wordsPerPosition(fixed: Boolean, lang: String?): Int = when {
        fixed -> 250
        lang?.startsWith("ar") == true || lang?.startsWith("fa") == true || lang?.startsWith("ur") == true -> 165
        lang?.startsWith("zh") == true || lang?.startsWith("ja") == true -> 400
        else -> 175
    }

    /** Active reading ms from page-change timestamps: gaps longer than [IDLE_MS] count as [IDLE_MS] / 6 (a glance). */
    fun activeMs(events: List<Long>, start: Long, end: Long): Long {
        val pts = (listOf(start) + events.filter { it in start..end } + listOf(end)).sorted()
        var total = 0L
        for (i in 1 until pts.size) {
            val gap = pts[i] - pts[i - 1]
            total += if (gap > IDLE_MS) IDLE_MS / 6 else gap
        }
        return total
    }

    fun totals(sessions: List<Session>): Map<Long, DayTotal> = sessions.groupBy { it.day }.mapValues { (d, l) -> DayTotal(d, l.sumOf { it.seconds }, l.sumOf { it.pages }) }

    /** Personal reading speed (words/min) for a language, from at least [minSessions] sessions; null = not enough data. */
    fun wpm(sessions: List<Session>, lang: String?, minSessions: Int = 3): Int? {
        val base = lang?.substringBefore('-')
        val l = sessions.filter { it.seconds >= 60 && it.words > 0 && (base == null || it.lang?.substringBefore('-') == base) }
        if (l.size < minSessions) return null
        val words = l.sumOf { it.words }.toDouble()
        val minutes = l.sumOf { it.seconds } / 60.0
        if (minutes <= 0) return null
        return (words / minutes).roundToInt().coerceIn(40, 1200)
    }

    fun defaultWpm(lang: String?) = if (lang?.startsWith("ar") == true) 150 else 200

    /** Minutes left for [positionsLeft] positions at [wpm] (#110). */
    fun minutesLeft(positionsLeft: Int, wordsPerPosition: Int, wpm: Int): Int =
        if (positionsLeft <= 0 || wpm <= 0) 0 else max(1, ceil(positionsLeft * wordsPerPosition / wpm.toDouble()).toInt())

    /** Positions left until the end of the current chapter, from the positions' hrefs and the 1-based position. */
    fun positionsLeftInChapter(hrefs: List<String>, position: Int): Int {
        if (position < 1 || position > hrefs.size) return 0
        val h = hrefs[position - 1]
        return hrefs.lastIndexOf(h) - (position - 1)
    }
}

/** Daily goal (#109). */
data class Goal(val type: String = "minutes", val target: Int = 15) { // type: minutes | pages
    fun met(t: DayTotal?): Boolean = t != null && (if (type == "pages") t.pages >= target else t.seconds >= target * 60)
    fun progress(t: DayTotal?): Float = if (t == null || target <= 0) 0f else ((if (type == "pages") t.pages.toFloat() else t.seconds / 60f) / target).coerceIn(0f, 1f)
}

/**
 * Streak with freeze days (#109): a day counts when the goal is met or the day is frozen. Freezes are earned one per
 * [EARN_EVERY] goal days (at most [MAX_BANK] in the bank) and are spent automatically on a missed day — the streak
 * stays humane without nagging. Today never breaks the streak until it is over.
 */
object Streaks {
    const val EARN_EVERY = 7
    const val MAX_BANK = 2

    data class Result(val current: Int, val best: Int, val bank: Int, val todayMet: Boolean)

    fun earned(metDays: Set<Long>): Int = metDays.size / EARN_EVERY
    fun bank(metDays: Set<Long>, frozen: Set<Long>): Int = (earned(metDays) - frozen.size).coerceIn(0, MAX_BANK)

    fun compute(metDays: Set<Long>, frozen: Set<Long>, today: Long): Result {
        val ok = metDays + frozen
        val todayMet = today in metDays
        var d = if (today in ok) today else today - 1
        var cur = 0
        while (d in ok) { cur++; d-- }
        // best run over history
        var best = 0; var run = 0; var prev = Long.MIN_VALUE
        for (day in ok.sorted()) { run = if (day == prev + 1) run + 1 else 1; best = max(best, run); prev = day }
        return Result(cur, max(best, cur), bank(metDays, frozen), todayMet)
    }

    /**
     * Days to freeze now so a live streak survives: missed days between the last counted day and yesterday, if the
     * bank covers all of them (we never half-save a streak). Returns empty when nothing should be frozen.
     */
    fun autoFreeze(metDays: Set<Long>, frozen: Set<Long>, today: Long): Set<Long> {
        val ok = metDays + frozen
        val last = ok.filter { it < today }.maxOrNull() ?: return emptySet()
        val missed = ((last + 1) until today).toSet()
        if (missed.isEmpty()) return emptySet()
        val bank = bank(metDays, frozen)
        return if (missed.size <= bank) missed else emptySet()
    }

    /** Milestones that earn a badge (FINAL_PLAN surprises: 7/30/100/365). */
    val milestones = listOf(7, 30, 100, 365)
}

/** Heatmap levels 0..4 for a set of days (#111). */
object Heatmap {
    fun levels(totals: Map<Long, DayTotal>, fromDay: Long, toDay: Long): List<Pair<Long, Int>> {
        val maxSec = totals.values.filter { it.day in fromDay..toDay }.maxOfOrNull { it.seconds } ?: 0
        return (fromDay..toDay).map { d ->
            val s = totals[d]?.seconds ?: 0
            d to when {
                s <= 0 || maxSec <= 0 -> 0
                s >= maxSec * 0.75 -> 4
                s >= maxSec * 0.5 -> 3
                s >= maxSec * 0.25 -> 2
                else -> 1
            }
        }
    }
}

/** Year in books (#111 card). */
data class YearSummary(val year: Int, val minutes: Int, val pages: Int, val sessions: Int, val booksFinished: Int, val bestStreak: Int, val activeDays: Int, val topBookId: Long?)

object YearMath {
    fun summary(year: Int, sessions: List<Session>, finished: List<Pair<Long, Long>>, yearOfDay: (Long) -> Int, bestStreak: Int): YearSummary {
        val s = sessions.filter { yearOfDay(it.day) == year }
        val top = s.groupBy { it.bookId }.maxByOrNull { (_, l) -> l.sumOf { it.seconds } }?.key
        return YearSummary(year, s.sumOf { it.seconds } / 60, s.sumOf { it.pages }, s.size, finished.count { yearOfDay(it.second) == year }, bestStreak, s.map { it.day }.distinct().size, top)
    }
}

/** Reading plans (#112). Dates are epoch days; Hijri boundaries come from [HijriSource] on Android (IslamicCalendar). */
data class Plan(
    val id: String,
    val type: String,            // yearly_books | book_by_date | ramadan
    val title: String,
    val target: Int,             // books (yearly) or total positions/pages (book plans)
    val bookId: Long = 0,
    val startDay: Long,
    val endDay: Long,
)

data class PlanStatus(val daysLeft: Int, val done: Int, val target: Int, val dailyTarget: Int, val expectedByToday: Int, val onTrack: Boolean, val finished: Boolean) {
    val fraction: Float get() = if (target <= 0) 0f else (done.toFloat() / target).coerceIn(0f, 1f)
}

object Plans {
    /**
     * [done] = books finished this year (yearly) or positions read in the book (book plans).
     * Daily target spreads what is left over the remaining days including today.
     */
    fun status(p: Plan, done: Int, today: Long): PlanStatus {
        val total = (p.endDay - p.startDay + 1).coerceAtLeast(1)
        val left = (p.endDay - today + 1).coerceIn(0, total).toInt()
        val elapsed = (today - p.startDay + 1).coerceIn(0, total)
        val expected = (p.target * elapsed.toDouble() / total).roundToInt()
        val remaining = (p.target - done).coerceAtLeast(0)
        val daily = if (left <= 0) remaining else ceil(remaining / left.toDouble()).toInt()
        return PlanStatus(left, done, p.target, daily, expected, done >= expected, done >= p.target)
    }

    /** Khatma in Ramadan: target = book's total positions over the month (start/end from the Hijri calendar). */
    fun ramadan(bookId: Long, bookTitle: String, totalPositions: Int, ramadanStart: Long, ramadanEnd: Long) =
        Plan("ramadan-$bookId-$ramadanStart", "ramadan", bookTitle, totalPositions, bookId, ramadanStart, ramadanEnd)

    fun yearly(year: Int, books: Int, startDay: Long, endDay: Long) = Plan("yearly-$year", "yearly_books", "$year", books, 0, startDay, endDay)

    fun encode(p: Plan): String = listOf(p.id, p.type, p.title.replace('|', '/'), p.target, p.bookId, p.startDay, p.endDay).joinToString("|")
    fun decode(s: String): Plan? = s.split('|').takeIf { it.size == 7 }?.let { f ->
        runCatching { Plan(f[0], f[1], f[2], f[3].toInt(), f[4].toLong(), f[5].toLong(), f[6].toLong()) }.getOrNull()
    }
}

/** Per-book stats for "About document" (#114). */
data class BookStats(val seconds: Int, val sessions: Int, val pages: Int, val wpm: Int?, val etaDays: Int?, val firstDay: Long?, val lastDay: Long?)

object BookMath {
    /** ETA in days at the reader's recent pace on this book (positions per active day). */
    fun stats(sessions: List<Session>, progression: Double, totalPositions: Int): BookStats {
        if (sessions.isEmpty()) return BookStats(0, 0, 0, null, null, null, null)
        val secs = sessions.sumOf { it.seconds }
        val words = sessions.sumOf { it.words }
        val wpm = if (secs >= 120 && words > 0) (words / (secs / 60.0)).roundToInt() else null
        val days = sessions.map { it.day }.distinct().size
        val pagesPerDay = sessions.sumOf { it.pages }.toDouble() / days.coerceAtLeast(1)
        val left = (totalPositions * (1 - progression)).coerceAtLeast(0.0)
        val eta = if (pagesPerDay > 0 && totalPositions > 0 && progression < 0.999) ceil(left / pagesPerDay).toInt() else null
        return BookStats(secs, sessions.size, sessions.sumOf { it.pages }, wpm, eta, sessions.minOf { it.day }, sessions.maxOf { it.day })
    }
}

/** Week bars: last 7 days ending today, minutes per day. */
fun weekMinutes(totals: Map<Long, DayTotal>, today: Long): List<Pair<Long, Int>> = (today - 6..today).map { it to ((totals[it]?.seconds ?: 0) / 60) }
