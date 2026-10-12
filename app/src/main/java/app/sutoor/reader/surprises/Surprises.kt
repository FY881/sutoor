package app.sutoor.reader.surprises

import app.sutoor.reader.ui.design.ColorMath
import app.sutoor.reader.ui.design.SeasonalCalendar
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * FINAL_PLAN §7 — the 17 surprises. Fixed principles: everything local, every surprise can be switched off from one
 * place, no pressure ("you'll lose your streak!" never appears), no notification the user didn't enable,
 * and no Plus promotion inside a celebration. This file is pure logic (unit-tested); UI lives in SurpriseUi.kt.
 */
enum class Surprise(val number: Int, val id: String, val emoji: String) {
    FINISH(1, "finish", "🎉"),
    STREAK(2, "streak", "🏅"),
    THOUSAND(3, "thousand", "📖"),
    YEAR_RECAP(4, "recap", "🗓️"),
    QUOTE_OF_DAY(5, "quote_day", "💬"),
    FROM_PAST(6, "from_past", "✉️"),
    QUOTE_CARDS(7, "quote_cards", "🖼️"),
    AMBIENCE(8, "ambience", "🌧️"),
    SEASONAL(9, "seasonal", "🌙"),
    COVER_TINT(10, "cover_tint", "🎨"),
    GREETING(11, "greeting", "👋"),
    COMEBACK(12, "comeback", "📚"),
    GENERATED_COVER(13, "gen_cover", "📕"),
    LAST_TEN(14, "last_ten", "✨"),
    EASTER_EGGS(15, "eggs", "🥚"),
    PAGE_SOUND(16, "page_sound", "🔈"),
    DAYS(17, "days", "📅");

    /** #16 page sound is off by default (§7); everything else is on until the user turns it off. */
    val defaultOn: Boolean get() = this != PAGE_SOUND
}

/** #1 finish card contents. In Quran-respect mode the confetti is replaced by an optional short khatm du'a. */
data class FinishSummary(val minutes: Int, val sessions: Int, val bestQuote: String?, val confetti: Boolean, val showDua: Boolean)

object FinishCelebration {
    fun summary(totalMinutes: Int, sessions: Int, quotes: List<String>, quranMode: Boolean): FinishSummary =
        FinishSummary(totalMinutes, sessions, BestQuote.pick(quotes), confetti = !quranMode, showDua = quranMode)
}

/** "Most beautiful" quote without AI: prefers 60–220 characters, complete sentences, then the longest. */
object BestQuote {
    fun score(q: String): Double {
        val t = q.trim()
        val len = t.length
        var s = when { len < 20 -> 0.0; len in 60..220 -> 3.0; len < 60 -> 1.0 + len / 60.0; else -> 2.0 - (len - 220) / 400.0 }
        if (t.endsWith('.') || t.endsWith('؟') || t.endsWith('?') || t.endsWith('!') || t.endsWith('۔')) s += 0.5
        return s
    }
    fun pick(quotes: List<String>): String? = quotes.filter { it.isNotBlank() }.maxByOrNull { score(it) }?.trim()
}

/**
 * #2 streak with freezes: a missed day uses a freeze (one is earned per 7 reading days, max 2) instead of breaking.
 * Badges at 7/30/100/365. No guilt copy anywhere.
 */
object Streak {
    val milestones = listOf(7, 30, 100, 365)

    data class State(val current: Int, val longest: Int, val freezesLeft: Int, val frozenDays: Int)

    fun compute(readDays: Set<LocalDate>, today: LocalDate, maxFreezes: Int = 2): State {
        if (readDays.isEmpty()) return State(0, 0, 0, 0)
        val first = readDays.min()
        var d = first
        var cur = 0; var longest = 0; var freezes = 0; var frozen = 0; var earnedCounter = 0
        while (!d.isAfter(today)) {
            if (d in readDays) {
                cur++; earnedCounter++
                if (earnedCounter % 7 == 0) freezes = (freezes + 1).coerceAtMost(maxFreezes)
            } else if (d != today) { // today isn't over yet
                if (freezes > 0) { freezes--; frozen++ } else { cur = 0; earnedCounter = 0 }
            }
            longest = maxOf(longest, cur)
            d = d.plusDays(1)
        }
        return State(cur, longest, freezes, frozen)
    }

