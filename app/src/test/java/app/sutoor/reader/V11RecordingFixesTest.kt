package app.sutoor.reader

import app.sutoor.reader.data.AppThemeMigration
import app.sutoor.reader.reader.ReaderChrome
import app.sutoor.reader.reader.pdf.PdfRenderMath
import app.sutoor.reader.ui.LibraryLayout
import app.sutoor.reader.ui.design.DesignResolver
import app.sutoor.reader.ui.glass.PaperLight
import app.sutoor.reader.ui.glass.PaperNight
import app.sutoor.reader.ui.glass.paperInk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.1.0: Omar's rc3 tablet recording (2026-12-14) fixes and the «Paper & Ink» default. */
class V11RecordingFixesTest {
    @Test fun startupRescanThrottle() {
        assertTrue("first resume scans", StartupRules.shouldAutoRescan(1_000, 0, false))
        assertFalse("never when back from a book", StartupRules.shouldAutoRescan(1_000_000, 0, true))
        assertFalse("not within 60 s", StartupRules.shouldAutoRescan(100_000, 50_000, false))
        assertTrue("after 60 s", StartupRules.shouldAutoRescan(200_000, 100_000, false))
    }

    @Test fun barsHideOnPageTurnNotOnJump() {
        assertFalse(ReaderChrome.hideOnTurn(10_000, 9_000))
        assertTrue(ReaderChrome.hideOnTurn(10_000, 5_000))
        assertTrue(ReaderChrome.hideOnTurn(10_000, 0))
    }

    @Test fun pdfPreviewIsSmallButValid() {
        assertEquals(400, PdfRenderMath.previewWidth(1200))
        assertEquals(PdfRenderMath.MIN_W, PdfRenderMath.previewWidth(90))
        assertEquals(PdfRenderMath.MIN_W, PdfRenderMath.previewWidth(10))
        assertTrue(PdfRenderMath.previewWidth(2600) < 2600)
        assertEquals(2, PdfRenderMath.prefetchSpan(vertical = false))
        assertEquals(1, PdfRenderMath.prefetchSpan(vertical = true))
    }

    @Test fun libraryCompactOnTablets() {
        assertEquals(104, LibraryLayout.gridCoverMinDp(411))
        assertTrue(LibraryLayout.gridCoverMinDp(1280) < LibraryLayout.gridCoverMinDp(411))
        assertEquals(1, LibraryLayout.listColumns(411, full = true))
        assertTrue(LibraryLayout.listColumns(1280, full = true) >= 2)
        assertTrue(LibraryLayout.listColumns(2000, full = false) <= 3)
        assertEquals(0, LibraryLayout.GUTTER_DP % 4)
    }

    @Test fun themeMigrationMovesOnlyTheOldDefault() {
        assertEquals("paper", AppThemeMigration.migrate(null, false))
        assertEquals("paper", AppThemeMigration.migrate("teal", false))
        assertEquals("teal", AppThemeMigration.migrate("teal", true)) // chosen again after the migration: kept
        listOf("classic", "light", "dark", "system", "sepia", "custom").forEach { assertEquals(it, AppThemeMigration.migrate(it, false)) }
    }

    @Test fun paperInkIsSolidUnlessGlassIsOn() {
        assertTrue(PaperLight.flat); assertTrue(PaperNight.flat)
        assertFalse(PaperLight.dark); assertTrue(PaperNight.dark)
        assertEquals(0f, PaperLight.noiseAlpha)
        assertEquals(PaperLight, paperInk(dark = false, glass = false))
        assertEquals(PaperNight, paperInk(dark = true, glass = false))
        assertFalse(paperInk(dark = false, glass = true).flat)
        assertEquals(PaperLight.meshBase, paperInk(dark = false, glass = true).meshBase)
        assertTrue("paper renders on the legacy path", "paper" in DesignResolver.legacy)
    }
}
