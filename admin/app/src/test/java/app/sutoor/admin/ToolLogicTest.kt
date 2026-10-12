package app.sutoor.admin

import app.sutoor.admin.tools.ToolLogic
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolLogicTest {
    @Test fun overridesResolveLikeTheServer() {
        val o = listOf(ToolLogic.Override("converters", false, 4, 4, null), ToolLogic.Override("ai", false, null, null, "free"))
        val flags = ToolLogic.FLAGS.associateWith { true }
        assertEquals(false, ToolLogic.resolve(flags, o, 4, "plus")["converters"])
        assertEquals(true, ToolLogic.resolve(flags, o, 5, "plus")["converters"])
        assertEquals(false, ToolLogic.resolve(flags, o, 5, "free")["ai"])
        assertEquals("range", ToolLogic.validate(ToolLogic.Override("ai", false, 5, 4, null)))
        assertEquals("flag", ToolLogic.validate(ToolLogic.Override("nope", false, null, null, null)))
        val round = ToolLogic.parseOverrides(JSONArray(o.map { it.toJson() }))
        assertEquals(o.map { it.copy(note = "") }, round)
    }

    @Test fun variants() {
        assertEquals(listOf(ToolLogic.Variant("a", 50), ToolLogic.Variant("b", 50)), ToolLogic.parseVariants("a:50, b:50"))
        assertEquals(3, ToolLogic.parseVariants("x:10%،y:20,z:30")!!.size)
        assertNull(ToolLogic.parseVariants("a:60, b:60"))
        assertNull(ToolLogic.parseVariants("a:50"))
        assertNull(ToolLogic.parseVariants("a:50, a:20"))
    }

    @Test fun manifestIsSignedInCanonicalForm() {
        val p = ToolLogic.Pack("font.vazirmatn", "font", "Vazirmatn", "fa", "https://cdn.example/v.zip", "a".repeat(64), 123456, "OFL-1.1")
        assertNull(ToolLogic.validatePack(p))
        assertEquals("url", ToolLogic.validatePack(p.copy(url = "http://x")))
        assertEquals("sha256", ToolLogic.validatePack(p.copy(sha256 = "abc")))
        val msg = ToolLogic.manifestSigningMessage(ToolLogic.manifest(2, listOf(p)))
        assertEquals("SUTOOR-PACKS-v1\n{\"packs\":[{\"id\":\"font.vazirmatn\",\"kind\":\"font\",\"lang\":\"fa\",\"license\":\"OFL-1.1\",\"minVc\":0,\"name\":\"Vazirmatn\",\"sha256\":\"${"a".repeat(64)}\",\"size\":123456,\"source\":\"\",\"url\":\"https://cdn.example/v.zip\"}],\"version\":2}", msg)
        assertEquals(listOf(p), ToolLogic.parsePacks(ToolLogic.manifest(2, listOf(p))))
    }

    @Test fun auditCsvEscapes() {
        val e = JSONObject().put("seq", 2).put("ts", 5).put("actor", "owner:x").put("action", "config.update").put("coll", "config").put("docId", "global")
            .put("reason", "سبب, مع \"اقتباس\"").put("ref", JSONObject.NULL).put("hash", "h").put("prev", "p")
        val csv = ToolLogic.auditCsv(listOf(e))
        assertTrue(csv.lines()[1].contains("\"سبب, مع \"\"اقتباس\"\"\""))
        assertNotNull(csv)
    }
}
