package cn.debubu.tingbili.feature.player

import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.data.bilibili.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayerHeaderTest {

    private fun track(
        title: String,
        videoTitle: String? = null,
        pageIndex: Int? = null,
        pageCount: Int = 42
    ) = Track(
        bvid = "BV1",
        cid = 1L,
        title = title,
        author = "散人听书",
        cover = "",
        durationMs = 1000L,
        subtitleUrl = null,
        pageCount = pageCount,
        videoTitle = videoTitle,
        pageIndex = pageIndex
    )

    @Test
    fun `header prefers video title over part title`() {
        val t = track(title = "M　1-30", videoTitle = "民调局异闻录")
        assertEquals("民调局异闻录", playerHeaderTitle(t))
    }

    @Test
    fun `header falls back to part title when video title missing or blank`() {
        assertEquals("M　1-30", playerHeaderTitle(track(title = "M　1-30")))
        assertEquals("M　1-30", playerHeaderTitle(track(title = "M　1-30", videoTitle = "   ")))
    }

    @Test
    fun `chapter prefixes current episode with P number`() {
        assertEquals(
            "P1 · M　1-30",
            playerChapterLabel(track(title = "M　1-30", videoTitle = "民调局异闻录", pageIndex = 1)),
        )
    }

    @Test
    fun `chapter prefixes even when total count is default`() {
        // 整单播放时队列 track 的 pageCount 常是默认值，只认序号
        assertEquals(
            "P3 · M　1-30",
            playerChapterLabel(track(title = "M　1-30", pageIndex = 3, pageCount = 1)),
        )
    }

    @Test
    fun `chapter hides P1 for single part video`() {
        // 单 P：BV 标题与分 P 同名，不显示 P1（与迷你播放器/收藏列表一致）
        assertEquals("M　1-30", playerChapterLabel(track(title = "M　1-30", pageIndex = 1)))
        assertEquals(
            "M　1-30",
            playerChapterLabel(track(title = "M　1-30", videoTitle = "M　1-30", pageIndex = 1)),
        )
    }

    @Test
    fun `chapter uses queue number when index provided`() {
        // 混播时 Px 各说各话，队列序号才是统一口径
        assertEquals(
            "03 · M　1-30",
            playerChapterLabel(track(title = "M　1-30", videoTitle = "民调局异闻录", pageIndex = 17), 2),
        )
        assertEquals("01 · M　1-30", playerChapterLabel(track(title = "M　1-30"), 0))
    }

    @Test
    fun `chapter hides queue number when show number off`() {
        // 播放设置「显示序号」关闭：只剩 P 名
        assertEquals(
            "M　1-30",
            playerChapterLabel(track(title = "M　1-30", videoTitle = "民调局异闻录", pageIndex = 17), 2, false),
        )
        assertEquals("M　1-30", playerChapterLabel(track(title = "M　1-30"), 0, false))
        // 关了序号但序号未知时，仍走分 P 标题（P17 前缀保留）
        assertEquals(
            "P17 · M　1-30",
            playerChapterLabel(track(title = "M　1-30", videoTitle = "民调局异闻录", pageIndex = 17), -1, false),
        )
    }

    @Test
    fun `chapter has no prefix for unknown index`() {
        assertEquals("M　1-30", playerChapterLabel(track(title = "M　1-30")))
        assertEquals("未播放", playerChapterLabel(null))
        assertEquals("未播放", playerChapterLabel(track(title = "")))
    }

    @Test
    fun `header shows placeholder without track`() {
        assertEquals("未播放", playerHeaderTitle(null))
        assertEquals("未播放", playerHeaderTitle(track(title = "")))
    }

    @Test
    fun `header shows folder name for folder queue`() {
        // 播放列表只有 BV 与收藏夹两种：夹队列顶栏是夹名，不是当前集所属 BV 的名字
        val t = track(title = "436. 够爱", videoTitle = "8090神仙打架歌曲合集 | 第三季")
        assertEquals("测试收藏夹", playerHeaderTitle(t, sourceTitle = "测试收藏夹", sourceFolderId = 7L))
        // 夹名缺失时退回 BV 名，不留空标题
        assertEquals("8090神仙打架歌曲合集 | 第三季", playerHeaderTitle(t, sourceTitle = "  ", sourceFolderId = 7L))
        assertEquals("8090神仙打架歌曲合集 | 第三季", playerHeaderTitle(t, sourceTitle = null, sourceFolderId = 7L))
    }

    @Test
    fun `header ignores source title for BV queue`() {
        // 历史续播 BV 的来源名是「播放历史」（只是来源说明），顶栏仍是 BV 名
        val t = track(title = "037. 雨爱", videoTitle = "台湾偶像剧OST")
        assertEquals("台湾偶像剧OST", playerHeaderTitle(t, sourceTitle = "播放历史", sourceFolderId = null))
    }

    @Test
    fun `title row prepends before first lyric and ends at its start`() {
        val lyrics = listOf(
            LyricLine(timeMs = 5000L, text = "第一句"),
            LyricLine(timeMs = 8000L, text = "第二句"),
        )
        val display = prependTitleRow("03 · 歌名", lyrics)
        assertEquals(3, display.size)
        assertEquals("《03 · 歌名》", display[0].text)
        assertEquals(0L, display[0].timeMs)
        assertEquals(5000L, display[0].endMs)
        // 原列表不动、不被改写
        assertEquals(lyrics, display.drop(1))
    }

    @Test
    fun `title row does not double wrap existing book title marks`() {
        val display = prependTitleRow("《歌名》", emptyList())
        assertEquals("《歌名》", display.single().text)
    }

    @Test
    fun `title row without lyrics stays highlighted`() {
        val display = prependTitleRow("03 · 歌名", emptyList())
        assertEquals(1, display.size)
        assertEquals(0L, display[0].timeMs)
        assertEquals(0L, display[0].endMs)
    }

    @Test
    fun `title row index zero maps to null others shift by one`() {
        assertNull(realLyricIndex(0))
        assertNull(realLyricIndex(-1))
        assertEquals(0, realLyricIndex(1))
        assertEquals(4, realLyricIndex(5))
    }

}
