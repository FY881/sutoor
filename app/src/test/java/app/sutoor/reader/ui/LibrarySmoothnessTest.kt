package app.sutoor.reader.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.1 library smoothness: covers are decoded at the size they are drawn ([CoverMath]). */
class LibrarySmoothnessTest {
    @Test fun bucketRoundsUpTo128() {
        assertEquals(0, CoverMath.bucket(0))
        assertEquals(0, CoverMath.bucket(-5))
        assertEquals(128, CoverMath.bucket(1))
        assertEquals(128, CoverMath.bucket(128))
        assertEquals(256, CoverMath.bucket(129))
        assertEquals(384, CoverMath.bucket(300))
    }

    @Test fun sampleSizeKeepsLongerSideAtLeastWanted() {
        assertEquals(1, CoverMath.sampleSize(600, 900, 1000)) // already smaller: never upscale-sample
        assertEquals(1, CoverMath.sampleSize(600, 900, 900))
        assertEquals(2, CoverMath.sampleSize(1600, 2400, 1000))
        assertEquals(8, CoverMath.sampleSize(1600, 2400, 256))
        for (want in listOf(64, 128, 200, 384, 512, 777)) {
            val s = CoverMath.sampleSize(1600, 2400, want)
            assertTrue("power of two", s and (s - 1) == 0)
            assertTrue("sharp enough for $want", 2400 / s >= want)
            assertTrue("not wastefully large for $want", 2400 / (s * 2) < want)
        }
    }

    @Test fun sampleSizeIgnoresBadInput() {
        assertEquals(1, CoverMath.sampleSize(0, 100, 50))
        assertEquals(1, CoverMath.sampleSize(100, -1, 50))
        assertEquals(1, CoverMath.sampleSize(100, 100, 0))
    }

    @Test fun landscapeUsesLongerSide() {
        assertEquals(4, CoverMath.sampleSize(2400, 1600, 512))
    }
}
