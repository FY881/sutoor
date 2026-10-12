package app.sutoor.reader.ui.design

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * #137 / §5.4 — custom theme builder model. Pure Kotlin (own tiny JSON codec, no org.json) so the WCAG gate,
 * export/import and dark/light suggestion are unit-tested on the JVM.
 */
data class CustomTheme(
    val name: String = "ثيمي",
    val pageBg: Int = 0xFFF7F1E6.toInt(),
    val text: Int = 0xFF2B2622.toInt(),
    val link: Int = 0xFF1565C0.toInt(),
    val selection: Int = 0xFFFFE08A.toInt(),
    val accent: Int = 0xFFC0582F.toInt(),
    val glassTint: Int = 0xFFEADFCB.toInt(),
    val mesh1: Int = 0xFFF0C987.toInt(),
    val mesh2: Int = 0xFFC9DCC4.toInt(),
    val mesh3: Int = 0xFFE8B8A0.toInt(),
    val font: String = "naskh",
) {
    val textContrast: Double get() = ColorMath.contrast(text, pageBg)
    val linkContrast: Double get() = ColorMath.contrast(link, pageBg)
    /** Save is blocked below 4.5:1 for body text (links/accent need 3:1 as UI components). */
    val isValid: Boolean get() = textContrast >= 4.5 && linkContrast >= 3.0 && ColorMath.contrast(accent, card) >= 3.0
    val dark: Boolean get() = ColorMath.isDark(pageBg)
    val card: Int get() = if (dark) ColorMath.lighten(pageBg, 0.07f) else ColorMath.blend(pageBg, 0xFFFFFFFF.toInt(), 0.6f)

    /** Nearest passing colours for every failing field (the builder offers these as one-tap fixes). */
    fun fixed(): CustomTheme {
        val c0 = copy(text = ColorMath.nearestPassing(text, pageBg, 4.5), link = ColorMath.nearestPassing(link, pageBg, 3.0))
        return c0.copy(accent = ColorMath.nearestPassing(accent, c0.card, 3.0))
    }

    fun toSpec(): AppThemeSpec = AppThemeSpec(
        id = ID, number = 0, nameAr = name, nameEn = name, bg = pageBg, card = card, bar = glassTint, accent = accent,
        tier = Tier.PLUS, kind = ThemeKind.CUSTOM, mesh = listOf(mesh1, mesh2, mesh3),
    )

    /**
     * Suggested counterpart (dark ⇄ light). An HSL lightness flip that keeps hue and saturation, then the WCAG fix-up —
     * a light-weight stand-in for Material's HCT so we add no dependency.
     */
    fun counterpart(): CustomTheme {
        fun flip(c: Int, target: Float? = null): Int { val (h, s, l) = Hsl.of(c); return Hsl.to(h, s, target ?: (1f - l)) }
        val toDark = !dark
        return CustomTheme(
            name = name + if (toDark) " ☾" else " ☀",
            pageBg = flip(pageBg, if (toDark) 0.08f else 0.95f), text = flip(text, if (toDark) 0.86f else 0.14f),
            link = flip(link), selection = flip(selection), accent = accent, glassTint = flip(glassTint),
            mesh1 = flip(mesh1), mesh2 = flip(mesh2), mesh3 = flip(mesh3), font = font,
        ).fixed()
    }

    fun toJson(): String {
        val m = linkedMapOf(
            "v" to "1", "name" to name, "pageBg" to ColorMath.hex(pageBg), "text" to ColorMath.hex(text), "link" to ColorMath.hex(link),
            "selection" to ColorMath.hex(selection), "accent" to ColorMath.hex(accent), "glassTint" to ColorMath.hex(glassTint),
            "mesh1" to ColorMath.hex(mesh1), "mesh2" to ColorMath.hex(mesh2), "mesh3" to ColorMath.hex(mesh3), "font" to font,
        )
        return MiniJson.encode(m)
    }

    companion object {
        const val ID = "custom"
        fun fromJson(json: String): CustomTheme? {
            val m = MiniJson.decode(json) ?: return null
            val d = CustomTheme()
            fun col(k: String, def: Int) = m[k]?.let { ColorMath.parse(it) } ?: def
            if (m["pageBg"] == null || m["text"] == null) return null
            return CustomTheme(
                name = m["name"]?.take(40) ?: d.name, pageBg = col("pageBg", d.pageBg), text = col("text", d.text), link = col("link", d.link),
                selection = col("selection", d.selection), accent = col("accent", d.accent), glassTint = col("glassTint", d.glassTint),
                mesh1 = col("mesh1", d.mesh1), mesh2 = col("mesh2", d.mesh2), mesh3 = col("mesh3", d.mesh3), font = m["font"] ?: d.font,
            )
        }
    }
}

