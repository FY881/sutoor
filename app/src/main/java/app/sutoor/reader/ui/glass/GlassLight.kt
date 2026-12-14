package app.sutoor.reader.ui.glass

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI

/**
 * §3.1 — the glass rim light follows device tilt slowly (Rotation Vector, ±15° max). Off in battery saver and when
 * motion is reduced. [tilt] is −1…1 (left…right) and is read inside draw lambdas, so only the rims redraw.
 */
object GlassLight {
    const val MAX_DEGREES = 15f
    private val _tilt = mutableFloatStateOf(0f)
    val tilt: Float get() = _tilt.floatValue

    /** Low-pass + clamp (pure → unit-tested). Returns the new smoothed tilt for a roll angle in degrees. */
    fun smooth(previous: Float, rollDegrees: Float, factor: Float = 0.08f): Float {
        val target = (rollDegrees / MAX_DEGREES).coerceIn(-1f, 1f)
        return previous + (target - previous) * factor
    }

    private var users = 0
    private var listener: SensorEventListener? = null

    internal fun start(context: Context) {
        users++
        if (listener != null) return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val rot = FloatArray(9); val ori = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                SensorManager.getOrientation(rot, ori)
                val roll = (ori[2] * 180f / PI.toFloat())
                val n = smooth(_tilt.floatValue, roll)
                if (kotlin.math.abs(n - _tilt.floatValue) > 0.004f) _tilt.floatValue = n
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        listener = l
        sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    internal fun stop(context: Context) {
        users = (users - 1).coerceAtLeast(0)
        if (users > 0) return
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        listener?.let { sm?.unregisterListener(it) }
        listener = null
        _tilt.floatValue = 0f
    }
}

/** Starts tilt tracking while in composition (when [enabled]). */
@Composable
fun GlassTiltEffect(enabled: Boolean) {
    val ctx = LocalContext.current.applicationContext
    // perf-reading-2026-12: every sensor tick redraws every rim (and any live blur under it) — capable devices only.
    val on = enabled && GlassEffects.of(ctx).tilt
    DisposableEffect(on) {
        if (on) GlassLight.start(ctx)
        onDispose { if (on) GlassLight.stop(ctx) }
    }
}
