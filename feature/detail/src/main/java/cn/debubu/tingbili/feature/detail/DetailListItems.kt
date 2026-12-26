package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.playedProgressLabel
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.component.TingBiliTrackRow
import cn.debubu.tingbili.core.ui.theme.MediaOnScrim
import cn.debubu.tingbili.core.ui.theme.MediaScrimMedium
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.StateFlow

/** 分P行（单列/右栏共用）：每行自行订阅播放进度/历史映射，避免整页随 1s tick 重组。 */
internal fun LazyListScope.detailTrackItems(
    tracks: List<Track>,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    playingTrackFlow: StateFlow<PlayingTrack?>,
    progressFlow: StateFlow<Map<String, HistoryEntity>>,
    onPlayPage: (Int) -> Unit,
) {
    itemsIndexed(tracks, key = { _, t -> "${t.bvid}:${t.cid}" }) { idx, track ->
        DetailTrackItem(
            index = idx,
            track = track,
            startingPlay = startingPlay,
            pendingIndex = pendingIndex,
            focus = focus,
            historyPoint = historyPoint,
            playingTrackFlow = playingTrackFlow,
            progressFlow = progressFlow,
            onPlayPage = onPlayPage,
        )
    }
}

@Composable
private fun DetailTrackItem(
    index: Int,
    track: Track,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    playingTrackFlow: StateFlow<PlayingTrack?>,
    progressFlow: StateFlow<Map<String, HistoryEntity>>,
    onPlayPage: (Int) -> Unit,
) {
    val playingTrack by playingTrackFlow.collectAsStateWithLifecycle()
    val progress by progressFlow.collectAsStateWithLifecycle()
    val isPending = startingPlay && pendingIndex == index
    val focused = focus?.index == index
    val key = "${track.bvid}:${track.cid}"
    val playing = playingTrack?.takeIf { it.key == key }
    val played = progress[key]
    // 历史落点行只在无当前行时强调（一个列表只标一项），与按钮「继续播放 Pxx」同源
    val emphasized = focus == null && historyPoint?.index == index
    val historyPositionMs = if (emphasized) historyPoint.positionMs else null
    // 一个列表只标一项：正在播的给实时进度，否则给"上次听到"；当前行样式与播放页章节列表统一
    TingBiliTrackRow(
        slotText = (index + 1).toString(),
        title = track.title,
        selected = focused,
        emphasized = emphasized,
        isPlaying = playing?.isPlaying == true,
        progressLabel = if (focused) {
            if (playing?.isPlaying == true) {
                "正在播放 ${playedProgressLabel(null, playing.positionMs, track.durationMs)}"
            } else {
                played?.let { "上次听到 ${playedProgressLabel(null, it.positionMs, track.durationMs)}" }
            }
        } else if (emphasized) {
            historyPositionMs?.let { "上次听到 ${playedProgressLabel(null, it, track.durationMs)}" }
        } else null,
        durationMs = track.durationMs,
        isPending = isPending,
        onClick = { onPlayPage(index) },
    )
}

/** 相关推荐列表（单列/右栏共用）：加载/错误/空态/列表保持现有文案与行为。 */
internal fun LazyListScope.detailRelatedItems(
    related: RelatedUiState,
    onVideoClick: (String) -> Unit,
    onRetryRelated: () -> Unit,
) {
    when (related) {
        // Idle 只在“Tab 已选中但加载回调还没跑”的一帧出现，与 Loading 同样展示转圈
        is RelatedUiState.Idle,
        is RelatedUiState.Loading -> {
            item(key = "relatedLoading") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        }
        is RelatedUiState.Error -> {
            item(key = "relatedError") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "相关推荐加载失败：${related.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onRetryRelated) { Text("重试") }
                }
            }
        }
        is RelatedUiState.Success -> {
            if (related.tracks.isEmpty()) {
                item(key = "relatedEmpty") {
                    Text(
                        text = "暂无相关推荐",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            } else {
                items(related.tracks, key = { it.bvid }) { track ->
                    RelatedRow(track = track, onClick = { onVideoClick(track.bvid) })
                }
            }
        }
    }
}

/** 相关推荐行：封面 120×72 圆角 medium 12dp，时长角标走 MediaScrimMedium + labelSmall。 */
@Composable
private fun RelatedRow(track: Track, onClick: () -> Unit) {
    val imageFormat = LocalImageFormat.current
    val coverUrl = remember(track.cover, imageFormat) {
        track.cover.biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
    val durationText = remember(track.durationMs) {
        if (track.durationMs > 0L) formatDuration(track.durationMs) else null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
    ) {
        Box {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier
                    .width(120.dp)
                    .height(72.dp)
                    .clip(TingBiliShapes.medium),
                contentScale = ContentScale.Crop,
            )
            if (durationText != null) {
                Text(
                    text = durationText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(MediaScrimMedium, TingBiliShapes.extraSmall)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    color = MediaOnScrim,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // 最小高度与封面齐平：2x 字体标题两行自然撑高，不裁切（REVIEW_REPORT H-05）
        Column(
            modifier = Modifier.weight(1f).heightIn(min = 72.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    if (track.author.isNotBlank()) append("UP: ${track.author}")
                    if (track.pageCount > 1) {
                        if (isNotEmpty()) append(" · ")
                        append("${track.pageCount}P")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun formatCount(n: Long): String = when {
    n >= 100_000_000 -> "%.1f亿".format(n / 100_000_000.0)
    n >= 10_000 -> "%.1f万".format(n / 10_000.0)
    else -> n.toString()
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

// DateTimeFormatter 线程安全且可复用：原来每次调用都 new 一个 SimpleDateFormat（约 10-20µs/次），
// 列表滚动/播放中 1Hz 重算时是纯浪费（REVIEW_REPORT C-01）
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

internal fun formatDate(epochMs: Long): String = try {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FORMATTER)
} catch (_: Exception) { "$epochMs" }

private val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

internal fun formatDateTime(epochMs: Long): String = try {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDateTime().format(DATE_TIME_FORMATTER)
} catch (_: Exception) { "$epochMs" }
