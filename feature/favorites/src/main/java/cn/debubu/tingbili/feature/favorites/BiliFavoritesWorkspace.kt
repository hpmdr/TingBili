package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.biliui.BiliErrorBox
import cn.debubu.tingbili.core.biliui.BiliVideoList
import cn.debubu.tingbili.core.biliui.biliVideoItemKeys
import cn.debubu.tingbili.core.biliui.formatSpaceDuration
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.PaneHeader
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliFavFolder
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * B 站收藏 List-Detail 工作区（B 站收藏页宽窗 + B 站收藏夹详情宽窗共用）：
 * - 左栏 [BiliFavDirectoryPane] 固定宽（H 300 / L 340 / XL 360，与本地收藏同策略）；
 * - 右栏 [BiliFavDetailPane] 当前选中收藏夹视频列表（复用 BiliVideoList / H 紧凑行）；
 * - 点击左栏切夹只更新选中并 `detailVm.bind(newId)`，不导航/不堆栈；整体 ≤1280dp 居中。
 * 不修改 B 站数据（全部只读）。
 */
@Composable
internal fun BiliFavoritesWorkspace(
    window: AppWindowLayout,
    favoritesVm: BiliFavoritesViewModel,
    detailVm: BiliFavDetailViewModel,
    selectedFolderId: Long?,
    fallbackTitle: String,
    onSelectFolder: (BiliFavFolder) -> Unit,
    onToviewClick: () -> Unit,
    onVideoClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    refreshToken: Int = 0,
) {
    val folders by favoritesVm.folders.collectAsStateWithLifecycle()
    val loadingFolders by favoritesVm.loading.collectAsStateWithLifecycle()
    val folderError by favoritesVm.error.collectAsStateWithLifecycle()
    val loading by detailVm.loading.collectAsStateWithLifecycle()
    val loadingMore by detailVm.loadingMore.collectAsStateWithLifecycle()
    val error by detailVm.error.collectAsStateWithLifecycle()
    val list by detailVm.list.collectAsStateWithLifecycle()
    val hasMore by detailVm.hasMore.collectAsStateWithLifecycle()
    val currentBvid by detailVm.currentBvid.collectAsStateWithLifecycle()
    val isPlaying by detailVm.isPlaying.collectAsStateWithLifecycle()

    val selectedFolder = folders.firstOrNull { it.id == selectedFolderId }
    LaunchedEffect(selectedFolderId, selectedFolder?.title) {
        if (selectedFolderId != null) detailVm.bind(selectedFolderId, selectedFolder?.title)
    }
    val detailTitle = selectedFolder?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
    val detailCount = selectedFolder?.count

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidth = maxWidth.coerceAtMost(FAVORITES_WORKSPACE_MAX_WIDTH)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AdaptiveSplitLayout(
                split = true,
                modifier = Modifier.width(totalWidth).fillMaxHeight(),
                leftPaneWidth = resolveBiliFavoritesLeftWidth(window),
                leftPane = {
                    BiliFavDirectoryPane(
                        folders = folders,
                        loading = loadingFolders,
                        error = folderError,
                        selectedFolderId = selectedFolderId,
                        compact = window.heightCompact,
                        onSelectFolder = onSelectFolder,
                        onToviewClick = onToviewClick,
                        onRetry = { favoritesVm.load() },
                    )
                },
                rightPane = {
                    if (selectedFolderId == null) {
                        BiliFavoritesEmptyDetail(
                            loading = loadingFolders,
                            error = folderError,
                            hasFolders = folders.isNotEmpty(),
                            onRetry = { favoritesVm.load() },
                        )
                    } else {
                        BiliFavDetailPane(
                            folderId = selectedFolderId,
                            title = detailTitle,
                            count = detailCount,
                            loading = loading,
                            loadingMore = loadingMore,
                            error = error,
                            list = list,
                            hasMore = hasMore,
                            currentBvid = currentBvid,
                            isPlaying = isPlaying,
                            compact = window.heightCompact,
                            refreshToken = refreshToken,
                            onRefresh = { detailVm.load() },
                            onRetry = { detailVm.load() },
                            onLoadMore = { detailVm.loadMore() },
                            onItemClick = { onVideoClick(it.bvid) },
                        )
                    }
                },
                singlePane = {},
            )
        }
    }
}

