package app.sutoor.reader.reader.b

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Track B reader settings (EPUB extras, Sutoor PDF engine, notes, accessibility & comfort).
 * Kept in their own SharedPreferences file ("sutoor_b") so they never collide with the shared [app.sutoor.reader.data.Prefs].
 * The PDF crop/split/two-pages/lock-zoom switches live in the shared ReaderSettings (they existed as disabled UI).
 */
data class ReaderBSettings(
    // ---- EPUB
    val spread: String = "auto",            // #26 auto (two pages in landscape/tablet) | never | always
    val footnotes: String = "popup",        // #25 popup | follow
    val autoScrollSpeed: Int = 4,           // #28 1..10
    val keyFlip: Boolean = true,            // #29 arrows, PageUp/Down, space, media & HID page-turner keys
    val pageAnim: String = "slide",         // #30 slide | fade | curl | none
    val perBook: Boolean = true,            // #31 typography remembered per book
    val imageViewer: Boolean = true,        // #32 double tap opens images/tables full screen
    val userFont: String = "",              // #27 file name in filesDir/user_fonts ("" = none selected)
    // ---- PDF
    val pdfEngine: String = "sutoor",       // sutoor (own PDFium renderer: crop/split/two pages/zoom lock) | readium
    val pdfEnhance: Boolean = false,        // #44 auto contrast + despeckle + deskew for scans
    val pdfZoom: Float = 1f,                // remembered zoom for "lock zoom"
    // ---- notes
    val hlStyle: String = "highlight",      // #87 highlight | underline | squiggly | strike
    val safePalette: Boolean = false,       // #87 colour-blind-safe palette (Okabe–Ito)
    // ---- accessibility & comfort
    val ruler: Boolean = false,             // #123 focus line / reading ruler
    val rulerLines: Int = 2,
    val rulerY: Float = 0.42f,
    val highContrast: Boolean = false,      // #124
    val warm: String = "off",               // #125 off | on | schedule
    val warmFrom: Int = 20 * 60,            // minutes after midnight (custom schedule)
    val warmTo: Int = 6 * 60 + 30,
    val warmSun: Boolean = true,            // follow sunset→sunrise (approximate, by time zone) instead of fixed times
    val warmStrength: Float = 0.35f,
    val letterSpacing: Double = 0.0,        // #126 0..0.5 (Readium letterSpacing)
    val wordSpacing: Double = 0.0,          // #126 0..1 (Readium wordSpacing)
    val reduceMotion: String = "system",    // #127 system | on | off
    val dyslexic: Boolean = false,          // #126 OpenDyslexic (Latin text; Arabic keeps the chosen Arabic font)
    val a11yPreset: Boolean = false,        // #124 low-vision preset applied (big harakat font, 150 %, wide lines)
)

