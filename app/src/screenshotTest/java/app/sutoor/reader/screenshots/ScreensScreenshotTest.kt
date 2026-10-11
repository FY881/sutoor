package app.sutoor.reader.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sutoor.reader.SutoorApp
import app.sutoor.reader.data.AnnKind
import app.sutoor.reader.data.Annotation
import app.sutoor.reader.data.BookFormat
import app.sutoor.reader.data.ReaderSettings
import app.sutoor.reader.reader.*
import app.sutoor.reader.ui.*
import app.sutoor.reader.ui.glass.GlassBackdrop
import app.sutoor.reader.ui.glass.GlassToolbar
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi screenshots of the main screens (ReadEra structure + Sutoor glass), light & dark.
 * Runs on x86_64 only (GitHub Actions): `gradle -Pscreenshots :app:testDebugUnitTest --tests '*ScreenshotTest*'`.
 * Output: app/build/outputs/roborazzi/<name>.png
 * SDK 30 on purpose: no RenderEffect/RuntimeShader, so the glass renders its documented tinted fallback deterministically.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class ScreensScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val app: SutoorApp get() = RuntimeEnvironment.getApplication() as SutoorApp
    private val themes = listOf("teal", "light")

    // createComposeRule allows one setContent per test: swap the shown screen through state instead.
    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    private fun shot(name: String, content: @Composable () -> Unit) {
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun seed() {
        val r = app.repo
        data class S(val t: String, val a: String, val f: BookFormat, val size: Long, val p: Double, val fav: Boolean = false, val toRead: Boolean = false, val read: Boolean = false, val series: String? = null)
        val items = listOf(
            S("مقدمة ابن خلدون", "ابن خلدون", BookFormat.EPUB, 2_400_000, 0.42, fav = true, series = "كلاسيكيات"),
            S("الأيام", "طه حسين", BookFormat.EPUB, 640_000, 0.9, read = true),
            S("The Call of the Wild", "Jack London", BookFormat.EPUB, 196_000, 0.0, toRead = true),
            S("Anna Karenina", "Leo Tolstoy", BookFormat.PDF, 1_500_000, 0.15),
            S("أولاد حارتنا", "نجيب محفوظ", BookFormat.FB2, 820_000, 0.0, fav = true),
            S("Relativity", "Albert Einstein", BookFormat.PDF, 1_300_000, 0.6, series = "Science"),
        )
        items.forEachIndexed { i, s ->
            val id = r.upsert("key$i", "file:///storage/emulated/0/Books/${s.t}.${s.f.name.lowercase()}", "${s.t}.${s.f.name.lowercase()}", s.f, s.size, "Books")
            r.updateMeta(id, s.t, s.a, null)
            if (s.p > 0) r.saveProgress(id, "{}", s.p)
            if (s.fav) r.setFlag(id, "favorite", true)
            if (s.toRead) r.setFlag(id, "to_read", true)
            if (s.read) r.setFlag(id, "have_read", true)
            if (s.series != null) r.updateDetails(id, s.t, s.a, s.series, 1, "نبذة قصيرة عن الكتاب.", if (s.t.first() in 'A'..'z') "en" else "ar")
        }
        val col = r.createCollection("روايات عربية")
        r.setInCollection(1, col, true); r.setInCollection(5, col, true)
        r.addAnnotation(1, AnnKind.HIGHLIGHT, "{}", "اعلم أن الاجتماع الإنساني ضروري، ويعبّر الحكماء عن هذا بقولهم: الإنسان مدنيّ بالطبع.", "فكرة محورية", 0xFFFFD54F.toInt(), "الباب الأول", 0.1)
        r.addAnnotation(1, AnnKind.BOOKMARK, "{}", null, null, 0, "الباب الثاني", 0.3)
        r.refresh()
    }

    private val actions = LibraryActions(open = {}, pickFile = {}, pickFolder = {}, grantAll = {}, rescan = {})

    @Test fun libraryViews() {
        seed()
        for (t in themes) for (v in listOf("FULL", "BRIEF", "THUMBNAILS", "GRID")) {
            app.prefs.setApp(app.prefs.app.value.copy(appTheme = t, view = v, section = "BOOKS"))
            shot("library_${v.lowercase()}_$t") { SutoorTheme(appTheme = t) { LibraryScreen(actions) } }
        }
    }

    @Test fun drawer() {
        seed()
        for (t in themes) {
            app.prefs.setApp(app.prefs.app.value.copy(appTheme = t, section = "READING_NOW"))
            shot("drawer_$t") { SutoorTheme(appTheme = t) { LibraryScreen(actions, initialDrawerOpen = true) } }
        }
    }

    @Test fun aboutDocument() {
        seed()
        for (t in themes) shot("about_doc_$t") { SutoorTheme(appTheme = t) { AboutDocScreen(1, onBack = {}, onRead = {}, actions = actions) } }
    }

    @Test fun readerWithBars() {
        for (t in themes) shot("reader_bars_$t") { SutoorTheme(appTheme = t) { FakePage(FakeHost()) { ReaderOverlay(it) } } }
        shot("reader_bars_pdf_teal") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost(fixed = true)) { ReaderOverlay(it) } } }
    }

    @Test fun readingSettingsCard() {
        for (t in themes) shot("settings_card_epub_$t") { SutoorTheme(appTheme = t) { FakePage(FakeHost()) { ReaderOverlay(it, initialPanel = ReaderPanel.SETTINGS) } } }
        shot("settings_card_pdf_teal") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost(fixed = true)) { ReaderOverlay(it, initialPanel = ReaderPanel.SETTINGS) } } }
    }

    @Test fun colourModes() {
        for (t in themes) shot("color_modes_$t") { SutoorTheme(appTheme = t) { GlassBackdrop { Column(Modifier.padding(16.dp)) { ColorModesPreview("sepia") {} } } } }
        // each ReadEra mode as an actual page with the footer indicator
        for (m in ReaderThemes.readEra) shot("page_mode_${m.id}") {
            SutoorTheme(appTheme = "teal") { FakePage(FakeHost(controls = false, settings = ReaderSettings(themeId = m.id))) { ReaderOverlay(it) } }
        }
    }

    @Test fun contentsTabs() {
        for (t in themes) for (tab in 0..2) shot("contents_tab${tab}_$t") { SutoorTheme(appTheme = t) { NavScreen(FakeHost(), tab, {}, {}) } }
    }

    @Test fun settingsScreen() {
        for (t in themes) {
            app.prefs.setApp(app.prefs.app.value.copy(appTheme = t))
            shot("settings_root_$t") { SutoorTheme(appTheme = t) { SettingsScreen(onBack = {}) } }
            shot("settings_flipping_$t") { SutoorTheme(appTheme = t) { SettingsScreen(onBack = {}, initialPage = "flip") } }
        }
        shot("settings_scan_teal") { SutoorTheme(appTheme = "teal") { SettingsScreen(onBack = {}, initialPage = "scan") } }
    }

    @Test fun firstRunAndHints() {
        for (step in 0..2) shot("first_run_$step") { SutoorTheme(appTheme = "teal") { FirstRunScreen(false, {}, {}, {}, {}, {}, {}, initialStep = step) } }
        for (step in 0..2) shot("reader_hint_$step") {
            SutoorTheme(appTheme = "teal") { FakePage(FakeHost(controls = false).also { it.ui.hintStep.intValue = step }) { ReaderOverlay(it) } }
        }
    }

    @Test fun classicFlatAndEnglish() {
        seed()
        app.prefs.setApp(app.prefs.app.value.copy(appTheme = "classic", view = "FULL", section = "BOOKS"))
        shot("library_full_classic") { SutoorTheme(appTheme = "classic") { LibraryScreen(actions) } }
        shot("reader_bars_classic") { SutoorTheme(appTheme = "classic") { FakePage(FakeHost()) { ReaderOverlay(it) } } }
    }

    @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    @Test fun englishLtr() {
        seed()
        app.prefs.setApp(app.prefs.app.value.copy(appTheme = "teal", view = "FULL", section = "BOOKS"))
        shot("en_library_full_teal") { SutoorTheme(appTheme = "teal") { LibraryScreen(actions) } }
        shot("en_reader_bars_teal") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost()) { ReaderOverlay(it) } } }
        shot("en_settings_card_teal") { SutoorTheme(appTheme = "teal") { FakePage(FakeHost()) { ReaderOverlay(it, initialPanel = ReaderPanel.SETTINGS) } } }
    }
}

