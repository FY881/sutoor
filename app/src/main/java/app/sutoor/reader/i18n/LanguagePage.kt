package app.sutoor.reader.i18n

import app.sutoor.reader.plus.Plus
import app.sutoor.reader.plus.PlusFeature

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.sutoor.reader.BuildConfig
import app.sutoor.reader.R
import app.sutoor.reader.ui.RadioRow
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassCard
import app.sutoor.reader.ui.glass.GlassSectionTitle
import app.sutoor.reader.ui.glass.GlassSwitchRow
import java.time.LocalDate
import java.util.Locale

/**
 * Settings › Language (#75, #61, #80): "Automatic" + the 17 UI languages, each written in its own script and direction
 * with its name in the current UI language underneath; then digits and calendar with a live preview of today.
 * Debug builds add the pseudo-locales en-XA (accented, long) and ar-XB (mirrored) to catch hard-coded text and RTL bugs.
 */
@Composable
fun LanguagePage(current: String, onPick: (String) -> Unit, prefs: I18nPrefs = I18nPrefs.of(LocalContext.current), today: LocalDate = LocalDate.now(), showLearning: Boolean = true) {
    val c = Glass.colors
    val ctx = LocalContext.current
    val uiLocale = ctx.resources.configuration.locales[0]
    val system = remember { android.content.res.Resources.getSystem().configuration.locales[0] }
    val s by prefs.settings.collectAsState()
    Column {
        GlassSectionTitle(stringResource(R.string.c_app_language))
        Card {
            LangRow(stringResource(R.string.c_lang_auto), stringResource(R.string.c_lang_auto_sub, UiLanguages.forLocale(system).native), current == UiLanguages.AUTO, false) { onPick(UiLanguages.AUTO) }
            UiLanguages.all.forEach { l ->
                val shown = Locale.forLanguageTag(l.tag).getDisplayName(uiLocale)
                val sub = when { shown.equals(l.native, true) -> null; shown.isBlank() || shown.equals(l.tag, true) -> l.english; else -> shown }
                LangRow(l.native, sub, UiLanguages.normalize(current) == l.tag, l.rtl) { onPick(l.tag) }
            }
        }
        if (BuildConfig.DEBUG) {
            GlassSectionTitle(stringResource(R.string.c_pseudo_title))
            Card {
                LangRow("[Ṕšéûðö Éñĝļîšħ]", "en-XA", current == "en-XA", false) { onPick("en-XA") }
                LangRow("ar-XB", "Bidi / mirrored", current == "ar-XB", false) { onPick("ar-XB") }
            }
        }
        GlassSectionTitle(stringResource(R.string.c_numerals))
        Card {
            listOf(NumeralStyle.AUTO to R.string.c_num_auto, NumeralStyle.ARABIC_INDIC to R.string.c_num_arabic, NumeralStyle.PERSIAN to R.string.c_num_persian, NumeralStyle.LATIN to R.string.c_num_latin).forEach { (k, l) ->
                RadioRow(stringResource(l), s.numerals == k) { prefs.update { it.copy(numerals = k) } }
            }
        }
        GlassSectionTitle(stringResource(R.string.c_calendar))
        Card {
            listOf(CalendarStyle.AUTO to R.string.c_cal_auto, CalendarStyle.GREGORIAN to R.string.c_cal_gregorian, CalendarStyle.HIJRI to R.string.c_cal_hijri, CalendarStyle.PERSIAN to R.string.c_cal_persian, CalendarStyle.BOTH to R.string.c_cal_both).forEach { (k, l) ->
                RadioRow(stringResource(l), s.calendar == k) { prefs.update { it.copy(calendar = k) } }
            }
            Text(stringResource(R.string.c_today_is, Calendars.format(today, s.calendar, uiLocale, s.numerals, s.hijriOffset)), style = Glass.type.footnote, color = c.textSecondary, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 6.dp))
        }
        GlassSectionTitle(stringResource(R.string.c_arabic_reading))
        Card {
            Text(stringResource(R.string.c_diacritics), style = Glass.type.footnote, color = c.textSecondary, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
            listOf(DiacriticsMode.SHOW to R.string.c_diac_show, DiacriticsMode.LIGHT to R.string.c_diac_light, DiacriticsMode.HIDE to R.string.c_diac_hide).forEach { (k, l) ->
                // [integrator] #59 light diacritics is Plus (Track D entitlements)
                val locked = k == DiacriticsMode.LIGHT && !Plus.of(ctx).has(PlusFeature.LIGHT_DIACRITICS)
                RadioRow(stringResource(l) + if (locked) " · " + stringResource(R.string.d_plus_badge) else "", s.diacritics == k) {
                    if (locked) android.widget.Toast.makeText(ctx, R.string.d_plus_only, android.widget.Toast.LENGTH_SHORT).show() else prefs.update { it.copy(diacritics = k) }
                }
            }
            GlassSwitchRow(stringResource(R.string.c_kashida), s.kashida, { v -> prefs.update { it.copy(kashida = v) } })
            GlassSwitchRow(stringResource(R.string.c_bidi), s.bidiAuto, { v -> prefs.update { it.copy(bidiAuto = v) } })
            GlassSwitchRow(stringResource(R.string.c_poetry), s.poetry, { v -> prefs.update { it.copy(poetry = v) } })
            GlassSwitchRow(stringResource(R.string.c_quran), s.quranProtect, { v -> prefs.update { it.copy(quranProtect = v) } }, subtitle = stringResource(R.string.c_quran_sub))
            GlassSwitchRow(stringResource(R.string.c_verse_links), s.verseLinks, { v -> prefs.update { it.copy(verseLinks = v) } })
            GlassSwitchRow(stringResource(R.string.c_hyphenation), s.hyphenation, { v -> prefs.update { it.copy(hyphenation = v) } }, subtitle = stringResource(R.string.c_hyphenation_sub))
        }
        if (showLearning) LearningSection()
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) =
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), elevation = 2.dp, shape = RoundedCornerShape(16.dp), padding = PaddingValues(horizontal = 14.dp, vertical = 8.dp), content = content)

@Composable
private fun LangRow(native: String, sub: String?, selected: Boolean, rtl: Boolean, onClick: () -> Unit) {
    val c = Glass.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            // Each name keeps its own direction, so «עברית» or «اردو» reads correctly inside an English list and vice versa.
            Text(native, style = Glass.type.body.merge(TextStyle(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr)), color = c.text)
            sub?.let { Text(it, style = Glass.type.footnote, color = c.textSecondary) }
        }
        if (selected) Icon(Icons.Default.Check, null, tint = c.accent, modifier = Modifier.size(20.dp))
    }
}
