package app.sutoor.reader.reader.pdf

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pixel algorithms on plain ARGB IntArrays (no Android types, unit-tested):
 *  - [contentBox]: smart crop — content bounds of a rendered page (ignores thin scan noise and page edges),
 *  - [unionBoxes]: one stable crop for the whole book from several sample pages,
 *  - scan enhancement: [autoContrast], [despeckle], [deskewAngle] + [rotate], [enhance].
 */
object ScanImage {

    fun luma(argb: Int): Int {
        val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    /** Background luminance = the 90th percentile (paper), robust to dark scans and big pictures. */
    fun backgroundLuma(px: IntArray): Int {
        if (px.isEmpty()) return 255
        val hist = IntArray(256)
        for (p in px) hist[luma(p)]++
        var acc = 0; val target = (px.size * 0.90).toInt()
        for (i in 0..255) { acc += hist[i]; if (acc >= target) return i }
        return 255
    }

    /**
     * Content bounds as page fractions with a small [margin] kept around the text. Rows/columns count as content when
     * at least [minInk] of their pixels differ from the background by more than [delta]. Null for blank pages.
     */
    fun contentBox(px: IntArray, w: Int, h: Int, delta: Int = 48, minInk: Float = 0.004f, margin: Float = 0.015f, edgeIgnore: Float = 0.01f): FRect? {
        if (w <= 0 || h <= 0 || px.size < w * h) return null
        val bg = backgroundLuma(px)
        val rowInk = IntArray(h); val colInk = IntArray(w)
        for (y in 0 until h) {
            val o = y * w
            for (x in 0 until w) if (abs(luma(px[o + x]) - bg) > delta) { rowInk[y]++; colInk[x]++ }
        }
        val ex = (w * edgeIgnore).roundToInt(); val ey = (h * edgeIgnore).roundToInt()
        val rowMin = max(1, (w * minInk).roundToInt()); val colMin = max(1, (h * minInk).roundToInt())
        var top = -1; var bottom = -1; var left = -1; var right = -1
        for (y in ey until h - ey) if (rowInk[y] >= rowMin) { if (top < 0) top = y; bottom = y }
        for (x in ex until w - ex) if (colInk[x] >= colMin) { if (left < 0) left = x; right = x }
        if (top < 0 || left < 0) return null
        val r = FRect(
            (left.toFloat() / w - margin).coerceAtLeast(0f), (top.toFloat() / h - margin).coerceAtLeast(0f),
            ((right + 1).toFloat() / w + margin).coerceAtMost(1f), ((bottom + 1).toFloat() / h + margin).coerceAtMost(1f),
        )
        return if (r.width * r.height > 0.97f) FRect.FULL else r
    }

    /** One crop for the book: the union of the sample pages' boxes (so no page loses text). */
    fun unionBoxes(boxes: List<FRect?>): FRect? {
        val b = boxes.filterNotNull()
        if (b.isEmpty()) return null
        return FRect(b.minOf { it.left }, b.minOf { it.top }, b.maxOf { it.right }, b.maxOf { it.bottom })
    }

    /** Stretches each channel so the 2nd–98th luminance percentiles map to 0–255, with a gentle gamma that darkens ink. */
    fun autoContrast(px: IntArray, gamma: Float = 1.15f): IntArray {
        if (px.isEmpty()) return px
        val hist = IntArray(256)
        for (p in px) hist[luma(p)]++
        val n = px.size
        var lo = 0; var hi = 255; var acc = 0
        for (i in 0..255) { acc += hist[i]; if (acc >= n * 0.02) { lo = i; break } }
        acc = 0
        for (i in 255 downTo 0) { acc += hist[i]; if (acc >= n * 0.02) { hi = i; break } }
        if (hi - lo < 16) return px.copyOf()
        val lut = IntArray(256) { v ->
            val t = ((v - lo).toFloat() / (hi - lo)).coerceIn(0f, 1f)
            (Math.pow(t.toDouble(), gamma.toDouble()) * 255).roundToInt().coerceIn(0, 255)
        }
        return IntArray(n) { i ->
            val p = px[i]; val a = p ushr 24
            (a shl 24) or (lut[(p shr 16) and 0xFF] shl 16) or (lut[(p shr 8) and 0xFF] shl 8) or lut[p and 0xFF]
        }
    }

    /** Removes isolated dark specks: a dark pixel with ≤ [maxDarkNeighbours] dark neighbours becomes paper. */
    fun despeckle(px: IntArray, w: Int, h: Int, maxDarkNeighbours: Int = 1, darkBelow: Int = 128): IntArray {
        val out = px.copyOf()
        val bg = backgroundLuma(px)
        val paper = (0xFF shl 24) or (bg shl 16) or (bg shl 8) or bg
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            if (luma(px[i]) >= darkBelow) continue
            var dark = 0
            for (dy in -1..1) for (dx in -1..1) if ((dx != 0 || dy != 0) && luma(px[i + dy * w + dx]) < darkBelow) dark++
            if (dark <= maxDarkNeighbours) out[i] = paper
        }
        return out
    }

