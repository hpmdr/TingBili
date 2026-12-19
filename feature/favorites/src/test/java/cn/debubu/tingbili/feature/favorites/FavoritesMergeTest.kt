package cn.debubu.tingbili.feature.favorites

import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesMergeTest {

    private fun folder(id: Long, createdAt: Long, sortOrder: Int, isDefault: Boolean = false) =
        FavoriteFolderSummary(
            folder = FavoriteFolderEntity(
                id = id,
                name = "夹$id",
                isDefault = isDefault,
                createdAt = createdAt,
                sortOrder = sortOrder,
            ),
            trackCount = 0,
            totalDurationMs = 0,
            firstCover = null,
            lastPlayedPageIndex = null,
            lastPlayedPositionMs = null,
        )

    private fun bv(bvid: String, addedAt: Long, sortOrder: Int) = BvFavoriteEntity(
        bvid = bvid,
        title = bvid,
        addedAt = addedAt,
        sortOrder = sortOrder,
    )

    @Test
    fun `merge by unified sortOrder and excludes default folder`() {
        val merged = mergeUnified(
            folders = listOf(
                folder(1, createdAt = 100, sortOrder = 0, isDefault = true),
                folder(2, createdAt = 1000, sortOrder = 3),
                folder(3, createdAt = 3000, sortOrder = 1),
            ),
            bvFavorites = listOf(
                bv("BV1", addedAt = 2000, sortOrder = 2),
                bv("BV2", addedAt = 4000, sortOrder = 0),
            ),
        )

        assertEquals(
            listOf("bv_BV2", "folder_3", "bv_BV1", "folder_2"),
            merged.map { it.key },
        )
    }

    @Test
    fun `equal sortOrder ties break by time descending`() {
        val merged = mergeUnified(
            folders = listOf(folder(2, createdAt = 1000, sortOrder = 0)),
            bvFavorites = listOf(
                bv("BV1", addedAt = 2000, sortOrder = 0),
                bv("BV2", addedAt = 500, sortOrder = 0),
            ),
        )

        assertEquals(listOf("bv_BV1", "folder_2", "bv_BV2"), merged.map { it.key })
    }
}
