package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/**
 * 悬浮「定位当前」胶囊：播放列表里当前项不在屏内时显示，一键回到正在播放。
 * 与播放页章节列表的定位按钮完全一致，各列表页共用。
 */
@Composable
fun TingBiliLocateCurrentButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // R5: 触达区扩到 48dp（视觉胶囊不变），避免 34dp 高不达标
    Box(
        modifier = modifier
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .clip(TingBiliShapes.full)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(TingBiliShapes.full)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "定位当前",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/**
 * 全页列表里的「定位当前」浮层：贴 840dp 居中内容列右缘（而不是贴整屏右边），
 * 底部避开迷你播放条。调用方只需在页面根 BoxScope 里放本组件，空余区域不拦截手势。
 */
@Composable
fun BoxScope.TingBiliLocateCurrentButtonOverlay(
    onClick: () -> Unit,
    contentMaxWidth: Dp = 840.dp,
    bottomPadding: Dp? = null,
    endMargin: Dp = 16.dp,
) {
    val resolvedBottomPadding = bottomPadding ?: (MiniPlayerClearance + 12.dp)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val sideInset = ((maxWidth - contentMaxWidth) / 2).coerceAtLeast(0.dp)
        TingBiliLocateCurrentButton(
            onClick = onClick,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = sideInset + endMargin, bottom = resolvedBottomPadding),
        )
    }
}
