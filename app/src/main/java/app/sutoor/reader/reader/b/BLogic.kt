package app.sutoor.reader.reader.b

import android.view.KeyEvent
import app.sutoor.reader.data.ReaderSettings
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure Track-B reader logic (no Android runtime needed; constants only), unit-tested in BLogicTest.
 */

/** #29 Keyboard / Bluetooth page-turner keys → page direction: +1 next, -1 previous, 0 not a flip key. */
object KeyFlip {
    /**
     * @param rtl right-to-left book: the LEFT arrow moves forward (like turning an Arabic page).
     * @param shift shift held (Shift+Space = previous page).
     */
    fun direction(keyCode: Int, rtl: Boolean, shift: Boolean = false): Int = when (keyCode) {
        KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_NAVIGATE_NEXT, KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_R2 -> 1
        KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_NAVIGATE_PREVIOUS, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_L2 -> -1
        KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (shift) -1 else 1
        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_SYSTEM_NAVIGATION_RIGHT -> if (rtl) -1 else 1
        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_SYSTEM_NAVIGATION_LEFT -> if (rtl) 1 else -1
        // headset / remote play-pause button = next page (one-button page turners and selfie remotes)
        KeyEvent.KEYCODE_HEADSETHOOK, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_CAMERA -> 1
        else -> 0
    }
}

/** #31 Typography remembered per book. Serialised as "k=v;k=v" (no org.json so it stays JVM-testable). */
data class BookStyle(
    val fontId: String, val fontSize: Double, val fontWeight: Double, val lineHeight: Double,
    val marginsOn: Boolean, val pageMargins: Double, val align: String, val hyphenation: Boolean,
    val paragraphSpacing: Double, val paragraphIndent: Double, val publisherStyles: Boolean, val direction: String,
) {
    fun applyTo(s: ReaderSettings) = s.copy(
        fontId = fontId, fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight, marginsOn = marginsOn,
        pageMargins = pageMargins, align = align, hyphenation = hyphenation, paragraphSpacing = paragraphSpacing,
        paragraphIndent = paragraphIndent, publisherStyles = publisherStyles, direction = direction,
    )

    fun encode(): String = listOf(
        "font" to fontId, "size" to fontSize, "weight" to fontWeight, "line" to lineHeight, "mon" to marginsOn, "margins" to pageMargins,
        "align" to align, "hyph" to hyphenation, "psp" to paragraphSpacing, "pind" to paragraphIndent, "pub" to publisherStyles, "dir" to direction,
    ).joinToString(";") { (k, v) -> "$k=${v.toString().replace(";", "").replace("=", "")}" }

    companion object {
        fun of(s: ReaderSettings) = BookStyle(s.fontId, s.fontSize, s.fontWeight, s.lineHeight, s.marginsOn, s.pageMargins, s.align, s.hyphenation,
            s.paragraphSpacing, s.paragraphIndent, s.publisherStyles, s.direction)

        /** Decodes; missing/garbled keys fall back to [base]. */
        fun decode(text: String?, base: BookStyle): BookStyle {
            if (text.isNullOrBlank()) return base
            val m = text.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            fun d(k: String, def: Double) = m[k]?.toDoubleOrNull() ?: def
            fun b(k: String, def: Boolean) = m[k]?.toBooleanStrictOrNull() ?: def
            return BookStyle(
                m["font"] ?: base.fontId, d("size", base.fontSize).coerceIn(0.5, 3.5), d("weight", base.fontWeight), d("line", base.lineHeight),
                b("mon", base.marginsOn), d("margins", base.pageMargins), m["align"] ?: base.align, b("hyph", base.hyphenation),
                d("psp", base.paragraphSpacing), d("pind", base.paragraphIndent), b("pub", base.publisherStyles), m["dir"] ?: base.direction,
            )
        }

        /** True when a settings change touched typography (so it should be saved to the book). */
        fun differs(a: ReaderSettings, b: ReaderSettings) = of(a) != of(b)
    }
}

/** #125 Warm light: a warm filter between sunset and sunrise (or fixed times), faded in/out over [RAMP] minutes. */
object WarmLight {
    const val RAMP = 30

