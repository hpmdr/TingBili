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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreInterceptKeyBeforeSoftKeyboard
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
    // 非紧凑分支（平板/竖屏居中弹层）跟踪输入聚焦：悬浮键盘不报 WindowInsets.ime，
    // 聚焦且未按 back 收起键盘时交由 SheetOverlayHost 预留底部半屏，避免面板被键盘盖住。
    var nameFocused by remember { mutableStateOf(false) }
    var keyboardHiddenByBack by remember { mutableStateOf(false) }
    val inputFocusedForIme = nameFocused && !keyboardHiddenByBack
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
            inputFocused = inputFocusedForIme,
            content = {
                OutlinedTextField(
                    value = currentName,
                    onValueChange = updateName,
                    singleLine = true,
                    placeholder = { Text("收藏夹名称") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged {
                            nameFocused = it.isFocused
                            if (it.isFocused) keyboardHiddenByBack = false
                        }
                        // 悬浮键盘下 BACK 在 IME 消费前经过 pre-IME 阶段：只观察不消费，
                        // 命中即把悬浮键盘兜底预留归零（键盘收起后面板回正）；再点输入框恢复。
                        .onPreInterceptKeyBeforeSoftKeyboard { event ->
                            if (nameFocused && event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                                keyboardHiddenByBack = true
                            }
                            false
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Press) {
                                        // 恢复路径假设：点击已聚焦输入框会重弹键盘（此时 onFocusChanged 不再触发，
                                        // 靠 press 清标记恢复预留）。若某输入法点击已聚焦框不重弹键盘，
                                        // press 清标记后面板上浮、底部留白半屏预留，属该假设外的已知表现。
                                        keyboardHiddenByBack = false
                                    }
                                }
                            }
                        },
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