    /**
     * Skew of the text lines in degrees: lines follow y = y0 + x·tan(angle) (image coordinates, y down).
     * Projection-profile search: the right angle gives the sharpest row histogram.
     */
    fun deskewAngle(px: IntArray, w: Int, h: Int, maxDeg: Float = 5f, step: Float = 0.25f): Float {
        val bg = backgroundLuma(px)
        val ink = ArrayList<Long>()
        val stride = max(1, w * h / 60000)
        var k = 0
        for (y in 0 until h) for (x in 0 until w) {
            if (k++ % stride != 0) continue
            if (bg - luma(px[y * w + x]) > 64) ink += (y.toLong() shl 32) or x.toLong()
        }
        if (ink.size < 50) return 0f
        var best = 0f; var bestScore = -1.0
        val steps = ((2 * maxDeg) / step).roundToInt()
        for (si in 0..steps) {
            val a = -maxDeg + si * step
            val t = Math.tan(Math.toRadians(a.toDouble()))
            val bins = IntArray(h + 2 * w + 2)
            for (p in ink) {
                val x = (p and 0xFFFFFFFFL).toInt(); val y = (p ushr 32).toInt()
                val yy = (y - x * t).roundToInt() + w
                if (yy in bins.indices) bins[yy]++
            }
            var s = 0.0; for (b in bins) s += b.toDouble() * b
            if (s > bestScore * (1 + 1e-9)) { bestScore = s; best = a }
        }
        return best
    }

    /**
     * Rotates the image content by [deg] (positive = the content turns clockwise on screen, y down), nearest neighbour,
     * uncovered pixels become paper. To straighten text with [deskewAngle] = a, call rotate(-a).
     */
    fun rotate(px: IntArray, w: Int, h: Int, deg: Float): IntArray {
        if (abs(deg) < 0.05f) return px.copyOf()
        val bg = backgroundLuma(px); val fill = (0xFF shl 24) or (bg shl 16) or (bg shl 8) or bg
        // destination (x,y) samples source at R(-deg)·(x,y)
        val rad = Math.toRadians(-deg.toDouble()); val c = Math.cos(rad); val s = Math.sin(rad)
        val cx = w / 2.0; val cy = h / 2.0
        return IntArray(w * h) { i ->
            val x = i % w - cx; val y = i / w - cy
            val sx = (x * c - y * s + cx).roundToInt(); val sy = (x * s + y * c + cy).roundToInt()
            if (sx in 0 until w && sy in 0 until h) px[sy * w + sx] else fill
        }
    }

    /** Full enhancement pipeline used before display / OCR of scans. */
    fun enhance(px: IntArray, w: Int, h: Int, deskew: Boolean = true): IntArray {
        var p = autoContrast(px)
        p = despeckle(p, w, h)
        if (deskew) { val a = deskewAngle(p, w, h); if (abs(a) >= 0.25f) p = rotate(p, w, h, -a) }
        return p
    }
}
