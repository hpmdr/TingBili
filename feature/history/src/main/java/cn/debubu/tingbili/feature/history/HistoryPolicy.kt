package cn.debubu.tingbili.feature.history

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 多列卡片网格整体居中最大宽度（XL 不无限拉长，ADAPTIVE_REFLOW_PLAN §3 页 4）。 */
internal val HISTORY_GRID_MAX_WIDTH = 1200.dp

/**
 * 历史卡片形态（纯策略，对齐 ADAPTIVE_REFLOW_PLAN §3 页 4 / §10.4）：
 * - [Row]：单列（S / M / 2x 回退）——横向卡片行（封面左、信息右）；
 * - [CompactGrid]：H 矮窗多列——横向紧凑卡片（封面 104×58 + 标题 2 行 + 一行 meta）；
 * - [Grid]：L/XL 多列——纵向自适应卡片（16:9 封面 + 标题 + meta + 日期/进度/操作）。
 */
internal enum class HistoryCardStyle { Row, CompactGrid, Grid }

/** 列数 ≤1（含 2x 回退）走横向卡片行；多列时按容器是否矮窗选紧凑/完整卡片。 */
internal fun resolveHistoryCardStyle(columns: Int, compactHeight: Boolean): HistoryCardStyle =
    when {
        columns <= 1 -> HistoryCardStyle.Row
        compactHeight -> HistoryCardStyle.CompactGrid
        else -> HistoryCardStyle.Grid
    }

/** 单列居中限宽 720dp（M/2x）；多列居中封顶 1200dp。 */
internal fun historyGridMaxWidth(columns: Int): Dp =
    if (columns <= 1) TingBiliDimens.readingMaxWidth else HISTORY_GRID_MAX_WIDTH

/** 历史记录稳定键：主键 `sourceType:sourceId`（列表 key / 待删确认目标共用）。 */
internal fun historyRecordKey(entity: HistoryEntity): String =
    "${entity.sourceType}:${entity.sourceId}"

/** 历史列表条目：日期分组头（全宽）+ 记录（一格）。 */
internal sealed interface HistoryListItem {
    val key: String

    data class Header(val label: String, override val key: String) : HistoryListItem
    data class Record(val entity: HistoryEntity, override val key: String) : HistoryListItem
}

/**
 * 扁平历史列表 → 分组头 + 记录（顺序保持；分组标签变化时插入全宽头）。
 * key 稳定且分组头与记录互不冲突（分组头 `group_…`，记录沿用 `sourceType:sourceId`）。
 */
internal fun buildHistoryListItems(
    list: List<HistoryEntity>,
    groupLabel: (Long) -> String,
): List<HistoryListItem> {
    val out = ArrayList<HistoryListItem>(list.size + 3)
    var currentGroup: String? = null
    list.forEach { entity ->
        val group = groupLabel(entity.updatedAt)
        if (group != currentGroup) {
            out += HistoryListItem.Header(label = group, key = "group_$group")
            currentGroup = group
        }
        out += HistoryListItem.Record(
            entity = entity,
            key = historyRecordKey(entity),
        )
    }
    return out
}

/** 历史分组头：今天 / 昨天 / 更早（按本地日期，列表已按更新时间倒序）。 */
internal fun historyGroupLabel(epochMs: Long): String {
    val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (date) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> "更早"
    }
}

/** 进度比例（0..1）；时长未知/非正返回 null（不画细条）。 */
internal fun historyProgressFraction(positionMs: Long, durationMs: Long?): Float? {
    val duration = durationMs?.takeIf { it > 0L } ?: return null
    val position = positionMs.coerceAtLeast(0L)
    return (position.toDouble() / duration.toDouble()).toFloat().coerceIn(0f, 1f)
}

/** 进度百分比整数（0..100）；时长未知返回 null。 */
internal fun historyProgressPercent(positionMs: Long, durationMs: Long?): Int? {
    val duration = durationMs?.takeIf { it > 0L } ?: return null
    val position = positionMs.coerceAtLeast(0L)
    return ((position.toDouble() / duration.toDouble()) * 100).toInt().coerceIn(0, 100)
}

/** 日期行进度文案：`12:34（45%）`；时长未知只给当前位置。 */
internal fun historyProgressLabel(positionMs: Long, durationMs: Long?): String {
    val label = formatDurationMs(positionMs.coerceAtLeast(0L))
    val percent = historyProgressPercent(positionMs, durationMs) ?: return label
    return "$label（$percent%）"
}

/** 封面总时长角标文案；时长未知返回 null。 */
internal fun historyDurationLabel(durationMs: Long?): String? =
    durationMs?.takeIf { it > 0L }?.let { formatDurationMs(it) }
