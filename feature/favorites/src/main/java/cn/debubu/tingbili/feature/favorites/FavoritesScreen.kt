package cn.debubu.tingbili.feature.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.resolveAdaptiveGridColumns
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * 收藏 Tab：
 * - S/M（或 Expanded 2x 回退）：单列 720dp 居中 Row 卡（视觉/交互与旧单列一致，共用 LazyGrid 容器保滚动连续）；
 * - Expanded（H/L/XL，fontScale ≤1.3）：收藏目录卡片网格（H 2 列紧凑横卡 / L·XL 3 列纵向卡封顶 1200 居中），
 *   第一行固定「我的最爱」「B站收藏」，其余收藏夹/BV 行优先；点卡经回调压栈整块替换内容区；
 * - 排序模式在网格内长按/把手拖拽（固定前两卡不可拖/不可作落点），S/M 维持既有单列拖拽。
 */
@Composable
fun FavoritesScreen(
    onFolderClick: (Long) -> Unit,
    onBvClick: (String) -> Unit,
    onBiliClick: () -> Unit,
    vm: FavoritesViewModel = hiltViewModel(),
) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val sourceFolderId by vm.sourceFolderId.collectAsStateWithLifecycle()
    val sourceBvid by vm.sourceBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()

    val defaultFolder = folders.firstOrNull { it.folder.isDefault }
    val manualCount = folders.count { !it.folder.isDefault }
    val bvCount = entries.count { it.bv != null }

    var menuOpen by remember { mutableStateOf(false) }

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    BackHandler(enabled = sortMode) { vm.exitSortMode() }

    // Pager 页只认单个根节点：页内浮层必须与页面 Scaffold 同根 Box，否则弹层不显示
    Box(modifier = Modifier.fillMaxSize()) {
        TingBiliScaffold(
            topBar = {
                FavoritesCatalogTopBar(
                    title = "收藏",
                    loaded = loaded,
                    manualCount = manualCount,
                    bvCount = bvCount,
                    sortMode = sortMode,
                    menuOpen = menuOpen,
                    onMenuOpenChange = { menuOpen = it },
                    onExitSort = { vm.exitSortMode() },
                    onCreateFolder = {
                        vm.newFolderName = ""
                        vm.showCreateFolder = true
                    },
                    onEnterSort = { vm.enterSortMode() },
                    canSort = entries.size >= 2,
                )
            },
        ) { padding ->
            if (!loaded) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                return@TingBiliScaffold
            }

            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                FavoritesCatalogGrid(
                    entries = entries,
                    defaultFolder = defaultFolder,
                    sortMode = sortMode,
                    loggedIn = loggedIn,
                    sourceFolderId = sourceFolderId,
                    sourceBvid = sourceBvid,
                    isPlaying = isPlaying,
                    onFolderClick = onFolderClick,
                    onBvClick = onBvClick,
                    onBiliClick = onBiliClick,
                    vm = vm,
                )
            }
        }

        FavoritesCatalogDialogs(vm)
    }
}

