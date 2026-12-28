package cn.debubu.tingbili.feature.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailLayoutPolicyTest {

    private fun assertDp(expected: Float, actual: Dp, delta: Float = 0.05f) {
        assertEquals(expected, actual.value, delta)
    }

    @Test
    fun `detail pane policy splits L and compact H including 2x`() {
        // S / M 单列
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(412.dp, 904.dp, 1f))
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(720.dp, 1280.dp, 1f))
        // 904 窗扣掉 80dp Rail 后内容宽不足 840：不双栏（按内容宽口径）
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(760.dp, 800.dp, 1f))
        // L / XL 双栏
        assertEquals(PanePolicy.Split, resolveDetailPanePolicy(840.dp, 800.dp, 1f))
        assertEquals(PanePolicy.Split, resolveDetailPanePolicy(1200.dp, 800.dp, 1f))
        assertEquals(PanePolicy.Split, resolveDetailPanePolicy(1200.dp, 800.dp, 2f))
        // H 矮窗双栏：按用户决策 §7-3 始终可双栏（2x 也保持）
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(824.dp, 367.dp, 1f))
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(824.dp, 407.dp, 2f))
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(904.dp, 407.dp, 2f))
        // H 但宽不足 600：单列紧凑
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(599.dp, 407.dp, 2f))
    }

    @Test
    fun `compact height does not force split below two pane minimum widths`() {
        // 矮窗双栏下限 = paneMinWidth * 2 + 1 = 641dp；600–640 内容宽硬拆每栏不足 320dp
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(600.dp, 360.dp, 1f))
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(640.dp, 360.dp, 1f))
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(640.dp, 360.dp, 2f))
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(560.dp, 367.dp, 2f))
        // 刚好满足两栏最小宽 320/320 的 641dp 仍保持矮窗双栏
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(641.dp, 360.dp, 1f))
        val boundary = resolveDetailSplitWidths(641.dp, compactHeight = true)
        assertDp(320f, boundary.left)
        assertDp(320f, boundary.right)
        // 现有 H 窗口（824 内容宽 / 904 窗口）行为不变
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(824.dp, 367.dp, 1f))
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(824.dp, 407.dp, 2f))
    }

    @Test
    fun `compact height shell window below two pane minimums falls back to single`() {
        val narrowCompact = AppWindowLayout(
            widthDp = 600.dp,
            heightDp = 360.dp,
            fontScale = 2f,
            widthClass = WindowWidthClass.Medium,
            heightCompact = true,
            panePolicy = PanePolicy.Single,
        )
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(narrowCompact))
        // 窄窗即使用户强制传壳层 CompactSplit（旧数据）也按本页公式重算为 Single
        assertEquals(
            PanePolicy.Single,
            resolveDetailPanePolicy(narrowCompact.copy(panePolicy = PanePolicy.CompactSplit)),
        )
    }

    @Test
    fun `detail policy follows shell conservative single until measured outside compact height`() {
        val unmeasured = AppWindowLayout(
            widthDp = 1280.dp,
            heightDp = 800.dp,
            fontScale = 1f,
            widthClass = WindowWidthClass.Expanded,
            heightCompact = false,
            panePolicy = PanePolicy.Single,
        )
        assertEquals(PanePolicy.Single, resolveDetailPanePolicy(unmeasured))
        assertEquals(
            PanePolicy.Split,
            resolveDetailPanePolicy(unmeasured.copy(panePolicy = PanePolicy.Split)),
        )
        // 矮窗 2x：壳层文本口径 Single 不应阻止详情页按 §7-3 保持双栏
        val compact2x = AppWindowLayout(
            widthDp = 824.dp,
            heightDp = 407.dp,
            fontScale = 2f,
            widthClass = WindowWidthClass.Expanded,
            heightCompact = true,
            panePolicy = PanePolicy.Single,
        )
        assertEquals(PanePolicy.CompactSplit, resolveDetailPanePolicy(compact2x))
    }

    @Test
    fun `measured high window at 2x still splits for detail`() {
        // 审查 P1-1：壳层在 2x 高窗按文本门控回退 Single（已测量）时，详情公式仍 Split
        val measured2x = AppWindowLayout(
            widthDp = 1280.dp,
            heightDp = 800.dp,
            fontScale = 2f,
            widthClass = WindowWidthClass.Expanded,
            heightCompact = false,
            panePolicy = PanePolicy.Single,
            isMeasuredContent = true,
        )
        assertEquals(PanePolicy.Split, resolveDetailPanePolicy(measured2x))
        // 未测量（默认 false）保持保守跟随壳层 Single（首帧不闪双栏）
        assertEquals(
            PanePolicy.Single,
            resolveDetailPanePolicy(measured2x.copy(isMeasuredContent = false)),
        )
    }

    @Test
    fun `L split widths keep 55 percent with pane minimums and XL caps`() {
        val mid = resolveDetailSplitWidths(1200.dp, compactHeight = false)
        assertDp(659.45f, mid.left)
        assertDp(539.55f, mid.right)
        assertEquals(1200.dp, mid.left + mid.right + 1.dp)

        // 840 宽：右栏保 400min，左栏让到 439（仍 >=420）
        val tight = resolveDetailSplitWidths(840.dp, compactHeight = false)
        assertDp(439f, tight.left)
        assertDp(400f, tight.right)

        // XL 1320：右栏封顶 560，左栏 759（<=760）
        val xl = resolveDetailSplitWidths(1320.dp, compactHeight = false)
        assertDp(759f, xl.left)
        assertDp(560f, xl.right)
    }

    @Test
    fun `H split widths keep 42 58 and clamp to half when cramped`() {
        val mid = resolveDetailSplitWidths(824.dp, compactHeight = true)
        assertDp(345.66f, mid.left)
        assertDp(477.34f, mid.right)

        // 640 宽：两个 320 放不下（available 639），对半避免一侧被压坏
        val tight = resolveDetailSplitWidths(640.dp, compactHeight = true)
        assertDp(319.5f, tight.left)
        assertDp(319.5f, tight.right)

        // 600 宽：最小 pane 上限收敛到半宽
        val narrow = resolveDetailSplitWidths(600.dp, compactHeight = true)
        assertDp(299.5f, narrow.left)
        assertDp(299.5f, narrow.right)
    }

    @Test
    fun `cover heights cap for M and compact H`() {
        assertDp(124f, resolveDetailSingleCoverHeight(380.dp, compactHeight = true))
        assertDp(213.75f, resolveDetailSingleCoverHeight(380.dp, compactHeight = false))
        // 688*9/16=387 > 300 封顶
        assertDp(300f, resolveDetailSingleCoverHeight(688.dp, compactHeight = false))
        assertDp(88f, resolveDetailSplitCoverHeight(314.dp, 343.dp, compactHeight = true))
        // 627.45*9/16=352.94；712*0.44=313.28
        assertDp(313.28f, resolveDetailSplitCoverHeight(627.45.dp, 712.dp, compactHeight = false))
    }

    @Test
    fun `H dense font hides stats at 1_3x while L keeps them`() {
        assertFalse(shouldShowDetailStats(compactSplit = true, fontScale = 2f, hasStat = true))
        assertFalse(shouldShowDetailStats(compactSplit = true, fontScale = 1.5f, hasStat = true))
        // 1.3x 起一并隐藏统计行，守住 H 首屏主按钮可见预算
        assertFalse(shouldShowDetailStats(compactSplit = true, fontScale = 1.3f, hasStat = true))
        assertTrue(shouldShowDetailStats(compactSplit = true, fontScale = 1.29f, hasStat = true))
        assertTrue(shouldShowDetailStats(compactSplit = false, fontScale = 2f, hasStat = true))
        assertFalse(shouldShowDetailStats(compactSplit = false, fontScale = 1f, hasStat = false))
    }

    @Test
    fun `H compact right pane reserves mini space only when playing`() {
        assertTrue(shouldReserveMiniPlayerSpace(compactSplit = true, hasCurrentTrack = true))
        assertFalse(shouldReserveMiniPlayerSpace(compactSplit = true, hasCurrentTrack = false))
        // L/XL 不缩视口（内容 padding 避让保留大屏密度）
        assertFalse(shouldReserveMiniPlayerSpace(compactSplit = false, hasCurrentTrack = true))

        // H 真实预留：容器 padding = clearance，contentPadding.bottom=16dp 防双重叠加
        assertDp(120f, detailRightListOuterBottomPadding(reserveMiniSpace = true, miniPlayerClearance = 120.dp))
        assertDp(16f, detailRightListContentBottomPadding(reserveMiniSpace = true, miniPlayerClearance = 120.dp))
        // 无曲目/L/XL：不缩视口，仅内容 padding 避让
        assertDp(0f, detailRightListOuterBottomPadding(reserveMiniSpace = false, miniPlayerClearance = 120.dp))
        assertDp(120f, detailRightListContentBottomPadding(reserveMiniSpace = false, miniPlayerClearance = 120.dp))
        assertDp(12f, detailRightTrailingSpacer(compactSplit = true))
        assertDp(24f, detailRightTrailingSpacer(compactSplit = false))
    }

    @Test
    fun `single tab header index matches info item count`() {
        assertEquals(4, detailSingleTabHeaderIndex(hasRefreshError = false, hasStat = false, hasDesc = false))
        assertEquals(5, detailSingleTabHeaderIndex(hasRefreshError = false, hasStat = true, hasDesc = false))
        assertEquals(6, detailSingleTabHeaderIndex(hasRefreshError = false, hasStat = true, hasDesc = true))
        assertEquals(7, detailSingleTabHeaderIndex(hasRefreshError = true, hasStat = true, hasDesc = true))
    }

    @Test
    fun `play button label follows focus and history fallback`() {
        assertEquals(
            "准备中…",
            detailPlayButtonLabel(startingPlay = true, focus = DetailFocus(1, true), historyPoint = HistoryPoint(2, 0L), trackCount = 3),
        )
        assertEquals(
            "正在播放 P2",
            detailPlayButtonLabel(startingPlay = false, focus = DetailFocus(1, true), historyPoint = null, trackCount = 3),
        )
        assertEquals(
            "继续播放 P2",
            detailPlayButtonLabel(startingPlay = false, focus = DetailFocus(1, false), historyPoint = null, trackCount = 3),
        )
        assertEquals(
            "继续播放 P3",
            detailPlayButtonLabel(startingPlay = false, focus = null, historyPoint = HistoryPoint(2, 0L), trackCount = 3),
        )
        assertEquals(
            "播放全部 (3P)",
            detailPlayButtonLabel(startingPlay = false, focus = null, historyPoint = null, trackCount = 3),
        )
        assertEquals(
            "播放",
            detailPlayButtonLabel(startingPlay = false, focus = null, historyPoint = null, trackCount = 1),
        )
    }

    @Test
    fun `locate current shows only on track tab when row off screen`() {
        assertTrue(shouldShowDetailLocateCurrent(0, 1, 3, listAtHeader = true, currentRowVisible = false))
        assertFalse(shouldShowDetailLocateCurrent(1, 1, 3, listAtHeader = true, currentRowVisible = false))
        assertFalse(shouldShowDetailLocateCurrent(0, null, 3, listAtHeader = true, currentRowVisible = false))
        assertFalse(shouldShowDetailLocateCurrent(0, 1, 1, listAtHeader = true, currentRowVisible = false))
        assertFalse(shouldShowDetailLocateCurrent(0, 1, 3, listAtHeader = false, currentRowVisible = false))
        assertFalse(shouldShowDetailLocateCurrent(0, 1, 3, listAtHeader = true, currentRowVisible = true))
    }

    @Test
    fun `tab titles and column width caps keep design system limits`() {
        assertEquals(listOf("分P 12", "相关推荐"), detailTabTitles(12))
        assertEquals(listOf("分P 0", "相关推荐"), detailTabTitles(0))
        assertEquals(412.dp, resolveDetailSingleColumnWidth(412.dp))
        assertEquals(720.dp, resolveDetailSingleColumnWidth(800.dp))
        assertEquals(1200.dp, resolveDetailSplitContentWidth(1200.dp))
        assertEquals(1320.dp, resolveDetailSplitContentWidth(1520.dp))
    }
}
