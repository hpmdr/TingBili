package cn.debubu.tingbili.feature.space

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.TingBiliPrimarySegmentColors
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliSegmentOption
import cn.debubu.tingbili.core.ui.component.TingBiliSlidingSegmentedRow
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.MediaOnScrim
import cn.debubu.tingbili.core.ui.theme.MediaScrimMedium
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.UpSpaceInfo
import cn.debubu.tingbili.data.bilibili.dto.UpVideo
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * UP 主主页（ADAPTIVE_REFLOW_PLAN §3 页 25 / §10.25）：
 * - S/M/2x/窄 H（Single）：居中单列 max 720，资料头 → 吸顶排序/搜索 → 视频行；
 * - L（Split）：左 340/360dp 粘性资料卡 + 右固定排序/搜索栏 + 自适应 2–3 列作品卡片网格；
 * - H（CompactSplit）：左 240–260dp 紧凑资料卡 + 右排序/单列视频行；
 * - 搜索展开（全尺寸，L-17/L-21）：统一单列并隐藏左资料卡/单列资料头，避免双机形态不一致与碎片残留；
 *   关闭搜索恢复原版式与资料头。
 *
 * 顶栏仍是页级唯一顶栏（“UP 详情”+ 返回，矮窗常驻）；左右栏各自滚动，仅右栏吃 MiniPlayerClearance。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SpaceScreen(
    onBack: () -> Unit = {},
    onVideoClick: (String) -> Unit = {},
    vm: SpaceViewModel = hiltViewModel(),
) {
    val info by vm.info.collectAsStateWithLifecycle()
    val infoLoading by vm.infoLoading.collectAsStateWithLifecycle()
    val infoError by vm.infoError.collectAsStateWithLifecycle()
    val order by vm.order.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val searchKeyword by vm.searchKeyword.collectAsStateWithLifecycle()
    val paging = vm.pagingFlow.collectAsLazyPagingItems()
    val window = LocalWindowLayout.current
    val compactHeight = window.heightCompact
    val searchOpen = vm.searchOpen
    // 搜索展开的版式统一（全尺寸单列）由 resolveSpaceLayout(searchOpen) 决定；
    // compactSearch 只保留矮窗 UI 细节（隐藏排序行、全宽/零顶距等紧凑行为）。
    val compactSearch = compactHeight && searchOpen
    val listState = rememberLazyListState()
    // 双栏右栏/左资料滚动状态提升到页级：H 搜索展开/收起或跨断点切换时保留滚动位置
    val splitGridState = rememberLazyGridState()
    val splitRowState = rememberLazyListState()
    val profileScrollState = rememberScrollState()

    TingBiliScaffold(
        topBar = {
            // 矮窗搜索展开（手机横屏 + 键盘）隐藏顶栏，把高度让给搜索结果；
            // 关闭搜索后恢复顶栏（返回路径仍可用搜索框关闭钮 / 系统返回）。
            if (shouldShowSpaceTopBar(compactSearch)) {
                TingBiliTopAppBar(
                    title = "UP 详情",
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    // 矮窗（手机横屏）保持紧凑常驻，给搜索/列表留出足够高度
                    compactScrollAway = false,
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                // 隐藏顶栏时顶栏不再消费状态栏安全区，内容层自行补上（不改变非搜索态）
                .then(if (compactSearch) Modifier.statusBarsPadding() else Modifier),
        ) {
            // 搜索展开在任意尺寸都强制单列（隐藏左资料卡/资料头），关闭后按策略恢复双栏
            val mode = resolveSpaceLayout(
                containerWidth = maxWidth,
                compactHeight = compactHeight,
                fontScale = window.fontScale,
                searchOpen = searchOpen,
            )
            if (mode == SpaceLayoutMode.Single) {
                SpaceSingleLayout(
                    info = info,
                    infoLoading = infoLoading,
                    infoError = infoError,
                    total = total,
                    order = order,
                    searchKeyword = searchKeyword,
                    searchOpen = searchOpen,
                    searchInput = vm.searchInput,
                    paging = paging,
                    compactHeight = compactHeight,
                    compactSearch = compactSearch,
                    listState = listState,
                    onRetryInfo = vm::retryInfo,
                    onSelectOrder = vm::setOrder,
                    onOpenSearch = vm::openSearch,
                    onSearch = vm::setSearchKeyword,
                    onCloseSearch = vm::closeSearch,
                    onSearchInputChange = vm::updateSearchInput,
                    onVideoClick = onVideoClick,
                )
            } else {
                SpaceSplitLayout(
                    mode = mode,
                    leftWidth = resolveSpaceProfileWidth(maxWidth, mode),
                    gridState = splitGridState,
                    rowState = splitRowState,
                    profileScrollState = profileScrollState,
                    info = info,
                    infoLoading = infoLoading,
                    infoError = infoError,
                    total = total,
                    order = order,
                    searchKeyword = searchKeyword,
                    searchOpen = searchOpen,
                    searchInput = vm.searchInput,
                    paging = paging,
                    onRetryInfo = vm::retryInfo,
                    onSelectOrder = vm::setOrder,
                    onOpenSearch = vm::openSearch,
                    onSearch = vm::setSearchKeyword,
                    onCloseSearch = vm::closeSearch,
                    onSearchInputChange = vm::updateSearchInput,
                    onVideoClick = onVideoClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpaceSingleLayout(
    info: UpSpaceInfo?,
    infoLoading: Boolean,
    infoError: String?,
    total: Int,
    order: SpaceOrder,
    searchKeyword: String,
    searchOpen: Boolean,
    searchInput: String,
    paging: LazyPagingItems<UpVideo>,
    compactHeight: Boolean,
    compactSearch: Boolean,
    listState: LazyListState,
    onRetryInfo: () -> Unit,
    onSelectOrder: (SpaceOrder) -> Unit,
    onOpenSearch: () -> Unit,
    onSearch: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onSearchInputChange: (String) -> Unit,
    onVideoClick: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 搜索展开时资料头整项不组合（L-17/L-21）：搜索栏即首项，无需按旧索引滚到资料头之后
    val sortHeaderIndex = spaceSortHeaderIndex(searchOpen)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (compactSearch) {
                    // H 搜索展开：搜索栏与结果占满内容宽（左资料已收起）
                    Modifier
                } else {
                    Modifier.centeredContentWidth(TingBiliDimens.readingMaxWidth)
                }
            )
            .imePadding(),
        // 底部叠加悬浮 mini 的高度，最后一项不会被盖住
        contentPadding = PaddingValues(
            top = if (compactSearch) 0.dp else TingBiliDimens.space2,
            bottom = TingBiliDimens.space6 + MiniPlayerClearance,
        ),
    ) {
        if (shouldShowSpaceHeader(searchOpen)) {
            item(key = "space_header") {
                SpaceHeader(
                    info = info,
                    loading = infoLoading,
                    error = infoError,
                    total = total,
                    onRetry = onRetryInfo,
                )
            }
        }
        stickyHeader {
            SortSection(
                current = order,
                onSelect = { selected ->
                    onSelectOrder(selected)
                    scope.launch { listState.animateScrollToItem(sortHeaderIndex) }
                },
                searchOpen = searchOpen,
                onOpenSearch = onOpenSearch,
                onSearch = { query ->
                    onSearch(query)
                    scope.launch { listState.animateScrollToItem(sortHeaderIndex) }
                },
                onCloseSearch = {
                    onCloseSearch()
                    // 关闭后资料头回到索引 0，排序/搜索栏在索引 1
                    scope.launch {
                        listState.animateScrollToItem(spaceSortHeaderIndex(searchOpen = false))
                    }
                },
                searchInput = searchInput,
                onSearchInputChange = onSearchInputChange,
                compactSearch = compactSearch,
            )
        }
        spaceListPagingItems(
            paging = paging,
            searchKeyword = searchKeyword,
            compact = compactHeight,
            onVideoClick = onVideoClick,
        )
    }
}

@Composable
private fun SpaceSplitLayout(
    mode: SpaceLayoutMode,
    leftWidth: Dp,
    gridState: LazyGridState,
    rowState: LazyListState,
    profileScrollState: ScrollState,
    info: UpSpaceInfo?,
    infoLoading: Boolean,
    infoError: String?,
    total: Int,
    order: SpaceOrder,
    searchKeyword: String,
    searchOpen: Boolean,
    searchInput: String,
    paging: LazyPagingItems<UpVideo>,
    onRetryInfo: () -> Unit,
    onSelectOrder: (SpaceOrder) -> Unit,
    onOpenSearch: () -> Unit,
    onSearch: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onSearchInputChange: (String) -> Unit,
    onVideoClick: (String) -> Unit,
) {
    val compact = mode == SpaceLayoutMode.CompactSplit
    // XL 整体居中封顶 1320（左 360 + 右约 959 → 3 列各约 301dp）；H/L 窗口不足时占满
    Box(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        AdaptiveSplitLayout(
            split = true,
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = SPACE_SPLIT_MAX_WIDTH)
                .fillMaxWidth(),
            leftPaneWidth = leftWidth,
            singlePane = {},
            leftPane = {
                // 左资料固定不随右栏滚动；自身可滚动防 1.3x/矮屏溢出，底部不避让 mini（浮动卡居中不遮左栏）
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(profileScrollState)
                        .padding(TingBiliDimens.space4),
                ) {
                    SpaceProfileCard(
                        info = info,
                        loading = infoLoading,
                        error = infoError,
                        total = total,
                        onRetry = onRetryInfo,
                        compact = compact,
                    )
                }
            },
            rightPane = {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = resolveSpaceGridColumns(paneWidth = maxWidth)
                    val scope = rememberCoroutineScope()
                    val scrollRightToTop: () -> Unit = {
                        scope.launch {
                            if (columns >= 2) gridState.scrollToItem(0) else rowState.scrollToItem(0)
                        }
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        // 右栏顶部固定排序/搜索栏（不随列表滚动），代替单列里的 stickyHeader
                        SortSection(
                            current = order,
                            onSelect = { selected ->
                                onSelectOrder(selected)
                                scrollRightToTop()
                            },
                            searchOpen = searchOpen,
                            onOpenSearch = onOpenSearch,
                            onSearch = { query ->
                                onSearch(query)
                                scrollRightToTop()
                            },
                            onCloseSearch = {
                                onCloseSearch()
                                scrollRightToTop()
                            },
                            searchInput = searchInput,
                            onSearchInputChange = onSearchInputChange,
                            compactSearch = false,
                        )
                        if (columns >= 2) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(
                                    start = TingBiliDimens.space4,
                                    end = TingBiliDimens.space4,
                                    top = TingBiliDimens.space2,
                                    bottom = TingBiliDimens.space6 + MiniPlayerClearance,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                            ) {
                                spaceGridPagingItems(
                                    paging = paging,
                                    searchKeyword = searchKeyword,
                                    onVideoClick = onVideoClick,
                                )
                            }
                        } else {
                            LazyColumn(
                                state = rowState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(
                                    top = TingBiliDimens.space2,
                                    bottom = TingBiliDimens.space6 + MiniPlayerClearance,
                                ),
                            ) {
                                spaceListPagingItems(
                                    paging = paging,
                                    searchKeyword = searchKeyword,
                                    compact = compact,
                                    onVideoClick = onVideoClick,
                                )
                            }
                        }
                    }
                }
            },
        )
    }
}

private fun LazyListScope.spaceListPagingItems(
    paging: LazyPagingItems<UpVideo>,
    searchKeyword: String,
    compact: Boolean,
    onVideoClick: (String) -> Unit,
) {
    val refresh = paging.loadState.refresh
    val append = paging.loadState.append
    when {
        refresh is LoadState.Loading && paging.itemCount == 0 -> item(key = "list_loading") {
            StateBlock { CircularProgressIndicator(strokeWidth = 2.5.dp) }
        }
        refresh is LoadState.Error && paging.itemCount == 0 -> item(key = "list_error") {
            SpaceRefreshErrorState(
                message = refresh.error.message ?: "加载失败，请稍后重试",
                onRetry = { paging.retry() },
            )
        }
        refresh is LoadState.NotLoading && paging.itemCount == 0 -> item(key = "list_empty") {
            SpaceEmptyState(searchKeyword = searchKeyword)
        }
        else -> items(
            count = paging.itemCount,
            key = { index -> paging.peek(index)?.bvid ?: "ph-$index" },
            contentType = { "video" },
        ) { index ->
            val video = paging[index]
            if (video != null) {
                UpVideoRow(
                    video = video,
                    compact = compact,
                    onClick = { onVideoClick(video.bvid) },
                )
            }
        }
    }
    when (append) {
        is LoadState.Loading -> item(key = "list_append_loading") { SpaceAppendLoading() }
        is LoadState.Error -> item(key = "list_append_error") {
            SpaceAppendError(onRetry = { paging.retry() })
        }
        else -> Unit
    }
}

internal fun LazyGridScope.spaceGridPagingItems(
    paging: LazyPagingItems<UpVideo>,
    searchKeyword: String,
    onVideoClick: (String) -> Unit,
) {
    val refresh = paging.loadState.refresh
    val append = paging.loadState.append
    when {
        refresh is LoadState.Loading && paging.itemCount == 0 -> item(
            key = "grid_loading",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            StateBlock { CircularProgressIndicator(strokeWidth = 2.5.dp) }
        }
        refresh is LoadState.Error && paging.itemCount == 0 -> item(
            key = "grid_error",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            SpaceRefreshErrorState(
                message = refresh.error.message ?: "加载失败，请稍后重试",
                onRetry = { paging.retry() },
            )
        }
        refresh is LoadState.NotLoading && paging.itemCount == 0 -> item(
            key = "grid_empty",
            span = { GridItemSpan(maxLineSpan) },
        ) {
            SpaceEmptyState(searchKeyword = searchKeyword)
        }
        else -> {
            // 内容用 paging[index]（上报访问，驱动 Paging prefetch/append）；key 用 peek（不触发加载），
            // 否则二维网格首屏 30 条后不再追加（L-22：平板 L 2 列网格停滚判底）。
            items(
                count = paging.itemCount,
                key = { index -> paging.peek(index)?.bvid ?: "ph-$index" },
                contentType = { "video" },
            ) { index ->
                val video = paging[index]
                if (video != null) {
                    UpVideoCard(video = video, onClick = { onVideoClick(video.bvid) })
                }
            }
        }
    }
    when (append) {
        is LoadState.Loading -> item(
            key = "grid_append_loading",
            span = { GridItemSpan(maxLineSpan) },
        ) { SpaceAppendLoading() }
        is LoadState.Error -> item(
            key = "grid_append_error",
            span = { GridItemSpan(maxLineSpan) },
        ) { SpaceAppendError(onRetry = { paging.retry() }) }
        else -> Unit
    }
}

// ── 单列资料头（S/M/2x/窄 H/搜索展开）────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceHeader(
    info: UpSpaceInfo?,
    loading: Boolean,
    error: String?,
    total: Int,
    onRetry: () -> Unit,
) {
    val imageFormat = LocalImageFormat.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                top = TingBiliDimens.space2,
                bottom = TingBiliDimens.space3,
            )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(64.dp)) {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = info?.face?.takeIf { it.isNotBlank() }
                        ?.biliImage(BiliImageVariant.Avatar, imageFormat),
                    contentDescription = null,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = CircleShape
                        ),
                    contentScale = ContentScale.Crop
                )
                val level = info?.level ?: 0
                if (level > 0) {
                    LevelBadge(
                        level = level,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 4.dp, y = 2.dp)
                    )
                }
            }
            Spacer(Modifier.width(TingBiliDimens.space4))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info?.name?.takeIf { it.isNotBlank() } ?: if (loading) "加载中…" else "UP 主",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val officialTitle = info?.officialTitle?.takeIf { it.isNotBlank() }
                if (officialTitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(TingBiliDimens.space1))
                        Text(
                            text = officialTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (info != null) {
                    Spacer(Modifier.height(TingBiliDimens.space2))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1),
                    ) {
                        StatValue(value = formatCount(info.fans), label = "粉丝")
                        StatValue(value = formatCount(info.following), label = "关注")
                        StatValue(value = total.toString(), label = "投稿")
                    }
                }
            }
            if (error != null) {
                TextButton(onClick = onRetry) { Text("重试") }
            }
        }

        if (info != null) {
            Spacer(Modifier.height(TingBiliDimens.space3))
            Text(
                text = info.sign.ifBlank { "这个人很神秘，什么都没写" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            // 生日/学校/职业：有值才展示；B 站未填生日时默认 "01-01"，按空处理
            val extras = listOfNotNull(
                info.birthday.takeIf { it.isNotBlank() && it != "01-01" },
                info.school.takeIf { it.isNotBlank() },
                info.profession.takeIf { it.isNotBlank() },
            )
            if (extras.isNotEmpty()) {
                Spacer(Modifier.height(TingBiliDimens.space1))
                Text(
                    text = extras.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (error != null) {
            Spacer(Modifier.height(TingBiliDimens.space2))
            Text(
                text = "UP 主资料加载失败",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

// ── 双栏左资料卡 ──────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpaceProfileCard(
    info: UpSpaceInfo?,
    loading: Boolean,
    error: String?,
    total: Int,
    onRetry: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val imageFormat = LocalImageFormat.current
    val avatarSize = if (compact) 56.dp else 88.dp
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (compact) TingBiliDimens.space3 else TingBiliDimens.space4),
            verticalArrangement = Arrangement.spacedBy(
                if (compact) TingBiliDimens.space2 else TingBiliDimens.space3
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(avatarSize)) {
                    AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = info?.face?.takeIf { it.isNotBlank() }
                            ?.biliImage(BiliImageVariant.Avatar, imageFormat),
                        contentDescription = null,
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .background(scheme.surfaceVariant)
                            .border(2.dp, scheme.primaryContainer, CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                    val level = info?.level ?: 0
                    if (level > 0) {
                        LevelBadge(
                            level = level,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 4.dp, y = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.width(if (compact) TingBiliDimens.space3 else TingBiliDimens.space4))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1),
                ) {
                    Text(
                        text = info?.name?.takeIf { it.isNotBlank() } ?: if (loading) "加载中…" else "UP 主",
                        style = if (compact) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = if (compact) 2 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val officialTitle = info?.officialTitle?.takeIf { it.isNotBlank() }
                    if (officialTitle != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Verified,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = scheme.primary,
                            )
                            Spacer(Modifier.width(TingBiliDimens.space1))
                            Text(
                                text = officialTitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = scheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (info != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1),
                        ) {
                            StatValue(value = formatCount(info.fans), label = "粉丝")
                            StatValue(value = formatCount(info.following), label = "关注")
                            StatValue(value = total.toString(), label = "投稿")
                        }
                    }
                }
            }
            if (info != null) {
                // L 签名全文多行不截断；H 紧凑最多 2 行
                Text(
                    text = info.sign.ifBlank { "这个人很神秘，什么都没写" },
                    style = if (compact) {
                        MaterialTheme.typography.bodySmall
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = scheme.onSurfaceVariant,
                    maxLines = if (compact) 2 else Int.MAX_VALUE,
                    overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
                )
                val extras = listOfNotNull(
                    info.birthday.takeIf { it.isNotBlank() && it != "01-01" },
                    info.school.takeIf { it.isNotBlank() },
                    info.profession.takeIf { it.isNotBlank() },
                )
                if (extras.isNotEmpty()) {
                    Text(
                        text = extras.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (compact) 1 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else if (error != null) {
                Text(
                    text = "UP 主资料加载失败",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.error,
                )
            }
            if (error != null) {
                FilledTonalButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = TingBiliDimens.minTouchTarget),
                ) { Text("重试") }
            }
        }
    }
}

@Composable
private fun StatValue(value: String, label: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            text = value,
            style = TingBiliType.numericOf(MaterialTheme.typography.titleSmall),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.width(TingBiliDimens.space1))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** 头像右下角的等级徽章：主题色胶囊 + 底色描边 */
@Composable
private fun LevelBadge(level: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = "LV$level",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}

// ── 排序 / 搜索栏（单列 sticky 与双栏右栏固定共用）────────

@Composable
private fun SortSection(
    current: SpaceOrder,
    onSelect: (SpaceOrder) -> Unit,
    searchOpen: Boolean,
    onOpenSearch: () -> Unit,
    onSearch: (String) -> Unit,
    onCloseSearch: () -> Unit,
    searchInput: String,
    onSearchInputChange: (String) -> Unit,
    compactSearch: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        // 矮窗展开搜索时让出排序行高度，确保输入框和关闭按钮能完整显示在 IME 上方
        if (!compactSearch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = TingBiliDimens.space4,
                        vertical = TingBiliDimens.space2,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2)
            ) {
                // 轨道色与右侧搜索按钮同色（surfaceContainerHighest），药丸为主题色
                TingBiliSlidingSegmentedRow(
                    options = SpaceOrder.entries.map { option ->
                        TingBiliSegmentOption(option, option.label)
                    },
                    selected = current,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f),
                    colors = TingBiliPrimarySegmentColors().copy(
                        track = MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                    trackRadius = TingBiliDimens.space3,
                    internalPadding = TingBiliDimens.space1,
                    gap = 0.dp,
                    segmentVerticalPadding = 6.dp,
                    titleTextStyle = MaterialTheme.typography.labelMedium,
                )
                Box(
                    modifier = Modifier
                        .size(TingBiliDimens.space12)
                        .clip(TingBiliShapes.medium)
                        .clickable(onClick = onOpenSearch),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(TingBiliShapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "在 TA 的投稿里搜索",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (searchOpen) {
            SpaceSearchField(
                input = searchInput,
                onInputChange = onSearchInputChange,
                onSearch = onSearch,
                onClose = onCloseSearch,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/** 展开的搜索框：surfaceContainerHighest 底 + medium 圆角，左放大镜、右关闭 */
@Composable
private fun SpaceSearchField(
    input: String,
    onInputChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onClose: () -> Unit,
) {
    // 输入框只保留 TextFieldState 一个状态源，异步回写 ViewModel 仅用于跨分支恢复初始值
    val textFieldState = rememberTextFieldState(input)
    LaunchedEffect(textFieldState) {
        // 跨 600dp 壳分支切换可能从旧分支恢复出过期文本；进入时以 ViewModel 值为准校正一次
        if (textFieldState.text.toString() != input) {
            textFieldState.setTextAndPlaceCursorAtEnd(input)
        }
        snapshotFlow { textFieldState.text.toString() }
            .distinctUntilChanged()
            .collect(onInputChange)
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                bottom = TingBiliDimens.space2,
            )
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .clip(TingBiliShapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = TingBiliDimens.space3),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(TingBiliDimens.space2))
        BasicTextField(
            state = textFieldState,
            lineLimits = TextFieldLineLimits.SingleLine,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = KeyboardActionHandler { onSearch(textFieldState.text.toString()) },
            decorator = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (textFieldState.text.isEmpty()) {
                        Text(
                            text = "搜索该UP主的音频视频…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
        )
        IconButton(
            onClick = {
                textFieldState.setTextAndPlaceCursorAtEnd("")
                onClose()
            },
            modifier = Modifier.size(TingBiliDimens.space12)
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "关闭搜索",
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── 作品：单列行（Single / CompactSplit 1 列）与网格卡片（L/XL）──

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpVideoRow(video: UpVideo, compact: Boolean, onClick: () -> Unit) {
    val imageFormat = LocalImageFormat.current
    val cover = video.cover.takeIf { it.isNotBlank() }
        ?.biliImage(BiliImageVariant.ListThumb, imageFormat)
    val coverWidth = if (compact) 112.dp else 136.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = TingBiliDimens.space4,
                vertical = TingBiliDimens.space1,
            )
            .clip(TingBiliShapes.medium)
            .clickable(onClick = onClick)
            .padding(TingBiliDimens.space3),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.width(coverWidth).aspectRatio(16f / 9f)) {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = cover,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(TingBiliShapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = ContentScale.Crop
            )
            if (video.durationSec > 0) {
                CoverDurationBadge(
                    text = formatDurationMs(video.durationSec * 1000L),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(TingBiliDimens.space1),
                )
            }
        }
        Spacer(Modifier.width(TingBiliDimens.space3))
        Column(
            // 最小高度：字体放大时两行标题允许长高
            modifier = Modifier.weight(1f).heightIn(min = 63.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(TingBiliDimens.space2))
            UpVideoMeta(video = video)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpVideoCard(video: UpVideo, onClick: () -> Unit) {
    val imageFormat = LocalImageFormat.current
    val cover = video.cover.takeIf { it.isNotBlank() }
        ?.biliImage(BiliImageVariant.ListThumb, imageFormat)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = TingBiliShapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentScale = ContentScale.Crop,
                )
                if (video.durationSec > 0) {
                    CoverDurationBadge(
                        text = formatDurationMs(video.durationSec * 1000L),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(TingBiliDimens.space1),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TingBiliDimens.space3),
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
            ) {
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                UpVideoMeta(video = video)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UpVideoMeta(video: UpVideo) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        MetaItem(
            icon = Icons.Outlined.PlayCircleOutline,
            text = formatCount(video.play),
        )
        formatShortDate(video.pubdateSec)?.let { date ->
            MetaItem(icon = Icons.Outlined.Schedule, text = date)
        }
    }
}

@Composable
private fun MetaItem(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(TingBiliDimens.space1))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 封面时长角标：MediaScrimMedium + MediaOnScrim + labelSmall（tabular） */
@Composable
private fun CoverDurationBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TingBiliType.numericOf(MaterialTheme.typography.labelSmall),
        color = MediaOnScrim,
        maxLines = 1,
        modifier = modifier
            .background(MediaScrimMedium, TingBiliShapes.extraSmall)
            .padding(horizontal = TingBiliDimens.space1, vertical = 1.dp),
    )
}

// ── 三态 / 分页 footer ───────────────────────────────

@Composable
private fun SpaceRefreshErrorState(message: String, onRetry: () -> Unit) {
    StateBlock {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.error,
        )
        Spacer(Modifier.height(TingBiliDimens.space3))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(TingBiliDimens.space4))
        FilledTonalButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = TingBiliDimens.minTouchTarget),
        ) { Text("重试") }
    }
}

@Composable
private fun SpaceEmptyState(searchKeyword: String) {
    StateBlock {
        Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(TingBiliDimens.space3))
        Text(
            text = if (searchKeyword.isBlank()) "TA 还没有投稿" else "没有找到相关投稿",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SpaceAppendLoading() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TingBiliDimens.space4),
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp) }
}

@Composable
private fun SpaceAppendError(onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TingBiliDimens.space4),
        contentAlignment = Alignment.Center,
    ) {
        TextButton(
            onClick = onRetry,
            modifier = Modifier.heightIn(min = TingBiliDimens.minTouchTarget),
        ) { Text("加载失败，点此重试") }
    }
}

@Composable
private fun StateBlock(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .padding(
                horizontal = TingBiliDimens.space6,
                vertical = TingBiliDimens.space6,
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) { content() }
    }
}

/** 播放量/粉丝数：十万以内原样，以上用万/亿 */
private fun formatCount(n: Long): String = when {
    n >= 100_000_000L -> "%.1f亿".format(n / 100_000_000.0)
    n >= 10_000L -> "%.1f万".format(n / 10_000.0)
    else -> n.toString()
}

/** 列表里的短日期：MM-dd（与设计稿一致，不占宽度） */
private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd")

private fun formatShortDate(epochSec: Long): String? {
    if (epochSec <= 0L) return null
    return Instant.ofEpochSecond(epochSec).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(SHORT_DATE_FORMATTER)
}
