package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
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
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.util.BiliOpenResult
import cn.debubu.tingbili.core.ui.util.openInBiliApp
import cn.debubu.tingbili.core.ui.component.FavoriteFolderMultiPickerSheet
import cn.debubu.tingbili.core.ui.component.FavoriteFolderOption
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
    val message by viewModel.message.collectAsStateWithLifecycle()
    val startingPlay by viewModel.startingPlay.collectAsStateWithLifecycle()
    val pendingIndex by viewModel.pendingIndex.collectAsStateWithLifecycle()
    val focus by viewModel.focus.collectAsStateWithLifecycle()
    val playingTrack by viewModel.playingTrack.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var showCommentsMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // 打开页面不自动定位续播项；点了"继续播放"再滚过去（收藏详情同理）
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
                            onClick = { showCommentsMenu = true },
                            enabled = loadedVideo != null,
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = showCommentsMenu,
                            onDismissRequest = { showCommentsMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("查看 BV 评论") },
                                onClick = {
                                    showCommentsMenu = false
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
                                    showCommentsMenu = false
                                    val video = loadedVideo ?: return@DropdownMenuItem
                                    // 拉起官方 B 站到本 BV 详情页（P1）；未安装回退浏览器，再失败给提示
                                    when (openInBiliApp(context, video.bvid)) {
                                        BiliOpenResult.APP -> Unit
                                        BiliOpenResult.BROWSER -> TingBiliMessageBus.show("B 站未安装，已在浏览器打开")
                                        BiliOpenResult.FAILED -> TingBiliMessageBus.show("无法打开 B 站或浏览器")
                                    }
                                },
                            )
                        }
                    }
                }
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
                        isFavorited = isFavorited,
                        startingPlay = startingPlay,
                        pendingIndex = pendingIndex,
                        focus = focus,
                        playingTrack = playingTrack,
                        progress = progress,
                        related = related,
                        selectedTab = selectedTab,
                        onTabSelected = { selectedTab = it },
                        onEnsureRelated = { viewModel.ensureRelatedLoaded() },
                        listState = listState,
                        onVideoClick = onVideoClick,
                        onUpClick = onUpClick,
                        onRetryRelated = { viewModel.loadRelated() },
                        onPlayAll = {
                            selectedTab = 0
                            viewModel.play(s.tracks, focus?.index ?: 0)
                            scrollFocusIntoView()
                            onPlayNavigate()
                        },
                        onToggleFavorite = { viewModel.toggleFavorite() },
                        onLongPressFavorite = { showFolderPicker = true },
                        onPlayPage = { idx -> viewModel.play(s.tracks, idx); onPlayNavigate() }
                    )
                }
            }
        }
    }

    val current = state as? DetailUiState.Success
    if (showFolderPicker && current != null) {
        FavoriteFolderMultiPickerSheet(
            title = "收藏到收藏夹",
            subtitle = current.video.title,
            tracks = current.tracks,
            folders = folders.map { FavoriteFolderOption(it.id, it.name, it.isDefault) },
            onDismiss = { showFolderPicker = false },
            onConfirm = { tracks, folderIds ->
                viewModel.addTracksToFolders(folderIds, tracks)
                showFolderPicker = false
            },
            onCreateFolder = { name, tracks ->
                viewModel.createFolderAndAdd(name, tracks)
                showFolderPicker = false
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailContent(
    video: ViewData,
    tracks: List<Track>,
    isFavorited: Boolean,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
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
    onRetryRelated: () -> Unit
) {
    val imageFormat = LocalImageFormat.current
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
    // TabRow 吸顶 header 在整列里的下标：封面/标题/UP/统计/按钮 5 个固定项，有简介再 +1
    val tabHeaderIndex = if (video.desc.isNotBlank()) 6 else 5
    fun selectTab(index: Int) {
        onTabSelected(index)
        tabScope.launch { listState.scrollToItem(tabHeaderIndex) }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        // 底部留出悬浮 mini 的高度，最后一项不会被盖住
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            bottom = cn.debubu.tingbili.core.ui.MiniPlayerClearance
        )
    ) {
        item {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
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
                AsyncImage(
                    model = video.owner?.face
                        ?.takeIf { it.isNotBlank() }
                        ?.biliImage(BiliImageVariant.Avatar, imageFormat),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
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
                        // 有播放记录就是"继续"，并写明会从哪个分P接上
                        Text("继续播放 P${focus.index + 1}")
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
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(
                            if (focused) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else Color.Transparent
                        )
                        .clickable(enabled = !isPending) { onPlayPage(idx) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPending) {
                        Box(modifier = Modifier.width(32.dp), contentAlignment = Alignment.CenterStart) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        }
                    } else {
                        Text(
                            text = "P${idx + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
                            color = if (focused) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(32.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = t.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        // 一个列表只标一项：正在播的给实时进度，否则给"上次听到"。
                        // 其余分P 不显示进度——挂好几个"上次听到"既没意义也误导。
                        if (focused) {
                            if (playing != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text(
                                        text = "正在播放 ${playedProgressLabel(null, playing.positionMs, t.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                }
                            } else {
                                played?.let {
                                    Text(
                                        text = "上次听到 ${playedProgressLabel(null, it.positionMs, t.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Text(text = formatDuration(t.durationMs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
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
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier.width(120.dp).height(68.dp).clip(RoundedCornerShape(10.dp)),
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
