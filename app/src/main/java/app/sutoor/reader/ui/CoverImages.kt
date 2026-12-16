package app.sutoor.reader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext

/**
 * Library cover bitmaps decoded at display size (v1.1). Before, every cover was decoded at full resolution
 * (often 1600×2400, ~15 MB each) into an 80-entry cache, which stalled scrolling and evicted the reader's PDF cache on
 * 3 GB tablets. Now: bounds first, then a power-of-two [BitmapFactory.Options.inSampleSize] so the bitmap is at least
 * the requested size, decoded on at most two IO threads, and kept in a small byte-budgeted LRU.
 */
object CoverImages {
    private class Entry(val image: ImageBitmap, val maxSide: Int)

    private val budget: Int = (Runtime.getRuntime().maxMemory() / 16).coerceIn(8L * 1024 * 1024, 32L * 1024 * 1024).toInt()
    private val cache = object : LruCache<String, Entry>(budget) {
        override fun sizeOf(key: String, value: Entry) = (value.image.width * value.image.height * 4).coerceAtLeast(1)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val decoder = Dispatchers.IO.limitedParallelism(2)

    /** Bucket the wanted size (px of the longer side) so neighbouring sizes share one decode. */
    fun bucket(px: Int): Int = CoverMath.bucket(px)

    /** The cached cover when it is sharp enough for [wantPx] (or any cached cover when [wantPx] is 0). */
    fun peek(path: String?, wantPx: Int): ImageBitmap? {
        if (path == null) return null
        val e = cache.get(path) ?: return null
        return if (wantPx <= 0 || e.maxSide * 4 >= wantPx * 3) e.image else null
    }

    /** Any cached version, sharp or not: shown while a sharper decode runs (never a blank flash). */
    fun any(path: String?): ImageBitmap? = path?.let { cache.get(it)?.image }

    suspend fun load(path: String, wantPx: Int): ImageBitmap? {
        peek(path, wantPx)?.let { return it }
        return withContext(decoder) {
            peek(path, wantPx) ?: decode(path, wantPx)?.let { bmp ->
                bmp.asImageBitmap().also { cache.put(path, Entry(it, maxOf(bmp.width, bmp.height))) }
            }
        }
    }

    private fun decode(path: String, wantPx: Int): Bitmap? = runCatching {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return@runCatching null
        val target = if (wantPx > 0) wantPx else 512
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply {
            inSampleSize = CoverMath.sampleSize(o.outWidth, o.outHeight, target)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        })?.let { b -> b.prepareToDraw(); b }
    }.getOrNull()

    fun clear() = cache.evictAll()
}

/** Pure size rules for [CoverImages] (JVM-tested in LibrarySmoothnessTest). */
object CoverMath {
    fun bucket(px: Int): Int = if (px <= 0) 0 else ((px + 127) / 128) * 128

    /** Power-of-two sample size that keeps the longer side ≥ [wantPx]. Pure; unit-tested. */
    fun sampleSize(w: Int, h: Int, wantPx: Int): Int {
        if (w <= 0 || h <= 0 || wantPx <= 0) return 1
        var s = 1
        val side = maxOf(w, h)
        while (side / (s * 2) >= wantPx) s *= 2
        return s
    }

}
