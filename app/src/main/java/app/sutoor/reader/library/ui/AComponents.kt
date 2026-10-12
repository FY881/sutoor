package app.sutoor.reader.library.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.ui.glass.*

/** [track-a] Shared scaffolding for Track A screens: glass backdrop, floating top bar, scrollable grouped content. */
@Composable
fun AScreen(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    scroll: Boolean = true,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    var top by remember { mutableStateOf(72.dp) }
    GlassBackdrop {
        Box(Modifier.fillMaxSize()) {
            val m = Modifier.fillMaxSize().glassSource()
            Column((if (scroll) m.verticalScroll(rememberScrollState()) else m).padding(top = top + 8.dp, bottom = 32.dp).padding(horizontal = 14.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
            GlassTopBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.onSizeChanged { top = with(density) { it.height.toDp() } },
                navigation = { GlassBarIcon(onBack, contentDescription = stringResource(R.string.a_back)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
                actions = actions, bottom = bottom,
            )
        }
    }
}

/** A grouped glass card holding rows. */
@Composable
fun AGroup(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) GlassSectionTitle(title)
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), elevation = 4.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
        }
    }
}

/** Navigation row with a 3D emoji, title, optional subtitle and trailing value. */
@Composable
fun ARow(title: String, subtitle: String? = null, emoji: E3? = null, value: String? = null, danger: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = Glass.colors
    val content: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            emoji?.let { Emoji3D(it, 30.dp); Spacer(Modifier.width(12.dp)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = Glass.type.headline, color = if (danger) Color(0xFFE5484D) else c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                subtitle?.let { Text(it, style = Glass.type.footnote, color = c.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
            value?.let { Spacer(Modifier.width(8.dp)); Text(it, style = Glass.type.footnote, color = c.textSecondary, maxLines = 1) }
        }
    }
    if (onClick != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).combinedClickableNoRipple(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, onClick, onClick), content = content)
    else Column(Modifier.fillMaxWidth(), content = content)
}

/** Empty / explanation state with a big emoji. */
@Composable
fun AEmpty(emoji: E3, title: String, body: String? = null, action: (@Composable () -> Unit)? = null) {
    val c = Glass.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Emoji3D(emoji, 84.dp)
        Text(title, style = Glass.type.title3, color = c.text, textAlign = TextAlign.Center)
        body?.let { Text(it, style = Glass.type.body, color = c.textSecondary, textAlign = TextAlign.Center) }
        action?.invoke()
    }
}

/** Small explanatory paragraph under a group. */
@Composable
fun ANote(text: String) = Text(text, style = Glass.type.footnote, color = Glass.colors.textSecondary, modifier = Modifier.padding(horizontal = 8.dp))

/** Coloured dot (tags, profiles). */
@Composable
fun ADot(color: Color, size: Dp = 12.dp) = Box(Modifier.size(size).clip(CircleShape).background(color))

/** Count badge pill. */
@Composable
fun ABadge(text: String) {
    val c = Glass.colors
    Box(Modifier.clip(RoundedCornerShape(50)).background(c.accent.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 2.dp)) {
        Text(text, style = Glass.type.caption, color = c.text)
    }
}

/** Primary full-width action button. */
@Composable
fun APrimary(text: String, onClick: () -> Unit, enabled: Boolean = true, prominent: Boolean = true) =
    GlassButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), prominent = prominent, enabled = enabled) { Text(text) }

/** Labelled glass text field for forms (no search icon); [password] masks the text, [ltr] keeps URLs/user names left-to-right. */
@Composable
fun AField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, password: Boolean = false, ltr: Boolean = false,
           keyboard: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text) {
    val c = Glass.colors
    Column(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, style = Glass.type.caption, color = c.textSecondary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
        Box(Modifier.fillMaxWidth().height(44.dp).glass(RoundedCornerShape(14.dp), tint = c.text.copy(alpha = if (c.dark) 0.12f else 0.06f), rim = false).padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart) {
            val style = Glass.type.callout.copy(color = c.text, textDirection = if (ltr) androidx.compose.ui.text.style.TextDirection.Ltr else androidx.compose.ui.text.style.TextDirection.Content)
            androidx.compose.foundation.text.BasicTextField(
                value, onValueChange, Modifier.fillMaxWidth(), singleLine = true, textStyle = style,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                visualTransformation = if (password) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = if (password) androidx.compose.ui.text.input.KeyboardType.Password else keyboard, autoCorrectEnabled = !password && !ltr),
            )
        }
    }
}
