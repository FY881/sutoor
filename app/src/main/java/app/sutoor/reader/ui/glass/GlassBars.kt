package app.sutoor.reader.ui.glass

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------------------------------------ top bar

/**
 * Floating glass navigation bar (iOS 26 style): a rounded slab of real blurred glass under the status bar.
 * [bottom] hosts secondary chrome such as filter chips or a search field, inside the same slab.
 */
@Composable
fun GlassTopBar(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigation: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    tint: Color? = null,
    blur: Boolean = true,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
) {
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(GlassTokens.radiusL), blur = blur, tint = tint ?: Glass.colors.bar, elevation = 14.dp, blurRadius = GlassTokens.blurChrome)) {
            Row(Modifier.fillMaxWidth().height(GlassTokens.barHeight).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CompositionLocalProvider(LocalContentColor provides Glass.colors.text) {
                    navigation?.let { it(); Spacer(Modifier.width(4.dp)) } ?: Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) { androidx.compose.material3.ProvideTextStyle(Glass.type.title3) { title() } }
                    actions()
                }
            }
            bottom?.let { Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) { it() } }
        }
    }
}

// ------------------------------------------------------------------------------------------------ tab bar

data class GlassTabItem(val label: String, val emoji: E3? = null, val icon: ImageVector? = null)

/**
 * Floating capsule tab/action bar (iOS 26). Liquid-Glass refraction on Android 13+, frosted blur on 12, tinted
 * glass below. A glass pill slides under the selected item with a spring; pass selected = -1 for an action bar.
 */
@Composable
fun GlassTabBar(
    items: List<GlassTabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    blur: Boolean = true,
) {
    val c = Glass.colors
    BoxWithConstraints(
        modifier.fillMaxWidth().height(GlassTokens.tabBarHeight)
            .glass(RoundedCornerShape(50), blur = blur, liquid = true, tint = tint ?: c.bar, elevation = 18.dp, blurRadius = GlassTokens.blurChrome)
            .padding(5.dp),
    ) {
        val n = items.size.coerceAtLeast(1)
        val w = maxWidth / n
        val x by animateDpAsState(w * selected.coerceIn(0, n - 1), GlassTokens.springy(), label = "tab")
        if (selected in items.indices) Box(
            Modifier.offset(x = x).width(w).fillMaxHeight()
                .glass(RoundedCornerShape(50), tint = if (c.dark) Color.White.copy(alpha = 0.14f) else c.accent.copy(alpha = 0.10f), rim = true),
        )
        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { i, it ->
                val src = remember { MutableInteractionSource() }
                val on = i == selected
                Column(
                    Modifier.weight(1f).fillMaxHeight().springPress(src, 0.88f)
                        .clickable(interactionSource = src, indication = null, role = Role.Tab) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    when {
                        it.emoji != null -> Emoji3D(it.emoji, if (on) 28.dp else 26.dp)
                        it.icon != null -> Icon(it.icon, null, tint = if (on) c.accent else c.text, modifier = Modifier.size(24.dp))
                    }
                    Text(it.label, style = Glass.type.tab, color = if (on) c.accent else c.text.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ sheet

/** Bottom sheet in thick glass: translucent tint, grain, specular top rim, capsule grabber. Sheets live in their
 *  own window, so the backdrop there is the dimmed app (no cross-window blur on Android) — see docs/DESIGN.md. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassSheet(onDismiss: () -> Unit, tint: Color? = null, skipPartiallyExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = Glass.colors
    val radius = 32.dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded),
        shape = RoundedCornerShape(topStart = radius, topEnd = radius),
        containerColor = tint ?: c.tintStrong,
        contentColor = c.text,
        scrimColor = Color.Black.copy(alpha = if (c.dark) 0.48f else 0.24f),
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                drawRect(GlassNoise.brush, alpha = c.noiseAlpha)
                drawRect(Brush.verticalGradient(0f to c.innerGlow, 0.18f to Color.Transparent))
                val r = radius.toPx()
                drawRoundRect(
                    Brush.verticalGradient(listOf(c.rimLight, Color.Transparent), startY = 0f, endY = r * 1.6f),
                    topLeft = Offset(0f, 0f), size = Size(size.width, size.height + r), cornerRadius = CornerRadius(r, r), style = Stroke(1.dp.toPx() * 1.5f),
                )
            },
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(38.dp, 5.dp).clip(RoundedCornerShape(50)).background(c.text.copy(alpha = 0.22f)))
            }
            CompositionLocalProvider(LocalContentColor provides c.text) { content() }
        }
    }
}

// ------------------------------------------------------------------------------------------------ menus & dialogs

@Composable
fun GlassMenu(expanded: Boolean, onDismiss: () -> Unit, modifier: Modifier = Modifier, offset: androidx.compose.ui.unit.DpOffset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp), content: @Composable ColumnScope.() -> Unit) {
    val c = Glass.colors
    DropdownMenu(
        expanded, onDismiss, modifier = modifier, offset = offset,
        shape = RoundedCornerShape(22.dp),
        containerColor = c.tintStrong,
        tonalElevation = 0.dp, shadowElevation = 16.dp,
        border = BorderStroke(1.dp, Brush.verticalGradient(listOf(c.rimLight, c.rimDark))),
        content = content,
    )
}

@Composable
fun GlassMenuItem(text: String, onClick: () -> Unit, emoji: E3? = null, checked: Boolean = false) {
    val c = Glass.colors
    DropdownMenuItem(
        text = { Text(text, style = Glass.type.callout, color = c.text) },
        onClick = onClick,
        leadingIcon = if (emoji != null) { { Emoji3D(emoji, 22.dp) } } else null,
        trailingIcon = if (checked) ({ Emoji3D(E3.CheckMark, 18.dp) }) else null,
        colors = MenuDefaults.itemColors(textColor = c.text),
    )
}

/** AlertDialog dressed in glass (dialogs are separate windows: dense tint + rim, no live blur). */
@Composable
fun GlassDialog(
    onDismiss: () -> Unit,
    title: String,
    confirm: @Composable () -> Unit,
    dismiss: (@Composable () -> Unit)? = null,
    emoji: E3? = null,
    body: @Composable () -> Unit,
) {
    val c = Glass.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = if (emoji != null) { { Emoji3D(emoji, 44.dp) } } else null,
        title = { Text(title, style = Glass.type.title3, color = c.text) },
        text = { CompositionLocalProvider(LocalContentColor provides c.text) { body() } },
        confirmButton = confirm,
        dismissButton = dismiss,
        shape = RoundedCornerShape(30.dp),
        containerColor = c.tintStrong.copy(alpha = 0.96f),
        tonalElevation = 0.dp,
        modifier = Modifier.drawBehind { drawGlassRim(RoundedCornerShape(30.dp), c) },
    )
}

/** Text-style dialog action in the accent color. */
@Composable
fun GlassTextAction(text: String, onClick: () -> Unit, color: Color = Glass.colors.accent) {
    val src = remember { MutableInteractionSource() }
    Box(
        Modifier.springPress(src, 0.92f).clip(RoundedCornerShape(50)).clickable(interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) { Text(text, style = Glass.type.headline, color = color) }
}

