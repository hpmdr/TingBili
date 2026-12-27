package cn.debubu.tingbili.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.theme.MediaOnScrim
import cn.debubu.tingbili.core.ui.theme.MediaScrimMedium
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onTrackToDetail: (String) -> Unit = {},
    onUpClick: (Long) -> Unit = {},
    vm: HomeViewModel = hiltViewModel()
) {
    val paging = vm.pagingFlow.collectAsLazyPagingItems()
    val keyword by vm.keyword.collectAsStateWithLifecycle()
    val total by vm.total.collectAsStateWithLifecycle()
    val snapshot by vm.snapshotTracks.collectAsStateWithLifecycle()
    val homeKeywords by vm.homeKeywords.collectAsStateWithLifecycle()
    val history by vm.searchHistory.collectAsStateWithLifecycle()
    val sourceBvid by vm.sourceBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val snapshotGridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    val searchState = rememberHomeSearchState(keyword = keyword, inputFocused = inputFocused)
    val input = searchState.text.toString()
    val searchFocus = remember { FocusRequester() }
    // 快捷搜索（历史/推荐词）只在“正在编辑且输入为空”时出现；其余时刻始终是同一个列表。
    // 点 × 会重新聚焦输入框，所以这里能覆盖“清空后继续编辑”的场景。
    var showSuggestions by remember { mutableStateOf(false) }
    LaunchedEffect(input, inputFocused) {
        showSuggestions = inputFocused && input.isBlank()
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // 二期 C 搜索页缩小式顶栏（2026-12-25 评估改版）：矮窗滚动时搜索行收缩——
    // 「搜索」标题淡出收窄、上下留白 10dp→2dp、计数行高度归零，搜索框本身（36dp）保留；
    // 编辑中/快捷搜索态不收缩。比例状态只由叶子 HomeTopHeader 读，滚动帧不重组整页。
    val compactHeight = LocalCompactHeight.current
    val searchCollapse = remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val shrinkEnabledState = rememberUpdatedState(compactHeight && !inputFocused && !showSuggestions)
    LaunchedEffect(compactHeight, inputFocused, showSuggestions) {
        if (!compactHeight || inputFocused || showSuggestions) searchCollapse.floatValue = 0f
    }
    val headerShrinkConnection = remember(density) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (shrinkEnabledState.value && available.y != 0f) {
                    val travelPx = 48f * density.density
                    searchCollapse.floatValue =
                        (searchCollapse.floatValue + (-available.y) / travelPx).coerceIn(0f, 1f)
                }
                return Offset.Zero
            }
        }
    }

    fun doSearch(raw: String) {
        // 空输入沿用当前词，与搜索框里的提示一致
        val query = raw.trim().ifEmpty { keyword.ifBlank { homeKeywords.firstOrNull().orEmpty() } }
        if (query.isEmpty()) return
        searchState.setTextAndPlaceCursorAtEnd(query)
        focusManager.clearFocus()
        keyboard?.hide()
        vm.search(query)
        searchCollapse.floatValue = 0f
        scope.launch { gridState.scrollToItem(0) }
    }

    fun exitSearchEditing() {
        searchState.setTextAndPlaceCursorAtEnd(keyword)
        focusManager.clearFocus()
        keyboard?.hide()
    }

    // 返回键：编辑中先退出编辑回列表；非编辑态保持默认（退出应用）
    BackHandler(enabled = inputFocused) { exitSearchEditing() }

    // IME 打开时系统会先消费返回键收起键盘，BackHandler 不会触发；
    // 监听 IME 由可见变隐藏且仍处于编辑态时同步退出编辑（恢复关键词、收起建议区），
    // 避免“第一次返回只关键盘、建议还留着，第二次返回才退出编辑”。
    val imeVisible = WindowInsets.isImeVisible
    var wasImeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible, inputFocused) {
        if (wasImeVisible && !imeVisible && inputFocused) {
            exitSearchEditing()
        }
        wasImeVisible = imeVisible
    }

    // SWR：Paging 尚无数据但有快照时，先秒开快照，后台刷新到了再切到 Paging。
    val showSnapshot = paging.itemCount == 0 && !snapshot.isNullOrEmpty()
    // 回顶只滚可见的那个：不可见的 Grid 虽未组合（不占内存），滚它白费一帧主线程
    val scrollTop: suspend () -> Unit = {
        searchCollapse.floatValue = 0f
        if (showSnapshot) snapshotGridState.animateScrollToItem(0)
        else gridState.animateScrollToItem(0)
    }
    // 底栏双击搜索 tab 回顶（经总线发事件；标题双击走直连，两路都到这）
    val scrollTopTick by vm.scrollTopTick.collectAsStateWithLifecycle()
    LaunchedEffect(scrollTopTick) {
        if (scrollTopTick > 0) scrollTop()
    }

    // 下拉指示器只跟随用户主动刷新；初始加载走全屏转圈，不抢戏
    val refreshState = paging.loadState.refresh
    LaunchedEffect(refreshState) {
        if (refreshState !is LoadState.Loading) isRefreshing = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .then(if (compactHeight) Modifier.nestedScroll(headerShrinkConnection) else Modifier)
        ) {
        HomeTopHeader(
            collapseState = searchCollapse,
            countText = if (!showSuggestions && total != null && paging.itemCount > 0) {
                "找到相关音频内容约 $total 条"
            } else null,
            textFieldState = searchState,
            onFocusChange = { inputFocused = it },
            placeholder = if (keyword.isBlank()) {
                "搜索 B站视频 / 关键词"
            } else {
                "当前搜索：$keyword"
            },
            onSubmit = { doSearch(input) },
            // 清空只清输入框，不动列表；同时重新聚焦，直接进快捷搜索
            onClearInput = {
                searchState.setTextAndPlaceCursorAtEnd("")
                searchFocus.requestFocus()
                keyboard?.show()
            },
            focusRequester = searchFocus,
            onTitleDoubleClick = { scope.launch { scrollTop() } }
        )
        if (showSuggestions) {
            SearchSuggestions(
                history = history,
                suggestKeywords = homeKeywords,
                onHistoryClick = { doSearch(it) },
                onHistoryRemove = vm::removeSearchHistory,
                onClearHistory = {
                    vm.clearSearchHistory()
                    TingBiliMessageBus.show("已清空搜索历史")
                },
                onSuggestClick = { doSearch(it) },
                modifier = Modifier.weight(1f)
            )
        } else {
            // 和下拉圈圈互斥：用户主动下拉时只露圈圈（官方手势反馈），后台自动刷新时只露顶条；
            // 任何时刻只留一个 loading 样式
            if (!isRefreshing && paging.loadState.refresh is LoadState.Loading && (paging.itemCount > 0 || showSnapshot)) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            // 有快照兜底时，刷新失败不弹整屏错误，只露横幅（保列表）；无快照才走 Paging 整屏态。
            if (showSnapshot && refreshState is LoadState.Error) {
                SnapshotErrorBanner(
                    message = refreshState.error.message,
                    onRetry = { paging.retry() }
                )
            }
            if (showSnapshot && refreshState is LoadState.Loading) {
                Text(
                    text = "上次内容 · 正在更新",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    vm.refresh()
                    searchCollapse.floatValue = 0f
                    scope.launch {
                        gridState.scrollToItem(0)
                        snapshotGridState.scrollToItem(0)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (showSnapshot) {
                    SnapshotGrid(
                        tracks = snapshot!!,
                        gridState = snapshotGridState,
                        onTrackClick = { track -> onTrackToDetail(track.bvid) },
                        onUpClick = onUpClick,
                        currentBvid = sourceBvid,
                        isPlaying = isPlaying,
                    )
                } else {
                    TrackPagingGrid(
                        paging = paging,
                        gridState = gridState,
                        onTrackClick = { track -> onTrackToDetail(track.bvid) },
                        currentBvid = sourceBvid,
                        isPlaying = isPlaying,
                        onUpClick = onUpClick,
                        emptyText = "没有找到相关视频，换个关键词试试"
                    )
                }
            }
        }
        }
    }
}

