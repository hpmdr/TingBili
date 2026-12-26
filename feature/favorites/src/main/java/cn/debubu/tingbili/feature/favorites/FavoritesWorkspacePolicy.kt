package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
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
internal const val FAVORITES_SPLIT_MAX_FONT_SCALE = 1.3f

/** 双栏工作区整体最大宽度（XL 居中，不无限拉长）。 */
internal val FAVORITES_WORKSPACE_MAX_WIDTH = 1280.dp

/** 收藏夹详情右栏内容最大宽度（XL 左 360 + 右 ≤900 居中）。 */
internal val FAVORITES_DETAIL_MAX_WIDTH = 900.dp

private val FAVORITES_LEFT_WIDTH_COMPACT = 300.dp
private val FAVORITES_LEFT_WIDTH_LARGE = 340.dp
private val FAVORITES_LEFT_WIDTH_XLARGE = 360.dp
private val FAVORITES_RIGHT_MIN_WIDTH = 320.dp
private val FAVORITES_XLARGE_WIDTH_BREAKPOINT = 1200.dp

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

/** 收藏夹简报进度比例（0..1）：上次续播位置 / 本夹总时长；无数据时 0。 */
internal fun favoriteFolderProgressFraction(
    lastPlayedPositionMs: Long?,
    totalDurationMs: Long,
): Float {
    if (lastPlayedPositionMs == null || lastPlayedPositionMs <= 0L || totalDurationMs <= 0L) return 0f
    return (lastPlayedPositionMs.toDouble() / totalDurationMs.toDouble()).toFloat().coerceIn(0f, 1f)
}