    /** Minutes since midnight of sunrise and sunset (NOAA simplified), local clock with [tzHours] offset. */
    fun sunTimes(dayOfYear: Int, lat: Double, lon: Double, tzHours: Double): Pair<Int, Int> {
        val g = 2 * PI / 365.0 * (dayOfYear - 1)
        val eqTime = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
        val decl = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) - 0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
        val latR = Math.toRadians(lat)
        val cosHa = (cos(Math.toRadians(90.833)) / (cos(latR) * cos(decl)) - tan(latR) * tan(decl)).coerceIn(-1.0, 1.0)
        val ha = Math.toDegrees(acos(cosHa))
        val noon = 720 - 4 * lon - eqTime + tzHours * 60
        val rise = (noon - 4 * ha).roundToInt().mod(1440)
        val set = (noon + 4 * ha).roundToInt().mod(1440)
        return rise to set
    }

    /** Approximate location from the time zone when no location is known: longitude from the UTC offset, a mid latitude. */
    fun approxLonLat(tzHours: Double, tzId: String): Pair<Double, Double> {
        known[tzId]?.let { return it }
        return tzHours * 15.0 to 30.0
    }

    private val known = mapOf(
        "Africa/Cairo" to (31.24 to 30.04), "Asia/Riyadh" to (46.72 to 24.71), "Asia/Dubai" to (55.27 to 25.2), "Asia/Baghdad" to (44.36 to 33.31),
        "Asia/Amman" to (35.93 to 31.95), "Asia/Beirut" to (35.5 to 33.89), "Asia/Damascus" to (36.29 to 33.51), "Africa/Casablanca" to (-7.59 to 33.57),
        "Africa/Algiers" to (3.06 to 36.75), "Africa/Tunis" to (10.18 to 36.8), "Asia/Kuwait" to (47.98 to 29.37), "Asia/Qatar" to (51.53 to 25.29),
        "Africa/Khartoum" to (32.53 to 15.5), "Asia/Muscat" to (58.4 to 23.59), "Asia/Aden" to (45.03 to 12.79), "Europe/London" to (-0.13 to 51.5),
        "Europe/Istanbul" to (28.98 to 41.01), "America/New_York" to (-74.0 to 40.71), "Europe/Paris" to (2.35 to 48.86), "Asia/Jakarta" to (106.85 to -6.2),
    )

    /** Is [now] (minutes) inside the night window [from, to) that may wrap midnight. */
    fun inWindow(now: Int, from: Int, to: Int): Boolean = if (from <= to) now in from until to else now >= from || now < to

    /**
     * Filter strength 0..1 at [now]: [strength] inside the window with a linear ramp of [RAMP] minutes after start and
     * before end; 0 outside. mode: off | on | schedule.
     */
    fun level(mode: String, now: Int, from: Int, to: Int, strength: Float): Float {
        if (mode == "on") return strength
        if (mode != "schedule" || !inWindow(now, from, to)) return 0f
        val sinceStart = (now - from).mod(1440)
        val untilEnd = (to - now).mod(1440)
        val k = minOf(1f, sinceStart / RAMP.toFloat(), untilEnd / RAMP.toFloat())
        return strength * k.coerceIn(0f, 1f)
    }
}

/** #127 Reduce motion: system "remove animations" (animator scale 0) or the explicit Sutoor switch. */
object Motion {
    fun reduce(setting: String, systemAnimatorScale: Float): Boolean = when (setting) { "on" -> true; "off" -> false; else -> systemAnimatorScale == 0f }

    /** Page animation actually used: with reduced motion every movement becomes a short fade (or none). */
    fun pageAnim(chosen: String, reduce: Boolean): String = if (reduce && chosen != "none") "fade" else chosen
}

/** #87 Highlight styles and the colour-blind-safe palette (Okabe–Ito), mapped one-to-one onto ReadEra's five colours. */
object HlPalette {
    val styles = listOf("highlight", "underline", "squiggly", "strike")
    val readEra = listOf(0xFFB0BEC5.toInt(), 0xFFFF8A80.toInt(), 0xFFFFD54F.toInt(), 0xFFA5D6A7.toInt(), 0xFF81D4FA.toInt())
    val safe = listOf(0xFF999999.toInt(), 0xFFD55E00.toInt(), 0xFFE69F00.toInt(), 0xFF009E73.toInt(), 0xFF56B4E9.toInt())
    /** Shape used next to each colour so meaning never depends on colour alone. */
    val symbols = listOf("●", "▲", "■", "◆", "★")

    fun display(color: Int, safePalette: Boolean): Int {
        if (!safePalette) return color
        val i = readEra.indexOf(color)
        return if (i >= 0) safe[i] else color
    }
    fun symbolOf(color: Int): String = readEra.indexOf(color).takeIf { it >= 0 }?.let { symbols[it] } ?: "●"
    fun normalise(style: String?) = style?.takeIf { it in styles } ?: "highlight"
}

/** #28 Auto-scroll speed: level 1..10 → CSS pixels per second (gentle at the bottom, fast at the top). */
object AutoScroll {
    fun pxPerSecond(level: Int): Float { val l = level.coerceIn(1, 10); return 8f * l + 1.6f * l * l }
    /** Pixels to move in one frame of [frameMs]. Accumulates fractions in [carry] (returned second). */
    fun step(level: Int, frameMs: Long, carry: Float): Pair<Int, Float> {
        val exact = pxPerSecond(level) * frameMs / 1000f + carry
        val whole = exact.toInt()
        return whole to (exact - whole)
    }
}

/** #42 on-device OCR: free and unlimited for everyone (Sutoor is fully free; recognition never leaves the phone). */
object OcrQuota {
    @Suppress("UNUSED_PARAMETER")
    fun remaining(used: Int) = Int.MAX_VALUE
}
