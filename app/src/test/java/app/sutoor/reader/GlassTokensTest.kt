package app.sutoor.reader

import app.sutoor.reader.ui.glass.ClassicFlat
import app.sutoor.reader.ui.glass.E3
import app.sutoor.reader.ui.glass.ReadEra
import app.sutoor.reader.ui.glass.TealGlass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTokensTest {
    @Test fun emojiSetIsCuratedAndUnique() {
        assertTrue("at least 60 3D emoji", E3.entries.size >= 60)
        assertEquals(E3.entries.size, E3.entries.map { it.res }.toSet().size)
    }

    @Test fun readEraPalette() {
        assertEquals(ReadEra.PageBg, TealGlass.meshBase)
        assertEquals(ReadEra.Amber, TealGlass.accent)
        assertTrue(ClassicFlat.flat)
        assertEquals(ReadEra.Bar, ClassicFlat.bar)
    }
}
