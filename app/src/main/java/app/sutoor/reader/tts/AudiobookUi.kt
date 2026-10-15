package app.sutoor.reader.tts

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.ui.glass.*

data class AudiobookModel(
    val title: String?,
    val fileNames: List<String>,
    val chapters: List<AudioChapter>,
    val index: Int,
    val positionMs: Long,
    val durationMs: Long,
    val playing: Boolean,
    val speed: Float,
    val recent: List<Pair<String, String>>,
    val linkedTitle: String?,
    val anchors: Int,
    val plus: Boolean,
) {
    /** Current chapter: embedded M4B chapter, else the file. */
    val currentChapter: Int get() = if (chapters.isNotEmpty()) chapters.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0) else index
}

interface AudiobookActions {
    fun pickFiles() {}
    fun pickFolder() {}
    fun openRecent(key: String) {}
    fun toggle() {}
    fun seekBy(ms: Long) {}
    fun seekTo(ms: Long) {}
    fun chapter(i: Int) {}
    fun speed(v: Float) {}
    fun sleep(min: Int) {}
    fun link() {}
    fun addAnchor() {}
    fun openText() {}
    fun jumpToText() {}
    fun plusInfo() {}
}

@Composable
fun AudiobookContent(m: AudiobookModel, a: AudiobookActions) {
    val c = Glass.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton({ a.pickFiles() }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) { Text(stringResource(R.string.d_ab_open_files), maxLines = 1) }
            GlassButton({ a.pickFolder() }, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 10.dp)) { Text(stringResource(R.string.d_ab_open_folder), maxLines = 1) }
        }
        if (m.title == null) {
            Text(stringResource(R.string.d_ab_empty), style = Glass.type.body, color = c.textSecondary, modifier = Modifier.padding(top = 16.dp))
        } else {
            GlassCard(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Text(m.title, style = Glass.type.title3, color = c.text, maxLines = 2)
                val chTitle = if (m.chapters.isNotEmpty()) m.chapters.getOrNull(m.currentChapter)?.title else m.fileNames.getOrNull(m.index)?.substringBeforeLast('.')
                chTitle?.let { Text(it, style = Glass.type.callout, color = c.textSecondary, maxLines = 1) }
                Spacer(Modifier.height(12.dp))
                // Material bidi guidance: media timelines and transport controls are not mirrored — time runs left→right in RTL too.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column {
                        val frac = if (m.durationMs > 0) (m.positionMs.toFloat() / m.durationMs).coerceIn(0f, 1f) else 0f
                        GlassSlider(frac, { a.seekTo((it * m.durationMs).toLong()) }, Modifier.fillMaxWidth())
                        Row {
                            Text(formatDuration(m.positionMs), style = Glass.type.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
                            Text(formatDuration(m.durationMs), style = Glass.type.caption, color = c.textSecondary)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            GlassIconButton({ a.seekBy(-30_000) }, contentDescription = stringResource(R.string.d_ab_back30)) { Icon(Icons.Default.Replay30, null, tint = c.text) }
                            Spacer(Modifier.width(18.dp))
                            GlassIconButton({ a.toggle() }, size = 64.dp, tint = c.accent.copy(alpha = 0.85f)) { Icon(if (m.playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = c.onAccent, modifier = Modifier.size(34.dp)) }
                            Spacer(Modifier.width(18.dp))
                            GlassIconButton({ a.seekBy(30_000) }, contentDescription = stringResource(R.string.d_ab_fwd30)) { Icon(Icons.Default.Forward30, null, tint = c.text) }
                        }
                    }
                }
            }
            SectionTitle(stringResource(R.string.d_speed))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TtsSpeeds.steps.forEach { s -> GlassChip(selected = kotlin.math.abs(s - m.speed) < 0.01f, onClick = { a.speed(s) }, label = TtsSpeeds.label(s)) }
            }
            SectionTitle(stringResource(R.string.d_sleep))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepPresets.forEach { mins -> GlassChip(selected = false, onClick = { a.sleep(mins) }, label = if (mins == 0) stringResource(R.string.d_sleep_off) else stringResource(R.string.d_sleep_min, mins)) }
            }
            SectionTitle(stringResource(R.string.d_ab_chapters))
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                val names = if (m.chapters.isNotEmpty()) m.chapters.map { it.title } else m.fileNames.map { it.substringBeforeLast('.') }
                names.take(200).forEachIndexed { i, n ->
                    val sub = if (m.chapters.isNotEmpty()) formatDuration(m.chapters[i].startMs) else null
                    GlassListRow(n, subtitle = sub, onClick = { a.chapter(i) }, trailing = if (i == m.currentChapter) ({ Text("●", color = c.accent) }) else null)
                }
            }
            // #96 sync with the ebook (Plus, experimental)
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.d_ab_link)); if (!m.plus) PlusBadge(Modifier.padding(start = 8.dp, top = 10.dp))
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text(m.linkedTitle?.let { stringResource(R.string.d_ab_linked, it) } ?: stringResource(R.string.d_ab_sync_note), style = Glass.type.callout, color = c.text)
                if (m.linkedTitle != null) {
                    Text(stringResource(R.string.d_ab_anchors_n, m.anchors), style = Glass.type.caption, color = c.textSecondary)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassChip(selected = false, onClick = { a.addAnchor() }, label = stringResource(R.string.d_ab_anchor))
                        if (m.anchors >= 1) GlassChip(selected = false, onClick = { a.openText() }, label = stringResource(R.string.d_ab_open_text))
                        if (m.anchors >= 1) GlassChip(selected = false, onClick = { a.jumpToText() }, label = "↔")
                    }
                    Text(stringResource(R.string.d_ab_sync_note), style = Glass.type.caption, color = c.textTertiary, modifier = Modifier.padding(top = 6.dp))
                }
                GlassTextAction(stringResource(R.string.d_ab_link), { a.link() })
            }
            if (!m.plus) Text(stringResource(R.string.d_ab_bg_plus), style = Glass.type.caption, color = c.textTertiary, modifier = Modifier.padding(top = 10.dp), textAlign = TextAlign.Start)
        }
        if (m.recent.isNotEmpty()) {
            SectionTitle(stringResource(R.string.d_ab_recent))
            GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
                m.recent.take(8).forEach { (k, t) -> GlassListRow(t, onClick = { a.openRecent(k) }) }
            }
        }
        Spacer(Modifier.height(28.dp))
    }
}
