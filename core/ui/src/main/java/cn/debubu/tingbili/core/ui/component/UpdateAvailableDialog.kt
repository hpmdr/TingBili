package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 发现新版本弹窗（启动自动检查与设置页手动检查共用）：
 * 标题 tag + 可滚动 body（release notes 全文）+ 三个动作。
 * 统一走 [TingBiliCenteredDialog]（同窗口居中、正文按剩余高度滚动、按钮 FlowRow 换行），
 * 矮窗/大字体/长更新日志都不会把「立即下载/取消」挤出屏幕。
 *
 * "不再提醒"只记远端发布时间（不记 tag）：tag 手滑打错重发时时间会变，照样能再弹。
 */
@Composable
fun UpdateAvailableDialog(
    tag: String,
    body: String,
    onSkipRelease: () -> Unit,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
) {
    TingBiliCenteredDialog(
        title = "发现新版本 🎉",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tag, fontWeight = FontWeight.SemiBold)
                if (body.isNotBlank()) {
                    Text(
                        body,
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onSkipRelease,
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(
                        "不再提醒此版",
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        },
        actions = {
            TextButton(onClick = onDismiss) { Text("取消") }
            TextButton(onClick = onDownload) { Text("立即下载") }
        },
    )
}
