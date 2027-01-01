package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 居中弹层底座：与页面同窗口，复用 [SheetOverlayHost] 的尺寸/安全区/键盘与返回键处理。
 * 标题与底部操作区固定，正文区按剩余高度自动滚动，避免矮窗/大字体/键盘把按钮挤出屏幕。
 * [inputFocused] 由含文本输入的弹层传入（透传 [SheetOverlayHost]）：docked 键盘由根
 * `imePadding()` 压缩可用高；悬浮键盘不报 IME 时触发底部半屏预留，避免输入框与操作区被盖。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TingBiliCenteredDialog(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    inputFocused: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    SheetOverlayHost(onDismiss = onDismiss, centered = true, inputFocused = inputFocused) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 20.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
            Column(
                modifier = Modifier
                    .padding(top = 12.dp)
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                content = content,
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp),
                horizontalArrangement = Arrangement.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                actions()
            }
        }
    }
}
