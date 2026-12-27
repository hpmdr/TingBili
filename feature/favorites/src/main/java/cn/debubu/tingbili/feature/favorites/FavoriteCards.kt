package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.playedProgressLabel
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** 类型 tag：收藏夹 / BV。统一用中性 `surfaceContainerHighest` 胶囊，不额外抢强调色。 */
@Composable
internal fun FavoriteTypeTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier
            .clip(TingBiliShapes.full)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
fun EmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
    )
}

/**
 * 收藏封面（16:9 占位/网络图共用）：无封面用 `surfaceVariant` + 图标，有封面走 ListThumb。
 * 尺寸/圆角由调用方 modifier 决定（S 卡 80dp 宽圆角 12dp；宽窗目录 64×36 / 80×45 圆角 8dp）。
 */
@Composable
internal fun FavoriteCover(
    cover: String?,
    isDefault: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = TingBiliShapes.medium,
    iconSize: Dp = 28.dp,
) {
    val imageFormat = LocalImageFormat.current
    Box(modifier = modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (cover.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isDefault) Icons.Default.Favorite else Icons.Default.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize),
                )
            }
        } else {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * 收藏夹卡（S/M 单列）：`surfaceContainerLow` 圆角 20、无外边框；
 * 封面 80dp 宽（16:9）圆角 12；标题 `titleMedium` 2 行；进度 `primary bodySmall` + 4dp 细条。
 */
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
    val folder = summary.folder
    val shape = TingBiliShapes.xLarge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(136.dp).aspectRatio(16f / 9f)) {
                FavoriteCover(
                    cover = summary.firstCover,
                    isDefault = folder.isDefault,
                    modifier = Modifier.fillMaxSize(),
                    shape = TingBiliShapes.medium,
                    iconSize = 26.dp,
                )
                if (isCurrent) {
                    TingBiliPlayingChip(
                        isPlaying = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (tag != null) {
                        Spacer(Modifier.width(6.dp))
                        FavoriteTypeTag(text = tag)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = formatTrackSummary(summary),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val lastPosition = summary.lastPlayedPositionMs
                if (lastPosition != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "上次听到 " + playedProgressLabel(
                            summary.lastPlayedPageIndex,
                            lastPosition,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val fraction = favoriteFolderProgressFraction(lastPosition, summary.totalDurationMs)
                    if (fraction > 0f) {
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(TingBiliShapes.full)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction)
                                    .fillMaxHeight()
                                    .clip(TingBiliShapes.full)
                                    .background(MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = (if (folder.isDefault) "默认收藏夹 · " else "") + formatDate(folder.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailingSlot != null) {
                Spacer(Modifier.width(4.dp))
                trailingSlot()
            } else {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** BV 收藏卡（S/M 单列）：与收藏夹卡统一规格；长按取消收藏语义保留。 */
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
    val shape = TingBiliShapes.xLarge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = "取消收藏",
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.width(136.dp).aspectRatio(16f / 9f)) {
                FavoriteCover(
                    cover = favorite.cover,
                    isDefault = false,
                    modifier = Modifier.fillMaxSize(),
                    shape = TingBiliShapes.medium,
                    iconSize = 26.dp,
                )
                if (isCurrent) {
                    TingBiliPlayingChip(
                        isPlaying = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = favorite.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (tag != null) {
                        Spacer(Modifier.width(6.dp))
                        FavoriteTypeTag(text = tag)
                    }
                }
                Spacer(Modifier.height(4.dp))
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "收藏于 " + formatDate(favorite.addedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (trailingSlot != null) {
                Spacer(Modifier.width(4.dp))
                trailingSlot()
            }
        }
    }
}

/** B 站收藏入口卡（S/M 单列）。 */
@Composable
fun BiliEntryCard(
    loggedIn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = TingBiliShapes.xLarge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(TingBiliShapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "B站收藏",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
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
