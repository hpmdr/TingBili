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
 * mini 播放条显隐状态（方案 A'）：
 * - 上滑浏览列表时收起、下滑回看时出现（只收 mini 条，底栏不动）；
 * - 手势关闭已禁用（误触后同首歌无召回入口）：dismiss 仅保留给未来的显式关闭入口，目前没有调用方。
 */
class MiniPlayerVisibility {
    var scrollVisible by mutableStateOf(true)
        private set

    private var dismissedKey: String? by mutableStateOf(null)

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

    fun onTrackChanged(trackKey: String?) {
        if (trackKey != dismissedKey) {
            dismissedKey = null
            scrollVisible = true
        }
    }

    fun dismiss(trackKey: String) {
        dismissedKey = trackKey
    }

    /** 打开全屏时调用：回到列表时条子保持可见，不受此前滚动收起影响。 */
    fun reveal() {
        scrollVisible = true
    }

    /** 有曲目且未被手动关闭：决定是否占位（只在切歌/关闭时变，不在滚动时变）。 */
    fun isReserved(trackKey: String?): Boolean =
        trackKey != null && dismissedKey != trackKey

    fun isVisible(trackKey: String?): Boolean =
        isReserved(trackKey) && scrollVisible

    companion object {
        /** 滚动死区，避免手指微抖导致条子闪烁 */
        const val SCROLL_DEAD_ZONE_PX = 6f
    }
}

@Composable
fun rememberMiniPlayerVisibility(): MiniPlayerVisibility = remember { MiniPlayerVisibility() }
