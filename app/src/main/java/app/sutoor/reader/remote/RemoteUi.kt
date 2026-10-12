package app.sutoor.reader.remote

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.remote.Remote.metricsOptIn
import app.sutoor.reader.ui.glass.E3
import app.sutoor.reader.ui.glass.Emoji3D
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassButton
import app.sutoor.reader.ui.glass.GlassCard
import app.sutoor.reader.ui.glass.GlassChip
import app.sutoor.reader.ui.glass.GlassDialog
import app.sutoor.reader.ui.glass.GlassSheet
import app.sutoor.reader.ui.glass.GlassSwitchRow
import app.sutoor.reader.ui.glass.GlassTextAction
import app.sutoor.reader.ui.glass.glass
import kotlinx.coroutines.launch

/**
 * Everything the backend can show inside the reader, in one overlay (hooked once in MainActivity, `// [track-f]`):
 * maintenance notice, version rule (warn / force / block — reading always keeps working), the first live broadcast
 * (banner / card / dialog) with seen/clicked/dismissed, and the in-app feedback sheet. Draws nothing when the
 * backend is not configured or has nothing to say.
 */
@Composable
fun RemoteOverlay(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val st by Remote.state.collectAsState()
    val feedback by Remote.feedbackOpen.collectAsState()
    var hiddenUpdate by remember(st.update?.ruleId) { mutableStateOf(false) }
    var hiddenMaint by remember { mutableStateOf(false) }
    val broadcast = remember(st) { Remote.visibleBroadcasts(ctx, st).firstOrNull() }
    var shownBroadcast by remember(broadcast?.id) { mutableStateOf(broadcast) }
    val b = shownBroadcast

    Box(modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 92.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            st.maintenance?.takeIf { !hiddenMaint }?.let { m -> MaintenanceBanner(m) { hiddenMaint = true } }
            if (b != null && b.style != "dialog") BroadcastCard(b, onAction = {
                Remote.broadcastEvent(ctx, b, "clicked"); shownBroadcast = null
                b.ctaUrl?.let { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }, onClose = { Remote.broadcastEvent(ctx, b, "dismissed"); shownBroadcast = null })
        }
    }
    if (b != null) androidx.compose.runtime.LaunchedEffect(b.id) { Remote.broadcastEvent(ctx, b, "seen") }
    if (b != null && b.style == "dialog") GlassDialog(
        onDismiss = { Remote.broadcastEvent(ctx, b, "dismissed"); shownBroadcast = null }, title = b.title, emoji = E3.Bell,
        confirm = { GlassTextAction(b.ctaLabel ?: stringResource(R.string.f_close), {
            Remote.broadcastEvent(ctx, b, if (b.ctaUrl != null) "clicked" else "dismissed"); shownBroadcast = null
            b.ctaUrl?.let { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
        }) },
        dismiss = if (b.ctaUrl != null) ({ GlassTextAction(stringResource(R.string.f_close), { Remote.broadcastEvent(ctx, b, "dismissed"); shownBroadcast = null }, Glass.colors.textSecondary) }) else null,
    ) { Text(b.body, style = Glass.type.body) }

    st.update?.takeIf { !hiddenUpdate && Remote.shouldShowUpdate(ctx, it) }?.let { u -> UpdateDialog(u) { Remote.updateSeen(ctx, u); hiddenUpdate = true } }
    // #197 localized "what's new" once after an update (never on a fresh install, never offline)
    var news by remember { mutableStateOf<List<WhatsNew>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (Remote.configured(ctx) && Remote.isUpdateLaunch(ctx)) news = Remote.whatsNew(ctx) }
    if (news.isNotEmpty() && st.update == null) GlassDialog(
        onDismiss = { Remote.whatsNewSeen(ctx); news = emptyList() }, title = stringResource(R.string.f_whats_new), emoji = E3.Sparkles,
        confirm = { GlassTextAction(stringResource(R.string.f_close), { Remote.whatsNewSeen(ctx); news = emptyList() }) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            news.take(3).forEach { n -> Text((if (n.name.isNotBlank()) n.name + " — " else "") + n.notes, style = Glass.type.callout) }
        }
    }
    if (feedback) FeedbackSheet { Remote.feedbackOpen.value = false }
}

@Composable
private fun MaintenanceBanner(m: Maintenance, onClose: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), tint = Glass.colors.accent.copy(alpha = 0.22f), padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Emoji3D(E3.Gear, 28.dp); Spacer(Modifier.width(10.dp))
            Text(m.message.ifBlank { stringResource(R.string.f_maintenance) }, style = Glass.type.footnote, color = Glass.colors.text, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            GlassTextAction("✕", onClose, Glass.colors.textSecondary)
        }
    }
}

