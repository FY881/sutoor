package app.sutoor.reader.ui

/**
 * v1.1 library sizing (Omar rc3 tablet recording 2026-12-14). Pure; JVM-tested in LibrarySmoothnessTest.
 * 8 dp grid: every value is a multiple of 8 (or 4 for hairline gaps).
 */
object LibraryLayout {
    const val GUTTER_DP = 12

    /** Minimum cover width in the GRID view: compact on tablets (more columns), unchanged on phones. */
    fun gridCoverMinDp(screenWidthDp: Int): Int = when {
        screenWidthDp >= 840 -> 96
        screenWidthDp >= 600 -> 96
        else -> 104
    }

    /** Columns for the FULL/BRIEF/THUMBNAILS list views: one on phones, 2–3 on tablets so cards are not stretched. */
    fun listColumns(screenWidthDp: Int, full: Boolean): Int {
        val min = if (full) 360 else 320
        if (screenWidthDp < 600) return 1
        // a permanent 264 dp side list takes part of the width on two-pane tablets
        val content = screenWidthDp - 264
        return (content / min).coerceIn(1, 3)
    }
}
