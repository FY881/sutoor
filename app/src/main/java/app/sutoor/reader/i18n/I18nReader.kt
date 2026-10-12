package app.sutoor.reader.i18n

import androidx.lifecycle.LifecycleCoroutineScope
import app.sutoor.reader.data.Book
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.util.Language
import org.readium.r2.navigator.preferences.ReadingProgression
import android.content.Context

/**
 * Glue between the EPUB reader (track B's ReaderActivity) and the track-C text layer. ReaderActivity calls:
 *  - [language]/[hyphens]/[progression] while building EpubPreferences (#76 per-book direction, #78 hyphenation by lang),
 *  - [attach] once the EpubNavigatorFragment exists: re-injects [I18nJs] on every page/chapter change and setting change,
 *    and learns the book's language from its text when the metadata has none (#79).
 */
object I18nReader {
    private val surahs by lazy { I18nJs.surahNamesJson() }

    /** Effective book language: user override › EPUB metadata › detected from text. */
    fun language(ctx: Context, book: Book, metadataLang: String?): String? =
        I18nPrefs.of(ctx).bookLanguage(book.key) ?: (book.language ?: metadataLang)?.takeIf { it.isNotBlank() && it != "und" }

    fun readiumLanguage(ctx: Context, book: Book, metadataLang: String?): Language? = language(ctx, book, metadataLang)?.let { runCatching { Language(it) }.getOrNull() }

    /** #78: hyphenation follows the user switch but is forced off for scripts that do not hyphenate. */
    fun hyphens(lang: String?, userWants: Boolean?, byLanguage: Boolean = true): Boolean? = userWants?.let { it && (!byLanguage || lang == null || LanguageDetect.hyphenates(lang)) }
    fun hyphens(ctx: Context, lang: String?, userWants: Boolean?): Boolean? = hyphens(lang, userWants, I18nPrefs.of(ctx).settings.value.hyphenation)

    /** #76: per-book direction override wins over the global reader direction ("auto" | "ltr" | "rtl" | "vertical"). */
    fun direction(ctx: Context, book: Book, global: String): String = when (I18nPrefs.of(ctx).bookDirection(book.key)) {
        TextDir.RTL -> "rtl"; TextDir.LTR -> "ltr"; TextDir.VERTICAL -> "vertical"; TextDir.AUTO -> global
    }

    fun progression(dir: String): ReadingProgression? = when (dir) { "ltr" -> ReadingProgression.LTR; "rtl" -> ReadingProgression.RTL; else -> null }

    fun options(ctx: Context, book: Book, lang: String?, originalFont: Boolean): ReaderTextOptions {
        val p = I18nPrefs.of(ctx); val s = p.settings.value
        return ReaderTextOptions(
            diacritics = p.bookDiacritics(book.key) ?: s.diacritics, kashida = s.kashida, bidiAuto = s.bidiAuto, poetry = s.poetry,
            quranProtect = s.quranProtect, verseLinks = s.verseLinks, lang = lang, scriptFonts = originalFont,
        )
    }

    /**
     * Keeps the text layer applied. [originalFont] tells whether the user kept the publisher/"original" font, in which
     * case per-script font stacks (#77) are injected.
     */
    fun attach(ctx: Context, scope: LifecycleCoroutineScope, nav: EpubNavigatorFragment, book: Book, metadataLang: String?, originalFont: () -> Boolean): Job {
        val prefs = I18nPrefs.of(ctx)
        return scope.launch {
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            combine(nav.currentLocator.map { it.href.toString() + "#" + (it.locations.progression ?: 0.0) }, prefs.settings) { l, s -> l to s }
                .debounce(250)
                .collectLatest {
                    // The new resource may still be loading: apply now and once more after layout settles.
                    for (wait in longArrayOf(0, 900)) {
                        delay(wait)
                        val lang = language(ctx, book, metadataLang)
                        val res = runCatching { nav.evaluateJavascript(I18nJs.script(options(ctx, book, lang, originalFont()), surahs)) }.getOrNull()
                        if (lang == null && res != null) learnLanguage(ctx, book, res)
                    }
                }
        }
    }

    private fun learnLanguage(ctx: Context, book: Book, jsResult: String) {
        val v = runCatching { org.json.JSONTokener(jsResult).nextValue() }.getOrNull()
        val raw = when (v) { is JSONObject -> v; is String -> runCatching { JSONObject(v) }.getOrNull(); else -> null } ?: return
        val sample = raw.optString("sample")
        LanguageDetect.detect(sample)?.takeIf { it.confidence > 0.3 }?.let { I18nPrefs.of(ctx).setBookLanguage(book.key, it.lang) }
    }
}
