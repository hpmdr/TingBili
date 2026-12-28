package cn.debubu.tingbili.feature.space

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/**
 * UP 主主页版式策略（纯函数，可单测；不读方向/设备）：
 * - Single：单列（SpaceHeader + 吸顶排序/搜索 + 视频行），S/M/2x/窄 H/搜索展开；
 * - CompactSplit：矮窗紧凑双栏（左资料 240–260dp 可滚 + 右排序/单列作品），容器宽 ≥800dp；
 * - Split：宽窗双栏（左资料 340/360dp 固定 + 右排序/网格作品），容器宽 ≥840dp。
 *
 * 对齐 ADAPTIVE_REFLOW_PLAN §3 页 25 / §10.25 与 UI_DESIGN_SYSTEM §6.3：
 * 2x 字体（fontScale > 1.3）一律回退单列。
 */
enum class SpaceLayoutMode { Single, CompactSplit, Split }

/** 文本双栏字体缩放上限（与全站 1.3 门控同单点；值不变，仅引用 L1）。 */
internal const val SPACE_MAX_FONT_SCALE =
    cn.debubu.tingbili.core.ui.adaptive.TEXT_SPLIT_MAX_FONT_SCALE

internal val SPACE_SPLIT_MIN_WIDTH: Dp = 840.dp
internal val SPACE_COMPACT_SPLIT_MIN_WIDTH: Dp = 800.dp
internal val SPACE_XL_MIN_WIDTH: Dp = 1200.dp
internal val SPACE_PROFILE_MIN_WIDTH: Dp = 240.dp
internal val SPACE_PROFILE_MAX_WIDTH: Dp = 260.dp
internal val SPACE_PROFILE_L_WIDTH: Dp = 340.dp
internal val SPACE_PROFILE_XL_WIDTH: Dp = 360.dp
/** 双栏整体居中最大宽（XL 不无限拉长，ADAPTIVE_REFLOW_PLAN §6.1 / §10.25 修订）。 */
internal val SPACE_SPLIT_MAX_WIDTH: Dp = 1320.dp
internal val SPACE_GRID_MIN_CELL_WIDTH: Dp = 300.dp
internal val SPACE_GRID_GAP: Dp = 12.dp
internal val SPACE_GRID_HORIZONTAL_PADDING: Dp = 16.dp
internal const val SPACE_GRID_MAX_COLUMNS = 3

/** 按容器宽 / 矮窗 / 字体缩放决定 UP 主主页版式。 */
internal fun resolveSpaceLayout(
    containerWidth: Dp,
    compactHeight: Boolean,
    fontScale: Float,
): SpaceLayoutMode {
    if (fontScale > SPACE_MAX_FONT_SCALE) return SpaceLayoutMode.Single
    return if (compactHeight) {
        if (containerWidth >= SPACE_COMPACT_SPLIT_MIN_WIDTH) {
            SpaceLayoutMode.CompactSplit
        } else {
            SpaceLayoutMode.Single
        }
    } else {
        if (containerWidth >= SPACE_SPLIT_MIN_WIDTH) SpaceLayoutMode.Split else SpaceLayoutMode.Single
    }
}

/**
 * 左资料栏宽：CompactSplit 为容器 30% 夹在 240–260dp；Split 为 340dp、容器 ≥1200dp 时 360dp；
 * Single 0dp（无左栏）。
 */
internal fun resolveSpaceProfileWidth(containerWidth: Dp, mode: SpaceLayoutMode): Dp = when (mode) {
    SpaceLayoutMode.CompactSplit ->
        (containerWidth * 0.30f).coerceIn(SPACE_PROFILE_MIN_WIDTH, SPACE_PROFILE_MAX_WIDTH)
    SpaceLayoutMode.Split ->
        if (containerWidth >= SPACE_XL_MIN_WIDTH) SPACE_PROFILE_XL_WIDTH else SPACE_PROFILE_L_WIDTH
    SpaceLayoutMode.Single -> 0.dp
}

/**
 * 右栏作品网格列数：按右窗格自身宽扣左右各 16dp 内边距，minCell 300dp、间距 12dp，封顶 maxColumns。
 * 典型右窗：575→1、859→2、1159→3。
 */
internal fun resolveSpaceGridColumns(
    paneWidth: Dp,
    maxColumns: Int = SPACE_GRID_MAX_COLUMNS,
): Int {
    require(maxColumns >= 1) { "maxColumns must be >= 1" }
    if (paneWidth <= 0.dp) return 1
    val inner = paneWidth.value - SPACE_GRID_HORIZONTAL_PADDING.value * 2f
    if (inner <= 0f) return 1
    val slot = SPACE_GRID_MIN_CELL_WIDTH.value + SPACE_GRID_GAP.value
    return floor((inner + SPACE_GRID_GAP.value) / slot).toInt().coerceIn(1, maxColumns)
}
