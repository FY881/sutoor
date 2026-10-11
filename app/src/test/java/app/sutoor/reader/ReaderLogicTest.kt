package app.sutoor.reader

import app.sutoor.reader.data.ReaderSettings
import app.sutoor.reader.reader.*
import org.junit.Assert.*
import org.junit.Test

class ReaderLogicTest {

    @Test fun cornerZonesAreReadEraPhysicalCorners() {
        val w = 1080f; val h = 2200f
        assertEquals(TapZone.TOP_LEFT, TapZones.classify(30f, 40f, w, h))
        assertEquals(TapZone.TOP_RIGHT, TapZones.classify(w - 30f, 40f, w, h))
        assertEquals(TapZone.CENTER, TapZones.classify(w / 2, h / 2, w, h))
        assertEquals(TapZone.LEFT, TapZones.classify(100f, h / 2, w, h))
        assertEquals(TapZone.RIGHT, TapZones.classify(w - 100f, h / 2, w, h))
        assertEquals(TapZone.TOP, TapZones.classify(w / 2, 300f, w, h, vertical = true))
        assertEquals(TapZone.BOTTOM, TapZones.classify(w / 2, h - 100f, w, h, vertical = true))
        assertEquals(TapZone.CENTER, TapZones.classify(1f, 1f, 0f, 0f))
        assertTrue(TapZones.isBrightnessEdge(40f, w)); assertFalse(TapZones.isBrightnessEdge(400f, w))
    }

    @Test fun sevenReadEraColourModesFirstSepiaDefaultAndSeparatePdfMode() {
        assertEquals(listOf("day", "night", "night_contrast", "sepia", "sepia_contrast", "twilight", "console"), ReaderThemes.readEra.map { it.id })
        assertEquals(ReaderThemes.readEra, ReaderThemes.all.take(7))
        val d = ReaderSettings()
        assertEquals("sepia", d.themeId)
        assertEquals("day", d.pdfThemeId)
        assertTrue(ReaderThemes.all.size >= 12) // Sutoor extras kept
        assertEquals(ReaderThemes.all.size, ReaderThemes.all.map { it.id }.toSet().size)
    }

    @Test fun dayNightToggleRemembersPrevious() {
        assertEquals("night" to "sepia", ReaderThemes.toggle("sepia", "night"))
        assertEquals("sepia" to "night", ReaderThemes.toggle("night", "sepia"))
        assertEquals("console" to "day", ReaderThemes.toggle("day", "console"))
        assertEquals("day" to "twilight", ReaderThemes.toggle("twilight", "console")) // prev dark → fall back to Day
        assertEquals("night" to "paper", ReaderThemes.toggle("paper", "mint"))
    }

    @Test fun fiveQuoteColoursInReadEraOrder() {
        assertEquals(5, Highlights.colors.size)
        assertEquals(Highlights.colors[4], Highlights.at(99))
        assertEquals(2, ReaderSettings().quoteColor) // amber
    }

    @Test fun pageIndicatorStyles() {
        assertEquals("15 of 19", PageIndicator.label("page", 15, 19, 0.7, "of"))
        assertEquals("15 of 19", PageIndicator.label("dot_line", 15, 19, 0.7, "of"))
        assertEquals("70%", PageIndicator.label("percent", 15, 19, 0.7, "of"))
        assertEquals("", PageIndicator.label("none", 15, 19, 0.7, "of"))
        assertEquals("42%", PageIndicator.label("page", 0, 0, 0.42, "of"))
        assertEquals("dot_line", ReaderSettings().indicatorHor); assertEquals("none", ReaderSettings().indicatorVer)
    }

    @Test fun chapterInfoAndTicks() {
        val hrefs = listOf("a", "a", "b", "b", "b", "c")
        assertEquals(ChapterInfo(2, 2, 3), Chapters.info(hrefs, 4))
        assertEquals(ChapterInfo(1, 1, 2), Chapters.info(hrefs, 1))
        assertEquals(ChapterInfo(3, 1, 1), Chapters.info(hrefs, 6))
        assertNull(Chapters.info(hrefs, 0)); assertNull(Chapters.info(hrefs, 7))
        assertEquals(listOf(2 / 6f, 5 / 6f), Chapters.ticks(hrefs, listOf("a", "b", "c", "zz")))
    }

    @Test fun pageHistoryBackForwardPin() {
        val h = PageHistory<Int>()
        assertFalse(h.canBack)
        h.jump(10)                   // jumped away from page 10 to, say, 50
        assertEquals(10, h.goBack(50)); assertTrue(h.canForward)
        assertEquals(50, h.goForward(10)); assertFalse(h.canForward)
        h.pin(50); h.pin(50)
        assertEquals(50, h.backTop)
        h.jump(60); assertFalse(h.canForward)
    }

    @Test fun ttsSplitsSentencesArabicAndLatin() {
        assertEquals(listOf("مرحباً.", "كيف حالك؟", "Fine!"), TtsText.split("مرحباً. كيف حالك؟ Fine!"))
        val long = "كلمة ".repeat(200)
        val parts = TtsText.split(long, 100)
        assertTrue(parts.all { it.length <= 100 }); assertEquals(long.trim().replace(" ", ""), parts.joinToString("").replace(" ", ""))
    }

    @Test fun sleepTimerAndBrightness() {
        assertEquals("1:05", SleepTimer.remainingLabel(65_000, 0))
        assertEquals("", SleepTimer.remainingLabel(0, 0))
        assertTrue(0 in SleepTimer.options && 60 in SleepTimer.options)
        assertEquals(-1f, Brightness.window(-1f)); assertEquals(0.01f, Brightness.window(0f))
        assertEquals(0f, Brightness.veilAlpha(0.5f), 0f); assertTrue(Brightness.veilAlpha(0f) > 0.5f)
    }

    @Test fun readEraDefaults() {
        val d = ReaderSettings()
        assertTrue(d.dayNightByTouch && d.bookmarkByTouch && d.volumeKeys && d.flipAnimation && d.flipByTouchHor && d.hyphenation)
        assertFalse(d.brightnessSwipe || d.flipByTouchVer || d.pdfTwoPages)
        assertTrue(d.pdfScroll) // PDF flips vertically by default
        assertFalse(d.scroll)   // reflowable flips horizontally
        assertEquals("justify", d.align)
    }
}
