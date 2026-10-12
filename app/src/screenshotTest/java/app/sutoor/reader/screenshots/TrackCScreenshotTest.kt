package app.sutoor.reader.screenshots

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.SutoorApp
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.i18n.*
import app.sutoor.reader.reader.ReaderPanel
import app.sutoor.reader.reader.ReaderOverlay
import app.sutoor.reader.ui.*
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassBackdrop
import app.sutoor.reader.ui.glass.GlassCard
import app.sutoor.reader.ui.glass.GlassSectionTitle
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.util.Locale

/**
 * Track C (languages): the 17-language UI in several locales incl. all 5 RTL ones, the language page (Auto + native
 * names, digits, calendar, Arabic reading options), per-book language controls and the Arabic text tools.
 * Output: app/build/outputs/roborazzi/c_<locale>_<screen>.png
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackCScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val app: SutoorApp get() = RuntimeEnvironment.getApplication() as SutoorApp
    private val actions = LibraryActions(open = {}, pickFile = {}, pickFolder = {}, grantAll = {}, rescan = {})
    private val day = LocalDate.of(2026, 3, 1) // 12 Ramadan 1447

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent(content)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/c_$name.png")
    }

    private fun seed() {
        val r = app.repo
        listOf(
            Triple("مقدمة ابن خلدون", "ابن خلدون", 0.42), Triple("The Call of the Wild", "Jack London", 0.0),
            Triple("دیوان حافظ", "حافظ شیرازی", 0.2), Triple("ספר הדקדוק", "אברהם", 0.6), Triple("طه حسين: الأيام", "طه حسين", 0.9),
        ).forEachIndexed { i, (t, a, p) ->
            val id = r.upsert("key$i", "file:///storage/emulated/0/Books/$t.epub", "$t.epub", BookFormat.EPUB, 600_000L + i * 1000, "Books")
            r.updateMeta(id, t, a, null)
            if (p > 0) r.saveProgress(id, "{}", p)
        }
        r.refresh()
    }

    private fun library(tag: String) {
        seed()
        app.prefs.setApp(app.prefs.app.value.copy(appTheme = "teal", view = "FULL", section = "BOOKS"))
        shot("${tag}_library") { SutoorTheme(appTheme = "teal") { LibraryScreen(actions) } }
    }

    private fun settings(tag: String, page: String = "root") {
        app.prefs.setApp(app.prefs.app.value.copy(appTheme = "teal"))
        shot("${tag}_settings_$page") { SutoorTheme(appTheme = "teal") { SettingsScreen(onBack = {}, initialPage = page) } }
    }

    /** The whole language page on a tall canvas (list, digits, calendar, Arabic options). */
    private fun languagePage(tag: String, current: String = "auto") {
        shot("${tag}_language_page") {
            SutoorTheme(appTheme = "teal") { GlassBackdrop { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { LanguagePage(current, {}, today = day, showLearning = true) } } }
        }
    }

    // ---- RTL ----
    @Test fun arabic() { languagePage("ar") }

    @Config(qualifiers = "ar-w411dp-h2600dp-mdpi")
    @Test fun arabicTall() { languagePage("ar_tall") }

    @Config(qualifiers = "ur-w411dp-h891dp-xxhdpi")
    @Test fun urdu() { library("ur"); }

    @Config(qualifiers = "ur-w411dp-h891dp-xxhdpi")
    @Test fun urduSettings() { settings("ur") }

    @Config(qualifiers = "iw-w411dp-h891dp-xxhdpi")
    @Test fun hebrew() { library("he") }

    @Config(qualifiers = "iw-w411dp-h891dp-xxhdpi")
    @Test fun hebrewAboutDoc() { seed(); shot("he_about_doc") { SutoorTheme(appTheme = "teal") { AboutDocScreen(4, onBack = {}, onRead = {}, actions = actions) } } }

    @Config(qualifiers = "b+ckb-w411dp-h891dp-xxhdpi")
    @Test fun sorani() { library("ckb") }

    @Config(qualifiers = "b+ckb-w411dp-h891dp-xxhdpi")
    @Test fun soraniReaderCard() { shot("ckb_reader_settings_card") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost()) { ReaderOverlay(it, initialPanel = ReaderPanel.SETTINGS) } } } }

    @Config(qualifiers = "fa-w411dp-h891dp-xxhdpi")
    @Test fun persianReaderDigits() { shot("fa_reader_bars") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost()) { ReaderOverlay(it) } } } }

    @Config(qualifiers = "fa-w411dp-h2600dp-mdpi")
    @Test fun persianLanguagePage() { languagePage("fa_tall", "fa") }

    // ---- LTR ----
    @Config(qualifiers = "en-w411dp-h2600dp-mdpi")
    @Test fun englishLanguagePage() { languagePage("en_tall", "en") }

    @Config(qualifiers = "fr-w411dp-h891dp-xxhdpi")
    @Test fun french() { library("fr") }

    @Config(qualifiers = "ja-w411dp-h891dp-xxhdpi")
    @Test fun japanese() { settings("ja") }

    @Config(qualifiers = "hi-w411dp-h891dp-xxhdpi")
    @Test fun hindi() { library("hi") }

    @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
    @Test fun russian() { settings("ru") }

    @Config(qualifiers = "de-w411dp-h891dp-xxhdpi")
    @Test fun germanReader() { shot("de_reader_settings_card") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost()) { ReaderOverlay(it, initialPanel = ReaderPanel.SETTINGS) } } } }

    /** Arabic text tools rendered by the same Kotlin functions the reader uses: diacritics modes, root/pattern, dates, digits. */
    @Config(qualifiers = "ar-w411dp-h1400dp-xhdpi")
    @Test fun arabicTools() {
        val v = "وَقَالَ الشَّاعِرُ: كُتِبَ الدَّرْسُ عَلَى السَّبُّورَةِ"
        shot("ar_text_tools") {
            SutoorTheme(appTheme = "teal") {
                GlassBackdrop {
                    Column(Modifier.padding(16.dp)) {
                        val c = Glass.colors
                        @Composable fun row(label: String, value: String) = GlassCard(Modifier.fillMaxWidth().padding(vertical = 4.dp), padding = PaddingValues(12.dp)) {
                            Text(label, style = Glass.type.footnote, color = c.textSecondary); Text(value, fontSize = 22.sp, color = c.text)
                        }
                        GlassSectionTitle("التشكيل")
                        row("إظهار", v); row("خفيف", ArabicText.lightDiacritics(v)); row("إخفاء", ArabicText.stripDiacritics(v))
                        GlassSectionTitle("الجذر والوزن")
                        listOf("يكتبون", "مكتوب", "المدرسة", "استخراج").forEach { w -> row(w, "${ArabicMorph.root(w) ?: "—"} · ${ArabicMorph.pattern(w) ?: "—"}") }
                        GlassSectionTitle("التقاويم والأرقام")
                        row("هجري", Calendars.format(day, CalendarStyle.HIJRI, Locale("ar", "EG")))
                        row("ميلادي + هجري", Calendars.format(day, CalendarStyle.BOTH, Locale("ar", "EG")))
                        row("فارسی", Calendars.format(day, CalendarStyle.PERSIAN, Locale("fa")))
                        row("English", Calendars.format(day, CalendarStyle.BOTH, Locale.ENGLISH))
                        row("٠١٢ · ۰۱۲ · 012", listOf(NumeralStyle.ARABIC_INDIC, NumeralStyle.PERSIAN, NumeralStyle.LATIN).joinToString("  ·  ") { Numerals.apply("صفحة 128 من 342 — 37%", it) })
                        GlassSectionTitle("مراجع الآيات")
                        Quran.findRefs("قال تعالى (البقرة: 255) وفي [آل عمران: ١٩] و(2:286)").forEach { (_, r) -> row(r.surahMeta.name, "${r.surah}:${r.from}" + if (r.to > r.from) "-${r.to}" else "") }
                    }
                }
            }
        }
    }
}
