package app.sutoor.reader.i18n

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

/** One of the 17 UI languages (feature #75). [tag] = BCP-47 for setApplicationLocales / locales_config. */
data class UiLanguage(val tag: String, val qualifier: String, val native: String, val english: String, val rtl: Boolean)

/**
 * The 17 UI languages, 5 of them right-to-left (FINAL_PLAN §6). Keep in sync with LOCALES in tools/i18n/i18n.py
 * (I18nResourcesTest checks locales_config against this list). Native names are never translated: a user who
 * landed in the wrong language must still recognise their own.
 */
object UiLanguages {
    val all = listOf(
        UiLanguage("ar", "", "العربية", "Arabic", true),
        UiLanguage("en", "en", "English", "English", false),
        UiLanguage("fr", "fr", "Français", "French", false),
        UiLanguage("es", "es", "Español", "Spanish", false),
        UiLanguage("de", "de", "Deutsch", "German", false),
        UiLanguage("pt-BR", "pt-rBR", "Português (Brasil)", "Portuguese (Brazil)", false),
        UiLanguage("tr", "tr", "Türkçe", "Turkish", false),
        UiLanguage("ru", "ru", "Русский", "Russian", false),
        UiLanguage("id", "in", "Bahasa Indonesia", "Indonesian", false),
        UiLanguage("ms", "ms", "Bahasa Melayu", "Malay", false),
        UiLanguage("hi", "hi", "हिन्दी", "Hindi", false),
        UiLanguage("zh-CN", "zh-rCN", "简体中文", "Chinese (Simplified)", false),
        UiLanguage("ja", "ja", "日本語", "Japanese", false),
        UiLanguage("fa", "fa", "فارسی", "Persian", true),
        UiLanguage("ur", "ur", "اردو", "Urdu", true),
        UiLanguage("he", "iw", "עברית", "Hebrew", true),
        UiLanguage("ckb", "b+ckb", "کوردیی ناوەندی", "Kurdish (Sorani)", true),
    )
    const val AUTO = "auto"

    /** Java still reports he/id as the legacy iw/in on older devices; normalise both ways. */
    fun normalize(lang: String): String = when (lang.lowercase(Locale.ROOT).replace('_', '-')) {
        "iw" -> "he"; "in" -> "id"; "zh", "zh-cn", "zh-hans", "zh-hans-cn" -> "zh-CN"; "pt", "pt-br" -> "pt-BR"
        else -> lang.substringBefore('_').let { l -> if (l.contains('-')) l else l.lowercase(Locale.ROOT) }
    }

    fun byTag(tag: String?): UiLanguage? = tag?.let { t -> val n = normalize(t); all.firstOrNull { it.tag.equals(n, true) } ?: all.firstOrNull { it.tag.substringBefore('-') == n.substringBefore('-') } }

    /** Language the device would pick in "Auto" for [locale] (falls back to English, then Arabic is the resource default). */
    fun forLocale(locale: Locale): UiLanguage {
        val n = normalize(locale.toLanguageTag())
        return byTag(n) ?: byTag(locale.language) ?: all[1]
    }

    fun isRtlLanguage(lang: String): Boolean = when (normalize(lang).substringBefore('-')) {
        "ar", "fa", "ur", "he", "iw", "ckb", "ku", "ps", "sd", "ug", "yi", "dv" -> true; else -> false
    }

    /** Applies the per-app language (Android 13+ native, AppCompat backport below). "auto" follows the system. */
    fun apply(tag: String) {
        AppCompatDelegate.setApplicationLocales(if (tag == AUTO) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag))
    }
}
