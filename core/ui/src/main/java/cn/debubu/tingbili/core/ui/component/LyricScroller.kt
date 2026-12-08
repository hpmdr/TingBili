package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 歌词行的视觉层级：当前行 / 近邻下文 / 已播或远期。小卡与全屏共用同一套判定。 */
enum class LyricTone { Current, Near, Faded }

/** 当前行之后仍算“近邻”的行数；已播行与更远的后文同档（都淡化） */
private const val NEAR_COUNT = 3

private fun lyricToneOf(index: Int, currentIndex: Int): LyricTone = when {
    index == currentIndex -> LyricTone.Current
    index in (currentIndex + 1)..(currentIndex + NEAR_COUNT) -> LyricTone.Near
    else -> LyricTone.Faded
}

/** 用户手动接管后，静置这么久再回到高亮行 */
private const val FOLLOW_RESUME_DELAY_MS = 4_000L

/** 上下 edge fade：DstIn 只做渐隐不改变色相；fade 只盖首尾半行，不吃有效阅读区 */
private fun fadeModifier(fadeFraction: Float): Modifier {
    if (fadeFraction <= 0f) return Modifier
    return Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    fadeFraction to Color.Black,
                    1f - fadeFraction to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }
}

/**
 * 统一歌词滚动视口：小卡与全屏共用，只有参数差异。
 *
 * 没有窗口切片分支——列表永远是全量歌词，当前行的顶边锚在 [anchorRatio] 处。
 * 内容上下 padding 恰好等于锚线高度，因此定位不需要先测量再补偿：
 * requestScrollToItem(idx, 0) / animateScrollToItem(idx, 0) 一次到位。
 *
 * 时序：SNAP 在 SideEffect 里提交（与高亮换行同帧，LaunchedEffect 会晚一帧）；
 * SMOOTH 在 LaunchedEffect 里用官方 animateScrollToItem，key 变化自动取消上一段动画。
 * 导航（generation 变化）强制 SNAP，不飞越长距离（该 API 的 spring 会随距离拉长）。
 */
@Composable
fun <T> LyricScroller(
    items: List<T>,
    currentIndex: Int,
    navigationGeneration: Int,
    mode: LyricScrollMode = LyricScrollMode.SMOOTH,
    anchorRatio: Float = 1f / 3f,
    key: (index: Int, item: T) -> Any,
    modifier: Modifier = Modifier,
    lineSpacing: Dp = 2.dp,
    fadeFraction: Float = 0f,
    /** 只在全屏启用：小卡整卡点击进全屏，不接管拖动 */
    allowDragSuspend: Boolean = false,
    footer: (@Composable () -> Unit)? = null,
    row: @Composable (index: Int, item: T, tone: LyricTone) -> Unit,
) {
    val listState = rememberLazyListState()
    // [0] = 上次应用的行号，[1] = 上次应用的 generation；刻意不是 snapshot state，避免写 state 触发重组循环
    val lastApplied = remember { intArrayOf(Int.MIN_VALUE, Int.MIN_VALUE) }
    var followSuspended by remember { mutableStateOf(false) }
    val modeNow by rememberUpdatedState(mode)
    val suspendedNow by rememberUpdatedState(followSuspended)

    LaunchedEffect(listState, allowDragSuspend) {
        if (!allowDragSuspend) {
            followSuspended = false
            return@LaunchedEffect
        }
        var resumeJob: Job? = null
        try {
            listState.interactionSource.interactions.collect { interaction ->
                when (interaction) {
                    is DragInteraction.Start -> {
                        resumeJob?.cancel()
                        resumeJob = null
                        followSuspended = true
                    }
                    is DragInteraction.Stop, is DragInteraction.Cancel -> {
                        resumeJob?.cancel()
                        resumeJob = launch {
                            // 惯性滚动走完再开始计时，避免还在滑就被拽回高亮
                            snapshotFlow { listState.isScrollInProgress }.first { !it }
                            delay(FOLLOW_RESUME_DELAY_MS)
                            followSuspended = false
                        }
                    }
                }
            }
        } finally {
            resumeJob?.cancel()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val topPadding = maxHeight * anchorRatio
        val bottomPadding = maxHeight * (1f - anchorRatio)

        SideEffect {
            val cmd = LyricScrollPolicy.decide(
                currentIndex, items.size, navigationGeneration, modeNow, suspendedNow,
                lastApplied[0], lastApplied[1],
            )
            if (cmd == LyricScrollCommand.SNAP && !suspendedNow) {
                listState.requestScrollToItem(currentIndex, scrollOffset = 0)
                lastApplied[0] = currentIndex
                lastApplied[1] = navigationGeneration
            }
        }

        LaunchedEffect(currentIndex, navigationGeneration, mode, followSuspended) {
            val cmd = LyricScrollPolicy.decide(
                currentIndex, items.size, navigationGeneration, mode, followSuspended,
                lastApplied[0], lastApplied[1],
            )
            if (cmd != LyricScrollCommand.SMOOTH) return@LaunchedEffect
            lastApplied[0] = currentIndex
            lastApplied[1] = navigationGeneration
            try {
                listState.animateScrollToItem(currentIndex, scrollOffset = 0)
            } catch (_: CancellationException) {
                // 用户拖动 / 下一行到来 / 组合销毁都会取消；恢复后由最后一次输入重新决策
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().then(fadeModifier(fadeFraction)),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(lineSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(items = items, key = { idx, item -> key(idx, item) }) { idx, item ->
                row(idx, item, lyricToneOf(idx, currentIndex))
            }
            if (footer != null) {
                item(key = "lyric-footer") { footer() }
            }
        }
    }
}