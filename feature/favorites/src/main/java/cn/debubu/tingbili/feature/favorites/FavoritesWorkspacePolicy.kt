package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.data.bilibili.dto.BiliFavFolder

/**
 * 收藏 / 收藏夹 / B 站收藏 List-Detail 布局策略（纯函数，可单测）。
 *
 * 对齐 ADAPTIVE_REFLOW_PLAN §3 页 3/17/18/21、§7 决策 #2/#3：
 * - 只消费壳层 [AppWindowLayout] 的 `panePolicy` / `fontScale` / `heightCompact`，不看方向/设备；
 * - L（panePolicy=Split）+ H（CompactSplit）且 fontScale ≤1.3 启用 List-Detail；
 * - S/M 与 2x（≥1.5）回退单列路由（与 R1/R2 同口径）。
 */
/** 字号门控单点（core/ui L1）；本常量保留旧名供测试/调用点引用，值与单点一致、行为不变。 */
internal const val FAVORITES_SPLIT_MAX_FONT_SCALE = cn.debubu.tingbili.core.ui.adaptive.TEXT_SPLIT_MAX_FONT_SCALE

/** 双栏工作区整体最大宽度（XL 居中，不无限拉长）。 */
internal val FAVORITES_WORKSPACE_MAX_WIDTH = 1280.dp

/** 收藏夹详情右栏内容最大宽度（XL 左 360 + 右 ≤900 居中）。 */
internal val FAVORITES_DETAIL_MAX_WIDTH = 900.dp

private val FAVORITES_LEFT_WIDTH_COMPACT = 300.dp
private val FAVORITES_LEFT_WIDTH_LARGE = 340.dp
private val FAVORITES_LEFT_WIDTH_XLARGE = 360.dp
private val FAVORITES_RIGHT_MIN_WIDTH = 320.dp
private val FAVORITES_XLARGE_WIDTH_BREAKPOINT = 1200.dp

private val FAVORITES_BANNER_HEIGHT_S = 240.dp
private val FAVORITES_BANNER_HEIGHT_M = 200.dp
private val FAVORITES_BANNER_HEIGHT_COMPACT = 120.dp
private const val FAVORITES_BANNER_COMPACT_MAX_FRACTION = 0.35f

/** 宽窗 List-Detail 启用条件：壳层双栏（L/H）且字号 ≤1.3x。 */
internal fun resolveFavoritesWorkspaceSplit(window: AppWindowLayout): Boolean =
    window.panePolicy != PanePolicy.Single && window.fontScale <= FAVORITES_SPLIT_MAX_FONT_SCALE

/** B 站收藏 / B 站收藏夹详情与本地收藏共用同一 List-Detail 判据。 */
internal fun resolveBiliFavoritesWorkspaceSplit(window: AppWindowLayout): Boolean =
    resolveFavoritesWorkspaceSplit(window)

/**
 * 左栏（目录）固定宽：
 * - H（heightCompact）300dp；
 * - XL（宽 ≥1200dp）360dp；
 * - 其余 L 340dp；
 * 分栏时保证右栏至少 [FAVORITES_RIGHT_MIN_WIDTH]（pane 最小宽）。
 */
internal fun resolveFavoritesLeftWidth(window: AppWindowLayout): Dp {
    val preferred = when {
        window.heightCompact -> FAVORITES_LEFT_WIDTH_COMPACT
        window.widthDp >= FAVORITES_XLARGE_WIDTH_BREAKPOINT -> FAVORITES_LEFT_WIDTH_XLARGE
        else -> FAVORITES_LEFT_WIDTH_LARGE
    }
    if (!resolveFavoritesWorkspaceSplit(window)) return preferred
    val maxLeftKeepingRightMin =
        (window.widthDp - FAVORITES_RIGHT_MIN_WIDTH - TingBiliDimens.paneDividerThickness)
            .coerceAtLeast(0.dp)
    return preferred.coerceAtMost(maxLeftKeepingRightMin)
}

/** B 站收藏目录左栏宽与本地收藏同口径。 */
internal fun resolveBiliFavoritesLeftWidth(window: AppWindowLayout): Dp =
    resolveFavoritesLeftWidth(window)

/**
 * 宽窗选中收藏夹解析（纯函数）：
 * - 选中项仍存在于收藏夹列表 → 保持；
 * - 未选 / 选中项已被删除 → 回退「我的最爱」（默认收藏夹）；
 * - 列表尚未加载（空）保持原值；没有默认收藏夹且无可回退项 → null（由 UI 给提示）。
 */
internal fun resolveFavoritesSelectedFolderId(
    selectedId: Long?,
    folders: List<FavoriteFolderSummary>,
): Long? {
    if (folders.isEmpty()) return selectedId
    if (selectedId != null && folders.any { it.folder.id == selectedId }) return selectedId
    return folders.firstOrNull { it.folder.isDefault }?.folder?.id
}

/**
 * B 站收藏宽窗选中收藏夹解析（纯函数）：
 * - 选中项仍存在 → 保持；未选 / 被删 → 默认收藏夹；没有默认 → 第一项（我创建的）；空列表 → null。
 */
