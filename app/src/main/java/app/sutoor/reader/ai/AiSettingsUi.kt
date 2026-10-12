package app.sutoor.reader.ai

import app.sutoor.reader.library.ui.AField

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.tts.SectionTitle
import app.sutoor.reader.tts.ToggleRow
import app.sutoor.reader.ui.glass.*

data class AiSettingsModel(
    val enabled: Boolean,
    val provider: String,        // proxy | key | offline
    val proxyUrl: String,
    val preset: String,
    val model: String,
    val keyPreview: String?,
    val dialect: String,
    val previouslyDays: Int,
    val used: Int,
    val limit: Int?,
    val plus: Boolean,
    val debugBuild: Boolean,
)

interface AiSettingsActions {
    fun setEnabled(v: Boolean) {}
    fun setProvider(v: String) {}
    fun setProxyUrl(v: String) {}
    fun setPreset(v: String) {}
    fun setModel(v: String) {}
    fun saveKey(v: String) {}
    fun removeKey() {}
    fun getKey() {}
    fun setDialect(v: String) {}
    fun setPreviouslyDays(v: Int) {}
    fun setDebugPlus(v: Boolean) {}
}

/** #106 master switch, provider (proxy stub / own key / on-device), dialect, quota — and the Plus debug toggle. */
@Composable
fun AiSettingsContent(m: AiSettingsModel, a: AiSettingsActions) {
    val c = Glass.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        // Plus (debug source of entitlements until Play Billing is approved)
        SectionTitle(stringResource(R.string.d_plus))
        GlassCard(Modifier.fillMaxWidth()) {
            if (m.debugBuild) ToggleRow(stringResource(R.string.d_plus_debug), m.plus, a::setDebugPlus)
            Text(stringResource(R.string.d_plus_note), style = Glass.type.footnote, color = c.textSecondary)
        }

        SectionTitle(stringResource(R.string.d_ai))
        GlassCard(Modifier.fillMaxWidth()) {
            ToggleRow(stringResource(R.string.d_ai_master), m.enabled, a::setEnabled, subtitle = if (!m.enabled) stringResource(R.string.d_ai_master_off) else null)
            val q = if (m.limit == null) stringResource(R.string.d_ai_quota_unlimited) else stringResource(R.string.d_ai_quota_free, m.used.coerceAtMost(m.limit), m.limit)
            Text(q, style = Glass.type.callout, color = c.accent, modifier = Modifier.padding(top = 4.dp))
        }
        if (!m.enabled) return@Column

        SectionTitle(stringResource(R.string.d_ai_provider))
        val providers = listOf("proxy", "key", "offline")
        GlassSegmented(
            listOf(stringResource(R.string.d_ai_provider_proxy), stringResource(R.string.d_ai_provider_key), stringResource(R.string.d_ai_provider_offline)),
            providers.indexOf(m.provider).coerceAtLeast(0), { a.setProvider(providers[it]) },
        )
        Spacer(Modifier.height(10.dp))
        when (m.provider) {
            "proxy" -> {
                var url by remember(m.proxyUrl) { mutableStateOf(m.proxyUrl) }
                GlassSearchField(url, { url = it }, stringResource(R.string.d_ai_proxy_url), Modifier.fillMaxWidth(), onSearch = { a.setProxyUrl(url) })
                if (m.proxyUrl.isBlank()) Text(stringResource(R.string.d_ai_proxy_pending), style = Glass.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 6.dp))
            }
            "key" -> {
                GlassDropdown(stringResource(R.string.d_ai_preset), AiPresets.byId(m.preset), AiPresets.all, { it.label }, { a.setPreset(it.id) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                var model by remember(m.model) { mutableStateOf(m.model) }
                GlassSearchField(model, { model = it }, stringResource(R.string.d_ai_model), Modifier.fillMaxWidth(), onSearch = { a.setModel(model) })
                Spacer(Modifier.height(8.dp))
                if (m.keyPreview != null) {
                    Text(stringResource(R.string.d_ai_key_saved, m.keyPreview), style = Glass.type.callout, color = c.text)
                    GlassTextAction(stringResource(R.string.d_ai_key_remove), { a.removeKey() })
                } else {
                    var key by remember { mutableStateOf("") }
                    // [integrator] the key is masked while typing (Track A's form field), never shown back in full
                    AField(key, { key = it.trim() }, stringResource(R.string.d_ai_key), Modifier.fillMaxWidth(), password = true, ltr = true)
                    if (key.isNotBlank()) GlassTextAction(stringResource(R.string.d_save), { a.saveKey(key); key = "" })
                    GlassTextAction(stringResource(R.string.d_ai_key_get), { a.getKey() })
                }
            }
        }
        SectionTitle(stringResource(R.string.d_ai_dialect))
        GlassSegmented(listOf(stringResource(R.string.d_ai_msa), stringResource(R.string.d_ai_egy)), if (m.dialect == "egy") 1 else 0, { a.setDialect(if (it == 1) "egy" else "msa") })
        SectionTitle(stringResource(R.string.d_ai_previously))
        Text(stringResource(R.string.d_ai_previously_days, m.previouslyDays), style = Glass.type.footnote, color = c.textSecondary)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2, 3, 7, 14).forEach { d -> GlassChip(selected = m.previouslyDays == d, onClick = { a.setPreviouslyDays(d) }, label = String.format(androidx.compose.ui.platform.LocalConfiguration.current.locales[0], "%d", d)) }
        }
        Text(stringResource(R.string.d_ai_sent_note), style = Glass.type.caption, color = c.textTertiary, modifier = Modifier.padding(top = 16.dp, bottom = 28.dp))
    }
}
