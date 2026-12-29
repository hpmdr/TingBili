package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置工作区双栏策略 / 左栏宽纯函数回归：
 * 覆盖典型窗口 S/M/L/H/XL 与 fontScale 1.0/1.3/1.5/2.0，口径与 core:ui `resolvePanePolicy` 一致。
 */
class SettingsWorkspacePolicyTest {

    private fun window(width: Int, height: Int, fontScale: Float = 1f): AppWindowLayout {
        val widthClass = when {
            width >= 840 -> WindowWidthClass.Expanded
            width >= 600 -> WindowWidthClass.Medium
            else -> WindowWidthClass.Compact
        }
        return AppWindowLayout(
            widthDp = width.dp,
            heightDp = height.dp,
            fontScale = fontScale,
            widthClass = widthClass,
            heightCompact = height < 480,
            panePolicy = resolvePanePolicy(
                widthDp = width.dp,
                heightDp = height.dp,
                fontScale = fontScale,
            ),
        )
    }

    @Test
    fun `compact and medium phone windows stay single column`() {
        val phone = window(412, 904)
        assertEquals(PanePolicy.Single, phone.panePolicy)
        assertFalse(resolveSettingsWorkspaceSplit(phone))

        val mediumTablet = window(720, 1280)
        assertEquals(PanePolicy.Single, mediumTablet.panePolicy)
        assertFalse(resolveSettingsWorkspaceSplit(mediumTablet))
    }

    @Test
    fun `large window splits up to 1_3x font and falls back at 2x`() {
        for (fontScale in listOf(1.0f, 1.3f)) {
            val layout = window(1280, 800, fontScale)
            assertEquals(PanePolicy.Split, layout.panePolicy)
            assertTrue("1280x800 @$fontScale", resolveSettingsWorkspaceSplit(layout))
        }
        val largeFont = window(1280, 800, 2.0f)
        // §4.3 字号门控上提 L1：>1.3 时 panePolicy 本身即 Single（resolveSettingsWorkspaceSplit 仍为 false）
        assertEquals(PanePolicy.Single, largeFont.panePolicy)
        assertFalse(largeFont.allowsTextSplit)
        assertFalse(resolveSettingsWorkspaceSplit(largeFont))
        // 1.5x 也已超 1.3 门控
        assertFalse(resolveSettingsWorkspaceSplit(window(1280, 800, 1.5f)))
    }

    @Test
    fun `compact height landscape splits at 1x and 1_3x and falls back at 1_5x`() {
        for (fontScale in listOf(1.0f, 1.3f)) {
            val landscape = window(904, 407, fontScale)
            assertEquals(PanePolicy.CompactSplit, landscape.panePolicy)
            assertTrue("904x407 @$fontScale", resolveSettingsWorkspaceSplit(landscape))

            val contentWidth = window(824, 367, fontScale)
            assertEquals(PanePolicy.CompactSplit, contentWidth.panePolicy)
            assertTrue("824x367 @$fontScale", resolveSettingsWorkspaceSplit(contentWidth))
        }
        val largeFont = window(904, 407, 1.5f)
        assertEquals(PanePolicy.Single, largeFont.panePolicy)
        assertFalse(resolveSettingsWorkspaceSplit(largeFont))
        assertFalse(resolveSettingsWorkspaceSplit(window(824, 367, 2.0f)))
    }

    @Test
    fun `left width is 320 for L 232 for H and 360 for XL`() {
        assertEquals(232.dp, resolveSettingsLeftWidth(window(904, 407)))
        assertEquals(232.dp, resolveSettingsLeftWidth(window(824, 367)))
        assertEquals(232.dp, resolveSettingsLeftWidth(window(1000, 407, 1.0f)))
        assertEquals(320.dp, resolveSettingsLeftWidth(window(1000, 800)))
        assertEquals(360.dp, resolveSettingsLeftWidth(window(1280, 800)))
        assertEquals(360.dp, resolveSettingsLeftWidth(window(1600, 1000)))
        // 非分栏窗口也返回确定值（不被消费）
        assertEquals(320.dp, resolveSettingsLeftWidth(window(412, 904)))
    }

    @Test
    fun `overview cache usage fraction is clamped and safe`() {
        val mb = 1024L * 1024L
        assertEquals(0f, cacheUsageFraction(0L, 1024), 0f)
        assertEquals(0f, cacheUsageFraction(mb, 0), 0f)
        assertEquals(0.5f, cacheUsageFraction(512L * mb, 1024), 0.001f)
        assertEquals(1f, cacheUsageFraction(4096L * mb, 1024), 0f)
    }

    @Test
    fun `mine panel quick grid two-by-two threshold matches 64dp cells`() {
        // 左面板四宫格：格宽 <64dp（容器 <256dp，如 232dp 左宽扣内边距）退 2×2；常量即 4×64dp。
        assertEquals(256.dp, MINE_PANEL_GRID_TWO_BY_TWO_MAX_WIDTH)
        assertEquals(64.dp, MINE_PANEL_GRID_TWO_BY_TWO_MAX_WIDTH / 4)
    }

    @Test
    fun `five sections keep unique titles and non-danger accents`() {
        val sections = SettingsSection.values().toList()
        assertEquals(
            listOf("外观设置", "播放设置", "存储与缓存", "其他设置", "关于"),
            sections.map { it.title },
        )
        assertEquals(sections.size, sections.map { it.title }.toSet().size)
        assertTrue(sections.none { it.accent == cn.debubu.tingbili.core.ui.component.SettingAccent.DANGER })
    }
}
