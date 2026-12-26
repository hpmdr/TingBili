package cn.debubu.tingbili.core.ui.adaptive

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_EXPANDED_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/** 页面双栏策略：单窗 / 常规双栏（高≥480dp）/ 矮窗紧凑双栏（高<480dp）。 */
enum class PanePolicy {
    Single,
    Split,
    CompactSplit,
}

/** 窗口宽度档位（官方 600/840dp 断点）：Compact <600 / Medium 600–839 / Expanded ≥840。 */
enum class WindowWidthClass {
    Compact,
    Medium,
    Expanded,
}

/**
 * 壳层单点计算的窗口布局结果，经 [LocalWindowLayout] 下发。
 * 页面只消费它或容器约束，禁止自行按方向/设备类型判断。
 *
 * 字段口径（R0 审查修正）：
 * - [widthDp]：**壳层实测内容区宽度**（`MainTabsScaffold` 内容 Box 上报，已扣掉 Rail/底栏与安全区）；
 *   无壳场景（预览/独立容器）或首帧未测量时回落窗口/容器宽（首帧 `panePolicy` 保守为 Single）；
 * - [heightDp]：窗口高度，与 [heightCompact]/顶栏行为同一口径，避免 480dp 边界分裂；
 * - [widthClass]/[heightCompact]：仍来自 `WindowSizeClass`（窗口档），用于导航形态与紧凑高度行为，不被内容区变小改写；
 * - [panePolicy]：按内容宽/窗口高/fontScale 走 [resolvePanePolicy]（避免 904dp 窗宽被误当内容宽）。
 */
data class AppWindowLayout(
    val widthDp: Dp,
    val heightDp: Dp,
    val fontScale: Float,
    val widthClass: WindowWidthClass,
    val heightCompact: Boolean,
    val panePolicy: PanePolicy,
) {
    val isSplit: Boolean
        get() = panePolicy != PanePolicy.Single
}

/** 矮窗文本双栏的最大字体缩放（UI_DESIGN_SYSTEM §6.3 / §7）。 */
private const val COMPACT_SPLIT_MAX_FONT_SCALE = 1.3f

/**
 * 纯逻辑双栏策略（可单测，不读设备/方向）：
 *
 * - 高 Compact（<480dp）：宽 ≥600dp 且（alwaysSplitInCompactHeight 或
 *   fontScale ≤1.3 且 widthDp ≥ minPaneWidth*2+1dp）→ [PanePolicy.CompactSplit]；否则 Single。
 *   注意：调用方可传容器宽度（例如扣掉 Rail 后的 824dp），同样正确。
 * - 高 ≥480dp：宽 ≥840dp 且 widthDp ≥ minPaneWidth*2+1dp → [PanePolicy.Split]；否则 Single。
 */
fun resolvePanePolicy(
    widthDp: Dp,
    heightDp: Dp,
    fontScale: Float = 1f,
    minPaneWidth: Dp = TingBiliDimens.paneMinWidth,
    alwaysSplitInCompactHeight: Boolean = false,
): PanePolicy {
    val heightCompact = heightDp < HEIGHT_DP_MEDIUM_LOWER_BOUND.dp
    val widthMedium = widthDp >= WIDTH_DP_MEDIUM_LOWER_BOUND.dp
    val widthExpanded = widthDp >= WIDTH_DP_EXPANDED_LOWER_BOUND.dp
    val fitsTwoPanes = widthDp >= minPaneWidth * 2f + 1.dp
    return if (heightCompact) {
        val canSplit = widthMedium &&
            (alwaysSplitInCompactHeight || (fontScale <= COMPACT_SPLIT_MAX_FONT_SCALE && fitsTwoPanes))
        if (canSplit) PanePolicy.CompactSplit else PanePolicy.Single
    } else {
        if (widthExpanded && fitsTwoPanes) PanePolicy.Split else PanePolicy.Single
    }
}

/** 无壳层 Provider 时的安全默认（典型手机竖屏 412×904）。 */
val LocalWindowLayout = staticCompositionLocalOf {
    AppWindowLayout(
        widthDp = 412.dp,
        heightDp = 904.dp,
        fontScale = 1f,
        widthClass = WindowWidthClass.Compact,
        heightCompact = false,
        panePolicy = PanePolicy.Single,
    )
}

/**
 * 壳层唯一尺寸读取点：窗口尺寸类（widthClass/heightCompact）+ 实际容器 dp 尺寸 + 字体缩放。
 * 页面用 `LocalWindowLayout.current` 做页面级分栏；pane 内部仍可用 BoxWithConstraints 处理容器级布局。
 *
 * 注意：本函数返回的是窗口/容器口径；有壳场景由 `MainActivity` 用 `MainTabsScaffold` 上报的内容区
 * 实测尺寸重算 widthDp/heightDp/panePolicy 后再经 [LocalWindowLayout] 下发（无壳/首帧才回落这里的结果）。
 */
@Composable
fun rememberAppWindowLayout(alwaysSplitInCompactHeight: Boolean = false): AppWindowLayout {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    // LocalWindowInfo.current.containerDpSize 是当前推荐的窗口 dp 尺寸来源（currentWindowDpSize 已弃用）
    val containerSize = LocalWindowInfo.current.containerDpSize
    val fontScale = LocalDensity.current.fontScale
    return remember(windowSizeClass, containerSize, fontScale, alwaysSplitInCompactHeight) {
        val widthDp = containerSize.width
        val heightDp = containerSize.height
        val widthClass = when {
            windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND) -> WindowWidthClass.Expanded
            windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND) -> WindowWidthClass.Medium
            else -> WindowWidthClass.Compact
        }
        val heightCompact = !windowSizeClass.isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND)
        AppWindowLayout(
            widthDp = widthDp,
            heightDp = heightDp,
            fontScale = fontScale,
            widthClass = widthClass,
            heightCompact = heightCompact,
            panePolicy = resolvePanePolicy(
                widthDp = widthDp,
                heightDp = heightDp,
                fontScale = fontScale,
                alwaysSplitInCompactHeight = alwaysSplitInCompactHeight,
            ),
        )
    }
}
