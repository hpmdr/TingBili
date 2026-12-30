package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/**
 * 收藏夹详情页（独立路由 `FavoriteFolderRoute(folderId)`）：
 * - Expanded 档（窗口宽 ≥840dp，fontScale ≤1.3）：内容区单列详情（导航轨左侧恒显；顶栏返回+文件夹名；
 *   复用 [FavoriteFolderPane]：H 紧凑 64dp 头 / L·XL 120dp 头，居中封顶 900dp）；
 * - S/M 与 Expanded 2x：保持现行单列详情（横幅 + 通栏播放主按钮 + 集列表 + 定位当前）。
 */
@Composable
fun FavoriteFolderScreen(
    onBack: () -> Unit,
    onPlayNavigate: () -> Unit = {},
    vm: FavoriteFolderViewModel = hiltViewModel(),
) {
    val window = LocalWindowLayout.current
    if (window.widthClass == WindowWidthClass.Expanded && window.allowsTextSplit) {
        FavoriteFolderExpandedScreen(
            window = window,
            onBack = onBack,
            onPlayNavigate = onPlayNavigate,
            folderVm = vm,
        )
    } else {
        FavoriteFolderSingleScreen(
            window = window,
            onBack = onBack,
            onPlayNavigate = onPlayNavigate,
            folderVm = vm,
        )
    }
}

/** Expanded 档单列详情：顶栏返回+文件夹名（更多入口留在 pane header），内容居中封顶 900dp。 */
@Composable
private fun FavoriteFolderExpandedScreen(
    window: AppWindowLayout,
    onBack: () -> Unit,
    onPlayNavigate: () -> Unit,
    folderVm: FavoriteFolderViewModel,
    // 仅 Expanded 分支按需实例化（用于删除自建夹后回退默认夹 id）；S/M/2x 不创建该 VM
    favoritesVm: FavoritesViewModel = hiltViewModel(),
) {
    val folderContent by folderVm.content.collectAsStateWithLifecycle()
    val folder = folderContent.folder
    val tracks = folderContent.tracks
    val message by folderVm.message.collectAsStateWithLifecycle()
    val startingPlay by folderVm.startingPlay.collectAsStateWithLifecycle()
    val pendingIndex by folderVm.pendingIndex.collectAsStateWithLifecycle()
    val focus by folderVm.focus.collectAsStateWithLifecycle()
    val historyPoint by folderVm.historyPoint.collectAsStateWithLifecycle()
    val folders by favoritesVm.folders.collectAsStateWithLifecycle()
    val defaultFolderId = folders.firstOrNull { it.folder.isDefault }?.folder?.id
    val expectedFolderId = folderVm.folderId

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            folderVm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = folder?.name ?: "收藏夹",
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                )
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    FavoriteFolderPane(
                        expectedFolderId = expectedFolderId,
                        folder = folder,
                        tracks = tracks,
                        startingPlay = startingPlay,
                        pendingIndex = pendingIndex,
                        focus = focus,
                        historyPoint = historyPoint,
                        playingState = folderVm.playingTrack,
                        progressState = folderVm.progress,
                        compact = window.heightCompact,
                        onPlayAll = { index ->
                            folderVm.playAll(index)
                            onPlayNavigate()
                        },
                        onPlayTrack = { index ->
                            folderVm.playAt(index)
                            onPlayNavigate()
                        },
                        onRequestRemove = { folderVm.removeTarget = it },
                        onRequestRename = { target ->
                            folderVm.renameDraft = target.name
                            folderVm.showRename = true
                        },
                        onRequestDelete = { folderVm.showDelete = true },
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = FAVORITES_DETAIL_MAX_WIDTH)
                            .fillMaxWidth(),
                    )
                }
            }
        }

        FavoriteFolderDialogs(
            vm = folderVm,
            folder = folder,
            onDeleted = {
                if (defaultFolderId != null && defaultFolderId != folderVm.folderId) {
                    folderVm.openFolder(defaultFolderId)
                } else {
                    onBack()
                }
            },
        )
    }
}

