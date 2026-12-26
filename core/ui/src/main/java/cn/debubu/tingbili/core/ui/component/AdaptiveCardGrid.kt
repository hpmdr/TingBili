package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 网格列数纯逻辑（UI_DESIGN_SYSTEM §6.2 D Feed/Grid）：
 * 按容器宽度、最小列宽、列间距与最大列数计算；宽度不足时至少 1 列，XL 封顶 maxColumns。
 * 默认 340dp 最小列宽 / 12dp 间距 / 最多 3 列：412→1、720→2、904→2、1280→3、1600→3。
 */
fun resolveGridColumnCount(
    widthDp: Dp,
    minCellWidthDp: Dp = TingBiliDimens.gridMinCellWidth,
    spacingDp: Dp = TingBiliDimens.space3,
    maxColumns: Int = TingBiliDimens.gridMaxColumns,
): Int {
    require(maxColumns >= 1) { "maxColumns must be >= 1" }
    require(minCellWidthDp > 0.dp) { "minCellWidthDp must be > 0" }
    require(spacingDp >= 0.dp) { "spacingDp must be >= 0" }
    if (widthDp <= 0.dp) return 1
    val slot = minCellWidthDp.value + spacingDp.value
    val count = ((widthDp.value + spacingDp.value) / slot).toInt().coerceIn(1, maxColumns)
    return count
}

/**
 * 简版自适应卡片网格（R3 列表页复用）：按自身容器宽度计算列数并封顶，支持稳定 key。
 * 列表外层避免无限增列；卡片间距默认 12dp。
 */
@Composable
fun <T> AdaptiveCardGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    minCellWidth: Dp = TingBiliDimens.gridMinCellWidth,
    spacing: Dp = TingBiliDimens.space3,
    maxColumns: Int = TingBiliDimens.gridMaxColumns,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    itemKey: ((T) -> Any)? = null,
    itemContent: @Composable (T) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val columns = resolveGridColumnCount(
            widthDp = maxWidth,
            minCellWidthDp = minCellWidth,
            spacingDp = spacing,
            maxColumns = maxColumns,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(spacing),
            horizontalArrangement = Arrangement.spacedBy(spacing),
        ) {
            items(items, key = itemKey) { item -> itemContent(item) }
        }
    }
}
