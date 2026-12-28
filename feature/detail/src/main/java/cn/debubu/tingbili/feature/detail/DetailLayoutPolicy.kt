package cn.debubu.tingbili.feature.detail

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 视频详情页布局策略（纯函数，可单测；ADAPTIVE_REFLOW_PLAN §3 页 28 / §10.28 / §7-3）。
 *
 * - 断点只按内容区宽/窗口高/fontScale，不看方向/设备类型；
 * - L（≥840 且高 ≥480）55/45 双栏，min 420/400，XL 居中 1320（左 ≤760、右 ≤560）；
 * - H（高 <480 宽 ≥600）42/58 双栏，min 320；播放/详情按 §7-3 始终可双栏（仍须两栏
 *   满足 min 320），fontScale ≥1.3 时压缩次要信息（隐藏统计行）而不是回退单列；
 * - S/M 或宽不足单列，M 封顶 720。
 */

/** L/XL 双栏整体最大宽度（系统 §6.1：XL 1320dp 居中）。 */
internal val DETAIL_CONTENT_MAX_WIDTH = 1320.dp

/** M 单列最大内容宽度（系统 §6.1 / 页 28：720dp；超过居中不再拉长）。 */
internal val DETAIL_SINGLE_MAX_WIDTH = 720.dp

private const val REGULAR_SPLIT_LEFT_FRACTION = 0.55f
private const val COMPACT_SPLIT_LEFT_FRACTION = 0.42f
private val REGULAR_MIN_LEFT = 420.dp
private val REGULAR_MIN_RIGHT = 400.dp
private val REGULAR_MAX_LEFT = 760.dp
private val REGULAR_MAX_RIGHT = 560.dp
private val COMPACT_MIN_PANE = 320.dp
private val COMPACT_COVER_HEIGHT = 88.dp
private val SINGLE_COMPACT_COVER_HEIGHT = 124.dp
private val SINGLE_COVER_MAX_HEIGHT = 300.dp
private const val SPLIT_COVER_MAX_VIEWPORT_FRACTION = 0.44f
/**
 * 详情 H 双栏「信息密度」阈值（≥1.3 时隐藏统计行）：语义是**密度收起**而非文本分栏门控，
 * 且含等号（≥）与 L1 `allowsTextSplit`（≤1.3 通过）方向相反，故保留本地字面量、不引用 L1 单点；
 * 数值同为 1.3 仅为与 §6.3 字阶档位对齐（审查 P2-3 留痕更正）。
 */
private const val H_DENSE_FONT_SCALE_THRESHOLD = 1.3f

/**
 * 详情页分栏判定：视频详情按用户确认的 §7-3「始终可双栏」，H（矮窗）在 2x 下也保持双栏
 * （左栏压缩次要信息/可滚）。但「始终可双栏」仍以两栏都能满足 [TingBiliDimens.paneMinWidth]
 * 为前提：内容宽 600–640dp 的矮窗若硬拆双栏，每栏只有约 280–320dp，宁可按内容宽回退单列。
 */
internal fun resolveDetailPanePolicy(widthDp: Dp, heightDp: Dp, fontScale: Float): PanePolicy =
    resolvePanePolicy(
        widthDp = widthDp,
        heightDp = heightDp,
        fontScale = fontScale,
        alwaysSplitInCompactHeight = widthDp >= TingBiliDimens.paneMinWidth * 2f + 1.dp,
    )

/**
 * 壳层口径入口：
 * - 常规高度（≥480dp）下壳层 `panePolicy == Single` 且**未测量**（`isMeasuredContent=false`，
 *   首帧/无壳保守单列）时跟随壳层先单列，待内容宽测量后自动切双栏；
 * - 已测量（`isMeasuredContent=true`）时即使壳层因文本字号门控为 Single，本页公式在 2x 下
 *   仍按「始终可双栏」（alwaysSplit 按宽传入）重算为 Split——不能拿已测量的字号回退
 *   Single 误判为未测量（审查 P1 修复：以 isMeasuredContent 区分两种 Single）；
 * - 矮窗高度（<480dp）壳层默认策略会按文本类 1.5x 回退，但详情页按 §7-3 始终可双栏，
 *   故矮窗始终用本页公式重算（2x 也 CompactSplit）。
 */