    /** The badge just reached (to show once), or null. */
    fun newBadge(previous: Int, current: Int): Int? = milestones.lastOrNull { it in (previous + 1)..current }
}

/** #3 one card at 1000 pages, once. */
object Milestones {
    fun thousandPages(totalPages: Int, alreadyShown: Boolean) = !alreadyShown && totalPages >= 1000
}

/** #4 reading-year recap: 5 cards, built on device. Shown in the last week of December or the last days of Dhu al-Hijjah. */
object YearRecap {
    data class BookRead(val title: String, val author: String?, val finishedOn: LocalDate)
    data class Card(val kind: String, val value: String)

    fun isRecapTime(date: LocalDate, hijri: Boolean): Boolean =
        if (!hijri) date.monthValue == 12 && date.dayOfMonth >= 24
        else SeasonalCalendar.hijri(date)?.let { it.month == 12 && it.day >= 23 } ?: false

    fun build(books: List<BookRead>, minutes: Int, longestStreak: Int, quotes: List<String>): List<Card> {
        val topAuthor = books.mapNotNull { it.author?.trim()?.takeIf { a -> a.isNotEmpty() } }.groupingBy { it }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).firstOrNull()?.key
        return listOf(
            Card("books", books.size.toString()),
            Card("hours", "%.1f".format(java.util.Locale.ROOT, minutes / 60.0)),
            Card("streak", longestStreak.toString()),
            Card("author", topAuthor ?: "—"),
            Card("quote", BestQuote.pick(quotes) ?: "—"),
        )
    }
}

/** #5 quote of the day — from the user's own quotes, stable for the whole day, no repeats on consecutive days when possible. */
object QuoteOfDay {
    private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)

    /** A stride coprime with [size]: walking the days visits every quote once per cycle and never repeats on consecutive days. */
    fun stride(size: Int): Int = if (size <= 2) 1 else (size / 3 + 1 until size).firstOrNull { gcd(it, size) == 1 } ?: 1

    fun index(size: Int, date: LocalDate): Int {
        if (size <= 0) return -1
        return Math.floorMod(date.toEpochDay() * stride(size), size.toLong()).toInt()
    }
    fun pick(quotes: List<String>, date: LocalDate): String? = if (quotes.isEmpty()) null else quotes[index(quotes.size, date)]
}

/** #6 "a letter from the past": opening a book after ≥ 1 year shows the first quote saved from it. */
object FromPast {
    fun shouldShow(lastOpenedMillis: Long, nowMillis: Long): Boolean =
        lastOpenedMillis > 0 && nowMillis - lastOpenedMillis >= 365L * 24 * 3600 * 1000
    fun firstQuote(quotesOldestFirst: List<Pair<Long, String>>): String? = quotesOldestFirst.minByOrNull { it.first }?.second
}

/** #11 greeting line above "Reading now". */
object Greeting {
    enum class Part { MORNING, AFTERNOON, EVENING, NIGHT }
    fun part(hour: Int): Part = when (hour) { in 5..11 -> Part.MORNING; in 12..16 -> Part.AFTERNOON; in 17..21 -> Part.EVENING; else -> Part.NIGHT }
    fun text(hour: Int, ar: Boolean, name: String? = null): String {
        val base = when (part(hour)) {
            Part.MORNING -> if (ar) "صباح الخير" else "Good morning"
            Part.AFTERNOON -> if (ar) "طاب يومك" else "Good afternoon"
            Part.EVENING -> if (ar) "مساء الخير" else "Good evening"
            Part.NIGHT -> if (ar) "ليلة هادئة" else "A quiet night"
        }
        val n = name?.trim().orEmpty()
        return if (n.isEmpty()) base else if (ar) "$base يا $n" else "$base, $n"
    }
}

/** #12 "we missed this book": a started book untouched for 30 days, once per book, no notification. */
object Comeback {
    data class Candidate(val bookId: Long, val lastReadMillis: Long, val progress: Double)
    fun pick(books: List<Candidate>, nowMillis: Long, alreadyShown: Set<Long>): Candidate? {
        val cutoff = 30L * 24 * 3600 * 1000
        return books.filter { it.progress in 0.02..0.97 && it.lastReadMillis > 0 && nowMillis - it.lastReadMillis >= cutoff && it.bookId !in alreadyShown }
            .maxByOrNull { it.progress }
    }
}

