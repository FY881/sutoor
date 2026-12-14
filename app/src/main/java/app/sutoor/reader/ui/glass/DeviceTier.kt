package app.sutoor.reader.ui.glass

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How much GPU/RAM headroom this device has for decorative effects (perf-reading-2026-12).
 *
 * Live backdrop blur (Haze → RenderEffect), Liquid-Glass refraction (RuntimeShader), an animated mesh and the tilt rim
 * light all re-render large layers every frame. On a Galaxy Tab A7-class tablet (Android 12, ~3 GB, Mali-G52) that
 * costs frames and made the UI shimmer, so they are opt-in by capability, and the reading screen never blurs at all.
 */
enum class DeviceTier { LOW, MID, HIGH }

/** What the device reports; plain values so [DeviceTiers.decide] is pure and JVM-testable. */
data class DeviceSpec(
    val sdk: Int,
    val lowRam: Boolean,
    val memoryClassMb: Int,
    val totalMemBytes: Long,
    val mediaPerformanceClass: Int,
)

/** User setting «تأثيرات زجاجية»: auto (by device), on (force where the OS can), off (solid translucent). */
enum class GlassEffectsMode { AUTO, ON, OFF;
    companion object { fun parse(s: String?) = entries.firstOrNull { it.name.equals(s, ignoreCase = true) } ?: AUTO }
}

/** The resolved switches every glass surface reads. */
data class GlassEffectsConfig(
    val tier: DeviceTier,
    /** Real backdrop blur (Haze, needs Android 12+). */
    val liveBlur: Boolean,
    /** Liquid-Glass refraction shader (needs Android 13+ and live blur). */
    val refraction: Boolean,
    /** Slowly drifting ambient mesh (26 s loop). Static by default everywhere. */
    val animatedMesh: Boolean,
    /** Rim light that follows device tilt (rotation-vector sensor, redraws rims). */
    val tilt: Boolean,
    /** Film grain over glass fills. */
    val grain: Boolean,
    /** Paper-curl page turn (full-screen snapshot per flip). */
    val curl: Boolean,
)

object DeviceTiers {
    const val GB = 1024L * 1024L * 1024L

    fun decide(s: DeviceSpec): DeviceTier = when {
        s.lowRam || s.totalMemBytes in 1 until (3L * GB + GB / 2) || (s.memoryClassMb in 1 until 128) -> DeviceTier.LOW
        s.totalMemBytes >= 6L * GB || s.mediaPerformanceClass >= 31 -> DeviceTier.HIGH
        else -> DeviceTier.MID
    }

    fun effects(s: DeviceSpec, mode: GlassEffectsMode): GlassEffectsConfig {
        val tier = decide(s)
        val blurOs = s.sdk >= 31
        val live = when (mode) {
            GlassEffectsMode.OFF -> false
            GlassEffectsMode.ON -> blurOs
            GlassEffectsMode.AUTO -> blurOs && tier == DeviceTier.HIGH
        }
        return GlassEffectsConfig(
            tier = tier,
            liveBlur = live,
            refraction = live && s.sdk >= 33,
            animatedMesh = mode == GlassEffectsMode.ON && tier != DeviceTier.LOW,
            tilt = mode != GlassEffectsMode.OFF && (tier == DeviceTier.HIGH || mode == GlassEffectsMode.ON),
            grain = mode != GlassEffectsMode.OFF && tier != DeviceTier.LOW,
            curl = tier != DeviceTier.LOW,
        )
    }

    /** Reads the running device (cheap; cached by [GlassEffects]). */
    fun probe(context: Context): DeviceSpec {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mi = ActivityManager.MemoryInfo()
        runCatching { am?.getMemoryInfo(mi) }
        val mpc = if (Build.VERSION.SDK_INT >= 31) Build.VERSION.MEDIA_PERFORMANCE_CLASS else 0
        return DeviceSpec(
            sdk = Build.VERSION.SDK_INT,
            lowRam = am?.isLowRamDevice == true,
            memoryClassMb = am?.memoryClass ?: 0,
            totalMemBytes = mi.totalMem,
            mediaPerformanceClass = mpc,
        )
    }
}

/**
 * App-wide glass effect switches = device tier × the user's «تأثيرات زجاجية» setting. Backed by Compose state so
 * changing the setting recomposes every glass surface. [init] is called by [GlassTheme]; before that the safest
 * config (no blur, no motion) is used.
 */
object GlassEffects {
    private const val PREFS = "sutoor_glass"
    private const val KEY = "effects"
    /** Used until [init] ran: no blur, no motion. Declared first: object properties initialise in order. */
    val SAFE = GlassEffectsConfig(DeviceTier.LOW, liveBlur = false, refraction = false, animatedMesh = false, tilt = false, grain = false, curl = false)
    private var spec: DeviceSpec? = null
    private var prefs: android.content.SharedPreferences? = null

    var mode by mutableStateOf(GlassEffectsMode.AUTO); private set
    var config by mutableStateOf(SAFE); private set

    fun init(context: Context) {
        if (spec != null) return
        val app = context.applicationContext
        val s = DeviceTiers.probe(app)
        spec = s
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        mode = GlassEffectsMode.parse(prefs?.getString(KEY, null))
        config = DeviceTiers.effects(s, mode)
    }

    fun setMode(context: Context, m: GlassEffectsMode) {
        init(context)
        mode = m
        prefs?.edit()?.putString(KEY, m.name.lowercase())?.apply()
        spec?.let { config = DeviceTiers.effects(it, m) }
    }

    /** For non-Compose callers (e.g. the page-curl overlay). */
    fun of(context: Context): GlassEffectsConfig { init(context); return config }

}