/**
 * 搜索页头部（叶子）：读收缩比例并据此收缩——标题淡出收窄、计数行高度 24dp→0，
 * 搜索框本身保留。收缩只在矮窗（CompactHeight）生效，非 Compact 比例恒 0；
 * 比例只在此叶子读，滚动帧的重组只发生在头部。
 *
 * 布局（ADAPTIVE_REFLOW_PLAN §3 页 1 / §10.1）：
 * - 非 H：品牌「搜索」(titleLarge Bold) 与搜索框同一行，垂直 8dp（约 60dp 高），整行居中封顶 840；
 * - H：单行紧凑搜索行（无垂直留白，约 44dp），品牌收为 titleMedium SemiBold、宽度随收缩比例收窄淡出，
 *   上滑时品牌与计数行同步收起。
 */
@Composable
private fun HomeTopHeader(
    collapseState: MutableFloatState,
    countText: String?,
    textFieldState: TextFieldState,
    onFocusChange: (Boolean) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    onClearInput: () -> Unit,
    focusRequester: FocusRequester,
    onTitleDoubleClick: () -> Unit,
) {
    val compactHeight = LocalCompactHeight.current
    val f = collapseState.floatValue
    Column {
        HomeSearchEntry(
            state = textFieldState,
            onFocusChange = onFocusChange,
            placeholder = placeholder,
            onSubmit = onSubmit,
            onClearInput = onClearInput,
            focusRequester = focusRequester,
            onTitleDoubleClick = onTitleDoubleClick,
            collapseFraction = f,
            compact = compactHeight,
            // 左右外沿 12dp 与网格一致；整行居中封顶 840（XL 不拉长，网格 1280 居中）
            modifier = Modifier
                .padding(
                    horizontal = HOME_GRID_HORIZONTAL_PADDING,
                    vertical = if (compactHeight) 0.dp else TingBiliDimens.space2,
                )
                .centeredContentWidth(HOME_SEARCH_MAX_WIDTH)
        )
        if (countText != null && f < 0.98f) {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            Box(
                modifier = Modifier
                    .padding(horizontal = HOME_GRID_HORIZONTAL_PADDING)
                    .centeredContentWidth(HOME_SEARCH_MAX_WIDTH)
                    .height((24f * fontScale * (1f - f)).dp)
            ) {
                Text(
                    text = countText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(vertical = TingBiliDimens.space1)
                        .graphicsLayer { alpha = 1f - f },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SnapshotErrorBanner(
    message: String?,
    onRetry: () -> Unit
) {
    // 412 时连点重试只会加重限流，按钮冷却 3s 掐一下。
    var cooling by remember { mutableStateOf(false) }
    LaunchedEffect(cooling) {
        if (cooling) {
            delay(3000)
            cooling = false
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(TingBiliShapes.small)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "更新失败：${friendlyHomeError(message)}，当前为上次内容",
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = {
                if (cooling) return@Button
                cooling = true
                onRetry()
            },
            enabled = !cooling
        ) { Text(if (cooling) "稍候…" else "重试") }
    }
}

@Composable
private fun SnapshotGrid(
    tracks: List<Track>,
    gridState: LazyGridState,
    onTrackClick: (Track) -> Unit,
    onUpClick: (Long) -> Unit,
    currentBvid: String? = null,
    isPlaying: Boolean = false,
) {
    val targetIndex = remember(tracks, currentBvid) {
        if (currentBvid == null) -1 else tracks.indexOfFirst { it.bvid == currentBvid }
    }
    val gridScope = rememberCoroutineScope()
    val targetVisible by remember(gridState, targetIndex) {
        derivedStateOf {
            if (targetIndex < 0) return@derivedStateOf true
            val info = gridState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            item != null && item.offset.y >= info.viewportStartOffset &&
                item.offset.y + item.size.height <= info.viewportEndOffset
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(HOME_GRID_MAX_WIDTH)
    ) {
        val columns = resolveHomeGridColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = HOME_GRID_HORIZONTAL_PADDING,
                end = HOME_GRID_HORIZONTAL_PADDING,
                top = TingBiliDimens.space2,
                bottom = TingBiliDimens.space5 + MiniPlayerClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(HOME_GRID_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4)
        ) {
            itemsIndexed(
                items = tracks,
                // B 站搜索常返回重复 BV，但 SearchPagingSource 已按 bvid 跨页去重，
                // 同一 Pager 内 bvid 唯一，故 key 用 bvid:cid 即可稳定复用，不再缀 index。
                key = { _, track -> "${track.bvid}:${track.cid}" },
                contentType = { _, _ -> "track" }
            ) { _, track ->
                TrackGridCard(
                    track = track,
                    onClick = { onTrackClick(track) },
                    onUpClick = onUpClick,
                    isCurrent = currentBvid != null && track.bvid == currentBvid,
                    isPlaying = isPlaying,
                )
            }
        }
        // 定位按钮放在同一居中容器内：XL 贴网格右缘而不是窗口右缘
        if (targetIndex >= 0 && tracks.size > 1 && !targetVisible) {
            TingBiliLocateCurrentButton(
                onClick = { gridScope.launch { gridState.scrollToItemCentered(targetIndex) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = TingBiliDimens.space4,
                        bottom = MiniPlayerClearance + TingBiliDimens.space3,
                    ),
            )
        }
    }
}

/**
 * 首页搜索框唯一状态源：TextFieldState 自带状态恢复，输入值统一由 state 派生，
 * 不再与外部 String 双向同步（旧实现会被首帧旧值反写，切 Tab/转屏后输入框变空）。
 * 不在编辑时，输入框显示当前列表的搜索词（列表就是这个词的结果）；
 * 恢复后若 state 与 keyword 不一致，这里兜底对齐（没有反向收集再把它覆盖回空）。
 */
@Composable
internal fun rememberHomeSearchState(keyword: String, inputFocused: Boolean): TextFieldState {
    val state = rememberTextFieldState()
    LaunchedEffect(keyword, inputFocused) {
        if (!inputFocused && state.text.toString() != keyword) {
            state.setTextAndPlaceCursorAtEnd(keyword)
        }
    }
    return state
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeSearchEntry(
    state: TextFieldState,
    onFocusChange: (Boolean) -> Unit,
    placeholder: String,
    onSubmit: () -> Unit,
    onClearInput: () -> Unit,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    onTitleDoubleClick: () -> Unit = {},
    collapseFraction: Float = 0f,
    compact: Boolean = false,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 收缩态：标题淡出并收窄到 0（双击回顶在收缩后由 Tab 双击承担）
        if (collapseFraction < 0.98f) {
            val brandStyle = if (compact) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleLarge
            }
            val brandWeight = FontWeight.SemiBold
            // 紧凑 36dp / 常规 48dp 基线，随 fontScale 放大避免 2x 字体裁切
            val brandFullWidth = (if (compact) 36f else 48f) * fontScale
            Text(
                text = "搜索",
                style = brandStyle,
                fontWeight = brandWeight,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .width((brandFullWidth * (1f - collapseFraction)).dp)
                    .graphicsLayer { alpha = 1f - collapseFraction }
                    .combinedClickable(
                        onClick = {},
                        onDoubleClick = onTitleDoubleClick,
                    )
            )
            Spacer(Modifier.width((12f * (1f - collapseFraction)).dp))
        }
        // 用 BasicTextField 自绘 tonal 胶囊：M3 TextField 自带 56dp 最小高度 + 大内边距，
        // 在首页顶栏显得过胖；这里视觉高 44dp，圆角走 Shape Scale full。
        BasicTextField(
            state = state,
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { onFocusChange(it.isFocused) },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = KeyboardActionHandler { onSubmit() },
            decorator = { innerTextField ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(TingBiliShapes.full)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "搜索",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(TingBiliDimens.space2))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.text.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                    if (state.text.isNotEmpty()) {
                        // 清空键 48×48dp 可达性触达，图标 18dp
                        Box(
                            modifier = Modifier
                                .size(TingBiliDimens.minTouchTarget)
                                .clip(TingBiliShapes.full)
                                .clickable(onClick = onClearInput),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "清空",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Spacer(Modifier.width(TingBiliDimens.space2))
                    }
                }
            }
        )
    }
}

/** 搜索建议区：搜索历史 + 推荐关键词（两者都空时留白，等用户输入） */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchSuggestions(
    history: List<String>,
    suggestKeywords: List<String>,
    onHistoryClick: (String) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onClearHistory: () -> Unit,
    onSuggestClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .centeredContentWidth(),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        if (history.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "搜索历史",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onClearHistory) { Text("清空") }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    history.forEach { h ->
                        HistoryChip(
                            text = h,
                            onClick = { onHistoryClick(h) },
                            onRemove = { onHistoryRemove(h) }
                        )
                    }
                }
            }
        }
        if (suggestKeywords.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "推荐搜索",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    suggestKeywords.forEach { kw ->
                        SuggestionChip(onClick = { onSuggestClick(kw) }, label = { Text(kw) })
                    }
                }
            }
        }
    }
}

