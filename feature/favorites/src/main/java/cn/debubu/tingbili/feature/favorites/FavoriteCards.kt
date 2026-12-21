package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.playedProgressLabel
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 类型 tag：收藏夹 / BV。统一列表里用颜色区分两类条目。
 * 在当前播放卡（primaryContainer 实色底）上改用 surface/onSurface 中性配对，
 * 否则 tag 底色与卡面同色、边界消失。
 */
@Composable
private fun FavoriteTypeTag(text: String, isBv: Boolean, onCurrentCard: Boolean = false) {
    val container: Color
    val content: Color
    if (onCurrentCard) {
        container = MaterialTheme.colorScheme.surface
        content = MaterialTheme.colorScheme.onSurface
    } else if (isBv) {
        container = MaterialTheme.colorScheme.tertiaryContainer
        content = MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        container = MaterialTheme.colorScheme.primaryContainer
        content = MaterialTheme.colorScheme.onPrimaryContainer
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = content,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
    )
}

@Composable
fun FavoriteFolderCard(
    summary: FavoriteFolderSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    trailingSlot: (@Composable () -> Unit)? = null,
    /** 当前播放队列来源就是本夹 */
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val imageFormat = LocalImageFormat.current
    val folder = summary.folder
    // 扁平列表行（无卡片）：当前项整行 primaryContainer 底色带，用成对角色保证明暗对比
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                else Modifier
            )
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(136.dp).aspectRatio(16f / 9f)) {
                FolderCover(cover = summary.firstCover, isDefault = folder.isDefault)
                if (isCurrent) {
                    TingBiliPlayingChip(
                        isPlaying = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            // 文字柱满行高：名称置顶、概要+底行置底，与封面上下对齐
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    tag?.let {
                        FavoriteTypeTag(text = it, isBv = false, onCurrentCard = isCurrent)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = formatTrackSummary(summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                // 三行均分满高：标题 / 概要 / 底行（有续播点优先显示续播，否则显示建夹日期）
                val lastPosition = summary.lastPlayedPositionMs
                if (lastPosition != null) {
                    Text(
                        text = "上次听到 " + playedProgressLabel(
                            summary.lastPlayedPageIndex,
                            lastPosition,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        // primary 作小字在浅色下不达对比度：当前卡用 onPrimaryContainer，其余用次级文字色
                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = (if (folder.isDefault) "默认收藏夹 · " else "") + formatDate(folder.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            trailingSlot?.let {
                Spacer(Modifier.width(4.dp))
                it()
            }
        }
    }
}

@Composable
fun BvFavoriteCard(
    favorite: BvFavoriteEntity,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    trailingSlot: (@Composable () -> Unit)? = null,
    /** 当前播放队列来源就是这个 BV */
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val imageFormat = LocalImageFormat.current
    // 同 FavoriteFolderCard：扁平列表行，当前项整行 primaryContainer 底色带（成对角色）
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (isCurrent) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                else Modifier
            )
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = "取消收藏",
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(136.dp).aspectRatio(16f / 9f)) {
                if (favorite.cover.isBlank()) {
                    Box(
                        modifier = Modifier
                            .width(136.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Album,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp),
                        )
                    }
                } else {
                    AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = favorite.cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
                        contentDescription = null,
                        modifier = Modifier.width(136.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop,
                    )
                }
                if (isCurrent) {
                    TingBiliPlayingChip(
                        isPlaying = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(4.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            // 文字柱满行高：标题置顶、信息行置底，与封面上下对齐
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = favorite.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    tag?.let {
                        FavoriteTypeTag(text = it, isBv = true, onCurrentCard = isCurrent)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = buildString {
                            if (favorite.author.isNotBlank()) append(favorite.author).append(" · ")
                            append("${favorite.pageCount} P")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "收藏于 " + formatDate(favorite.addedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailingSlot?.let {
                Spacer(Modifier.width(4.dp))
                it()
            }
        }
    }
}

@Composable
fun BiliEntryCard(
    loggedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "B站收藏",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (loggedIn) "稍后再看 · 收藏夹" else "登录后查看 B站收藏",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FolderCover(cover: String?, isDefault: Boolean) {
    val imageFormat = LocalImageFormat.current
    if (cover.isNullOrBlank()) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isDefault) Icons.Default.Favorite else Icons.Default.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
        }
    } else {
        AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
            contentDescription = null,
            modifier = Modifier.width(136.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop,
        )
    }
}

private fun formatTrackSummary(summary: FavoriteFolderSummary): String {
    if (summary.trackCount == 0) return "暂无内容"
    val duration = formatDuration(summary.totalDurationMs)
    return buildString {
        append("${summary.trackCount} 集")
        if (duration != null) append(" · ").append(duration)
    }
}

private fun formatDuration(ms: Long): String? {
    if (ms <= 0L) return null
    val totalMinutes = ms / 60_000
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> "${hours}小时${minutes}分"
        minutes > 0 -> "${minutes}分钟"
        else -> "不足1分钟"
    }
}

private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

fun formatDate(epochMs: Long): String = try {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FORMATTER)
} catch (_: Exception) {
    "$epochMs"
}
