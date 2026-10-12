package app.sutoor.reader.ui.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import app.sutoor.reader.ui.glass.DarkGlass
import app.sutoor.reader.ui.glass.GlassColors
import app.sutoor.reader.ui.glass.LightGlass

/**
 * Builds the Glass 2.0 material + an M3 scheme from an [AppThemeSpec] (§3.1, §5):
 *  - **adaptive tint**: the tint opacity is the smallest one that keeps body text ≥ 4.5:1 over every mesh blob
 *    the glass can sit on (computed once per theme with [ColorMath.adaptiveTintAlpha]);
 *  - grain 2–4% (dark themes 4%, light 2.5%), generated in code;
 *  - "reduce transparency" turns glass into solid surfaces of the same colours;
 *  - flat themes (#2 classic) keep ReadEra's flat look.
 */
object ThemeFactory {
    data class Built(val glass: GlassColors, val scheme: ColorScheme, val dark: Boolean)

    private fun col(i: Int) = Color(i)

    fun meshOf(spec: AppThemeSpec): List<Int> = spec.mesh ?: run {
        val dark = spec.dark
        listOf(
            if (dark) ColorMath.lighten(spec.bar, 0.08f) else ColorMath.darken(spec.bar, 0.06f),
            ColorMath.blend(spec.bg, spec.accent, if (dark) 0.28f else 0.40f),
            ColorMath.blend(spec.card, spec.bar, 0.5f),
        )
    }

    fun textOn(bg: Int): Int = if (ColorMath.isDark(bg)) 0xFFF2F4F5.toInt() else 0xFF14181B.toInt()

    /** Accent actually used: explicit accent (unless "auto") → theme's accent; nudged until it reads on the card (≥ 3:1, UI-component contrast). */
    fun resolveAccent(spec: AppThemeSpec, accentId: String?): Int {
        val chosen = Accents.byIdOrNull(accentId)?.color ?: spec.accent
        return ColorMath.nearestPassing(chosen, spec.card, 3.0)
    }

    /** Bar fill that keeps the theme text readable (≥ 4.5:1): a dark ink bar on a light theme becomes a card-tinted bar. */
    fun readableBar(spec: AppThemeSpec): Int {
        val text = textOn(spec.bg)
        if (ColorMath.contrast(text, spec.bar) >= 4.5) return spec.bar
        for (i in 12 downTo 0 step 2) { val c = ColorMath.blend(spec.card, spec.bar, i / 100f); if (ColorMath.contrast(text, c) >= 4.5) return c }
        return spec.card
    }

    fun build(spec: AppThemeSpec, accentId: String? = Accents.AUTO, reduceTransparency: Boolean = false): Built {
        val dark = spec.dark
        val base = if (dark) DarkGlass else LightGlass
        val text = textOn(spec.bg)
        val accent = resolveAccent(spec, accentId)
        val onAccent = if (ColorMath.isDark(accent)) 0xFFFFFFFF.toInt() else 0xFF1A1300.toInt()
        val mesh = meshOf(spec)
        val behind = listOf(spec.bg) + mesh
        val tintAlpha = ColorMath.adaptiveTintAlpha(text, spec.card, behind, floor = if (dark) 0.46f else 0.42f)
        val flat = spec.kind == ThemeKind.FLAT || reduceTransparency
        val second = ColorMath.nearestPassing(if (dark) ColorMath.lighten(spec.bar, 0.45f) else spec.bar, spec.card, 3.0)
        val glass = base.copy(
            accent = col(accent), accent2 = col(second), onAccent = col(onAccent),
            text = col(text), textSecondary = col(text).copy(alpha = 0.66f), textTertiary = col(text).copy(alpha = 0.40f),
            tint = if (flat) col(spec.card) else col(spec.card).copy(alpha = tintAlpha),
            tintStrong = if (flat) col(spec.card) else col(spec.card).copy(alpha = maxOf(0.90f, tintAlpha)),
            tintThin = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.55f),
            meshBase = col(spec.bg),
            meshA = col(spec.bar), meshB = col(mesh[0]), meshC = col(mesh[1]), meshD = col(mesh[2]),
            barTint = if (flat) col(readableBar(spec)) else col(readableBar(spec)).copy(alpha = if (dark) 0.70f else 0.78f),
            noiseAlpha = if (flat) 0f else if (dark) 0.04f else 0.025f,
            flat = flat,
            separator = col(text).copy(alpha = 0.08f),
        )
        val scheme = if (dark) darkColorScheme(
            primary = col(accent), onPrimary = col(onAccent), secondary = col(second),
            background = col(spec.bg), onBackground = col(text), surface = col(spec.bg), onSurface = col(text),
            surfaceVariant = col(spec.card), onSurfaceVariant = col(text).copy(alpha = 0.75f),
            surfaceContainer = col(spec.card), surfaceContainerHigh = col(spec.card), surfaceContainerHighest = col(spec.card),
            surfaceContainerLow = col(ColorMath.blend(spec.bg, spec.card, 0.5f)),
            primaryContainer = col(spec.bar), onPrimaryContainer = col(textOn(spec.bar)),
        ) else lightColorScheme(
            primary = col(accent), onPrimary = col(onAccent), secondary = col(second),
            background = col(spec.bg), onBackground = col(text), surface = col(spec.bg), onSurface = col(text),
            surfaceVariant = col(spec.bar), onSurfaceVariant = col(text).copy(alpha = 0.72f),
            surfaceContainer = col(spec.card), surfaceContainerHigh = col(ColorMath.blend(spec.card, spec.bar, 0.35f)),
            surfaceContainerHighest = col(spec.bar), surfaceContainerLow = col(spec.card),
            primaryContainer = col(spec.bar), onPrimaryContainer = col(textOn(spec.bar)),
        )
        return Built(glass, scheme, dark)
    }
}
