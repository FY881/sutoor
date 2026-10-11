package app.sutoor.reader.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------------------------------------ card

/** A glass panel. Inside scrolling content it defaults to no live blur: it sits on the smooth mesh, where a tinted
 *  translucent fill + grain is visually identical to a blur and costs nothing per frame. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    shape: RoundedCornerShape = RoundedCornerShape(GlassTokens.radiusM),
    blur: Boolean = false,
    elevation: Dp = 6.dp,
    tint: Color? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    var m = modifier
    if (onClick != null) m = m.springPress(src, 0.975f)
    m = m.glass(shape = shape, blur = blur, tint = tint, elevation = elevation, pressed = pressed)
    if (onClick != null) m = m.then(
        if (onLongClick != null) Modifier.combinedClickableNoRipple(src, onClick, onLongClick)
        else Modifier.clickable(interactionSource = src, indication = null, onClick = onClick)
    )
    Column(m.padding(padding)) { CompositionLocalProvider(LocalContentColor provides Glass.colors.text) { content() } }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun Modifier.combinedClickableNoRipple(src: MutableInteractionSource, onClick: () -> Unit, onLongClick: () -> Unit): Modifier =
    this.then(Modifier.combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLongClick))

// ------------------------------------------------------------------------------------------------ buttons

/** Capsule button. [prominent] = filled ink-teal "tinted glass" (primary action); otherwise clear liquid glass. */
@Composable
fun GlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    prominent: Boolean = false,
    enabled: Boolean = true,
    blur: Boolean = false,
    elevation: Dp = if (prominent) 10.dp else 4.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp),
    height: Dp = 48.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val c = Glass.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val shape = RoundedCornerShape(50)
    val tint = if (prominent) c.accent.copy(alpha = if (c.dark) 0.78f else 0.88f) else null
    Row(
        modifier.alpha(if (enabled) 1f else 0.45f).springPress(src, 0.94f)
            .glass(shape = shape, blur = blur, liquid = blur, tint = tint, elevation = elevation, pressed = pressed, interactionSource = src)
            .then(if (prominent) Modifier.drawBehind { drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent, Color.Black.copy(alpha = 0.10f)))) } else Modifier)
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = height).padding(contentPadding),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides if (prominent) c.onAccent else c.accent) {
            androidx.compose.material3.ProvideTextStyle(Glass.type.headline) { content() }
        }
    }
}

private fun Modifier.alpha(a: Float) = if (a >= 1f) this else this.graphicsLayer { alpha = a }

/** Round glass icon button (44dp touch target like iOS). */
@Composable
fun GlassIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 42.dp, blur: Boolean = false, tint: Color? = null, contentDescription: String? = null, content: @Composable BoxScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier.size(size).springPress(src, 0.88f).glass(CircleShape, blur = blur, liquid = blur, tint = tint ?: Glass.colors.tintThin, pressed = pressed, interactionSource = src)
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { CompositionLocalProvider(LocalContentColor provides Glass.colors.text) { content() } }
}

/** Plain (no-fill) icon tap target used inside a glass bar, with a springy glass pressed state. */
@Composable
fun GlassBarIcon(onClick: () -> Unit, modifier: Modifier = Modifier, contentDescription: String? = null, content: @Composable BoxScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val bg by animateColorAsState(if (pressed) Glass.colors.tintThin else Color.Transparent, label = "barIcon")
    Box(
        modifier.size(42.dp).springPress(src, 0.86f).clip(CircleShape).background(bg)
            .clickable(interactionSource = src, indication = null, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center, content = content,
    )
}

// ------------------------------------------------------------------------------------------------ chip

@Composable
fun GlassChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    emoji: E3? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val c = Glass.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val tint by animateColorAsState(if (selected) c.accent.copy(alpha = if (c.dark) 0.62f else 0.86f) else c.tintThin, GlassTokens.settle(), label = "chip")
    val fg = if (selected) c.onAccent else c.text
    Row(
        modifier.springPress(src, 0.93f).glass(RoundedCornerShape(50), tint = tint, elevation = if (selected) 4.dp else 0.dp, pressed = pressed)
            .clickable(interactionSource = src, indication = null, role = Role.Tab, onClick = onClick)
            .height(36.dp).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        emoji?.let { Emoji3D(it, 20.dp) }
        CompositionLocalProvider(LocalContentColor provides fg) { leading?.invoke() }
        Text(label, style = Glass.type.subhead, color = fg, maxLines = 1)
    }
}

// ------------------------------------------------------------------------------------------------ toggle

/** iOS-style switch: capsule track, glass thumb that stretches while pressed (liquid) and springs across. */
@Composable
fun GlassToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Glass.colors
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val track by animateColorAsState(if (checked) c.accent else c.text.copy(alpha = if (c.dark) 0.22f else 0.14f), GlassTokens.settle(), label = "track")
    val thumbW by animateDpAsState(if (pressed) 34.dp else 27.dp, GlassTokens.springy(), label = "thumbW")
    val x by animateDpAsState(if (checked) 52.dp - 2.5.dp - thumbW else 2.5.dp, GlassTokens.springy(), label = "thumbX")
    Box(
        modifier.size(52.dp, 32.dp).alpha(if (enabled) 1f else 0.45f).clip(RoundedCornerShape(50)).background(track)
            .drawBehind { drawGlassRim(RoundedCornerShape(50), c) }
            .clickable(interactionSource = src, indication = null, enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = x).size(thumbW, 27.dp)
                .shadow(4.dp, RoundedCornerShape(50), ambientColor = c.shadow, spotColor = c.shadow)
                .glass(RoundedCornerShape(50), tint = Color.White.copy(alpha = if (pressed) 0.82f else 0.97f)),
        )
    }
}

