package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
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
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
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

// ── 横屏网格卡片（Expanded 档：H CompactGrid 紧凑横卡 / L·XL Grid 纵向卡）──────────

private val FavoriteCompactCoverWidth = 104.dp

private data class FavoriteGridInfo(val text: String, val highlight: Boolean)

private fun favoriteFolderGridInfo(summary: FavoriteFolderSummary): FavoriteGridInfo {
    val folder = summary.folder
    val lastPosition = summary.lastPlayedPositionMs
    return when {
        summary.trackCount == 0 -> FavoriteGridInfo("暂无内容", highlight = false)
        lastPosition != null -> {
            val played = "上次听到 " + playedProgressLabel(summary.lastPlayedPageIndex, lastPosition)
            if (folder.isDefault) {
                FavoriteGridInfo("${summary.trackCount} 集 · $played", highlight = false)
            } else {
                FavoriteGridInfo(played, highlight = true)
            }
        }
        else -> FavoriteGridInfo(
            "${summary.trackCount} 集 · ${formatDate(folder.createdAt)}",
            highlight = false,
        )
    }
}

private fun bvFavoriteGridInfo(favorite: BvFavoriteEntity): String =
    if (favorite.author.isNotBlank()) {
        "${favorite.author} · ${favorite.pageCount} P"
    } else {
        "收藏于 ${formatDate(favorite.addedAt)}"
    }

/** 收藏网格统一底座：surfaceContainerLow / 16dp 圆角 / 无外边框 / 拖拽时抬升到 raised。 */
@Composable
private fun FavoriteGridCardSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    dragging: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            // 先按卡片圆角裁剪再挂点击/长按，避免水波纹溢出 16dp 圆角（与 Row 卡同口径）
            .clip(TingBiliShapes.large)
            .then(interactionModifier),
        shape = TingBiliShapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (dragging) TingBiliElevation.raised else TingBiliElevation.card,
        ),
        content = content,
    )
}

@Composable
private fun FavoriteGridTitleRow(title: String, tag: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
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
}

@Composable
private fun FavoriteGridProgressBar(progress: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier.fillMaxWidth().height(TingBiliDimens.space1),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        drawStopIndicator = {},
    )
}

@Composable
private fun FavoriteGridCoverBox(
    cover: String?,
    isDefault: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    trailingSlot: (@Composable () -> Unit)? = null,
) {
    Box(modifier = modifier) {
        FavoriteCover(
            cover = cover,
            isDefault = isDefault,
            modifier = Modifier.fillMaxSize(),
            shape = if (compact) TingBiliShapes.medium else RectangleShape,
            iconSize = if (compact) 18.dp else 28.dp,
        )
        if (isCurrent) {
            TingBiliPlayingChip(
                isPlaying = isPlaying,
                modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
            )
        }
        if (trailingSlot != null) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) { trailingSlot() }
        }
    }
}

/** 收藏夹网格卡：H 紧凑横卡（104×58 封面）/ L·XL 纵向卡（16:9 封面）。 */
@Composable
internal fun FavoriteFolderGridCard(
    summary: FavoriteFolderSummary,
    onClick: () -> Unit,
    style: FavoritesCatalogStyle,
    modifier: Modifier = Modifier,
    tag: String? = null,
    trailingSlot: (@Composable () -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    dragging: Boolean = false,
) {
    val folder = summary.folder
    val info = favoriteFolderGridInfo(summary)
    val lastPosition = summary.lastPlayedPositionMs
    val fraction = if (lastPosition != null) {
        favoriteFolderProgressFraction(lastPosition, summary.totalDurationMs)
    } else {
        0f
    }
    when (style) {
        FavoritesCatalogStyle.Row -> FavoriteFolderCard(
            summary = summary,
            onClick = onClick,
            modifier = modifier,
            tag = tag,
            trailingSlot = trailingSlot,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
        )
        FavoritesCatalogStyle.CompactGrid -> FavoriteGridCardSurface(
            onClick = onClick,
            modifier = modifier,
            dragging = dragging,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
                verticalAlignment = Alignment.Top,
            ) {
                FavoriteGridCoverBox(
                    cover = summary.firstCover,
                    isDefault = folder.isDefault,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying,
                    compact = true,
                    modifier = Modifier.width(FavoriteCompactCoverWidth).aspectRatio(16f / 9f),
                )
                Spacer(Modifier.width(TingBiliDimens.space3))
                Column(modifier = Modifier.weight(1f)) {
                    FavoriteGridTitleRow(title = folder.name, tag = tag)
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = info.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (info.highlight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (fraction > 0f) {
                        Spacer(Modifier.height(TingBiliDimens.space1))
                        FavoriteGridProgressBar(fraction)
                    }
                }
                if (trailingSlot != null) {
                    Spacer(Modifier.width(TingBiliDimens.space1))
                    trailingSlot()
                }
            }
        }
        FavoritesCatalogStyle.Grid -> FavoriteGridCardSurface(
            onClick = onClick,
            modifier = modifier,
            dragging = dragging,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                FavoriteGridCoverBox(
                    cover = summary.firstCover,
                    isDefault = folder.isDefault,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying,
                    compact = false,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    trailingSlot = trailingSlot,
                )
                Column(modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3)) {
                    FavoriteGridTitleRow(title = folder.name, tag = tag)
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = info.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (info.highlight) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (fraction > 0f) {
                        Spacer(Modifier.height(TingBiliDimens.space1))
                        FavoriteGridProgressBar(fraction)
                    }
                }
            }
        }
    }
}

