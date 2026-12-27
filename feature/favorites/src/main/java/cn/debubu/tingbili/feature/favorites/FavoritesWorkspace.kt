package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.CreateFolderDialog
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

/**
 * 收藏工作区 List-Detail（收藏 Tab 宽窗与收藏夹详情宽窗共用）：
 * - 左栏 [FavoriteDirectoryPane] 固定宽（H 300 / L 340 / XL 360），含排序拖拽与当前来源定位；
 * - 右栏 [FavoriteFolderPane] 当前选中收藏夹完整内容（切夹页内重建数据，不导航/不堆栈）；
 * - 整体宽度封顶 1280dp 居中（XL 不无限拉长）；收藏夹详情右栏可再封顶 900dp 居中。
 * 页级顶栏由调用方各自提供（收藏 Tab 带 meta/更多；收藏夹详情带返回/更多），不重复放第二个全高顶栏。
 */
@Composable
internal fun FavoritesWorkspaceSplit(
    window: AppWindowLayout,
    favoritesVm: FavoritesViewModel,
    folderVm: FavoriteFolderViewModel,
    selectedFolderId: Long?,
    onSelectFolder: (Long) -> Unit,
    onBvClick: (String) -> Unit,
    onBiliClick: () -> Unit,
    onPlayNavigate: () -> Unit,
    modifier: Modifier = Modifier,
    rightMaxWidth: Dp? = null,
) {
    LaunchedEffect(selectedFolderId) {
        if (selectedFolderId != null) folderVm.openFolder(selectedFolderId)
    }
    val loaded by favoritesVm.loaded.collectAsStateWithLifecycle()
    val folderContent by folderVm.content.collectAsStateWithLifecycle()
    val startingPlay by folderVm.startingPlay.collectAsStateWithLifecycle()
    val pendingIndex by folderVm.pendingIndex.collectAsStateWithLifecycle()
    val focus by folderVm.focus.collectAsStateWithLifecycle()
    val historyPoint by folderVm.historyPoint.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidth = maxWidth.coerceAtMost(FAVORITES_WORKSPACE_MAX_WIDTH)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AdaptiveSplitLayout(
                split = true,
                modifier = Modifier.width(totalWidth).fillMaxHeight(),
                leftPaneWidth = resolveFavoritesLeftWidth(window),
                leftPane = {
                    FavoriteDirectoryPane(
                        vm = favoritesVm,
                        selectedFolderId = selectedFolderId,
                        compact = window.heightCompact,
                        onSelectFolder = onSelectFolder,
                        onBvClick = onBvClick,
                        onBiliClick = onBiliClick,
                        onBvLongClick = { favoritesVm.cancelBvTarget = it },
                    )
                },
                rightPane = {
                    val content: @Composable () -> Unit = {
                        when {
                            selectedFolderId == null -> FavoritesSelectionHint(loaded = loaded)
                            else -> FavoriteFolderPane(
                                expectedFolderId = selectedFolderId,
                                folder = folderContent.folder,
                                tracks = folderContent.tracks,
                                startingPlay = startingPlay,
                                pendingIndex = pendingIndex,
                                focus = focus,
                                historyPoint = historyPoint,
                                playingState = folderVm.playingTrack,
                                progressState = folderVm.progress,
                                compact = window.heightCompact,
                                onPlayAll = { index ->
                                    folderVm.playAll(index)
                                    onPlayNavigate()
                                },
                                onPlayTrack = { index ->
                                    folderVm.playAt(index)
                                    onPlayNavigate()
                                },
                                onRequestRemove = { folderVm.removeTarget = it },
                                onRequestRename = { target ->
                                    folderVm.renameDraft = target.name
                                    folderVm.showRename = true
                                },
                                onRequestDelete = { folderVm.showDelete = true },
                            )
                        }
                    }
                    if (rightMaxWidth != null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .widthIn(max = rightMaxWidth)
                                    .fillMaxWidth(),
                            ) { content() }
                        }
                    } else {
                        content()
                    }
                },
                singlePane = {},
            )
        }
    }
}

@Composable
private fun FavoritesSelectionHint(loaded: Boolean) {
    if (!loaded) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 24.dp + MiniPlayerClearance),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "选择左侧收藏夹查看内容",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 收藏 Tab 的目录弹层：新建收藏夹 + 取消 BV 收藏确认（居中页内浮层，取消无副作用）。 */
