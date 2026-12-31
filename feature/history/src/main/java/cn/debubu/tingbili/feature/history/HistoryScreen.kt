package cn.debubu.tingbili.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.resolveAdaptiveGridColumns
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

@Composable
fun HistoryScreen(
    onFolderClick: (Long) -> Unit = {},
    onPlayNavigate: () -> Unit = {},
    vm: HistoryViewModel = hiltViewModel(),
) {
    val list by vm.history.collectAsStateWithLifecycle()
    val info by vm.videoInfo.collectAsStateWithLifecycle()
    val folderIds by vm.folderIds.collectAsStateWithLifecycle()
    val startingResume by vm.startingResume.collectAsStateWithLifecycle()
    val pendingKey by vm.pendingKey.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var showClearConfirm by rememberSaveable { mutableStateOf(false) }
    // 单条删除先记待删键（主键 sourceType:sourceId，可保存、转屏恢复不崩），确认后才真删
    var pendingDeleteKey by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingDelete = pendingDeleteKey?.let { key ->
        list.firstOrNull { historyRecordKey(it) == key }
    }
    // 列表已加载但目标不在了（别处已删/刷新）→ 收掉残留键；空列表首帧不清，避免转屏恢复时误丢待确认目标
    LaunchedEffect(pendingDeleteKey, list) {
        if (pendingDeleteKey != null && list.isNotEmpty() && pendingDelete == null) {
            pendingDeleteKey = null
        }
    }

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    // Pager 页只认单个根节点：页内确认浮层必须与页面 Scaffold 同根 Box，否则弹层被遮/不显示
    Box(modifier = Modifier.fillMaxSize()) {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = "本地历史记录",
                    compactScrollAway = false,
                    compactMeta = if (list.isNotEmpty()) "共 ${list.size} 条播放记录" else null,
                    subtitle = if (list.isNotEmpty()) "共 ${list.size} 条播放记录" else null,
                    actions = {
                        if (list.isNotEmpty()) {
                            TextButton(onClick = { showClearConfirm = true }) { Text("清空") }
                        }
                    }
                )
            },
        ) { innerPadding ->
            if (list.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "暂无播放记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                HistoryGridContent(
                    list = list,
                    info = info,
                    folderIds = folderIds,
                    startingResume = startingResume,
                    pendingKey = pendingKey,
                    onResume = { vm.resume(it); onPlayNavigate() },
                    onFolderClick = onFolderClick,
                    onRequestDelete = { pendingDeleteKey = historyRecordKey(it) },
                    onPrefetch = { vm.prefetch(it) },
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                )
            }
        }

        if (showClearConfirm) {
            TingBiliConfirmDialog(
                title = "清空播放记录？",
                text = "将删除全部 ${list.size} 条本地播放记录，收藏夹内容不受影响。",
                confirmLabel = "清空",
                destructive = true,
                onConfirm = {
                    showClearConfirm = false
                    vm.clearAll()
                },
                onDismiss = { showClearConfirm = false },
            )
        }

        if (pendingDelete != null) {
            TingBiliConfirmDialog(
                title = "删除这条记录？",
                text = "将删除这条本地播放记录，收藏夹内容不受影响。",
                confirmLabel = "删除",
                destructive = true,
                onConfirm = {
                    pendingDeleteKey = null
                    vm.delete(pendingDelete)
                },
                onDismiss = { pendingDeleteKey = null },
            )
        }
    }
}

/**
 * 历史内容区：按内容容器宽 + 字体缩放算列数（<720 1 列、720+ 2 列、≥1200 3 列，2x 回退 1 列），
 * 日期分组头为全宽 item；单列横卡 / L 纵卡 / H 紧凑横卡共用一套记录模型与操作。
 */
@Composable
private fun HistoryGridContent(
    list: List<HistoryEntity>,
    info: Map<String, List<Track>>,
    folderIds: Set<Long>?,
    startingResume: Boolean,
    pendingKey: String?,
    onResume: (HistoryEntity) -> Unit,
    onFolderClick: (Long) -> Unit,
    /** 点击删除只请求确认（不直接删），由页面根部确认弹层落 VM。 */
    onRequestDelete: (HistoryEntity) -> Unit,
    onPrefetch: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val window = LocalWindowLayout.current
    val entries = remember(list) {
        buildHistoryListItems(list) { historyGroupLabel(it) }
    }
    val gridState = rememberLazyGridState()
    BoxWithConstraints(modifier = modifier) {
        val columns = resolveAdaptiveGridColumns(widthDp = maxWidth, fontScale = window.fontScale)
        val cardStyle = resolveHistoryCardStyle(columns = columns, compactHeight = window.heightCompact)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().centeredContentWidth(historyGridMaxWidth(columns)),
            contentPadding = PaddingValues(
                start = TingBiliDimens.space4,
                end = TingBiliDimens.space4,
                top = TingBiliDimens.space1,
                bottom = TingBiliDimens.space3 + MiniPlayerClearance,
            ),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
        ) {
            items(
                items = entries,
                key = { it.key },
                span = { item ->
                    if (item is HistoryListItem.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                },
                contentType = { if (it is HistoryListItem.Header) "history_header" else "history_card" },
            ) { model ->
                when (model) {
                    is HistoryListItem.Header -> HistoryGroupHeader(model.label)
                    is HistoryListItem.Record -> {
                        val entity = model.entity
                        // 可见才拉：卡片进入组合才发 view 请求，进页不再 N 路齐发
                        LaunchedEffect(entity.bvid) { onPrefetch(entity.bvid) }
                        val track = info[entity.bvid].orEmpty().firstOrNull { it.cid == entity.cid }
                        val isFolder = entity.sourceType == HistoryEntity.SOURCE_FOLDER
                        val folderId = entity.sourceId.toLongOrNull()
                        val folderExists = isFolder && folderId != null &&
                            (folderIds?.contains(folderId) ?: true)
                        val isPending = startingResume &&
                            pendingKey == "${entity.sourceType}:${entity.sourceId}"
                        val resume: () -> Unit = { onResume(entity) }
                        val folderClick: () -> Unit = { folderId?.let(onFolderClick) }
                        val delete: () -> Unit = { onRequestDelete(entity) }
                        when (cardStyle) {
                            HistoryCardStyle.Row -> HistoryRowCard(
                                entity = entity,
                                track = track,
                                isFolder = isFolder,
                                folderExists = folderExists,
                                isPending = isPending,
                                onResume = resume,
                                onFolderClick = folderClick,
                                onDelete = delete,
                            )
                            HistoryCardStyle.CompactGrid -> HistoryCompactGridCard(
                                entity = entity,
                                track = track,
                                isFolder = isFolder,
                                folderExists = folderExists,
                                isPending = isPending,
                                onResume = resume,
                                onFolderClick = folderClick,
                                onDelete = delete,
                            )
                            HistoryCardStyle.Grid -> HistoryGridCard(
                                entity = entity,
                                track = track,
                                isFolder = isFolder,
                                folderExists = folderExists,
                                isPending = isPending,
                                onResume = resume,
                                onFolderClick = folderClick,
                                onDelete = delete,
                            )
                        }
                    }
                }
            }
        }
    }
}
