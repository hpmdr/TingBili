package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

const val DEFAULT_SPLIT_LEFT_FRACTION = 0.4f
private const val SPLIT_DIVIDER_ALPHA = 0.55f

/**
 * 双栏左栏宽度纯逻辑：优先固定宽，否则按比例；始终扣掉 1dp 分隔线并钳制到可用宽。
 */
fun resolveSplitLeftWidth(
    totalWidth: Dp,
    fixedLeftWidth: Dp? = null,
    leftFraction: Float = DEFAULT_SPLIT_LEFT_FRACTION,
    dividerWidth: Dp = TingBiliDimens.paneDividerThickness,
): Dp {
    val available = (totalWidth - dividerWidth).coerceAtLeast(0.dp)
    if (fixedLeftWidth != null) return fixedLeftWidth.coerceIn(0.dp, available)
    val fraction = leftFraction.coerceIn(0.1f, 0.9f)
    return available * fraction
}

/**
 * 共享双栏骨架（按窗口容器约束，不读方向/设备）：
 * - [split] 由调用方按 `LocalWindowLayout.current.panePolicy` 或容器 `resolvePanePolicy` 决定；
 * - 左栏支持固定宽度（[leftPaneWidth]）或比例（[leftPaneFraction]）；
 * - 中间 1dp outlineVariant 0.55 分隔，左右各自 fillMaxHeight（独立滚动由 pane 内容负责）；
 * - 非双栏时只渲染 [singlePane]。
 * 不重复顶栏：页级顶栏跨栏，pane 内用 PaneHeader。
 */
@Composable
fun AdaptiveSplitLayout(
    split: Boolean,
    modifier: Modifier = Modifier,
    leftPaneWidth: Dp? = null,
    leftPaneFraction: Float = DEFAULT_SPLIT_LEFT_FRACTION,
    showDivider: Boolean = true,
    singlePane: @Composable () -> Unit,
    leftPane: @Composable () -> Unit,
    rightPane: @Composable () -> Unit,
) {
    if (!split) {
        Box(modifier = modifier.fillMaxSize()) { singlePane() }
        return
    }
    val dividerWidth = if (showDivider) TingBiliDimens.paneDividerThickness else 0.dp
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val leftWidth = resolveSplitLeftWidth(
            totalWidth = maxWidth,
            fixedLeftWidth = leftPaneWidth,
            leftFraction = leftPaneFraction,
            dividerWidth = dividerWidth,
        )
        val rightWidth = (maxWidth - leftWidth - dividerWidth).coerceAtLeast(0.dp)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.width(leftWidth).fillMaxHeight()) { leftPane() }
            if (showDivider) {
                Box(
                    modifier = Modifier
                        .width(TingBiliDimens.paneDividerThickness)
                        .fillMaxHeight()
                        .background(
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = SPLIT_DIVIDER_ALPHA)
                        )
                )
            }
            Box(modifier = Modifier.width(rightWidth).fillMaxHeight()) { rightPane() }
        }
    }
}
