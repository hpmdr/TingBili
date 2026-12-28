package cn.debubu.tingbili.core.ui.adaptive

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.component.resolveGridColumnCount
import cn.debubu.tingbili.core.ui.component.resolveSplitLeftWidth
import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutPolicyTest {

    private fun policy(
        width: Int,
        height: Int,
        fontScale: Float = 1f,
        alwaysSplit: Boolean = false,
    ): PanePolicy = resolvePanePolicy(
        widthDp = width.dp,
        heightDp = height.dp,
        fontScale = fontScale,
        alwaysSplitInCompactHeight = alwaysSplit,
    )

    @Test
    fun `representative window sizes map to expected pane policy`() {
        assertEquals(PanePolicy.Single, policy(412, 904))
        assertEquals(PanePolicy.Single, policy(600, 960))
        assertEquals(PanePolicy.Single, policy(720, 1280))
        assertEquals(PanePolicy.CompactSplit, policy(904, 407))
        assertEquals(PanePolicy.CompactSplit, policy(824, 367))
        assertEquals(PanePolicy.Split, policy(1280, 800))
        assertEquals(PanePolicy.Split, policy(1600, 1000))
    }

    @Test
    fun `compact height split requires font scale at most 1_3 without override`() {
        for (fontScale in listOf(1.0f, 1.3f)) {
            assertEquals(
                "904x407 @$fontScale",
                PanePolicy.CompactSplit,
                policy(904, 407, fontScale = fontScale),
            )
            assertEquals(
                "824x367 @$fontScale",
                PanePolicy.CompactSplit,
                policy(824, 367, fontScale = fontScale),
            )
        }
        for (fontScale in listOf(1.5f, 2.0f)) {
            assertEquals(
                "904x407 @$fontScale",
                PanePolicy.Single,
                policy(904, 407, fontScale = fontScale),
            )
            assertEquals(
                "824x367 @$fontScale",
                PanePolicy.Single,
                policy(824, 367, fontScale = fontScale),
            )
        }
    }

    @Test
    fun `regular height split requires font scale at most 1_3 unless alwaysSplit overrides`() {
        // 计划 §4.3：高窗 Split 字号门控上提 L1（原设置工作区 L2 补查，功能等价、判定点前移）；
        // alwaysSplitInCompactHeight 例外保留（详情按宽传 true 时绕过字号，与旧行为一致）。
        for (fontScale in listOf(1.0f, 1.3f)) {
            assertEquals("1280x800 @$fontScale", PanePolicy.Split, policy(1280, 800, fontScale = fontScale))
            assertEquals("720x1280 @$fontScale", PanePolicy.Single, policy(720, 1280, fontScale = fontScale))
        }
        for (fontScale in listOf(1.5f, 2.0f)) {
            assertEquals("1280x800 @$fontScale", PanePolicy.Single, policy(1280, 800, fontScale = fontScale))
            assertEquals(
                "1280x800 @$fontScale alwaysSplit",
                PanePolicy.Split,
                policy(1280, 800, fontScale = fontScale, alwaysSplit = true),
            )
        }
        // allowsTextSplit 派生矩阵（412/824/880/1200 × 字号）
        for (fontScale in listOf(1.0f, 1.3f, 1.5f, 2.0f)) {
            val expected = fontScale <= TEXT_SPLIT_MAX_FONT_SCALE
            for (width in listOf(412, 824, 880, 1200)) {
                val layout = AppWindowLayout(
                    widthDp = width.dp,
                    heightDp = 800.dp,
                    fontScale = fontScale,
                    widthClass = WindowWidthClass.Compact,
                    heightCompact = false,
                    panePolicy = PanePolicy.Single,
                )
                assertEquals("allowsTextSplit w=$width @$fontScale", expected, layout.allowsTextSplit)
            }
        }
    }

    @Test
    fun `content width after rail drives regular split policy`() {
        // 904dp 窗宽 ≥840 时按窗口口径会 Split，但扣掉 80dp Rail 后内容宽约 824/760，
        // 必须按内容区口径重算：904dp 内容宽仍 Split，760dp 内容宽不误判 Split。
        assertEquals(PanePolicy.Split, policy(904, 800))
        assertEquals(PanePolicy.Single, policy(760, 800))
        assertEquals(PanePolicy.Single, policy(824, 800))
    }

    @Test
    fun `alwaysSplitInCompactHeight keeps compact split at 2x while still requiring 600dp width`() {
        assertEquals(PanePolicy.CompactSplit, policy(904, 407, fontScale = 2f, alwaysSplit = true))
        assertEquals(PanePolicy.CompactSplit, policy(824, 367, fontScale = 2f, alwaysSplit = true))
        assertEquals(PanePolicy.Single, policy(599, 407, fontScale = 2f, alwaysSplit = true))
        assertEquals(PanePolicy.CompactSplit, policy(600, 407, fontScale = 2f, alwaysSplit = true))
        // 高 ≥480 不受 alwaysSplit 影响
        assertEquals(PanePolicy.Single, policy(720, 800, fontScale = 2f, alwaysSplit = true))
    }

    @Test
    fun `width breakpoints 599 600 839 840`() {
        assertEquals(PanePolicy.Single, policy(599, 800))
        assertEquals(PanePolicy.Single, policy(600, 800))
        assertEquals(PanePolicy.Single, policy(839, 800))
        assertEquals(PanePolicy.Split, policy(840, 800))
    }

    @Test
    fun `height compact boundary 479 vs 480`() {
        // 479 高 + 840 宽：矮窗双栏（≥600 且 ≥641）
        assertEquals(PanePolicy.CompactSplit, policy(840, 479))
        // 480 高 + 840 宽：常规双栏
        assertEquals(PanePolicy.Split, policy(840, 480))
        // 720 宽在矮窗可双栏（≥641），到常规高度则不足 840 回退单窗
        assertEquals(PanePolicy.CompactSplit, policy(720, 479))
        assertEquals(PanePolicy.Single, policy(720, 480))
    }

    @Test
    fun `compact split requires two panes plus divider by default`() {
        assertEquals(PanePolicy.Single, policy(640, 407))
        assertEquals(PanePolicy.CompactSplit, policy(641, 407))
        assertEquals(PanePolicy.Single, policy(600, 407))
        // 自定义 minPaneWidth=300 → 阈值 601dp
        assertEquals(
            PanePolicy.Single,
            resolvePanePolicy(widthDp = 600.dp, heightDp = 407.dp, minPaneWidth = 300.dp),
        )
        assertEquals(
            PanePolicy.CompactSplit,
            resolvePanePolicy(widthDp = 601.dp, heightDp = 407.dp, minPaneWidth = 300.dp),
        )
    }

    @Test
    fun `grid column count matches container width and caps at max columns`() {
        assertEquals(1, resolveGridColumnCount(412.dp))
        assertEquals(2, resolveGridColumnCount(720.dp))
        assertEquals(2, resolveGridColumnCount(904.dp))
        assertEquals(3, resolveGridColumnCount(1280.dp))
        assertEquals(3, resolveGridColumnCount(1600.dp))
        assertEquals(4, resolveGridColumnCount(1600.dp, maxColumns = 4))
        assertEquals(1, resolveGridColumnCount(0.dp))
    }

    @Test
    fun `split left width supports fixed fraction and clamping`() {
        assertEquals(511.6f, resolveSplitLeftWidth(1280.dp, leftFraction = 0.4f).value, 0.05f)
        assertEquals(360.dp, resolveSplitLeftWidth(1280.dp, fixedLeftWidth = 360.dp))
        assertEquals(411.dp, resolveSplitLeftWidth(412.dp, fixedLeftWidth = 500.dp))
        assertEquals(412.dp, resolveSplitLeftWidth(412.dp, fixedLeftWidth = 500.dp, dividerWidth = 0.dp))
    }
}
