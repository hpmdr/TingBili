package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.ui.graphics.Color
import cn.debubu.tingbili.core.data.model.SweepStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class SweepPaletteTest {

    private val primary = Color(0xFFEC407A)
    private val dim = Color(0xFF8D8D8D)

    @Test fun testClassicKeepsDimBaseAndPrimarySweep() {
        assertEquals(dim to primary, sweepPalette(SweepStyle.CLASSIC, true, primary, dim))
        assertEquals(dim to primary, sweepPalette(SweepStyle.CLASSIC, false, primary, dim))
    }

    @Test fun testBrightUsesPrimaryBaseAndThemeAdaptiveSweep() {
        assertEquals(primary to Color.White, sweepPalette(SweepStyle.BRIGHT, true, primary, dim))
        assertEquals(primary to Color(0xFF1A1C1E), sweepPalette(SweepStyle.BRIGHT, false, primary, dim))
    }

    @Test fun testFromKeyFallsBackToClassic() {
        assertEquals(SweepStyle.CLASSIC, SweepStyle.fromKey(null))
        assertEquals(SweepStyle.CLASSIC, SweepStyle.fromKey("nope"))
        assertEquals(SweepStyle.BRIGHT, SweepStyle.fromKey("BRIGHT"))
    }
}