internal fun resolveDetailPanePolicy(window: AppWindowLayout): PanePolicy {
    if (!window.heightCompact && window.panePolicy == PanePolicy.Single && !window.isMeasuredContent) {
        return PanePolicy.Single
    }
    return resolveDetailPanePolicy(window.widthDp, window.heightDp, window.fontScale)
}

/** 双栏整体宽度封顶 1320dp（居中由布局层完成）。 */
internal fun resolveDetailSplitContentWidth(availableWidth: Dp): Dp =
    availableWidth.coerceIn(0.dp, DETAIL_CONTENT_MAX_WIDTH)

/** M/窄窗单列内容宽度：S 满宽，M 封顶 720dp。 */
internal fun resolveDetailSingleColumnWidth(availableWidth: Dp): Dp =
    availableWidth.coerceIn(0.dp, DETAIL_SINGLE_MAX_WIDTH)

internal data class DetailSplitWidths(val left: Dp, val right: Dp)

/**
 * 双栏左右宽度：L 55%/45%（min 420/400，max 760/560）；H 42%/58%（min 320）。
 * 宽度不足以同时满足 min 时退化为对半分隔，避免一侧被压成 0。
 */
internal fun resolveDetailSplitWidths(
    totalWidth: Dp,
    compactHeight: Boolean,
    dividerWidth: Dp = TingBiliDimens.paneDividerThickness,
): DetailSplitWidths {
    val safeTotal = totalWidth.coerceAtLeast(0.dp)
    val available = (safeTotal - dividerWidth).coerceAtLeast(0.dp)
    if (available <= 0.dp) return DetailSplitWidths(0.dp, 0.dp)
    val fraction = if (compactHeight) COMPACT_SPLIT_LEFT_FRACTION else REGULAR_SPLIT_LEFT_FRACTION
    val minLeft = (if (compactHeight) COMPACT_MIN_PANE else REGULAR_MIN_LEFT).coerceAtMost(available / 2f)
    val minRight = (if (compactHeight) COMPACT_MIN_PANE else REGULAR_MIN_RIGHT).coerceAtMost(available / 2f)
    val maxLeft = if (compactHeight) available else REGULAR_MAX_LEFT
    val maxRight = if (compactHeight) null else REGULAR_MAX_RIGHT
    val lower = maxOf(
        minLeft,
        if (maxRight != null) (available - maxRight).coerceAtLeast(0.dp) else 0.dp,
    )
    val upper = minOf((available - minRight).coerceAtLeast(0.dp), maxLeft)
    val left = if (lower <= upper) {
        (available * fraction).coerceIn(lower, upper)
    } else {
        available / 2f
    }
    return DetailSplitWidths(left = left, right = (available - left).coerceAtLeast(0.dp))
}

/** 单列封面高度：矮窗保持 124dp 居中；普通宽度 16:9 且封顶 300dp（M 不占半屏）。 */
internal fun resolveDetailSingleCoverHeight(contentWidth: Dp, compactHeight: Boolean): Dp {
    if (compactHeight) return SINGLE_COMPACT_COVER_HEIGHT
    return (contentWidth * 9f / 16f).coerceIn(0.dp, SINGLE_COVER_MAX_HEIGHT)
}

/** 双栏封面高度：H 压到 88dp 居中（保证首屏播放/收藏按钮完整可见）；L 按 16:9 自适应且封顶约 44% 视口高。 */
internal fun resolveDetailSplitCoverHeight(
    paneContentWidth: Dp,
    viewportHeight: Dp,
    compactHeight: Boolean,
): Dp {
    if (compactHeight) return COMPACT_COVER_HEIGHT
    val widthDriven = (paneContentWidth * 9f / 16f).coerceAtLeast(0.dp)
    val viewportCap = (viewportHeight * SPLIT_COVER_MAX_VIEWPORT_FRACTION).coerceAtLeast(0.dp)
    return minOf(widthDriven, viewportCap)
}

