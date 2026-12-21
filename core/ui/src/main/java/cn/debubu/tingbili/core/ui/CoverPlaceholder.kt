package cn.debubu.tingbili.core.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter

/**
 * 封面/头像加载占位：纯色块随主题走（明暗、品牌色板），不写死灰色。
 * 与全局 crossfade（TingBiliApp 的 ImageLoader 默认）配合：图片未到先显色块、
 * 到后淡入，避免透明空白框闪（列表滚动进新区域、详情头部最明显）。
 */
@Composable
fun rememberCoverPlaceholderPainter(): Painter {
    val color = MaterialTheme.colorScheme.surfaceVariant
    return remember(color) { ColorPainter(color) }
}
