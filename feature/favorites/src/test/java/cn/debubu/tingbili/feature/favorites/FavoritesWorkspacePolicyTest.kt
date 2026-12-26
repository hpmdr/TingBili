package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.data.bilibili.dto.BiliFavFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏工作区（收藏 / 收藏夹详情 / B 站收藏）List-Detail 策略纯函数回归：
 * 覆盖 412×904、720×1280、1280×800 1.0/1.3/2.0、904×407 1.0/1.3/1.5、824×367 与选中回退逻辑。
 */
class FavoritesWorkspacePolicyTest {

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

    private fun rightRemaining(window: AppWindowLayout): Float =
        (window.widthDp - resolveFavoritesLeftWidth(window) - 1.dp).value

    private fun summary(id: Long, isDefault: Boolean = false) = FavoriteFolderSummary(
        folder = FavoriteFolderEntity(id = id, name = "夹$id", isDefault = isDefault),
        trackCount = 0,
        totalDurationMs = 0,
        firstCover = null,
        lastPlayedPageIndex = null,
        lastPlayedPositionMs = null,
    )

    private fun biliFolder(id: Long, isDefault: Boolean = false) = BiliFavFolder(
        id = id,
        title = "夹$id",
        cover = "",
        count = 0,
        isDefault = isDefault,
    )

    @Test
    fun `phone portrait and tablet portrait stay single column`() {
        val phone = window(412, 904)
        assertEquals(PanePolicy.Single, phone.panePolicy)
        assertFalse(resolveFavoritesWorkspaceSplit(phone))
        assertFalse(resolveBiliFavoritesWorkspaceSplit(phone))

        val tabletPortrait = window(720, 1280)
        assertEquals(PanePolicy.Single, tabletPortrait.panePolicy)
        assertFalse(resolveFavoritesWorkspaceSplit(tabletPortrait))
        assertFalse(resolveBiliFavoritesWorkspaceSplit(tabletPortrait))
    }

    @Test
    fun `large window splits up to 1_3x and falls back at 2x`() {
        for (fontScale in listOf(1.0f, 1.3f)) {
            val layout = window(1280, 800, fontScale)
            assertEquals(PanePolicy.Split, layout.panePolicy)
            assertTrue("1280x800 @$fontScale", resolveFavoritesWorkspaceSplit(layout))
            assertTrue(resolveBiliFavoritesWorkspaceSplit(layout))
            assertEquals(360.dp, resolveFavoritesLeftWidth(layout))
            assertTrue(rightRemaining(layout) >= 320f)
        }
        val x2 = window(1280, 800, 2.0f)
        assertEquals(PanePolicy.Split, x2.panePolicy)
        assertFalse(resolveFavoritesWorkspaceSplit(x2))
        assertFalse(resolveBiliFavoritesWorkspaceSplit(x2))
        // 1.5x 同样超过 1.3 门控
        assertFalse(resolveFavoritesWorkspaceSplit(window(1280, 800, 1.5f)))

        val largeNotXl = window(1000, 800, 1.0f)
        assertTrue(resolveFavoritesWorkspaceSplit(largeNotXl))
        assertEquals(340.dp, resolveFavoritesLeftWidth(largeNotXl))
        assertTrue(rightRemaining(largeNotXl) >= 320f)
    }