/** A page of text in the current colour mode behind the reader chrome (Readium's WebView isn't available in Robolectric). */
@Composable
fun FakePage(h: FakeHost, overlay: @Composable (FakeHost) -> Unit) {
    val s = h.settings.value
    val t = ReaderThemes.byId(if (h.ui.isFixed.value) s.pdfThemeId else s.themeId)
    Box(Modifier.fillMaxSize().background(Color(t.bg))) {
        Text(
            "اعلم أنّ الاجتماع الإنساني ضروري، ويعبّر الحكماء عن هذا بقولهم: الإنسان مدنيّ بالطبع، أي لا بدّ له من الاجتماع الذي هو المدينة في اصطلاحهم، وهو معنى العمران. ".repeat(8),
            Modifier.padding(horizontal = 22.dp, vertical = 48.dp), color = Color(t.fg), fontSize = 19.sp, lineHeight = 32.sp,
        )
        overlay(h)
    }
}

class FakeHost(fixed: Boolean = false, controls: Boolean = true, settings: ReaderSettings = ReaderSettings()) : ReaderHost {
    override val ui = ReaderUiState().apply {
        ready.value = true
        title.value = "مقدمة ابن خلدون"; author.value = "عبد الرحمن بن خلدون"; chapter.value = "الباب الأول: في العمران البشري"
        this.controls.value = controls
        position.intValue = 15; totalPositions.intValue = 19; progression.value = 0.76
        positionHrefs.value = List(19) { "c${it / 4}.xhtml" }
        ticks.value = listOf(4 / 19f, 8 / 19f, 12 / 19f, 16 / 19f)
        isFixed.value = fixed; isPdf.value = fixed; ttsAvailable.value = !fixed
        canBack.value = true; backPage.intValue = 3
        val links = listOf("المقدمة", "الكتاب الأول", "الباب الأول", "الباب الثاني", "الكتاب الثاني").mapIndexed { i, n -> Link(Url("c$i.xhtml")!!, title = n) }
        toc.value = listOf(0 to links[0], 0 to links[1], 1 to links[2], 1 to links[3], 0 to links[4])
        annotations.value = listOf(
            Annotation(1, 1, AnnKind.HIGHLIGHT, "{}", "الإنسان مدنيّ بالطبع، أي لا بدّ له من الاجتماع.", "فكرة محورية في الكتاب", 0xFFFFD54F.toInt(), 0, "الباب الأول", 0.2),
            Annotation(2, 1, AnnKind.NOTE, "{}", "إنّ المغلوب مولعٌ أبداً بالاقتداء بالغالب.", null, 0xFF81D4FA.toInt(), 0, "الباب الثاني", 0.5),
            Annotation(3, 1, AnnKind.BOOKMARK, "{}", null, null, 0, 0, "الباب الأول", 0.3),
        )
    }
    override val settings = MutableStateFlow(settings)
    override fun updateSettings(f: (ReaderSettings) -> ReaderSettings) { settings.value = f(settings.value) }
    override fun close() {}
    override fun setControls(show: Boolean) { ui.controls.value = show }
    override fun go(link: Link) {}
    override fun go(locator: Locator) {}
    override fun goToProgression(p: Double) {}
    override fun goToPosition(n: Int) {}
    override fun historyBack() {}
    override fun historyForward() {}
    override fun pinHistory() {}
    override fun toggleBookmark() {}
    override fun addBookmark() {}
    override fun toggleDayNight() {}
    override fun saveNote(a: Annotation, note: String?, color: Int?) {}
    override fun deleteAnnotation(a: Annotation) {}
    override fun renameBookmark(a: Annotation, name: String?) {}
    override fun deleteAll(bookmarks: Boolean) {}
    override fun setQuoteColor(a: Annotation, color: Int) {}
    override fun exportNotes() {}
    override fun copyText(t: String) {}
    override fun shareText(t: String) {}
    override fun translate(t: String) {}
    override fun dictionary(t: String) {}
    override fun webSearch(t: String) {}
    override fun search(query: String) {}
    override fun searchStep(delta: Int) {}
    override fun clearSearch() {}
    override fun setOrientation(o: String) {}
    override fun ttsStart() {}
    override fun ttsToggle() {}
    override fun ttsStop() {}
    override fun ttsPrev() {}
    override fun ttsNext() {}
    override fun ttsTimer(minutes: Int) {}
    override fun openGeneralSettings() {}
    override fun openAboutDocument() {}
    override fun shareFile() {}
    override fun moveToTrash() {}
    override fun setFlag(column: String, value: Boolean) {}
    override fun setReview(rating: Int, text: String?) {}
    override fun hintsDone() { ui.hintStep.intValue = -1 }
}
