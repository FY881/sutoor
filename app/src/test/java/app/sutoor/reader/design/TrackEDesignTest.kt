package app.sutoor.reader.design

import app.sutoor.reader.ui.design.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TrackEDesignTest {
    private val allSpecs = AppThemes.all + AppThemes.seasonal + AppThemes.celebration + AppThemes.kids

    @Test fun twentyFourThemes_twelveFreeTwelvePlus() {
        assertEquals(24, AppThemes.all.size)
        assertEquals(12, AppThemes.free.size)
        assertEquals(12, AppThemes.plus.size)
        assertEquals((1..24).toList(), AppThemes.all.map { it.number })
        assertEquals(AppThemes.all.size, AppThemes.all.map { it.id }.toSet().size)
    }

    @Test fun everyTheme_bodyTextPassesWcagAA() {
        for (s in allSpecs) {
            val text = ThemeFactory.textOn(s.bg)
            assertTrue("${s.id} text/bg", ColorMath.contrast(text, s.bg) >= 4.5)
            assertTrue("${s.id} text/card", ColorMath.contrast(text, s.card) >= 4.5)
            assertTrue("${s.id} text/bar", ColorMath.contrast(text, ThemeFactory.readableBar(s)) >= 4.5)
        }
    }

    @Test fun everyTheme_accentReadsOnCard_andGlassKeepsContrastOverMesh() {
        for (s in allSpecs) {
            for (accent in listOf(Accents.AUTO) + Accents.all.map { it.id }) {
                val a = ThemeFactory.resolveAccent(s, accent)
                assertTrue("${s.id}/$accent accent", ColorMath.contrast(a, s.card) >= 3.0)
            }
            val text = ThemeFactory.textOn(s.bg)
            val behind = listOf(s.bg) + ThemeFactory.meshOf(s)
            val alpha = ColorMath.adaptiveTintAlpha(text, s.card, behind)
            for (b in behind) assertTrue("${s.id} glass over ${ColorMath.hex(b)}", ColorMath.contrast(text, ColorMath.over(s.card, alpha, b)) >= 4.5)
        }
    }

    @Test fun buildProducesGlassForEveryTheme() {
        for (s in allSpecs) {
            val b = ThemeFactory.build(s, Accents.AUTO, reduceTransparency = false)
            assertEquals(s.dark, b.dark)
            val solid = ThemeFactory.build(s, Accents.AUTO, reduceTransparency = true)
            assertTrue(solid.glass.flat)
            assertEquals(1f, solid.glass.tint.alpha, 0.001f)
        }
        assertTrue(ThemeFactory.build(AppThemes.byId("classic")).glass.flat)
    }

    @Test fun colorMath() {
        assertEquals(21.0, ColorMath.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
        assertEquals(0xFF112233.toInt(), ColorMath.parse("#112233"))
        assertNull(ColorMath.parse("#12"))
        val fixed = ColorMath.nearestPassing(0xFF888888.toInt(), 0xFFFFFFFF.toInt())
        assertTrue(ColorMath.contrast(fixed, 0xFFFFFFFF.toInt()) >= 4.5)
    }

    @Test fun customTheme_wcagGate_json_counterpart() {
        val bad = CustomTheme(pageBg = 0xFFFFFFFF.toInt(), text = 0xFFDDDDDD.toInt())
        assertFalse(bad.isValid)
        assertTrue(bad.fixed().isValid)
        val ok = CustomTheme()
        assertTrue(ok.isValid)
        val back = CustomTheme.fromJson(ok.toJson())
        assertEquals(ok, back)
        assertNull(CustomTheme.fromJson("not json"))
        val dark = ok.counterpart()
        assertTrue(dark.dark)
        assertTrue(dark.isValid)
    }

    @Test fun seasonalCalendar() {
        // Umm al-Qura: 1 Ramadan 1447 = 18 Feb 2026, 1 Shawwal = 20 Mar 2026, 10 Dhu al-Hijjah ≈ 27 May 2026
        assertTrue(SeasonalCalendar.isRamadan(LocalDate.of(2026, 3, 1)))
        assertFalse(SeasonalCalendar.isRamadan(LocalDate.of(2026, 6, 15)))
        assertTrue(SeasonalCalendar.isLastTenNights(LocalDate.of(2026, 3, 14)))
        assertFalse(SeasonalCalendar.isLastTenNights(LocalDate.of(2026, 2, 25)))
        assertTrue(SeasonalCalendar.isEid(LocalDate.of(2026, 3, 21)))
        assertTrue(SeasonalCalendar.isEid(LocalDate.of(2026, 5, 28)))
        assertEquals("season_ramadan", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 3, 1)))
        assertEquals("season_lastten", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 3, 14)))
        assertEquals("season_eid", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 3, 21)))
        assertEquals("season_winter", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 1, 10)))
        assertEquals("day_book", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 4, 23)))
        assertEquals("day_arabic", SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 12, 18)))
        assertNull(SeasonalCalendar.seasonalThemeId(LocalDate.of(2026, 7, 10)))
        // one suggestion per season instance
        assertEquals(SeasonalCalendar.seasonKey(LocalDate.of(2026, 2, 20)), SeasonalCalendar.seasonKey(LocalDate.of(2026, 3, 10)))
        assertEquals("winter_2025", SeasonalCalendar.seasonKey(LocalDate.of(2026, 1, 5)))
        assertEquals("winter_2026", SeasonalCalendar.seasonKey(LocalDate.of(2026, 12, 20)))
    }

    @Test fun resolver_plusGate_seasonalOverlay_modeTheme() {
        val prev = PlusAccess.debugUnlock
        try {
            PlusAccess.debugUnlock = false
            PlusAccess.source = PlusSource { false }
            val s = DesignSettings(seasonal = true)
            val july = LocalDate.of(2026, 7, 10)
            assertNull("plus theme locked", DesignResolver.resolve("lapis", s, july, { false }, null))
            assertEquals("nile", DesignResolver.resolve("nile", s, july, { false }, null)?.id)
            assertNull("legacy path", DesignResolver.resolve("teal", s, july, { false }, null))
            PlusAccess.source = PlusSource { true }
            assertEquals("lapis", DesignResolver.resolve("lapis", s, july, { false }, null)?.id)
            val ramadan = LocalDate.of(2026, 3, 1)
            assertNull("not accepted yet", DesignResolver.resolve("teal", s, ramadan, { false }, null))
            assertEquals("season_ramadan", DesignResolver.resolve("teal", s, ramadan, { true }, null)?.id)
            assertNull("switch off", DesignResolver.resolve("teal", s.copy(seasonal = false), ramadan, { true }, null))
            assertEquals("day_book", DesignResolver.resolve("teal", s, LocalDate.of(2026, 4, 23), { false }, null)?.id)
            assertEquals("kids", DesignResolver.resolve("lapis", s, july, { false }, true, modeTheme = "kids")?.id)
        } finally { PlusAccess.debugUnlock = prev; PlusAccess.source = PlusSource { false } }
    }

    @Test fun icons_tenPlusOriginal_oneEnabled() {
        assertEquals(11, AppIcons.all.size)
        assertEquals(5, AppIcons.all.count { it.tier == Tier.FREE })
        assertEquals(6, AppIcons.all.count { it.tier == Tier.PLUS })
        val st = AppIcons.states("lapis")
        assertEquals(1, st.values.count { it })
        assertTrue(st["app.sutoor.reader.IconLapis"]!!)
        assertEquals(1, AppIcons.states("unknown").values.count { it })
    }

    @Test fun motion_haptics_pageTurn_emoji() {
        assertEquals(Motion.REDUCED_FADE, Motion.durationFor(Motion.LONG, true))
        assertEquals(Motion.LONG, Motion.durationFor(Motion.LONG, false))
        assertTrue(SutoorHaptics.plan(HapticEvent.QUOTE, 34, true, false) is HapticPlan.Constant)
        assertEquals(HapticPlan.None, SutoorHaptics.plan(HapticEvent.PAGE_TURN, 34, true, false))
        assertEquals(HapticPlan.None, SutoorHaptics.plan(HapticEvent.QUOTE, 34, false, true))
        assertEquals(HapticPlan.None, SutoorHaptics.plan(HapticEvent.QUOTE, 34, true, true, background = true))
        assertEquals("SEGMENT_TICK", (SutoorHaptics.plan(HapticEvent.CHAPTER_TICK, 34, true, false) as HapticPlan.Constant).name)
        assertEquals("CLOCK_TICK", (SutoorHaptics.plan(HapticEvent.CHAPTER_TICK, 30, true, false) as HapticPlan.Constant).name)
        assertEquals(PageTurnStyle.NONE, PageTurnRules.effective(PageTurnStyle.CURL, scrolling = false, reducedMotion = false, quranMode = true, plus = true))
        assertEquals(PageTurnStyle.FADE, PageTurnRules.effective(PageTurnStyle.SLIDE, false, true, false, true))
        assertEquals(PageTurnStyle.SLIDE, PageTurnRules.effective(PageTurnStyle.CURL, false, false, false, plus = false))
        assertEquals(PageTurnStyle.NONE, PageTurnRules.effective(PageTurnStyle.SLIDE, scrolling = true, reducedMotion = false, quranMode = false, plus = true))
        assertFalse(EmojiRules.allowed(EmojiPlacement.DESTRUCTIVE_ACTION))
        assertFalse(EmojiRules.allowed(EmojiPlacement.CARD, kidsMode = true, emojiName = "Skull"))
        assertTrue(EmojiRules.allowed(EmojiPlacement.CARD, kidsMode = true, emojiName = "Books"))
    }

    @Test fun scriptTypeScale() {
        assertTrue(ScriptScale.forLanguage("ur").lineHeight > ScriptScale.forLanguage("ar").lineHeight)
        assertTrue(ScriptScale.forLanguage("ar").lineHeight > ScriptScale.forLanguage("en").lineHeight)
        assertEquals(2, ScriptScale.forLanguage("ur").sizeDeltaSp)
        assertEquals(ScriptScale.forLanguage("fa").lineHeight, 1.8f, 0.001f)
    }

    @Test fun adaptiveLayout() {
        assertEquals(LayoutKind.SINGLE, AdaptiveLayout.kind(400, 800, tabletop = false))
        assertEquals(LayoutKind.TWO_PANE, AdaptiveLayout.kind(900, 700, tabletop = false))
        assertEquals(LayoutKind.TABLETOP, AdaptiveLayout.kind(900, 700, tabletop = true))
    }
}
