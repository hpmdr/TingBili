package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.component.FavoriteFolderMultiPickerSheet
import cn.debubu.tingbili.core.ui.component.FavoriteFolderOption
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.headerOffsetOf
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.util.BiliOpenResult
import cn.debubu.tingbili.core.ui.util.openInBiliApp
import kotlinx.coroutines.launch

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
    val hasCurrentTrack by viewModel.hasCurrentTrack.collectAsStateWithLifecycle()
    val related by viewModel.related.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val selectedTab = viewModel.selectedTab
    val showFolderPicker = viewModel.showFolderPicker
    val showCommentsMenu = viewModel.showCommentsMenu
    val showCancelFavorite = viewModel.showCancelFavorite
    val showFavoriteConfirm = viewModel.showFavoriteConfirm
    val context = LocalContext.current

    // 窗口/容器尺寸单点由壳层 LocalWindowLayout 下发：视频详情按 §7-3 始终可双栏（H 2x 也保留，
    // 靠左栏压缩次要信息/可滚维持可读）；常规高度首帧未测量时跟随壳层保守 Single，测得内容宽后再切双栏。
    val panePolicy = resolveDetailPanePolicy(LocalWindowLayout.current)
    val split = panePolicy != PanePolicy.Single

    // 单列与双栏各自独立的滚动位置（rememberLazyListState 内部可保存，跨配置变化保留）
    val singleListState = rememberLazyListState()
    val splitLeftListState = rememberLazyListState()
    val splitRightListState = rememberLazyListState()

    // 打开页面不自动定位续播项；点了"继续播放"/"定位当前"再滚过去
    val scope = rememberCoroutineScope()
    val trackCount = (state as? DetailUiState.Success)?.tracks?.size ?: 0
    // 评论区入口要 aid/标题/UP：详情没加载完就先禁用菜单，不让用户点进一个空页面
    val loadedVideo = (state as? DetailUiState.Success)?.video
    fun scrollFocusIntoView() {
        val target = focus?.index ?: return
        if (trackCount <= 1) return
        val listState = if (split) splitRightListState else singleListState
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
                        progressFlow = viewModel.progress,
                        playingTrackFlow = viewModel.playingTrack,
                        hasCurrentTrack = hasCurrentTrack,
                        related = related,
                        selectedTab = selectedTab,
                        onTabSelected = { viewModel.selectedTab = it },
                        onEnsureRelated = { viewModel.ensureRelatedLoaded() },
                        panePolicy = panePolicy,
                        fontScale = LocalWindowLayout.current.fontScale,
                        singleListState = singleListState,
                        splitLeftListState = splitLeftListState,
                        splitRightListState = splitRightListState,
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
                        // 短点（未收藏）先弹确认、确认后才落库；已收藏仍走确认取消，避免误触删整本缓存
                        onToggleFavorite = { viewModel.onFavoriteShortPress() },
                        onLongPressFavorite = { viewModel.openFolderPicker(s.tracks) },
                        onPlayPage = { idx -> viewModel.play(s.tracks, idx); onPlayNavigate() },
                        onLocateCurrent = { scrollFocusIntoView() },
                    )
                }
            }
        }
    }

    val current = state as? DetailUiState.Success
    if (showFavoriteConfirm && current != null) {
        TingBiliConfirmDialog(
            title = "收藏整本 BV？",
            text = "将「${current.video.title}」全部 ${current.tracks.size} 个 P 收藏到收藏页；" +
                "按分P加入收藏夹请长按按钮。",
            confirmLabel = "收藏",
            onConfirm = { viewModel.confirmFavorite() },
            onDismiss = { viewModel.showFavoriteConfirm = false },
        )
    }
    if (showCancelFavorite) {
        TingBiliConfirmDialog(
            title = "取消 BV 收藏？",
            text = "将删除「${current?.video?.title ?: viewModel.bvid}」及其本地缓存内容。",
            confirmLabel = "取消收藏",
            destructive = true,
            onConfirm = {
                viewModel.showCancelFavorite = false
                // 确认后仅移除收藏并就地更新状态，不再退页（L-14）
                viewModel.removeFavorite()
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
                .padding(bottom = if (compactHeight) 0.dp else MiniPlayerClearance),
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
