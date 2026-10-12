package app.sutoor.reader.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class CalendarsNumeralsTest {
    @Test fun hijriTabularKnownDates() {
        assertEquals(CalDate(1445, 1, 1), Calendars.hijriTabular(LocalDate.of(2023, 7, 19)))
        assertEquals(CalDate(1445, 9, 1), Calendars.hijriTabular(LocalDate.of(2024, 3, 11)))
        assertEquals(CalDate(1420, 9, 24), Calendars.hijriTabular(LocalDate.of(2000, 1, 1)))
        assertEquals(CalDate(1448, 4, 29), Calendars.hijriTabular(LocalDate.of(2026, 10, 12)))
    }

    @Test fun hijriRoundTrip() {
        var d = LocalDate.of(1990, 1, 1)
        while (d.year < 2040) { assertEquals(d, Calendars.hijriTabularToGregorian(Calendars.hijriTabular(d))); d = d.plusDays(13) }
    }

    @Test fun ramadanAndOffset() {
        assertTrue(Calendars.isRamadan(LocalDate.of(2024, 3, 20)))
        assertEquals(CalDate(1445, 8, 29), Calendars.hijriTabular(LocalDate.of(2024, 3, 10)))
        assertEquals(Calendars.hijri(LocalDate.of(2024, 3, 10)), Calendars.hijri(LocalDate.of(2024, 3, 11), -1))
    }

    @Test fun persianKnownDates() {
        assertEquals(CalDate(1404, 1, 1), Calendars.persian(LocalDate.of(2025, 3, 21)))
        assertEquals(CalDate(1403, 12, 30), Calendars.persian(LocalDate.of(2025, 3, 20))) // 1403 is leap
        assertEquals(CalDate(1403, 1, 1), Calendars.persian(LocalDate.of(2024, 3, 20)))
        assertEquals(CalDate(1405, 7, 20), Calendars.persian(LocalDate.of(2026, 10, 12)))
        var d = LocalDate.of(1990, 1, 1)
        while (d.year < 2040) { assertEquals(d, Calendars.persianToGregorian(Calendars.persian(d))); d = d.plusDays(11) }
    }

    @Test fun hijriFormattedInArabicDigits() {
        val s = Calendars.format(LocalDate.of(2024, 3, 11), CalendarStyle.HIJRI, Locale("ar", "EG"))
        assertEquals("١ رمضان ١٤٤٥ هـ", s)
        assertEquals("1 Ramadan 1445 AH", Calendars.format(LocalDate.of(2024, 3, 11), CalendarStyle.HIJRI, Locale.ENGLISH))
        assertEquals("۱ فروردین ۱۴۰۴", Calendars.format(LocalDate.of(2025, 3, 21), CalendarStyle.AUTO, Locale("fa")))
    }

    @Test fun numerals() {
        assertEquals("٣٢٠ / ٤٥٪", Numerals.apply("320 / 45%", NumeralStyle.ARABIC_INDIC))
        assertEquals("۱۲۳", Numerals.apply("١٢٣", NumeralStyle.PERSIAN))
        assertEquals("123%", Numerals.apply("١٢٣٪", NumeralStyle.LATIN))
        assertEquals(NumeralStyle.LATIN, Numerals.resolve(NumeralStyle.AUTO, Locale("ar", "MA")))
        assertEquals(NumeralStyle.ARABIC_INDIC, Numerals.resolve(NumeralStyle.AUTO, Locale("ar", "EG")))
        assertEquals(NumeralStyle.PERSIAN, Numerals.resolve(NumeralStyle.AUTO, Locale("ur")))
        assertEquals(NumeralStyle.LATIN, Numerals.resolve(NumeralStyle.AUTO, Locale.FRENCH))
        assertEquals(NumeralStyle.LATIN, Numerals.resolve(NumeralStyle.LATIN, Locale("ar")))
        assertEquals(42, Numerals.parseInt("٤٢"))
        assertEquals(1405, Numerals.parseInt("۱۴۰۵"))
    }

    @Test fun pluralRules() {
        assertEquals(listOf("zero", "one", "two", "few", "many", "other"), listOf(0L, 1L, 2L, 7L, 25L, 100L).map { PluralRules.select("ar", it) })
        assertEquals(listOf("one", "few", "many", "one", "many"), listOf(1L, 3L, 5L, 21L, 11L).map { PluralRules.select("ru", it) })
        assertEquals(listOf("one", "one", "other", "many"), listOf(0L, 1L, 2L, 1_000_000L).map { PluralRules.select("fr", it) })
        assertEquals("two", PluralRules.select("iw", 2))
        assertEquals("other", PluralRules.select("ja", 1))
        // every rule's output is one of its declared categories
        for (l in UiLanguages.all) for (n in 0L..200L) assertTrue(l.tag, PluralRules.select(l.tag, n) in PluralRules.categories(l.tag))
    }

    @Test fun languages() {
        assertEquals(17, UiLanguages.all.size)
        assertEquals(5, UiLanguages.all.count { it.rtl })
        assertEquals("he", UiLanguages.byTag("iw")?.tag)
        assertEquals("id", UiLanguages.byTag("in")?.tag)
        assertEquals("zh-CN", UiLanguages.byTag("zh")?.tag)
        assertEquals("pt-BR", UiLanguages.forLocale(Locale("pt", "PT")).tag)
        assertEquals("en", UiLanguages.forLocale(Locale("sw")).tag)
        assertTrue(UiLanguages.isRtlLanguage("ckb") && UiLanguages.isRtlLanguage("iw") && !UiLanguages.isRtlLanguage("tr"))
    }
}
