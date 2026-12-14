package app.sutoor.reader

import app.sutoor.reader.reader.pdf.PdfRenderMath
import app.sutoor.reader.ui.glass.DeviceSpec
import app.sutoor.reader.ui.glass.DeviceTier
import app.sutoor.reader.ui.glass.DeviceTiers
import app.sutoor.reader.ui.glass.GlassEffectsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** perf-reading-2026-12: device-tier effect decisions and PDF render-size / cache math. */
class ReadingPerfTest {
    private val GB = DeviceTiers.GB
    // Galaxy Tab A7 10.4 (SM-T505): Android 12, 3 GB, memoryClass 256, no media performance class
    private val tabA7 = DeviceSpec(sdk = 31, lowRam = false, memoryClassMb = 256, totalMemBytes = 3L * GB - 200L * 1024 * 1024, mediaPerformanceClass = 0)
    private val mid = DeviceSpec(sdk = 33, lowRam = false, memoryClassMb = 256, totalMemBytes = 4L * GB, mediaPerformanceClass = 0)
    private val flagship = DeviceSpec(sdk = 34, lowRam = false, memoryClassMb = 512, totalMemBytes = 8L * GB, mediaPerformanceClass = 0)
    private val mpc = DeviceSpec(sdk = 33, lowRam = false, memoryClassMb = 256, totalMemBytes = 4L * GB, mediaPerformanceClass = 33)
    private val goEdition = DeviceSpec(sdk = 33, lowRam = true, memoryClassMb = 96, totalMemBytes = 2L * GB, mediaPerformanceClass = 0)

    @Test fun tiers() {
        assertEquals(DeviceTier.LOW, DeviceTiers.decide(tabA7))
        assertEquals(DeviceTier.LOW, DeviceTiers.decide(goEdition))
        assertEquals(DeviceTier.MID, DeviceTiers.decide(mid))
        assertEquals(DeviceTier.HIGH, DeviceTiers.decide(flagship))
        assertEquals(DeviceTier.HIGH, DeviceTiers.decide(mpc))
        // lowRam wins even with lots of memory
        assertEquals(DeviceTier.LOW, DeviceTiers.decide(flagship.copy(lowRam = true)))
        // unknown memory (0) does not by itself force LOW
        assertEquals(DeviceTier.MID, DeviceTiers.decide(mid.copy(totalMemBytes = 0)))
    }

    @Test fun autoOnTabA7IsCalm() {
        val e = DeviceTiers.effects(tabA7, GlassEffectsMode.AUTO)
        assertFalse(e.liveBlur); assertFalse(e.refraction); assertFalse(e.animatedMesh); assertFalse(e.tilt); assertFalse(e.grain); assertFalse(e.curl)
    }

    @Test fun autoOnMidHasNoLiveBlur() {
        val e = DeviceTiers.effects(mid, GlassEffectsMode.AUTO)
        assertFalse(e.liveBlur); assertFalse(e.animatedMesh); assertTrue(e.grain); assertTrue(e.curl)
    }

    @Test fun autoOnFlagshipKeepsGlassButStaticMesh() {
        val e = DeviceTiers.effects(flagship, GlassEffectsMode.AUTO)
        assertTrue(e.liveBlur); assertTrue(e.refraction); assertTrue(e.tilt)
        assertFalse("mesh is static by default everywhere", e.animatedMesh)
    }

    @Test fun userOverrides() {
        val off = DeviceTiers.effects(flagship, GlassEffectsMode.OFF)
        assertFalse(off.liveBlur); assertFalse(off.refraction); assertFalse(off.tilt); assertFalse(off.grain); assertFalse(off.animatedMesh)
        val onLow = DeviceTiers.effects(tabA7, GlassEffectsMode.ON)
        assertTrue("forced on: blur where the OS can", onLow.liveBlur)
        assertFalse("Android 12 has no RuntimeShader", onLow.refraction)
        assertFalse("never animate the mesh on a low-tier device", onLow.animatedMesh)
        assertFalse(DeviceTiers.effects(tabA7.copy(sdk = 30), GlassEffectsMode.ON).liveBlur)
        assertTrue(DeviceTiers.effects(mid, GlassEffectsMode.ON).animatedMesh)
        assertEquals(GlassEffectsMode.AUTO, GlassEffectsMode.parse(null))
        assertEquals(GlassEffectsMode.OFF, GlassEffectsMode.parse("off"))
        assertEquals(GlassEffectsMode.AUTO, GlassEffectsMode.parse("bogus"))
    }

