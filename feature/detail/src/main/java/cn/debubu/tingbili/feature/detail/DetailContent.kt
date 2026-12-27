package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliTabRow
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.ViewData
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 详情页内容分发布局（L/H 双栏 Supporting pane ↔ S/M 单列）：
 * - 双栏：页级顶栏已在屏外跨两栏；左栏信息块独立滚动，右栏吸顶 Tab + 列表 + 定位当前；
 *   中间 1dp 分隔线由 [AdaptiveSplitLayout] 绘制；XL 整体居中封顶 1320dp。
 * - 单列：沿用原有信息块 → 吸顶 Tab → 分P/相关 → 定位当前脚本，仅做视觉/Token 收敛。
 * - 分P行每项自行订阅进度/当前播放（叶子订阅），不把 1s/500ms tick 抬到页面顶层。
 */
@Composable
internal fun DetailContent(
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
    progressFlow: StateFlow<Map<String, HistoryEntity>>,
    playingTrackFlow: StateFlow<PlayingTrack?>,
    hasCurrentTrack: Boolean,
    related: RelatedUiState,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    onEnsureRelated: () -> Unit,
    panePolicy: PanePolicy,
    fontScale: Float,
    singleListState: LazyListState,
    splitLeftListState: LazyListState,
    splitRightListState: LazyListState,
    onPlayAll: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLongPressFavorite: () -> Unit,
    onPlayPage: (Int) -> Unit,
    onVideoClick: (String) -> Unit,
    onUpClick: (Long) -> Unit,
    onRetryRelated: () -> Unit,
    onRetryRefresh: () -> Unit,
    onLocateCurrent: () -> Unit,
) {
    val imageFormat = LocalImageFormat.current
    val compactHeight = LocalCompactHeight.current
    val split = panePolicy != PanePolicy.Single
    val compactSplit = panePolicy == PanePolicy.CompactSplit
    // H 紧凑右栏：仅当前确有播放曲目（mini 可见）时真实预留底部空间；L/XL 保持内容 padding 避让
    val reserveMiniSpace = shouldReserveMiniPlayerSpace(compactSplit, hasCurrentTrack)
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
    val showStats = shouldShowDetailStats(
        compactSplit = compactSplit,
        fontScale = fontScale,
        hasStat = video.stat != null,
    )
    val info = DetailInfoState(
        video = video,
        coverUrl = coverUrl,
        subLine = subLine,
        statLine = statLine,
        showStats = showStats,
        refreshError = refreshError,
        refreshing = refreshing,
        lastSyncedAt = lastSyncedAt,
        isFavorited = isFavorited,
        startingPlay = startingPlay,
        playLabel = detailPlayButtonLabel(startingPlay, focus, historyPoint, tracks.size),
    )
    val actions = DetailInfoActions(
        onPlayAll = onPlayAll,
        onToggleFavorite = onToggleFavorite,
        onLongPressFavorite = onLongPressFavorite,
        onRetryRefresh = onRetryRefresh,
        onUpClick = onUpClick,
    )
    // TabRow 吸顶 header 在单列里的下标：封面/标题/UP/统计/按钮按实际出现项数算
    val tabHeaderIndex = detailSingleTabHeaderIndex(
        hasRefreshError = refreshError != null,
        hasStat = showStats,
        hasDesc = video.desc.isNotBlank(),
    )
    val tabScope = rememberCoroutineScope()
    fun selectTab(index: Int) {
        onTabSelected(index)
        tabScope.launch {
            if (split) {
                // 右栏 Tab 常驻顶部：切 Tab 只回到右栏列表顶部，不触碰左栏滚动
                splitRightListState.scrollToItem(0)
            } else {
                singleListState.scrollToItem(tabHeaderIndex)
            }
        }
    }
    LaunchedEffect(selectedTab) {
        if (selectedTab == 1) onEnsureRelated()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (split) {
            val contentWidth = resolveDetailSplitContentWidth(maxWidth)
            val widths = resolveDetailSplitWidths(totalWidth = contentWidth, compactHeight = compactSplit)
            val coverHeight = resolveDetailSplitCoverHeight(
                paneContentWidth = (widths.left - 32.dp).coerceAtLeast(0.dp),
                viewportHeight = maxHeight,
                compactHeight = compactSplit,
            )
            val showLocateCurrent = rememberDetailLocateCurrentVisible(
                listState = splitRightListState,
                // 右栏吸顶 Tab 恒在顶部（item 0），定位按钮仅看当前行是否在视口内
                tabHeaderIndex = 0,
                selectedTab = selectedTab,
                focusIndex = focus?.index,
                trackCount = tracks.size,
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AdaptiveSplitLayout(
                    split = true,
                    modifier = Modifier.width(contentWidth).fillMaxHeight(),
                    leftPaneWidth = widths.left,
                    leftPane = {
                        DetailSplitLeftPane(
                            info = info,
                            actions = actions,
                            coverHeight = coverHeight,
                            compactSplit = compactSplit,
                            refreshing = refreshing,
                            listState = splitLeftListState,
                        )
                    },
                    rightPane = {
                        DetailSplitRightPane(
                            tracks = tracks,
                            related = related,
                            selectedTab = selectedTab,
                            compactSplit = compactSplit,
                            reserveMiniSpace = reserveMiniSpace,
                            startingPlay = startingPlay,
                            pendingIndex = pendingIndex,
                            focus = focus,
                            historyPoint = historyPoint,
                            playingTrackFlow = playingTrackFlow,
                            progressFlow = progressFlow,
                            listState = splitRightListState,
                            showLocateCurrent = showLocateCurrent,
                            onSelectTab = ::selectTab,
                            onPlayPage = onPlayPage,
                            onVideoClick = onVideoClick,
                            onRetryRelated = onRetryRelated,
                            onLocateCurrent = onLocateCurrent,
                        )
                    },
                    singlePane = {},
                )
            }
        } else {
            val columnWidth = resolveDetailSingleColumnWidth(maxWidth)
            val coverHeight = resolveDetailSingleCoverHeight(
                contentWidth = (columnWidth - 32.dp).coerceAtLeast(0.dp),
                compactHeight = compactHeight,
            )
            // 定位按钮与居中内容列右缘对齐，而不是贴整屏右边
            val contentSideInset = ((maxWidth - DETAIL_SINGLE_MAX_WIDTH) / 2f).coerceAtLeast(0.dp)
            val showLocateCurrent = rememberDetailLocateCurrentVisible(
                listState = singleListState,
                tabHeaderIndex = tabHeaderIndex,
                selectedTab = selectedTab,
                focusIndex = focus?.index,
                trackCount = tracks.size,
            )
            DetailSinglePane(
                info = info,
                actions = actions,
                coverHeight = coverHeight,
                refreshing = refreshing,
                listState = singleListState,
                contentSideInset = contentSideInset,
                tracks = tracks,
                related = related,
                selectedTab = selectedTab,
                compactHeight = compactHeight,
                startingPlay = startingPlay,
                pendingIndex = pendingIndex,
                focus = focus,
                historyPoint = historyPoint,
                playingTrackFlow = playingTrackFlow,
                progressFlow = progressFlow,
                showLocateCurrent = showLocateCurrent,
                onSelectTab = ::selectTab,
                onPlayPage = onPlayPage,
                onVideoClick = onVideoClick,
                onRetryRelated = onRetryRelated,
                onLocateCurrent = onLocateCurrent,
            )
        }
    }
}

