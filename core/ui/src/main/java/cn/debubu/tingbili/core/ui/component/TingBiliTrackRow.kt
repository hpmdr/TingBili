package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.formatDurationMs

/**
 * 统一播放列表行（播放页章节 / 详情分P / 手动收藏夹共用骨架）：
 * 普通态是干净的文字行；当前行（[selected]）用粉色渐变卡片 + 音波动画 + 「播放中/暂停中」标签，
 * 暂停时音波静止、标签同步切为「暂停中」，与封面角标口径一致。
 * [emphasized] 是「上次听到」弱一档：同款卡片底+粉标题，但槽位保留序号、无音波无角标，
 * 只在当前行不存在时标出历史落点（调用方负责两者互斥）。列表层请给横向 contentPadding 并统一行间距。
 */
@Composable
fun TingBiliTrackRow(
    slotText: String,
    title: String,
    selected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    metaLabel: String? = null,
    progressLabel: String? = null,
    durationMs: Long = 0L,
    isPending: Boolean = false,
    titleMaxLines: Int = 1,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(16.dp)
    val cardHighlighted = selected || emphasized
    val highlight = if (cardHighlighted) {
        Modifier
            .background(
                brush = Brush.horizontalGradient(
                    listOf(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), MaterialTheme.colorScheme.primary.copy(alpha = 0.05f)),
                ),
                shape = shape,
            )
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)), shape)
    } else Modifier
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(highlight)
            .clip(shape)
            .clickable(enabled = !isPending, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
            if (isPending) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            } else if (selected) {
                TingBiliPlayingEqBars(isPlaying = isPlaying)
            } else {
                Text(
                    text = slotText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (cardHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (cardHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (selected) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        // 加载中（换页起播）不是暂停，仍显示播放中；与角标的三字宽度一致，不跳宽
                        text = if (isPending || isPlaying) "播放中" else "暂停中",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            metaLabel?.let { meta ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (cardHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            progressLabel?.let { progress ->
                Spacer(Modifier.height(2.dp))
                Text(
                    text = progress,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (durationMs > 0L) {
            Text(
                text = formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = if (cardHighlighted) MaterialTheme.colorScheme.primary.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
        trailing?.invoke()
    }
}
