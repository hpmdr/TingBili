package cn.debubu.tingbili.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshotFlow

/**
 * 保留 [scrollState] 的用户滚动偏移，避免视口临时变大时被 `ScrollState.maxValue` setter 截断后回顶/跳位。
 *
 * 典型场景：竖屏 Tab 页（`Modifier.verticalScroll`）离开 Tab 进入二级页时，底部导航栏隐藏导致内容区
 * 视口变高；`ScrollingLayoutNode` 重新测量后 `maxValue` 变小（`contentHeight - viewportHeight`），
 * `maxValue` setter 会把 `value` clamp 到新上限（若页面可滚距离小于底栏高度，甚至直接 clamp 到 0）。
 * 返回 Tab 页后 `maxValue` 恢复，但被截断的 `value` 不会自行还原。
 *
 * [savedOffset] 由宿主在 NavHost 之外持有（`rememberSaveable`），跨目的地进出保持；本函数把
 * 「maxValue 缩小导致的值 clamp」视为非用户意图，不覆盖已保存偏移，并在 `maxValue` 足够后
 * 用 `scrollTo` 还原；用户新的滚动（`isScrollInProgress`）优先并更新保存值。
 */
@Composable
fun PreserveScrollOffset(
    scrollState: ScrollState,
    savedOffset: MutableState<Int>,
) {
    LaunchedEffect(scrollState) {
        var lastValue = scrollState.value
        var lastMax = scrollState.maxValue
        // 进入组合时若已有保存偏移且与当前（可能已被 clamp 的）值不同，待布局可容纳后还原。
        var pending = savedOffset.value.takeIf { it > 0 && it != scrollState.value } ?: 0
        snapshotFlow {
            Triple(scrollState.value, scrollState.maxValue, scrollState.isScrollInProgress)
        }.collect { (value, max, inProgress) ->
            if (max == Int.MAX_VALUE) return@collect
            val clamped = value < lastValue && max < lastMax && value == max
            if (clamped) {
                // 视口连续多步变大时保留最大偏移（不丢此前保存的用户意图）。
                pending = maxOf(pending, savedOffset.value, lastValue)
            } else if (value != lastValue) {
                if (pending != 0) {
                    if (value == pending) {
                        pending = 0
                        savedOffset.value = value
                    } else if (inProgress) {
                        // 还原前用户主动滚动：以用户最新位置为准。
                        pending = 0
                        savedOffset.value = value
                    }
                } else {
                    savedOffset.value = value
                }
            }
            if (pending != 0 && !inProgress && max >= pending && value != pending) {
                scrollState.scrollTo(pending)
            }
            lastValue = value
            lastMax = max
        }
    }
}