/**
 * 定位按钮显隐：依赖列表布局信息，放进 derivedStateOf 避免滚动时整页重组
 * （firstVisibleItemIndex 在组合期直读会让每一次首项变化都触发整页重组）。
 */
@Composable
private fun rememberDetailLocateCurrentVisible(
    listState: LazyListState,
    tabHeaderIndex: Int,
    selectedTab: Int,
    focusIndex: Int?,
    trackCount: Int,
): Boolean {
    val currentRowVisible by remember(listState, focusIndex, trackCount, selectedTab) {
        derivedStateOf {
            val idx = focusIndex
            if (idx == null || selectedTab != 0 || trackCount <= 1) return@derivedStateOf true
            val info = listState.layoutInfo
            if (info.totalItemsCount <= 0) return@derivedStateOf true
            val header = (info.totalItemsCount - trackCount - 1).coerceAtLeast(0)
            val item = info.visibleItemsInfo.firstOrNull { it.index == header + idx }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    val listAtHeader by remember(listState, tabHeaderIndex) {
        derivedStateOf { listState.firstVisibleItemIndex >= tabHeaderIndex }
    }
    return shouldShowDetailLocateCurrent(
        selectedTab = selectedTab,
        focusIndex = focusIndex,
        trackCount = trackCount,
        listAtHeader = listAtHeader,
        currentRowVisible = currentRowVisible,
    )
}

/** 双栏左栏：信息块独立滚动；刷新浮条盖左栏顶部（右栏 Tab 不被盖）。 */
@Composable
private fun DetailSplitLeftPane(
    info: DetailInfoState,
    actions: DetailInfoActions,
    coverHeight: Dp,
    compactSplit: Boolean,
    refreshing: Boolean,
    listState: LazyListState,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerClearance,
            ),
        ) {
            detailInfoItems(
                info = info,
                actions = actions,
                coverHeight = coverHeight,
                compactSplit = compactSplit,
            )
            item(key = "leftTrailingSpacer") { Spacer(Modifier.height(24.dp)) }
        }
        if (refreshing) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            )
        }
    }
}

