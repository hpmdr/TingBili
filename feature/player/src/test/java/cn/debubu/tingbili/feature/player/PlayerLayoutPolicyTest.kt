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
    fun `side pane tabs keep fixed order with lyrics as default`() {
        // 顶部 Tab 行已删、展示 label 无用；仍锁定页面清单/顺序与默认页，防误删/换序
        assertEquals(
            listOf(
                PlayerSidePaneTab.LYRICS,
                PlayerSidePaneTab.CHAPTERS,
                PlayerSidePaneTab.INFO,
                PlayerSidePaneTab.TIMER,
                PlayerSidePaneTab.SPEED,
                PlayerSidePaneTab.QUALITY,
            ),
            PlayerSidePaneTab.entries,
        )
        assertEquals(PlayerSidePaneTab.LYRICS, PlayerSidePaneTab.entries.first())
    }

    @Test
    fun `back action priority closes side subpage then collapses supporting pane then exits`() {
        // 右栏非歌词子页（L/H 侧栏布局）→ 先回歌词，不退页/不收栏
        assertEquals(
            PlayerBackAction.CloseSidePage,
            resolvePlayerBackAction(PlayerLayoutMode.SUPPORTING_PANE, PlayerSidePaneTab.TIMER, false),
        )
        assertEquals(
            PlayerBackAction.CloseSidePage,
            resolvePlayerBackAction(PlayerLayoutMode.COMPACT_LANDSCAPE, PlayerSidePaneTab.CHAPTERS, false),
        )
        // 宽窗 Supporting 歌词页未收起 → 收右栏，不退页
        assertEquals(
            PlayerBackAction.CollapseSidePane,
            resolvePlayerBackAction(PlayerLayoutMode.SUPPORTING_PANE, PlayerSidePaneTab.LYRICS, false),
        )
        // 已收起 → 退页（含收起时 tab 仍停在收起前子页：不可见子页不应再空耗一次返回）
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.SUPPORTING_PANE, PlayerSidePaneTab.LYRICS, true),
        )
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.SUPPORTING_PANE, PlayerSidePaneTab.TIMER, true),
        )
        // 未收起 + 子页 → 仍先回歌词；手机横屏 H 子页同理（无收起态不受影响）
        assertEquals(
            PlayerBackAction.CloseSidePage,
            resolvePlayerBackAction(PlayerLayoutMode.SUPPORTING_PANE, PlayerSidePaneTab.TIMER, false),
        )
        assertEquals(
            PlayerBackAction.CloseSidePage,
            resolvePlayerBackAction(PlayerLayoutMode.COMPACT_LANDSCAPE, PlayerSidePaneTab.TIMER, false),
        )
        // 手机横屏 H 无收起态：歌词页/已收起/子页处理完均一步退页
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.COMPACT_LANDSCAPE, PlayerSidePaneTab.LYRICS, false),
        )
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.COMPACT_LANDSCAPE, PlayerSidePaneTab.LYRICS, true),
        )
        // 单列 / 紧凑窄窗不启用侧栏返回拦截（残留 tab 也不拦），直接退页
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.SINGLE_PANE, PlayerSidePaneTab.TIMER, false),
        )
        assertEquals(
            PlayerBackAction.Exit,
            resolvePlayerBackAction(PlayerLayoutMode.COMPACT_NARROW, PlayerSidePaneTab.LYRICS, false),
        )
    }

    @Test
    fun `side pane reserves collapse header only on wide supporting pane`() {
        // L 宽窗（compact=false）：内容上方预留 48dp 行内放收起键，避免悬浮按钮盖住页头/误触；
        // H 横屏（compact=true）：无收起态，不占高度。
        assertEquals(48.dp, sidePaneCollapseHeaderHeight(compact = false))
        assertEquals(0.dp, sidePaneCollapseHeaderHeight(compact = true))
    }
}
