package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.ViewData
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage

/** 详情页左栏/单列顶部信息块的展示态（纯数据，动作另见 [DetailInfoActions]）。 */
internal data class DetailInfoState(
    val video: ViewData,
    val coverUrl: String?,
    val subLine: String,
    val statLine: String,
    val showStats: Boolean,
    val refreshError: BvRefreshFailure?,
    val refreshing: Boolean,
    val lastSyncedAt: Long?,
    val isFavorited: Boolean,
    val startingPlay: Boolean,
    val playLabel: String,
)

internal data class DetailInfoActions(
    val onPlayAll: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onLongPressFavorite: () -> Unit,
    val onRetryRefresh: () -> Unit,
    val onUpClick: (Long) -> Unit,
)

/**
 * 信息块 items（单列与双栏左栏共用同一份 item 顺序/间距/稳定 key，避免两份布局漂移）：
 * 刷新错误卡（顶部）→ 封面 → 标题 → UP → 统计（可选）→ 操作按钮/提示 → 简介（可选）。
 * [compactSplit] H 矮窗双栏专门压缩：标题 2 行、间距 8/6/8、UP 副标题 1 行、不渲染按钮下提示行
 * （长按分P收藏能力与无障碍 onLongClickLabel 仍在按钮上），保证首屏「播放/收藏BV」完整可见。
 * 项数变化时必须同步 [detailSingleTabHeaderIndex]。
 */
internal fun LazyListScope.detailInfoItems(
    info: DetailInfoState,
    actions: DetailInfoActions,
    coverHeight: Dp,
    compactSplit: Boolean = false,
) {
    info.refreshError?.let { failure ->
        item(key = "refreshError") {
            DetailRefreshErrorCard(
                failure = failure,
                lastSyncedAt = info.lastSyncedAt,
                refreshing = info.refreshing,
                onRetryRefresh = actions.onRetryRefresh,
            )
            Spacer(Modifier.height(12.dp))
        }
    }
    item(key = "cover") {
        DetailCoverImage(coverUrl = info.coverUrl, height = coverHeight)
    }
    item(key = "title") {
        Spacer(Modifier.height(if (compactSplit) 8.dp else 12.dp))
        Text(
            text = info.video.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (compactSplit) 2 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
    item(key = "up") {
        Spacer(Modifier.height(if (compactSplit) 6.dp else 10.dp))
        DetailUpRow(
            video = info.video,
            subLine = info.subLine,
            onUpClick = actions.onUpClick,
            compactSplit = compactSplit,
        )
    }
    if (info.showStats) {
        item(key = "stat") {
            Spacer(Modifier.height(8.dp))
            Text(
                text = info.statLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    item(key = "actions") {
        Spacer(Modifier.height(if (compactSplit) 8.dp else 14.dp))
        DetailActionRow(info = info, actions = actions)
        if (!compactSplit) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "长按收藏可挑选分P加入收藏夹",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (info.video.desc.isNotBlank()) {
        item(key = "desc") {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "简介",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = info.video.desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailRefreshErrorCard(
    failure: BvRefreshFailure,
    lastSyncedAt: Long?,
    refreshing: Boolean,
    onRetryRefresh: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = if (failure.invalid) "BV 已失效或不可见，以下为缓存内容" else "刷新失败：${failure.reason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            if (failure.invalid && failure.reason.isNotBlank()) {
                Text(
                    text = failure.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            lastSyncedAt?.let {
                Text(
                    text = "上次同步 " + formatDateTime(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            TextButton(onClick = onRetryRefresh, enabled = !refreshing) { Text("重试") }
        }
    }
}

/** 封面：16:9 自适应高度（上限由策略算好），统一 large 16dp 圆角，无硬阴影。 */
@Composable
private fun DetailCoverImage(coverUrl: String?, height: Dp) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = coverUrl,
            contentDescription = null,
            modifier = Modifier
                .height(height)
                .aspectRatio(16f / 9f)
                .clip(TingBiliShapes.large),
            contentScale = ContentScale.Crop,
        )
    }
}

@Composable
private fun DetailUpRow(
    video: ViewData,
    subLine: String,
    onUpClick: (Long) -> Unit,
    compactSplit: Boolean = false,
) {
    val imageFormat = LocalImageFormat.current
    val upMid = video.owner?.mid ?: 0L
    val faceUrl = remember(video.owner?.face, imageFormat) {
        video.owner?.face?.takeIf { it.isNotBlank() }
            ?.biliImage(BiliImageVariant.Avatar, imageFormat)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .clip(TingBiliShapes.small)
            .clickable(enabled = upMid > 0) { onUpClick(upMid) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        // 缓存快照没存头像：空白显占位圆，避免 AsyncImage 空模型留白塌陷
        if (faceUrl != null) {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = faceUrl,
                contentDescription = null,
                modifier = Modifier.size(36.dp).clip(TingBiliShapes.full),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(TingBiliShapes.full)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "UP: ${video.owner?.name.orEmpty()}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (upMid > 0) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "进入 UP 主主页",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (subLine.isNotBlank()) {
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (compactSplit) 1 else Int.MAX_VALUE,
                    overflow = if (compactSplit) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun DetailActionRow(
    info: DetailInfoState,
    actions: DetailInfoActions,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Button(
            onClick = actions.onPlayAll,
            enabled = !info.startingPlay,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = TingBiliDimens.minTouchTarget),
        ) {
            if (info.startingPlay) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
                Text("准备中…")
            } else {
                Text(info.playLabel)
            }
        }
        FavoriteBvButton(
            isFavorited = info.isFavorited,
            onToggle = actions.onToggleFavorite,
            onLongPress = actions.onLongPressFavorite,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 详情页收藏按钮：单击收藏/取消整本 BV，长按挑选分P加入收藏夹。
 * 不能用 OutlinedButton（按钮内部 clickable 会吞掉长按），这里用 Surface + combinedClickable。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteBvButton(
    isFavorited: Boolean,
    onToggle: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val shape = TingBiliShapes.xLarge
    Surface(
        modifier = modifier
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .minimumInteractiveComponentSize()
            .clip(shape)
            .combinedClickable(
                onClickLabel = if (isFavorited) "取消收藏BV" else "收藏BV",
                onLongClickLabel = "选择分P和收藏夹",
                onClick = onToggle,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                },
            ),
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = TingBiliDimens.minTouchTarget)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isFavorited) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isFavorited) "已收藏BV" else "收藏BV",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
