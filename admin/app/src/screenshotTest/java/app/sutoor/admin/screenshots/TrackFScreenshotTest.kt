package app.sutoor.admin.screenshots

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.LayoutDirection
import app.sutoor.admin.AdminState
import app.sutoor.admin.R
import app.sutoor.admin.data.DemoBackend
import app.sutoor.admin.security.DeviceKey
import app.sutoor.admin.ui.AdminRoot
import app.sutoor.admin.ui.LocalAr
import app.sutoor.admin.ui.LocalState
import app.sutoor.admin.ui.TOOLS
import app.sutoor.admin.ui.glass.GlassTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Roborazzi screenshots of «لوحة سطور» (demo backend, sample data), Arabic dark + English light.
 * x86_64 CI only: `gradle -Pscreenshots :app:testDebugUnitTest --tests 'app.sutoor.admin.screenshots.*'` → app/build/outputs/roborazzi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi", application = Application::class)
class TrackFScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var state: AdminState
    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false

    @Before fun setUp() {
        DeviceKey.testWrap = object : DeviceKey.Wrapper { // Robolectric has no AndroidKeyStore
            override fun wrap(b: ByteArray) = b.copyOf()
            override fun unwrap(b: ByteArray) = b.copyOf()
        }
        DemoBackend.latencyMs = 0
        state = AdminState(RuntimeEnvironment.getApplication())
    }

    private fun shot(name: String, ar: Boolean = true, dark: Boolean = true, content: @Composable () -> Unit) {
        current = name to {
            GlassTheme(dark = dark, family = FontFamily(Font(R.font.cairo))) {
                CompositionLocalProvider(LocalAr provides ar, LocalState provides state, LocalLayoutDirection provides if (ar) LayoutDirection.Rtl else LayoutDirection.Ltr) { content() }
            }
        }
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun root(tab: Int = 0, page: String? = null): @Composable () -> Unit = { AdminRoot(onBiometric = { _, _ -> }, biometricAvailable = false, startTab = tab, startPage = page) }

    @Test fun lockScreen() {
        shot("admin_lock_setup_ar", content = root())
        shot("admin_lock_setup_en", ar = false, dark = false, content = root())
    }

    @Test fun tabs() {
        state.unlocked()
        listOf("home", "control", "users", "messages", "agents", "audit").forEachIndexed { i, n -> shot("admin_tab_${n}_ar", content = root(tab = i)) }
        shot("admin_tab_home_en_light", ar = false, dark = false, content = root(tab = 0))
        shot("admin_settings_ar", content = root(page = "settings"))
    }

    @Test fun tools() {
        state.unlocked()
        shot("admin_tools_hub_ar", content = root(page = "tools"))
        shot("admin_tools_hub_en_light", ar = false, dark = false, content = root(page = "tools"))
        TOOLS.forEach { shot("admin_tool_${it.id}_ar", content = root(page = "tools/${it.id}")) }
        shot("admin_tool_overrides_en_light", ar = false, dark = false, content = root(page = "tools/overrides"))
    }
}
