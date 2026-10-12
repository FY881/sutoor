package app.sutoor.reader.i18n

import app.sutoor.reader.plus.Plus
import app.sutoor.reader.plus.PlusFeature

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.sutoor.reader.R
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassCard
import java.util.Locale

/**
 * Per-book language controls on the About-document screen: #76 direction (auto / RTL / LTR / vertical — overrides
 * wrong publisher metadata), #58 diacritics for this book, and #79 the detected language.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BookLanguageSection(bookKey: String, declaredLang: String?) {
    val ctx = LocalContext.current
    val c = Glass.colors
    val p = remember { I18nPrefs.of(ctx) }
    var dir by remember(bookKey) { mutableStateOf(p.bookDirection(bookKey)) }
    var diac by remember(bookKey) { mutableStateOf(p.bookDiacritics(bookKey)) }
    val lang = p.bookLanguage(bookKey) ?: declaredLang
    val ui = ctx.resources.configuration.locales[0]
    GlassCard(Modifier.fillMaxWidth(), elevation = 2.dp, shape = RoundedCornerShape(16.dp), padding = PaddingValues(14.dp)) {
        lang?.let {
            val name = Locale.forLanguageTag(it).getDisplayName(ui).ifBlank { it }
            Text(stringResource(R.string.c_detected, name), style = Glass.type.footnote, color = c.textSecondary)
        }
        Text(stringResource(R.string.c_text_direction), style = Glass.type.headline, color = c.text, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(TextDir.AUTO to R.string.c_dir_auto, TextDir.RTL to R.string.c_dir_rtl, TextDir.LTR to R.string.c_dir_ltr, TextDir.VERTICAL to R.string.c_dir_vertical).forEach { (k, l) ->
                FilterChip(dir == k, { dir = k; p.setBookDirection(bookKey, k) }, { Text(stringResource(l)) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(alpha = 0.22f)))
            }
        }
        if (lang == null || UiLanguages.isRtlLanguage(lang)) {
            Text(stringResource(R.string.c_diacritics), style = Glass.type.headline, color = c.text, modifier = Modifier.padding(top = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(DiacriticsMode.SHOW to R.string.c_diac_show, DiacriticsMode.LIGHT to R.string.c_diac_light, DiacriticsMode.HIDE to R.string.c_diac_hide).forEach { (k, l) ->
                    val locked = k == DiacriticsMode.LIGHT && !Plus.of(ctx).has(PlusFeature.LIGHT_DIACRITICS) // [integrator] #59 Plus
                    FilterChip(diac == k, { if (locked) android.widget.Toast.makeText(ctx, R.string.d_plus_only, android.widget.Toast.LENGTH_SHORT).show() else { diac = if (diac == k) null else k; p.setBookDiacritics(bookKey, diac) } }, { Text(stringResource(l) + if (locked) " · " + stringResource(R.string.d_plus_badge) else "") }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(alpha = 0.22f)))
                }
            }
        }
    }
}
