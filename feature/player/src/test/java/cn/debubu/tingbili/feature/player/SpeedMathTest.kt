package cn.debubu.tingbili.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** 倍速纯函数单测：量化/钳制/格式化/语速标签，不依赖 Compose 与播放器。 */
class SpeedMathTest {

    @Test
    fun `normalize clamps below min and above max`() {
        assertEquals(0.5f, normalizeSpeed(0.4f), 0.0001f)
        assertEquals(0.5f, normalizeSpeed(-1f), 0.0001f)
        assertEquals(3.0f, normalizeSpeed(3.1f), 0.0001f)
        assertEquals(3.0f, normalizeSpeed(99f), 0.0001f)
    }

    @Test
    fun `normalize snaps to step without float drift`() {
        // 1.0f + 0.05f 在 Float 下是 1.0500001，必须收敛回 1.05
        assertEquals(1.05f, normalizeSpeed(1.0f + 0.05f), 0.0001f)
        // 非档位值就近吸附
        assertEquals(1.25f, normalizeSpeed(1.234f), 0.0001f)
        assertEquals(1.2f, normalizeSpeed(1.22f), 0.0001f)
        assertEquals(1.0f, normalizeSpeed(1.0f), 0.0001f)
        assertEquals(2.0f, normalizeSpeed(2.0f), 0.0001f)
    }

    @Test
    fun `normalize guards non finite input`() {
        assertEquals(1f, normalizeSpeed(Float.NaN), 0.0001f)
        assertEquals(1f, normalizeSpeed(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(1f, normalizeSpeed(Float.NEGATIVE_INFINITY), 0.0001f)
    }

    @Test
    fun `compact format keeps one decimal when possible`() {
        assertEquals("1.0x", formatSpeedCompact(1.0f))
        assertEquals("2.0x", formatSpeedCompact(2.0f))
        assertEquals("1.1x", formatSpeedCompact(1.1f))
        assertEquals("1.5x", formatSpeedCompact(1.5f))
        assertEquals("1.25x", formatSpeedCompact(1.25f))
        assertEquals("1.05x", formatSpeedCompact(1.05f))
    }

    @Test
    fun `detailed format always two decimals`() {
        assertEquals("1.00", formatSpeedDetailed(1.0f))
        assertEquals("1.25", formatSpeedDetailed(1.25f))
        assertEquals("1.05", formatSpeedDetailed(1.05f))
        assertEquals("3.00", formatSpeedDetailed(3.0f))
    }

    @Test
    fun `speed description thresholds`() {
        assertEquals("慢速精听", speedDescription(0.5f))
        assertEquals("正常语速", speedDescription(1.0f))
        assertEquals("轻快省时", speedDescription(1.25f))
        assertEquals("轻快省时", speedDescription(1.35f))
        assertEquals("高效信息流", speedDescription(1.5f))
        assertEquals("高效信息流", speedDescription(1.85f))
        assertEquals("极速刷播客", speedDescription(2.0f))
        assertEquals("极速刷播客", speedDescription(3.0f))
    }
}