/** BV 收藏网格卡：H 紧凑横卡 / L·XL 纵向卡；长按取消收藏仅在非排序模式由调用方传入。 */
@Composable
internal fun BvFavoriteGridCard(
    favorite: BvFavoriteEntity,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    style: FavoritesCatalogStyle,
    modifier: Modifier = Modifier,
    tag: String? = null,
    trailingSlot: (@Composable () -> Unit)? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    dragging: Boolean = false,
) {
    val infoText = bvFavoriteGridInfo(favorite)
    when (style) {
        FavoritesCatalogStyle.Row -> BvFavoriteCard(
            favorite = favorite,
            onClick = onClick,
            onLongClick = onLongClick ?: {},
            modifier = modifier,
            tag = tag,
            trailingSlot = trailingSlot,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
        )
        FavoritesCatalogStyle.CompactGrid -> FavoriteGridCardSurface(
            onClick = onClick,
            modifier = modifier,
            onLongClick = onLongClick,
            onLongClickLabel = "取消收藏",
            dragging = dragging,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
                verticalAlignment = Alignment.Top,
            ) {
                FavoriteGridCoverBox(
                    cover = favorite.cover,
                    isDefault = false,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying,
                    compact = true,
                    modifier = Modifier.width(FavoriteCompactCoverWidth).aspectRatio(16f / 9f),
                )
                Spacer(Modifier.width(TingBiliDimens.space3))
                Column(modifier = Modifier.weight(1f)) {
                    FavoriteGridTitleRow(title = favorite.title, tag = tag)
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (trailingSlot != null) {
                    Spacer(Modifier.width(TingBiliDimens.space1))
                    trailingSlot()
                }
            }
        }
        FavoritesCatalogStyle.Grid -> FavoriteGridCardSurface(
            onClick = onClick,
            modifier = modifier,
            onLongClick = onLongClick,
            onLongClickLabel = "取消收藏",
            dragging = dragging,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                FavoriteGridCoverBox(
                    cover = favorite.cover,
                    isDefault = false,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying,
                    compact = false,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    trailingSlot = trailingSlot,
                )
                Column(modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3)) {
                    FavoriteGridTitleRow(title = favorite.title, tag = tag)
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** B 站收藏入口网格卡：主题色圆角底块 + Star 星标（H 104×58 底块 24dp 星 / L·XL 16:9 底块 48dp 星）。 */
@Composable
internal fun BiliEntryGridCard(
    loggedIn: Boolean,
    onClick: () -> Unit,
    style: FavoritesCatalogStyle,
    modifier: Modifier = Modifier,
) {
    val infoText = if (loggedIn) "稍后再看 · 收藏夹" else "登录后查看 B站收藏"
    when (style) {
        FavoritesCatalogStyle.Row -> BiliEntryCard(loggedIn = loggedIn, onClick = onClick, modifier = modifier)
        FavoritesCatalogStyle.CompactGrid -> FavoriteGridCardSurface(onClick = onClick, modifier = modifier) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(FavoriteCompactCoverWidth)
                        .aspectRatio(16f / 9f)
                        .clip(TingBiliShapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(TingBiliDimens.space3))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "B站收藏",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(TingBiliDimens.space1))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        FavoritesCatalogStyle.Grid -> FavoriteGridCardSurface(onClick = onClick, modifier = modifier) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(48.dp),
                    )
                }
                Column(modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3)) {
                    Text(
                        text = "B站收藏",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    Text(
                        text = infoText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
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