// ------------------------------------------------------------------------------------------------ slider

/** Capsule slider with a glass thumb that swells while dragging. Mirrors in RTL like the platform slider. */
@Composable
fun GlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: (() -> Unit)? = null,
    trackTint: Color? = null,
) {
    val c = Glass.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var dragging by remember { mutableStateOf(false) }
    val onChange by rememberUpdatedState(onValueChange)
    val onFinish by rememberUpdatedState(onValueChangeFinished)
    val scale by animateFloatAsState(if (dragging) 1.28f else 1f, GlassTokens.springy(), label = "thumb")
    BoxWithConstraints(
        modifier.height(40.dp).pointerInput(rtl) {
            fun frac(x: Float): Float { val f = (x / size.width).coerceIn(0f, 1f); return if (rtl) 1f - f else f }
            awaitEachGesture {
                val down = awaitFirstDown()
                dragging = true
                onChange(frac(down.position.x))
                drag(down.id) { ch -> onChange(frac(ch.position.x)); ch.consume() }
                dragging = false
                onFinish?.invoke()
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumbW = 30.dp; val thumbH = 22.dp
        val v = value.coerceIn(0f, 1f)
        val travel = maxWidth - thumbW
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(trackTint ?: c.text.copy(alpha = if (c.dark) 0.18f else 0.10f)))
        Box(Modifier.width(thumbW / 2 + travel * v).height(6.dp).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(c.accent, c.accent.copy(alpha = 0.8f)))))
        Box(
            Modifier.offset(x = travel * v).size(thumbW, thumbH).graphicsLayer { scaleX = scale; scaleY = scale }
                .shadow(5.dp, RoundedCornerShape(50), ambientColor = c.shadow, spotColor = c.shadow)
                .glass(RoundedCornerShape(50), tint = Color.White.copy(alpha = if (dragging) 0.80f else 0.97f)),
        )
    }
}

// ------------------------------------------------------------------------------------------------ segmented

/** Segmented control with a sliding glass pill. */
@Composable
fun GlassSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Glass.colors
    BoxWithConstraints(modifier.fillMaxWidth().height(38.dp).glass(RoundedCornerShape(50), tint = c.text.copy(alpha = if (c.dark) 0.12f else 0.07f), rim = false).padding(3.dp)) {
        val n = options.size.coerceAtLeast(1)
        val w = maxWidth / n
        val x by animateDpAsState(w * selected.coerceIn(0, n - 1), GlassTokens.springy(), label = "seg")
        if (selected in options.indices) Box(
            Modifier.offset(x = x).width(w).fillMaxHeight()
                .shadow(3.dp, RoundedCornerShape(50), ambientColor = c.shadow, spotColor = c.shadow)
                .glass(RoundedCornerShape(50), tint = if (c.dark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.95f)),
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, o ->
                val src = remember { MutableInteractionSource() }
                Box(
                    Modifier.weight(1f).fillMaxHeight().springPress(src, 0.94f).clickable(interactionSource = src, indication = null, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) { Text(o, style = Glass.type.subhead, color = if (i == selected) c.text else c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ progress

@Composable
fun GlassProgress(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val c = Glass.colors
    Box(modifier.height(height).clip(RoundedCornerShape(50)).background(c.text.copy(alpha = if (c.dark) 0.16f else 0.09f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.coerceIn(0f, 1f)).clip(RoundedCornerShape(50)).background(Brush.horizontalGradient(listOf(c.accent, c.accent2))))
    }
}

// ------------------------------------------------------------------------------------------------ search field

@Composable
fun GlassSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, onSearch: (() -> Unit)? = null, autoFocus: Boolean = false) {
    val c = Glass.colors
    val fr = remember { androidx.compose.ui.focus.FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    Row(
        modifier.height(40.dp).glass(RoundedCornerShape(50), tint = c.text.copy(alpha = if (c.dark) 0.12f else 0.06f), rim = false).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Emoji3D(E3.Magnifier, 18.dp)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = Glass.type.callout, color = c.textTertiary, maxLines = 1)
            BasicTextField(
                value, onValueChange, Modifier.fillMaxWidth().focusRequester(fr), singleLine = true,
                textStyle = Glass.type.callout.copy(color = c.text), cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch?.invoke() }),
            )
        }
    }
}


// ------------------------------------------------------------------------------------------------ list row

/** Row used in glass grouped lists: optional 3D emoji, title/subtitle, trailing slot. */
@Composable
fun GlassListRow(title: String, modifier: Modifier = Modifier, subtitle: String? = null, emoji: E3? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    GlassCard(modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), elevation = 3.dp, shape = RoundedCornerShape(GlassTokens.radiusS + 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            emoji?.let { Emoji3D(it, 30.dp); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = Glass.type.headline, color = Glass.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, style = Glass.type.footnote, color = Glass.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            trailing?.invoke()
        }
    }
}
