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
    fun `fullscreen and mini scale ranges differ but share focus radius`() {
        val full = SubtitleFocusConfig(SubtitleVariant.FULLSCREEN, radiusPercent = 50, scaleMaxPercent = 114)
        assertEquals(0.88f, full.scaleMin, 0.0001f)
        assertEquals(1.14f, full.scaleMax, 0.0001f)
        assertEquals(50, full.radiusPercent)
        val mini = SubtitleFocusConfig(SubtitleVariant.MINI, radiusPercent = 50)
        assertEquals(0.96f, mini.scaleMin, 0.0001f)
        assertEquals(1.04f, mini.scaleMax, 0.0001f)
        assertEquals(50, mini.radiusPercent)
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
    fun `sweep progress starts at zero and finishes early with lead`() {
        // 无偏移 = 原逻辑。
        assertEquals(0f, LyricFocusMath.sweepProgress(200, 200, 1200, 1500, 0), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.sweepProgress(700, 200, 1200, 1500, 0), 0.0001f)
        // 提前 400：行首仍为 0（不跳过前几个字），中段更快，行尾提前亮满。
        assertEquals(0f, LyricFocusMath.sweepProgress(200, 200, 1200, 1500, 400), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.sweepProgress(500, 200, 1200, 1500, 400), 0.0001f)
        assertEquals(1f, LyricFocusMath.sweepProgress(800, 200, 1200, 1500, 400), 0.0001f)
        // 延后：行首钳在 0，整体慢半拍。
        assertEquals(0f, LyricFocusMath.sweepProgress(200, 200, 1200, 1500, -400), 0.0001f)
        assertEquals(0.1f, LyricFocusMath.sweepProgress(700, 200, 1200, 1500, -400), 0.0001f)
        // 短句配大提前量：有效时长兜底为整行 1/4，不瞬满。
        assertEquals(0.5f, LyricFocusMath.sweepProgress(250, 200, 600, 600, 1000), 0.0001f)
    }

    @Test
    fun `focus epsilon filters jitter but passes real change`() {
        assertEquals(false, LyricFocusMath.focusChanged(0.5f, 0.502f))
        assertEquals(false, LyricFocusMath.focusChanged(0.5f, 0.5f))
        assertEquals(true, LyricFocusMath.focusChanged(0.5f, 0.506f))
        assertEquals(true, LyricFocusMath.focusChanged(0f, 1f))
    }

    @Test
    fun `follow factor rises with dt and saturates`() {
        assertEquals(0f, LyricFocusMath.followFactor(0f), 0.0001f)
        assertEquals(1f - kotlin.math.exp(-(1f / 60f) * 8f), LyricFocusMath.followFactor(1f / 60f), 0.0001f)
        assertEquals(1f, LyricFocusMath.followFactor(10f), 0.01f)
    }
}