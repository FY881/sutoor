package app.sutoor.reader.ui.design

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField

/**
 * #149 / §5.1 / §7 #9, #14, #17 — which seasonal or one-day theme applies on a date.
 * Hijri dates come from java.time's Umm al-Qura HijrahChronology (API 26+, also on the JVM for tests).
 * Precedence: one-day celebrations > Eid > last ten nights > Ramadan > winter.
 */
object SeasonalCalendar {
    data class Hijri(val year: Int, val month: Int, val day: Int)

    fun hijri(date: LocalDate): Hijri? = runCatching {
        val h = HijrahDate.from(date)
        Hijri(h.get(ChronoField.YEAR), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.DAY_OF_MONTH))
    }.getOrNull()

    fun isRamadan(date: LocalDate) = hijri(date)?.month == 9
    fun isLastTenNights(date: LocalDate) = hijri(date)?.let { it.month == 9 && it.day >= 21 } ?: false
    fun isEid(date: LocalDate): Boolean {
        val h = hijri(date) ?: return false
        return (h.month == 10 && h.day <= 3) || (h.month == 12 && h.day in 10..13)
    }
    /** Northern-hemisphere reading winter (most of our locales); a gentle tint only. */
    fun isWinter(date: LocalDate): Boolean {
        val md = date.monthValue * 100 + date.dayOfMonth
        return md >= 1215 || md <= 215
    }
    fun isWorldBookDay(date: LocalDate) = date.monthValue == 4 && date.dayOfMonth == 23
    fun isArabicLanguageDay(date: LocalDate) = date.monthValue == 12 && date.dayOfMonth == 18
    /** Last day of Dhu al-Hijjah (Hijri year end) — used by the reading-year recap when the user picks the Hijri year. */
    fun isHijriYearEnd(date: LocalDate): Boolean {
        val h = hijri(date) ?: return false
        val next = hijri(date.plusDays(1)) ?: return false
        return h.month == 12 && next.month == 1
    }

    /** Seasonal theme id for [date], or null. */
    fun seasonalThemeId(date: LocalDate): String? = when {
        isWorldBookDay(date) -> "day_book"
        isArabicLanguageDay(date) -> "day_arabic"
        isEid(date) -> "season_eid"
        isLastTenNights(date) -> "season_lastten"
        isRamadan(date) -> "season_ramadan"
        isWinter(date) -> "season_winter"
        else -> null
    }

    /** The season "key" used for suggest-once bookkeeping (one suggestion per season instance). */
    fun seasonKey(date: LocalDate): String? {
        val id = seasonalThemeId(date) ?: return null
        val h = hijri(date)
        return when (id) {
            "season_ramadan", "season_lastten" -> "ramadan_${h?.year}"
            "season_eid" -> "eid_${h?.year}_${h?.month}"
            "season_winter" -> "winter_${if (date.monthValue == 12) date.year else date.year - 1}"
            else -> "${id}_${date.year}"
        }
    }
}
