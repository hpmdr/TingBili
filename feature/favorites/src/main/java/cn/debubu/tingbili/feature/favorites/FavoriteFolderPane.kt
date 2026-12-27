package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingEqBars
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 播放按钮文案纯函数（窄窗通栏按钮与宽窗 H 紧凑播放圆钮无障碍标签共用）。 */
internal fun favoritePlayLabel(
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
): String = when {
    startingPlay -> "准备中…"
    focus != null && focus.isPlaying -> "正在播放 第${focus.index + 1}集"
    focus != null -> "继续播放 第${focus.index + 1}集"
    historyPoint != null -> "继续播放 第${historyPoint.index + 1}集"
    else -> "全部播放"
}

/**
 * 收藏夹内容右栏（收藏 Tab 宽窗 + 收藏夹详情宽窗共用）：
 * - 紧凑 header（L 120dp 渐变条 + 80dp 封面 + 名称/N集·日期 + 全部播放 + 更多；H 64dp + 播放圆钮）；
 * - 集列表 `FavoriteTrackRow`（高频进度只在行叶子订阅）；
 * - 定位当前：滚动过 header 且当前集不在屏内时出现在右栏右下，避让 mini；
 * - 空夹显示 [FavoriteFolderEmptyState]；切夹时 `folder.id != expectedFolderId` 先转圈，避免显示旧夹内容。
 */
@Composable
internal fun FavoriteFolderPane(
    expectedFolderId: Long,
    folder: FavoriteFolderEntity?,
    tracks: List<FavoriteTrackEntity>,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    playingState: StateFlow<PlayingTrack?>,
    progressState: StateFlow<Map<String, HistoryEntity>>,
    compact: Boolean,
    onPlayAll: (Int) -> Unit,
    onPlayTrack: (Int) -> Unit,
    onRequestRemove: (FavoriteTrackEntity) -> Unit,
    onRequestRename: (FavoriteFolderEntity) -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loadedFolder = folder?.takeIf { it.id == expectedFolderId }
    if (loadedFolder == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    // 双保险：即使调用方偶发传入旧夹 tracks，也只渲染属于当前 expectedFolderId 的曲目
    val tracks = remember(tracks, expectedFolderId) {
        tracks.filter { it.folderId == expectedFolderId }
    }
    val listState = rememberLazyListState()
    val locateScope = rememberCoroutineScope()
    val focusIndex = focus?.index
    val currentRowVisible by remember(listState, focusIndex, tracks.size) {
        derivedStateOf {
            val idx = focusIndex
            if (idx == null || tracks.size <= 1) return@derivedStateOf true
            val info = listState.layoutInfo
            val header = (info.totalItemsCount - tracks.size).coerceAtLeast(0)
            val item = info.visibleItemsInfo.firstOrNull { it.index == header + idx }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    // header(0) + list_header(1) 之后才是集列表；滚动过 header 才显示定位按钮（与改前口径一致）
    val listAtHeader by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }
    val showLocateCurrent = focusIndex != null && tracks.size > 1 && listAtHeader && !currentRowVisible
    val cover = remember(tracks) { tracks.firstOrNull { it.cover.isNotBlank() }?.cover }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp + MiniPlayerClearance),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "header") {
                FavoriteFolderPaneHeader(
                    folder = loadedFolder,
                    cover = cover,
                    trackCount = tracks.size,
                    compact = compact,
                    focus = focus,
                    historyPoint = historyPoint,
                    startingPlay = startingPlay,
                    enabled = tracks.isNotEmpty() && !startingPlay,
                    onPlayAll = { onPlayAll(focus?.index ?: historyPoint?.index ?: 0) },
                    onRequestRename = { onRequestRename(loadedFolder) },
                    onRequestDelete = onRequestDelete,
                )
            }
            item(key = "list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("集列表", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${tracks.size} 集",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (tracks.isEmpty()) {
                item(key = "empty") {
                    FavoriteFolderEmptyState(
                        isDefault = loadedFolder.isDefault,
                        compact = compact,
                    )
                }
            } else {
                itemsIndexed(
                    tracks,
                    key = { _, entity -> "${entity.folderId}:${entity.bvid}:${entity.cid}" },
                ) { index, entity ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        FavoriteTrackRow(
                            index = index,
                            entity = entity,
                            focused = focus?.index == index,
                            isPending = startingPlay && pendingIndex == index,
                            playingState = playingState,
                            progressState = progressState,
                            emphasized = focus == null && historyPoint?.index == index,
                            historyPositionMs = historyPoint
                                ?.takeIf { focus == null && it.index == index }
                                ?.positionMs,
                            onClick = { onPlayTrack(index) },
                            onDelete = { onRequestRemove(entity) },
                        )
                    }
                }
            }
        }
        if (showLocateCurrent) {
            TingBiliLocateCurrentButtonOverlay(
                onClick = {
                    val idx = focusIndex
                    val header = (listState.layoutInfo.totalItemsCount - tracks.size).coerceAtLeast(0)
                    locateScope.launch { listState.scrollToItemCentered(header + idx) }
                },
            )
        }
    }
}

