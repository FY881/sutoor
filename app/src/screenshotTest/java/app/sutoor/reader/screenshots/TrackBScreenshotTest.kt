package app.sutoor.reader.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.sutoor.reader.data.Annotation
import app.sutoor.reader.data.ReaderSettings
import app.sutoor.reader.reader.ReaderHost
import app.sutoor.reader.reader.ReaderOverlay
import app.sutoor.reader.reader.ReaderPanel
import app.sutoor.reader.reader.b.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassBackdrop
import app.sutoor.reader.ui.glass.glass
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Track B screenshots: Sutoor tools sheet (4 pages), comfort overlays (ruler, warm light), auto-scroll / PDF selection /
 * pen bars, footnote, export, password, Plus and quote-card dialogs, quote-card templates, thumbnails, mobile view,
 * the PDF settings card with the Sutoor engine, and the reader at 200 % font scale. Arabic RTL first, plus English.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackBScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    private fun set(name: String, content: @Composable () -> Unit) {
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        compose.waitForIdle()
    }
    private fun sheetShot(name: String, h: BHost, page: BPage, theme: String) { h.readerB.b.sheetPage.value = page; shot(name) { SutoorTheme(appTheme = theme) { Sheet(h, page) } } }
    private fun shot(name: String, content: @Composable () -> Unit) { set(name, content); compose.onRoot().captureRoboImage("build/outputs/roborazzi/b_$name.png") }
    /** Dialog windows: drive the clock by hand (no waitForIdle, which can time out with dialog windows) and capture every window. */
    private fun screen(name: String, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        repeat(8) { compose.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        captureScreenRoboImage("build/outputs/roborazzi/b_$name.png")
    }

    private fun host(fixed: Boolean = false, controls: Boolean = false, rs: ReaderSettings = ReaderSettings(), bs: ReaderBSettings = ReaderBSettings(), plus: Boolean = true): Pair<BHost, FakeReaderB> {
        val rb = FakeReaderB(bs, plus)
        return BHost(FakeHost(fixed = fixed, controls = controls, settings = rs), rb) to rb
    }

    @Composable private fun Sheet(h: BHost, page: BPage) {
        GlassBackdrop {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 24.dp).glass(tint = Glass.colors.tintStrong)) {
                ToolsSheet(h.readerB, h, inline = true)
            }
        }
    }

    @Test fun toolsSheet() {
        for (t in listOf("teal", "light")) for (p in BPage.entries) {
            val (h, _) = host(fixed = p == BPage.PDF || p == BPage.ROOT, bs = ReaderBSettings(ruler = true, warm = "schedule", warmSun = false, letterSpacing = 0.1, wordSpacing = 0.2, safePalette = p == BPage.NOTES))
            h.readerB.b.pdfEngine.value = true; h.readerB.b.pdfPages.intValue = 240
            h.readerB.b.userFonts.value = listOf("Thuluth.ttf", "Ruqaa.otf")
            sheetShot("sheet_${p.name.lowercase()}_$t", h, p, t)
        }
    }

    @Test fun comfortOverlays() {
        val (h1, _) = host(bs = ReaderBSettings(ruler = true, rulerLines = 2, rulerY = 0.4f))
        shot("ruler") { SutoorTheme(appTheme = "teal") { FakePage(h1.base) { ReaderOverlay(h1) } } }
        val (h2, rb2) = host(bs = ReaderBSettings(warm = "on", warmStrength = 0.4f))
        rb2.warm = 0.4f
        shot("warm_light") { SutoorTheme(appTheme = "teal") { FakePage(h2.base) { ReaderOverlay(h2) } } }
        val (h3, _) = host(rs = ReaderSettings(themeId = "night"), bs = ReaderBSettings(highContrast = true, ruler = true, rulerLines = 3, rulerY = 0.6f))
        shot("ruler_night") { SutoorTheme(appTheme = "teal") { FakePage(h3.base) { ReaderOverlay(h3) } } }
    }

    @Test fun bars() {
        val (h, rb) = host()
        rb.b.autoScroll.value = true
        shot("autoscroll_bar") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
        val (hp, rp) = host(fixed = true)
        rp.b.pdfEngine.value = true; rp.b.pdfTextHit.value = "الإنسان مدنيّ بالطبع، أي لا بدّ له من الاجتماع الذي هو المدينة في اصطلاحهم"
        shot("pdf_selection_bar") { SutoorTheme(appTheme = "teal") { FakePage(hp.base) { ReaderOverlay(hp) } } }
        val (hi, ri) = host(fixed = true)
        ri.b.pdfEngine.value = true; ri.b.inkMode.value = true; ri.b.inkUnsaved.intValue = 2
        shot("ink_bar") { SutoorTheme(appTheme = "light") { FakePage(hi.base) { ReaderOverlay(hi) } } }
        val (hb, rbb) = host(fixed = true)
        rbb.b.busy.value = "OCR: صفحة 3 من 10"
        shot("busy") { SutoorTheme(appTheme = "teal") { FakePage(hb.base) { ReaderOverlay(hb) } } }
    }

    @Test fun pdfSettingsCardWithEngine() {
        val (h, rb) = host(fixed = true, controls = true, rs = ReaderSettings(pdfSmartCrop = true, pdfTwoPages = true))
        rb.b.pdfEngine.value = true
        shot("settings_card_pdf_engine") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h, initialPanel = ReaderPanel.SETTINGS) } } }
        val (h2, _) = host(fixed = false, controls = true)
        h2.readerB.b.userFonts.value = listOf("Thuluth.ttf")
        shot("settings_card_epub_tools") { SutoorTheme(appTheme = "light") { FakePage(h2.base) { ReaderOverlay(h2, initialPanel = ReaderPanel.SETTINGS) } } }
        val (h3, r3) = host(fixed = true, controls = true)
        r3.b.pdfEngine.value = true
        shot("reader_bars_pdf_engine") { SutoorTheme(appTheme = "teal") { FakePage(h3.base) { ReaderOverlay(h3) } } }
    }

    private fun dialog(name: String, theme: String = "teal", prep: (BHost, FakeReaderB) -> Unit) {
        val (h, rb) = host(); prep(h, rb)
        screen(name) { SutoorTheme(appTheme = theme) { FakePage(h.base) { ReaderOverlay(h) } } }
    }

    @Test fun dialogFootnote() = dialog("footnote") { _, rb -> rb.b.footnote.value = "١٢- انظر: ابن خلدون، المقدمة، الفصل الأول من الكتاب الأول، في العمران البشري على الجملة.\n\nوهذه حاشية ثانية للتجربة." }
    @Test fun dialogExport() = dialog("export") { _, rb -> rb.b.exportOpen.value = true }
    // Dialogs holding text fields never go idle under Robolectric: their bodies are captured inline in a glass card.
    @Composable private fun Card(title: Int, body: @Composable () -> Unit) {
        GlassBackdrop {
            Column(Modifier.fillMaxWidth().padding(24.dp).statusBarsPadding().glass(tint = Glass.colors.tintStrong).padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(title), style = Glass.type.title3, color = Glass.colors.text)
                body()
            }
        }
    }
    @Test fun dialogPassword() {
        for (t in listOf("teal", "light")) shot("password_$t") { SutoorTheme(appTheme = t) { Card(app.sutoor.reader.R.string.b_pdf_password) { PasswordBody(PasswordRequest("كتاب محمي.pdf", wrong = true) { _, _ -> }, "secret", {}, true, {}) } } }
    }
    @Test fun dialogPlus() = dialog("plus_prompt") { _, rb -> rb.b.plusPrompt.value = "التفاف الورق" }
    @Test fun dialogCamera() {
        shot("camera_quote") { SutoorTheme(appTheme = "teal") { Card(app.sutoor.reader.R.string.b_camera_quote) { CameraQuoteBody("العلم في الصغر كالنقش على الحجر، والعلم في الكبر كالكتابة على الماء.", {}, "", {}) } } }
    }
    @Test fun dialogQuoteCard() = dialog("quote_card_dialog") { h, rb -> rb.b.quoteCard.value = h.ui.annotations.value.first() }
    @Test fun dialogQuoteExtras() = dialog("quote_actions_extras") { h, _ -> h.ui.quote.value = h.ui.annotations.value.first() }

    @Test fun quoteCardTemplates() {
        val ctx = RuntimeEnvironment.getApplication()
        for (t in QuoteCard.templates) {
            QuoteCard.render(ctx, t, "اعلم أنّ الاجتماع الإنساني ضروري، ويعبّر الحكماء عن هذا بقولهم: الإنسان مدنيّ بالطبع.", "مقدمة ابن خلدون", "ابن خلدون", 540)
                .captureRoboImage("build/outputs/roborazzi/b_quote_card_${t.id}.png")
        }
        QuoteCard.render(ctx, QuoteCard.templates[1], "So we beat on, boats against the current, borne back ceaselessly into the past.", "The Great Gatsby", "F. Scott Fitzgerald", 540)
            .captureRoboImage("build/outputs/roborazzi/b_quote_card_en.png")
    }

    @Test fun thumbnailsAndReflow() {
        val (h, rb) = host(fixed = true)
        rb.b.pdfEngine.value = true; rb.b.pdfPages.intValue = 18; rb.b.pdfPage.intValue = 4; rb.b.thumbnails.value = true
        screen("thumbnails") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
        rb.b.thumbnails.value = false; rb.b.reflow.value = true
        rb.b.reflowPages.value = listOf(
            ReflowPage(4, listOf("اعلم أن الاجتماع الإنساني ضروري، ويعبّر الحكماء عن هذا بقولهم: الإنسان مدني بالطبع، أي لا بدّ له من الاجتماع الذي هو المدينة في اصطلاحهم.", "وهو معنى العمران. وبيانه أن الله سبحانه خلق الإنسان وركّبه على صورة لا يصح حياتها وبقاؤها إلا بالغذاء."), "pdf"),
            ReflowPage(5, listOf("وهداه إلى التماسه بفطرته وبما ركّب فيه من القدرة على تحصيله، إلا أن قدرة الواحد من البشر قاصرة عن تحصيل حاجته من ذلك الغذاء."), "ocr"),
        )
        screen("mobile_view") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
    }

    @Test fun fontScale200() {
        RuntimeEnvironment.setFontScale(2f)
        val (h, _) = host(controls = true)
        shot("font200_reader_bars") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
        shot("font200_settings_card") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h, initialPanel = ReaderPanel.SETTINGS) } } }
        val (h2, _) = host(fixed = true)
        h2.readerB.b.pdfEngine.value = true
        sheetShot("font200_sheet_access", h2, BPage.ACCESS, "teal")
        RuntimeEnvironment.setFontScale(1f)
    }

    @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    @Test fun englishLtr() {
        for (p in listOf(BPage.ROOT, BPage.READING, BPage.PDF, BPage.ACCESS)) {
            val (h, _) = host(fixed = true)
            h.readerB.b.pdfEngine.value = true
            sheetShot("en_sheet_${p.name.lowercase()}", h, p, "teal")
        }
        val (h, rb) = host(fixed = true)
        rb.b.pdfEngine.value = true; rb.b.pdfTextHit.value = "Happy families are all alike; every unhappy family is unhappy in its own way."
        shot("en_pdf_selection_bar") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
    }

    @Config(qualifiers = "ar-w891dp-h411dp-xxhdpi")
    @Test fun landscapeRuler() {
        val (h, _) = host(bs = ReaderBSettings(ruler = true, rulerLines = 1, rulerY = 0.5f))
        shot("landscape_ruler") { SutoorTheme(appTheme = "teal") { FakePage(h.base) { ReaderOverlay(h) } } }
    }
}

