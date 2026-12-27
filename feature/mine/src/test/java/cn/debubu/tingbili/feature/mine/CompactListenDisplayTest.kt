package cn.debubu.tingbili.feature.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 宽窗左栏资料卡收听时长：标签与数值分行，保证 232dp 左栏数值可见。 */
class CompactListenDisplayTest {

    @Test
    fun `zero listen time shows guidance without value`() {
        val display = compactListenDisplay(0L)
        assertEquals("开始收听，积累你的收听时长", display.label)
        assertNull(display.value)
    }

    @Test
    fun `under one hour shows minutes`() {
        val display = compactListenDisplay(30L * 60_000L)
        assertEquals("已累计听视频", display.label)
        assertEquals("30 分钟", display.value)
    }

    @Test
    fun `one hour and above shows hours with one decimal`() {
        val display = compactListenDisplay(90L * 60_000L)
        assertEquals("已累计听视频", display.label)
        assertEquals("1.5 小时", display.value)
    }
}
