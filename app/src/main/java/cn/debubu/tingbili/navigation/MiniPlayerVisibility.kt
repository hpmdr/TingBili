package cn.debubu.tingbili.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

/**
 * mini 播放条显隐状态：
 * - 上滑浏览列表时收起、下滑回看时出现（只收 mini 条，底栏不动）；
 * - 有无只看有没有曲目：不提供关闭（关闭后同首歌无召回入口，误触代价太大）。
 */
class MiniPlayerVisibility {
    var scrollVisible by mutableStateOf(true)
        private set

    val connection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy < -SCROLL_DEAD_ZONE_PX) {
                scrollVisible = false
            } else if (dy > SCROLL_DEAD_ZONE_PX) {
                scrollVisible = true
            }
            return Offset.Zero
        }
    }

    /** 切歌时复位：条子回到可见，避免上一首滚走的状态带到下一首。 */
    fun onTrackChanged() {
        scrollVisible = true
    }

    /** 打开全屏时调用：回到列表时条子保持可见，不受此前滚动收起影响。 */
    fun reveal() {
        scrollVisible = true
    }

    companion object {
        /** 滚动死区，避免手指微抖导致条子闪烁 */
        const val SCROLL_DEAD_ZONE_PX = 6f
    }
}

@Composable
fun rememberMiniPlayerVisibility(): MiniPlayerVisibility = remember { MiniPlayerVisibility() }
