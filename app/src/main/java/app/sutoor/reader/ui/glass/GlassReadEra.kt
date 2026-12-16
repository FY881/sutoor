package app.sutoor.reader.ui.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * ReadEra-structured building blocks dressed in the Sutoor glass material (docs/DESIGN.md, docs/READERA_TEARDOWN.md):
 * full-width toolbars (ReadEra's flat teal app bar → a glass slab), boxed setting controls with small caps labels
 * (ReadEra reading-settings card), text tabs with an amber underline (Contents · Bookmarks · Quotes).
 */

/** Full-width glass app bar (ReadEra toolbar structure). [statusBar] pads for the status bar when it is the top bar. */
@Composable
fun GlassToolbar(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    blur: Boolean = true,
    statusBar: Boolean = true,
    navigationBar: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Glass.colors
    Column(
        modifier.fillMaxWidth()
            .glass(RectangleShape, blur = blur, tint = tint ?: c.bar.copy(alpha = if (c.flat) 1f else maxOf(c.bar.alpha, 0.82f)), elevation = 8.dp, blurRadius = GlassTokens.blurChrome, rim = false)
            .then(if (statusBar) Modifier.statusBarsPadding() else Modifier)
            .then(if (navigationBar) Modifier.navigationBarsPadding() else Modifier),
    ) { CompositionLocalProvider(LocalContentColor provides c.text) { content() } }
}

/** Standard toolbar row: navigation · title · actions (ReadEra: ☰/← · section title · 🔍 · ⋮). */
@Composable
fun GlassToolbarRow(
    title: @Composable () -> Unit,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(Modifier.fillMaxWidth().height(GlassTokens.barHeight).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        navigation?.let { it(); Spacer(Modifier.width(6.dp)) } ?: Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f)) { androidx.compose.material3.ProvideTextStyle(Glass.type.title3) { title() } }
        actions()
    }
}

/** A boxed control with a small CAPS label (ReadEra settings card cell). */
@Composable
fun GlassBox(label: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Glass.colors
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp), tint = c.tintThin, rim = !c.flat).padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (label != null) Text(label.uppercase(), style = Glass.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        CompositionLocalProvider(LocalContentColor provides c.text) { content() }
    }
}

/** Dropdown field inside a [GlassBox]: value + ▾, opens a glass menu of options. */
@Composable
fun <T> GlassDropdown(label: String, value: T, options: List<T>, text: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, leading: (@Composable (T) -> Unit)? = null) {
    var open by remember { mutableStateOf(false) }
    var anchorW by remember { mutableIntStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    GlassBox(label, modifier) {
        // v1.1 (Omar recording 2026-12-14): the menu is anchored under its field, as wide as it, and scrolls when long
        // (it used to open at the card's edge and run past the screen inside the PDF settings card).
        Box(Modifier.onSizeChanged { anchorW = it.width }) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(role = Role.DropdownList) { open = true }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                leading?.invoke(value)
                Text(text(value), style = Glass.type.body, color = Glass.colors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Default.ArrowDropDown, null, tint = Glass.colors.textSecondary)
            }
            GlassMenu(open, { open = false },
                modifier = Modifier.then(if (anchorW > 0) Modifier.widthIn(min = with(density) { anchorW.toDp() }) else Modifier).heightIn(max = 360.dp),
                offset = androidx.compose.ui.unit.DpOffset(0.dp, 4.dp)) {
                options.forEach { o -> GlassMenuItem(text(o), { open = false; onSelect(o) }, checked = o == value) }
            }
        }
    }
}

/** ⊖ value ⊕ stepper inside a [GlassBox] (FONT SIZE, LINE SPACING). */
@Composable
fun GlassStepperBox(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, modifier: Modifier = Modifier) {
    val c = Glass.colors
    GlassBox(label, modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassBarIcon(onClick = onMinus, contentDescription = "−") { Icon(Icons.Default.RemoveCircleOutline, null, tint = c.text) }
            Text(value, Modifier.weight(1f), textAlign = TextAlign.Center, style = Glass.type.headline, color = c.text)
            GlassBarIcon(onClick = onPlus, contentDescription = "+") { Icon(Icons.Default.AddCircleOutline, null, tint = c.text) }
        }
    }
}

/** Label + toggle row (inside a box or a settings list). */
@Composable
fun GlassSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, subtitle: String? = null, enabled: Boolean = true) {
    val c = Glass.colors
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = enabled, role = Role.Switch) { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { // v1.1: 48 dp target
        Column(Modifier.weight(1f)) {
            Text(label, style = Glass.type.body, color = if (enabled) c.text else c.textTertiary)
            subtitle?.let { Text(it, style = Glass.type.footnote, color = c.textSecondary) }
        }
        Spacer(Modifier.width(10.dp))
        GlassToggle(checked, onChange, enabled = enabled)
    }
}

/** Text tabs with an amber underline (ReadEra CONTENTS · BOOKMARKS · QUOTES). */
@Composable
fun GlassTabs(tabs: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Glass.colors
    Row(modifier.fillMaxWidth().height(46.dp)) {
        tabs.forEachIndexed { i, t ->
            val src = remember { MutableInteractionSource() }
            Box(Modifier.weight(1f).fillMaxHeight().springPress(src, 0.95f).clickable(interactionSource = src, indication = null, role = Role.Tab) { onSelect(i) }, contentAlignment = Alignment.Center) {
                Text(t.uppercase(), style = Glass.type.subhead, fontWeight = FontWeight.SemiBold, color = if (i == selected) c.accent else c.text.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (i == selected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.7f).height(3.dp).clip(RoundedCornerShape(50)).background(c.accent))
            }
        }
    }
}

/** Small round colour dot (quote colours, colour-mode swatches). */
@Composable
fun ColorDot(color: Color, selected: Boolean, onClick: () -> Unit, size: Dp = 30.dp) {
    val c = Glass.colors
    Box(
        Modifier.size(size).glass(CircleShape, tint = color, elevation = if (selected) 6.dp else 2.dp)
            .then(if (selected) Modifier.background(Color.Transparent) else Modifier)
            .clickable(role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(size / 3).clip(CircleShape).background(c.onAccent.copy(alpha = 0.85f))) }
}

/** Section heading in settings lists (ReadEra category title, teal-blue/amber caps). */
@Composable
fun GlassSectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text.uppercase(), modifier.padding(top = 14.dp, bottom = 4.dp), style = Glass.type.caption.copy(fontSize = 12.sp, letterSpacing = 0.6.sp), color = Glass.colors.accent)
