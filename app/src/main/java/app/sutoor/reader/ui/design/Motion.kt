package app.sutoor.reader.ui.design

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * §3.2 motion tokens. Durations: short 120 ms (presses), medium 220 ms (menus, sheets), long 360 ms (cover → reader).
 * Springs: small elements stiffness 400 / damping 0.82; sheets 220 / 0.9; nothing bounces inside the reading surface.
 * With the system animator scale at 0 or the in-app "reduce motion", every motion becomes a 90 ms fade (#127).
 */
object Motion {
    const val SHORT = 120
    const val MEDIUM = 220
    const val LONG = 360
    const val REDUCED_FADE = 90
    const val PAGE_FADE = 180
    const val CELEBRATION = 1200

    const val SMALL_STIFFNESS = 400f
    const val SMALL_DAMPING = 0.82f
    const val SHEET_STIFFNESS = 220f
    const val SHEET_DAMPING = 0.9f

    fun <T> small(): AnimationSpec<T> = spring(dampingRatio = SMALL_DAMPING, stiffness = SMALL_STIFFNESS)
    fun <T> sheet(): AnimationSpec<T> = spring(dampingRatio = SHEET_DAMPING, stiffness = SHEET_STIFFNESS)
    /** Reading surface: never springy. */
    fun <T> reading(): AnimationSpec<T> = tween(MEDIUM, easing = FastOutSlowInEasing)
    fun <T> reducedFade(): AnimationSpec<T> = tween(REDUCED_FADE)

    /** Picks the spec honouring reduce-motion (pure: unit-tested). */
    fun durationFor(token: Int, reduced: Boolean): Int = if (reduced) REDUCED_FADE else token

    /** True when the system animator scale is 0 ("Remove animations"). */
    fun systemAnimationsOff(context: Context): Boolean =
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

    fun powerSave(context: Context): Boolean =
        runCatching { (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode }.getOrDefault(false)

    fun reduced(context: Context): Boolean = systemAnimationsOff(context) || DesignPrefs.get(context).value.reduceMotion
}

/** Composable view of "reduce motion" (system or in-app). */
@Composable
fun rememberReducedMotion(): Boolean {
    val ctx = LocalContext.current
    val s by remember(ctx) { DesignPrefs.get(ctx) }.state.collectAsState()
    return remember(s.reduceMotion) { s.reduceMotion || Motion.systemAnimationsOff(ctx) }
}

/** Spec helpers that already fold in reduce-motion. */
@Composable
fun <T> motionSmall(): AnimationSpec<T> = if (rememberReducedMotion()) Motion.reducedFade() else Motion.small()

@Composable
fun <T> motionSheet(): AnimationSpec<T> = if (rememberReducedMotion()) Motion.reducedFade() else Motion.sheet()
