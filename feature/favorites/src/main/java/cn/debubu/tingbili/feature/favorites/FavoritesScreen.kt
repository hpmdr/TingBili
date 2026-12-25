package cn.debubu.tingbili.feature.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.component.CreateFolderDialog
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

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
    // 二期 C：矮窗顶栏单行化后，计数文案改走列表头部行（定位下标见 headerOffset）
    val compactHeight = LocalCompactHeight.current

    var menuOpen by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var cancelTarget by remember { mutableStateOf<BvFavoriteEntity?>(null) }

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    BackHandler(enabled = sortMode) { vm.exitSortMode() }

    val lazyListState = rememberLazyListState()
    val locateScope = rememberCoroutineScope()
    // 来源卡在列表中的下标：顶部固定项（矮窗计数行 + 我的最爱/B站收藏入口）之后才是混排条目
    val headerOffset = if (compactHeight) 1 else 0
    val sourceTargetIndex = when {
        sourceFolderId != null && defaultFolder != null && sourceFolderId == defaultFolder.folder.id -> headerOffset
        sourceFolderId != null -> entries.indexOfFirst { it.folder?.folder?.id == sourceFolderId }.let { if (it >= 0) it + 2 + headerOffset else -1 }
        sourceBvid != null -> entries.indexOfFirst { it.bv?.bvid == sourceBvid }.let { if (it >= 0) it + 2 + headerOffset else -1 }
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

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "收藏",
                compactScrollAway = false,
                subtitle = if (loaded) {
                    "$manualCount 个收藏夹 · $bvCount 个 BV"
                } else null,
                actions = {
                    if (sortMode) {
                        TextButton(onClick = { vm.exitSortMode() }) {
                            Text("完成")
                        }
                    } else {
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "更多")
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("新建收藏夹") },
                                    onClick = {
                                        menuOpen = false
                                        showCreate = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("排序收藏") },
                                    enabled = entries.size >= 2,
                                    onClick = {
                                        menuOpen = false
                                        vm.enterSortMode()
                                    },
                                )
                            }
                        }
                    }
                },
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
        LazyColumn(
            state = lazyListState,
            // 大屏居中限宽 840dp：行卡片-based 列表横屏只会拉长文本，先限宽（双窗格二期再考虑）
            modifier = Modifier.fillMaxHeight().centeredContentWidth(),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = 12.dp + MiniPlayerClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // 二期 C：矮窗计数行（在列表内随滚动走；定位下标已按 headerOffset 补偿）
            if (compactHeight) {
                item(key = "count_header") {
                    ReorderableItem(reorderableState, key = "count_header", enabled = false) {
                        Text(
                            text = "$manualCount 个收藏夹 · $bvCount 个 BV",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
                        )
                    }
                }
            }
            // 顶部两项固定：enabled=false 表示不可重排、也不被拖过的项交换位置
            item(key = "my_favorite") {
                ReorderableItem(reorderableState, key = "my_favorite", enabled = false) {
                    Column {
                        defaultFolder?.let { summary ->
                            FavoriteFolderCard(
                                summary = summary,
                                onClick = { onFolderClick(summary.folder.id) },
                                tag = "收藏夹",
                                isCurrent = sourceFolderId == summary.folder.id,
                                isPlaying = isPlaying,
                            )
                        } ?: EmptyHint("我的最爱初始化中")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
            item(key = "bili_entry") {
                ReorderableItem(reorderableState, key = "bili_entry", enabled = false) {
                    Column {
                        BiliEntryCard(loggedIn = loggedIn, onClick = onBiliClick)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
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
                ) { index, item ->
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
                            { DragHandleIcon(scope = reorderScope, onDragStopped = { vm.finishDrag() }) }
                        } else {
                            null
                        }
                        // 排序模式只吞回调、不禁用卡片：禁用节点 TalkBack 可能聚焦不到，
                        // “上移/下移”自定义动作就够不着
                        when {
                            folder != null -> Column {
                                FavoriteFolderCard(
                                    summary = folder,
                                    onClick = { if (!sortMode) onFolderClick(folder.folder.id) },
                                    tag = "收藏夹",
                                    trailingSlot = dragHandle,
                                    modifier = accessibilityModifier,
                                    isCurrent = sourceFolderId == folder.folder.id,
                                    isPlaying = isPlaying,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                            bv != null -> Column {
                                BvFavoriteCard(
                                    favorite = bv,
                                    onClick = { if (!sortMode) onBvClick(bv.bvid) },
                                    onLongClick = { if (!sortMode) cancelTarget = bv },
                                    tag = "BV",
                                    trailingSlot = dragHandle,
                                    modifier = accessibilityModifier,
                                    isCurrent = sourceBvid == bv.bvid,
                                    isPlaying = isPlaying,
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
        if (showLocateCurrent) {
            TingBiliLocateCurrentButton(
                onClick = {
                    if (sourceTargetIndex >= 0) {
                        locateScope.launch { lazyListState.scrollToItemCentered(sourceTargetIndex) }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = MiniPlayerClearance + 12.dp),
            )
        }
        }
    }

    if (showCreate) {
        CreateFolderDialog(
            onConfirm = {
                vm.createFolder(it)
                showCreate = false
            },
            onDismiss = { showCreate = false },
        )
    }

    cancelTarget?.let { favorite ->
        TingBiliConfirmDialog(
            title = "取消 BV 收藏？",
            text = "将删除「${favorite.title}」及其本地缓存内容。",
            confirmLabel = "取消收藏",
            destructive = true,
            onConfirm = {
                vm.removeBvFavorite(favorite.bvid)
                cancelTarget = null
            },
            onDismiss = { cancelTarget = null },
        )
    }
}

/** 拖拽手柄：modifier 必须在 ReorderableItem 作用域内生成，作用域经参数传入（库官方写法）。 */
@Composable
private fun DragHandleIcon(
    scope: ReorderableCollectionItemScope,
    onDragStopped: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        modifier = with(scope) {
            Modifier
                .draggableHandle(
                    onDragStarted = {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    },
                    onDragStopped = {
                        haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                        onDragStopped()
                    },
                )
                // 拖拽对手柄无无障碍语义可言，排序改走卡片的“上移/下移”自定义动作
                .clearAndSetSemantics { }
        },
        onClick = {},
    ) {
        Icon(Icons.Default.DragHandle, contentDescription = "拖拽排序")
    }
}
