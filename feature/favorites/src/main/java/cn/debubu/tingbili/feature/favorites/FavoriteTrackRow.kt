package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.ui.component.TingBiliTrackRow
import cn.debubu.tingbili.core.ui.formatDurationMs
import java.util.Locale

/**
 * 收藏夹页的 P 行：骨架与播放页章节列表共用 [TingBiliTrackRow]，
 * 这里只组装收藏夹实体的数据（两行标题、删除按钮、续播/正在播放小字）。
 */
@Composable
fun FavoriteTrackRow(
    index: Int,
    entity: FavoriteTrackEntity,
    played: HistoryEntity?,
    isPending: Boolean,
    focused: Boolean,
    playing: PlayingTrack?,
    emphasized: Boolean = false,
    historyPositionMs: Long? = null,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    /** 页外已显示 BV 标题时，行内不再重复 */
    showVideoTitle: Boolean = true,
) {
    val trailing: (@Composable () -> Unit)? = if (onDelete != null) {
        {
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        }
    } else null
    TingBiliTrackRow(
        slotText = String.format(Locale.ROOT, "%02d", index + 1),
        title = entity.title.ifBlank { entity.bvid },
        selected = focused,
        emphasized = emphasized,
        isPlaying = playing?.isPlaying == true,
        metaLabel = trackMetaLabel(entity, showVideoTitle),
        progressLabel = if (focused) {
            if (playing?.isPlaying == true) {
                "正在播放 " + formatDurationMs(playing.positionMs)
            } else {
                played?.let { "上次听到 " + formatDurationMs(it.positionMs) }
            }
        } else if (emphasized) {
            // 无当前行时标出本夹历史落点：位置用夹来源行的续播点，不是该集任意来源的最新位置
            historyPositionMs?.let { "上次听到 " + formatDurationMs(it) }
        } else null,
        durationMs = entity.durationMs,
        isPending = isPending,
        titleMaxLines = 2,
        trailing = trailing,
        onClick = onClick,
    )
}

/**
 * 列表小字：`P19 · BV 总标题`。
 * 单 P（BV 标题与分 P 同名）时省略 `P1` 和标题，只留空；标题为空时只显示序号。
 */
private fun trackMetaLabel(entity: FavoriteTrackEntity, showVideoTitle: Boolean): String? =
    cn.debubu.tingbili.core.ui.trackMetaLabel(
        title = entity.title,
        videoTitle = entity.videoTitle,
        pageIndex = entity.pageIndex,
        showVideoTitle = showVideoTitle,
    )
