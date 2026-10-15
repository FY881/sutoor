package app.sutoor.reader.release

import app.sutoor.reader.BuildConfig
import app.sutoor.reader.privacy.NetGuard
import app.sutoor.reader.remote.RemoteNet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException

/** 1.0 hardening: version bookkeeping, offline mode in the backend path without reflection, and R8 keep rules. */
class ReleaseHardeningTest {

    /** "1.0.0-rcN" ⇒ versionCode 100 + N (rc3 = 103; never back to rc1's 100). Final "1.0.0" must be ≥ 110. */
    @Test fun versionCodeMatchesName() {
        val name = BuildConfig.VERSION_NAME.removeSuffix("-dev")
        val m = Regex("""^1\.0\.0(?:-rc(\d+))?$""").matchEntire(name) ?: return fail("unexpected versionName $name")
        val rc = m.groupValues[1].toIntOrNull()
        if (rc != null) assertEquals(100 + rc, BuildConfig.VERSION_CODE) else assertTrue(BuildConfig.VERSION_CODE >= 110)
        assertTrue(BuildConfig.VERSION_CODE >= 103)
    }

    @Test fun offlineModeCutsBackendWithoutReflection() {
        val prevOpener = RemoteNet.opener; val prevOffline = NetGuard.offline
        try {
            RemoteNet.opener = null
            NetGuard.offline = true
            try { RemoteNet.open("https://sutoor-control.sutoor.workers.dev/v1/config", "test", "GET"); fail("must not open") } catch (_: RemoteNet.Offline) {}
            NetGuard.offline = false
            try { RemoteNet.open("http://example.com/", "test", "GET"); fail("http must be refused") } catch (e: IOException) { assertEquals("https only", e.message) }
        } finally { RemoteNet.opener = prevOpener; NetGuard.offline = prevOffline }
    }

    /** JNI / reflection users the minified release depends on must stay listed in proguard-rules.pro. */
    @Test fun keepRulesCoverJniAndReflectionLibraries() {
        val f = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro")).first { it.exists() }
        val rules = f.readText()
        listOf(
            "com.shockwave.pdfium.**", "org.readium.**", "com.googlecode.tesseract.android.**", "com.googlecode.leptonica.android.**",
            "com.tom_roush.pdfbox.**", "app.sutoor.reader.privacy.NetGuard",
        ).forEach { assertTrue("missing keep for $it", rules.contains(it)) }
    }
}
