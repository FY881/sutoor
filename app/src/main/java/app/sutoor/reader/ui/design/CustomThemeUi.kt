package app.sutoor.reader.ui.design

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.R
import app.sutoor.reader.app
import app.sutoor.reader.ui.glass.*

/** #137 / §5.4 — custom theme builder (Plus): 8 colours + 3 mesh, live WCAG gate, auto-fix, dark/light counterpart, JSON export/import. */
@Composable
fun CustomThemePage() {
    val ctx = LocalContext.current
    val design = remember { DesignPrefs.get(ctx) }
    val saved = remember { CustomTheme.fromJson(design.value.customThemeJson) ?: CustomTheme() }
    var t by remember { mutableStateOf(saved) }
    var field by remember { mutableStateOf("pageBg") }
    var msg by remember { mutableStateOf<Int?>(null) }
    val plus = PlusAccess.isPlus()

    CustomPreview(t)
    Spacer(Modifier.height(10.dp))
    ContrastBadge(t)
    DesignGroup {
        val fields = listOf(
            "pageBg" to R.string.e_custom_page_bg, "text" to R.string.e_custom_text, "link" to R.string.e_custom_link,
            "selection" to R.string.e_custom_selection, "accent" to R.string.e_custom_accent, "glassTint" to R.string.e_custom_glass,
            "mesh1" to R.string.e_custom_mesh, "mesh2" to R.string.e_custom_mesh, "mesh3" to R.string.e_custom_mesh,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fields.forEachIndexed { i, (k, label) ->
                val col = Color(t.get(k))
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp).clickable { field = k }) {
                    Box(Modifier.size(40.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(col)
                        .border(if (field == k) 3.dp else 0.8.dp, if (field == k) Glass.colors.accent else Color.White.copy(alpha = 0.3f), CircleShape))
                    Text(stringResource(label) + if (k.startsWith("mesh")) " ${k.last()}" else "", style = Glass.type.caption, color = Glass.colors.textSecondary, maxLines = 2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // palette: 40 curated swatches + lightness steps of the current colour
        val palette = remember { Palette.colors }
        palette.chunked(10).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { c -> Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c)).border(0.6.dp, Color.Black.copy(alpha = 0.12f), CircleShape).clickable { t = t.set(field, c) }) }
            }
        }
        Spacer(Modifier.height(6.dp))
        GlassSectionTitle(stringResource(R.string.e_custom_lightness))
        val (h, sat, l) = Hsl.of(t.get(field))
        GlassSlider(l, { t = t.set(field, Hsl.to(h, sat, it.coerceIn(0.02f, 0.98f))) })
        GlassSectionTitle(stringResource(R.string.e_custom_saturation))
        GlassSlider(sat, { t = t.set(field, Hsl.to(h, it, l)) })
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassButton(onClick = { t = t.fixed() }, modifier = Modifier.weight(1f), enabled = !t.isValid) { Text(stringResource(R.string.e_custom_fix), style = Glass.type.subhead) }
        GlassButton(onClick = { t = t.counterpart() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.e_custom_counterpart), style = Glass.type.subhead, maxLines = 1) }
    }
    GlassButton(onClick = {
        if (!plus) { msg = R.string.e_plus_locked; return@GlassButton }
        if (!t.isValid) { msg = R.string.e_custom_fail; return@GlassButton }
        design.update { it.copy(customThemeJson = t.toJson()) }
        ctx.app.prefs.setApp(ctx.app.prefs.app.value.copy(appTheme = CustomTheme.ID))
        msg = R.string.e_custom_saved
    }, modifier = Modifier.fillMaxWidth(), prominent = true, enabled = t.isValid) {
        Text(stringResource(R.string.e_custom_save), style = Glass.type.headline); Spacer(Modifier.width(8.dp)); PlusBadge()
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassButton(onClick = { shareTheme(ctx, t) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.e_custom_export), style = Glass.type.subhead) }
        GlassButton(onClick = {
            val clip = (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            val imported = CustomTheme.fromJson(clip)
            if (imported != null) { t = imported; msg = R.string.e_custom_imported } else msg = R.string.e_custom_import_bad
        }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.e_custom_import), style = Glass.type.subhead) }
    }
    msg?.let { Text(stringResource(it), style = Glass.type.footnote, color = Glass.colors.accent, modifier = Modifier.padding(4.dp)) }
}

