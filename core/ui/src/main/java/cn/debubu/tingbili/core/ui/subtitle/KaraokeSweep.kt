package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign

/**
 * 当前行的行内软边扫光：底层是焦点色文字，上层叠一份亮字，
 * 用一条有限宽度的横向 alpha 渐变带随播放进度扫过字形，而不是硬裁切。
 *
 * 对齐 temp/lyric-scroll-demo.html 组合模式（⑤）：扫光层与焦点同色（主题粉），
 * 只在“唱到哪亮到哪”的位置上叠一道软边亮波，而不是整块变白。
 *
 * [progress] 在 draw lambda 里读取，只有当前行会创建这一层；关掉开关时调用方不显示本组件。
 */
@Composable
fun KaraokeSweep(
    text: String,
    style: TextStyle,
    progress: () -> Float,
    modifier: Modifier = Modifier,
    litColor: Color = Color.White,
    textAlign: TextAlign = TextAlign.Center,
    maxLines: Int = 2,
) {
    androidx.compose.material3.Text(
        text = text,
        style = style,
        color = litColor,
        textAlign = textAlign,
        maxLines = maxLines,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val w = size.width
                if (w <= 0f) return@drawWithContent
                val p = progress().coerceIn(0f, 1f)
                // 软边从 -20% 走到 100%，边缘宽 14%；p=0 时整行未被点亮。
                val cut = (-0.2f + 1.2f * p) * w
                val edge = 0.14f * w
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Black,
                        ((cut - edge) / w).coerceIn(0f, 1f) to Color.Black,
                        (cut / w).coerceIn(0f, 1f) to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}
