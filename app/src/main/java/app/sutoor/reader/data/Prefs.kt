package app.sutoor.reader.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Reader look & feel (global). Field order follows ReadEra's reading-settings card (docs/READERA_TEARDOWN.md §2.4).
 * Reflowable (EPUB-like) and fixed-layout (PDF/DjVu/CBZ) keep SEPARATE colour modes, each remembering the previous
 * one for the Day⇄Night corner toggle.
 */
data class ReaderSettings(
    // colour modes
    val themeId: String = "sepia",            // reflowable colour mode (ReadEra default in screenshots: Sepia)
    val themePrev: String = "night",
    val pdfThemeId: String = "day",           // fixed-layout colour mode
    val pdfThemePrev: String = "night",
    // font
    val fontId: String = "naskh",
    val fontSize: Double = 1.0,
    val fontWeight: Double = 1.0,             // FONT THICKNESS (Readium fontWeight, 0.4–2.0)
    val lineHeight: Double = 1.6,
    // layout
    val marginsOn: Boolean = true,
    val pageMargins: Double = 1.0,
    val align: String = "justify",            // justify | start | center | end | original
    val hyphenation: Boolean = true,          // "Justify + Hyphenation" = justify + this
    val paragraphSpacing: Double = 0.0,       // 0 … 2 (rem)
    val paragraphIndent: Double = -1.0,       // -1 = by default (publisher), else 0 … 3 (rem)
    val direction: String = "auto",           // auto | ltr | rtl | vertical
    val twoColumns: Boolean = false,          // false = single-column mode (ReadEra "Single-column mode" on)
    val scroll: Boolean = false,              // reflowable PAGE FLIPPING: false = horizontal, true = vertical
    val publisherStyles: Boolean = false,     // embedded/original styles & fonts
    // fixed layout (PDF)
    val pdfScroll: Boolean = true,            // PDF PAGE FLIPPING: true = vertical (ReadEra default), false = horizontal
    val pdfFit: String = "width",             // width | page
    val pdfTwoPages: Boolean = false,         // two pages in landscape
    val pdfSmartCrop: Boolean = false,
    val pdfSmartSplit: Boolean = false,
    val pdfInvertImages: Boolean = true,      // invert pages for dark colour modes
    val pdfLockZoom: Boolean = false,
    // flipping & indicator
    val indicatorHor: String = "dot_line",    // dot_line | page | percent | none
    val indicatorVer: String = "none",
    val flipAnimation: Boolean = true,
    val flipByTouchHor: Boolean = true,
    val flipByTouchVer: Boolean = false,
    val volumeKeys: Boolean = true,
    // gestures & screen
    val dayNightByTouch: Boolean = true,
    val bookmarkByTouch: Boolean = true,
    val brightnessSwipe: Boolean = false,
    val brightness: Float = -1f,              // -1 = system; 0…1 own value (values < 0.15 dim below the system minimum)
    val keepScreenOn: Boolean = true,
    val showClock: Boolean = true,            // Sutoor extra: clock + chapter status line
    val orientation: String = "auto",         // auto | portrait | landscape | rev_portrait | rev_landscape | sensor
    // selection & tts
    val selectionExtended: Boolean = true,    // Advanced (Copy·Quote·Translate·Dictionary·More) vs Primary (Copy·Quote·More)
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsTimerMin: Int = 0,
    val ttsSkipHeaders: Boolean = true,
    val quoteColor: Int = 2,                  // index into Highlights.colors (amber)
)