@Composable
internal fun FavoritesCatalogDialogs(vm: FavoritesViewModel) {
    val showCreate = vm.showCreateFolder
    val cancelTarget = vm.cancelBvTarget
    if (showCreate) {
        CreateFolderDialog(
            name = vm.newFolderName,
            onNameChange = { vm.newFolderName = it },
            onConfirm = {
                vm.createFolder(it)
                vm.showCreateFolder = false
            },
            onDismiss = { vm.showCreateFolder = false },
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
                vm.cancelBvTarget = null
            },
            onDismiss = { vm.cancelBvTarget = null },
        )
    }
}

/** 当前收藏夹弹层：重命名 / 删除收藏夹 / 移除单集（居中页内浮层，取消不落库）。 */
@Composable
internal fun FavoriteFolderDialogs(
    vm: FavoriteFolderViewModel,
    folder: FavoriteFolderEntity?,
    onDeleted: () -> Unit,
) {
    val showRename = vm.showRename
    val showDelete = vm.showDelete
    val removeTarget = vm.removeTarget
    folder?.let { current ->
        if (showRename) {
            CreateFolderDialog(
                title = "重命名收藏夹",
                initialName = current.name,
                name = vm.renameDraft,
                onNameChange = { vm.renameDraft = it },
                confirmLabel = "保存",
                onConfirm = {
                    vm.rename(it)
                    vm.showRename = false
                },
                onDismiss = { vm.showRename = false },
            )
        }
        if (showDelete) {
            TingBiliConfirmDialog(
                title = "删除收藏夹？",
                text = "将删除「${current.name}」及其播放列表，此操作不可撤销。",
                confirmLabel = "删除",
                destructive = true,
                onConfirm = {
                    vm.showDelete = false
                    vm.deleteFolder(onDeleted)
                },
                onDismiss = { vm.showDelete = false },
            )
        }
    }
    removeTarget?.let { entity ->
        TingBiliConfirmDialog(
            title = "移除这一集？",
            text = entity.title.ifBlank { entity.bvid },
            confirmLabel = "移除",
            destructive = true,
            onConfirm = {
                vm.remove(entity)
                vm.removeTarget = null
            },
            onDismiss = { vm.removeTarget = null },
        )
    }
}

/**
 * 收藏目录工作区页级顶栏（收藏 Tab 宽/窄共用；收藏夹详情宽窗复用「收藏」+返回）：
 * 标题 + 计数 meta（紧凑高度合一行）+ 排序模式「完成」/ 普通模式「更多（新建收藏夹/排序收藏）」。
 * 双栏时跨左目录与右详情，两栏不再各放全高顶栏。
 */
@Composable
internal fun FavoritesCatalogTopBar(
    title: String,
    loaded: Boolean,
    manualCount: Int,
    bvCount: Int,
    sortMode: Boolean,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onExitSort: () -> Unit,
    onCreateFolder: () -> Unit,
    onEnterSort: () -> Unit,
    canSort: Boolean,
    navigationIcon: (@Composable () -> Unit)? = null,
) {
    val meta = if (loaded) "$manualCount 个收藏夹 · $bvCount 个 BV" else null
    TingBiliTopAppBar(
        title = title,
        subtitle = meta,
        compactMeta = meta,
        navigationIcon = navigationIcon,
        compactScrollAway = false,
        actions = {
            if (sortMode) {
                TextButton(onClick = onExitSort) {
                    Text("完成")
                }
            } else {
                Box {
                    IconButton(onClick = { onMenuOpenChange(true) }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "更多")
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { onMenuOpenChange(false) },
                    ) {
                        DropdownMenuItem(
                            text = { Text("新建收藏夹") },
                            onClick = {
                                onMenuOpenChange(false)
                                onCreateFolder()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("排序收藏") },
                            enabled = canSort,
                            onClick = {
                                onMenuOpenChange(false)
                                onEnterSort()
                            },
                        )
                    }
                }
            }
        },
    )
}

/** 占位文本提示（空态居中、不裁切） */
@Composable
internal fun FavoritesWorkspaceHint(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 24.dp + MiniPlayerClearance),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
