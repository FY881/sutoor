package app.sutoor.reader.ui.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** #144 — adaptive layout: one pane on phones, two panes (library + details) from 840dp, tabletop posture on foldables. */
enum class LayoutKind { SINGLE, TWO_PANE, TABLETOP }

object AdaptiveLayout {
    /** WindowSizeClass breakpoints (Material 3): expanded ≥ 840dp width; medium 600–839 with landscape also gets two panes. */
    fun kind(widthDp: Int, heightDp: Int, tabletop: Boolean): LayoutKind = when {
        tabletop -> LayoutKind.TABLETOP
        widthDp >= 840 -> LayoutKind.TWO_PANE
        widthDp >= 600 && widthDp > heightDp -> LayoutKind.TWO_PANE
        else -> LayoutKind.SINGLE
    }

    /** List pane width in two-pane layout (start side; mirrors in RTL through Row). */
    fun listPaneDp(widthDp: Int) = (widthDp * 0.4f).toInt().coerceIn(320, 460)
}

/**
 * Two-pane scaffold the integrator can wrap the library with: [list] at the start, [detail] beside it on wide windows.
 * On phones only [list] shows (details open as before). Tabletop: content on top half, controls on the bottom half are the caller's.
 */
@Composable
fun AdaptivePanes(list: @Composable () -> Unit, detail: (@Composable () -> Unit)?, tabletop: Boolean = false) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val kind = AdaptiveLayout.kind(maxWidth.value.toInt(), maxHeight.value.toInt(), tabletop)
        if (kind == LayoutKind.SINGLE || detail == null) { list(); return@BoxWithConstraints }
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(AdaptiveLayout.listPaneDp(maxWidth.value.toInt()).dp).fillMaxHeight()) { list() }
            Box(Modifier.weight(1f).fillMaxHeight()) { detail() }
        }
    }
}
