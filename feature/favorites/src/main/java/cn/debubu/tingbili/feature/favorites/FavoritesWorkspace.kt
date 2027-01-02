package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.ui.component.CreateFolderDialog
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar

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
 * 收藏目录页级顶栏（收藏 Tab 全档共用）：
 * 标题 + 计数 meta（紧凑高度合一行，口径见 [favoritesCatalogMeta]）+ 排序模式「完成」/ 普通模式「更多（新建收藏夹/排序收藏）」。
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
    val meta = if (loaded) favoritesCatalogMeta(manualCount, bvCount) else null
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
