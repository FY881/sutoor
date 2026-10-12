package app.sutoor.reader.i18n

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class NumeralStyle { AUTO, ARABIC_INDIC, PERSIAN, LATIN }
enum class CalendarStyle { AUTO, GREGORIAN, HIJRI, PERSIAN, BOTH }
enum class DiacriticsMode { SHOW, LIGHT, HIDE }
enum class TextDir { AUTO, RTL, LTR, VERTICAL }

/** Track C settings (own SharedPreferences file "sutoor_i18n", never touches Prefs.kt). */
data class I18nSettings(
    val numerals: NumeralStyle = NumeralStyle.AUTO,
    val calendar: CalendarStyle = CalendarStyle.AUTO,
    val hijriOffset: Int = 0, // −2..+2 days, for local moon sighting
    val diacritics: DiacriticsMode = DiacriticsMode.SHOW,
    val kashida: Boolean = false,
    val bidiAuto: Boolean = true,
    val poetry: Boolean = true,
    val quranProtect: Boolean = true,
    val verseLinks: Boolean = true,
    val hyphenation: Boolean = true,
)

class I18nPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("sutoor_i18n", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(load())
    val settings: StateFlow<I18nSettings> = _s

    private inline fun <reified E : Enum<E>> e(k: String, d: E): E = runCatching { enumValueOf<E>(sp.getString(k, d.name)!!) }.getOrDefault(d)

    private fun load() = I18nSettings().let { d ->
        I18nSettings(
            numerals = e("numerals", d.numerals), calendar = e("calendar", d.calendar), hijriOffset = sp.getInt("hijri_offset", 0).coerceIn(-2, 2),
            diacritics = e("diacritics", d.diacritics), kashida = sp.getBoolean("kashida", d.kashida), bidiAuto = sp.getBoolean("bidi", d.bidiAuto),
            poetry = sp.getBoolean("poetry", d.poetry), quranProtect = sp.getBoolean("quran", d.quranProtect), verseLinks = sp.getBoolean("verse_links", d.verseLinks),
            hyphenation = sp.getBoolean("hyphen", d.hyphenation),
        )
    }

    fun update(f: (I18nSettings) -> I18nSettings) {
        val s = f(_s.value); _s.value = s
        sp.edit().putString("numerals", s.numerals.name).putString("calendar", s.calendar.name).putInt("hijri_offset", s.hijriOffset)
            .putString("diacritics", s.diacritics.name).putBoolean("kashida", s.kashida).putBoolean("bidi", s.bidiAuto).putBoolean("poetry", s.poetry)
            .putBoolean("quran", s.quranProtect).putBoolean("verse_links", s.verseLinks).putBoolean("hyphen", s.hyphenation).apply()
    }

    // Per-book overrides (#58 diacritics per book, #76 direction per book, #79 language override), keyed by the book's content key.
    fun bookDirection(bookKey: String): TextDir = runCatching { TextDir.valueOf(sp.getString("dir_$bookKey", "AUTO")!!) }.getOrDefault(TextDir.AUTO)
    fun setBookDirection(bookKey: String, d: TextDir) = sp.edit().putString("dir_$bookKey", d.name).apply()
    fun bookDiacritics(bookKey: String): DiacriticsMode? = sp.getString("diac_$bookKey", null)?.let { runCatching { DiacriticsMode.valueOf(it) }.getOrNull() }
    fun setBookDiacritics(bookKey: String, m: DiacriticsMode?) = sp.edit().apply { if (m == null) remove("diac_$bookKey") else putString("diac_$bookKey", m.name) }.apply()
    fun bookLanguage(bookKey: String): String? = sp.getString("lang_$bookKey", null)
    fun setBookLanguage(bookKey: String, lang: String?) = sp.edit().apply { if (lang == null) remove("lang_$bookKey") else putString("lang_$bookKey", lang) }.apply()

    companion object {
        @Volatile private var inst: I18nPrefs? = null
        fun of(context: Context): I18nPrefs = inst ?: synchronized(this) { inst ?: I18nPrefs(context).also { inst = it } }
    }
}
