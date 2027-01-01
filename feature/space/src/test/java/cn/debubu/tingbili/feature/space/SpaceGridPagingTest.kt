package cn.debubu.tingbili.feature.space

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.compose.collectAsLazyPagingItems
import cn.debubu.tingbili.data.bilibili.SpaceApi
import cn.debubu.tingbili.data.bilibili.SpaceRepository
import cn.debubu.tingbili.data.bilibili.dto.RelationStatDto
import cn.debubu.tingbili.data.bilibili.dto.SpaceInfoDto
import cn.debubu.tingbili.data.bilibili.dto.SpaceVideoItem
import cn.debubu.tingbili.data.bilibili.dto.SpaceVideosData
import cn.debubu.tingbili.data.bilibili.dto.SpaceVideosDto
import cn.debubu.tingbili.data.bilibili.dto.SpaceVideosList
import cn.debubu.tingbili.data.bilibili.dto.SpaceVideosPage
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * L-22 回归：平板 L 双列网格滚动必须通过 `paging[index]` 上报访问，才能触发 Paging 追加下一页；
 * 旧实现 `peek` 取内容只渲染不访问，首屏 30 条后停滚判底。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp")
class SpaceGridPagingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class FakePagingApi : SpaceApi {
        val requestedPages = CopyOnWriteArrayList<Int>()

        override suspend fun info(mid: Long, platform: String, webLocation: String): SpaceInfoDto =
            SpaceInfoDto()

        override suspend fun stat(vmid: Long): RelationStatDto = RelationStatDto()

        override suspend fun videos(
            mid: Long,
            pn: Int,
            ps: Int,
            order: String,
            keyword: String,
            platform: String,
            webLocation: String,
            orderAvoided: Boolean,
        ): SpaceVideosDto {
            requestedPages += pn
            val start = (pn - 1) * PAGE_SIZE
            val items = (0 until PAGE_SIZE).map { offset ->
                val index = start + offset
                SpaceVideoItem(
                    bvid = "BV$index",
                    title = "视频 $index",
                    length = "01:00",
                    created = 1_700_000_000L,
                    play = 100L,
                )
            }
            return SpaceVideosDto(
                code = 0,
                data = SpaceVideosData(
                    list = SpaceVideosList(vlist = items),
                    page = SpaceVideosPage(count = 90, pn = pn, ps = PAGE_SIZE),
                ),
            )
        }
    }

    @Test
    fun `scrolling grid near end triggers next page load through paging access`() {
        val api = FakePagingApi()
        val repo = SpaceRepository(api)
        composeTestRule.setContent {
            MaterialTheme {
                val pager = remember {
                    Pager(
                        config = PagingConfig(
                            pageSize = PAGE_SIZE,
                            prefetchDistance = 6,
                            initialLoadSize = PAGE_SIZE,
                            enablePlaceholders = false,
                        )
                    ) {
                        SpacePagingSource(repo = repo, mid = 1L, order = "pubdate")
                    }
                }
                val paging = pager.flow.collectAsLazyPagingItems()
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize().testTag("grid"),
                ) {
                    spaceGridPagingItems(
                        paging = paging,
                        searchKeyword = "",
                        onVideoClick = {},
                    )
                }
            }
        }
        // 首屏只加载第 1 页
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithText("视频 0").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue("应已请求第 1 页", api.requestedPages.contains(1))
        assertFalse("滚动到列表末尾前不应提前请求第 2 页", api.requestedPages.contains(2))

        // 滚到接近首屏 30 条的末尾：网格项访问 paging[index] 才会上报 prefetch/append
        composeTestRule.onNodeWithTag("grid").performScrollToIndex(25)
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            api.requestedPages.contains(2)
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
