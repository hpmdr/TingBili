package cn.debubu.tingbili.feature.history

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 历史页纯策略：卡片形态 / 网格限宽 / 分组头插入顺序 / 进度与角标文案。
 */
class HistoryPolicyTest {

    private fun entity(
        bvid: String,
        sourceId: String = bvid,
        sourceType: Int = HistoryEntity.SOURCE_BV,
        updatedAt: Long = 1_000L,
    ) = HistoryEntity(
        bvid = bvid,
        cid = 1L,
        positionMs = 0L,
        updatedAt = updatedAt,
        sourceType = sourceType,
        sourceId = sourceId,
    )

    @Test
    fun `card style follows column count and compact height`() {
        // 单列（S/M/2x 回退）始终横向卡片行；单列 H 也不切成网格卡
        assertEquals(HistoryCardStyle.Row, resolveHistoryCardStyle(columns = 1, compactHeight = false))
        assertEquals(HistoryCardStyle.Row, resolveHistoryCardStyle(columns = 1, compactHeight = true))
        // 多列：常规高度纵向卡片，矮窗紧凑横向卡片
        assertEquals(HistoryCardStyle.Grid, resolveHistoryCardStyle(columns = 2, compactHeight = false))
        assertEquals(HistoryCardStyle.Grid, resolveHistoryCardStyle(columns = 3, compactHeight = false))
        assertEquals(HistoryCardStyle.CompactGrid, resolveHistoryCardStyle(columns = 2, compactHeight = true))
        assertEquals(HistoryCardStyle.CompactGrid, resolveHistoryCardStyle(columns = 3, compactHeight = true))
    }

    @Test
    fun `single column caps at reading width and grid caps at 1200`() {
        assertEquals(TingBiliDimens.readingMaxWidth, historyGridMaxWidth(1))
        assertEquals(1200.dp, historyGridMaxWidth(2))
        assertEquals(1200.dp, historyGridMaxWidth(3))
    }

    @Test
    fun `buildHistoryListItems inserts full width headers only on group change and keeps order`() {
        val today = 3
        val yesterday = 2
        val earlier = 1
        val labels = mapOf(today to "今天", yesterday to "昨天", earlier to "更早")
        val list = listOf(
            entity("BV1", updatedAt = 10),
            entity("BV2", updatedAt = 9),
            entity("BV3", sourceType = HistoryEntity.SOURCE_FOLDER, sourceId = "7", updatedAt = 8),
            entity("BV4", updatedAt = 7),
            entity("BV5", updatedAt = 6),
        )
        val items = buildHistoryListItems(list) { updatedAt ->
            when {
                updatedAt >= 9 -> labels[today]!!
                updatedAt >= 7 -> labels[yesterday]!!
                else -> labels[earlier]!!
            }
        }
        val headers = items.filterIsInstance<HistoryListItem.Header>().map { it.label }
        assertEquals(listOf("今天", "昨天", "更早"), headers)
        val records = items.filterIsInstance<HistoryListItem.Record>().map { it.entity.bvid }
        assertEquals(listOf("BV1", "BV2", "BV3", "BV4", "BV5"), records)
        // 顺序：头 今天, BV1, BV2, 头 昨天, BV3, BV4, 头 更早, BV5
        assertEquals(
            listOf("H:今天", "R:BV1", "R:BV2", "H:昨天", "R:BV3", "R:BV4", "H:更早", "R:BV5"),
            items.map {
                when (it) {
                    is HistoryListItem.Header -> "H:${it.label}"
                    is HistoryListItem.Record -> "R:${it.entity.bvid}"
                }
            },
        )
        // key 稳定且互不冲突（分组头与记录同屏出现在一个 key 命名空间）
        val keys = items.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(keys.contains("group_今天"))
        assertTrue(keys.contains("1:7"))
        assertTrue(buildHistoryListItems(emptyList()) { "今天" }.isEmpty())
    }

    @Test
    fun `group label maps local dates to today yesterday earlier`() {
        val zone = ZoneId.systemDefault()
        val todayNoon = LocalDate.now().atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val yesterdayNoon = LocalDate.now().minusDays(1).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val earlierNoon = LocalDate.now().minusDays(3).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals("今天", historyGroupLabel(todayNoon))
        assertEquals("昨天", historyGroupLabel(yesterdayNoon))
        assertEquals("更早", historyGroupLabel(earlierNoon))
    }

    @Test
    fun `progress helpers handle unknown and out of range durations`() {
        assertNull(historyProgressFraction(1_000L, null))
        assertNull(historyProgressFraction(1_000L, 0L))
        assertEquals(0f, historyProgressFraction(-500L, 100_000L)!!, 0f)
        assertEquals(0.5f, historyProgressFraction(50_000L, 100_000L)!!, 0.0001f)
        // 位置超过总时长时钳制到 1
        assertEquals(1f, historyProgressFraction(200_000L, 100_000L)!!, 0f)

        assertNull(historyProgressPercent(1_000L, null))
        assertEquals(0, historyProgressPercent(0L, 100_000L))
        assertEquals(45, historyProgressPercent(45_000L, 100_000L))
        assertEquals(100, historyProgressPercent(150_000L, 100_000L))

        // 与旧日期行文案一致：位置（百分比%）；未知时长只展示当前位置
        assertEquals("0:45（45%）", historyProgressLabel(45_000L, 100_000L))
        assertEquals("0:00（0%）", historyProgressLabel(0L, 100_000L))
        assertEquals("0:45", historyProgressLabel(45_000L, null))
        assertEquals("0:00", historyProgressLabel(0L, null))
    }

    @Test
    fun `duration label is null when unknown otherwise formatted`() {
        assertNull(historyDurationLabel(null))
        assertNull(historyDurationLabel(0L))
        assertEquals("0:41", historyDurationLabel(41_000L))
        assertEquals("1:02:03", historyDurationLabel(3_723_000L))
        assertNotNull(historyDurationLabel(1L))
    }
}
