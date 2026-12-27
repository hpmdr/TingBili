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
    fun `anchored focus gives full weight only at anchor and caps elsewhere`() {
        val extent = 100f
        // 行顶贴锚线：增益满格，与 base 无关
        assertEquals(1f, LyricFocusMath.anchoredFocus(0.2f, 0f, extent), 0.0001f)
        assertEquals(1f, LyricFocusMath.anchoredFocus(0.98f, 0f, extent), 0.0001f)
        // 距锚线 ≥ 一个行高：增益归零，只剩封顶后的 base（停稳时邻行/远行）
        assertEquals(0.5f, LyricFocusMath.anchoredFocus(0.98f, extent, extent), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.anchoredFocus(0.98f, -extent, extent), 0.0001f)
        assertEquals(0.12f, LyricFocusMath.anchoredFocus(0.12f, 500f, extent), 0.0001f)
        // 半行高处：boost = smoothstep(0.5) = 0.5（与 weight 同公式）
        assertEquals(0.75f, LyricFocusMath.anchoredFocus(0.9f, extent / 2f, extent), 0.0001f)
        // 未量测行高：只给封顶值
        assertEquals(0.5f, LyricFocusMath.anchoredFocus(0.9f, 0f, 0f), 0.0001f)
        assertEquals(0.3f, LyricFocusMath.anchoredFocus(0.3f, 0f, -1f), 0.0001f)
    }

    @Test
    fun `anchored focus is continuous and monotonic as top approaches anchor`() {
        // 换行滚动途中行顶连续移动 → e 必须单调、无跳变（旧锁行在切行帧有 0.5→1 的阶跃）
        val extent = 120f
        var prev = -1f
        var d = extent
        while (d >= 0f) {
            val e = LyricFocusMath.anchoredFocus(0.9f, d, extent)
            assertEquals(true, e >= prev && e in 0.5f..1f)
            // 连续性：相邻采样（1px 步进）变化量远小于旧阶跃的 0.5
            if (prev >= 0f) assertEquals(true, e - prev < 0.05f)
            prev = e
            d -= 1f
        }
        assertEquals(1f, prev, 0.0001f)
    }

    @Test
    fun `follow factor rises with dt and saturates`() {
        assertEquals(0f, LyricFocusMath.followFactor(0f), 0.0001f)
        assertEquals(
            1f - kotlin.math.exp(-(1f / 60f) * LyricFocusMath.FOLLOW_TIME_CONSTANT),
            LyricFocusMath.followFactor(1f / 60f),
            0.0001f,
        )
        // 显式传入旧常数 8 仍等价于旧公式（保留可调能力）
        assertEquals(
            1f - kotlin.math.exp(-(1f / 60f) * 8f),
            LyricFocusMath.followFactor(1f / 60f, 8f),
            0.0001f,
        )
        assertEquals(1f, LyricFocusMath.followFactor(10f), 0.01f)
    }

    @Test
    fun `follow factor converges line switch bounded and stays smooth`() {
        // 切行 100px 偏差：60fps 逐帧指数逼近应在 ~0.33s（≤25 帧）内进入 0.5px 死区，
        // 且首帧步进不超过 30%（平滑推进，不一步跳到位）。
        val dt = 1f / 60f
        val k = LyricFocusMath.followFactor(dt)
        assertEquals(true, k > 0.15f && k < 0.30f)
        var remaining = 100f
        var frames = 0
        while (remaining > 0.5f && frames < 120) {
            remaining -= remaining * k
            frames++
        }
        assertEquals(true, frames in 10..25)
        assertEquals(true, LyricFocusMath.FOLLOW_TIME_CONSTANT in 14f..18f)
    }
}