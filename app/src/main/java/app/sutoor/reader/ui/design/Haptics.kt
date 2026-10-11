package app.sutoor.reader.ui.design

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/** §3.3 / #141 — one haptic language for the whole app. */
enum class HapticEvent { PAGE_TURN, BOOKMARK, QUOTE, REJECT, CHAPTER_TICK, SUCCESS, TOGGLE }

/** What to play for an event on a given SDK (pure → unit-tested). */
sealed class HapticPlan {
    data class Constant(val constant: Int, val name: String) : HapticPlan()
    /** VibrationEffect.Composition: PRIMITIVE_CLICK + SLOW_RISE (API 30+), else a short waveform. */
    object Success : HapticPlan()
    object None : HapticPlan()
}

object SutoorHaptics {
    /** Set by the TTS player (Track D) while reading aloud in the background: no haptics then. */
    @Volatile var backgroundAudio: Boolean = false

    fun plan(event: HapticEvent, sdk: Int, enabled: Boolean, pageTurnEnabled: Boolean, background: Boolean = false): HapticPlan {
        if (!enabled || background) return HapticPlan.None
        return when (event) {
            HapticEvent.PAGE_TURN -> if (pageTurnEnabled) HapticPlan.Constant(HapticFeedbackConstants.CLOCK_TICK, "CLOCK_TICK") else HapticPlan.None
            HapticEvent.BOOKMARK, HapticEvent.QUOTE ->
                if (sdk >= 30) HapticPlan.Constant(HapticFeedbackConstants.CONFIRM, "CONFIRM") else HapticPlan.Constant(HapticFeedbackConstants.CONTEXT_CLICK, "CONTEXT_CLICK")
            HapticEvent.REJECT -> if (sdk >= 30) HapticPlan.Constant(HapticFeedbackConstants.REJECT, "REJECT") else HapticPlan.Constant(HapticFeedbackConstants.LONG_PRESS, "LONG_PRESS")
            HapticEvent.CHAPTER_TICK -> if (sdk >= 34) HapticPlan.Constant(HapticFeedbackConstants.SEGMENT_TICK, "SEGMENT_TICK") else HapticPlan.Constant(HapticFeedbackConstants.CLOCK_TICK, "CLOCK_TICK")
            HapticEvent.TOGGLE -> HapticPlan.Constant(HapticFeedbackConstants.VIRTUAL_KEY, "VIRTUAL_KEY")
            HapticEvent.SUCCESS -> HapticPlan.Success
        }
    }

    fun perform(view: View, event: HapticEvent) {
        val s = DesignPrefs.get(view.context).value
        when (val p = plan(event, Build.VERSION.SDK_INT, s.haptics, s.hapticPageTurn, backgroundAudio)) {
            is HapticPlan.Constant -> view.performHapticFeedback(p.constant)
            HapticPlan.Success -> success(view.context)
            HapticPlan.None -> {}
        }
    }

    /** Context-only variant (no view at hand). */
    fun perform(context: Context, event: HapticEvent) {
        val s = DesignPrefs.get(context).value
        when (plan(event, Build.VERSION.SDK_INT, s.haptics, s.hapticPageTurn, backgroundAudio)) {
            HapticPlan.None -> {}
            HapticPlan.Success -> success(context)
            is HapticPlan.Constant -> vibrate(context, VibrationEffect.createOneShot(12, 80))
        }
    }

    private fun vibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else context.getSystemService(Vibrator::class.java)
    }.getOrNull()

    private fun vibrate(context: Context, e: VibrationEffect) { runCatching { vibrator(context)?.takeIf { it.hasVibrator() }?.vibrate(e) } }

    private fun success(context: Context) {
        val v = vibrator(context) ?: return
        val effect = if (Build.VERSION.SDK_INT >= 30 &&
            v.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_SLOW_RISE)) {
            VibrationEffect.startComposition()
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, 0.5f, 40)
                .compose()
        } else VibrationEffect.createWaveform(longArrayOf(0, 18, 60, 30), intArrayOf(0, 160, 0, 90), -1)
        vibrate(context, effect)
    }
}
