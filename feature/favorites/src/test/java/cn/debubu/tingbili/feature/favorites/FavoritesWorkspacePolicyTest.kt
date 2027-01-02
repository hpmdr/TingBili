package cn.debubu.tingbili.feature.favorites

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.core.ui.component.resolveAdaptiveGridColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 收藏域策略纯函数回归（网格样式/列宽/计数副标题/来源定位/拖拽/横幅）：
 * B 站收藏页内 List-Detail 的 split/左宽/跨断点自动进详情策略已于 L-25/D-01
 * 删除（现行壳层下恒不可达），其 panePolicy 本身由 core/ui 与设置工作区测试覆盖。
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

    private fun summary(id: Long, isDefault: Boolean = false) = FavoriteFolderSummary(
        folder = FavoriteFolderEntity(id = id, name = "夹$id", isDefault = isDefault),
        trackCount = 0,
        totalDurationMs = 0,
        firstCover = null,
        lastPlayedPageIndex = null,
        lastPlayedPositionMs = null,
    )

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
    fun `folder banner stays S 240 M 200 and tightens in compact height 2x`() {
        assertEquals(240.dp, resolveFavoriteFolderBannerHeight(window(412, 904)))
        assertEquals(200.dp, resolveFavoriteFolderBannerHeight(window(720, 1280, 2.0f)))
        // H 904×407 / 824×367 在 fontScale≥1.5 回退单列：横幅收紧且不占半屏
        val h15 = window(904, 407, 1.5f)
        val h2x = window(904, 407, 2.0f)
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