class PrefsB(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("sutoor_b", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(load())
    val settings: StateFlow<ReaderBSettings> = _s

    private fun load(): ReaderBSettings {
        val d = ReaderBSettings()
        return with(sp) {
            ReaderBSettings(
                spread = getString("spread", d.spread)!!, footnotes = getString("footnotes", d.footnotes)!!,
                autoScrollSpeed = getInt("as_speed", d.autoScrollSpeed), keyFlip = getBoolean("key_flip", d.keyFlip),
                pageAnim = getString("page_anim", d.pageAnim)!!, perBook = getBoolean("per_book", d.perBook),
                imageViewer = getBoolean("img_viewer", d.imageViewer), userFont = getString("user_font", d.userFont)!!,
                pdfEngine = getString("pdf_engine", d.pdfEngine)!!, pdfEnhance = getBoolean("pdf_enhance", d.pdfEnhance),
                pdfZoom = getFloat("pdf_zoom", d.pdfZoom),
                hlStyle = getString("hl_style", d.hlStyle)!!, safePalette = getBoolean("safe_palette", d.safePalette),
                ruler = getBoolean("ruler", d.ruler), rulerLines = getInt("ruler_lines", d.rulerLines), rulerY = getFloat("ruler_y", d.rulerY),
                highContrast = getBoolean("high_contrast", d.highContrast),
                warm = getString("warm", d.warm)!!, warmFrom = getInt("warm_from", d.warmFrom), warmTo = getInt("warm_to", d.warmTo),
                warmSun = getBoolean("warm_sun", d.warmSun), warmStrength = getFloat("warm_strength", d.warmStrength),
                letterSpacing = getFloat("letter_sp", d.letterSpacing.toFloat()).toDouble(), wordSpacing = getFloat("word_sp", d.wordSpacing.toFloat()).toDouble(),
                reduceMotion = getString("reduce_motion", d.reduceMotion)!!,
                dyslexic = getBoolean("dyslexic", d.dyslexic), a11yPreset = getBoolean("a11y_preset", d.a11yPreset),
            )
        }
    }

    fun update(f: (ReaderBSettings) -> ReaderBSettings) = set(f(_s.value))

    /** The underlying preferences file (small Track-B extras such as the accessibility snapshot). */
    fun raw(): SharedPreferences = sp

    fun set(s: ReaderBSettings) {
        _s.value = s
        sp.edit().putString("spread", s.spread).putString("footnotes", s.footnotes).putInt("as_speed", s.autoScrollSpeed)
            .putBoolean("key_flip", s.keyFlip).putString("page_anim", s.pageAnim).putBoolean("per_book", s.perBook)
            .putBoolean("img_viewer", s.imageViewer).putString("user_font", s.userFont).putString("pdf_engine", s.pdfEngine)
            .putBoolean("pdf_enhance", s.pdfEnhance).putFloat("pdf_zoom", s.pdfZoom).putString("hl_style", s.hlStyle)
            .putBoolean("safe_palette", s.safePalette).putBoolean("ruler", s.ruler).putInt("ruler_lines", s.rulerLines)
            .putFloat("ruler_y", s.rulerY).putBoolean("high_contrast", s.highContrast).putString("warm", s.warm)
            .putInt("warm_from", s.warmFrom).putInt("warm_to", s.warmTo).putBoolean("warm_sun", s.warmSun)
            .putFloat("warm_strength", s.warmStrength).putFloat("letter_sp", s.letterSpacing.toFloat())
            .putFloat("word_sp", s.wordSpacing.toFloat()).putString("reduce_motion", s.reduceMotion)
            .putBoolean("dyslexic", s.dyslexic).putBoolean("a11y_preset", s.a11yPreset).apply()
    }

    // ---- per-book typography (#31): JSON blobs keyed by book id, plus the user's "default" snapshot
    fun bookStyle(bookId: Long): String? = sp.getString("book_style_$bookId", null)
    fun setBookStyle(bookId: Long, json: String?) { sp.edit().apply { if (json == null) remove("book_style_$bookId") else putString("book_style_$bookId", json) }.apply() }
    var defaultStyle: String?
        get() = sp.getString("default_style", null)
        set(v) { sp.edit().putString("default_style", v).apply() }

    // ---- PDF per-book data: crop box "l,t,r,b" (#34) and remembered passwords are NOT here (see PdfPasswords)
    fun pdfCrop(bookKey: String): String? = sp.getString("crop_$bookKey", null)
    fun setPdfCrop(bookKey: String, v: String?) { sp.edit().apply { if (v == null) remove("crop_$bookKey") else putString("crop_$bookKey", v) }.apply() }

    // ---- OCR quota (#42): pages recognised today
    fun ocrUsed(day: String): Int = if (sp.getString("ocr_day", "") == day) sp.getInt("ocr_used", 0) else 0
    fun addOcrUse(day: String, n: Int = 1) { val used = ocrUsed(day); sp.edit().putString("ocr_day", day).putInt("ocr_used", used + n).apply() }

    /** Sutoor Plus switch for Track-B features until the integrator wires real entitlements (debug builds: always on). */
    var plusOverride: Boolean
        get() = sp.getBoolean("plus_override", false)
        set(v) { sp.edit().putBoolean("plus_override", v).apply() }

    companion object {
        @Volatile private var inst: PrefsB? = null
        fun get(c: Context): PrefsB = inst ?: synchronized(this) { inst ?: PrefsB(c).also { inst = it } }
    }
}

val Context.prefsB: PrefsB get() = PrefsB.get(this)