/** 收藏目录网格（正常/排序共用容器）：S/M/2x 单列 Row，Expanded 多列 CompactGrid/Grid。 */
@Composable
private fun FavoritesCatalogGrid(
    entries: List<UnifiedFavorite>,
    defaultFolder: FavoriteFolderSummary?,
    sortMode: Boolean,
    loggedIn: Boolean,
    sourceFolderId: Long?,
    sourceBvid: String?,
    isPlaying: Boolean,
    onFolderClick: (Long) -> Unit,
    onBvClick: (String) -> Unit,
    onBiliClick: () -> Unit,
    vm: FavoritesViewModel,
) {
    val window = LocalWindowLayout.current
    val gridState = rememberLazyGridState()
    val locateScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val sourceTargetIndex = favoriteCatalogSourceIndex(
        sourceFolderId = sourceFolderId,
        sourceBvid = sourceBvid,
        defaultFolderId = defaultFolder?.folder?.id,
        entries = entries,
    )
    val sourceCardVisible by remember(gridState, sourceTargetIndex) {
        derivedStateOf {
            if (sourceTargetIndex < 0) return@derivedStateOf true
            val info = gridState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == sourceTargetIndex }
            if (item == null) {
                false
            } else {
                // LazyGrid 的 item.offset 是 IntOffset（LazyList 是 Int），按纵轴比较
                val top = item.offset.y
                top >= info.viewportStartOffset && top + item.size.height <= info.viewportEndOffset
            }
        }
    }
    val showLocateCurrent = sourceTargetIndex >= 0 && !sourceCardVisible && !sortMode

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 仅 Expanded 档启用多列网格（Q10：M/S 保持单列；2x 由 resolveAdaptiveGridColumns 回退 1 列）
        val columns = if (window.widthClass == WindowWidthClass.Expanded) {
            resolveAdaptiveGridColumns(widthDp = maxWidth, fontScale = window.fontScale)
        } else {
            1
        }
        val style = resolveFavoritesCatalogStyle(columns = columns, compactHeight = window.heightCompact)
        val rowStyle = style == FavoritesCatalogStyle.Row
        val gridMaxWidth = favoritesGridMaxWidth(columns)
        val reorderableState = rememberReorderableLazyGridState(
            gridState,
            // 底部迷你播放器会盖住列表边缘：把自动滚动触发区上移，避免手指要探到播放器后方
            scrollThresholdPadding = PaddingValues(bottom = 12.dp + MiniPlayerClearance),
        ) { from, to ->
            val move = favoriteGridDragMove(from.key, to.key, entries)
            if (move != null) {
                vm.onDragMove(move.first, move.second)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }

        val contentPadding = if (rowStyle) {
            // Row 卡自带 16dp 横向/5dp 纵向内边距，保持 S/M 与旧单列视觉一致
            PaddingValues(
                top = TingBiliDimens.space2,
                bottom = TingBiliDimens.space3 + MiniPlayerClearance,
            )
        } else {
            PaddingValues(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                top = TingBiliDimens.space2,
                bottom = TingBiliDimens.space3 + MiniPlayerClearance,
            )
        }
        val spacing = if (rowStyle) 0.dp else TingBiliDimens.space3

        Box(modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize().centeredContentWidth(gridMaxWidth),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(spacing),
                horizontalArrangement = Arrangement.spacedBy(spacing),
            ) {
                // 顶部两项固定：enabled=false 表示不可重排、也不被拖过的项交换位置
                item(
                    key = "my_favorite",
                    span = { GridItemSpan(1) },
                    contentType = "my_favorite",
                ) {
                    ReorderableItem(reorderableState, key = "my_favorite", enabled = false) {
                        if (defaultFolder != null) {
                            if (rowStyle) {
                                FavoriteFolderCard(
                                    summary = defaultFolder,
                                    onClick = { onFolderClick(defaultFolder.folder.id) },
                                    tag = "收藏夹",
                                    isCurrent = sourceFolderId == defaultFolder.folder.id,
                                    isPlaying = isPlaying,
                                )
                            } else {
                                FavoriteFolderGridCard(
                                    summary = defaultFolder,
                                    onClick = { onFolderClick(defaultFolder.folder.id) },
                                    style = style,
                                    tag = "收藏夹",
                                    isCurrent = sourceFolderId == defaultFolder.folder.id,
                                    isPlaying = isPlaying,
                                )
                            }
                        } else {
                            EmptyHint("我的最爱初始化中")
                        }
                    }
                }
                item(
                    key = "bili_entry",
                    span = { GridItemSpan(1) },
                    contentType = "bili_entry",
                ) {
                    ReorderableItem(reorderableState, key = "bili_entry", enabled = false) {
                        if (rowStyle) {
                            BiliEntryCard(loggedIn = loggedIn, onClick = onBiliClick)
                        } else {
                            BiliEntryGridCard(loggedIn = loggedIn, onClick = onBiliClick, style = style)
                        }
                    }
                }
                if (entries.isEmpty()) {
                    item(
                        key = "unified_empty",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "empty",
                    ) {
                        if (rowStyle) {
                            EmptyHint("还没有收藏夹或 BV 收藏，点右上角新建收藏夹")
                        } else {
                            FavoritesCatalogEmptyHint("还没有收藏夹或 BV 收藏，点右上角新建收藏夹")
                        }
                    }
                } else {
                    itemsIndexed(
                        entries,
                        key = { _, it -> it.key },
                        span = { _, _ -> GridItemSpan(1) },
                        contentType = { _, it -> if (it.folder != null) "folder" else "bv" },
                    ) { _, item ->
                        ReorderableItem(reorderableState, key = item.key, enabled = sortMode) { isDragging ->
                            val reorderScope = this
                            val folder = item.folder
                            val bv = item.bv
                            // 排序模式给 TalkBack 的单点替代：上移/下移直接落库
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
                            val cardModifier = if (!rowStyle && sortMode) {
                                accessibilityModifier.then(
                                    favoriteLongPressDragModifier(
                                        scope = reorderScope,
                                        onDragStopped = { vm.finishDrag() },
                                    )
                                )
                            } else {
                                accessibilityModifier
                            }
                            // 排序模式只吞回调、不禁用卡片：禁用节点 TalkBack 可能聚焦不到，
                            // “上移/下移”自定义动作就够不着
                            when {
                                folder != null -> if (rowStyle) {
                                    FavoriteFolderCard(
                                        summary = folder,
                                        onClick = { if (!sortMode) onFolderClick(folder.folder.id) },
                                        tag = "收藏夹",
                                        trailingSlot = dragHandle,
                                        modifier = accessibilityModifier,
                                        isCurrent = sourceFolderId == folder.folder.id,
                                        isPlaying = isPlaying,
                                    )
                                } else {
                                    FavoriteFolderGridCard(
                                        summary = folder,
                                        onClick = { if (!sortMode) onFolderClick(folder.folder.id) },
                                        style = style,
                                        modifier = cardModifier,
                                        tag = "收藏夹",
                                        trailingSlot = dragHandle,
                                        isCurrent = sourceFolderId == folder.folder.id,
                                        isPlaying = isPlaying,
                                        dragging = isDragging,
                                    )
                                }
                                bv != null -> if (rowStyle) {
                                    BvFavoriteCard(
                                        favorite = bv,
                                        onClick = { if (!sortMode) onBvClick(bv.bvid) },
                                        onLongClick = { if (!sortMode) vm.cancelBvTarget = bv },
                                        tag = "BV",
                                        trailingSlot = dragHandle,
                                        modifier = accessibilityModifier,
                                        isCurrent = sourceBvid == bv.bvid,
                                        isPlaying = isPlaying,
                                    )
                                } else {
                                    BvFavoriteGridCard(
                                        favorite = bv,
                                        onClick = { if (!sortMode) onBvClick(bv.bvid) },
                                        onLongClick = if (sortMode) null else ({ vm.cancelBvTarget = bv }),
                                        style = style,
                                        modifier = cardModifier,
                                        tag = "BV",
                                        trailingSlot = dragHandle,
                                        isCurrent = sourceBvid == bv.bvid,
                                        isPlaying = isPlaying,
                                        dragging = isDragging,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (showLocateCurrent) {
                TingBiliLocateCurrentButtonOverlay(
                    onClick = {
                        if (sourceTargetIndex >= 0) {
                            locateScope.launch { gridState.scrollToItemCentered(sourceTargetIndex) }
                        }
                    },
                    contentMaxWidth = gridMaxWidth,
                )
            }
        }
    }
}

/** 多列网格空目录提示（全宽 item，bodyMedium onSurfaceVariant）。 */
@Composable
private fun FavoritesCatalogEmptyHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = TingBiliDimens.space4, vertical = TingBiliDimens.space3),
    )
}
