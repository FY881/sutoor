package app.sutoor.reader.ai

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import app.sutoor.reader.remote.Remote
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** rc3: "delete all my data" (Remote.forgetMe) also wipes the local AI-report copies, even with no backend. */
class ForgetMeAiReportsTest {
    /** Map-backed SharedPreferences (plain JVM, no Robolectric). */
    private class FakePrefs : SharedPreferences {
        val m = HashMap<String, Any?>()
        override fun getAll(): MutableMap<String, *> = HashMap(m)
        override fun getString(k: String?, d: String?) = m[k] as String? ?: d
        @Suppress("UNCHECKED_CAST") override fun getStringSet(k: String?, d: MutableSet<String>?) = m[k] as MutableSet<String>? ?: d
        override fun getInt(k: String?, d: Int) = m[k] as Int? ?: d
        override fun getLong(k: String?, d: Long) = m[k] as Long? ?: d
        override fun getFloat(k: String?, d: Float) = m[k] as Float? ?: d
        override fun getBoolean(k: String?, d: Boolean) = m[k] as Boolean? ?: d
        override fun contains(k: String?) = m.containsKey(k)
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            val put = HashMap<String, Any?>(); val rm = HashSet<String>(); var clr = false
            override fun putString(k: String?, v: String?) = apply { put[k!!] = v }
            override fun putStringSet(k: String?, v: MutableSet<String>?) = apply { put[k!!] = v }
            override fun putInt(k: String?, v: Int) = apply { put[k!!] = v }
            override fun putLong(k: String?, v: Long) = apply { put[k!!] = v }
            override fun putFloat(k: String?, v: Float) = apply { put[k!!] = v }
            override fun putBoolean(k: String?, v: Boolean) = apply { put[k!!] = v }
            override fun remove(k: String?) = apply { rm += k!! }
            override fun clear() = apply { clr = true }
            override fun commit(): Boolean { if (clr) m.clear(); rm.forEach { m.remove(it) }; m.putAll(put); return true }
            override fun apply() { commit() }
        }
    }

    private class FakeCtx : ContextWrapper(null) {
        val prefs = HashMap<String, FakePrefs>()
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs.getOrPut(name!!) { FakePrefs() }
    }

    @Test fun forgetMeClearsLocalAiReportsWithoutBackend() = runBlocking {
        val ctx = FakeCtx()
        val reports = ctx.getSharedPreferences("sutoor_ai_reports", 0) as FakePrefs
        reports.m["list"] = """[{"ts":1,"task":"explain","reason":"wrong","note":"n","answer":"a","sent":false}]"""
        Remote.setBaseUrl(ctx, "") // no https URL → backend not configured → no network at all
        assertFalse(Remote.configured(ctx))

        assertTrue(Remote.forgetMe(ctx))
        assertTrue("AI reports must be wiped by forgetMe", reports.m.isEmpty())
        assertEquals(emptyList<AiReport>(), AiReports.local(ctx))
    }

    @Test fun forgetMeKeepsOtherPrefsForTheLaterAppDataWipe() = runBlocking {
        val ctx = FakeCtx()
        (ctx.getSharedPreferences("sutoor_ai_reports", 0) as FakePrefs).m["list"] = "[]"
        Remote.setBaseUrl(ctx, "")
        val install = Remote.installId(ctx)
        Remote.forgetMe(ctx)
        // the install id is still needed by the server-side forget; only the AI-report store is cleared here
        assertEquals(install, Remote.installId(ctx))
    }
}
