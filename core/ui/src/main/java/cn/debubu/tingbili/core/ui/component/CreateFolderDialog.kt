package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp

@Composable
fun CreateFolderDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    title: String = "新建收藏夹",
    initialName: String = "",
    confirmLabel: String = "创建",
    name: String? = null,
    onNameChange: (String) -> Unit = {},
) {
    var internalName by rememberSaveable(initialName) { mutableStateOf(initialName) }
    val currentName = name ?: internalName
    val trimmed = currentName.trim()
    // 调用方传入 name 时由外部（如 VM）持有跨弹簧分支状态，其余场景保留组件内 rememberSaveable
    val updateName: (String) -> Unit = { value ->
        if (name == null) internalName = value else onNameChange(value)
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val compactHeight = LocalCompactHeight.current
    val dismiss = {
        keyboard?.hide()
        onDismiss()
    }
    val confirm = {
        keyboard?.hide()
        onConfirm(trimmed)
    }
    if (compactHeight) {
        // 矮窗（手机横屏）键盘弹出后可用高度很小：用无拖拽柄的紧凑单行布局，输入框与按钮始终同屏
        SheetOverlayHost(onDismiss = dismiss, centered = true, showHandle = false) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = currentName,
                        onValueChange = updateName,
                        singleLine = true,
                        placeholder = { Text("收藏夹名称") },
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = dismiss) { Text("取消") }
                    TextButton(
                        enabled = trimmed.isNotEmpty(),
                        onClick = confirm,
                    ) { Text(confirmLabel) }
                }
            }
        }
    } else {
        TingBiliCenteredDialog(
            title = title,
            onDismiss = dismiss,
            content = {
                OutlinedTextField(
                    value = currentName,
                    onValueChange = updateName,
                    singleLine = true,
                    placeholder = { Text("收藏夹名称") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            actions = {
                TextButton(onClick = dismiss) { Text("取消") }
                TextButton(
                    enabled = trimmed.isNotEmpty(),
                    onClick = confirm,
                ) { Text(confirmLabel) }
            },
        )
    }
}
