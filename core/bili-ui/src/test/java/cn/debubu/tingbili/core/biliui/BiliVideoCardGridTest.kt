package cn.debubu.tingbili.core.biliui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 共享视频卡片网格（B 站历史 / 稍后再看）：纯函数（meta 文案 / 稳定 key）+ 空态/点击/加载更多冒烟。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BiliVideoCardGridTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun video(
        bvid: String,
        title: String,
        upper: String = "UP",
        durationSec: Long = 125,
        playable: Boolean = true,
        tag: String = "",
    ) = BiliSpaceVideo(
        bvid = bvid,
        title = title,
        cover = "",
        durationSec = durationSec,
        upper = upper,
        playable = playable,
        tag = tag,
    )

    @Test
    fun `meta line combines upper duration and non playable tag`() {
        assertEquals("UP · 02:05", biliVideoMetaLine(video("BV1", "t")))
        assertEquals("02:05", biliVideoMetaLine(video("BV2", "t", upper = "")))
        assertEquals(
            "UP · 02:05 · 非视频",
            biliVideoMetaLine(video("BV3", "t", playable = false)),
        )
        assertEquals(
            "UP · 02:05 · 番剧",
            biliVideoMetaLine(video("BV4", "t", playable = false, tag = "番剧")),
        )
        // 时长未知走既有 --:-- 口径
        assertEquals("--:--", biliVideoMetaLine(video("BV5", "t", upper = "", durationSec = 0)))
    }

    @Test
    fun `item keys prefer bvid and disambiguate blank or duplicate entries`() {
        val list = listOf(
            video("BV1", "a"),
            video("BV2", "a"),
            video("", "same title"),
            video("", "same title"),
            video("BV1", "dup bvid"),
        )
        val keys = biliVideoItemKeys(list)
        assertEquals(listOf("BV1", "BV2", "title:${"same title".hashCode()}", "title:${"same title".hashCode()}#1", "BV1#1"), keys)
        assertEquals(keys.size, keys.toSet().size)
        // 相同输入重复计算结果稳定（稳定 key 不随组合漂移）
        assertEquals(keys, biliVideoItemKeys(list))
        assertTrue(biliVideoItemKeys(emptyList()).isEmpty())
    }

    @Test
    fun `empty list shows empty text`() {
        composeTestRule.setContent {
            BiliVideoCardGrid(
                list = emptyList(),
                hasMore = false,
                loadingMore = false,
                onLoadMore = {},
                onItemClick = {},
                emptyText = "暂无B站历史",
            )
        }
        composeTestRule.onNodeWithText("暂无B站历史").assertIsDisplayed()
    }

    @Test
    fun `item click and load more callbacks fire`() {
        var clicked: String? = null
        var loadedMore = 0
        val items = listOf(video("BV1", "第一个视频"), video("BV2", "第二个视频"))
        composeTestRule.setContent {
            BiliVideoCardGrid(
                list = items,
                hasMore = true,
                loadingMore = false,
                onLoadMore = { loadedMore++ },
                onItemClick = { clicked = it.bvid },
                emptyText = "暂无内容",
            )
        }
        composeTestRule.onNodeWithText("第一个视频").assertIsDisplayed().performClick()
        assertEquals("BV1", clicked)
        composeTestRule.onNodeWithText("第二个视频").performClick()
        assertEquals("BV2", clicked)
        composeTestRule.onNodeWithText("加载更多").performClick()
        assertEquals(1, loadedMore)
    }

    @Test
    fun `wide container renders multi column cards`() {
        val items = listOf(video("BV1", "宽屏视频一"), video("BV2", "宽屏视频二"))
        composeTestRule.setContent {
            Box(Modifier.requiredWidth(900.dp)) {
                BiliVideoCardGrid(
                    list = items,
                    hasMore = false,
                    loadingMore = false,
                    onLoadMore = {},
                    onItemClick = {},
                    emptyText = "暂无内容",
                    currentBvid = "BV2",
                    isPlaying = true,
                )
            }
        }
        composeTestRule.onNodeWithText("宽屏视频一").assertExists()
        composeTestRule.onNodeWithText("宽屏视频二").assertExists()
        // 当前播放行走 TingBiliPlayingChip，同一网格两项共享同一「播放中」角标
        composeTestRule.onNodeWithText("播放中").assertExists()
    }
}
