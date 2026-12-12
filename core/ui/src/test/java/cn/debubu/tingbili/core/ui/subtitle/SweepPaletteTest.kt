package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.ui.theme.lyricSweepSung
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SweepPaletteTest {

    private val primary = Color(0xFFEC407A)
    private val dim = Color(0xFF8D8D8D)

    @Test fun testClassicKeepsDimBaseAndPrimarySweep() {
        assertEquals(dim to primary, sweepPalette(SweepStyle.CLASSIC, true, primary, dim))
        assertEquals(dim to primary, sweepPalette(SweepStyle.CLASSIC, false, primary, dim))
    }

    @Test fun testBrightUsesPrimaryBaseAndThemeAdaptiveSweep() {
        assertEquals(primary to lyricSweepSung(primary, true), sweepPalette(SweepStyle.BRIGHT, true, primary, dim))
        assertEquals(primary to lyricSweepSung(primary, false), sweepPalette(SweepStyle.BRIGHT, false, primary, dim))
    }

    @Test fun testBrightSweepKeepsHueAndDeepensOrLightens() {
        val lightSweep = lyricSweepSung(primary, false)
        val darkSweep = lyricSweepSung(primary, true)
        // 浅色加深、深色提亮：强调方向永远是"暗淡 → 鲜明"
        assertTrue(lightSweep.luminance() < primary.luminance())
        assertTrue(darkSweep.luminance() > primary.luminance())
        // 同色相：粉 primary 的 R 通道最大，派生后保持 R 最大（不断成中性黑/纯白）
        assertTrue(lightSweep.red >= lightSweep.green && lightSweep.red >= lightSweep.blue)
        assertTrue(darkSweep.red >= darkSweep.green && darkSweep.red >= darkSweep.blue)
    }

    @Test fun testFromKeyFallsBackToClassic() {
        assertEquals(SweepStyle.CLASSIC, SweepStyle.fromKey(null))
        assertEquals(SweepStyle.CLASSIC, SweepStyle.fromKey("nope"))
        assertEquals(SweepStyle.BRIGHT, SweepStyle.fromKey("BRIGHT"))
    }
}
