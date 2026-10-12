package app.sutoor.reader.ui.design

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Track E settings (design 2.0). Own SharedPreferences file "sutoor_design" so it never collides with Prefs.kt. */
data class DesignSettings(
    /** §5.3 accent id, or "auto" = the theme's own accent. Legacy AppSettings.accent ("amber"/"brand") still works for teal/classic. */
    val accent: String = Accents.AUTO,
    /** §3.1 "reduce transparency": glass → solid surfaces in the same colours. */
    val reduceTransparency: Boolean = false,
    /** §3.1 rim light follows device tilt (off automatically in battery saver / reduced motion). */
    val rimTilt: Boolean = true,
    /** §3.2 / #127: "reduce motion" inside the app (the system animator scale 0 is always honoured too). */
    val reduceMotion: Boolean = false,
    /** §3.3 haptics master switch + optional page-turn tick (off by default). */
    val haptics: Boolean = true,
    val hapticPageTurn: Boolean = false,
    /** §3.4 page-turn style: slide | fade | curl | none. */
    val pageTurn: String = "slide",
    /** Page curl is experimental in 1.0 and stays behind this flag (and Android 13+). */
    val curlExperimental: Boolean = false,
    /** #149 automatic seasonal themes. */
    val seasonal: Boolean = true,
    /** #137 custom theme (JSON, see [CustomTheme]). */
    val customThemeJson: String = "",
    /** #139 launcher icon variant id (see [AppIcons]). */
    val appIcon: String = "original",
    /** #142 mesh tinted from the current book cover. */
    val coverTint: Boolean = true,
)

class DesignPrefs private constructor(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("sutoor_design", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<DesignSettings> = _state
    val value: DesignSettings get() = _state.value

    private fun load(): DesignSettings {
        val d = DesignSettings()
        return DesignSettings(
            accent = sp.getString("accent", d.accent) ?: d.accent,
            reduceTransparency = sp.getBoolean("reduce_transparency", d.reduceTransparency),
            rimTilt = sp.getBoolean("rim_tilt", d.rimTilt),
            reduceMotion = sp.getBoolean("reduce_motion", d.reduceMotion),
            haptics = sp.getBoolean("haptics", d.haptics),
            hapticPageTurn = sp.getBoolean("haptic_page", d.hapticPageTurn),
            pageTurn = sp.getString("page_turn", d.pageTurn) ?: d.pageTurn,
            curlExperimental = sp.getBoolean("curl_exp", d.curlExperimental),
            seasonal = sp.getBoolean("seasonal", d.seasonal),
            customThemeJson = sp.getString("custom_theme", d.customThemeJson) ?: d.customThemeJson,
            appIcon = sp.getString("app_icon", d.appIcon) ?: d.appIcon,
            coverTint = sp.getBoolean("cover_tint", d.coverTint),
        )
    }

    fun update(f: (DesignSettings) -> DesignSettings) {
        val s = f(_state.value)
        _state.value = s
        sp.edit().putString("accent", s.accent).putBoolean("reduce_transparency", s.reduceTransparency).putBoolean("rim_tilt", s.rimTilt)
            .putBoolean("reduce_motion", s.reduceMotion).putBoolean("haptics", s.haptics).putBoolean("haptic_page", s.hapticPageTurn)
            .putString("page_turn", s.pageTurn).putBoolean("curl_exp", s.curlExperimental).putBoolean("seasonal", s.seasonal)
            .putString("custom_theme", s.customThemeJson).putString("app_icon", s.appIcon).putBoolean("cover_tint", s.coverTint).apply()
    }

    /** Small one-shot flags ("seasonal theme suggested once", etc.). */
    fun flag(key: String): Boolean = sp.getBoolean("f_$key", false)
    fun setFlag(key: String, v: Boolean = true) { sp.edit().putBoolean("f_$key", v).apply() }
    // [integrator] flags are read inside the theme resolver; bump() makes the theme recompose after an accepted seasonal theme
    private val _flagTick = MutableStateFlow(0)
    val flagTick: StateFlow<Int> = _flagTick
    fun bump() { _flagTick.value++ }

    companion object {
        @Volatile private var instance: DesignPrefs? = null
        fun get(context: Context): DesignPrefs = instance ?: synchronized(this) { instance ?: DesignPrefs(context).also { instance = it } }
        /** Tests: forget the singleton so a fresh Robolectric app starts clean. */
        fun reset() { instance = null }
    }
}

/** Where Plus status comes from. The integrator wires Track D's plus/Entitlements: `PlusAccess.source = PlusSource { Entitlements.isPlus() }`. */
fun interface PlusSource { fun isPlus(): Boolean }

/**
 * Plus gate for design items (#135 Plus themes, #137 builder, #139 Plus icons, #147 extra ambience, curl).
 * Debug builds unlock everything so every theme can be tested ([debugUnlock] lets tests turn that off).
 * Free items never depend on this.
 */
object PlusAccess {
    @Volatile var source: PlusSource = PlusSource { false }
    @Volatile var debugUnlock: Boolean = app.sutoor.reader.BuildConfig.DEBUG
    fun isPlus(): Boolean = debugUnlock || runCatching { source.isPlus() }.getOrDefault(false)
}