    @Test
    fun `compact height landscape follows pane policy and font gate`() {
        for (fontScale in listOf(1.0f, 1.3f)) {
            val landscape = window(904, 407, fontScale)
            assertEquals(PanePolicy.CompactSplit, landscape.panePolicy)
            assertTrue("904x407 @$fontScale", resolveFavoritesWorkspaceSplit(landscape))
            assertTrue("904x407 @$fontScale bili", resolveBiliFavoritesWorkspaceSplit(landscape))
            assertEquals(300.dp, resolveFavoritesLeftWidth(landscape))
            assertTrue(rightRemaining(landscape) >= 320f)

            val contentWidth = window(824, 367, fontScale)
            assertEquals(PanePolicy.CompactSplit, contentWidth.panePolicy)
            assertTrue("824x367 @$fontScale", resolveFavoritesWorkspaceSplit(contentWidth))
            assertEquals(300.dp, resolveFavoritesLeftWidth(contentWidth))
            assertTrue(rightRemaining(contentWidth) >= 320f)
        }
        val x15 = window(904, 407, 1.5f)
        assertEquals(PanePolicy.Single, x15.panePolicy)
        assertFalse(resolveFavoritesWorkspaceSplit(x15))
        assertFalse(resolveBiliFavoritesWorkspaceSplit(x15))

        val x2 = window(824, 367, 2.0f)
        assertEquals(PanePolicy.Single, x2.panePolicy)
        assertFalse(resolveFavoritesWorkspaceSplit(x2))
    }

    @Test
    fun `left width is 300 for H 340 for L and 360 for XL`() {
        assertEquals(300.dp, resolveFavoritesLeftWidth(window(904, 407)))
        assertEquals(300.dp, resolveFavoritesLeftWidth(window(824, 367)))
        assertEquals(340.dp, resolveFavoritesLeftWidth(window(1000, 800)))
        assertEquals(360.dp, resolveFavoritesLeftWidth(window(1280, 800)))
        assertEquals(360.dp, resolveFavoritesLeftWidth(window(1600, 1000)))
        // 非分栏窗口也返回确定值（不被消费）
        assertEquals(340.dp, resolveFavoritesLeftWidth(window(412, 904)))
        // B 站同口径
        assertEquals(300.dp, resolveBiliFavoritesLeftWidth(window(904, 407)))
        assertEquals(360.dp, resolveBiliFavoritesLeftWidth(window(1280, 800)))
    }

    @Test
    fun `favorites selection keeps valid id and falls back to default folder`() {
        val folders = listOf(summary(1, isDefault = true), summary(2), summary(3))
        assertEquals(2L, resolveFavoritesSelectedFolderId(2L, folders))
        // 未选 → 默认收藏夹
        assertEquals(1L, resolveFavoritesSelectedFolderId(null, folders))
        // 选中项被删除 → 回退默认收藏夹
        assertEquals(1L, resolveFavoritesSelectedFolderId(99L, folders))
        // 列表未加载（空）保持原值，不误清路由初始选择
        assertEquals(7L, resolveFavoritesSelectedFolderId(7L, emptyList()))
        // 无默认收藏夹也无选中 → null（UI 给提示）
        assertEquals(null, resolveFavoritesSelectedFolderId(null, listOf(summary(2))))
    }

    @Test
    fun `bili selection prefers default then first created`() {
        val folders = listOf(biliFolder(10), biliFolder(20, isDefault = true), biliFolder(30))
        assertEquals(30L, resolveBiliSelectedFolderId(30L, folders))
        assertEquals(20L, resolveBiliSelectedFolderId(null, folders))
        assertEquals(20L, resolveBiliSelectedFolderId(99L, folders))
        // 无默认收藏夹 → 第一项
        val noDefault = listOf(biliFolder(10), biliFolder(30))
        assertEquals(10L, resolveBiliSelectedFolderId(null, noDefault))
        assertEquals(7L, resolveBiliSelectedFolderId(7L, emptyList()))
        assertEquals(null, resolveBiliSelectedFolderId(null, emptyList()))
    }

    @Test
    fun `folder progress fraction is clamped and safe`() {
        assertEquals(0f, favoriteFolderProgressFraction(null, 1000L), 0f)
        assertEquals(0f, favoriteFolderProgressFraction(100L, 0L), 0f)
        assertEquals(0.25f, favoriteFolderProgressFraction(250L, 1000L), 0.0001f)
        assertEquals(1f, favoriteFolderProgressFraction(5000L, 1000L), 0f)
    }
}
