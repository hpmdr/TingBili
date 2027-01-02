package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 收藏域布局策略（纯函数，可单测）：
 * - 本地收藏 Tab / 收藏夹详情已按 2026-12-30 定稿改为 Expanded 网格 + 单列详情（见
 *   `docs/design/FAVORITES_LANDSCAPE_GRID_REDESIGN.md`），本文件的网格样式/列宽/来源定位/拖拽映射
 *   纯函数服务该网格；
 * - B 站收藏页内独立 List-Detail 已于 L-25/D-01 删除（现行壳层下恒不可达），其 split/左宽/
 *   跨断点自动进详情策略随之退役，不再保留；
 * - 只消费壳层 [AppWindowLayout] 的 `heightCompact` / `widthClass` 等派生结果，不看方向/设备。
 */

/** 收藏夹详情内容最大宽度（单列详情居中封顶）。 */
internal val FAVORITES_DETAIL_MAX_WIDTH = 900.dp

/** 多列收藏目录网格整体居中最大宽度（XL 不无限拉长；单列沿用 readingMaxWidth 720）。 */
internal val FAVORITES_GRID_MAX_WIDTH = 1200.dp

/** 收藏目录网格前两张固定卡（我的最爱 / B站收藏）的 item 下标数。 */
internal const val FAVORITES_FIXED_ITEM_COUNT = 2

/** 收藏目录网格卡片形态（对齐历史网格口径）。 */
internal enum class FavoritesCatalogStyle { Row, CompactGrid, Grid }

/** 列数 ≤1（S/M/2x 回退）走单列 Row 卡；多列时按容器是否矮窗选紧凑/完整网格卡。 */
internal fun resolveFavoritesCatalogStyle(
    columns: Int,
    compactHeight: Boolean,
): FavoritesCatalogStyle = when {
    columns <= 1 -> FavoritesCatalogStyle.Row
    compactHeight -> FavoritesCatalogStyle.CompactGrid
    else -> FavoritesCatalogStyle.Grid
}

/** 单列居中限宽 720dp；多列居中封顶 1200dp（XL 不无限拉长）。 */
internal fun favoritesGridMaxWidth(columns: Int): Dp =
    if (columns <= 1) TingBiliDimens.readingMaxWidth else FAVORITES_GRID_MAX_WIDTH

/**
 * 顶栏副标题计数口径（纯函数，可单测；D-03 选项 A）：
 * - 自建收藏夹数只数用户自建夹，排除系统默认夹「我的最爱」（该夹不计入数字，
 *   但仍由目录首位正常展示，不因本口径隐藏）；
 * - BV 数只数统一条目中 bv 非空项，收藏夹条目不计入。
 */
internal fun manualFavoriteFolderCount(folders: List<FavoriteFolderSummary>): Int =
    folders.count { !it.folder.isDefault }

/** 顶栏副标题 BV 数：统一条目中 bv 非空项数（纯函数，可单测）。 */
internal fun bvFavoriteCount(entries: List<UnifiedFavorite>): Int =
    entries.count { it.bv != null }

/**
 * 收藏顶栏副标题文案（纯函数，可单测）：明示「自建」口径，
 * 避免只有默认夹时「0 个收藏夹」与目录首位「我的最爱」读起来矛盾。
 */
internal fun favoritesCatalogMeta(manualCount: Int, bvCount: Int): String =
    "自建收藏夹 $manualCount · $bvCount 个 BV"

/**
 * 网格来源定位下标：0=我的最爱、1=B站收藏入口、entries 下标 +2；无来源/未命中返回 -1。
 */
internal fun favoriteCatalogSourceIndex(
    sourceFolderId: Long?,
    sourceBvid: String?,
    defaultFolderId: Long?,
    entries: List<UnifiedFavorite>,
): Int = when {
    sourceFolderId != null && defaultFolderId != null && sourceFolderId == defaultFolderId -> 0
    sourceFolderId != null ->
        entries.indexOfFirst { it.folder?.folder?.id == sourceFolderId }
            .let { if (it >= 0) it + FAVORITES_FIXED_ITEM_COUNT else -1 }
    sourceBvid != null ->
        entries.indexOfFirst { it.bv?.bvid == sourceBvid }
            .let { if (it >= 0) it + FAVORITES_FIXED_ITEM_COUNT else -1 }
    else -> -1
}

/**
 * 网格拖拽 from/to key → entries 的 from/to key（纯函数，可单测）：
 * - from 必须是可排序 entry（固定前两卡返回 null，永不被拖动）；
 * - to 命中 entries 用该 entry；落到固定前两卡/未知 key 时钳制到第一个可排序位置（entries.first）；
 * - 同项返回 null。
 */
internal fun favoriteGridDragMove(
    fromKey: Any?,
    toKey: Any?,
    entries: List<UnifiedFavorite>,
): Pair<FavoriteEntryKey, FavoriteEntryKey>? {
    val from = entries.firstOrNull { it.key == fromKey } ?: return null
    val to = entries.firstOrNull { it.key == toKey } ?: entries.firstOrNull() ?: return null
    if (from.entryKey == to.entryKey) return null
    return from.entryKey to to.entryKey
}

private val FAVORITES_BANNER_HEIGHT_S = 240.dp
private val FAVORITES_BANNER_HEIGHT_M = 200.dp
private val FAVORITES_BANNER_HEIGHT_COMPACT = 120.dp
private const val FAVORITES_BANNER_COMPACT_MAX_FRACTION = 0.35f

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

/** 收藏夹简报进度比例（0..1）：上次续播位置 / 本夹总时长；无数据时 0。 */
internal fun favoriteFolderProgressFraction(
    lastPlayedPositionMs: Long?,
    totalDurationMs: Long,
): Float {
    if (lastPlayedPositionMs == null || lastPlayedPositionMs <= 0L || totalDurationMs <= 0L) return 0f
    return (lastPlayedPositionMs.toDouble() / totalDurationMs.toDouble()).toFloat().coerceIn(0f, 1f)
}