/** #15 easter eggs. */
object EasterEggs {
    private val triggers = setOf("سطور", "sutoor", "سُطُور")
    fun isSearchTrigger(query: String) = query.trim().lowercase() in triggers
    const val LOGO_TAPS = 7
    /** Counts taps within 3 s windows; returns the new count (reset when the gap is too long). */
    fun tap(count: Int, lastTapMillis: Long, nowMillis: Long): Int = if (nowMillis - lastTapMillis > 3000) 1 else count + 1
    fun unlocked(count: Int) = count >= LOGO_TAPS

    /** Open-source thanks list (shown after 7 logo taps in About). */
    val thanks = listOf(
        "Readium Kotlin Toolkit — BSD-3-Clause", "Haze (Chris Banes) — Apache-2.0", "Jetpack Compose — Apache-2.0",
        "jsoup — MIT", "Microsoft Fluent Emoji — MIT", "Cairo font — OFL-1.1", "Noto Naskh Arabic — OFL-1.1", "Amiri — OFL-1.1",
        "Scheherazade New — OFL-1.1", "Literata — OFL-1.1", "PDFium — BSD-3-Clause", "Kotlin coroutines — Apache-2.0",
    )
}

/** #17 one-day celebrations: World Book Day (23 April), Arabic Language Day (18 December); the card shows once that day. */
object Days {
    fun today(date: LocalDate): String? = when {
        SeasonalCalendar.isWorldBookDay(date) -> "day_book"
        SeasonalCalendar.isArabicLanguageDay(date) -> "day_arabic"
        else -> null
    }
    fun key(date: LocalDate) = today(date)?.let { "${it}_${date.year}" }
}

/** #10 mesh tinted from the book cover — own tiny palette extraction (no androidx.palette dependency). */
object CoverTint {
    /**
     * Picks 3 harmonious mesh colours from cover pixels: buckets by hue (12 × 30°), skips near-grey/near-black/white
     * pixels, returns the most populated buckets' average colours, softened toward [base] so text keeps contrast.
     */
    fun extract(pixels: IntArray, base: Int, darkTheme: Boolean): List<Int> {
        val sums = Array(12) { LongArray(4) }
        for (p in pixels) {
            val l = ColorMath.luminance(p)
            val mx = maxOf(ColorMath.r(p), ColorMath.g(p), ColorMath.b(p)); val mn = minOf(ColorMath.r(p), ColorMath.g(p), ColorMath.b(p))
            if (mx - mn < 28 || l < 0.02 || l > 0.92) continue
            val bucket = (ColorMath.hue(p) / 30f).toInt().coerceIn(0, 11)
            sums[bucket][0] += ColorMath.r(p).toLong(); sums[bucket][1] += ColorMath.g(p).toLong(); sums[bucket][2] += ColorMath.b(p).toLong(); sums[bucket][3]++
        }
        val top = sums.withIndex().filter { it.value[3] > 0 }.sortedByDescending { it.value[3] }.take(3)
            .map { (_, s) -> ColorMath.argb(255, (s[0] / s[3]).toInt(), (s[1] / s[3]).toInt(), (s[2] / s[3]).toInt()) }
        if (top.isEmpty()) return emptyList()
        val list = (top + List(3 - top.size) { top.first() }).take(3)
        return list.map { ColorMath.blend(base, it, if (darkTheme) 0.45f else 0.55f) }
    }
}

/** #9/#14 suggest-once bookkeeping for seasonal themes. */
object SeasonalSuggest {
    fun shouldSuggest(date: LocalDate, enabled: Boolean, alreadyAnswered: (String) -> Boolean): String? {
        if (!enabled) return null
        val id = SeasonalCalendar.seasonalThemeId(date) ?: return null
        if (id.startsWith("day_")) return null // one-day themes apply by themselves
        val key = SeasonalCalendar.seasonKey(date) ?: return null
        return if (alreadyAnswered(key)) null else key
    }
    fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
}
