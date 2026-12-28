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
    /**
     * 内容区是否已由壳层实测（MainActivity 上报真实内容宽后为 true）。
     * false = 首帧未测量/无壳默认：此时壳层 panePolicy 保守为 Single，不能据此断言最终形态
     * （详情页等自有策略页需区分「未测量 Single」与「已测量但字号回退 Single」，见 DetailLayoutPolicy）。
     * rememberAppWindowLayout 的窗口口径结果为 true（LocalWindowInfo 实测窗宽）。
     */
    val isMeasuredContent: Boolean = false,
) {
    val isSplit: Boolean
        get() = panePolicy != PanePolicy.Single

    /**
     * 文本类分栏字号门控派生（L1 单点，MINE_SETTINGS_REPAIR_PLAN §4.1/§4.3）：
     * fontScale≤1.3 才允许文本双栏；>1.3 回退单列。页面/工作区只读此结果，不再自算 1.3 比较。
     * 注意这与四宫格「退 1 列」门控 1.5 分工不同（后者管格内文字，见 UI_DESIGN_SYSTEM §6.3）。
     */
    val allowsTextSplit: Boolean
        get() = fontScale <= TEXT_SPLIT_MAX_FONT_SCALE
}

/**
 * 文本双栏最大字体缩放（全仓单点字面量，UI_DESIGN_SYSTEM §6.3 / §7-3）。
 * 管辖对象是「要不要分栏」（pane 宽度）；四宫格退 1 列用 ≥1.5（管格内文字），两数分工保留、不合并。
 */
const val TEXT_SPLIT_MAX_FONT_SCALE = 1.3f

/**
 * 纯逻辑双栏策略（可单测，不读设备/方向）：
 *
 * - 高 Compact（<480dp）：宽 ≥600dp 且（alwaysSplitInCompactHeight 或
 *   fontScale ≤1.3 且 widthDp ≥ minPaneWidth*2+1dp）→ [PanePolicy.CompactSplit]；否则 Single。
 *   注意：调用方可传容器宽度（例如扣掉 Rail 后的 824dp），同样正确。
 * - 高 ≥480dp：宽 ≥840dp 且 widthDp ≥ minPaneWidth*2+1dp 且（alwaysSplitInCompactHeight 或
 *   fontScale ≤ [TEXT_SPLIT_MAX_FONT_SCALE]）→ [PanePolicy.Split]；否则 Single。
 *   高窗字号门控自本计划起上提至 L1（原由设置工作区 L2 补查，行为等价、判定点前移）；
 *   [alwaysSplitInCompactHeight] 的播放/详情例外不动：该标记为真时不查字号（详情页按宽传入）。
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
            (alwaysSplitInCompactHeight || (fontScale <= TEXT_SPLIT_MAX_FONT_SCALE && fitsTwoPanes))
        if (canSplit) PanePolicy.CompactSplit else PanePolicy.Single
    } else {
        val canSplit = widthExpanded && fitsTwoPanes &&
            (alwaysSplitInCompactHeight || fontScale <= TEXT_SPLIT_MAX_FONT_SCALE)
        if (canSplit) PanePolicy.Split else PanePolicy.Single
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
            isMeasuredContent = true,
            panePolicy = resolvePanePolicy(
                widthDp = widthDp,
                heightDp = heightDp,
                fontScale = fontScale,
                alwaysSplitInCompactHeight = alwaysSplitInCompactHeight,
            ),
        )
    }
}
