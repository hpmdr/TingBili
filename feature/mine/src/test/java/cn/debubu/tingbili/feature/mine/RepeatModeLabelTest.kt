package cn.debubu.tingbili.feature.mine

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 循环方式三档的展示文案。
 *
 * 底层早就有 REPEAT_MODE_OFF/ONE/ALL 三态与持久化，但界面上一直没有入口，
 * 这次在「播放设置」里补了一行。文案必须与 PlaybackState 常量一一对应——
 * 错位会让用户选了「单曲循环」实际是「列表循环」，比没有入口更糟。
 */
class RepeatModeLabelTest {

    @Test
    fun `off maps to no repeat`() {
        assertEquals("不循环", repeatModeLabel(cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_OFF))
    }

    @Test
    fun `one maps to single track repeat`() {
        assertEquals("单曲循环", repeatModeLabel(cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_ONE))
    }

    @Test
    fun `all maps to list repeat`() {
        assertEquals("列表循环", repeatModeLabel(cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_ALL))
    }

    @Test
    fun `unknown value falls back to no repeat`() {
        // 落盘值理论上被 coerceIn(0,2) 约束过，但备份恢复可能带来越界值，不能崩也不能瞎显示
        assertEquals("不循环", repeatModeLabel(-1))
        assertEquals("不循环", repeatModeLabel(99))
    }

    @Test
    fun `three modes are distinct labels`() {
        val labels = listOf(
            cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_OFF,
            cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_ONE,
            cn.debubu.tingbili.core.media.PlaybackState.REPEAT_MODE_ALL,
        ).map { repeatModeLabel(it) }
        assertEquals(listOf("不循环", "单曲循环", "列表循环"), labels)
        assertEquals(labels.size, labels.toSet().size)
    }

    /** 播放设置行内的随机方式简称（完整说明在「随机与循环」子页） */
    @Test
    fun `random mode short labels`() {
        assertEquals("洗牌", randomModeShort(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE))
        assertEquals("纯随机", randomModeShort(cn.debubu.tingbili.core.data.model.RandomPlayMode.PURE_RANDOM))
    }
}
