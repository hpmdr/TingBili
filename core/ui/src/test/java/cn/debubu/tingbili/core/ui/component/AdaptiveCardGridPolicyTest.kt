package cn.debubu.tingbili.core.ui.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * R3 列表网格列数策略：`resolveAdaptiveGridColumns`（含 2x 字体回退单列）。
 * 口径：minCell 340dp + 间距 12dp、封顶 3 列；fontScale > 1.3 直接 1 列。
 */
class AdaptiveCardGridPolicyTest {

    @Test
    fun `representative container widths map to expected column counts`() {
        assertEquals(1, resolveAdaptiveGridColumns(412.dp))
        assertEquals(2, resolveAdaptiveGridColumns(720.dp))
        assertEquals(2, resolveAdaptiveGridColumns(904.dp))
        assertEquals(3, resolveAdaptiveGridColumns(1280.dp))
        assertEquals(3, resolveAdaptiveGridColumns(1600.dp))
    }

    @Test
    fun `large font scale falls back to single column`() {
        for (fontScale in listOf(1.5f, 2.0f)) {
            assertEquals("412 @$fontScale", 1, resolveAdaptiveGridColumns(412.dp, fontScale))
            assertEquals("720 @$fontScale", 1, resolveAdaptiveGridColumns(720.dp, fontScale))
            assertEquals("904 @$fontScale", 1, resolveAdaptiveGridColumns(904.dp, fontScale))
            assertEquals("1280 @$fontScale", 1, resolveAdaptiveGridColumns(1280.dp, fontScale))
            assertEquals("1600 @$fontScale", 1, resolveAdaptiveGridColumns(1600.dp, fontScale))
        }
    }

    @Test
    fun `font scale 1_3 still follows container width`() {
        assertEquals(1, resolveAdaptiveGridColumns(412.dp, fontScale = 1.3f))
        assertEquals(2, resolveAdaptiveGridColumns(720.dp, fontScale = 1.3f))
        assertEquals(2, resolveAdaptiveGridColumns(904.dp, fontScale = 1.3f))
        assertEquals(3, resolveAdaptiveGridColumns(1280.dp, fontScale = 1.3f))
        assertEquals(3, resolveAdaptiveGridColumns(1600.dp, fontScale = 1.3f))
    }

    @Test
    fun `column boundaries follow min cell plus spacing formula`() {
        // 2 列需 线宽 >= 2*340 + 12 = 692；3 列需 >= 3*340 + 2*12 = 1044
        assertEquals(1, resolveAdaptiveGridColumns(691.dp))
        assertEquals(2, resolveAdaptiveGridColumns(692.dp))
        assertEquals(2, resolveAdaptiveGridColumns(1043.dp))
        assertEquals(3, resolveAdaptiveGridColumns(1044.dp))
        // 封顶与自定义参数仍生效
        assertEquals(3, resolveAdaptiveGridColumns(2400.dp))
        assertEquals(4, resolveAdaptiveGridColumns(2400.dp, maxColumns = 4))
        assertEquals(1, resolveAdaptiveGridColumns(0.dp))
        assertEquals(1, resolveAdaptiveGridColumns(1280.dp, fontScale = 2f, maxColumns = 4))
    }
}
