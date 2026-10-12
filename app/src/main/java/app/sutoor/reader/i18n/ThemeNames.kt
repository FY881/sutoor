package app.sutoor.reader.i18n

import android.content.Context
import app.sutoor.reader.R
import app.sutoor.reader.reader.ReaderTheme

/** Reader colour-mode names as string resources (translated into all 17 languages) instead of the old ar/en pair. */
fun readerThemeNameRes(id: String): Int? = when (id) {
    "day" -> R.string.c_theme_day; "night" -> R.string.c_theme_night; "night_contrast" -> R.string.c_theme_night_contrast
    "sepia" -> R.string.c_theme_sepia; "sepia_contrast" -> R.string.c_theme_sepia_contrast; "twilight" -> R.string.c_theme_twilight
    "console" -> R.string.c_theme_console; "paper" -> R.string.c_theme_paper; "sand" -> R.string.c_theme_sand; "mint" -> R.string.c_theme_mint
    "rose" -> R.string.c_theme_rose; "ocean" -> R.string.c_theme_ocean; "slate" -> R.string.c_theme_slate; "dim" -> R.string.c_theme_dim
    "amoled" -> R.string.c_theme_amoled
    else -> null
}

/** Localised name; themes added later without a resource fall back to the built-in Arabic/English names. */
fun ReaderTheme.localizedName(ctx: Context): String =
    readerThemeNameRes(id)?.let { ctx.getString(it) } ?: name(ctx.resources.configuration.locales[0].language == "ar")
