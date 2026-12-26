package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.playedProgressLabel
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBorder
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBrush
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * 宽窗目录行容器（收藏目录 / B 站收藏目录共用）：
 * - 选中：`tingBiliSelectionBrush` 底 + 1dp `tingBiliSelectionBorder` + 左侧 3dp primary 指示；
 * - 行高 ≥56dp（L）/ ≥48dp（H 紧凑），圆角 `medium`(12dp) 内缩 8dp，不拉满窗格边；
 * - 整行可点/可选中/可长按，兼容排序模式自定义无障碍动作。
 */
@Composable
internal fun DirectorySelectionRow(
    selected: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String = "取消收藏",
    selectableRole: Role? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = TingBiliShapes.medium
    val selectionBrush = if (selected) tingBiliSelectionBrush() else null
    val selectionBorder = if (selected) tingBiliSelectionBorder() else null
    val indicatorColor = MaterialTheme.colorScheme.primary
    val interactionModifier: Modifier = when {
        selectableRole != null && onClick != null -> Modifier.selectable(
            selected = selected,
            role = selectableRole,
            onClick = onClick,
        )
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
        )
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .heightIn(min = if (compact) 48.dp else 56.dp)
            .clip(shape)
            .then(if (selectionBrush != null) Modifier.background(selectionBrush) else Modifier)
            .then(if (selectionBorder != null) Modifier.border(selectionBorder, shape) else Modifier)
            .then(
                if (selected) {
                    Modifier.drawBehind {
                        drawRect(color = indicatorColor, size = Size(3.dp.toPx(), size.height))
                    }
                } else {
                    Modifier
                }
            )
            .then(interactionModifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 拖拽手柄：modifier 必须在 ReorderableItem 作用域内生成（库官方写法）；默认 48dp 热区。 */
@Composable
internal fun FavoriteDragHandle(
    scope: ReorderableCollectionItemScope,
    onDragStopped: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        modifier = with(scope) {
            Modifier.draggableHandle(
                onDragStarted = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                },
                onDragStopped = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onDragStopped()
                },
            )
                // 拖拽对手柄无无障碍语义可言，排序改走条目的“上移/下移”自定义动作
                .clearAndSetSemantics { }
        },
        onClick = {},
    ) {
        Icon(Icons.Default.DragHandle, contentDescription = "拖拽排序")
    }
}

/**
 * 收藏目录左栏（收藏 Tab 宽窗 + 收藏夹详情宽窗共用）：
 * 我的最爱（默认收藏夹）、B 站收藏入口、混排收藏夹/BV；排序拖拽/TalkBack 上移下移只作用本栏；
 * 选中由外部 `selectedFolderId` 驱动（点击收藏夹只更新选中，不导航）；定位当前只在来源项不可见时出现。
 */
