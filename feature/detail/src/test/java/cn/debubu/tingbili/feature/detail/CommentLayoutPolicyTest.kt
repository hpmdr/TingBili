package cn.debubu.tingbili.feature.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentLayoutPolicyTest {

    private fun assertDp(expected: Float, actual: Dp, delta: Float = 0.05f) {
        assertEquals(expected, actual.value, delta)
    }

    private fun window(
        width: Dp,
        height: Dp,
        fontScale: Float = 1f,
        panePolicy: PanePolicy = resolvePanePolicy(width, height, fontScale),
    ): AppWindowLayout {
        val widthClass = when {
            width >= 840.dp -> WindowWidthClass.Expanded
            width >= 600.dp -> WindowWidthClass.Medium
            else -> WindowWidthClass.Compact
        }
        return AppWindowLayout(
            widthDp = width,
            heightDp = height,
            fontScale = fontScale,
            widthClass = widthClass,
            heightCompact = height < 480.dp,
            panePolicy = panePolicy,
        )
    }

    @Test
    fun `phone and tablet portrait stay single column`() {
        assertFalse(commentListDetailEnabled(window(412.dp, 904.dp, 1f)))
        assertFalse(commentListDetailEnabled(window(720.dp, 1280.dp, 1f)))
        assertFalse(commentListDetailEnabled(window(720.dp, 1280.dp, 1.3f)))
        assertFalse(commentListDetailEnabled(window(720.dp, 1280.dp, 2f)))
    }

    @Test
    fun `large window L splits at 1x and 1_3x but falls back at 2x`() {
        assertTrue(commentListDetailEnabled(window(1280.dp, 800.dp, 1f)))
        assertTrue(commentListDetailEnabled(window(1280.dp, 800.dp, 1.3f)))
        // L1 字号门控上提后壳层 panePolicy 在 2x 本身回退 Single；评论域启用判定结果仍为 false（功能等价）
        assertEquals(PanePolicy.Single, window(1280.dp, 800.dp, 2f).panePolicy)
        assertFalse(commentListDetailEnabled(window(1280.dp, 800.dp, 2f)))
    }

    @Test
    fun `compact height H follows pane policy and 1_5x fallback`() {
        assertTrue(commentListDetailEnabled(window(904.dp, 407.dp, 1f)))
        assertTrue(commentListDetailEnabled(window(904.dp, 407.dp, 1.3f)))
        assertFalse(commentListDetailEnabled(window(904.dp, 407.dp, 1.5f)))
        assertFalse(commentListDetailEnabled(window(904.dp, 407.dp, 2f)))
        // 内容宽口径 824×367（904 窗扣 80dp Rail）
        assertTrue(commentListDetailEnabled(window(824.dp, 367.dp, 1f)))
        assertFalse(commentListDetailEnabled(window(824.dp, 367.dp, 1.5f)))
    }

    @Test
    fun `conservative single pane keeps single column even on large window`() {
        val unmeasured = window(
            width = 1280.dp,
            height = 800.dp,
            fontScale = 1f,
            panePolicy = PanePolicy.Single,
        )
        assertFalse(commentListDetailEnabled(unmeasured))
    }

    @Test
    fun `split widths keep left 40 percent clamped to 340-440 and cap total at 1200`() {
        val compact = resolveCommentSplitWidths(824.dp)
        assertDp(824f, compact.total)
        assertDp(340f, compact.left)
        assertDp(483f, compact.right)

        val boundary = resolveCommentSplitWidths(840.dp)
        assertDp(840f, boundary.total)
        assertDp(340f, boundary.left)
        assertDp(499f, boundary.right)

        val large = resolveCommentSplitWidths(1200.dp)
        assertDp(1200f, large.total)
        assertDp(440f, large.left)
        assertDp(759f, large.right)

        // XL 居中封顶 1200：左 440 + 右 759 + 1dp 分隔
        val xl = resolveCommentSplitWidths(1520.dp)
        assertDp(1200f, xl.total)
        assertDp(440f, xl.left)
        assertDp(759f, xl.right)
    }
}
