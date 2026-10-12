package app.sutoor.reader.ui.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import app.sutoor.reader.ui.glass.GlassColors
import java.time.LocalDate

/**
 * Glue between Track E's theme registry and the existing `SutoorTheme` (one small hook in ui/Theme.kt).
 *  - legacy ids (teal/classic/light/dark/system) keep their v0.3 rendering, plus the §5.3 accent and "reduce transparency";
 *  - every other id (the rest of the 24, seasonal, one-day, custom) is built by [ThemeFactory];
 *  - an accepted seasonal theme or today's one-day theme temporarily replaces the user's theme (#149, §7 #17).
 */
object DesignResolver {
    val legacy = setOf("teal", "classic", "light", "dark", "system")

    /** Seasonal/one-day overlay for [today], honouring the user's switch and the suggest-once acceptance. */
    fun seasonalOverlay(today: LocalDate, s: DesignSettings, accepted: (String) -> Boolean): String? {
        if (!s.seasonal) return null
        val id = SeasonalCalendar.seasonalThemeId(today) ?: return null
        if (id.startsWith("day_")) return id // one-day themes apply for that day only
        val key = SeasonalCalendar.seasonKey(today) ?: return null
        return if (accepted(key)) id else null
    }

    /** Final spec for an app theme id; null = keep the legacy rendering path. [modeTheme] (kids, Ramadan, night…) wins over everything. */
    fun resolve(appTheme: String, s: DesignSettings, today: LocalDate, accepted: (String) -> Boolean, forceDark: Boolean?, modeTheme: String? = null): AppThemeSpec? {
        modeTheme?.let { AppThemes.byIdOrNull(it) }?.let { return if (it.kind == ThemeKind.KIDS) it else darknessAware(it, forceDark) }
        seasonalOverlay(today, s, accepted)?.let { return darknessAware(AppThemes.byId(it), forceDark) }
        if (appTheme == CustomTheme.ID) {
            val ct = CustomTheme.fromJson(s.customThemeJson) ?: return null
            if (!PlusAccess.isPlus()) return null
            return darknessAware(ct.toSpec(), forceDark)
        }
        if (appTheme in legacy) return null
        val spec = AppThemes.byIdOrNull(appTheme) ?: return null
        if (spec.isPlus && !PlusAccess.isPlus()) return null
        return darknessAware(spec, forceDark)
    }

    /** The reader forces dark/light chrome to match the page colour mode; keep the theme's accent on the matching ink theme. */
    private fun darknessAware(spec: AppThemeSpec, forceDark: Boolean?): AppThemeSpec {
        if (forceDark == null || forceDark == spec.dark) return spec
        val base = AppThemes.byId(if (forceDark) "dark" else "light")
        return base.copy(id = spec.id, accent = spec.accent)
    }
}

/** A theme forced by an active mode (kids → "kids", Ramadan mode → "season_ramadan", night → "amoled"). Set by modes/ModeController. */
object DesignModeBridge {
    val themeOverride = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

fun applyDesign(g: GlassColors, o: DesignOverride): GlassColors = g.withDesign(o)

class DesignOverride(val built: ThemeFactory.Built?, val accent: Color?, val solid: Boolean)

fun GlassColors.solidified(): GlassColors = copy(
    tint = tintStrong.copy(alpha = 1f), tintStrong = tintStrong.copy(alpha = 1f), flat = true, noiseAlpha = 0f,
    barTint = bar.copy(alpha = 1f),
)

/** Applies the legacy-path tweaks (accent, reduce transparency) to v0.3 glass colours. */
fun GlassColors.withDesign(o: DesignOverride): GlassColors {
    var g = this
    if (o.accent != null) g = g.copy(accent = o.accent, onAccent = if (ColorMath.isDark(o.accent.toArgbInt())) Color.White else Color(0xFF1A1300))
    if (o.solid) g = g.solidified()
    return g
}

internal fun Color.toArgbInt(): Int {
    fun ch(v: Float) = (v * 255f + 0.5f).toInt().coerceIn(0, 255)
    return (ch(alpha) shl 24) or (ch(red) shl 16) or (ch(green) shl 8) or ch(blue)
}

/** App-wide design side effects: rim-light tilt tracking (off with reduce motion / battery saver / the switch). */
@Composable
fun DesignEffects() {
    val ctx = LocalContext.current
    val s by remember(ctx) { DesignPrefs.get(ctx) }.state.collectAsState()
    val reduced = rememberReducedMotion()
    val enabled = s.rimTilt && !reduced && !s.reduceTransparency && !Motion.powerSave(ctx)
    app.sutoor.reader.ui.glass.GlassTiltEffect(enabled)
}

@Composable
fun rememberDesignOverride(appTheme: String, forceDark: Boolean?): DesignOverride {
    val ctx = LocalContext.current
    val prefs = remember(ctx) { DesignPrefs.get(ctx) }
    val s by prefs.state.collectAsState()
    val today = remember { LocalDate.now() }
    val modeTheme by DesignModeBridge.themeOverride.collectAsState()
    val flagTick by prefs.flagTick.collectAsState() // [integrator]
    return remember(appTheme, forceDark, s, today, modeTheme, flagTick) {
        val spec = DesignResolver.resolve(appTheme, s, today, { prefs.flag("season_ok_$it") }, forceDark, modeTheme)
        if (spec != null) DesignOverride(ThemeFactory.build(spec, s.accent, s.reduceTransparency), null, false)
        else DesignOverride(null, if (appTheme == "teal" || appTheme == "classic" || appTheme in DesignResolver.legacy) Accents.byIdOrNull(s.accent)?.let { Color(it.color) } else null, s.reduceTransparency)
    }
}