/** 双栏右栏：吸顶 Tab（compact=H）+ 分P/相关列表 + 定位当前（避让 mini/安全区）。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailSplitRightPane(
    tracks: List<Track>,
    related: RelatedUiState,
    selectedTab: Int,
    compactSplit: Boolean,
    reserveMiniSpace: Boolean,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    playingTrackFlow: StateFlow<PlayingTrack?>,
    progressFlow: StateFlow<Map<String, HistoryEntity>>,
    listState: LazyListState,
    showLocateCurrent: Boolean,
    onSelectTab: (Int) -> Unit,
    onPlayPage: (Int) -> Unit,
    onVideoClick: (String) -> Unit,
    onRetryRelated: () -> Unit,
    onLocateCurrent: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            // H + 有播放曲目：真实缩小列表视口让任意滚动位置都停在浮动 mini 上方；
            // 此时 contentPadding.bottom 只留 16dp 防双重叠加。L/XL 或 mini 不可见时保持内容 padding 避让。
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    bottom = detailRightListOuterBottomPadding(
                        reserveMiniSpace = reserveMiniSpace,
                        miniPlayerClearance = MiniPlayerClearance,
                    )
                ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = detailRightListContentBottomPadding(
                    reserveMiniSpace = reserveMiniSpace,
                    miniPlayerClearance = MiniPlayerClearance,
                ),
            ),
        ) {
            stickyHeader {
                TingBiliTabRow(
                    tabs = detailTabTitles(tracks.size),
                    selectedIndex = selectedTab,
                    onSelect = onSelectTab,
                    compact = compactSplit,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (selectedTab == 0) {
                detailTrackItems(
                    tracks = tracks,
                    startingPlay = startingPlay,
                    pendingIndex = pendingIndex,
                    focus = focus,
                    historyPoint = historyPoint,
                    playingTrackFlow = playingTrackFlow,
                    progressFlow = progressFlow,
                    onPlayPage = onPlayPage,
                )
            } else {
                detailRelatedItems(
                    related = related,
                    onVideoClick = onVideoClick,
                    onRetryRelated = onRetryRelated,
                )
            }
            item(key = "rightTrailingSpacer") {
                Spacer(Modifier.height(detailRightTrailingSpacer(compactSplit)))
            }
        }
        if (showLocateCurrent) {
            TingBiliLocateCurrentButton(
                onClick = onLocateCurrent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = 16.dp,
                        bottom = MiniPlayerClearance + 12.dp,
                    ),
            )
        }
    }
}

/** 单列：沿用现有顺序/滚动定位/吸顶 Tab/定位当前；仅按设计系统收敛视觉与 Token。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DetailSinglePane(
    info: DetailInfoState,
    actions: DetailInfoActions,
    coverHeight: Dp,
    refreshing: Boolean,
    listState: LazyListState,
    contentSideInset: Dp,
    tracks: List<Track>,
    related: RelatedUiState,
    selectedTab: Int,
    compactHeight: Boolean,
    startingPlay: Boolean,
    pendingIndex: Int?,
    focus: DetailFocus?,
    historyPoint: HistoryPoint?,
    playingTrackFlow: StateFlow<PlayingTrack?>,
    progressFlow: StateFlow<Map<String, HistoryEntity>>,
    showLocateCurrent: Boolean,
    onSelectTab: (Int) -> Unit,
    onPlayPage: (Int) -> Unit,
    onVideoClick: (String) -> Unit,
    onRetryRelated: () -> Unit,
    onLocateCurrent: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxHeight().centeredContentWidth(DETAIL_SINGLE_MAX_WIDTH),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            // 底部留出悬浮 mini 的高度，最后一项不会被盖住
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = MiniPlayerClearance,
            ),
        ) {
            detailInfoItems(info = info, actions = actions, coverHeight = coverHeight)
            stickyHeader {
                TingBiliTabRow(
                    tabs = detailTabTitles(tracks.size),
                    selectedIndex = selectedTab,
                    onSelect = onSelectTab,
                    compact = compactHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (selectedTab == 0) {
                detailTrackItems(
                    tracks = tracks,
                    startingPlay = startingPlay,
                    pendingIndex = pendingIndex,
                    focus = focus,
                    historyPoint = historyPoint,
                    playingTrackFlow = playingTrackFlow,
                    progressFlow = progressFlow,
                    onPlayPage = onPlayPage,
                )
            } else {
                detailRelatedItems(
                    related = related,
                    onVideoClick = onVideoClick,
                    onRetryRelated = onRetryRelated,
                )
            }
            item(key = "singleTrailingSpacer") { Spacer(Modifier.height(24.dp)) }
        }
        // 刷新中：顶部浮层细条盖在内容上，不占布局、不顶动列表（缓存秒开时整列位置稳定）
        if (refreshing) {
            LinearProgressIndicator(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
            )
        }
        if (showLocateCurrent) {
            TingBiliLocateCurrentButton(
                onClick = onLocateCurrent,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = contentSideInset + 16.dp,
                        bottom = MiniPlayerClearance + 12.dp,
                    ),
            )
        }
    }
}
