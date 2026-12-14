package app.sutoor.reader.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.sutoor.reader.ai.*
import app.sutoor.reader.stats.*
import app.sutoor.reader.tts.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassBackdrop
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * Track D screens: stats (free + Plus), per-book stats card, AI sheet states, AI settings, listening (reader sheet +
 * hub), audiobook player. Output build/outputs/roborazzi/d_*.png. Arabic (RTL) by default, a few English shots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackDScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    private fun shot(name: String, content: @Composable () -> Unit) {
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** Full page on the glass backdrop, scrollable like the hub. */
    @Composable private fun Page(theme: String, content: @Composable () -> Unit) {
        SutoorTheme(appTheme = theme) { GlassBackdrop { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()) { content() } } }
    }

    /** Bottom-sheet look (the real one is a ModalBottomSheet) over a dimmed page. */
    @Composable private fun Sheet(theme: String, content: @Composable () -> Unit) {
        SutoorTheme(appTheme = theme) {
            GlassBackdrop {
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.3f))) {
                    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Glass.colors.tintStrong).padding(top = 20.dp)) { content() }
                }
            }
        }
    }

    private val today = LocalDate.of(2026, 10, 12).toEpochDay()

    private fun statsModel(plus: Boolean, empty: Boolean = false, arabic: Boolean = true): StatsModel {
        val mins = listOf(22, 35, 0, 18, 41, 15, 27, 33, 12, 0, 25, 30, 19, 44)
        val sessions = if (empty) emptyList() else (0 until 120).mapNotNull { i ->
            val m = mins[i % mins.size] * (if (i % 9 == 5) 0 else 1)
            if (m == 0) null else Session(i.toLong(), (i % 3 + 1).toLong(), today * 86_400_000L - i * 86_400_000L, 0, m * 60, m / 2, m * 160, "ar", today - i)
        }
        val totals = SessionMath.totals(sessions)
        val goal = Goal("minutes", 20)
        val met = totals.values.filter { goal.met(it) }.map { it.day }.toSet()
        val snap = StatsSnapshot(today, totals, goal, Streaks.compute(met, setOf(today - 2), today), met, setOf(today - 2), sessions, if (empty) emptyList() else listOf(1L to today - 30, 2L to today - 90))
        val plans = if (empty) emptyList() else listOf(
            Plans.yearly(2026, 24, LocalDate.of(2026, 1, 1).toEpochDay(), LocalDate.of(2026, 12, 31).toEpochDay()),
            Plan("book-1", "book_by_date", "مقدمة ابن خلدون", 100, 1, today - 10, today + 20),
        )
        val titles = mapOf(1L to "مقدمة ابن خلدون", 2L to "الأيام", 3L to "أولاد حارتنا")
        return StatsModels.build(snap, plus, { titles[it] ?: "—" }, arabic, plans) { p -> if (p.type == "yearly_books") 15 else 42 }
    }

    @Test @Config(qualifiers = "ar-w411dp-h1800dp-xhdpi")
    fun stats() {
        shot("d_stats_free_teal") { Page("teal") { StatsContent(statsModel(false), object : StatsActions {}) } }
        shot("d_stats_plus_teal") { Page("teal") { StatsContent(statsModel(true), object : StatsActions {}) } }
        shot("d_stats_plus_light") { Page("light") { StatsContent(statsModel(true), object : StatsActions {}) } }
        shot("d_stats_empty_light") { Page("light") { StatsContent(statsModel(false, empty = true), object : StatsActions {}) } }
    }

    @Test fun bookStats() {
        val s = BookStats(4 * 3600 + 25 * 60, 14, 180, 162, 9, today - 20, today)
        shot("d_book_stats_teal") { Page("teal") { Column(Modifier.padding(20.dp)) { BookStatsCard(s); Spacer(Modifier.height(12.dp)); BookStatsCard(BookStats(0, 0, 0, null, null, null, null)) } } }
    }

    private val sel = "إن التاريخ في ظاهره لا يزيد على إخبار عن الأيام والدول، وفي باطنه نظر وتحقيق وتعليل للكائنات ومبادئها دقيق."

    @Test fun aiSheet() {
        shot("d_ai_selection_teal") { Sheet("teal") { AiSheetContent(AiSheetModel(sel, "الباب الأول", 1, 60, true), { _, _ -> }) } }
        shot("d_ai_explain_result_teal") {
            Sheet("teal") {
                AiSheetContent(AiSheetModel(sel, "الباب الأول", 2, 60, true, task = AiTask.EXPLAIN, outcome = AiOutcome("يقصد ابن خلدون أن للتاريخ وجهين: ظاهرًا يروي الأحداث، وباطنًا يبحث في أسبابها وقوانينها. «التعليل» هنا هو تفسير الأسباب.")), { _, _ -> })
            }
        }
        shot("d_ai_summary_offline_light") {
            Sheet("light") {
                AiSheetContent(AiSheetModel(null, "الباب الأول", 3, 60, true, task = AiTask.SUMMARY, outcome = AiOutcome(
                    "• التاريخ في ظاهره إخبار عن الأيام والدول. [p.12]\n• وفي باطنه نظر وتحقيق وتعليل للكائنات. [p.13]\n• الخطأ في الأخبار يأتي من التشيع للآراء والثقة بالناقلين. [p.15]",
                    listOf(12, 13, 15), offline = true)), { _, _ -> })
            }
        }
        shot("d_ai_quota_teal") { Sheet("teal") { AiSheetContent(AiSheetModel(sel, null, 60, 60, true, task = AiTask.EXPLAIN, outcome = AiOutcome("", refused = AiResult.Reason.QUOTA)), { _, _ -> }) } }
        shot("d_ai_quran_teal") { Sheet("teal") { AiSheetContent(AiSheetModel("بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ", null, 0, 60, true, task = AiTask.EXPLAIN, outcome = AiOutcome("", refused = AiResult.Reason.QURAN)), { _, _ -> }) } }
        shot("d_ai_ask_plus_teal") {
            Sheet("teal") { AiSheetContent(AiSheetModel(null, null, 5, 60, true, task = AiTask.ASK, outcome = AiOutcome("يرى المؤلف أن العصبية هي أساس قيام الدول، وأنها تضعف مع الترف [E1][E2].", listOf(120, 134))), { _, _ -> }) }
        }
        shot("d_ai_cards_light") {
            Sheet("light") { AiSheetContent(AiSheetModel(null, null, 0, null, true, task = AiTask.QUIZ, outcome = AiOutcome("", cards = listOf(Card("ما أساس قيام الدول عند ابن خلدون؟", "العصبية"), Card("ما الذي يضعف الدولة؟", "الترف")))), { _, _ -> }) }
        }
    }

    @Test @Config(qualifiers = "ar-w411dp-h1800dp-xhdpi")
    fun aiSettings() {
        val m = AiSettingsModel(true, "proxy", "", "openrouter", "meta-llama/llama-3.3-70b-instruct:free", null, "msa", 3, 1, 60, true, false)
        shot("d_ai_settings_proxy_teal") { Page("teal") { AiSettingsContent(m, object : AiSettingsActions {}) } }
        shot("d_ai_settings_key_light") { Page("light") { AiSettingsContent(m.copy(provider = "key", keyPreview = "sk-…9f3a", plus = true, limit = null), object : AiSettingsActions {}) } }
        shot("d_ai_settings_off_teal") { Page("teal") { AiSettingsContent(m.copy(enabled = false), object : AiSettingsActions {}) } }
    }

    private val voices = listOf(
        VoiceInfo("ar-xa-x-arz-local", "ar-EG", 400, false, true), VoiceInfo("ar-xa-x-arc-network", "ar-SA", 400, true, true),
        VoiceInfo("ar-xa-x-ard-local", "ar", 300, false, true),
    )
    private fun listen(plus: Boolean) = ListenModel(
        "ar", voices, "", "ar-xa-x-arz-local", 1.25f, true, true, false, true, true, plus,
        sleepEndAt = 1_000_000L + 14 * 60_000L, now = 1_000_000L, lexicon = listOf(LexEntry("الأيام", "الأَيَّام"), LexEntry("خلدون", "خَلْدُون")),
    )

    @Test fun listening() {
        shot("d_listen_sheet_free_teal") { Sheet("teal") { Column(Modifier.heightIn(max = 760.dp).verticalScroll(rememberScrollState())) { ListenContent(listen(false), object : ListenActions {}, inBook = true) } } }
        shot("d_listen_sheet_plus_export_light") { Sheet("light") { Column(Modifier.heightIn(max = 760.dp).verticalScroll(rememberScrollState(1400))) { ListenContent(listen(true).copy(exportProgress = 0.42f), object : ListenActions {}, inBook = true) } } }
        shot("d_listen_hub_teal") { Page("teal") { ListenContent(listen(true).copy(bookVoice = null, bookRate = null), object : ListenActions {}, inBook = false) } }
    }

    @Test @Config(qualifiers = "ar-w411dp-h1800dp-xhdpi")
    fun audiobooks() {
        val ch = listOf(AudioChapter(0, "المقدمة"), AudioChapter(612_000, "الفصل الأول: العمران"), AudioChapter(1_840_000, "الفصل الثاني: البدو"), AudioChapter(3_100_000, "الفصل الثالث: الدول"))
        val m = AudiobookModel("مقدمة ابن خلدون (مسموع)", listOf("muqaddima.m4b"), ch, 0, 1_000_000, 4_200_000, true, 1.25f, listOf("k" to "مقدمة ابن خلدون (مسموع)", "k2" to "The Call of the Wild"), "مقدمة ابن خلدون", 3, true)
        shot("d_audiobook_player_teal") { Page("teal") { AudiobookContent(m, object : AudiobookActions {}) } }
        shot("d_audiobook_empty_light") { Page("light") { AudiobookContent(AudiobookModel(null, emptyList(), emptyList(), 0, 0, 0, false, 1f, emptyList(), null, 0, false), object : AudiobookActions {}) } }
    }

    @Test @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
    fun english() {
        shot("d_en_stats_plus_teal") { Page("teal") { StatsContent(statsModel(true, arabic = false), object : StatsActions {}) } }
        shot("d_en_ai_selection_teal") { Sheet("teal") { AiSheetContent(AiSheetModel("It was the best of times, it was the worst of times, it was the age of wisdom.", null, 1, 3, false), { _, _ -> }) } }
        shot("d_en_listen_hub_light") { Page("light") { ListenContent(listen(false).copy(bookVoice = null, bookRate = null), object : ListenActions {}, inBook = false) } }
    }
}
