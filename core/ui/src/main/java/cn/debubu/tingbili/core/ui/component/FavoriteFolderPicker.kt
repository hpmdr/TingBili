package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.Track
import java.util.Locale

data class FavoriteFolderOption(
    val id: Long,
    val name: String,
    val isDefault: Boolean = false,
    val checked: Boolean = false,
)

/**
 * 选 P + 选收藏夹（可多选）。只负责收集选择，落库由调用方处理。
 */
@Composable
fun FavoriteFolderMultiPickerSheet(
    title: String,
    tracks: List<Track>,
    folders: List<FavoriteFolderOption>,
    selectedTrackKeys: Set<String>,
    onSelectedTrackKeysChange: (Set<String>) -> Unit,
    selectedFolderIds: Set<Long>,
    onSelectedFolderIdsChange: (Set<Long>) -> Unit,
    showCreate: Boolean,
    onShowCreateChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (tracks: List<Track>, folderIds: Set<Long>) -> Unit,
    onCreateFolder: (name: String, tracks: List<Track>) -> Unit,
    newFolderName: String = "",
    onNewFolderNameChange: (String) -> Unit = {},
    subtitle: String? = null,
) {
    fun keyOf(track: Track) = "${track.bvid}:${track.cid}"
    val multiTrack = tracks.size > 1
    val selectedTracks = tracks.filter { keyOf(it) in selectedTrackKeys }

    // 页内浮层 + 单一 LazyColumn，避免 ModalBottomSheet 外层滚动套两个固定高 LazyColumn 的嵌套手势冲突；
    // 选择状态由调用方（详情页 VM）持有，旋转后保留。
    SheetOverlayHost(onDismiss = onDismiss) {
        TingBiliSheetContent(
            title = title,
            subtitle = subtitle,
            contentScrollable = false,
            actions = {
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(
                    enabled = selectedTracks.isNotEmpty() && selectedFolderIds.isNotEmpty(),
                    onClick = { onConfirm(selectedTracks, selectedFolderIds) },
                ) { Text("收藏") }
            },
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val listMaxHeight = maxHeight.coerceAtMost(420.dp)
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = listMaxHeight)) {
                    if (multiTrack) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("选择分P", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { onSelectedTrackKeysChange(emptySet()) }) {
                                    Text("全不选")
                                }
                                TextButton(
                                    onClick = { onSelectedTrackKeysChange(tracks.map(::keyOf).toSet()) },
                                ) { Text("全选") }
                            }
                        }
                        items(tracks, key = { keyOf(it) }) { track ->
                            val key = keyOf(track)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectedTrackKeysChange(
                                            if (key in selectedTrackKeys) {
                                                selectedTrackKeys - key
                                            } else {
                                                selectedTrackKeys + key
                                            }
                                        )
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = key in selectedTrackKeys,
                                    onCheckedChange = { checked ->
                                        onSelectedTrackKeysChange(
                                            if (checked) selectedTrackKeys + key else selectedTrackKeys - key
                                        )
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = buildString {
                                            append("P").append(track.pageIndex ?: "?")
                                            if (track.title.isNotBlank()) append(" · ").append(track.title)
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                    Text(
                                        text = formatTrackDuration(track.durationMs),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        item {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        }
                    }

                    item {
                        Text(
                            "收藏到",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    if (folders.isEmpty()) {
                        item {
                            Text(
                                text = "暂无收藏夹，先新建一个",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    } else {
                        items(folders, key = { it.id }) { folder ->
                            val checked = folder.id in selectedFolderIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectedFolderIdsChange(
                                            if (checked) selectedFolderIds - folder.id
                                            else selectedFolderIds + folder.id
                                        )
                                    }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { value ->
                                        onSelectedFolderIdsChange(
                                            if (value) selectedFolderIds + folder.id
                                            else selectedFolderIds - folder.id
                                        )
                                    },
                                )
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                if (folder.isDefault) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "默认",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            TextButton(
                                enabled = selectedTracks.isNotEmpty(),
                                onClick = { onShowCreateChange(true) },
                            ) { Text("+ 新建收藏夹") }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        CreateFolderDialog(
            onConfirm = {
                onShowCreateChange(false)
                onCreateFolder(it, selectedTracks)
            },
            onDismiss = { onShowCreateChange(false) },
            name = newFolderName,
            onNameChange = onNewFolderNameChange,
        )
    }
}

/**
 * 单选收藏夹弹层正文：ModalBottomSheet 版与页内浮层版共用同一份正文，只换外壳。
 */
@Composable
private fun FavoriteFolderSinglePickerBody(
    folders: List<FavoriteFolderOption>,
    onToggle: (Long) -> Unit,
    onCreateClick: () -> Unit,
) {
    if (folders.isEmpty()) {
        Text(
            text = "暂无收藏夹，先新建一个",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    } else {
        // 列表高上限由外层内容区剩余高决定（预留下方「新建收藏夹」行约48dp），竖屏仍封顶300dp不变
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val listMaxHeight = (maxHeight - 48.dp).coerceIn(96.dp, 300.dp)
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = listMaxHeight)) {
                items(folders, key = { it.id }) { folder ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(folder.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = folder.checked,
                            onCheckedChange = { onToggle(folder.id) },
                        )
                        Text(
                            text = folder.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (folder.isDefault) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "默认",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        TextButton(onClick = onCreateClick) { Text("+ 新建收藏夹") }
    }
}

/**
 * 单选收藏夹弹层（ModalBottomSheet 版）：普通页面用此版；播放页横屏沉浸用页内版 [FavoriteFolderSinglePickerContent]。
 */
@Composable
fun FavoriteFolderSinglePickerSheet(
    title: String,
    subtitle: String?,
    folders: List<FavoriteFolderOption>,
    onDismiss: () -> Unit,
    onToggle: (folderId: Long) -> Unit,
    onCreateFolder: (name: String) -> Unit,
    hideStatusBars: Boolean = false,
) {
    var showCreate by remember { mutableStateOf(false) }

    TingBiliBottomSheet(
        title = title,
        subtitle = subtitle,
        onDismissRequest = onDismiss,
        hideStatusBars = hideStatusBars,
        // 列表自带 LazyColumn 滚动，外层不再包 verticalScroll，只由外层封顶
        contentScrollable = false,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    ) {
        FavoriteFolderSinglePickerBody(
            folders = folders,
            onToggle = onToggle,
            onCreateClick = { showCreate = true },
        )
    }

    if (showCreate) {
        CreateFolderDialog(
            onConfirm = {
                showCreate = false
                onCreateFolder(it)
            },
            onDismiss = { showCreate = false },
        )
    }
}

/**
 * 单选收藏夹页内浮层正文：与 ModalBottomSheet 版同一份正文，供 [SheetOverlayHost] 托管。
 */
@Composable
fun FavoriteFolderSinglePickerContent(
    title: String,
    subtitle: String?,
    folders: List<FavoriteFolderOption>,
    onDismiss: () -> Unit,
    onToggle: (folderId: Long) -> Unit,
    onCreateFolder: (name: String) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    TingBiliSheetContent(
        title = title,
        subtitle = subtitle,
        contentScrollable = false,
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    ) {
        FavoriteFolderSinglePickerBody(
            folders = folders,
            onToggle = onToggle,
            onCreateClick = { showCreate = true },
        )
    }
    if (showCreate) {
        CreateFolderDialog(
            onConfirm = {
                showCreate = false
                onCreateFolder(it)
            },
            onDismiss = { showCreate = false },
        )
    }
}

private fun formatTrackDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    else String.format(Locale.getDefault(), "%02d:%02d", m, s)
}
