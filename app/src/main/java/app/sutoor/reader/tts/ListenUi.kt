package app.sutoor.reader.tts

import app.sutoor.reader.integration.Gates
import app.sutoor.reader.remote.Flags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.ui.glass.*

/** State of the listening sheet (reader) / listening page (hub). */
data class ListenModel(
    val lang: String,
    val voices: List<VoiceInfo>,
    val defaultVoice: String,
    val bookVoice: String?,          // null = not in a book (hub)
    val bookRate: Float?,            // per-book speed, null = not in a book
    val langSwitch: Boolean,
    val skipNotes: Boolean,
    val skipHeadings: Boolean,
    val sentenceHl: Boolean,
    val background: Boolean,
    val plus: Boolean,
    val sleepEndAt: Long = 0,
    val sleepChapter: Boolean = false,
    val sleepFade: Boolean = true,
    val lexicon: List<LexEntry> = emptyList(),
    val exportProgress: Float? = null,
    val exportResult: String? = null,
    val now: Long = System.currentTimeMillis(),
)

interface ListenActions {
    fun setVoice(name: String, forBook: Boolean) {}
    fun testVoice(name: String) {}
    fun installVoices() {}
    fun setBookRate(rate: Float) {}
    fun setLangSwitch(v: Boolean) {}
    fun setSkipNotes(v: Boolean) {}
    fun setSkipHeadings(v: Boolean) {}
    fun setSentenceHl(v: Boolean) {}
    fun setBackground(v: Boolean) {}
    fun sleep(minutes: Int) {}
    fun sleepEndOfChapter() {}
    fun setFade(v: Boolean) {}
    fun addLex(word: String, say: String) {}
    fun removeLex(word: String) {}
    fun export() {}
    fun cancelExport() {}
    fun plusInfo() {}
}

val sleepPresets = listOf(0, 5, 15, 30, 45, 60, 90)

@Composable
fun qualityLabel(q: Int): String = stringResource(when (VoiceRanker.qualityLabelKey(q)) { 3 -> R.string.d_q3; 2 -> R.string.d_q2; 1 -> R.string.d_q1; else -> R.string.d_q0 })

