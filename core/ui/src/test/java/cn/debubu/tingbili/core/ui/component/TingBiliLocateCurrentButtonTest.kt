package cn.debubu.tingbili.core.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L-24 回归：定位当前浮层底部留白 = 系统底部安全区（未消费部分）+ 既有避让。
 * 默认避让 = clearance + 16dp（与右缘 endMargin 对称）；inset=0 时也有 16dp 底边距；
 * 显式 bottomPadding 覆盖默认值但仍叠加安全区；祖先已消费的 inset 扣减不为负。
 */
class TingBiliLocateCurrentButtonTest {

    @Test
    fun `zero inset keeps 16dp floor and adds mini player clearance`() {
        assertDpEquals(16.dp, LOCATE_CURRENT_DEFAULT_BOTTOM_MARGIN)
        assertDpEquals(16.dp, resolveLocateCurrentBottomPadding(null, 0.dp, 0.dp))
        assertDpEquals(92.dp, resolveLocateCurrentBottomPadding(null, 76.dp, 0.dp))
    }

    @Test
    fun `default bottom padding adds system safe inset to clearance and margin`() {
        assertDpEquals(40.dp, resolveLocateCurrentBottomPadding(null, 0.dp, 24.dp))
        assertDpEquals(116.dp, resolveLocateCurrentBottomPadding(null, 76.dp, 24.dp))
    }

    @Test
    fun `explicit bottom padding overrides clearance but still adds system safe inset`() {
        assertDpEquals(40.dp, resolveLocateCurrentBottomPadding(40.dp, 76.dp, 0.dp))
        assertDpEquals(64.dp, resolveLocateCurrentBottomPadding(40.dp, 76.dp, 24.dp))
    }

    @Test
    fun `effective inset subtracts consumed ancestor insets without going negative`() {
        assertDpEquals(24.dp, effectiveLocateBottomInset(rawBottomInset = 24.dp, consumedBottomInset = 0.dp))
        assertDpEquals(0.dp, effectiveLocateBottomInset(rawBottomInset = 24.dp, consumedBottomInset = 24.dp))
        assertDpEquals(12.dp, effectiveLocateBottomInset(rawBottomInset = 24.dp, consumedBottomInset = 12.dp))
        assertDpEquals(0.dp, effectiveLocateBottomInset(rawBottomInset = 0.dp, consumedBottomInset = 24.dp))
    }

    @Test
    fun `negative inputs are clamped to zero`() {
        assertDpEquals(
            16.dp,
            resolveLocateCurrentBottomPadding(null, 0.dp, (-8).dp),
        )
        assertDpEquals(
            24.dp,
            effectiveLocateBottomInset(rawBottomInset = 24.dp, consumedBottomInset = (-8).dp),
        )
    }

    private fun assertDpEquals(expected: Dp, actual: Dp) {
        assertEquals(expected.value, actual.value, 0.001f)
    }
}
