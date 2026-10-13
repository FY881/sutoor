package app.sutoor.reader.screenshots

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.sutoor.reader.remote.Broadcast
import app.sutoor.reader.remote.Maintenance
import app.sutoor.reader.remote.Remote
import app.sutoor.reader.remote.RemoteOverlay
import app.sutoor.reader.remote.RemoteParser
import app.sutoor.reader.remote.RemoteNet
import app.sutoor.reader.remote.RemoteSettingsRows
import app.sutoor.reader.remote.RemoteState
import app.sutoor.reader.remote.UpdateRule
import app.sutoor.reader.ui.SutoorTheme
import app.sutoor.reader.ui.glass.Glass
import app.sutoor.reader.ui.glass.GlassBackdrop
import app.sutoor.reader.ui.glass.GlassCard
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Track F (reader ↔ backend): broadcast banner / card / dialog, version-rule dialogs (warn / force), maintenance notice,
 * feedback sheet and the Settings rows — Arabic RTL first, plus English light. Also the parser / kill-switch / pack
 * signature logic (Robolectric provides the real org.json, so these live with the screenshot tests).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-w411dp-h891dp-xxhdpi")
class TrackFScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private var current by mutableStateOf<Pair<String, @Composable () -> Unit>?>(null)
    private var started = false
    private val ctx get() = RuntimeEnvironment.getApplication()

    private fun screen(name: String, content: @Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        current = name to content
        if (!started) { started = true; compose.setContent { current?.let { (n, c) -> key(n) { c() } } } }
        repeat(8) { compose.mainClock.advanceTimeBy(100); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle() }
        captureScreenRoboImage("build/outputs/roborazzi/f_$name.png")
    }

    @Composable private fun Library(theme: String, content: @Composable () -> Unit) = SutoorTheme(appTheme = theme) {
        GlassBackdrop {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp)) {
                Text("مكتبتي", style = Glass.type.largeTitle, color = Glass.colors.text)
                GlassCard(Modifier.padding(top = 12.dp)) { Text("مقدمة ابن خلدون · 42%", style = Glass.type.headline, color = Glass.colors.text) }
                GlassCard(Modifier.padding(top = 10.dp)) { Text("الأيام · طه حسين", style = Glass.type.headline, color = Glass.colors.text) }
            }
            content()
        }
    }

    private val banner = Broadcast("welcome", "banner", "أهلًا بك في سطور", "اقرأ كل صيغ الكتب بالعربية، بلا إعلانات.", null, null, null)
    private val card = Broadcast("plus", "card", "جرّب سطور بلس", "مزامنة بين أجهزتك، إحصاءات قراءة، وثيمات أكثر. يمكنك إخفاء هذه البطاقة في أي وقت.", "اعرف المزيد", "https://sutoor.app/plus", null)

    @Test fun overlays() {
        for (t in listOf("teal", "light")) {
            Remote.overrideState(RemoteState(broadcasts = listOf(banner)))
            screen("banner_$t") { Library(t) { RemoteOverlay() } }
        }
        Remote.overrideState(RemoteState(broadcasts = listOf(card), maintenance = Maintenance("", null)))
        screen("card_maintenance_teal") { Library("teal") { RemoteOverlay() } }
        Remote.overrideState(RemoteState(broadcasts = listOf(card.copy(id = "d1", style = "dialog"))))
        screen("broadcast_dialog_teal") { Library("teal") { RemoteOverlay() } }
        Remote.overrideState(RemoteState(update = UpdateRule("warn", "يتوفر إصدار أحدث من سطور بإصلاحات مهمة.", null, "old")))
        screen("update_warn_teal") { Library("teal") { RemoteOverlay() } }
        Remote.overrideState(RemoteState(update = UpdateRule("force", "هذا الإصدار به خلل في فتح ملفات MOBI، حدّث الآن.", null, "vc4")))
        screen("update_force_light") { Library("light") { RemoteOverlay() } }
        Remote.overrideState(RemoteState())
        Remote.feedbackOpen.value = true
        screen("feedback_sheet_teal") { Library("teal") { RemoteOverlay() } }
        Remote.feedbackOpen.value = false
        screen("settings_rows_teal") { Library("teal") { GlassCard(Modifier.padding(top = 260.dp, start = 14.dp, end = 14.dp)) { RemoteSettingsRows() } } }
    }

    @Test @Config(qualifiers = "en-w411dp-h891dp-xxhdpi") fun overlaysEnglish() {
        Remote.overrideState(RemoteState(broadcasts = listOf(Broadcast("w", "card", "Try Sutoor Plus", "Sync across devices, reading stats and more themes.", "Learn more", "https://sutoor.app/plus", null))))
        screen("card_en_light") { Library("light") { RemoteOverlay() } }
        Remote.overrideState(RemoteState(update = UpdateRule("block", "", null, "b")))
        screen("update_block_en_teal") { Library("teal") { RemoteOverlay() } }
    }

    // ------------------------------------------------------------------ logic
    @Test fun parserIsFailOpen() {
        assertNull(RemoteParser.parse("not json", 1))
        assertNull(RemoteParser.parse("{\"ok\":false,\"failOpen\":true}", 1))
        val raw = """{"ok":true,"ttlSec":60,"flags":{"ai":false,"sync":true},"maintenance":{"on":true,"message":"صيانة","until":null},
            "update":{"action":"force","message":"حدّث","url":"http://insecure","ruleId":"r1"},
            "broadcasts":[{"id":"b1","style":"weird","title":"T","body":"B","ctaUrl":"javascript:x","endAt":null}],"experiments":{"pager":"b"},"packsVersion":3,"latestVc":9}"""
        val s = RemoteParser.parse(raw, 1000)!!
        assertFalse(s.enabled("ai")); assertTrue(s.enabled("sync")); assertTrue(s.enabled("unknown_flag"))
        assertEquals("صيانة", s.maintenance!!.message)
        assertEquals("force", s.update!!.action); assertNull(s.update!!.url) // only https links
        assertEquals("banner", s.broadcasts[0].style); assertNull(s.broadcasts[0].ctaUrl)
        assertEquals("b", s.experiments["pager"]); assertEquals(3, s.packsVersion)
        assertEquals(300, s.ttlSec) // clamped
        val back = RemoteParser.decode(RemoteParser.encode(raw, 1000))!!
        assertEquals(s, back)
    }

    @Test fun killSwitchesAndBroadcastDismissal() {
        Remote.overrideState(RemoteState(flags = mapOf("ai" to false), broadcasts = listOf(banner, card)))
        assertFalse(Remote.enabled(ctx, "ai")); assertTrue(Remote.enabled(ctx, "ocr"))
        assertEquals(2, Remote.visibleBroadcasts(ctx).size)
        Remote.broadcastEvent(ctx, banner, "dismissed")
        assertEquals(listOf(card), Remote.visibleBroadcasts(ctx))
        Remote.overrideState(RemoteState(update = UpdateRule("block", "", null, "b")))
        assertFalse(Remote.enabled(ctx, "sync")) // blocked versions lose online features, never reading
        Remote.overrideState(RemoteState())
        assertEquals(Remote.DEFAULT_BASE_URL.isNotEmpty(), Remote.configured(ctx)) // default backend URL baked in at release
        Remote.count(ctx, "open_epub") // opt-in is off: no-op
    }

    @Test fun canonicalAndEd25519() {
        val o = JSONObject().put("version", 2).put("packs", org.json.JSONArray().put(JSONObject().put("b", 1).put("a", "x\"y")))
        assertEquals("{\"packs\":[{\"a\":\"x\\\"y\",\"b\":1}],\"version\":2}", RemoteParser.canonical(o))
        // RFC 8032 test 1 (empty message)
        fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val pk = hex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig = hex("e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b")
        val ok = RemoteNet.verifyEd25519(pk, ByteArray(0), sig)
        assertNotNull(ok); assertTrue(ok!!)
        assertEquals(false, RemoteNet.verifyEd25519(pk, byteArrayOf(1), sig))
    }
}
