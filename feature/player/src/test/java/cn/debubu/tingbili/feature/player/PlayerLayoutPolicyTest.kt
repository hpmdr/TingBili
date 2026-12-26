package cn.debubu.tingbili.feature.player

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerLayoutPolicyTest {

    private fun mode(width: Int, height: Int, fullscreen: Boolean = false) =
        resolvePlayerLayoutMode(width.dp, height.dp, fullscreen)

    @Test
    fun `portrait and tablet portrait stay single pane`() {
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(360, 640))
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(800, 1280))
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(839, 900))
    }

    @Test
    fun `wide tall windows use supporting pane`() {
        assertEquals(PlayerLayoutMode.SUPPORTING_PANE, mode(1280, 800))
        assertEquals(PlayerLayoutMode.SUPPORTING_PANE, mode(840, 480))
        assertEquals(PlayerLayoutMode.SUPPORTING_PANE, mode(1280, 480))
    }

    @Test
    fun `wide short windows use compact landscape`() {
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(904, 407))
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(640, 360))
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(600, 360))
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(840, 450))
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(840, 479))
    }

    @Test
    fun `narrow short windows use compact narrow fallback`() {
        assertEquals(PlayerLayoutMode.COMPACT_NARROW, mode(599, 360))
        assertEquals(PlayerLayoutMode.COMPACT_NARROW, mode(568, 320))
        assertEquals(PlayerLayoutMode.COMPACT_NARROW, mode(480, 400))
        assertEquals(PlayerLayoutMode.COMPACT_NARROW, mode(360, 320))
    }

    @Test
    fun `fullscreen lyrics always use single pane`() {
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(1280, 800, fullscreen = true))
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(904, 407, fullscreen = true))
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(640, 360, fullscreen = true))
        assertEquals(PlayerLayoutMode.SINGLE_PANE, mode(568, 320, fullscreen = true))
    }

    @Test
    fun `compact landscape stays split independent of font scale`() {
        // 播放页 H 设计例外：resolvePlayerLayoutMode 刻意不接 fontScale（区别于公共 resolvePanePolicy
        // 的文本双栏 1.5x 回退）；2x 时仍靠左栏隐藏次要行 + 播放键 48dp、右栏滚动保持双栏。
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(904, 407))
        assertEquals(PlayerLayoutMode.COMPACT_LANDSCAPE, mode(824, 367))
    }

    @Test
    fun `side pane tabs map to tab row indices in fixed order`() {
        assertEquals(
            listOf("歌词", "章节", "信息"),
            PLAYER_SIDE_PANE_TABS.map { it.label },
        )
        assertEquals(0, sidePaneTabIndex(PlayerSidePaneTab.LYRICS))
        assertEquals(1, sidePaneTabIndex(PlayerSidePaneTab.CHAPTERS))
        assertEquals(2, sidePaneTabIndex(PlayerSidePaneTab.INFO))
        assertEquals(PlayerSidePaneTab.LYRICS, sidePaneTabAt(0))
        assertEquals(PlayerSidePaneTab.CHAPTERS, sidePaneTabAt(1))
        assertEquals(PlayerSidePaneTab.INFO, sidePaneTabAt(2))
        // 越界回退默认歌词，避免脏下标越界崩溃
        assertEquals(PlayerSidePaneTab.LYRICS, sidePaneTabAt(-1))
        assertEquals(PlayerSidePaneTab.LYRICS, sidePaneTabAt(3))
    }
}
