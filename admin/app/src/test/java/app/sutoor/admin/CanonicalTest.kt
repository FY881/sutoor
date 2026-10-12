package app.sutoor.admin

import app.sutoor.admin.net.Canonical
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Canonical JSON must match backend/src/crypto.ts canonicalJson() byte for byte (audit hashes, grant + manifest signatures). */
class CanonicalTest {
    @Test fun sortsKeysAndEscapesLikeJs() {
        val o = JSONObject().put("b", 1).put("a", JSONArray().put("x\"y").put(true).put(JSONObject.NULL)).put("ج", "عربي\n")
        assertEquals("{\"a\":[\"x\\\"y\",true,null],\"b\":1,\"ج\":\"عربي\\n\"}", Canonical.of(o))
    }
    @Test fun numbers() {
        assertEquals("[1,2.5,100]", Canonical.of(listOf(1, 2.5, 100.0)))
    }
}
