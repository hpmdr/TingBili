package cn.debubu.tingbili.core.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 正在播放的三段音波小动画：方形画布画药丸竖条，竖条贴画布底部。
 * 播放中按比例跳动、暂停时停在不齐的静止高度；状态在绘制阶段读取，只重绘不重组。
 * 纯装饰，调用方行内已有「正在播放」语义文案时无需再加无障碍描述。
 * [canvasSize] 默认 16dp；与文字同行的场景传字号大小，让音波底边与字形底边对齐。
 * 条宽/间距按画布比例缩放，缩小画布不会溢出。
 */
@Composable
fun TingBiliPlayingEqBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    canvasSize: Dp = 16.dp,
) {
    val durationsMs = listOf(520, 380, 610)
    val pausedLevels = listOf(0.35f, 0.6f, 0.45f)
    val levels: List<State<Float>> = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "playing-eq")
        durationsMs.mapIndexed { index, durationMs ->
            transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    tween(durationMs, easing = FastOutSlowInEasing),
                    RepeatMode.Reverse,
                ),
                label = "eq$index",
            )
        }
    } else {
        listOf(
            remember { mutableFloatStateOf(pausedLevels[0]) },
            remember { mutableFloatStateOf(pausedLevels[1]) },
            remember { mutableFloatStateOf(pausedLevels[2]) },
        )
    }
    Canvas(modifier = modifier.size(canvasSize)) {
        // 条宽/间距按 16dp 基准比例缩放画布宽，任意 canvasSize 下都不溢出
        val barWidthPx = size.width * (3f / 16f)
        val gapPx = size.width * (2.5f / 16f)
        val totalWidthPx = barWidthPx * levels.size + gapPx * (levels.size - 1)
        var x = (size.width - totalWidthPx) / 2f
        val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)
        levels.forEach { level ->
            val barHeightPx = size.height * level.value.coerceIn(0.1f, 1f)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, size.height - barHeightPx),
                size = Size(barWidthPx, barHeightPx),
                cornerRadius = corner,
            )
            x += barWidthPx + gapPx
        }
    }
}
