package app.sutoor.reader.reader.pdf

/**
 * Pure page-layout logic of Sutoor's own PDF engine (no Android types, unit-tested):
 *  - smart crop: one content box (fractions of the page) applied to every page of the book,
 *  - smart split: a scanned double page becomes two virtual pages, ordered RTL or LTR,
 *  - spreads: two virtual pages side by side in landscape, the first page alone (cover) and,
 *    for right-to-left books, the earlier page on the RIGHT.
 */

/** A rectangle in page fractions (0..1, origin top-left). */
data class FRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    fun isValid() = right > left && bottom > top
    /** Maps a rectangle given in fractions of THIS rect into fractions of the parent page. */
    fun inner(r: FRect) = FRect(left + r.left * width, top + r.top * height, left + r.right * width, top + r.bottom * height)
    /** Maps a rectangle given in page fractions into fractions of THIS rect (inverse of [inner]). */
    fun relative(r: FRect) = FRect((r.left - left) / width, (r.top - top) / height, (r.right - left) / width, (r.bottom - top) / height)
    fun contains(x: Float, y: Float) = x in left..right && y in top..bottom
    companion object { val FULL = FRect(0f, 0f, 1f, 1f) }
}

/** One displayed page: a region [src] (page fractions) of physical page [page] (0-based). */
data class VirtualPage(val page: Int, val src: FRect, val half: Int = 0) // half: 0 whole, 1 first half shown, 2 second half

object PdfLayout {

    /**
     * Builds the list of virtual pages.
     * @param pageCount physical pages
     * @param crop the content box (page fractions) or null
     * @param split split double pages
     * @param isDouble predicate telling whether a physical page is a scanned double page (wide: aspect > 1.15 by default)
     * @param rtl right-to-left book: the RIGHT half is read first
     */
    fun virtualPages(pageCount: Int, crop: FRect?, split: Boolean, rtl: Boolean, isDouble: (Int) -> Boolean): List<VirtualPage> {
        val out = ArrayList<VirtualPage>(pageCount * (if (split) 2 else 1))
        val box = crop?.takeIf { it.isValid() } ?: FRect.FULL
        for (p in 0 until pageCount) {
            if (split && isDouble(p)) {
                val midX = box.left + box.width / 2f
                val leftHalf = FRect(box.left, box.top, midX, box.bottom)
                val rightHalf = FRect(midX, box.top, box.right, box.bottom)
                if (rtl) { out += VirtualPage(p, rightHalf, 1); out += VirtualPage(p, leftHalf, 2) }
                else { out += VirtualPage(p, leftHalf, 1); out += VirtualPage(p, rightHalf, 2) }
            } else out += VirtualPage(p, box, 0)
        }
        return out
    }

    /** Double page heuristic: a landscape page in a book of mostly portrait pages. */
    fun looksDouble(widthPt: Float, heightPt: Float, threshold: Float = 1.15f) = heightPt > 0 && widthPt / heightPt > threshold

    /**
     * Groups virtual page indices into spreads (screen rows). Index 0 (cover) is alone when [coverAlone].
     * Each spread is listed in VISUAL order left→right: for RTL the later page is on the left.
     */
    fun spreads(count: Int, twoUp: Boolean, rtl: Boolean, coverAlone: Boolean = true): List<List<Int>> {
        if (!twoUp) return (0 until count).map { listOf(it) }
        val out = ArrayList<List<Int>>()
        var i = 0
        if (coverAlone && count > 0) { out += listOf(0); i = 1 }
        while (i < count) {
            val pair = if (i + 1 < count) listOf(i, i + 1) else listOf(i)
            out += if (rtl) pair.reversed() else pair
            i += 2
        }
        return out
    }

    /** Spread index that contains virtual page [vIndex]. */
    fun spreadOf(spreads: List<List<Int>>, vIndex: Int): Int = spreads.indexOfFirst { vIndex in it }.coerceAtLeast(0)

    /** First virtual page (reading order) whose physical page is [page]. */
    fun virtualIndexOf(pages: List<VirtualPage>, page: Int): Int = pages.indexOfFirst { it.page == page }.coerceAtLeast(0)

    /** Two pages in landscape: only when the setting is on and the viewport is wider than tall. */
    fun useTwoUp(setting: Boolean, viewW: Int, viewH: Int) = setting && viewW > viewH

    /**
     * Zoom clamp. With [locked] the zoom is pinned to the remembered value; otherwise between [min] and [max].
     */
    fun clampZoom(z: Float, locked: Boolean, lockedValue: Float, min: Float = 1f, max: Float = 5f) =
        if (locked) lockedValue.coerceIn(min, max) else z.coerceIn(min, max)
}
