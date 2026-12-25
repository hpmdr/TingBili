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
}