/** 历史 chip：surfaceVariant 实底 + 历史图标 + 单条删除 */
@Composable
private fun HistoryChip(
    text: String,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = TingBiliShapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.History,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            IconButton(
                onClick = onRemove,
                // 触控目标按无障碍最小值 48dp（REVIEW_REPORT H-02）；图标本身仍是 14dp
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = "删除 $text",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TrackPagingGrid(
    paging: LazyPagingItems<Track>,
    gridState: LazyGridState,
    onTrackClick: (Track) -> Unit,
    onUpClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "暂无内容",
    currentBvid: String? = null,
    isPlaying: Boolean = false
) {
    val loadedItems = paging.itemSnapshotList.items
    val targetIndex = remember(loadedItems, currentBvid) {
        if (currentBvid == null) -1 else loadedItems.indexOfFirst { it.bvid == currentBvid }
    }
    val gridScope = rememberCoroutineScope()
    val targetVisible by remember(gridState, targetIndex) {
        derivedStateOf {
            if (targetIndex < 0) return@derivedStateOf true
            val info = gridState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == targetIndex }
            item != null && item.offset.y >= info.viewportStartOffset &&
                item.offset.y + item.size.height <= info.viewportEndOffset
        }
    }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .centeredContentWidth(HOME_GRID_MAX_WIDTH)
    ) {
        val columns = resolveHomeGridColumns(maxWidth)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = HOME_GRID_HORIZONTAL_PADDING,
                end = HOME_GRID_HORIZONTAL_PADDING,
                top = TingBiliDimens.space2,
                bottom = TingBiliDimens.space5 + MiniPlayerClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(HOME_GRID_ITEM_SPACING),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4)
        ) {
            items(
                count = paging.itemCount,
                // key 必须全局唯一且稳定：SearchPagingSource 已按 bvid 去重，
                // 同一 Pager 内 bvid 唯一，复用 bvid:cid 即可，缀 index 会导致插入即全 key 变。
                key = { index ->
                    paging.peek(index)?.let { "${it.bvid}:${it.cid}" } ?: "placeholder-$index"
                },
                contentType = { "track" }
            ) { index ->
                val track = paging[index]
                if (track != null) {
                    TrackGridCard(
                        track = track,
                        onClick = { onTrackClick(track) },
                        onUpClick = onUpClick,
                        isCurrent = currentBvid != null && track.bvid == currentBvid,
                        isPlaying = isPlaying,
                    )
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                PagingFooter(paging, emptyText)
            }
        }
        // 定位按钮放在同一居中容器内：XL 贴网格右缘而不是窗口右缘
        if (targetIndex >= 0 && paging.itemCount > 1 && !targetVisible) {
            TingBiliLocateCurrentButton(
                onClick = { gridScope.launch { gridState.scrollToItemCentered(targetIndex) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = TingBiliDimens.space4,
                        bottom = MiniPlayerClearance + TingBiliDimens.space3,
                    ),
            )
        }
    }
}

