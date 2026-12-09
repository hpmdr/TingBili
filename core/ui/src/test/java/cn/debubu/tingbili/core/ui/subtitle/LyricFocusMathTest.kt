package cn.debubu.tingbili.core.ui.subtitle

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricFocusMathTest {
    @Test
    fun `weight is smoothstep and saturates at boundaries`() {
        assertEquals(0f, LyricFocusMath.weight(100f, 100f), 0.0001f)
        assertEquals(1f, LyricFocusMath.weight(0f, 100f), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.weight(50f, 100f), 0.0001f)
        assertEquals(0f, LyricFocusMath.weight(0f, 0f), 0.0001f)
        assertEquals(1f, LyricFocusMath.weight(-10f, 100f), 0.0001f)
    }

    @Test
    fun `fullscreen and mini scale ranges differ`() {
        val full = SubtitleFocusConfig(SubtitleVariant.FULLSCREEN, scaleMaxPercent = 114)
        assertEquals(0.88f, full.scaleMin, 0.0001f)
        assertEquals(1.14f, full.scaleMax, 0.0001f)
        val mini = SubtitleFocusConfig(SubtitleVariant.MINI)
        assertEquals(0.96f, mini.scaleMin, 0.0001f)
        assertEquals(1.04f, mini.scaleMax, 0.0001f)
    }

    @Test
    fun `line progress clamps and falls back when end missing`() {
        assertEquals(0f, LyricFocusMath.lineProgress(100, 200, 400, 450), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.lineProgress(300, 200, 400, 450), 0.0001f)
        assertEquals(1f, LyricFocusMath.lineProgress(500, 200, 400, 450), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.lineProgress(325, 200, 0, 450), 0.0001f)
        assertEquals(0f, LyricFocusMath.lineProgress(325, 200, 0, 200), 0.0001f)
    }

    @Test
    fun `follow factor rises with dt and saturates`() {
        assertEquals(0f, LyricFocusMath.followFactor(0f), 0.0001f)
        assertEquals(1f - kotlin.math.exp(-(1f / 60f) * 8f), LyricFocusMath.followFactor(1f / 60f), 0.0001f)
        assertEquals(1f, LyricFocusMath.followFactor(10f), 0.01f)
    }
}