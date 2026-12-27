package cn.debubu.tingbili.feature.home

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 首页网格列数纯策略（ADAPTIVE_REFLOW_PLAN §3 页 1 / §10.1）：
 * 412→2、640→3、720→3、824→4、1200→6、1520→6（XL 封顶 6）；极窄/0 退 1 列。
 */
class HomeFeedPolicyTest {

    @Test
    fun `typical widths map to expected column counts`() {
        assertEquals(2, resolveHomeGridColumns(412.dp))
        assertEquals(3, resolveHomeGridColumns(640.dp))
        assertEquals(3, resolveHomeGridColumns(720.dp))
        assertEquals(4, resolveHomeGridColumns(824.dp))
        assertEquals(6, resolveHomeGridColumns(1200.dp))
        assertEquals(6, resolveHomeGridColumns(1520.dp))
    }

    @Test
    fun `narrow and non positive widths fall back to single column`() {
        assertEquals(1, resolveHomeGridColumns(0.dp))
        assertEquals(1, resolveHomeGridColumns((-10).dp))
        assertEquals(1, resolveHomeGridColumns(100.dp))
        // 320dp：内宽 296，放不下两个 168dp 列 → 1 列
        assertEquals(1, resolveHomeGridColumns(320.dp))
        // 400dp：内宽 376，两列需要 168*2 + 12 = 348 → 2 列
        assertEquals(2, resolveHomeGridColumns(400.dp))
    }

    @Test
    fun `expanded breakpoints use larger min cell and xl caps at six`() {
        // 839 仍走 <840 档（minCell 168）；840 起走 176 档
        assertEquals(4, resolveHomeGridColumns(839.dp))
        assertEquals(4, resolveHomeGridColumns(840.dp))
        assertEquals(4, resolveHomeGridColumns(904.dp))
        assertEquals(5, resolveHomeGridColumns(1100.dp))
        assertEquals(6, resolveHomeGridColumns(1280.dp))
        assertEquals(6, resolveHomeGridColumns(1600.dp))
        assertEquals(6, resolveHomeGridColumns(2560.dp))
    }

    @Test
    fun `max columns boundary is clamped and never below one`() {
        assertEquals(1, resolveHomeGridColumns(412.dp, maxColumns = 1))
        assertEquals(2, resolveHomeGridColumns(412.dp, maxColumns = 2))
        assertEquals(4, resolveHomeGridColumns(1520.dp, maxColumns = 4))
        assertEquals(6, resolveHomeGridColumns(1520.dp, maxColumns = 6))
        // 非法 maxColumns 保守退 1 列，不应返回 0 或抛出
        assertEquals(1, resolveHomeGridColumns(412.dp, maxColumns = 0))
        assertEquals(1, resolveHomeGridColumns(412.dp, maxColumns = -3))
    }
}