/** FakeHost from the shared screenshot test, plus Track B. */
class BHost(val base: FakeHost, override val readerB: FakeReaderB) : ReaderHost by base, ReaderBHost

class FakeReaderB(settings: ReaderBSettings, private val plus: Boolean) : ReaderBActions {
    override val b = ReaderBState()
    override val bSettings = MutableStateFlow(settings)
    override val isPlus get() = plus
    var warm = 0f
    private val styles = HashMap<Long, String>()
    override fun updateB(f: (ReaderBSettings) -> ReaderBSettings) { bSettings.value = f(bSettings.value) }
    override fun makeStyleDefault() {}
    override fun resetBookStyle() {}
    override fun toggleAutoScroll() { b.autoScroll.value = !b.autoScroll.value }
    override fun setAutoScrollSpeed(level: Int) { updateB { it.copy(autoScrollSpeed = level.coerceIn(1, 10)) } }
    override fun pickUserFont() {}
    override fun useUserFont(name: String) { updateB { it.copy(userFont = name) } }
    override fun removeUserFont(name: String) {}
    override fun followFootnote() {}
    override fun export(format: NotesExport.Format) {}
    override fun shareQuoteCard(bitmap: Bitmap) {}
    override fun cameraQuote() {}
    override fun saveCameraQuote(text: String, note: String?) {}
    override fun pdfAnalyseCrop() {}
    override fun pdfResetCrop() {}
    override fun pdfGoTo(page: Int) {}
    override suspend fun pdfThumbnail(page: Int, widthPx: Int): Bitmap {
        val h = (widthPx * 1.38f).toInt()
        return Bitmap.createBitmap(widthPx, h, Bitmap.Config.ARGB_8888).also { bm ->
            val c = Canvas(bm); c.drawColor(0xFFFFFFFF.toInt())
            val p = Paint().apply { color = 0xFF9E9E9E.toInt() }
            for (i in 0 until 14) c.drawRect(widthPx * 0.12f, h * (0.12f + i * 0.055f), widthPx * (if (i % 4 == 3) 0.6f else 0.88f), h * (0.12f + i * 0.055f) + h * 0.018f, p)
        }
    }
    override fun pdfOcr(pages: IntRange) {}
    override fun openReflow() {}
    override fun setInkMode(on: Boolean) { b.inkMode.value = on }
    override fun undoInk() {}
    override fun saveInkToFile() {}
    override fun copyPdfSelection(action: String) {}
    override fun setInkPen(color: Int, width: Float) { b.inkColor.intValue = color; b.inkWidth.floatValue = width }
    override fun styleOf(a: Annotation): String = styles[a.id] ?: "squiggly"
    override fun setStyle(a: Annotation, style: String) { styles[a.id] = style }
    override fun accessibilityPreset(on: Boolean) { updateB { it.copy(a11yPreset = on, highContrast = on) } }
    override fun warmLevel(): Float = warm
    override fun requirePlus(feature: String): Boolean = plus.also { if (!it) b.plusPrompt.value = feature }
}

