package app.sutoor.reader.screenshots

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.sutoor.reader.SutoorApp
import app.sutoor.reader.modes.ModeController
import app.sutoor.reader.modes.ReadingMode
import app.sutoor.reader.surprises.*
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.design.*
import app.sutoor.reader.ui.glass.GlassBackdrop
import app.sutoor.reader.ui.glass.GlassCard
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Track E screenshots: design hub, the 24 themes, custom builder, icons, motion, modes, surprises (Arabic RTL + one English set).
 * Output: build/outputs/roborazzi/e_*.png
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackEScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private val app: SutoorApp get() = RuntimeEnvironment.getApplication() as SutoorApp

    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    private fun shot(name: String, content: @Composable () -> Unit) {
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(2500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun theme(id: String) { app.prefs.setApp(app.prefs.app.value.copy(appTheme = id, dynamicColor = false)) }

    @Composable private fun Themed(content: @Composable () -> Unit) {
        val s = app.prefs.app.value
        SutoorTheme(appTheme = s.appTheme, dynamic = false, accent = s.accent, content = content)
    }

    @Test fun designScreens() {
        PlusAccess.debugUnlock = true
        theme("teal")
        shot("e_hub_teal") { Themed { DesignHub("root") {} } }
        shot("e_themes_teal") { Themed { DesignHub("themes") {} } }
        theme("light")
        shot("e_themes_light") { Themed { DesignHub("themes") {} } }
        // a few of the 24 rendered as the whole app theme
        for (id in listOf("nile", "andalus", "rose", "amoled", "lapis", "milk_tea", "dawn", "mint", "season_ramadan")) {
            theme(id)
            shot("e_hub_$id") { Themed { DesignHub("root") {} } }
        }
        theme("teal")
        shot("e_custom_teal") { Themed { DesignHub("custom") {} } }
        PlusAccess.debugUnlock = false
        shot("e_icons_free_user") { Themed { DesignHub("icons") {} } }
        PlusAccess.debugUnlock = true
        shot("e_motion_teal") { Themed { DesignHub("motion") {} } }
        shot("e_modes_teal") { Themed { DesignHub("modes") {} } }
        shot("e_surprises_teal") { Themed { DesignHub("surprises") {} } }
        theme("paper")
        shot("e_modes_paper") { Themed { DesignHub("modes") {} } }
    }

    @Test fun modesAndKidsTheme() {
        PlusAccess.debugUnlock = true
        theme("teal")
        ModeController.enter(app, ReadingMode.KIDS)
        shot("e_mode_kids_theme") { Themed { DesignHub("modes") {} } }
        ModeController.exitAll(app)
        ModeController.enter(app, ReadingMode.QURAN)
        ModeController.enter(app, ReadingMode.BEDTIME)
        shot("e_mode_quran_bedtime") { Themed { DesignHub("surprises") {} } }
        ModeController.exitAll(app)
    }

    @Test fun surpriseCards() {
        theme("teal")
        shot("e_cards_teal") { Themed { Cards() } }
        theme("polar")
        PlusAccess.debugUnlock = true
        shot("e_cards_polar") { Themed { Cards() } }
    }

    @Composable private fun Cards() {
        GlassBackdrop {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GreetingLine(null)
                GlassCard(Modifier.fillMaxWidth()) { FinishCard(FinishCelebration.summary(312, 14, listOf("ليس المهم كم كتابًا قرأت، بل كم كتابًا قرأك."), false), {}) }
                GlassCard(Modifier.fillMaxWidth()) { BadgeCard(30) }
                FromPastCard("القراءة سفرٌ بلا تذاكر.") {}
                SeasonalSuggestCard("رمضان", {}, {})
                GlassCard(Modifier.fillMaxWidth()) { KufiEasterEgg() }
                GlassCard(Modifier.fillMaxWidth()) { RecapCards(YearRecap.build(listOf(YearRecap.BookRead("الأيام", "طه حسين", java.time.LocalDate.of(2026, 3, 1))), 2460, 41, listOf("العلم في الصغر كالنقش على الحجر.")), "2026") }
                GlassCard(Modifier.fillMaxWidth()) { DayCard("day_book") }
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TrackEScreenshotEnTest {
    @get:Rule val compose = createComposeRule()
    private val app: SutoorApp get() = RuntimeEnvironment.getApplication() as SutoorApp

    @Test fun englishThemesAndModes() {
        PlusAccess.debugUnlock = true
        app.prefs.setApp(app.prefs.app.value.copy(appTheme = "graphite"))
        var page by mutableStateOf("themes")
        compose.setContent { SutoorTheme(appTheme = "graphite") { key(page) { DesignHub(page) {} } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e_en_themes_graphite.png")
        page = "modes"; compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e_en_modes_graphite.png")
        page = "custom"; compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e_en_custom_graphite.png")
    }
}
