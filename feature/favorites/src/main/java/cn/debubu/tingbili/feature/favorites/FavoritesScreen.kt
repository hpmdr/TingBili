package cn.debubu.tingbili.feature.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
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
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * 收藏 Tab：
 * - S/M（或 2x 回退）：单列 720dp 居中，卡片化列表 + 排序拖拽 + 定位当前；
 * - L/H（panePolicy 双栏且 fontScale ≤1.3）：页级顶栏跨两栏，左栏 [FavoriteDirectoryPane] 收藏目录、
 *   右栏 [FavoriteFolderPane] 当前选中收藏夹完整内容；点击收藏夹只切右栏（不 push 路由），
 *   点击 BV / B 站入口仍走既有回调；排序模式只让左栏可拖。
 */
@Composable
fun FavoritesScreen(
    onFolderClick: (Long) -> Unit,
    onBvClick: (String) -> Unit,
    onBiliClick: () -> Unit,
    onPlayNavigate: () -> Unit = {},
    /** Pager 当前页可见且未在滑动；离屏预组合页为 false，不参与跨断点自动进详情 */
    isActive: Boolean = true,
    vm: FavoritesViewModel = hiltViewModel(),
    folderVm: FavoriteFolderViewModel = hiltViewModel(),
) {
    val window = LocalWindowLayout.current
    val split = resolveFavoritesWorkspaceSplit(window)

    val folders by vm.folders.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val sortMode by vm.sortMode.collectAsStateWithLifecycle()
    val loggedIn by vm.loggedIn.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val sourceFolderId by vm.sourceFolderId.collectAsStateWithLifecycle()
    val sourceBvid by vm.sourceBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val activeFolder by folderVm.folder.collectAsStateWithLifecycle()

    val defaultFolder = folders.firstOrNull { it.folder.isDefault }
    val manualCount = folders.count { !it.folder.isDefault }
    val bvCount = entries.count { it.bv != null }
    val resolvedSelectedId = resolveFavoritesSelectedFolderId(vm.selectedFolderId, folders)

    // 跨断点裁决：只有曾在当前 Tab 活跃+RESUMED 见过 L/H 双栏，折叠到单栏时才自动进入收藏夹详情一次；
    // 离屏 Tab/被详情页覆盖期间旋转不补推，未加载完/排序/无有效选中不跳转，重组不重复 push。
    CollapseAutoOpenEffect(
        split = split,
        active = isActive,
        onCollapsed = {
            val targetId = favoriteAutoOpenTarget(
                split = split,
                loaded = loaded,
                sortMode = sortMode,
                selectedId = resolvedSelectedId,
                folders = folders,
            )
            if (targetId != null) onFolderClick(targetId)
        },
    )

    var menuOpen by remember { mutableStateOf(false) }

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    // 宽窗默认选中「我的最爱」，选中夹被删时同步回退到默认（只写 VM 状态，窄窗不动）
    LaunchedEffect(split, loaded, folders) {
        if (split && loaded && vm.selectedFolderId != resolvedSelectedId) {
            vm.selectFolder(resolvedSelectedId)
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
                if (split) {
                    FavoritesWorkspaceSplit(
                        window = window,
                        favoritesVm = vm,
                        folderVm = folderVm,
                        selectedFolderId = resolvedSelectedId,
                        onSelectFolder = { vm.selectFolder(it) },
                        onBvClick = onBvClick,
                        onBiliClick = onBiliClick,
                        onPlayNavigate = onPlayNavigate,
                    )
                } else {
                    FavoritesSingleList(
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
        }

        FavoritesCatalogDialogs(vm)
        if (split) {
            FavoriteFolderDialogs(
                vm = folderVm,
                folder = activeFolder,
                onDeleted = {
                    val fallback = folders.firstOrNull { it.folder.isDefault }?.folder?.id
                    vm.selectFolder(fallback)
                },
            )
        }
    }
}

/** 窄窗单列列表（720dp 居中）：卡片化收藏夹/BV 混排，排序拖拽与定位当前沿用既有语义。 */
@Composable
private fun FavoritesSingleList(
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
    val lazyListState = rememberLazyListState()
    val locateScope = rememberCoroutineScope()
    // 来源项在列表中的下标：顶部固定项（我的最爱/B站收藏入口）之后才是混排条目
    val sourceTargetIndex = when {
        sourceFolderId != null && defaultFolder != null && sourceFolderId == defaultFolder.folder.id -> 0
        sourceFolderId != null -> entries.indexOfFirst { it.folder?.folder?.id == sourceFolderId }.let { if (it >= 0) it + 2 else -1 }
        sourceBvid != null -> entries.indexOfFirst { it.bv?.bvid == sourceBvid }.let { if (it >= 0) it + 2 else -1 }
        else -> -1
    }
    val sourceCardVisible by remember(lazyListState, sourceTargetIndex) {
        derivedStateOf {
            if (sourceTargetIndex < 0) return@derivedStateOf true
            val info = lazyListState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == sourceTargetIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    val showLocateCurrent = sourceTargetIndex >= 0 && !sourceCardVisible && !sortMode
    val haptic = LocalHapticFeedback.current
    val reorderableState = rememberReorderableLazyListState(
        lazyListState,
        // 底部迷你播放器会盖住列表边缘：把自动滚动触发区上移，避免手指要探到播放器后方
        scrollThresholdPadding = PaddingValues(bottom = 12.dp + MiniPlayerClearance),
    ) { from, to ->
        // 用 key 对齐数据列表（列表里还有顶部固定项，index 不能直接用）
        val fromEntry = entries.firstOrNull { it.key == from.key }
        val toEntry = entries.firstOrNull { it.key == to.key }
        if (fromEntry != null && toEntry != null) {
            vm.onDragMove(fromEntry.entryKey, toEntry.entryKey)
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = lazyListState,
            // S/M 单列限宽 720dp 居中（原 840dp）
            modifier = Modifier.fillMaxHeight().centeredContentWidth(TingBiliDimens.readingMaxWidth),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 12.dp + MiniPlayerClearance,
            ),
        ) {
            // 顶部两项固定：enabled=false 表示不可重排、也不被拖过的项交换位置
            item(key = "my_favorite") {
                ReorderableItem(reorderableState, key = "my_favorite", enabled = false) {
                    defaultFolder?.let { summary ->
                        FavoriteFolderCard(
                            summary = summary,
                            onClick = { onFolderClick(summary.folder.id) },
                            tag = "收藏夹",
                            isCurrent = sourceFolderId == summary.folder.id,
                            isPlaying = isPlaying,
                        )
                    } ?: EmptyHint("我的最爱初始化中")
                }
            }
            item(key = "bili_entry") {
                ReorderableItem(reorderableState, key = "bili_entry", enabled = false) {
                    BiliEntryCard(loggedIn = loggedIn, onClick = onBiliClick)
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
                        // 排序模式只吞回调、不禁用卡片：禁用节点 TalkBack 可能聚焦不到，
                        // “上移/下移”自定义动作就够不着
                        when {
                            folder != null -> FavoriteFolderCard(
                                summary = folder,
                                onClick = { if (!sortMode) onFolderClick(folder.folder.id) },
                                tag = "收藏夹",
                                trailingSlot = dragHandle,
                                modifier = accessibilityModifier,
                                isCurrent = sourceFolderId == folder.folder.id,
                                isPlaying = isPlaying,
                            )
                            bv != null -> BvFavoriteCard(
                                favorite = bv,
                                onClick = { if (!sortMode) onBvClick(bv.bvid) },
                                onLongClick = { if (!sortMode) vm.cancelBvTarget = bv },
                                tag = "BV",
                                trailingSlot = dragHandle,
                                modifier = accessibilityModifier,
                                isCurrent = sourceBvid == bv.bvid,
                                isPlaying = isPlaying,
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
                contentMaxWidth = TingBiliDimens.readingMaxWidth,
            )
        }
    }
}
