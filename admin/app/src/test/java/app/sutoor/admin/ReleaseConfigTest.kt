package app.sutoor.admin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.0 hardening: version bookkeeping matches the reader's rule and the Tink keep rules stay in place for R8. */
class ReleaseConfigTest {
    @Test fun versionCodeMatchesName() {
        val name = BuildConfig.VERSION_NAME.removeSuffix("-dev")
        val rc = Regex("""^1\.0\.0-rc(\d+)$""").matchEntire(name)?.groupValues?.get(1)?.toInt()
        if (rc != null) assertEquals(100 + rc, BuildConfig.VERSION_CODE) else assertTrue(name, name == "1.0.0" && BuildConfig.VERSION_CODE >= 110)
        assertTrue(BuildConfig.VERSION_CODE >= 103)
    }

    @Test fun tinkKeepRules() {
        val rules = listOf(File("proguard-rules.pro"), File("app/proguard-rules.pro")).first { it.exists() }.readText()
        assertTrue(rules.contains("com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite"))
        assertTrue(rules.contains("-keep class com.google.crypto.tink.**"))
    }
}
