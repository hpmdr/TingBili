package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import cn.debubu.tingbili.core.ui.headerOffsetOf
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.util.BiliOpenResult
import cn.debubu.tingbili.core.ui.util.openInBiliApp
import cn.debubu.tingbili.core.ui.component.FavoriteFolderMultiPickerSheet
import cn.debubu.tingbili.core.ui.component.FavoriteFolderOption
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliTrackRow
import androidx.compose.runtime.derivedStateOf
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.playedProgressLabel
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.ViewData
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    onBack: () -> Unit = {},
    onPlayNavigate: () -> Unit = {},
    onVideoClick: (String) -> Unit = {},
    onUpClick: (Long) -> Unit = {},
    onCommentsClick: (CommentTarget) -> Unit = {},
    viewModel: DetailViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isFavorited by viewModel.isFavorited.collectAsStateWithLifecycle()
    val favorite by viewModel.favorite.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val startingPlay by viewModel.startingPlay.collectAsStateWithLifecycle()
    val pendingIndex by viewModel.pendingIndex.collectAsStateWithLifecycle()
    val focus by viewModel.focus.collectAsStateWithLifecycle()
    val historyPoint by viewModel.historyPoint.collectAsStateWithLifecycle()
    val playingTrack by viewModel.playingTrack.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val selectedTab = viewModel.selectedTab
    val showFolderPicker = viewModel.showFolderPicker
    val showCommentsMenu = viewModel.showCommentsMenu
    val showCancelFavorite = viewModel.showCancelFavorite
    val listState = rememberLazyListState()

    // 打开页面不自动定位续播项；点了"继续播放"再滚过去
    val scope = rememberCoroutineScope()
    val trackCount = (state as? DetailUiState.Success)?.tracks?.size ?: 0
    // 评论区入口要 aid/标题/UP：详情没加载完就先禁用菜单，不让用户点进一个空页面
    val loadedVideo = (state as? DetailUiState.Success)?.video
    fun scrollFocusIntoView() {
        val target = focus?.index ?: return
        if (trackCount <= 1) return
        val header = listState.headerOffsetOf(trackCount, trailingItems = 1) // 末尾还有一个 Spacer item
        if (header <= 0) return
        scope.launch { listState.scrollToItemCentered(header + target) }
    }
    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            viewModel.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "视频详情",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    // 菜单项：查看 BV 评论 / 打开官方客户端。后续要加"复制链接/分享"等直接往这里塞
                    Box {
                        IconButton(
                            onClick = { viewModel.showCommentsMenu = true },
                            enabled = loadedVideo != null,
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = showCommentsMenu,
                            onDismissRequest = { viewModel.showCommentsMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("刷新") },
                                enabled = loadedVideo != null && !refreshing,
                                onClick = {
                                    viewModel.showCommentsMenu = false
                                    viewModel.refresh()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("查看 BV 评论") },
                                // 缓存兜底态没有 aid：禁用而不是点进空评论页
                                enabled = (loadedVideo?.aid ?: 0L) > 0L,
                                onClick = {
                                    viewModel.showCommentsMenu = false
                                    val video = loadedVideo ?: return@DropdownMenuItem
                                    onCommentsClick(
                                        CommentTarget(
                                            bvid = video.bvid,
                                            aid = video.aid,
                                            title = video.title,
                                            upMid = video.owner?.mid ?: 0L,
                                        )
                                    )
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("打开官方客户端") },
                                onClick = {
                                    viewModel.showCommentsMenu = false
                                    val video = loadedVideo ?: return@DropdownMenuItem
                                    // 拉起官方 B 站到本 BV 详情页（P1）；未安装回退浏览器，再失败给提示
                                    when (openInBiliApp(context, video.bvid)) {
                                        BiliOpenResult.APP -> Unit
                                        BiliOpenResult.BROWSER -> TingBiliMessageBus.show("B 站未安装，已在浏览器打开")
                                        BiliOpenResult.FAILED -> TingBiliMessageBus.show("无法打开 B 站或浏览器")
                                    }
                                },
                            )
                            if (isFavorited) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "取消收藏",
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        viewModel.showCommentsMenu = false
                                        viewModel.showCancelFavorite = true
                                    },
                                )
                            }
                        }
                    }
                },
                compactScrollAway = false,
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (val s = state) {
                is DetailUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is DetailUiState.Error -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("加载失败：${s.message}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { viewModel.load() }) { Text("重试") }
                    }
                }
                is DetailUiState.Success -> {
                    DetailContent(
                        video = s.video,
                        tracks = s.tracks,
                        refreshError = s.refreshError,
                        refreshing = refreshing,
                        lastSyncedAt = favorite?.lastSyncedAt,
                        isFavorited = isFavorited,
                        startingPlay = startingPlay,
                        pendingIndex = pendingIndex,
                        focus = focus,
                        historyPoint = historyPoint,
                        playingTrack = playingTrack,
                        progress = progress,
                        related = related,
                        selectedTab = selectedTab,
                        onTabSelected = { viewModel.selectedTab = it },
                        onEnsureRelated = { viewModel.ensureRelatedLoaded() },
                        listState = listState,
                        onVideoClick = onVideoClick,
                        onUpClick = onUpClick,
                        onRetryRelated = { viewModel.loadRelated() },
                        onPlayAll = {
                            viewModel.selectedTab = 0
                            viewModel.play(s.tracks, focus?.index ?: historyPoint?.index ?: 0)
                            scrollFocusIntoView()
                            onPlayNavigate()
                        },
                        onRetryRefresh = { viewModel.refresh() },
                        // 已收藏时收藏按钮也走确认取消，避免误触直接删整本缓存
                        onToggleFavorite = {
                            if (isFavorited) viewModel.showCancelFavorite = true else viewModel.toggleFavorite()
                        },
                        onLongPressFavorite = { viewModel.openFolderPicker(s.tracks) },
                        onPlayPage = { idx -> viewModel.play(s.tracks, idx); onPlayNavigate() },
                        onLocateCurrent = { scrollFocusIntoView() }
                    )
                }
            }
        }
    }

    val current = state as? DetailUiState.Success
    if (showCancelFavorite) {
        TingBiliConfirmDialog(
            title = "取消 BV 收藏？",
            text = "将删除「${current?.video?.title ?: viewModel.bvid}」及其本地缓存内容。",
            confirmLabel = "取消收藏",
            destructive = true,
            onConfirm = {
                viewModel.showCancelFavorite = false
                viewModel.removeFavorite(onBack)
            },
            onDismiss = { viewModel.showCancelFavorite = false },
        )
    }
    if (showFolderPicker && current != null) {
        // 竖屏二级页底部有悬浮 mini 条（壳层 z 序高于页内浮层），给浮层让出底部高度避免操作按钮被盖住；
        // 矮窗（横屏/分屏）壳层不显示 mini 条，不需要留白
        val compactHeight = LocalCompactHeight.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (compactHeight) 0.dp else cn.debubu.tingbili.core.ui.MiniPlayerClearance),
        ) {
            FavoriteFolderMultiPickerSheet(
                title = "收藏到收藏夹",
                subtitle = current.video.title,
                tracks = current.tracks,
                folders = folders.map { FavoriteFolderOption(it.id, it.name, it.isDefault) },
                selectedTrackKeys = viewModel.pickerSelectedTrackKeys,
                onSelectedTrackKeysChange = { viewModel.pickerSelectedTrackKeys = it },
                selectedFolderIds = viewModel.pickerSelectedFolderIds,
                onSelectedFolderIdsChange = { viewModel.pickerSelectedFolderIds = it },
                showCreate = viewModel.pickerShowCreate,
                onShowCreateChange = { show ->
                    if (show) viewModel.pickerNewFolderName = ""
                    viewModel.pickerShowCreate = show
                },
                newFolderName = viewModel.pickerNewFolderName,
                onNewFolderNameChange = { viewModel.pickerNewFolderName = it },
                onDismiss = { viewModel.closeFolderPicker() },
                onConfirm = { tracks, folderIds ->
                    viewModel.addTracksToFolders(folderIds, tracks)
                    viewModel.closeFolderPicker()
                },
                onCreateFolder = { name, tracks ->
                    viewModel.createFolderAndAdd(name, tracks)
                    viewModel.closeFolderPicker()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailContent(
    video: ViewData,
    tracks: List<Track>,
    refreshError: BvRefreshFailure?,
    refreshing: Boolean,
    lastSyncedAt: Long?,
    isFavorited: Boolean,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    playingTrack: PlayingTrack?,
    progress: Map<String, HistoryEntity>,
    related: RelatedUiState,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onEnsureRelated: () -> Unit,
    listState: LazyListState,
    onPlayAll: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLongPressFavorite: () -> Unit,
    onPlayPage: (Int) -> Unit,
    onVideoClick: (String) -> Unit,
    onUpClick: (Long) -> Unit,
    onRetryRelated: () -> Unit,
    onRetryRefresh: () -> Unit,
    onLocateCurrent: () -> Unit
) {
    val imageFormat = LocalImageFormat.current
    val compactHeight = LocalCompactHeight.current
    // 头部重活只随 video 变：progress 每秒推，组合内 SDF/format 每秒跑纯属浪费
    val coverUrl = remember(video.pic, imageFormat) {
        video.pic.takeIf { it.isNotBlank() }?.biliImage(BiliImageVariant.LargeCover, imageFormat)
    }
    val subLine = remember(video.tname, video.pubdate) {
        buildString {
            if (video.tname.isNotBlank()) append(video.tname)
            if (video.pubdate > 0) {
                if (isNotEmpty()) append(" · ")
                append(formatDate(video.pubdate * 1000))
            }
        }
    }
    val statLine = remember(video.stat) {
        buildString {
            val stat = video.stat
            append("${formatCount(stat?.view ?: 0)} 播放")
            if ((stat?.danmaku ?: 0) > 0) append(" · ${formatCount(stat!!.danmaku)} 弹幕")
            if ((stat?.like ?: 0) > 0) append(" · ${formatCount(stat!!.like)} 点赞")
            if ((stat?.coin ?: 0) > 0) append(" · ${formatCount(stat!!.coin)} 投币")
            if ((stat?.favorite ?: 0) > 0) append(" · ${formatCount(stat!!.favorite)} 收藏")
        }
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) onEnsureRelated()
    }
    val tabScope = rememberCoroutineScope()
    // TabRow 吸顶 header 在整列里的下标：封面/标题/UP/统计/按钮按实际出现项数算
    //（刷新条已改浮层、不占列表项，不再计入）
    val tabHeaderIndex = 3 +
        (if (refreshError != null) 1 else 0) +
        (if (video.stat != null) 1 else 0) +
        1 +
        (if (video.desc.isNotBlank()) 1 else 0)
    fun selectTab(index: Int) {
        onTabSelected(index)
        tabScope.launch { listState.scrollToItem(tabHeaderIndex) }
    }
    // 定位按钮：列表区出现（吸顶 Tab 到顶）且当前行不在屏内才显示，与播放页章节行一致
    val focusIndex = focus?.index
    val currentRowVisible by remember(listState, focusIndex, tracks.size, selectedTab) {
        derivedStateOf {
            val idx = focusIndex
            if (idx == null || selectedTab != 0 || tracks.size <= 1) return@derivedStateOf true
            val info = listState.layoutInfo
            val header = (info.totalItemsCount - tracks.size - 1).coerceAtLeast(0)
            val item = info.visibleItemsInfo.firstOrNull { it.index == header + idx }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    // 显隐判定放进 derivedStateOf：firstVisibleItemIndex 在组合期直读会让滑动时的
    // 每一次首项变化都触发整页（列表 DSL 所在函数）重组，播放页章节行同款写法
    val listAtHeader by remember(listState, tabHeaderIndex) {
        derivedStateOf { listState.firstVisibleItemIndex >= tabHeaderIndex }
    }
    val showLocateCurrent = selectedTab == 0 && focusIndex != null && tracks.size > 1 &&
        listAtHeader && !currentRowVisible
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // 定位按钮与 840dp 居中内容列右缘对齐，而不是贴整屏右边
    val contentSideInset = ((maxWidth - 840.dp) / 2).coerceAtLeast(0.dp)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxHeight().centeredContentWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        // 底部留出悬浮 mini 的高度，最后一项不会被盖住
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance
        )
    ) {
        // 刷新指示改浮层（下方 Box 顶对齐），不再插入列表项：插项会把整列顶下去、
        // 结束时再弹回，是缓存→网络两段渲染时页面跳动的主因
        refreshError?.let { failure ->
            item {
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
                Spacer(Modifier.height(12.dp))
            }
        }
        item {
            if (compactHeight) {
                // 矮窗（手机横屏）：封面封顶 124dp 居中，首屏能同时看到标题/操作按钮
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = coverUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .height(124.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            } else {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        item {
            Spacer(Modifier.height(10.dp))
            val upMid = video.owner?.mid ?: 0L
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = upMid > 0) { onUpClick(upMid) }
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                // 缓存快照没存头像：空白显占位圆，避免 AsyncImage 空模型留白塌陷
                val faceUrl = video.owner?.face?.takeIf { it.isNotBlank() }
                    ?.biliImage(BiliImageVariant.Avatar, imageFormat)
                if (faceUrl != null) {
                    AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = faceUrl,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "UP: ${video.owner?.name.orEmpty()}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (upMid > 0) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "进入 UP 主主页",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = subLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        // 缓存兜底态 stat 为 null：整行统计隐藏，而不是显示一排 0
        if (video.stat != null) {
            item {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = statLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        item {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlayAll,
                    enabled = !startingPlay,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors()
                ) {
                    if (startingPlay) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("准备中…")
                    } else if (focus != null) {
                        // 队列来源是本 BV：正在播就写「正在播放」，暂停在这一集就写「继续播放」
                        Text(if (focus.isPlaying) "正在播放 P${focus.index + 1}" else "继续播放 P${focus.index + 1}")
                    } else if (historyPoint != null) {
                        // 非当前来源但本 BV 有播放记录：从历史落点那一集接着播（位置由播放器按来源行恢复）
                        Text("继续播放 P${historyPoint.index + 1}")
                    } else {
                        Text(if (tracks.size > 1) "播放全部 (${tracks.size}P)" else "播放")
                    }
                }
                FavoriteBvButton(
                    isFavorited = isFavorited,
                    onToggle = onToggleFavorite,
                    onLongPress = onLongPressFavorite,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "长按收藏可挑选分P加入收藏夹",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (video.desc.isNotBlank()) {
            item {
                Spacer(Modifier.height(14.dp))
                Text(text = "简介", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(text = video.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        stickyHeader {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                // M3 的 Tab 默认未选中色 == 选中色（只靠下划线区分），整行 contentColor 又是 primary，
                // 不显式指定就会两个 Tab 都是强调色
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectTab(0) },
                    text = { Text("分P ${tracks.size}") },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectTab(1) },
                    text = { Text("相关推荐") },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (selectedTab == 0) {
            itemsIndexed(tracks, key = { _, t -> "${t.bvid}:${t.cid}" }) { idx, t ->
                val isPending = startingPlay && pendingIndex == idx
                val focused = focus?.index == idx
                val playing = playingTrack?.takeIf { it.key == "${t.bvid}:${t.cid}" }
                val played = progress["${t.bvid}:${t.cid}"]
                // 历史落点行只在无当前行时强调（一个列表只标一项），与按钮「继续播放 Pxx」同源
                val emphasized = focus == null && historyPoint?.index == idx
                val historyPositionMs = if (emphasized) historyPoint?.positionMs else null
                // 一个列表只标一项：正在播的给实时进度，否则给"上次听到"；当前行样式与播放页章节列表统一
                TingBiliTrackRow(
                    slotText = (idx + 1).toString(),
                    title = t.title,
                    selected = focused,
                    emphasized = emphasized,
                    isPlaying = playing?.isPlaying == true,
                    progressLabel = if (focused) {
                        if (playing?.isPlaying == true) {
                            "正在播放 ${playedProgressLabel(null, playing.positionMs, t.durationMs)}"
                        } else {
                            played?.let { "上次听到 ${playedProgressLabel(null, it.positionMs, t.durationMs)}" }
                        }
                    } else if (emphasized) {
                        historyPositionMs?.let { "上次听到 ${playedProgressLabel(null, it, t.durationMs)}" }
                    } else null,
                    durationMs = t.durationMs,
                    isPending = isPending,
                    onClick = { onPlayPage(idx) },
                )
            }
        } else {
            when (val r = related) {
            // Idle 只在“Tab 已选中但加载回调还没跑”的一帧出现，与 Loading 同样展示转圈
            is RelatedUiState.Idle,
            is RelatedUiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    }
                }
            }
            is RelatedUiState.Error -> {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "相关推荐加载失败：${r.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onRetryRelated) { Text("重试") }
                    }
                }
            }
            is RelatedUiState.Success -> {
                if (r.tracks.isEmpty()) {
                    item {
                        Text(
                            text = "暂无相关推荐",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(r.tracks, key = { it.bvid }) { t ->
                        RelatedRow(track = t, onClick = { onVideoClick(t.bvid) })
                    }
                }
            }
        }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    // 刷新中：顶部浮层细条盖在内容上，不占布局、不顶动列表（缓存秒开时整列位置稳定）
    if (refreshing) {
        LinearProgressIndicator(
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
        )
    }
    if (showLocateCurrent) {
        TingBiliLocateCurrentButton(
            onClick = { onLocateCurrent() },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = contentSideInset + 16.dp,
                    bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance + 12.dp,
                ),
        )
    }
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
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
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
                .heightIn(min = 40.dp)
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
                maxLines = 1,
            )
        }
    }
}

/** 相关推荐行：复用搜索页行样式（封面 + 时长角标 + 标题 + UP/分P数），点击进新详情 */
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
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)
    ) {
        Box {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            if (durationText != null) {
                Text(
                    text = durationText,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                        .background(Color(0x99000000), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // 最小高度：200% 字体下标题两行会更高，固定 68dp 会裁切（REVIEW_REPORT H-05）
    Column(modifier = Modifier.weight(1f).heightIn(min = 68.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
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
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatCount(n: Long): String = when {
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

private fun formatDate(epochMs: Long): String = try {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FORMATTER)
} catch (_: Exception) { "$epochMs" }

private val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatDateTime(epochMs: Long): String = try {
    Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDateTime().format(DATE_TIME_FORMATTER)
} catch (_: Exception) { "$epochMs" }