@Composable
fun BroadcastCard(b: Broadcast, onAction: () -> Unit, onClose: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(if (b.style == "card") 16.dp else 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Emoji3D(if (b.style == "card") E3.Sparkles else E3.Bell, if (b.style == "card") 34.dp else 26.dp); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                if (b.title.isNotBlank()) Text(b.title, style = if (b.style == "card") Glass.type.headline else Glass.type.subhead, color = Glass.colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (b.body.isNotBlank()) Text(b.body, style = Glass.type.footnote, color = Glass.colors.textSecondary, maxLines = if (b.style == "card") 5 else 2, overflow = TextOverflow.Ellipsis)
            }
            GlassTextAction("✕", onClose, Glass.colors.textSecondary)
        }
        if (b.ctaUrl != null) Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            GlassButton(onAction, prominent = true, height = 38.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp)) { Text(b.ctaLabel ?: stringResource(R.string.f_open), style = Glass.type.subhead) }
        }
    }
}

@Composable
fun UpdateDialog(u: UpdateRule, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val title = stringResource(when (u.action) { "force" -> R.string.f_update_force_title; "block" -> R.string.f_update_block_title; else -> R.string.f_update_title })
    val url = u.url ?: "https://play.google.com/store/apps/details?id=app.sutoor.reader"
    GlassDialog(
        onDismiss = onDone, title = title, emoji = if (u.action == "warn") E3.Sparkles else E3.Warning,
        confirm = { GlassTextAction(stringResource(R.string.f_update_now), { onDone(); runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) },
        dismiss = { GlassTextAction(stringResource(if (u.nonDismissable) R.string.f_keep_reading else R.string.f_later), onDone, Glass.colors.textSecondary) },
    ) {
        Column {
            Text(u.message.ifBlank { stringResource(R.string.f_update_default) }, style = Glass.type.body)
            // Fail-open promise: even force/block never lock the user out of their own books.
            if (u.nonDismissable) Text(stringResource(R.string.f_reading_ok), style = Glass.type.footnote, color = Glass.colors.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun FeedbackSheet(onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cat by remember { mutableStateOf("bug") }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val sent = stringResource(R.string.f_sent); val failed = stringResource(R.string.f_send_failed)
    val c = Glass.colors
    GlassSheet(onDismiss = onClose, skipPartiallyExpanded = true) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Emoji3D(E3.SpeechBalloon, 30.dp); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.f_feedback_title), style = Glass.type.title3, color = c.text) }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("bug" to R.string.f_cat_bug, "idea" to R.string.f_cat_idea, "format" to R.string.f_cat_format, "question" to R.string.f_cat_question, "other" to R.string.f_cat_other)
                    .forEach { (k, l) -> GlassChip(cat == k, { cat = k }, stringResource(l)) }
            }
            Box(Modifier.fillMaxWidth().heightIn(min = 120.dp).glass(RoundedCornerShape(14.dp), tint = c.text.copy(alpha = if (c.dark) 0.10f else 0.05f), rim = false).padding(12.dp)) {
                if (text.isEmpty()) Text(stringResource(R.string.f_feedback_hint), style = Glass.type.callout, color = c.textSecondary)
                BasicTextField(text, { text = it.take(1000) }, Modifier.fillMaxWidth(), textStyle = Glass.type.callout.copy(color = c.text), cursorBrush = SolidColor(c.accent))
            }
            Text(stringResource(R.string.f_feedback_privacy), style = Glass.type.caption, color = c.textSecondary, modifier = Modifier.padding(vertical = 8.dp))
            GlassButton({
                if (busy || text.trim().length < 3) return@GlassButton
                busy = true
                scope.launch {
                    val ok = Remote.sendFeedback(ctx, cat, text.trim(), null)
                    busy = false
                    Toast.makeText(ctx, if (ok) sent else failed, Toast.LENGTH_SHORT).show()
                    if (ok) onClose()
                }
            }, Modifier.fillMaxWidth(), prominent = true, enabled = !busy && text.trim().length >= 3) { Text(stringResource(R.string.f_send)) }
        }
    }
}

/** Rows for Settings ▸ Other (hook `// [track-f]`): anonymous metrics opt-in (off by default) and id reset. */
@Composable
fun RemoteSettingsRows() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(ctx.metricsOptIn) }
    val done = stringResource(R.string.f_reset_id_done)
    GlassSwitchRow(stringResource(R.string.f_metrics), on, { v -> Remote.setMetrics(ctx, v); on = v }, subtitle = stringResource(R.string.f_metrics_sub))
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (Remote.configured(ctx)) stringResource(R.string.f_reset_id) else stringResource(R.string.f_offline_state), style = Glass.type.footnote, color = Glass.colors.textSecondary, modifier = Modifier.weight(1f))
        if (Remote.configured(ctx)) GlassTextAction(stringResource(R.string.f_reset_id), { Remote.resetInstallId(ctx); Toast.makeText(ctx, done, Toast.LENGTH_SHORT).show() })
    }
}