@Composable
internal fun FavoriteDirectoryPane(
    vm: FavoritesViewModel,
    selectedFolderId: Long?,
    compact: Boolean,
    onSelectFolder: (Long) -> Unit,
    onBvClick: (String) -> Unit,
    onBiliClick: () -> Unit,
    onBvLongClick: (BvFavoriteEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val sourceFolderId by vm.sourceFolderId.collectAsStateWithLifecycle()
    val sourceBvid by vm.sourceBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()

    if (!loaded) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val defaultFolder = folders.firstOrNull { it.folder.isDefault }
    val haptic = LocalHapticFeedback.current
    val lazyListState = rememberLazyListState()
    val locateScope = rememberCoroutineScope()
    // 底部迷你播放器会盖住列表边缘：把自动滚动触发区上移
    val reorderableState = rememberReorderableLazyListState(
        lazyListState,
        scrollThresholdPadding = PaddingValues(bottom = 12.dp + MiniPlayerClearance),
    ) { from, to ->
        val fromEntry = entries.firstOrNull { it.key == from.key }
        val toEntry = entries.firstOrNull { it.key == to.key }
        if (fromEntry != null && toEntry != null) {
            vm.onDragMove(fromEntry.entryKey, toEntry.entryKey)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    // 来源项在目录中的下标：0=我的最爱，1=B站收藏入口，之后才是混排条目
    val sourceTargetIndex = when {
        sourceFolderId != null && defaultFolder != null && sourceFolderId == defaultFolder.folder.id -> 0
        sourceFolderId != null -> entries.indexOfFirst { it.folder?.folder?.id == sourceFolderId }.let { if (it >= 0) it + 2 else -1 }
        sourceBvid != null -> entries.indexOfFirst { it.bv?.bvid == sourceBvid }.let { if (it >= 0) it + 2 else -1 }
        else -> -1
    }
    val sourceItemVisible by remember(lazyListState, sourceTargetIndex) {
        derivedStateOf {
            if (sourceTargetIndex < 0) return@derivedStateOf true
            val info = lazyListState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == sourceTargetIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    val showLocateCurrent = sourceTargetIndex >= 0 && !sourceItemVisible && !sortMode

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp + MiniPlayerClearance),
        ) {
            item(key = "my_favorite") {
                ReorderableItem(reorderableState, key = "my_favorite", enabled = false) {
                    if (defaultFolder != null) {
                        FavoriteDirectoryFolderRow(
                            summary = defaultFolder,
                            selected = selectedFolderId == defaultFolder.folder.id,
                            sourceActive = sourceFolderId == defaultFolder.folder.id,
                            sourcePlaying = isPlaying,
                            compact = compact,
                            onClick = {
                                if (!sortMode) onSelectFolder(defaultFolder.folder.id)
                            },
                        )
                    } else {
                        EmptyHint("我的最爱初始化中")
                    }
                }
            }
            item(key = "bili_entry") {
                ReorderableItem(reorderableState, key = "bili_entry", enabled = false) {
                    FavoriteDirectoryBiliEntry(
                        loggedIn = loggedIn,
                        compact = compact,
                        onClick = onBiliClick,
                    )
                }
            }
            if (entries.isEmpty()) {
                item(key = "unified_empty") {
                    EmptyHint("还没有收藏夹或 BV 收藏，点右上角新建收藏夹")
                }
            } else {
                itemsIndexed(
                    entries,
                    key = { _, it -> it.key },
                    contentType = { _, it -> if (it.folder != null) "folder" else "bv" },
                ) { _, item ->
                    ReorderableItem(reorderableState, key = item.key, enabled = sortMode) {
                        val reorderScope = this
                        val accessibilityModifier = if (sortMode) {
                            Modifier.semantics {
                                customActions = listOf(
                                    CustomAccessibilityAction("上移") {
                                        vm.moveEntry(item.entryKey, -1)
                                    },
                                    CustomAccessibilityAction("下移") {
                                        vm.moveEntry(item.entryKey, 1)
                                    },
                                )
                            }
                        } else {
                            Modifier
                        }
                        val dragHandle: (@Composable () -> Unit)? = if (sortMode) {
                            { FavoriteDragHandle(scope = reorderScope, onDragStopped = { vm.finishDrag() }) }
                        } else {
                            null
                        }
                        val folder = item.folder
                        val bv = item.bv
                        when {
                            folder != null -> FavoriteDirectoryFolderRow(
                                summary = folder,
                                selected = selectedFolderId == folder.folder.id,
                                sourceActive = sourceFolderId == folder.folder.id,
                                sourcePlaying = isPlaying,
                                compact = compact,
                                onClick = { if (!sortMode) onSelectFolder(folder.folder.id) },
                                modifier = accessibilityModifier,
                                trailing = dragHandle,
                            )
                            bv != null -> FavoriteDirectoryBvRow(
                                favorite = bv,
                                sourceActive = sourceBvid == bv.bvid,
                                sourcePlaying = isPlaying,
                                compact = compact,
                                onClick = { if (!sortMode) onBvClick(bv.bvid) },
                                onLongClick = if (sortMode) null else ({ onBvLongClick(bv) }),
                                modifier = accessibilityModifier,
                                trailing = dragHandle,
                            )
                        }
                    }
                }
            }
        }
        if (showLocateCurrent) {
            TingBiliLocateCurrentButtonOverlay(
                onClick = {
                    if (sourceTargetIndex >= 0) {
                        locateScope.launch { lazyListState.scrollToItemCentered(sourceTargetIndex) }
                    }
                },
            )
        }
    }
}

@Composable
private fun FavoriteDirectoryFolderRow(
    summary: FavoriteFolderSummary,
    selected: Boolean,
    sourceActive: Boolean,
    sourcePlaying: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val folder = summary.folder
    val coverWidth = if (compact) 64.dp else 80.dp
    DirectorySelectionRow(
        selected = selected,
        compact = compact,
        modifier = modifier,
        onClick = onClick,
        selectableRole = Role.Tab,
    ) {
        Box(modifier = Modifier.width(coverWidth).aspectRatio(16f / 9f)) {
            FavoriteCover(
                cover = summary.firstCover,
                isDefault = folder.isDefault,
                modifier = Modifier.fillMaxSize(),
                shape = TingBiliShapes.small,
                iconSize = if (compact) 18.dp else 22.dp,
            )
            if (sourceActive) {
                FavoriteSourceBadge(
                    isPlaying = sourcePlaying,
                    modifier = Modifier.align(Alignment.BottomStart).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = folder.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                FavoriteTypeTag("收藏夹")
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = folderDirectoryMeta(summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun FavoriteDirectoryBvRow(
    favorite: BvFavoriteEntity,
    sourceActive: Boolean,
    sourcePlaying: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val coverWidth = if (compact) 64.dp else 80.dp
    DirectorySelectionRow(
        selected = false,
        compact = compact,
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Box(modifier = Modifier.width(coverWidth).aspectRatio(16f / 9f)) {
            FavoriteCover(
                cover = favorite.cover,
                isDefault = false,
                modifier = Modifier.fillMaxSize(),
                shape = TingBiliShapes.small,
                iconSize = if (compact) 18.dp else 22.dp,
            )
            if (sourceActive) {
                FavoriteSourceBadge(
                    isPlaying = sourcePlaying,
                    modifier = Modifier.align(Alignment.BottomStart).padding(2.dp),
                )
            }
        }
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = favorite.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                FavoriteTypeTag("BV")
            }
            Spacer(Modifier.height(2.dp))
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
        trailing?.invoke()
    }
}

@Composable
private fun FavoriteDirectoryBiliEntry(
    loggedIn: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    DirectorySelectionRow(
        selected = false,
        compact = compact,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 30.dp else 36.dp)
                .clip(TingBiliShapes.medium)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(if (compact) 16.dp else 18.dp),
            )
        }
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "B站收藏",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (loggedIn) "稍后再看 · 收藏夹" else "登录后查看 B站收藏",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun folderDirectoryMeta(summary: FavoriteFolderSummary): String {
    if (summary.trackCount == 0) return "暂无内容"
    val lastPosition = summary.lastPlayedPositionMs
    return if (lastPosition != null) {
        "${summary.trackCount} 集 · 上次听到 " +
            playedProgressLabel(summary.lastPlayedPageIndex, lastPosition)
    } else {
        "${summary.trackCount} 集 · " + formatDate(summary.folder.createdAt)
    }
}

/** 来源标记：当前播放队列来源在此项（角标 20dp 圆 + 播放/暂停图标）。 */
@Composable
private fun FavoriteSourceBadge(isPlaying: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(TingBiliShapes.full)
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Default.PlayArrow else Icons.Default.Pause,
            contentDescription = if (isPlaying) "正在播放" else "已暂停",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(12.dp),
        )
    }
}
