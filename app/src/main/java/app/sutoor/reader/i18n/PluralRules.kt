package app.sutoor.reader.i18n

/**
 * CLDR integer plural rules for the 17 UI languages. Android picks the plural item itself (via ICU); this mirror exists
 * so JVM unit tests can prove every <plurals> carries the categories its language needs, and so non-resource text
 * (e.g. numbers formatted for the reader overlay) can choose wording consistently.
 */
object PluralRules {
    fun categories(lang: String): Set<String> = when (UiLanguages.normalize(lang).substringBefore('-')) {
        "ar" -> setOf("zero", "one", "two", "few", "many", "other")
        "fr", "es", "pt", "it" -> setOf("one", "many", "other")
        "ru", "uk" -> setOf("one", "few", "many", "other")
        "he" -> setOf("one", "two", "other")
        "id", "ms", "zh", "ja", "ko" -> setOf("other")
        else -> setOf("one", "other")
    }

    fun select(lang: String, n: Long): String {
        val a = kotlin.math.abs(n)
        return when (UiLanguages.normalize(lang).substringBefore('-')) {
            "ar" -> when { a == 0L -> "zero"; a == 1L -> "one"; a == 2L -> "two"; a % 100 in 3..10 -> "few"; a % 100 in 11..99 -> "many"; else -> "other" }
            "fr" -> when { a == 0L || a == 1L -> "one"; a % 1_000_000 == 0L -> "many"; else -> "other" }
            "pt" -> when { a == 0L || a == 1L -> "one"; a % 1_000_000 == 0L -> "many"; else -> "other" }
            "es", "it" -> when { a == 1L -> "one"; a != 0L && a % 1_000_000 == 0L -> "many"; else -> "other" }
            "ru", "uk" -> when { a % 10 == 1L && a % 100 != 11L -> "one"; a % 10 in 2..4 && a % 100 !in 12..14 -> "few"; else -> "many" }
            "he" -> when (a) { 1L -> "one"; 2L -> "two"; else -> "other" }
            "hi", "fa" -> if (a == 0L || a == 1L) "one" else "other"
            "id", "ms", "zh", "ja", "ko" -> "other"
            else -> if (a == 1L) "one" else "other"
        }
    }
}
