package cn.debubu.tingbili.core.ui.component

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * 统一确认框：危险操作使用 Error 色，普通确认沿用主题主色。
 * 走 [TingBiliCenteredDialog]：同窗口居中、长正文自动滚动、按钮 FlowRow 换行，矮窗/大字体可达。
 * 本身无输入：底层页面 IME 弹起时由居中底座在显示时先收起键盘并清焦点（见 [TingBiliCenteredDialog]），
 * 取消/确认按钮不被悬浮键盘盖住；无键盘时该处理为 no-op，外观不变。
 */
@Composable
fun TingBiliConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String = "取消",
    destructive: Boolean = false,
) {
    val confirmColor = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified
    TingBiliCenteredDialog(
        title = title,
        onDismiss = onDismiss,
        content = {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        actions = {
            TextButton(onClick = onDismiss) { Text(dismissLabel) }
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = confirmColor),
            ) { Text(confirmLabel) }
        },
    )
}