@Composable
fun ListenContent(m: ListenModel, a: ListenActions, inBook: Boolean, modifier: Modifier = Modifier) {
    val c = Glass.colors
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        if (inBook) {
            SectionTitle(stringResource(R.string.d_sleep))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sleepPresets.forEach { mins ->
                    val on = if (mins == 0) m.sleepEndAt <= 0 && !m.sleepChapter else false
                    GlassChip(selected = on, onClick = { a.sleep(mins) }, label = if (mins == 0) stringResource(R.string.d_sleep_off) else stringResource(R.string.d_sleep_min, mins))
                }
                GlassChip(selected = m.sleepChapter, onClick = { a.sleepEndOfChapter() }, label = stringResource(R.string.d_sleep_chapter))
            }
            if (m.sleepEndAt > m.now) Text(stringResource(R.string.d_sleep_left, formatDuration(m.sleepEndAt - m.now)), style = Glass.type.footnote, color = c.accent, modifier = Modifier.padding(top = 6.dp))
            ToggleRow(stringResource(R.string.d_sleep_fade), m.sleepFade, a::setFade)
            m.bookRate?.let { r ->
                SectionTitle(stringResource(R.string.d_book_speed_set))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TtsSpeeds.steps.forEach { s -> GlassChip(selected = kotlin.math.abs(s - r) < 0.01f, onClick = { a.setBookRate(s) }, label = TtsSpeeds.label(s)) }
                }
            }
        }
        SectionTitle(stringResource(R.string.d_voices_installed, java.util.Locale.forLanguageTag(m.lang).getDisplayLanguage(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]).ifBlank { m.lang }))
        if (m.voices.isEmpty()) Text(stringResource(R.string.d_no_voices), style = Glass.type.body, color = c.textSecondary)
        val selected = if (inBook) (m.bookVoice?.ifBlank { null } ?: m.defaultVoice) else m.defaultVoice
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 4.dp)) {
            VoiceRow(stringResource(R.string.d_voice_default), null, selected.isBlank(), onClick = { a.setVoice("", inBook) }, onTest = null)
            val ui = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
            m.voices.take(12).forEachIndexed { i, v ->
                val title = java.util.Locale.forLanguageTag(v.locale).getDisplayName(ui).ifBlank { v.locale } + " · " + (i + 1)
                val sub = buildString {
                    append(qualityLabel(v.quality))
                    if (v.networkRequired) { append(" · "); append(stringResource(R.string.d_voice_network)) }
                    append(" · "); append(v.name)
                }
                VoiceRow(title, sub, v.name == selected, onClick = { a.setVoice(v.name, inBook) }, onTest = { a.testVoice(v.name) })
            }
        }
        if (m.voices.none { VoiceRanker.qualityLabelKey(it.quality) >= 2 && !it.networkRequired }) {
            Text(stringResource(R.string.d_voice_install_hint), style = Glass.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
        }
        if (Gates.on(Flags.TTS_VOICES)) GlassTextAction(stringResource(R.string.d_voice_install), { a.installVoices() }) // [integrator] Track F kill switch

        SectionTitle(stringResource(R.string.d_listen))
        ToggleRow(stringResource(R.string.d_lang_switch), m.langSwitch, a::setLangSwitch)
        ToggleRow(stringResource(R.string.d_skip_notes), m.skipNotes, a::setSkipNotes)
        ToggleRow(stringResource(R.string.d_skip_headings), m.skipHeadings, a::setSkipHeadings)
        ToggleRow(stringResource(R.string.d_sentence_hl), m.sentenceHl, a::setSentenceHl)
        ToggleRow(stringResource(R.string.d_background), m.background && m.plus, { if (m.plus) a.setBackground(it) else a.plusInfo() }, badge = !m.plus)
        if (!m.plus) Text(stringResource(R.string.d_background_free), style = Glass.type.footnote, color = c.textSecondary)

        LexiconEditor(m.lexicon, a)

        if (inBook) {
            SectionTitle(stringResource(R.string.d_export) + if (!m.plus) " · " + stringResource(R.string.d_plus_badge) else "")
            Text(stringResource(R.string.d_export_desc), style = Glass.type.footnote, color = c.textSecondary)
            Spacer(Modifier.height(8.dp))
            when {
                m.exportProgress != null -> {
                    Text(stringResource(R.string.d_export_working, (m.exportProgress * 100).toInt()), style = Glass.type.callout, color = c.text)
                    Spacer(Modifier.height(6.dp)); GlassProgress(m.exportProgress, Modifier.fillMaxWidth())
                    GlassTextAction(stringResource(R.string.d_export_cancel), { a.cancelExport() })
                }
                else -> {
                    m.exportResult?.let { Text(it, style = Glass.type.footnote, color = c.accent, modifier = Modifier.padding(bottom = 6.dp)) }
                    GlassButton({ if (m.plus) a.export() else a.plusInfo() }) { Text(stringResource(R.string.d_export)) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun SectionTitle(t: String) {
    Text(t, style = Glass.type.headline, color = Glass.colors.text, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, badge: Boolean = false, subtitle: String? = null) {
    val c = Glass.colors
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = Glass.type.body, color = c.text, modifier = Modifier.weight(1f, fill = false))
                if (badge) PlusBadge(Modifier.padding(start = 6.dp))
            }
            subtitle?.let { Text(it, style = Glass.type.footnote, color = c.textSecondary) }
        }
        Spacer(Modifier.width(10.dp))
        GlassToggle(checked, onChange)
    }
}

@Composable
fun PlusBadge(modifier: Modifier = Modifier) {
    val c = Glass.colors
    Text(stringResource(R.string.d_plus_badge), style = Glass.type.caption, color = c.onAccent,
        modifier = modifier.clip(RoundedCornerShape(50)).background(c.accent).padding(horizontal = 7.dp, vertical = 2.dp))
}

@Composable
private fun VoiceRow(title: String, sub: String?, selected: Boolean, onClick: () -> Unit, onTest: (() -> Unit)?) {
    val c = Glass.colors
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(50)).background(if (selected) c.accent else c.tintThin))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Glass.type.callout, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub?.let { Text(it, style = Glass.type.caption, color = c.textSecondary, maxLines = 1) }
        }
        onTest?.let { GlassTextAction(stringResource(R.string.d_voice_test), it) }
    }
}

@Composable
private fun LexiconEditor(entries: List<LexEntry>, a: ListenActions) {
    val c = Glass.colors
    var word by remember { mutableStateOf("") }
    var say by remember { mutableStateOf("") }
    SectionTitle(stringResource(R.string.d_lexicon))
    Text(stringResource(R.string.d_lexicon_hint), style = Glass.type.footnote, color = c.textSecondary)
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassSearchField(word, { word = it }, stringResource(R.string.d_lexicon_word), Modifier.weight(1f))
        GlassSearchField(say, { say = it }, stringResource(R.string.d_lexicon_say), Modifier.weight(1f))
    }
    GlassTextAction(stringResource(R.string.d_lexicon_add), { if (word.isNotBlank() && say.isNotBlank()) { a.addLex(word.trim(), say.trim()); word = ""; say = "" } })
    if (entries.isEmpty()) Text(stringResource(R.string.d_lexicon_empty), style = Glass.type.footnote, color = c.textTertiary)
    entries.take(50).forEach { e ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${e.word}  ←  ${e.say}", style = Glass.type.callout, color = c.text, modifier = Modifier.weight(1f))
            Icon(Icons.Default.Close, stringResource(R.string.d_close), tint = c.textSecondary, modifier = Modifier.size(20.dp).clickable { a.removeLex(e.word) })
        }
    }
}
