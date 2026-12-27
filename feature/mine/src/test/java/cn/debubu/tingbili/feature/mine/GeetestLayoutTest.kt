package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 极验弹层 WebView 高度分配回归：
 * 按中段剩余高度扣错误行/间距自适应，并限制在 140–400dp；
 * 矮窗/2x + error 不足时由外层滚动兜底，不再写死 148dp 预留。
 */
class GeetestLayoutTest {

    @Test
    fun `web height uses remaining space after error and spacing`() {
        assertEquals(
            296.dp,
            resolveGeetestWebHeight(
                availableHeight = 300.dp,
                errorHeight = 0.dp,
                spacing = 4.dp,
            ),
        )
        assertEquals(
            264.dp,
            resolveGeetestWebHeight(
                availableHeight = 300.dp,
                errorHeight = 32.dp,
                spacing = 4.dp,
            ),
        )
    }

    @Test
    fun `web height is clamped to 140_400`() {
        assertEquals(
            400.dp,
            resolveGeetestWebHeight(
                availableHeight = 600.dp,
                errorHeight = 0.dp,
                spacing = 4.dp,
            ),
        )
        assertEquals(
            140.dp,
            resolveGeetestWebHeight(
                availableHeight = 160.dp,
                errorHeight = 60.dp,
                spacing = 4.dp,
            ),
        )
        assertEquals(
            400.dp,
            resolveGeetestWebHeight(
                availableHeight = Dp.Infinity,
                errorHeight = 0.dp,
                spacing = 4.dp,
            ),
        )
    }
}
