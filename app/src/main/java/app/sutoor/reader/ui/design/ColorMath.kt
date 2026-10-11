package app.sutoor.reader.ui.design

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure colour maths on packed ARGB ints (no Android types, so it is unit-tested on the JVM).
 * Used by the theme registry, the adaptive glass tint (§3.1), and the custom theme builder's live WCAG check (§5.4).
 */
object ColorMath {
    fun a(c: Int) = (c ushr 24) and 0xFF
    fun r(c: Int) = (c shr 16) and 0xFF
    fun g(c: Int) = (c shr 8) and 0xFF
    fun b(c: Int) = c and 0xFF
    fun argb(a: Int, r: Int, g: Int, b: Int) = (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    fun opaque(c: Int) = c or (0xFF shl 24)

    /** Parses "#RRGGBB" / "#AARRGGBB" / "RRGGBB". Returns null when malformed. */
    fun parse(hex: String): Int? {
        val h = hex.trim().removePrefix("#")
        if (h.length != 6 && h.length != 8) return null
        if (!h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val v = h.toLong(16)
        return if (h.length == 6) (0xFF000000L or v).toInt() else v.toInt()
    }

    fun hex(c: Int): String = "#%06X".format(c and 0xFFFFFF)

    private fun channel(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    /** WCAG 2.x relative luminance of an opaque colour (alpha ignored). */
    fun luminance(c: Int): Double = 0.2126 * channel(r(c)) + 0.7152 * channel(g(c)) + 0.0722 * channel(b(c))

    /** WCAG contrast ratio, 1.0 … 21.0. */
    fun contrast(fg: Int, bg: Int): Double {
        val l1 = luminance(fg); val l2 = luminance(bg)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    fun isDark(c: Int) = luminance(c) < 0.18

    /** Linear blend: t = 0 → a, t = 1 → b (opaque result). */
    fun blend(from: Int, to: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun mix(x: Int, y: Int) = (x + (y - x) * k).roundToInt()
        return argb(255, mix(r(from), r(to)), mix(g(from), g(to)), mix(b(from), b(to)))
    }

    /** Composites [top] with alpha [alpha] over an opaque [bottom]. */
    fun over(top: Int, alpha: Float, bottom: Int) = blend(bottom, top, alpha)

    fun withAlpha(c: Int, alpha: Float) = (c and 0xFFFFFF) or ((alpha.coerceIn(0f, 1f) * 255).roundToInt() shl 24)

    fun lighten(c: Int, t: Float) = blend(c, 0xFFFFFFFF.toInt(), t)
    fun darken(c: Int, t: Float) = blend(c, 0xFF000000.toInt(), t)

    /**
     * Closest colour to [fg] (moving toward black or white, whichever reaches it sooner) whose contrast on [bg]
     * is at least [min]. Returns [fg] itself when it already passes. Used to "suggest the nearest valid colour".
     */
    fun nearestPassing(fg: Int, bg: Int, min: Double = 4.5): Int {
        if (contrast(fg, bg) >= min) return opaque(fg)
        val towardLight = isDark(bg) // dark background → move the colour lighter first
        val candidates = listOf(towardLight, !towardLight)
        for (light in candidates) {
            for (i in 1..100) {
                val t = i / 100f
                val c = if (light) lighten(fg, t) else darken(fg, t)
                if (contrast(c, bg) >= min) return c
            }
        }
        return if (isDark(bg)) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    }

    /**
     * Adaptive glass tint (§3.1): the smallest tint opacity (≥ [floor]) such that [text] laid over [tint]
     * composited on the brightest/darkest thing behind the glass ([behind]) keeps contrast ≥ [min].
     * Returns a value in [floor, 1].
     */
    fun adaptiveTintAlpha(text: Int, tint: Int, behind: List<Int>, min: Double = 4.5, floor: Float = 0.30f): Float {
        var alpha = floor
        while (alpha < 1f) {
            val ok = behind.all { contrast(text, over(tint, alpha, it)) >= min }
            if (ok) return alpha
            alpha += 0.02f
        }
        return 1f
    }

    /** Hue (0…360) — used to pick harmonious mesh blobs from one accent. */
    fun hue(c: Int): Float {
        val rf = r(c) / 255f; val gf = g(c) / 255f; val bf = b(c) / 255f
        val mx = max(rf, max(gf, bf)); val mn = min(rf, min(gf, bf)); val d = mx - mn
        if (d == 0f) return 0f
        val h = when (mx) { rf -> ((gf - bf) / d) % 6f; gf -> (bf - rf) / d + 2f; else -> (rf - gf) / d + 4f } * 60f
        return if (h < 0) h + 360f else h
    }

    fun distance(x: Int, y: Int): Int = abs(r(x) - r(y)) + abs(g(x) - g(y)) + abs(b(x) - b(y))
}
