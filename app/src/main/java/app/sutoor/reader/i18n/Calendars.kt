package app.sutoor.reader.i18n

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** A date in a non-Gregorian calendar; month is 1-based. */
data class CalDate(val year: Int, val month: Int, val day: Int)

/**
 * #80 — Hijri and local calendars for plans, stats and Ramadan. On device the Hijri date comes from
 * android.icu.util.IslamicCalendar (Umm al-Qura, API 24+) when available; the arithmetic (tabular, "islamic-civil")
 * calendar is the deterministic fallback and what JVM tests use. A user offset of ±2 days covers local moon sighting.
 * The Persian (Solar Hijri) calendar uses the jalaali algorithm (Borkowski), exact for 1178–3000 AP.
 */
object Calendars {
    // ---- Hijri, tabular (islamic-civil, epoch 16 July 622 Julian = JDN 1948440) ----
    fun toJdn(d: LocalDate): Long = d.toEpochDay() + 2440588L
    fun fromJdn(j: Long): LocalDate = LocalDate.ofEpochDay(j - 2440588L)

    fun hijriTabular(d: LocalDate): CalDate {
        val jd = toJdn(d)
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val m = (24 * l) / 709
        val day = l - (709 * m) / 24
        val y = 30 * n + j - 30
        return CalDate(y.toInt(), m.toInt(), day.toInt())
    }

    fun hijriTabularToGregorian(h: CalDate): LocalDate {
        val jd = (11L * h.year + 3) / 30 + 354L * h.year + 30L * h.month - (h.month - 1) / 2 + h.day + 1948440 - 385
        return fromJdn(jd)
    }

    /** Umm al-Qura via android.icu when running on a device; null on the JVM. */
    private fun hijriIcu(d: LocalDate): CalDate? = runCatching {
        val cal = android.icu.util.IslamicCalendar()
        cal.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        val g = android.icu.util.GregorianCalendar(d.year, d.monthValue - 1, d.dayOfMonth)
        cal.timeInMillis = g.timeInMillis
        CalDate(cal.get(android.icu.util.Calendar.YEAR), cal.get(android.icu.util.Calendar.MONTH) + 1, cal.get(android.icu.util.Calendar.DAY_OF_MONTH))
    }.getOrNull()?.takeIf { it.year in 1300..1600 && it.month in 1..12 && it.day in 1..30 }

    fun hijri(d: LocalDate, offsetDays: Int = 0): CalDate {
        val x = d.plusDays(offsetDays.toLong())
        return hijriIcu(x) ?: hijriTabular(x)
    }

    /** True during Ramadan (month 9) — drives the Ramadan reading plan. */
    fun isRamadan(d: LocalDate, offsetDays: Int = 0) = hijri(d, offsetDays).month == 9

    // ---- Persian / Jalali ----
    private val breaks = intArrayOf(-61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178)

    private data class Jal(val leap: Int, val gy: Int, val march: Int)

    private fun jalCal(jy: Int): Jal {
        val gy = jy + 621
        var leapJ = -14
        var jp = breaks[0]
        var jump = 0
        var i = 1
        while (i < breaks.size) {
            val jm = breaks[i]; jump = jm - jp
            if (jy < jm) break
            leapJ += jump / 33 * 8 + (jump % 33) / 4
            jp = jm; i++
        }
        var n = jy - jp
        leapJ += n / 33 * 8 + ((n % 33) + 3) / 4
        if (jump % 33 == 4 && jump - n == 4) leapJ += 1
        val leapG = gy / 4 - (gy / 100 + 1) * 3 / 4 - 150
        val march = 20 + leapJ - leapG
        if (jump - n < 6) n = n - jump + (jump + 4) / 33 * 33
        var leap = (((n + 1) % 33) - 1) % 4
        if (leap == -1) leap = 4
        return Jal(leap, gy, march)
    }

    fun persian(d: LocalDate): CalDate {
        val jdn = toJdn(d)
        var jy = d.year - 621
        val r = jalCal(jy)
        val jdn1f = toJdn(LocalDate.of(r.gy, 3, r.march))
        var k = jdn - jdn1f
        if (k >= 0) {
            if (k <= 185) return CalDate(jy, 1 + (k / 31).toInt(), (k % 31).toInt() + 1)
            k -= 186
        } else {
            jy -= 1; k += 179
            if (r.leap == 1) k += 1
        }
        return CalDate(jy, 7 + (k / 30).toInt(), (k % 30).toInt() + 1)
    }

    fun persianToGregorian(p: CalDate): LocalDate {
        val r = jalCal(p.year)
        val base = toJdn(LocalDate.of(r.gy, 3, r.march))
        val jdn = base + (p.month - 1) * 31 - (p.month / 7) * (p.month - 7) + p.day - 1
        return fromJdn(jdn)
    }

    // ---- names & formatting ----
    private val hijriAr = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
    private val hijriLatin = listOf("Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah", "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah")
    private val hijriFa = listOf("محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی", "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان", "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه")
    private val hijriHe = listOf("מוחרם", "צפר", "רביע אל-אוול", "רביע א-ת׳אני", "ג׳ומאדא אל-אולא", "ג׳ומאדא אל-אח׳רה", "רג׳ב", "שעבאן", "רמדאן", "שוואל", "ד׳ו אל-קעדה", "ד׳ו אל-חיג׳ה")
    private val persianFa = listOf("فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور", "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند")
    private val persianLatin = listOf("Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar", "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand")

    fun hijriMonthName(m: Int, lang: String): String = when (UiLanguages.normalize(lang).substringBefore('-')) {
        "ar", "ur", "ckb" -> hijriAr; "fa" -> hijriFa; "he" -> hijriHe; else -> hijriLatin
    }[(m - 1).coerceIn(0, 11)]

    fun persianMonthName(m: Int, lang: String): String = when (UiLanguages.normalize(lang).substringBefore('-')) {
        "fa", "ckb", "ur", "ar" -> persianFa; else -> persianLatin
    }[(m - 1).coerceIn(0, 11)]

    private fun hijriSuffix(lang: String) = when (UiLanguages.normalize(lang).substringBefore('-')) { "ar", "ur", "ckb" -> " هـ"; "fa" -> " ق"; "he" -> ""; else -> " AH" }

    fun resolve(style: CalendarStyle, locale: Locale): CalendarStyle = if (style != CalendarStyle.AUTO) style else when (UiLanguages.normalize(locale.language)) {
        "fa" -> CalendarStyle.PERSIAN
        else -> CalendarStyle.GREGORIAN
    }

    /** Long date in the user's calendar, UI language and digits (e.g. «١٢ جمادى الأولى ١٤٤٨ هـ»). */
    fun format(d: LocalDate, style: CalendarStyle, locale: Locale, numerals: NumeralStyle = NumeralStyle.AUTO, hijriOffset: Int = 0): String {
        val lang = locale.language
        val nums = Numerals.resolve(numerals, locale)
        val greg = { Numerals.apply(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale).format(d), nums) }
        val hij = { val h = hijri(d, hijriOffset); Numerals.apply("${h.day} ${hijriMonthName(h.month, lang)} ${h.year}${hijriSuffix(lang)}", nums) }
        return when (resolve(style, locale)) {
            CalendarStyle.HIJRI -> hij()
            CalendarStyle.PERSIAN -> { val p = persian(d); Numerals.apply("${p.day} ${persianMonthName(p.month, lang)} ${p.year}", nums) }
            CalendarStyle.BOTH -> greg() + " · " + hij()
            else -> greg()
        }
    }
}