@Composable
private fun FavoriteFolderPaneHeader(
    folder: FavoriteFolderEntity,
    cover: String?,
    trackCount: Int,
    compact: Boolean,
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
    enabled: Boolean,
    onPlayAll: () -> Unit,
    onRequestRename: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    val canManage = !folder.isDefault
    val headerBrush = Brush.horizontalGradient(
        listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(headerBrush)
            .heightIn(min = if (compact) 64.dp else 120.dp)
            .padding(
                horizontal = if (compact) 12.dp else 16.dp,
                vertical = if (compact) 8.dp else 12.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FavoriteCover(
            cover = cover,
            isDefault = folder.isDefault,
            modifier = Modifier
                .width(if (compact) 72.dp else 80.dp)
                .aspectRatio(16f / 9f),
            shape = if (compact) TingBiliShapes.small else TingBiliShapes.medium,
            iconSize = if (compact) 18.dp else 22.dp,
        )
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (compact) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$trackCount 集 · ${formatDate(folder.createdAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                FavoriteFolderPanePlayButton(
                    focus = focus,
                    historyPoint = historyPoint,
                    startingPlay = startingPlay,
                    enabled = enabled,
                    onClick = onPlayAll,
                )
            }
        }
        if (compact) {
            FavoriteFolderPanePlayIconButton(
                focus = focus,
                historyPoint = historyPoint,
                startingPlay = startingPlay,
                enabled = enabled,
                onClick = onPlayAll,
            )
        }
        if (canManage) {
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "更多")
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("重命名") },
                        onClick = {
                            showMenu = false
                            onRequestRename()
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                "删除收藏",
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            showMenu = false
                            onRequestDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FavoriteFolderPanePlayButton(
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = TingBiliShapes.xLarge,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        FavoriteFolderPlayButtonContent(
            focus = focus,
            historyPoint = historyPoint,
            startingPlay = startingPlay,
        )
    }
}

@Composable
private fun FavoriteFolderPanePlayIconButton(
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val label = favoritePlayLabel(focus, historyPoint, startingPlay)
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(48.dp)
            .semantics { contentDescription = label },
    ) {
        val tint = LocalContentColor.current
        when {
            startingPlay -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = tint,
            )
            focus != null && focus.isPlaying -> TingBiliPlayingEqBars(isPlaying = true, color = tint)
            focus != null || historyPoint != null -> Icon(
                Icons.Default.Replay,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            else -> Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun FavoriteFolderPlayButtonContent(
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
) {
    val tint = LocalContentColor.current
    when {
        startingPlay -> {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = tint,
            )
            Spacer(Modifier.width(8.dp))
            Text("准备中…")
        }
        focus != null && focus.isPlaying -> {
            TingBiliPlayingEqBars(isPlaying = true, color = tint)
            Spacer(Modifier.width(6.dp))
            Text("正在播放 第${focus.index + 1}集")
        }
        focus != null -> {
            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("继续播放 第${focus.index + 1}集")
        }
        historyPoint != null -> {
            Icon(Icons.Default.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("继续播放 第${historyPoint.index + 1}集")
        }
        else -> {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("全部播放")
        }
    }
}

/** 窄窗通栏主按钮「全部播放/继续播放/正在播放」：高 48dp、20dp 圆角、样式与宽窗按钮同源。 */
@Composable
internal fun FavoriteFolderPlayButton(
    focus: TrackFocus?,
    historyPoint: HistoryPoint?,
    startingPlay: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = TingBiliShapes.xLarge,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .heightIn(min = 48.dp),
    ) {
        FavoriteFolderPlayButtonContent(
            focus = focus,
            historyPoint = historyPoint,
            startingPlay = startingPlay,
        )
    }
}

/**
 * 空收藏夹状态（窄/宽共用）：保持既有文案，图标容器走主题色角色。
 * 矮窗 H 下收缩上下留白并在底部预留 [MiniPlayerClearance]，避免空态文案被右下浮动 mini 卡片盖住；
 * S/M/L 路径保持原 48dp 留白不回归。
 */
@Composable
internal fun FavoriteFolderEmptyState(
    isDefault: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val verticalPadding = if (compact) 16.dp else 48.dp
    val bottomPadding = verticalPadding + if (compact) MiniPlayerClearance else 0.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = verticalPadding, bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(TingBiliShapes.full)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isDefault) Icons.Default.Favorite else Icons.Default.Album,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = if (isDefault) "还没有收藏，播放页点爱心试试" else "从 BV 详情长按收藏加入，或在播放页点爱心",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
