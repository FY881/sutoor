package app.sutoor.reader.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * #61 — digits ٠١٢ (Arabic-Indic), ۰۱۲ (Extended/Persian) or 012 (Latin) for pages, stats and UI, independent of the
 * system language. AUTO follows the UI language: Arabic → Arabic-Indic except the Maghreb (Latin, as printed there),
 * Persian/Urdu/Sorani → Extended Arabic-Indic, everything else Latin.
 */
object Numerals {
    private const val ARABIC_INDIC = "٠١٢٣٤٥٦٧٨٩"
    private const val PERSIAN = "۰۱۲۳۴۵۶۷۸۹"

    fun resolve(style: NumeralStyle, locale: Locale): NumeralStyle {
        if (style != NumeralStyle.AUTO) return style
        val lang = UiLanguages.normalize(locale.language)
        return when {
            lang == "ar" && locale.country.uppercase() in setOf("MA", "DZ", "TN", "LY", "EH", "MR") -> NumeralStyle.LATIN
            lang == "ar" -> NumeralStyle.ARABIC_INDIC
            lang == "fa" || lang == "ur" || lang == "ckb" || lang == "ps" -> NumeralStyle.PERSIAN
            else -> NumeralStyle.LATIN
        }
    }

    /** Rewrites every digit (Latin, Arabic-Indic or Persian) in [s] to [style]; AUTO must be resolved first. */
    fun apply(s: String, style: NumeralStyle): String {
        val target = when (style) { NumeralStyle.ARABIC_INDIC -> ARABIC_INDIC; NumeralStyle.PERSIAN -> PERSIAN; else -> "0123456789" }
        val sb = StringBuilder(s.length)
        for (ch in s) {
            val d = when (ch) { in '0'..'9' -> ch - '0'; in '٠'..'٩' -> ch - '٠'; in '۰'..'۹' -> ch - '۰'; else -> -1 }
            sb.append(when {
                d >= 0 -> target[d]
                ch == '%' && style != NumeralStyle.LATIN -> '٪'
                ch == '٪' && style == NumeralStyle.LATIN -> '%'
                else -> ch
            })
        }
        return sb.toString()
    }

    fun format(n: Long, style: NumeralStyle, locale: Locale): String = apply(n.toString(), resolve(style, locale))
    fun format(n: Int, style: NumeralStyle, locale: Locale): String = format(n.toLong(), style, locale)

    /** Parses digits of any of the three systems back to an Int (for page-number entry). */
    fun parseInt(s: String): Int? = apply(s.trim(), NumeralStyle.LATIN).toIntOrNull()

    /** Unicode-extension locale so java.text / java.time / ICU format with the chosen digits natively (nu=arab|arabext|latn). */
    fun withNumbering(locale: Locale, style: NumeralStyle): Locale = when (resolve(style, locale)) {
        NumeralStyle.ARABIC_INDIC -> Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "arab").build()
        NumeralStyle.PERSIAN -> Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "arabext").build()
        else -> Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build()
    }
}

/** #61 — rewrites the digits of a UI string to the user's chosen digit style (Settings › Language › Digits). */
@Composable
fun localDigits(s: String): String {
    val ctx = LocalContext.current
    val st by I18nPrefs.of(ctx).settings.collectAsState()
    return Numerals.apply(s, Numerals.resolve(st.numerals, ctx.resources.configuration.locales[0]))
}

fun localDigits(ctx: android.content.Context, s: String): String =
    Numerals.apply(s, Numerals.resolve(I18nPrefs.of(ctx).settings.value.numerals, ctx.resources.configuration.locales[0]))
