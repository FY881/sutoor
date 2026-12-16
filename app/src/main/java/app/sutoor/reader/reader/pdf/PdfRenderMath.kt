package app.sutoor.reader.reader.pdf

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure sizing/caching rules of the PDF page surface (perf-reading-2026-12), unit-tested on the JVM.
 *
 * Root cause of the blurry/flickering PDF pages: the base bitmap width followed the live zoom value, so a pinch asked
 * PDFium for a new full-page bitmap on almost every frame (dozens queued on one render thread, each evicting the
 * last from the cache), while the view kept drawing whatever resolution happened to be cached first, often a smaller
 * one stretched up. Now the base resolution moves in fixed steps, only after the gesture settles, the fallback is the
 * sharpest bitmap available, and deep zoom gets a screen-resolution "detail" render of the visible region.
 */
object PdfRenderMath {
    /** Base bitmaps are rendered at most this many times the fit size; deeper zoom uses the detail render. */
    const val MAX_BASE_SCALE = 1.5f
    const val STEP = 0.25f
    const val MIN_W = 64
    const val MAX_W = 2600
    /** Hard pixel cap for one render (≈ 48 MB ARGB_8888); PDFium + a 3 GB tablet do not survive more. */
    const val MAX_PIXELS = 12_000_000L

    /** Quantised render scale for a zoom level: 1.0 at fit, then upward steps of [STEP] (never below the shown size). */
    fun scaleBucket(zoom: Float, maxScale: Float = MAX_BASE_SCALE): Float {
        if (zoom <= 1f) return 1f
        val stepped = 1f + ceil(((zoom - 1f) / STEP) - 1e-4f) * STEP
        return min(stepped, maxScale)
    }

    /** Pixel width of the base bitmap for a page that is [unzoomedW] screen px wide at zoom 1. */
    fun baseWidth(unzoomedW: Float, zoom: Float, maxScale: Float = MAX_BASE_SCALE, maxW: Int = MAX_W): Int =
        (unzoomedW * scaleBucket(zoom, maxScale)).roundToInt().coerceIn(MIN_W, maxW)

    /** Height for a render of width [w] of a region with aspect (w/h) [aspect]. */
    fun heightFor(w: Int, aspect: Float): Int = (w / max(aspect, 0.01f)).roundToInt().coerceAtLeast(1)

    /** True when the base bitmap would be visibly upscaled, so the visible region needs its own crisp render. */
    fun needsDetail(zoom: Float, maxScale: Float = MAX_BASE_SCALE): Boolean = zoom > maxScale * 1.02f

    /**
     * v1.1 (Omar recording 2026-12-14): width of the quick preview rendered before a page's full-resolution bitmap, so a
     * freshly opened book or a page that slides in shows its content at once (refined a moment later) instead of grey.
     * About 1/9 of the pixels, so it renders in a fraction of the time.
     */
    fun previewWidth(w: Int): Int = (w / 3).coerceIn(MIN_W, maxOf(MIN_W, w))

    /** How many spreads/rows either side of the visible ones are prepared: paged (horizontal) mode looks two ahead. */
    fun prefetchSpan(vertical: Boolean): Int = if (vertical) 1 else 2

    fun bitmapBytes(w: Int, h: Int): Long = w.toLong() * h.toLong() * 4L

    fun fits(w: Int, h: Int): Boolean = w > 0 && h > 0 && w.toLong() * h.toLong() <= MAX_PIXELS

    /**
     * Bitmap cache budget: 1/8 of the heap, raised to hold ~4 screens' worth of pages when the heap allows (up to 1/4),
     * never more than 160 MB.
     */
    fun cacheBytes(maxMemory: Long, screenBytes: Long): Int {
        val eighth = maxMemory / 8
        val want = max(eighth, screenBytes * 4)
        val capped = min(min(want, maxMemory / 4), 160L shl 20)
        return max(capped, 4L shl 20).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Which cached width to draw while the wanted one renders: the smallest one at least as wide (a crisp downscale),
     * else the widest smaller one. Null when nothing is cached.
     */
    fun bestFallback(available: Collection<Int>, target: Int): Int? {
        if (available.isEmpty()) return null
        if (target in available) return target
        return available.filter { it >= target }.minOrNull() ?: available.maxOrNull()
    }
}