/** HSL helpers (h 0..360, s/l 0..1). */
object Hsl {
    fun of(c: Int): Triple<Float, Float, Float> {
        val r = ColorMath.r(c) / 255f; val g = ColorMath.g(c) / 255f; val b = ColorMath.b(c) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2f
        val d = mx - mn
        val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f))
        return Triple(ColorMath.hue(c), s.coerceIn(0f, 1f), l)
    }

    fun to(h: Float, s: Float, l: Float): Int {
        val cc = (1f - abs(2f * l - 1f)) * s
        val x = cc * (1f - abs((h / 60f) % 2f - 1f))
        val m = l - cc / 2f
        val (r, g, b) = when {
            h < 60 -> Triple(cc, x, 0f); h < 120 -> Triple(x, cc, 0f); h < 180 -> Triple(0f, cc, x)
            h < 240 -> Triple(0f, x, cc); h < 300 -> Triple(x, 0f, cc); else -> Triple(cc, 0f, x)
        }
        return ColorMath.argb(255, ((r + m) * 255).roundToInt(), ((g + m) * 255).roundToInt(), ((b + m) * 255).roundToInt())
    }
}

/** Flat string→string JSON object codec (enough for theme files; strings only, escapes handled). */
object MiniJson {
    fun encode(m: Map<String, String>): String = m.entries.joinToString(",", "{", "}") { (k, v) -> "\"${esc(k)}\":\"${esc(v)}\"" }

    private fun esc(s: String) = buildString { s.forEach { ch -> when (ch) { '"' -> append("\\\""); '\\' -> append("\\\\"); '\n' -> append("\\n"); else -> append(ch) } } }

    fun decode(s: String): Map<String, String>? {
        val t = s.trim()
        if (!t.startsWith("{") || !t.endsWith("}")) return null
        val out = LinkedHashMap<String, String>()
        var i = 1
        fun skipWs() { while (i < t.length && t[i].isWhitespace()) i++ }
        fun str(): String? {
            skipWs(); if (i >= t.length || t[i] != '"') return null
            i++
            val sb = StringBuilder()
            while (i < t.length && t[i] != '"') {
                if (t[i] == '\\' && i + 1 < t.length) { i++; sb.append(when (t[i]) { 'n' -> '\n'; 't' -> '\t'; else -> t[i] }) } else sb.append(t[i])
                i++
            }
            if (i >= t.length) return null
            i++
            return sb.toString()
        }
        while (true) {
            skipWs()
            if (i < t.length && t[i] == '}') return out
            val k = str() ?: return null
            skipWs(); if (i >= t.length || t[i] != ':') return null; i++
            skipWs()
            val v = if (i < t.length && t[i] == '"') str() ?: return null else {
                val st = i; while (i < t.length && t[i] != ',' && t[i] != '}') i++; t.substring(st, i).trim()
            }
            out[k] = v
            skipWs()
            if (i < t.length && t[i] == ',') { i++; continue }
            if (i < t.length && t[i] == '}') return out
            return null
        }
    }
}