    @Test fun scaleBucketsAreStableDuringPinch() {
        assertEquals(1f, PdfRenderMath.scaleBucket(0.8f), 0f)
        assertEquals(1f, PdfRenderMath.scaleBucket(1f), 0f)
        assertEquals(1.25f, PdfRenderMath.scaleBucket(1.01f), 0f)
        assertEquals(1.25f, PdfRenderMath.scaleBucket(1.25f), 0f)
        assertEquals(1.5f, PdfRenderMath.scaleBucket(1.3f), 0f)
        assertEquals(1.5f, PdfRenderMath.scaleBucket(4f), 0f)
        // a pinch from 1.0 to 1.5 asks for at most 3 distinct widths (was one per frame)
        val widths = (0..50).map { PdfRenderMath.baseWidth(1200f, 1f + it / 100f) }.toSet()
        assertTrue(widths.size <= 3)
        assertEquals(setOf(1200, 1500, 1800), widths)
    }

    @Test fun baseNeverUpscalesBelowDetailThreshold() {
        for (z in listOf(1f, 1.1f, 1.37f, 1.5f)) {
            val w = PdfRenderMath.baseWidth(1000f, z)
            assertTrue("zoom $z rendered $w", w >= (1000f * z).toInt())
        }
        assertFalse(PdfRenderMath.needsDetail(1.5f))
        assertTrue(PdfRenderMath.needsDetail(1.6f))
        assertEquals(PdfRenderMath.MAX_W, PdfRenderMath.baseWidth(5000f, 1f))
        assertEquals(PdfRenderMath.MIN_W, PdfRenderMath.baseWidth(10f, 1f))
        assertEquals(1414, PdfRenderMath.heightFor(1000, 1000f / 1414f))
    }

    @Test fun cacheBudget() {
        val mb = 1024L * 1024L
        val screen = PdfRenderMath.bitmapBytes(1200, 2000) // Tab A7 portrait ≈ 9.2 MB
        // 256 MB heap: 1/8 = 32 MB < 4 screens (36.6 MB) → 4 screens, under the 1/4 cap
        assertEquals(screen * 4, PdfRenderMath.cacheBytes(256 * mb, screen).toLong())
        // small heap: capped at 1/4 of it
        assertEquals(32 * mb, PdfRenderMath.cacheBytes(128 * mb, screen).toLong())
        // huge heap: 160 MB ceiling
        assertEquals(160 * mb, PdfRenderMath.cacheBytes(4096 * mb, screen).toLong())
        // before the view is measured: 1/8 of the heap
        assertEquals(32 * mb, PdfRenderMath.cacheBytes(256 * mb, 0).toLong())
        assertTrue(PdfRenderMath.fits(2600, 3700))
        assertFalse(PdfRenderMath.fits(5000, 5000))
        assertFalse(PdfRenderMath.fits(0, 10))
    }

    @Test fun fallbackPrefersSharpest() {
        assertNull(PdfRenderMath.bestFallback(emptyList(), 1200))
        assertEquals(1200, PdfRenderMath.bestFallback(listOf(800, 1200, 1800), 1200))
        assertEquals(1500, PdfRenderMath.bestFallback(listOf(800, 1500, 1800), 1200)) // smallest larger = crisp downscale
        assertEquals(1000, PdfRenderMath.bestFallback(listOf(600, 1000), 1200))       // else the widest smaller
    }
}