/**
 * 统计行显示策略：H 双栏 + 大字体（≥1.3x）作为次要信息收起，优先保证标题/UP/操作在首屏可读。
 * 1.3x 已与标题两行/UP 一行同档，一并隐藏统计行以守住首屏按钮可见预算。
 */
internal fun shouldShowDetailStats(compactSplit: Boolean, fontScale: Float, hasStat: Boolean): Boolean =
    hasStat && !(compactSplit && fontScale >= H_DENSE_FONT_SCALE_THRESHOLD)

/**
 * H 紧凑右栏是否真实为浮动 mini 预留视口高度：
 * 仅 H 双栏且当前确有播放曲目（壳层 mini 可见）时预留；L/XL 保持内容 padding 避让，不缩视口。
 */
internal fun shouldReserveMiniPlayerSpace(compactSplit: Boolean, hasCurrentTrack: Boolean): Boolean =
    compactSplit && hasCurrentTrack

/** 右栏 LazyColumn 外层底部 padding：真实预留时缩视口，避免任意滚动位置被浮动 mini 覆盖。 */
internal fun detailRightListOuterBottomPadding(reserveMiniSpace: Boolean, miniPlayerClearance: Dp): Dp =
    if (reserveMiniSpace) miniPlayerClearance else 0.dp

/**
 * 右栏 LazyColumn contentPadding.bottom：
 * 真实预留时只留 16dp 呼吸位（容器已按 MiniPlayerClearance 缩视口，避免双重叠加）；
 * L/XL 未缩视口时继续用 MiniPlayerClearance 让末项可滚到 mini 上方。
 */
internal fun detailRightListContentBottomPadding(reserveMiniSpace: Boolean, miniPlayerClearance: Dp): Dp =
    if (reserveMiniSpace) 16.dp else miniPlayerClearance

/** 右栏列表末尾 spacer：H 紧凑可缩为 12dp，L/XL 保持 24dp。 */
internal fun detailRightTrailingSpacer(compactSplit: Boolean): Dp =
    if (compactSplit) 12.dp else 24.dp

/** 主按钮文案：与旧逻辑一致（准备中/正在播放/继续播放/播放全部/播放）。 */
internal fun detailPlayButtonLabel(
    startingPlay: Boolean,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    trackCount: Int,
): String = when {
    startingPlay -> "准备中…"
    focus != null ->
        if (focus.isPlaying) "正在播放 P${focus.index + 1}" else "继续播放 P${focus.index + 1}"
    historyPoint != null -> "继续播放 P${historyPoint.index + 1}"
    trackCount > 1 -> "播放全部 (${trackCount}P)"
    else -> "播放"
}

/** 吸顶 Tab 标签（单列与右栏共用，文案不变）。 */
internal fun detailTabTitles(trackCount: Int): List<String> =
    listOf("分P $trackCount", "相关推荐")

/**
 * 单列 LazyColumn 里吸顶 Tab 的下标：封面/标题/UP 3 项 + 刷新错误 0/1 + 统计 0/1 + 操作 1 + 简介 0/1。
 * 与 [detailInfoItems] 的 item 顺序严格对应（改动信息块项数时同步更新并跑单测）。
 */
internal fun detailSingleTabHeaderIndex(
    hasRefreshError: Boolean,
    hasStat: Boolean,
    hasDesc: Boolean,
): Int = 3 +
    (if (hasRefreshError) 1 else 0) +
    (if (hasStat) 1 else 0) +
    1 +
    (if (hasDesc) 1 else 0)

/** 定位当前按钮显隐（单列吸顶 Tab 之后、或右栏 Tab 常驻时，仅在分P Tab 且当前行不可见时显示）。 */
internal fun shouldShowDetailLocateCurrent(
    selectedTab: Int,
    focusIndex: Int?,
    trackCount: Int,
    listAtHeader: Boolean,
    currentRowVisible: Boolean,
): Boolean = selectedTab == 0 &&
    focusIndex != null &&
    trackCount > 1 &&
    listAtHeader &&
    !currentRowVisible
