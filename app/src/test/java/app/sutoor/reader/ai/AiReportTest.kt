package app.sutoor.reader.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** rc3: in-app "report AI answer" — pure parts (wire format, caps, local list). */
class AiReportTest {
    @Test fun reasonWireNamesMatchTheBackendWhitelist() {
        assertEquals(listOf("offensive", "wrong", "other"), AiReportReason.entries.map { it.wire })
        assertEquals(AiReportReason.WRONG, AiReportReason.of("wrong"))
        assertEquals(AiReportReason.OTHER, AiReportReason.of("nonsense"))
        assertEquals(AiReportReason.OTHER, AiReportReason.of(null))
    }

    @Test fun taskWireIsLowercaseAscii() {
        assertEquals("explain", AiReports.taskWire(AiTask.EXPLAIN))
        assertEquals("previously", AiReports.taskWire(AiTask.PREVIOUSLY))
        assertEquals("unknown", AiReports.taskWire(null))
        AiTask.entries.forEach { assertTrue(Regex("[a-z_]{1,16}").matches(AiReports.taskWire(it))) }
    }

    @Test fun bodyCarriesOnlyReportFieldsAndCapsText() {
        val r = AiReport(1L, "summary", AiReportReason.OFFENSIVE, "  " + "n".repeat(900) + "  ", "a".repeat(5000))
        val b = AiReports.body("install-1", 103, 35, "M".repeat(80), "ar-EG-long", r)
        assertEquals("ai_report", b["category"])
        assertEquals("offensive", b["reason"])
        assertEquals("summary", b["task"])
        assertEquals(AiReports.MAX_NOTE, (b["message"] as String).length)
        assertEquals(AiReports.MAX_ANSWER, (b["answer"] as String).length)
        assertEquals(40, (b["model"] as String).length)
        assertEquals(setOf("install", "vc", "sdk", "model", "lang", "category", "reason", "task", "message", "answer"), b.keys)
        // never book identity / selection / prompt
        assertFalse(b.keys.any { it in setOf("title", "book", "selection", "prompt", "file") })
    }

    @Test fun cleanStripsControlCharsButKeepsNewlines() {
        assertEquals("a\nb", AiReports.clean("\u0001a\nb\u0007 ", 100))
    }

    @Test fun localListIsNewestFirstAndCapped() {
        var list = emptyList<AiReport>()
        repeat(AiReports.MAX_LOCAL + 7) { i -> list = AiReports.prepend(list, AiReport(i.toLong(), "explain", AiReportReason.WRONG, "", "x")) }
        assertEquals(AiReports.MAX_LOCAL, list.size)
        assertEquals((AiReports.MAX_LOCAL + 6).toLong(), list.first().ts)
    }
}
