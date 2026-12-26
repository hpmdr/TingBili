package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType

/**
 * 外观页宽内容左侧的实时主题预览卡（ADAPTIVE_REFLOW_PLAN §3 页 7 / §10.7）：
 * 全部用当前生效的 `MaterialTheme.colorScheme` 渲染迷你顶栏 / 示例卡 / 分段 / 进度条 / 迷你播放条，
 * 深色、AMOLED 纯黑、主题色与动态取色切换时随主题即时更新；不写死任何颜色。
 */
@Composable
internal fun ThemePreviewCard(
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shape = TingBiliShapes.xLarge
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(TingBiliDimens.space4)
            .clearAndSetSemantics { contentDescription = "主题实时预览" },
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        Text(
            text = "实时预览",
            style = typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
        )

        // 迷你顶栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TingBiliShapes.medium)
                .background(scheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(TingBiliShapes.full)
                    .background(scheme.primary),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "听视频",
                style = typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(TingBiliShapes.full)
                    .background(scheme.primaryContainer),
            )
        }

        // 示例卡片 + 进度条
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TingBiliShapes.large)
                .background(scheme.surfaceContainerHigh)
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(TingBiliShapes.medium)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "听",
                        style = typography.labelLarge,
                        color = scheme.onPrimaryContainer,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "示例卡片",
                        style = typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "副标题跟随主题角色",
                        style = typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(TingBiliShapes.full)
                    .background(scheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(6.dp)
                        .clip(TingBiliShapes.full)
                        .background(scheme.primary),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "01:24",
                    style = TingBiliType.numericOf(typography.bodySmall),
                    color = scheme.onSurfaceVariant,
                )
                Text(
                    text = "03:40",
                    style = TingBiliType.numericOf(typography.bodySmall),
                    color = scheme.onSurfaceVariant,
                )
            }
        }

        // 迷你分段
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TingBiliShapes.medium)
                .background(scheme.surfaceContainerHighest)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(TingBiliShapes.small)
                    .background(scheme.primary)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "浅色",
                    style = typography.labelMedium,
                    color = scheme.onPrimary,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(TingBiliShapes.small)
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "深色",
                    style = typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }

        // 迷你播放条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(TingBiliShapes.large)
                .background(scheme.surfaceContainerHigh)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(TingBiliShapes.medium)
                    .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "听",
                    style = typography.labelLarge,
                    color = scheme.onSecondaryContainer,
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "正在播放",
                    style = typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "示例章节名称",
                    style = typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(TingBiliShapes.full)
                    .background(scheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