private fun shareTheme(ctx: Context, t: CustomTheme) {
    val json = t.toJson()
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("sutoor-theme", json))
    runCatching {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_TEXT, json), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Live preview: an Arabic page and a Latin page side by side, on the theme's own mesh and glass. */
@Composable
fun CustomPreview(t: CustomTheme) {
    val spec = t.toSpec()
    val g = remember(t) { ThemeFactory.build(spec).glass }
    Box(Modifier.fillMaxWidth().height(210.dp).shadow(12.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp))) {
        Canvas(Modifier.fillMaxSize()) { drawMesh(g, 0.4f) }
        Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PreviewPage(t, stringResource(R.string.e_custom_sample_ar), rtl = true, Modifier.weight(1f))
            PreviewPage(t, stringResource(R.string.e_custom_sample_en), rtl = false, Modifier.weight(1f))
        }
    }
}

@Composable
private fun PreviewPage(t: CustomTheme, text: String, rtl: Boolean, modifier: Modifier) {
    val dir = if (rtl) TextDirection.Rtl else TextDirection.Ltr
    Column(modifier.fillMaxHeight().shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).background(Color(t.pageBg)).padding(10.dp)) {
        Text(text, style = Glass.type.subhead.copy(textDirection = dir, lineHeight = 21.sp), color = Color(t.text))
        Spacer(Modifier.height(6.dp))
        Text(if (rtl) "رابط في الكتاب" else "A link in the book", style = Glass.type.footnote.copy(textDirection = dir), color = Color(t.link), fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(if (rtl) "جملة مظلّلة" else "Highlighted line", Modifier.clip(RoundedCornerShape(4.dp)).background(Color(t.selection)).padding(horizontal = 4.dp),
            style = Glass.type.footnote.copy(textDirection = dir), color = Color(t.text))
        Spacer(Modifier.weight(1f))
        Box(Modifier.width(40.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(t.accent)))
    }
}

@Composable
private fun ContrastBadge(t: CustomTheme) {
    val ok = t.isValid
    val c = Glass.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background((if (ok) Color(0xFF2E7D32) else Color(0xFFC62828)).copy(alpha = 0.18f)).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✓" else "!", style = Glass.type.headline, color = if (ok) Color(0xFF43A047) else Color(0xFFE53935))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.e_custom_contrast, "%.1f".format(java.util.Locale.ROOT, t.textContrast)), style = Glass.type.headline, color = c.text)
            Text(stringResource(if (ok) R.string.e_custom_ok else R.string.e_custom_fail), style = Glass.type.footnote, color = c.textSecondary)
        }
    }
}

private fun CustomTheme.get(k: String): Int = when (k) {
    "pageBg" -> pageBg; "text" -> text; "link" -> link; "selection" -> selection; "accent" -> accent; "glassTint" -> glassTint
    "mesh1" -> mesh1; "mesh2" -> mesh2; else -> mesh3
}

private fun CustomTheme.set(k: String, v: Int): CustomTheme = when (k) {
    "pageBg" -> copy(pageBg = v); "text" -> copy(text = v); "link" -> copy(link = v); "selection" -> copy(selection = v); "accent" -> copy(accent = v)
    "glassTint" -> copy(glassTint = v); "mesh1" -> copy(mesh1 = v); "mesh2" -> copy(mesh2 = v); else -> copy(mesh3 = v)
}

/** Curated swatches (theme backgrounds, inks, accents). */
object Palette {
    val colors: List<Int> = listOf(
        0xFFFFFFFF, 0xFFFAF6EE, 0xFFF7DFC6, 0xFFEFE3C8, 0xFFE6F2EA, 0xFFE3EEF6, 0xFFF3F0FA, 0xFFFBEFF1, 0xFFF1E6D8, 0xFFEEF3F8,
        0xFF000000, 0xFF121212, 0xFF051E25, 0xFF0B1B3F, 0xFF062A22, 0xFF2A1410, 0xFF1A1C1E, 0xFF1B1F3B, 0xFF2A0E14, 0xFF1E2416,
        0xFF141414, 0xFF2B2622, 0xFF3B2F25, 0xFF17324A, 0xFF1F3A2B, 0xFF4A2730, 0xFFBDBDBD, 0xFFD7D7D7, 0xFFCFD8DC, 0xFFF2F4F5,
        0xFFFFC107, 0xFFE09F3E, 0xFF26A69A, 0xFFFF7043, 0xFF42A5F5, 0xFF7E57C2, 0xFFEC407A, 0xFF66BB6A, 0xFF1565C0, 0xFFD4AF37,
    ).map { it.toInt() }
}
