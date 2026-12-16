package app.sutoor.reader.reader

import androidx.core.view.WindowInsetsCompat

/** v1.1 reading-chrome rules (Omar recording 2026-12-14). [hideOnTurn] is pure and JVM-tested. */
object ReaderChrome {
    /** A locator change this soon after a deliberate jump is the jump itself (keep the bars), not a page turn. */
    const val JUMP_GRACE_MS = 1_500L

    fun hideOnTurn(now: Long, lastJumpAt: Long): Boolean = now - lastJumpAt > JUMP_GRACE_MS

    /** Insets fixed-layout pages stay clear of: bars + cutout normally, the cutout alone in fullscreen. */
    fun contentInsetTypes(fullscreen: Boolean): Int =
        if (fullscreen) WindowInsetsCompat.Type.displayCutout() else WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
}