internal fun resolveBiliSelectedFolderId(
    selectedId: Long?,
    folders: List<BiliFavFolder>,
): Long? {
    if (folders.isEmpty()) return selectedId
    if (selectedId != null && folders.any { it.id == selectedId }) return selectedId
    return folders.firstOrNull { it.isDefault }?.id ?: folders.firstOrNull()?.id
}

/**
 * 收藏夹详情单列横幅高度（纯函数，可单测）：
 * - 普通高度：S 240dp / M 200dp（沿用既有设计口径）；
 * - 矮窗 H 单列（fontScale>1.3 回退单列路径）：收紧到 120dp，且不超过容器高 35%，
 *   避免 904×407 等矮窗横幅占半屏、把集列表/空态挤到浮动 mini 卡片下面。S/M 不受影响。
 */
internal fun resolveFavoriteFolderBannerHeight(
    window: AppWindowLayout,
    containerHeight: Dp = window.heightDp,
): Dp {
    if (window.heightCompact) {
        val containerCap = (containerHeight * FAVORITES_BANNER_COMPACT_MAX_FRACTION)
            .coerceAtLeast(0.dp)
        return minOf(FAVORITES_BANNER_HEIGHT_COMPACT, containerCap)
    }
    return if (window.widthClass == WindowWidthClass.Medium) {
        FAVORITES_BANNER_HEIGHT_M
    } else {
        FAVORITES_BANNER_HEIGHT_S
    }
}

/**
 * 跨断点自动进详情的折叠状态机结果。
 * @param pending 本帧更新后的“曾在活跃+RESUMED 见过双栏”挂起标记（需由调用方持久化）
 * @param shouldTrigger 本帧是否消费一次折叠（仅在活跃+RESUMED 首次见到单栏且 pending=true 时为真）
 */
internal data class CollapseAutoOpenTransition(
    val pending: Boolean,
    val shouldTrigger: Boolean,
)

/**
 * 跨断点折叠自动进详情状态机（生产唯一判定，纯函数可单测）：
 * - 只有页面活跃且 RESUMED 看到双栏（split=true）才记 pending=true（“上一帧确实以活跃+RESUMED 见过 L/H”）；
 * - 之后首次在活跃+RESUMED 变成单栏（split=false）且 pending=true 时触发并清 false，保证只消费一次；
 * - 未 RESUMED（重建/回前台/分屏 resize 的过渡态）原样保留 pending：不消费边沿、不丢正常触发；
 * - 非活跃（离屏 Tab / 离开页面）清 pending，离屏旋转或随后进入单列均不触发；
 * - 被上层路由覆盖时由 UI 层在“入口 ON_PAUSE 且宿主仍 RESUMED”清 pending，返回不补推。
 * 冷启动/首帧（pending=false）即使单栏也不触发。
 */
internal fun advanceCollapseAutoOpen(
    pending: Boolean,
    split: Boolean,
    active: Boolean,
    resumed: Boolean,
): CollapseAutoOpenTransition {
    if (!active) return CollapseAutoOpenTransition(pending = false, shouldTrigger = false)
    if (!resumed) return CollapseAutoOpenTransition(pending = pending, shouldTrigger = false)
    return when {
        split -> CollapseAutoOpenTransition(pending = true, shouldTrigger = false)
        pending -> CollapseAutoOpenTransition(pending = false, shouldTrigger = true)
        else -> CollapseAutoOpenTransition(pending = false, shouldTrigger = false)
    }
}

/**
 * 收藏 Tab 折叠后进入详情目标解析（生产调用，纯函数可单测）：
 * 仅当前已是单栏、列表已加载、非排序模式、且右栏选中夹仍在 folders 中时返回该夹 id；
 * 未加载完/排序模式/无有效选中/选中已删返回 null。是否允许触发由 [advanceCollapseAutoOpen] 决定。
 */
internal fun favoriteAutoOpenTarget(
    split: Boolean,
    loaded: Boolean,
    sortMode: Boolean,
    selectedId: Long?,
    folders: List<FavoriteFolderSummary>,
): Long? {
    if (split || !loaded || sortMode) return null
    val id = selectedId ?: return null
    return id.takeIf { candidate -> folders.any { it.folder.id == candidate } }
}

/**
 * B 站收藏页折叠后进入详情目标解析（生产调用，纯函数可单测）：
 * 仅当前已是单栏、已登录、非加载中、目录非空且解析出的选中收藏夹仍存在时返回 id；
 * “稍后再看”入口不在 folders 中不会命中。
 */
internal fun biliAutoOpenTarget(
    split: Boolean,
    loggedIn: Boolean,
    loading: Boolean,
    selectedId: Long?,
    folders: List<BiliFavFolder>,
): Long? {
    if (split || !loggedIn || loading) return null
    val id = selectedId ?: return null
    return id.takeIf { candidate -> folders.any { it.id == candidate } }
}

/** 收藏夹简报进度比例（0..1）：上次续播位置 / 本夹总时长；无数据时 0。 */
internal fun favoriteFolderProgressFraction(
    lastPlayedPositionMs: Long?,
    totalDurationMs: Long,
): Float {
    if (lastPlayedPositionMs == null || lastPlayedPositionMs <= 0L || totalDurationMs <= 0L) return 0f
    return (lastPlayedPositionMs.toDouble() / totalDurationMs.toDouble()).toFloat().coerceIn(0f, 1f)
}
