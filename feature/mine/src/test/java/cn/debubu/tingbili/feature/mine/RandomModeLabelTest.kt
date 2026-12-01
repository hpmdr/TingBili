package cn.debubu.tingbili.feature.mine

import cn.debubu.tingbili.core.data.model.RandomPlayMode
import org.junit.Assert.assertEquals
import org.junit.Test

/** 播放设置行内的随机方式简称（完整说明在「随机与循环」子页）。 */
class RandomModeLabelTest {
    @Test
    fun `random mode short labels`() {
        assertEquals("洗牌", randomModeShort(RandomPlayMode.SHUFFLE))
        assertEquals("纯随机", randomModeShort(RandomPlayMode.PURE_RANDOM))
    }
}