data class AppSettings(
    val appTheme: String = "paper", // v1.1: paper (Paper & Ink, default, follows system day/night) | teal (ReadEra palette under glass) | classic (flat ReadEra) | system | light | dark
    val accent: String = "amber", // amber #FFC107 (ReadEra) | brand #E09F3E
    val dynamicColor: Boolean = false,
    val grid: Boolean = false,     // legacy (v0.1/0.2); superseded by view
    val sort: String = "recent",   // legacy (v0.1/0.2); superseded by per-section sort
    val view: String = "FULL",     // FULL | BRIEF | THUMBNAILS | GRID (all free)
    val section: String = "BOOKS",
    val readOnStart: Boolean = false,
    val doubleBackExit: Boolean = true,
    val fullscreen: String = "reading", // off | reading | reading_library
    val scanScope: String = "everywhere", // everywhere | downloads | folders
    val txtDiscovery: String = "enabled", // enabled | downloads | disabled
    val hiddenFiles: Boolean = false,
    val autoScan: Boolean = true,
    val multiDoc: Boolean = false,
    val language: String = "auto", // auto | a UiLanguages tag (17 languages) [track-c]
    val translatorPkg: String = "", // "" = ask / system chooser
    val dictionaryPkg: String = "",
    val webEngine: String = "google", // google | duckduckgo | wikipedia | bing
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("sutoor", Context.MODE_PRIVATE)

    private val _reader = MutableStateFlow(loadReader())
    val reader: StateFlow<ReaderSettings> = _reader
    private val _app = MutableStateFlow(loadApp())
    val app: StateFlow<AppSettings> = _app

    private fun SharedPreferences.d(k: String, def: Double) = getFloat(k, def.toFloat()).toDouble()
    private fun SharedPreferences.s(k: String, def: String) = getString(k, def) ?: def

    private fun loadReader(): ReaderSettings {
        val d = ReaderSettings()
        return with(sp) {
            ReaderSettings(
                themeId = s("r_theme", d.themeId), themePrev = s("r_theme_prev", d.themePrev),
                pdfThemeId = s("r_pdf_theme", d.pdfThemeId), pdfThemePrev = s("r_pdf_theme_prev", d.pdfThemePrev),
                fontId = s("r_font", d.fontId), fontSize = d("r_size", d.fontSize), fontWeight = d("r_weight", d.fontWeight),
                lineHeight = d("r_lh", d.lineHeight), marginsOn = getBoolean("r_margins_on", d.marginsOn), pageMargins = d("r_margins", d.pageMargins),
                align = s("r_align", d.align), hyphenation = getBoolean("r_hyph", d.hyphenation),
                paragraphSpacing = d("r_par_sp", d.paragraphSpacing), paragraphIndent = d("r_par_ind", d.paragraphIndent),
                direction = s("r_dir", d.direction), twoColumns = getBoolean("r_cols2", d.twoColumns),
                scroll = getBoolean("r_scroll", d.scroll), publisherStyles = getBoolean("r_pub", d.publisherStyles),
                pdfScroll = getBoolean("r_pdfscroll", d.pdfScroll), pdfFit = s("r_pdf_fit", d.pdfFit), pdfTwoPages = getBoolean("r_pdf_two", d.pdfTwoPages),
                pdfSmartCrop = getBoolean("r_pdf_crop", d.pdfSmartCrop), pdfSmartSplit = getBoolean("r_pdf_split", d.pdfSmartSplit),
                pdfInvertImages = getBoolean("r_pdf_invert", d.pdfInvertImages), pdfLockZoom = getBoolean("r_pdf_lock", d.pdfLockZoom),
                indicatorHor = s("r_ind_hor", d.indicatorHor), indicatorVer = s("r_ind_ver", d.indicatorVer),
                flipAnimation = getBoolean("r_anim", d.flipAnimation), flipByTouchHor = getBoolean("r_touch_hor", d.flipByTouchHor),
                flipByTouchVer = getBoolean("r_touch_ver", d.flipByTouchVer), volumeKeys = getBoolean("r_vol", d.volumeKeys),
                dayNightByTouch = getBoolean("r_dn_touch", d.dayNightByTouch), bookmarkByTouch = getBoolean("r_bm_touch", d.bookmarkByTouch),
                brightnessSwipe = getBoolean("r_br_swipe", d.brightnessSwipe), brightness = getFloat("r_brightness", d.brightness),
                keepScreenOn = getBoolean("r_screen", d.keepScreenOn), showClock = getBoolean("r_clock", d.showClock),
                orientation = s("r_orient", d.orientation), selectionExtended = getBoolean("r_sel_ext", d.selectionExtended),
                ttsRate = getFloat("r_tts_rate", d.ttsRate), ttsPitch = getFloat("r_tts_pitch", d.ttsPitch), ttsTimerMin = getInt("r_tts_timer", d.ttsTimerMin),
                ttsSkipHeaders = getBoolean("r_tts_skip", d.ttsSkipHeaders), quoteColor = getInt("r_quote_color", d.quoteColor),
            )
        }
    }

    fun setReader(s: ReaderSettings) {
        _reader.value = s
        sp.edit().putString("r_theme", s.themeId).putString("r_theme_prev", s.themePrev).putString("r_pdf_theme", s.pdfThemeId)
            .putString("r_pdf_theme_prev", s.pdfThemePrev).putString("r_font", s.fontId).putFloat("r_size", s.fontSize.toFloat())
            .putFloat("r_weight", s.fontWeight.toFloat()).putFloat("r_lh", s.lineHeight.toFloat()).putBoolean("r_margins_on", s.marginsOn)
            .putFloat("r_margins", s.pageMargins.toFloat()).putString("r_align", s.align).putBoolean("r_hyph", s.hyphenation)
            .putFloat("r_par_sp", s.paragraphSpacing.toFloat()).putFloat("r_par_ind", s.paragraphIndent.toFloat()).putString("r_dir", s.direction)
            .putBoolean("r_cols2", s.twoColumns).putBoolean("r_scroll", s.scroll).putBoolean("r_pub", s.publisherStyles)
            .putBoolean("r_pdfscroll", s.pdfScroll).putString("r_pdf_fit", s.pdfFit).putBoolean("r_pdf_two", s.pdfTwoPages)
            .putBoolean("r_pdf_crop", s.pdfSmartCrop).putBoolean("r_pdf_split", s.pdfSmartSplit).putBoolean("r_pdf_invert", s.pdfInvertImages)
            .putBoolean("r_pdf_lock", s.pdfLockZoom).putString("r_ind_hor", s.indicatorHor).putString("r_ind_ver", s.indicatorVer)
            .putBoolean("r_anim", s.flipAnimation).putBoolean("r_touch_hor", s.flipByTouchHor).putBoolean("r_touch_ver", s.flipByTouchVer)
            .putBoolean("r_vol", s.volumeKeys).putBoolean("r_dn_touch", s.dayNightByTouch).putBoolean("r_bm_touch", s.bookmarkByTouch)
            .putBoolean("r_br_swipe", s.brightnessSwipe).putFloat("r_brightness", s.brightness).putBoolean("r_screen", s.keepScreenOn)
            .putBoolean("r_clock", s.showClock).putString("r_orient", s.orientation).putBoolean("r_sel_ext", s.selectionExtended)
            .putFloat("r_tts_rate", s.ttsRate).putFloat("r_tts_pitch", s.ttsPitch).putInt("r_tts_timer", s.ttsTimerMin)
            .putBoolean("r_tts_skip", s.ttsSkipHeaders).putInt("r_quote_color", s.quoteColor).apply()
    }

    private fun loadApp(): AppSettings {
        val d = AppSettings()
        return with(sp) {
            AppSettings(
                appTheme = AppThemeMigration.migrate(getString("a_theme", null), getBoolean(AppThemeMigration.KEY, false), d.appTheme).also { t ->
                    if (!getBoolean(AppThemeMigration.KEY, false)) edit().putBoolean(AppThemeMigration.KEY, true).putString("a_theme", t).apply()
                }, accent = s("a_accent", d.accent), dynamicColor = getBoolean("a_dyn", d.dynamicColor),
                grid = getBoolean("a_grid", d.grid), sort = s("a_sort", d.sort),
                // v0.2 had grid on by default for everyone, so v0.3 lands everyone on ReadEra's Full view once
                view = s("a_view", d.view),
                section = s("a_section", d.section), readOnStart = getBoolean("a_read_start", d.readOnStart),
                doubleBackExit = getBoolean("a_double_back", d.doubleBackExit), fullscreen = s("a_fullscreen", d.fullscreen),
                scanScope = s("a_scan_scope", d.scanScope), txtDiscovery = s("a_txt", d.txtDiscovery), hiddenFiles = getBoolean("a_hidden", d.hiddenFiles),
                autoScan = getBoolean("a_autoscan", d.autoScan), multiDoc = getBoolean("a_multidoc", d.multiDoc), language = s("a_lang", d.language),
                translatorPkg = s("a_translator", d.translatorPkg), dictionaryPkg = s("a_dictionary", d.dictionaryPkg), webEngine = s("a_web", d.webEngine),
            )
        }
    }

    fun setApp(s: AppSettings) {
        _app.value = s
        sp.edit().putString("a_theme", s.appTheme).putString("a_accent", s.accent).putBoolean("a_dyn", s.dynamicColor).putBoolean("a_grid", s.grid)
            .putString("a_sort", s.sort).putString("a_view", s.view).putString("a_section", s.section).putBoolean("a_read_start", s.readOnStart)
            .putBoolean("a_double_back", s.doubleBackExit).putString("a_fullscreen", s.fullscreen).putString("a_scan_scope", s.scanScope)
            .putString("a_txt", s.txtDiscovery).putBoolean("a_hidden", s.hiddenFiles).putBoolean("a_autoscan", s.autoScan)
            .putBoolean("a_multidoc", s.multiDoc).putString("a_lang", s.language).putString("a_translator", s.translatorPkg)
            .putString("a_dictionary", s.dictionaryPkg).putString("a_web", s.webEngine).apply()
    }

    /** Per-section sort "KEY:asc|desc" (ReadEra keeps a sort per section). */
    fun sortFor(section: String, default: String): String = sp.getString("sort_$section", default) ?: default
    fun setSortFor(section: String, value: String) { sp.edit().putString("sort_$section", value).apply(); _sortTick.value++ }
    private val _sortTick = MutableStateFlow(0)
    val sortTick: StateFlow<Int> = _sortTick

    fun filters(): Set<String> = sp.getStringSet("filters", emptySet())!!.toSet()
    fun setFilters(v: Set<String>) { sp.edit().putStringSet("filters", v).apply(); _sortTick.value++ }

    fun folders(): Set<String> = sp.getStringSet("folders", emptySet())!!.toSet()
    fun addFolder(uri: String) { sp.edit().putStringSet("folders", folders() + uri).apply() }
    fun removeFolder(uri: String) { sp.edit().putStringSet("folders", folders() - uri).apply() }

    /** Excluded folders (absolute paths or SAF folder names); the scanner skips them. */
    fun excluded(): Set<String> = sp.getStringSet("excluded", emptySet())!!.toSet()
    fun addExcluded(path: String) { sp.edit().putStringSet("excluded", excluded() + path).apply(); _sortTick.value++ }
    fun removeExcluded(path: String) { sp.edit().putStringSet("excluded", excluded() - path).apply(); _sortTick.value++ }

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) { sp.edit().putBoolean("onboarded", v).apply() }
    var termsAccepted: Boolean
        get() = sp.getBoolean("terms_ok", false)
        set(v) { sp.edit().putBoolean("terms_ok", v).apply() }
    /** Reader coach marks (centre tap, Day-Night corner, Bookmark corner) shown once. */
    var hintsShown: Boolean
        get() = sp.getBoolean("hints_shown", false)
        set(v) { sp.edit().putBoolean("hints_shown", v).apply() }
    var lastBookId: Long
        get() = sp.getLong("last_book", -1)
        set(v) { sp.edit().putLong("last_book", v).apply() }
}

/**
 * v1.1 one-time theme migration: the old default (teal glass) moves to the new default «Paper & Ink»; any theme the
 * user picked on purpose (classic, light, dark, system, the 24 design themes, custom) is kept. Runs once (flag [KEY]).
 */
object AppThemeMigration {
    const val KEY = "a_theme_v11"
    fun migrate(stored: String?, done: Boolean, default: String = "paper"): String = when {
        stored == null -> default
        done -> stored
        stored == "teal" -> default
        else -> stored
    }
}