@Composable
private fun PagingFooter(paging: LazyPagingItems<Track>, emptyText: String) {
    val refreshState = paging.loadState.refresh
    val appendState = paging.loadState.append

    when {
        refreshState is LoadState.Loading && paging.itemCount == 0 -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }
        appendState is LoadState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(Modifier.size(24.dp))
            }
        }
        refreshState is LoadState.Error -> {
            PagingError(
                message = refreshState.error.message,
                onRetry = { paging.retry() }
            )
        }
        appendState is LoadState.Error -> {
            PagingError(
                message = appendState.error.message,
                onRetry = { paging.retry() }
            )
        }
        refreshState is LoadState.NotLoading && paging.itemCount == 0 -> {
            Text(
                text = emptyText,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PagingError(
    message: String?,
    onRetry: () -> Unit
) {
    // 同上：412 限流时防连点，3s 内只放行一次重试。
    var cooling by remember { mutableStateOf(false) }
    LaunchedEffect(cooling) {
        if (cooling) {
            delay(3000)
            cooling = false
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "加载失败：${friendlyHomeError(message)}",
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (cooling) return@Button
                cooling = true
                onRetry()
            },
            enabled = !cooling
        ) { Text(if (cooling) "稍候…" else "重试") }
    }
}

/** 412/风控文案转义：B 站原始 message 又长又吓人，转成一句话。 */
private fun friendlyHomeError(raw: String?): String {
    if (raw == null) return "请稍后重试"
    if (raw.contains("412") || raw.contains("频繁") || raw.contains("拦截") || raw.contains("限流")) {
        return "请求太频繁，B站限流了，稍等几秒再试"
    }
    return raw
}

@Composable
private fun TrackGridCard(
    track: Track,
    onClick: () -> Unit,
    onUpClick: (Long) -> Unit = {},
    /** 当前 BV 来源队列就是这个 BV */
    isCurrent: Boolean = false,
    isPlaying: Boolean = false
) {
    val imageFormat = LocalImageFormat.current
    // 网格列宽 156dp 按 3x 取 ListThumb 刚好；URL/时长/副标题缓存，不随父重组重复拼串
    val coverUrl = remember(track.cover, imageFormat) {
        track.cover.biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
    val durationText = remember(track.durationMs) {
        if (track.durationMs > 0L) formatDuration(track.durationMs) else null
    }
    // 分P数只在详情/快照数据里有；搜索接口不返回，不值得每张卡片再查一次，故卡片不展示
    // UP 名单独成一行且可点击进主页；mid 缺失（旧快照/接口没返回）时退化为普通文本
    val upMid = track.upMid?.takeIf { it > 0 }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(TingBiliShapes.medium),
                contentScale = ContentScale.Crop
            )
            if (durationText != null) {
                Text(
                    text = durationText,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(TingBiliDimens.space1)
                        .background(MediaScrimMedium, TingBiliShapes.extraSmall)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = MediaOnScrim,
                    style = TingBiliType.numericOf(MaterialTheme.typography.labelSmall),
                    maxLines = 1,
                )
            }
            if (isCurrent) {
                TingBiliPlayingChip(
                    isPlaying = isPlaying,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(TingBiliDimens.space1)
                )
            }
        }
        Spacer(Modifier.height(TingBiliDimens.space2))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            // 固定两行高度：标题一行/两行时下面的 UP 行都在同一水平线，网格才不会一行高一行的低
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (track.author.isNotBlank()) {
            Spacer(Modifier.height(TingBiliDimens.space1))
            Text(
                text = "UP: ${track.author}",
                style = MaterialTheme.typography.bodySmall,
                // UP 名只是辅助信息，不抢主体强调色；可点进主页的语义靠点击涟漪表达
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (upMid != null) {
                    Modifier
                        .clip(TingBiliShapes.extraSmall)
                        // 子元素自己消费点击，不会冒泡到卡片（不会误进视频详情）
                        .clickable { onUpClick(upMid) }
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                } else {
                    Modifier
                }
            )
        }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
