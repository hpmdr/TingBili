package cn.debubu.tingbili.feature.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/** 首页发现流网格整体居中最大宽度（XL 不无限拉伸，ADAPTIVE_REFLOW_PLAN §3 页 1 / §10.1）。 */
internal val HOME_GRID_MAX_WIDTH = 1280.dp

/** 首页搜索行最大宽度（XL 时网格 1280 居中、搜索行保持 840 不拉长，§10.1）。 */
internal val HOME_SEARCH_MAX_WIDTH = 840.dp

/** 网格容器左右内容边距（含左右各 12dp，网格与头部外沿对齐）。 */
internal val HOME_GRID_HORIZONTAL_PADDING = 12.dp

/** 网格列间距。 */
internal val HOME_GRID_ITEM_SPACING = 12.dp

/** 网格最大列数（XL 封顶 6 列，不再无限增列）。 */
internal const val HOME_GRID_MAX_COLUMNS = 6

/**
 * 首页网格列数（纯策略，可单测）：
 * - 入参 [containerWidth] 是网格居中容器总宽（含左右各 [HOME_GRID_HORIZONTAL_PADDING] 内容边距）；
 * - 按剩余内宽与最小列宽档位计算列数，封顶 [maxColumns]；
 * - 宽度不足/非正返回 1 列；
 * - 不看字体缩放：2x 字体时卡片高度自然增长而不是把列数压少（蓝图要求）。
 *
 * 典型窗口：412→2、640→3、720→3、824→4、1200→6、1520→6。
 */
internal fun resolveHomeGridColumns(
    containerWidth: Dp,
    maxColumns: Int = HOME_GRID_MAX_COLUMNS,
): Int {
    if (containerWidth <= 0.dp) return 1
    val inner = containerWidth.value - HOME_GRID_HORIZONTAL_PADDING.value * 2f
    val minCell = when {
        containerWidth >= 1200.dp -> 184f
        containerWidth >= 840.dp -> 176f
        else -> 168f
    }
    val spacing = HOME_GRID_ITEM_SPACING.value
    val columns = floor((inner + spacing) / (minCell + spacing)).toInt()
    return columns.coerceIn(1, maxColumns.coerceAtLeast(1))
}
