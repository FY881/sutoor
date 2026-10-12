package app.sutoor.reader.stats

import android.content.Context
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * Collects one reading session in the reader (#108): page-change timestamps and positions, pure logic.
 * Pauses (app in background) close the session; a new one starts on resume.
 */
class SessionRecorder(private val bookId: Long, private val lang: String?, private val fixed: Boolean, private val now: () -> Long = System::currentTimeMillis) {
    private var start = 0L
    private var events = mutableListOf<Long>()
    private val seen = HashSet<Int>()
    private var lastPos = -1
    val running get() = start > 0

    fun begin() { if (start == 0L) { start = now(); events = mutableListOf(); seen.clear(); lastPos = -1 } }

    /** Call on every locator change with the 1-based Readium position. */
    fun onPosition(position: Int) {
        if (start == 0L) begin()
        if (position <= 0 || position == lastPos) return
        if (lastPos > 0) { events += now(); seen += position }
        lastPos = position
    }

    /** Ends the session; returns it when long enough to keep (else null). */
    fun end(): Session? {
        if (start == 0L) return null
        val end = now()
        val active = SessionMath.activeMs(events, start, end)
        val s = start; start = 0L
        val secs = (active / 1000).toInt()
        if (secs < SessionMath.MIN_SECONDS) return null
        val pages = seen.size
        val words = pages * SessionMath.wordsPerPosition(fixed, lang)
        return Session(0, bookId, s, end, secs, pages, words, lang, TrackD.dayOf(s))
    }
}

/** Hijri (Umm al-Qura, java.time) helpers for plans (#112), Ramadan khatma and the Hijri year recap. Pure JVM. */
object IslamicCalendar {
    data class HDate(val year: Int, val month: Int, val day: Int)

    fun of(epochDay: Long): HDate? = runCatching {
        val h = HijrahDate.from(LocalDate.ofEpochDay(epochDay))
        HDate(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    }.getOrNull()

    fun toEpochDay(year: Int, month: Int, day: Int): Long? = runCatching { HijrahChronology.INSTANCE.date(year, month, day).toEpochDay() }.getOrNull()

    fun monthLength(year: Int, month: Int): Int = runCatching { HijrahChronology.INSTANCE.date(year, month, 1).lengthOfMonth() }.getOrDefault(30)

    /** First and last epoch day of Ramadan (month 9) of Hijri [year]. */
    fun ramadan(year: Int): LongRange? {
        val s = toEpochDay(year, 9, 1) ?: return null
        return s..(s + monthLength(year, 9) - 1)
    }

    /** The Ramadan that is running now or comes next (never one that has ended). */
    fun nextRamadan(today: Long): LongRange? {
        val h = of(today) ?: return null
        val cur = ramadan(h.year)
        return if (cur != null && today <= cur.last) cur else ramadan(h.year + 1)
    }

    /** Days until [range] starts (0 when it already started). */
    fun daysUntil(today: Long, range: LongRange): Int = (range.first - today).coerceAtLeast(0).toInt()

    /** Suggest the Ramadan khatma plan from this many days before Ramadan. */
    const val SUGGEST_DAYS_BEFORE = 14

    fun shouldSuggestRamadan(today: Long, lastSuggestedYear: Int): Int? {
        val r = nextRamadan(today) ?: return null
        val y = of(r.first)?.year ?: return null
        return if (y != lastSuggestedYear && daysUntil(today, r) <= SUGGEST_DAYS_BEFORE) y else null
    }

    /** Hijri year bounds (1 Muharram … 29/30 Dhu al-Hijjah) for the Hijri year recap. */
    fun yearBounds(year: Int): LongRange? {
        val s = toEpochDay(year, 1, 1) ?: return null
        val e = toEpochDay(year, 12, 1)?.let { it + monthLength(year, 12) - 1 } ?: return null
        return s..e
    }

    private val arMonths = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    private val enMonths = listOf("Muharram", "Safar", "Rabi' I", "Rabi' II", "Jumada I", "Jumada II", "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah")
    fun monthName(month: Int, arabic: Boolean) = (if (arabic) arMonths else enMonths).getOrElse(month - 1) { "" }
    fun format(d: HDate, arabic: Boolean) = if (arabic) "${d.day} ${monthName(d.month, true)} ${d.year} هـ" else "${d.day} ${monthName(d.month, false)} ${d.year} AH"
}

/** Everything the stats screen / widgets / Track E need, computed once from the session table. */
data class StatsSnapshot(
    val today: Long,
    val totals: Map<Long, DayTotal>,
    val goal: Goal,
    val streak: Streaks.Result,
    val metDays: Set<Long>,
    val frozen: Set<Long>,
    val sessions: List<Session>,
    val finished: List<Pair<Long, Long>>,
) {
    val todayTotal: DayTotal? get() = totals[today]
    val readingDays: Set<Long> get() = totals.filter { it.value.seconds > 0 || it.value.pages > 0 }.keys
    val totalPages: Int get() = sessions.sumOf { it.pages }
    val totalMinutes: Int get() = sessions.sumOf { it.seconds } / 60
}

/**
 * Track D stats facade (also the bridge for Track E surprises: streak badges, "first 1000 pages", year recap).
 * Track E integrator: `Streak.compute(TrackDStats.snapshot(ctx).metDays, …)`, `TrackDStats.readingDays(ctx)`,
 * `TrackDStats.totalPages(ctx)`.
 */
object TrackDStats {
    fun snapshot(c: Context): StatsSnapshot {
        val db = TrackD.db(c); val p = TrackD.prefs(c)
        val today = TrackD.today()
        val sessions = runCatching { db.sessions() }.getOrDefault(emptyList())
        val totals = SessionMath.totals(sessions)
        val goal = p.goal
        val met = totals.values.filter { goal.met(it) }.map { it.day }.toSet()
        // Auto-freeze missed days when the bank covers them (#109: streaks stay human).
        val add = Streaks.autoFreeze(met, p.frozenDays, today)
        if (add.isNotEmpty()) p.frozenDays = p.frozenDays + add
        val frozen = p.frozenDays
        return StatsSnapshot(today, totals, goal, Streaks.compute(met, frozen, today), met, frozen, sessions, runCatching { db.finished() }.getOrDefault(emptyList()))
    }
    fun readingDays(c: Context): Set<Long> = snapshot(c).readingDays
    fun totalPages(c: Context): Int = snapshot(c).totalPages
    fun record(c: Context, s: Session?) { if (s != null) runCatching { TrackD.db(c).add(s) } }

    /** Personal minutes left (#110) at the user's own speed for this language. */
    fun minutesLeft(c: Context, positionsLeft: Int, lang: String?, fixed: Boolean): Int {
        val wpm = SessionMath.wpm(runCatching { TrackD.db(c).sessions(TrackD.today() - 120) }.getOrDefault(emptyList()), lang) ?: SessionMath.defaultWpm(lang)
        return SessionMath.minutesLeft(positionsLeft, SessionMath.wordsPerPosition(fixed, lang), wpm)
    }

    fun bookStats(c: Context, bookId: Long, progression: Double, totalPositions: Int): BookStats =
        BookMath.stats(runCatching { TrackD.db(c).sessions(bookId = bookId) }.getOrDefault(emptyList()), progression, totalPositions)
}
