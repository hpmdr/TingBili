package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.core.ui.component.resolveAdaptiveGridColumns
import cn.debubu.tingbili.data.bilibili.dto.BiliFavFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        // L1 字号门控上提后 panePolicy 本身回退 Single；收藏域 resolve 结果仍为 false（功能等价）
        assertEquals(PanePolicy.Single, x2.panePolicy)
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
    fun `collapse auto open state machine triggers once after active resumed split seen`() {
        // 冷启动/首帧单列：pending=false 不触发
        var state = advanceCollapseAutoOpen(
            pending = false,
            split = false,
            active = true,
            resumed = true,
        )
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)

        // 在活跃+RESUMED 见过 L/H 双栏 → 记 pending
        state = advanceCollapseAutoOpen(state.pending, split = true, active = true, resumed = true)
        assertTrue(state.pending)
        assertFalse(state.shouldTrigger)

        // 折叠成单栏 → 触发一次并清 pending
        state = advanceCollapseAutoOpen(state.pending, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertTrue(state.shouldTrigger)

        // 后续重组/同帧再跑：不重复触发
        state = advanceCollapseAutoOpen(state.pending, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)

        // 再次 S→L 记 pending，之后 L→S 是新一次折叠
        state = advanceCollapseAutoOpen(false, split = true, active = true, resumed = true)
        assertTrue(state.pending)
        state = advanceCollapseAutoOpen(state.pending, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertTrue(state.shouldTrigger)
    }

    @Test
    fun `collapse auto open keeps pending across non-resumed transition frames`() {
        // 重建/回前台/分屏 resize 过渡态 RESUMED=false：保留 pending、不消费、不丢正常触发
        var state = advanceCollapseAutoOpen(
            pending = true,
            split = false,
            active = true,
            resumed = false,
        )
        assertTrue(state.pending)
        assertFalse(state.shouldTrigger)

        // 恢复 RESUMED 仍为单栏 → 正常触发一次
        state = advanceCollapseAutoOpen(state.pending, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertTrue(state.shouldTrigger)

        // 未 RESUMED 时不观察双栏、不设 pending（等 RESUMED 后同帧再判定）
        state = advanceCollapseAutoOpen(pending = false, split = true, active = true, resumed = false)
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)
        state = advanceCollapseAutoOpen(state.pending, split = true, active = true, resumed = true)
        assertTrue(state.pending)
    }

    @Test
    fun `collapse auto open clears pending on inactive page and does not trigger on return`() {
        // 离屏 Tab 预组合页旋转 L→S：active=false 直接清 pending，不触发
        var state = advanceCollapseAutoOpen(
            pending = true,
            split = false,
            active = false,
            resumed = true,
        )
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)

        // 离屏时即使仍双栏也不记 pending
        state = advanceCollapseAutoOpen(pending = true, split = true, active = false, resumed = true)
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)

        // 之后切回单栏 Tab：pending 已清，不补触发
        state = advanceCollapseAutoOpen(state.pending, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)

        // 被详情页覆盖期间 UI 层清 pending（模拟 clear 后返回单栏）→ 不补推
        state = advanceCollapseAutoOpen(pending = false, split = false, active = true, resumed = true)
        assertFalse(state.pending)
        assertFalse(state.shouldTrigger)
    }

    private fun entryFolder(id: Long, sortOrder: Int = 0) = UnifiedFavorite(
        key = "folder_$id",
        entryKey = FavoriteEntryKey.Folder(id),
        sortOrder = sortOrder,
        addedAt = 0L,
        folder = summary(id),
    )

    private fun entryBv(bvid: String, sortOrder: Int = 0) = UnifiedFavorite(
        key = "bv_$bvid",
        entryKey = FavoriteEntryKey.Bv(bvid),
        sortOrder = sortOrder,
        addedAt = 0L,
        bv = BvFavoriteEntity(bvid = bvid, title = "BV$bvid", sortOrder = sortOrder),
    )

    @Test
    fun `favorites catalog style follows columns and compact height`() {
        assertEquals(FavoritesCatalogStyle.Row, resolveFavoritesCatalogStyle(1, compactHeight = true))
        assertEquals(FavoritesCatalogStyle.Row, resolveFavoritesCatalogStyle(1, compactHeight = false))
        assertEquals(FavoritesCatalogStyle.CompactGrid, resolveFavoritesCatalogStyle(2, compactHeight = true))
        assertEquals(FavoritesCatalogStyle.CompactGrid, resolveFavoritesCatalogStyle(3, compactHeight = true))
        assertEquals(FavoritesCatalogStyle.Grid, resolveFavoritesCatalogStyle(2, compactHeight = false))
        assertEquals(FavoritesCatalogStyle.Grid, resolveFavoritesCatalogStyle(3, compactHeight = false))
    }

    @Test
    fun `favorites grid columns match history口径 key scenarios`() {
        assertEquals(1, resolveAdaptiveGridColumns(407.dp))
        assertEquals(1, resolveAdaptiveGridColumns(640.dp))
        assertEquals(2, resolveAdaptiveGridColumns(824.dp))
        assertEquals(3, resolveAdaptiveGridColumns(1200.dp))
        assertEquals(2, resolveAdaptiveGridColumns(824.dp, fontScale = 1.3f))
        assertEquals(1, resolveAdaptiveGridColumns(824.dp, fontScale = 2.0f))
        assertEquals(720.dp, favoritesGridMaxWidth(1))
        assertEquals(1200.dp, favoritesGridMaxWidth(2))
        assertEquals(1200.dp, favoritesGridMaxWidth(3))
    }

    @Test
    fun `favorites catalog meta is manual only and still keeps default folder present`() {
        // 只有默认夹时：自建数为 0，但默认夹仍在目录数据中（目录首卡「我的最爱」照常展示）
        val folders = listOf(summary(1, isDefault = true))
        val entries = listOf(entryBv("BV1"), entryBv("BV2"))
        assertEquals(0, manualFavoriteFolderCount(folders))
        assertEquals(1L, folders.firstOrNull { it.folder.isDefault }?.folder?.id)
        assertEquals(2, bvFavoriteCount(entries))
        assertEquals(
            "自建收藏夹 0 · 2 个 BV",
            favoritesCatalogMeta(manualFavoriteFolderCount(folders), bvFavoriteCount(entries)),
        )
    }

    @Test
    fun `favorites catalog meta counts manual folders and bv entries only`() {
        // 默认夹不计入自建数；条目中的收藏夹项不计入 BV 数
        val folders = listOf(summary(1, isDefault = true), summary(2), summary(3))
        val entries = listOf(entryFolder(2), entryBv("BV1"), entryFolder(3))
        assertEquals(2, manualFavoriteFolderCount(folders))
        assertEquals(1, bvFavoriteCount(entries))
        assertEquals(
            "自建收藏夹 2 · 1 个 BV",
            favoritesCatalogMeta(manualFavoriteFolderCount(folders), bvFavoriteCount(entries)),
        )
    }

    @Test
    fun `favorites catalog source index maps fixed cards and entries`() {
        val entries = listOf(entryFolder(2), entryBv("BV1"))
        assertEquals(0, favoriteCatalogSourceIndex(1L, null, 1L, entries))
        assertEquals(2, favoriteCatalogSourceIndex(2L, null, 1L, entries))
        assertEquals(3, favoriteCatalogSourceIndex(null, "BV1", 1L, entries))
        assertEquals(-1, favoriteCatalogSourceIndex(99L, null, 1L, entries))
        assertEquals(-1, favoriteCatalogSourceIndex(null, "BV404", 1L, entries))
        assertEquals(-1, favoriteCatalogSourceIndex(null, null, 1L, entries))
    }

    @Test
    fun `favorites grid drag keeps fixed first two cards and clamps fixed drop targets`() {
        val entries = listOf(entryFolder(2), entryBv("BV1"), entryFolder(3))
        // 固定卡永不被拖动
        assertNull(favoriteGridDragMove("my_favorite", entries[1].key, entries))
        assertNull(favoriteGridDragMove("bili_entry", entries[0].key, entries))
        // 落点钳制到第一个可排序位置（固定前两卡不交换）
        assertEquals(entries[1].entryKey to entries[0].entryKey, favoriteGridDragMove(entries[1].key, "my_favorite", entries))
        assertEquals(entries[2].entryKey to entries[0].entryKey, favoriteGridDragMove(entries[2].key, "bili_entry", entries))
        // 正常条目间移动与同项/未知 key
        assertEquals(entries[0].entryKey to entries[1].entryKey, favoriteGridDragMove(entries[0].key, entries[1].key, entries))
        assertNull(favoriteGridDragMove(entries[0].key, entries[0].key, entries))
        assertNull(favoriteGridDragMove("unknown", entries[0].key, entries))
    }

    @Test
    fun `bili auto open target requires single login loaded valid folder`() {
        val folders = listOf(biliFolder(10), biliFolder(20, isDefault = true))
        assertEquals(
            20L,
            biliAutoOpenTarget(
                split = false,
                loggedIn = true,
                loading = false,
                selectedId = 20L,
                folders = folders,
            ),
        )
        // 双栏/未登录/加载中/无选中/选中不存在/目录为空均不触发
        assertNull(biliAutoOpenTarget(true, true, false, 20L, folders))
        assertNull(biliAutoOpenTarget(false, false, false, 20L, folders))
        assertNull(biliAutoOpenTarget(false, true, true, 20L, folders))
        assertNull(biliAutoOpenTarget(false, true, false, null, folders))
        assertNull(biliAutoOpenTarget(false, true, false, 99L, folders))
        assertNull(biliAutoOpenTarget(false, true, false, 20L, emptyList()))
    }

    @Test
    fun `folder banner stays S 240 M 200 and tightens in compact height 2x`() {
        assertEquals(240.dp, resolveFavoriteFolderBannerHeight(window(412, 904)))
        assertEquals(200.dp, resolveFavoriteFolderBannerHeight(window(720, 1280, 2.0f)))
        // H 904×407 / 824×367 在 fontScale≥1.5 回退单列：横幅收紧且不占半屏
        val h15 = window(904, 407, 1.5f)
        assertFalse(resolveFavoritesWorkspaceSplit(h15))
        val h2x = window(904, 407, 2.0f)
        assertFalse(resolveFavoritesWorkspaceSplit(h2x))
        assertEquals(120.dp, resolveFavoriteFolderBannerHeight(h15))
        assertEquals(120.dp, resolveFavoriteFolderBannerHeight(h2x))
        assertTrue(resolveFavoriteFolderBannerHeight(h2x) < 407.dp / 2)
        assertEquals(120.dp, resolveFavoriteFolderBannerHeight(window(824, 367, 2.0f)))
        // 容器高更矮时按 35% 进一步收紧
        assertEquals(105f, resolveFavoriteFolderBannerHeight(h2x, containerHeight = 300.dp).value, 0.05f)
        assertEquals(84f, resolveFavoriteFolderBannerHeight(h2x, containerHeight = 240.dp).value, 0.05f)
    }

    @Test
    fun `folder progress fraction is clamped and safe`() {
        assertEquals(0f, favoriteFolderProgressFraction(null, 1000L), 0f)
        assertEquals(0f, favoriteFolderProgressFraction(100L, 0L), 0f)
        assertEquals(0.25f, favoriteFolderProgressFraction(250L, 1000L), 0.0001f)
        assertEquals(1f, favoriteFolderProgressFraction(5000L, 1000L), 0f)
    }
}