/** 窄窗单列详情（S/M 或 2x 回退）：240/200dp 主题横幅 + 通栏主按钮 + 集列表 + 定位当前。 */
@Composable
private fun FavoriteFolderSingleScreen(
    window: AppWindowLayout,
    onBack: () -> Unit,
    onPlayNavigate: () -> Unit,
    folderVm: FavoriteFolderViewModel,
) {
    val folderContent by folderVm.content.collectAsStateWithLifecycle()
    val folder = folderContent.folder
    val tracks = folderContent.tracks
    val message by folderVm.message.collectAsStateWithLifecycle()
    val startingPlay by folderVm.startingPlay.collectAsStateWithLifecycle()
    val pendingIndex by folderVm.pendingIndex.collectAsStateWithLifecycle()
    val focus by folderVm.focus.collectAsStateWithLifecycle()
    val historyPoint by folderVm.historyPoint.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()
    val locateScope = rememberCoroutineScope()
    // 定位按钮：列表区出现且当前行不在屏内才显示，与播放页章节行一致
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
    // 显隐判定放进 derivedStateOf：firstVisibleItemIndex 在组合期直读会让滑动时
    // 每一次首项变化都触发整页重组，与详情页同款写法
    val listAtHeader by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex >= 2 }
    }
    val showLocateCurrent = focusIndex != null && tracks.size > 1 &&
        listAtHeader && !currentRowVisible

    var showMenu by remember { mutableStateOf(false) }

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            folderVm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    val isDefault = folder?.isDefault == true

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val bannerHeight = resolveFavoriteFolderBannerHeight(window, maxHeight)
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = folder?.name ?: "收藏夹",
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                    actions = {
                        if (folder != null && !isDefault) {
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
                                            folderVm.renameDraft = folder?.name.orEmpty()
                                            folderVm.showRename = true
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
                                            folderVm.showDelete = true
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            },
        ) { padding ->
            val current = folder
            if (current == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                return@TingBiliScaffold
            }

            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxHeight().centeredContentWidth(TingBiliDimens.readingMaxWidth),
                    contentPadding = PaddingValues(bottom = 24.dp + MiniPlayerClearance),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item(key = "header") {
                        FavoriteFolderBanner(
                            folder = current,
                            tracks = tracks,
                            height = bannerHeight,
                        )
                    }
                    item(key = "play") {
                        FavoriteFolderPlayButton(
                            focus = focus,
                            historyPoint = historyPoint,
                            startingPlay = startingPlay,
                            enabled = tracks.isNotEmpty() && !startingPlay,
                            onClick = {
                                folderVm.playAll(focus?.index ?: historyPoint?.index ?: 0)
                                onPlayNavigate()
                            },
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
                                isDefault = current.isDefault,
                                compact = window.heightCompact,
                            )
                        }
                    } else {
                        itemsIndexed(
                            tracks,
                            key = { _, entity -> "${entity.folderId}:${entity.bvid}:${entity.cid}" },
                        ) { index, entity ->
                            // 横向留白与播放页章节列表一致，让当前行卡片有完整边框空间
                            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                                FavoriteTrackRow(
                                    index = index,
                                    entity = entity,
                                    focused = focus?.index == index,
                                    isPending = startingPlay && pendingIndex == index,
                                    playingState = folderVm.playingTrack,
                                    progressState = folderVm.progress,
                                    // 历史落点行只在无当前行时强调（一个列表只标一项），与按钮「继续播放 第N集」同源
                                    emphasized = focus == null && historyPoint?.index == index,
                                    historyPositionMs = if (focus == null && historyPoint?.index == index) {
                                        historyPoint?.positionMs
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        folderVm.playAt(index)
                                        onPlayNavigate()
                                    },
                                    onDelete = { folderVm.removeTarget = entity },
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
                        contentMaxWidth = TingBiliDimens.readingMaxWidth,
                    )
                }
            }
        }

        FavoriteFolderDialogs(
            vm = folderVm,
            folder = folder,
            onDeleted = onBack,
        )
    }
}

/**
 * 窄窗横幅头（S 240dp / M 200dp）：
 * 有封面用封面 + `surface` 渐变罩，无封面用 `primaryContainer → surface` 渐变 + 唱片占位，
 * 不写死品牌粉；标题 `titleLarge`，N 集 · 默认/自建 · 日期 `bodySmall`。
 */
@Composable
private fun FavoriteFolderBanner(
    folder: FavoriteFolderEntity,
    tracks: List<FavoriteTrackEntity>,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val imageFormat = LocalImageFormat.current
    val cover = remember(tracks) { tracks.firstOrNull { it.cover.isNotBlank() }?.cover }
    val surface = MaterialTheme.colorScheme.surface
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .height(height)
            .clip(TingBiliShapes.xLarge),
    ) {
        if (cover.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(MaterialTheme.colorScheme.primaryContainer, surface)
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(TingBiliShapes.full)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (folder.isDefault) Icons.Default.Favorite else Icons.Default.Album,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp),
                    )
                }
            }
        } else {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.5f to surface.copy(alpha = 0.55f),
                            1f to surface,
                        )
                    )
            )
        }
        Column(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
        ) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${tracks.size} 集 · " +
                    (if (folder.isDefault) "默认收藏夹" else "自建收藏夹") +
                    " · " + formatDate(folder.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
