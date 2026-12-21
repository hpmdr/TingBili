package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp

/**
 * 封面左下角的「播放中/暂停中」角标：深色半透明底保对比，音波+文字用主题色强调。
 * 暂停时音波静止、文案切为「暂停中」，与播放页章节行（TingBiliTrackRow）口径一致。
 *
 * 对齐做法：labelSmall 默认行高大于字号，文字盒里上下各有一截行高空白，
 * 直接与固定高度的音波居中对齐会视觉错位。故这里用 trim 双侧修剪行高余量、
 * 关字体内边距，让文字测量高度回到字形高度；音波画布同步取字号大小，
 * 底边画法下正好与汉字字底齐平。不用 offset/padding 补丁对齐。
 */
@Composable
fun TingBiliPlayingChip(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val baseStyle = MaterialTheme.typography.labelSmall
    val textStyle = remember(baseStyle) {
        baseStyle.copy(
            lineHeight = baseStyle.fontSize,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both,
            ),
        )
    }
    // 音波画布取字号尺寸（sp→dp 随字体缩放一起放大，保持与文字同高）
    val eqSize = with(LocalDensity.current) { textStyle.fontSize.toDp() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            // 文字修剪后行高变矮，竖向内边距补足，总高与修剪前基本一致
            .padding(horizontal = 6.dp, vertical = 5.dp),
    ) {
        TingBiliPlayingEqBars(
            isPlaying = isPlaying,
            color = primary,
            canvasSize = eqSize,
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = if (isPlaying) "播放中" else "暂停中",
            style = textStyle,
            color = primary,
        )
    }
}
