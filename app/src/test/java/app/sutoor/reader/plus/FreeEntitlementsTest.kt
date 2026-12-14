package app.sutoor.reader.plus

import app.sutoor.reader.ai.AiQuota
import app.sutoor.reader.integration.PlusGate
import app.sutoor.reader.reader.b.OcrQuota
import app.sutoor.reader.ui.design.PageTurnRules
import app.sutoor.reader.ui.design.PageTurnStyle
import app.sutoor.reader.ui.design.PlusAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sutoor is fully free (2026-12-14): every feature that was once planned as Plus is available to everyone. */
class FreeEntitlementsTest {
    @Test fun everyFeatureIsAvailable() {
        assertTrue(FreeEntitlements.isPlus.value)
        for (f in PlusFeature.entries) assertTrue("$f must be free", FreeEntitlements.has(f))
        assertTrue(Plus.ALL_FREE)
    }

    @Test fun everyLegacyGateSaysYes() {
        assertTrue(PlusGate.plus())
        assertTrue(PlusAccess.isPlus())
    }

    @Test fun limitsAreTheSameForEveryone() {
        assertEquals(AiQuota.FAIR_USE_PER_DAY, AiQuota.limit(ownKey = false))
        assertEquals(Int.MAX_VALUE, OcrQuota.remaining(1_000))
        assertEquals(PageTurnStyle.CURL, PageTurnRules.effective(PageTurnStyle.CURL, scrolling = false, reducedMotion = false, quranMode = false))
    }
}