/** B 站收藏目录左栏：稍后再看入口 + 默认收藏夹 + 我创建的收藏夹分区；选中高亮与本地收藏一致。 */
@Composable
internal fun BiliFavDirectoryPane(
    folders: List<BiliFavFolder>,
    loading: Boolean,
    error: String?,
    selectedFolderId: Long?,
    compact: Boolean,
    onSelectFolder: (BiliFavFolder) -> Unit,
    onToviewClick: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (loading && folders.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (error != null && folders.isEmpty()) {
        BiliErrorBox(message = error, onRetry = onRetry, modifier = modifier)
        return
    }
    val defaultFolder = folders.firstOrNull { it.isDefault }
    val createdFolders = folders.filterNot { it.isDefault }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp + MiniPlayerClearance),
    ) {
        item(key = "toview") {
            BiliDirectoryToviewRow(compact = compact, onClick = onToviewClick)
        }
        defaultFolder?.let { folder ->
            item(key = "default_header") {
                BiliDirectorySectionTitle("默认收藏夹", compact = compact)
            }
            item(key = "default_${folder.id}") {
                BiliDirectoryFolderRow(
                    folder = folder,
                    selected = selectedFolderId == folder.id,
                    compact = compact,
                    onClick = { onSelectFolder(folder) },
                )
            }
        }
        item(key = "created_header") {
            BiliDirectorySectionTitle("我创建的收藏夹", compact = compact)
        }
        if (createdFolders.isEmpty()) {
            item(key = "created_empty") {
                Text(
                    text = if (defaultFolder != null) "还没有创建其他收藏夹" else "暂无收藏夹",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        } else {
            items(createdFolders, key = { it.id }) { folder ->
                BiliDirectoryFolderRow(
                    folder = folder,
                    selected = selectedFolderId == folder.id,
                    compact = compact,
                    onClick = { onSelectFolder(folder) },
                )
            }
        }
        if (error != null) {
            item(key = "error_banner") {
                Text(
                    text = "刷新失败：$error",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BiliDirectorySectionTitle(text: String, compact: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 16.dp,
                top = if (compact) 10.dp else 18.dp,
                end = 16.dp,
                bottom = if (compact) 2.dp else 6.dp,
            ),
    )
}

@Composable
private fun BiliDirectoryToviewRow(compact: Boolean, onClick: () -> Unit) {
    DirectorySelectionRow(
        selected = false,
        compact = compact,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .width(if (compact) 32.dp else 48.dp)
                .aspectRatio(16f / 9f)
                .clip(TingBiliShapes.small)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.WatchLater,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(if (compact) 14.dp else 20.dp),
            )
        }
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "稍后再看",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "B站账号的稍后再看列表",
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

@Composable
private fun BiliDirectoryFolderRow(
    folder: BiliFavFolder,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    DirectorySelectionRow(
        selected = selected,
        compact = compact,
        onClick = onClick,
        selectableRole = Role.Tab,
    ) {
        BiliFolderCover(
            folder = folder,
            modifier = Modifier
                .width(if (compact) 32.dp else 48.dp)
                .aspectRatio(16f / 9f),
            iconSize = if (compact) 12.dp else 18.dp,
        )
        Spacer(Modifier.width(if (compact) 10.dp else 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = folder.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (folder.isDefault) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "默认",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${folder.count} 个视频",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** B 站收藏夹目录封面（16:9 列表缩略图；无封面用 Album 占位）。窄窗列表也复用它。 */
@Composable
internal fun BiliFolderCover(
    folder: BiliFavFolder,
    modifier: Modifier = Modifier,
    iconSize: Dp = 18.dp,
    shape: Shape = TingBiliShapes.small,
) {
    val imageFormat = LocalImageFormat.current
    Box(modifier = modifier.clip(shape), contentAlignment = Alignment.Center) {
        if (folder.cover.isBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(iconSize),
                )
            }
        } else {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = folder.cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

@Composable
private fun BiliFavoritesEmptyDetail(
    loading: Boolean,
    error: String?,
    hasFolders: Boolean,
    onRetry: () -> Unit,
) {
    when {
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        error != null && !hasFolders -> BiliErrorBox(message = error, onRetry = onRetry)
        else -> Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (hasFolders) "选择左侧收藏夹查看视频" else "暂无收藏夹",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * B 站收藏夹详情右栏：PaneHeader（收藏夹名 + 数量 + 刷新）+ 视频列表（L 复用 BiliVideoList，
 * H 紧凑 104×58 封面行）+ 分页加载更多 + 空/错/加载态；刷新通过 key 重置列表滚动回顶。
 */
@Composable
internal fun BiliFavDetailPane(
    folderId: Long,
    title: String,
    count: Int?,
    loading: Boolean,
    loadingMore: Boolean,
    error: String?,
    list: List<BiliSpaceVideo>,
    hasMore: Boolean,
    currentBvid: String?,
    isPlaying: Boolean,
    compact: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onItemClick: (BiliSpaceVideo) -> Unit,
    modifier: Modifier = Modifier,
    refreshToken: Int = 0,
) {
    var refreshKey by remember(folderId) { mutableIntStateOf(0) }
    val paneTitle = remember(title, count) {
        val base = title.ifBlank { "收藏夹" }
        if (count != null) "$base · $count 个视频" else base
    }
    Column(modifier = modifier.fillMaxSize()) {
        PaneHeader(
            title = paneTitle,
            compact = compact,
            trailing = {
                IconButton(
                    onClick = {
                        refreshKey += 1
                        onRefresh()
                    },
                    enabled = !loading,
                    modifier = Modifier.requiredWidth(48.dp).requiredHeight(48.dp),
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新")
                }
            },
        )
        // 已有列表时刷新/翻页失败：行内提示 + 重试，不清空当前列表
        if (error != null && list.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) { Text("重试") }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                loading && list.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                error != null && list.isEmpty() -> BiliErrorBox(
                    message = error,
                    onRetry = onRetry,
                )

                else -> key(folderId, refreshToken, refreshKey) {
                    if (compact) {
                        BiliCompactVideoList(
                            list = list,
                            hasMore = hasMore,
                            loadingMore = loadingMore,
                            onLoadMore = onLoadMore,
                            onItemClick = onItemClick,
                            currentBvid = currentBvid,
                            isPlaying = isPlaying,
                        )
                    } else {
                        BiliVideoList(
                            list = list,
                            hasMore = hasMore,
                            loadingMore = loadingMore,
                            onLoadMore = onLoadMore,
                            onItemClick = onItemClick,
                            emptyText = "该收藏夹暂无视频",
                            currentBvid = currentBvid,
                            isPlaying = isPlaying,
                        )
                    }
                }
            }
        }
    }
}

/** H 矮窗紧凑视频列表（104×58 封面，复用同套当前播放高亮/分页/定位当前语义）。 */
@Composable
private fun BiliCompactVideoList(
    list: List<BiliSpaceVideo>,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    onItemClick: (BiliSpaceVideo) -> Unit,
    currentBvid: String?,
    isPlaying: Boolean,
) {
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("该收藏夹暂无视频", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val itemKeys = remember(list) { biliVideoItemKeys(list) }
    val currentIndex = remember(list, currentBvid) {
        list.indexOfFirst { currentBvid != null && it.bvid == currentBvid }
    }
    val currentVisible by remember(listState, currentIndex) {
        derivedStateOf {
            if (currentIndex < 0) return@derivedStateOf true
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 8.dp,
                end = 12.dp,
                bottom = 12.dp + MiniPlayerClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(
                list,
                key = { index, _ -> itemKeys[index] },
                contentType = { _, _ -> "video" },
            ) { _, item ->
                BiliCompactVideoRow(
                    item = item,
                    onClick = { if (item.playable) onItemClick(item) },
                    isCurrent = currentBvid != null && item.bvid == currentBvid,
                    isPlaying = isPlaying,
                )
            }
            if (hasMore) {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (loadingMore) CircularProgressIndicator(Modifier.size(24.dp))
                        else TextButton(onClick = onLoadMore) { Text("加载更多") }
                    }
                }
            }
        }
        if (currentIndex >= 0 && !currentVisible) {
            TingBiliLocateCurrentButtonOverlay(
                onClick = { scope.launch { listState.scrollToItemCentered(currentIndex) } },
            )
        }
    }
}

@Composable
private fun BiliCompactVideoRow(
    item: BiliSpaceVideo,
    onClick: () -> Unit,
    isCurrent: Boolean,
    isPlaying: Boolean,
) {
    val imageFormat = LocalImageFormat.current
    val containerColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isCurrent) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        onClick = onClick,
        enabled = item.playable,
        shape = TingBiliShapes.medium,
        modifier = Modifier.fillMaxWidth().alpha(if (item.playable) 1f else 0.55f),
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor,
        ),
        border = if (isCurrent) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(104.dp)
                    .aspectRatio(16f / 9f)
                    .clip(TingBiliShapes.medium),
            ) {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = item.cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                if (isCurrent) {
                    TingBiliPlayingChip(
                        isPlaying = isPlaying,
                        modifier = Modifier.align(Alignment.BottomStart).padding(3.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = buildString {
                        if (item.upper.isNotBlank()) append(item.upper)
                        append(" · ")
                        append(formatSpaceDuration(item.durationSec))
                        if (!item.playable && item.tag.isNotBlank()) append(" · ").append(item.tag)
                        if (!item.playable && item.tag.isBlank()) append(" · 非视频")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
