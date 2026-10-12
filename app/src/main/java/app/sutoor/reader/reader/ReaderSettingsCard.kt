package app.sutoor.reader.reader

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.R
import app.sutoor.reader.i18n.localizedName // [track-c]
import app.sutoor.reader.ui.isArabic
import app.sutoor.reader.ui.glass.*
import kotlin.math.roundToInt

/**
 * ReadEra's reading-settings card: a drop-down card anchored under ⚙ (not a bottom sheet), each control in its own
 * box with a small caps label, fixed order, and a GENERAL SETTINGS footer. Separate reflowable and fixed-layout (PDF) variants.
 */
@Composable
fun ReaderSettingsCard(h: ReaderHost, modifier: Modifier = Modifier, onGeneral: () -> Unit) {
    val s by h.settings.collectAsState()
    val fixed = h.ui.isFixed.value
    val c = Glass.colors
    val ar = isArabic()
    val ctx = androidx.compose.ui.platform.LocalContext.current // [track-c] theme names from resources
    Column(
        modifier.widthIn(max = 400.dp).fillMaxWidth(0.86f).heightIn(max = 620.dp)
            .glass(RoundedCornerShape(GlassTokens.radiusM), tint = c.tintStrong.copy(alpha = 0.97f), elevation = 20.dp),
    ) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(if (fixed) R.string.settings_fixed else R.string.settings_reflowable).uppercase(), Modifier.fillMaxWidth().padding(4.dp),
                style = Glass.type.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), color = ReadEra.Link, textAlign = TextAlign.Center)
            val horizontal = stringResource(R.string.flip_horizontal); val vertical = stringResource(R.string.flip_vertical)
            val quick = stringResource(R.string.quick_switch)
            if (!fixed) {
                GlassDropdown(stringResource(R.string.page_flipping), s.scroll, listOf(false, true), { if (it) vertical else horizontal }, { v -> h.updateSettings { it.copy(scroll = v) } })
                GlassDropdown(stringResource(R.string.color_mode), s.themeId, ReaderThemes.all.map { it.id } + "__quick", { if (it == "__quick") quick else ReaderThemes.byId(it).localizedName(ctx) }, { id ->
                    if (id == "__quick") h.toggleDayNight() else h.updateSettings { it.copy(themeId = id, themePrev = it.themeId) }
                }, leading = { id -> if (id != "__quick") { ColorDot(androidx.compose.ui.graphics.Color(ReaderThemes.byId(id).bg), false, {}, 18.dp); Spacer(Modifier.width(8.dp)) } })
                GlassDropdown(stringResource(R.string.font_face), s.fontId, ReaderFonts.all.map { it.id }, { ReaderFonts.byId(it).label }, { id -> h.updateSettings { it.copy(fontId = id) } })
                GlassStepperBox(stringResource(R.string.font_size), "${(s.fontSize * 100).roundToInt()}%",
                    { h.updateSettings { it.copy(fontSize = maxOf(0.5, ((it.fontSize - 0.1) * 10).roundToInt() / 10.0)) } },
                    { h.updateSettings { it.copy(fontSize = minOf(3.5, ((it.fontSize + 0.1) * 10).roundToInt() / 10.0)) } })
                GlassBox(stringResource(R.string.font_thickness)) {
                    GlassSlider(((s.fontWeight - 0.4) / 1.6).toFloat().coerceIn(0f, 1f), { v -> h.updateSettings { it.copy(fontWeight = ((0.4 + v * 1.6) * 20).roundToInt() / 20.0, publisherStyles = false) } })
                }
                GlassStepperBox(stringResource(R.string.line_spacing), "${(s.lineHeight * 100 / 1.6).roundToInt()}%",
                    { h.updateSettings { it.copy(lineHeight = maxOf(1.0, ((it.lineHeight - 0.1) * 10).roundToInt() / 10.0), publisherStyles = false) } },
                    { h.updateSettings { it.copy(lineHeight = minOf(2.8, ((it.lineHeight + 0.1) * 10).roundToInt() / 10.0), publisherStyles = false) } })
                val aligns = listOf("justify_h", "justify", "start", "center", "end", "original")
                val alignLabels = mapOf("justify_h" to stringResource(R.string.align_justify_hyph), "justify" to stringResource(R.string.align_justify), "start" to stringResource(R.string.align_start),
                    "center" to stringResource(R.string.align_center), "end" to stringResource(R.string.align_end), "original" to stringResource(R.string.align_original))
                val cur = when { s.align == "justify" && s.hyphenation -> "justify_h"; else -> s.align }
                GlassDropdown(stringResource(R.string.text_align), cur, aligns, { alignLabels.getValue(it) }, { k ->
                    h.updateSettings { when (k) { "justify_h" -> it.copy(align = "justify", hyphenation = true, publisherStyles = false); "justify" -> it.copy(align = "justify", hyphenation = false, publisherStyles = false); else -> it.copy(align = k, publisherStyles = false) } }
                })
                GlassBox(null) {
                    GlassSwitchRow(stringResource(R.string.page_margins), s.marginsOn, { v -> h.updateSettings { it.copy(marginsOn = v) } })
                    if (s.marginsOn) Stepper(stringResource(R.string.margins), "%.2f".format(s.pageMargins),
                        { h.updateSettings { it.copy(pageMargins = maxOf(0.0, it.pageMargins - 0.25)) } }, { h.updateSettings { it.copy(pageMargins = minOf(4.0, it.pageMargins + 0.25)) } })
                }
                GlassBox(stringResource(R.string.paragraph)) {
                    Stepper(stringResource(R.string.paragraph_spacing), "%.2f".format(s.paragraphSpacing),
                        { h.updateSettings { it.copy(paragraphSpacing = maxOf(0.0, it.paragraphSpacing - 0.25), publisherStyles = false) } }, { h.updateSettings { it.copy(paragraphSpacing = minOf(3.0, it.paragraphSpacing + 0.25), publisherStyles = false) } })
                    Stepper(stringResource(R.string.paragraph_indent), if (s.paragraphIndent < 0) stringResource(R.string.by_default) else "%.1f".format(s.paragraphIndent),
                        { h.updateSettings { it.copy(paragraphIndent = if (it.paragraphIndent <= 0) -1.0 else it.paragraphIndent - 0.5, publisherStyles = false) } },
                        { h.updateSettings { it.copy(paragraphIndent = minOf(3.0, if (it.paragraphIndent < 0) 0.0 else it.paragraphIndent + 0.5), publisherStyles = false) } })
                    GlassSwitchRow(stringResource(R.string.hyphenation), s.hyphenation, { v -> h.updateSettings { it.copy(hyphenation = v, publisherStyles = false) } })
                }
                GlassBox(null) { GlassSwitchRow(stringResource(R.string.single_column), !s.twoColumns, { v -> h.updateSettings { it.copy(twoColumns = !v) } }, subtitle = stringResource(R.string.single_column_sub)) }
                val dirs = listOf("auto", "ltr", "rtl", "vertical")
                val dirLabels = mapOf("auto" to stringResource(R.string.dir_auto), "ltr" to stringResource(R.string.dir_ltr), "rtl" to stringResource(R.string.dir_rtl), "vertical" to stringResource(R.string.dir_vertical))
                GlassDropdown(stringResource(R.string.text_direction), s.direction, dirs, { dirLabels.getValue(it) }, { d -> h.updateSettings { it.copy(direction = d) } })
                GlassBox(null) { GlassSwitchRow(stringResource(R.string.publisher_styles), s.publisherStyles, { v -> h.updateSettings { it.copy(publisherStyles = v) } }) }
            } else {
                GlassDropdown(stringResource(R.string.page_flipping), s.pdfScroll, listOf(true, false), { if (it) vertical else horizontal }, { v -> h.updateSettings { it.copy(pdfScroll = v) } })
                GlassDropdown(stringResource(R.string.color_mode), s.pdfThemeId, ReaderThemes.all.map { it.id } + "__quick", { if (it == "__quick") quick else ReaderThemes.byId(it).localizedName(ctx) }, { id ->
                    if (id == "__quick") h.toggleDayNight() else h.updateSettings { it.copy(pdfThemeId = id, pdfThemePrev = it.pdfThemeId) }
                }, leading = { id -> if (id != "__quick") { ColorDot(androidx.compose.ui.graphics.Color(ReaderThemes.byId(id).bg), false, {}, 18.dp); Spacer(Modifier.width(8.dp)) } })
                val fits = mapOf("width" to stringResource(R.string.fit_width), "page" to stringResource(R.string.fit_page))
                GlassDropdown(stringResource(R.string.zoom), s.pdfFit, fits.keys.toList(), { fits.getValue(it) }, { f -> h.updateSettings { it.copy(pdfFit = f) } })
                GlassBox(null) {
                    GlassSwitchRow(stringResource(R.string.pdf_invert), s.pdfInvertImages, { v -> h.updateSettings { it.copy(pdfInvertImages = v) } })
                    // Engine features PDFium's Readium adapter does not expose yet: kept visible but disabled (honest "soon").
                    GlassSwitchRow(stringResource(R.string.pdf_two_pages), s.pdfTwoPages, {}, subtitle = stringResource(R.string.soon_engine), enabled = false)
                    GlassSwitchRow(stringResource(R.string.pdf_smart_crop), s.pdfSmartCrop, {}, subtitle = stringResource(R.string.soon_engine), enabled = false)
                    GlassSwitchRow(stringResource(R.string.pdf_smart_split), s.pdfSmartSplit, {}, subtitle = stringResource(R.string.soon_engine), enabled = false)
                    GlassSwitchRow(stringResource(R.string.pdf_lock_zoom), s.pdfLockZoom, {}, subtitle = stringResource(R.string.soon_engine), enabled = false)
                }
            }
        }
        HorizontalDividerLine()
        GlassTextAction(stringResource(R.string.general_settings).uppercase(), onGeneral, Glass.colors.text)
    }
}

@Composable
private fun HorizontalDividerLine() = androidx.compose.material3.HorizontalDivider(color = Glass.colors.separator)

@Composable
private fun Stepper(label: String, value: String, minus: () -> Unit, plus: () -> Unit) {
    val c = Glass.colors
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = Glass.type.subhead, color = c.text)
        GlassBarIcon(onClick = minus, contentDescription = "−") { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.RemoveCircleOutline, null, tint = c.text) }
        Text(value, Modifier.widthIn(min = 64.dp), textAlign = TextAlign.Center, style = Glass.type.subhead, color = c.text)
        GlassBarIcon(onClick = plus, contentDescription = "+") { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.AddCircleOutline, null, tint = c.text) }
    }
}
