package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val FOLLOW_RESUME_DELAY_MS = 4_000L
private const val DEFAULT_LINE_DURATION_MS = 2_500L

/** 上下 edge fade：DstIn 只做渐隐不改变色相；只盖首尾约 11% 视口。 */
private fun edgeFadeModifier(): Modifier =
    Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.11f to Color.Black,
                    0.89f to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        }

/**
 * 新字幕视口：全屏与小卡共用同一套连续焦点渲染，差异只在配置和锚点。
 *
 * 焦点权重按帧从可见行几何算出，颜色/透明度/缩放全部由同一个权重派生，
 * 因此滚动过程中不会出现「颜色先跳、字号后到」。用户拖动时同样连续。
 */
@Composable
fun <T> SubtitleStage(
    items: List<T>,
    currentIndex: Int,
    navigationGeneration: Int,
    config: SubtitleFocusConfig,
    fontScale: Float,
    positionMs: Long,
    isPlaying: Boolean,
    speed: Float,
    modifier: Modifier = Modifier,
    anchorPx: Dp = Dp.Unspecified,
    lineSpacing: Dp = 2.dp,
    allowDragSuspend: Boolean = false,
    onRowClick: ((Int) -> Unit)? = null,
    key: (index: Int, item: T) -> Any,
    text: (T) -> String,
    startMs: (T) -> Long,
    endMs: (T) -> Long,
    footer: (@Composable () -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val focusStates = remember(items.size) { Array(items.size) { mutableFloatStateOf(0f) } }
    val lastApplied = remember { intArrayOf(Int.MIN_VALUE, Int.MIN_VALUE) }
    var followSuspended by remember { mutableStateOf(false) }
    val smoothPosition = remember { mutableLongStateOf(positionMs) }
    val reportedPosition = remember { mutableLongStateOf(positionMs) }
    val reportedAtNanos = remember { mutableLongStateOf(0L) }

    val itemsNow by rememberUpdatedState(items)
    val currentNow by rememberUpdatedState(currentIndex)
    val generationNow by rememberUpdatedState(navigationGeneration)
    val configNow by rememberUpdatedState(config)
    val playingNow by rememberUpdatedState(isPlaying)
    val speedNow by rememberUpdatedState(speed)
    val startNow by rememberUpdatedState(startMs)
    val endNow by rememberUpdatedState(endMs)
    val suspendedNow by rememberUpdatedState(followSuspended)

    // 每次位置上报都对表，帧间只是线性外推；不再用“偏差超过阈值才校正”，
    // 否则小于阈值的漂移会一直累积，扫光就会落后于真实播放进度。
    LaunchedEffect(positionMs, navigationGeneration) {
        reportedPosition.longValue = positionMs
        reportedAtNanos.longValue = System.nanoTime()
        smoothPosition.longValue = positionMs
    }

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

    // 每帧：以最近一次上报为锚点外推播放时钟 + 从可见行几何算焦点权重。
    LaunchedEffect(listState, items.size) {
        val visible = HashSet<Int>()
        val lastVisible = HashSet<Int>()
        var wasPlaying = playingNow
        var wasSpeed = speedNow
        while (true) {
            withFrameNanos {
                // 暂停/变速的瞬间重置外推锚点，避免把暂停期间的时长算进进度
                if (playingNow != wasPlaying || speedNow != wasSpeed) {
                    reportedPosition.longValue = smoothPosition.longValue
                    reportedAtNanos.longValue = System.nanoTime()
                    wasPlaying = playingNow
                    wasSpeed = speedNow
                }
                val elapsedMs = (System.nanoTime() - reportedAtNanos.longValue)
                    .coerceAtLeast(0L) / 1_000_000f
                // 用户拖动歌词只暂停跟随滚动，不应暂停扫光：扫光永远跟播放时钟走。
                smoothPosition.longValue = if (playingNow) {
                    reportedPosition.longValue + (elapsedMs * speedNow).toLong()
                } else {
                    reportedPosition.longValue
                }
                val info = listState.layoutInfo
                val vpH = info.viewportSize.height
                if (vpH > 0) {
                    val cfg = configNow
                    val isMini = cfg.variant == SubtitleVariant.MINI
                    val anchor = if (isMini) {
                        if (anchorPx != Dp.Unspecified) with(density) { anchorPx.toPx() } else vpH * 0.2f
                    } else {
                        if (anchorPx != Dp.Unspecified) with(density) { anchorPx.toPx() }
                        else vpH * cfg.anchorRatioPercent / 100f
                    }
                    val radiusPx = if (isMini) anchor * 1.3f else vpH * cfg.radiusPercent / 100f
                    visible.clear()
                    info.visibleItemsInfo.forEach { item ->
                        val idx = item.index
                        if (idx !in focusStates.indices) return@forEach
                        visible.add(idx)
                        val e = if (isMini && !cfg.miniGradient) {
                            when {
                                idx == currentNow -> 1f
                                idx == currentNow - 1 -> 0.45f
                                else -> 0.12f
                            }
                        } else {
                            // 锚线对齐的是行顶，焦点距离也必须从行顶量，
                            // 否则当前行与上一行到锚线等距，峰值会落到上一行。
                            LyricFocusMath.weight(kotlin.math.abs(item.offset - anchor), radiusPx)
                        }
                        focusStates[idx].floatValue = e
                    }
                    lastVisible.forEach { idx ->
                        if (idx !in visible && idx in focusStates.indices) focusStates[idx].floatValue = 0f
                    }
                    lastVisible.clear()
                    lastVisible.addAll(visible)
                }
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val topPadding = if (anchorPx != Dp.Unspecified) anchorPx
        else maxHeight * config.anchorRatioPercent / 100f
        val bottomPadding = (maxHeight - topPadding).coerceAtLeast(0.dp)
        // scrollToItem(index, 0) 把行顶放到视口顶端，不是内容 padding 的锚线。
        // 负 offset 让当前行顶正好落在锚线上，焦点权重峰值才会与扫光行是同一行。
        val anchorScrollOffset = -with(density) {
            if (anchorPx != Dp.Unspecified) anchorPx.toPx()
            else maxHeight.toPx() * config.anchorRatioPercent / 100f
        }.toInt()

        SideEffect {
            if (currentIndex !in items.indices || suspendedNow) return@SideEffect
            if (navigationGeneration != lastApplied[1]) {
                listState.requestScrollToItem(currentIndex, scrollOffset = anchorScrollOffset)
                lastApplied[0] = currentIndex
                lastApplied[1] = navigationGeneration
            }
        }

        LaunchedEffect(currentIndex, navigationGeneration, config.variant) {
            if (currentIndex !in items.indices || suspendedNow) return@LaunchedEffect
            if (navigationGeneration != lastApplied[1]) return@LaunchedEffect
            if (lastApplied[0] == currentIndex) return@LaunchedEffect
            lastApplied[0] = currentIndex
            lastApplied[1] = navigationGeneration
            try {
                listState.animateScrollToItem(currentIndex, scrollOffset = anchorScrollOffset)
            } catch (_: CancellationException) {
                // 拖动/下一行/销毁都会取消，恢复后由最后一次输入重新决策
            }
        }

        val style = subtitleStyle(config.variant, fontScale)
        val dimColor = MaterialTheme.colorScheme.onSurfaceVariant
        val brightColor = MaterialTheme.colorScheme.primary
        val isMini = config.variant == SubtitleVariant.MINI

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (config.edgeFade && !isMini) edgeFadeModifier() else Modifier),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(lineSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(items = items, key = { idx, item -> key(idx, item) }) { idx, item ->
                val weight: MutableFloatState = focusStates[idx]
                val e = weight.floatValue
                val scale = LyricFocusMath.lerpFloat(config.scaleMin, config.scaleMax, e)
                val alpha = LyricFocusMath.lerpFloat(0.25f, 1f, e)
                val color = lerp(dimColor, brightColor, e)
                val label = text(item)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .then(if (onRowClick != null) Modifier.clickable { onRowClick(idx) } else Modifier)
                        .padding(horizontal = if (isMini) 2.dp else 12.dp, vertical = if (isMini) 2.dp else 6.dp),
                ) {
                    Text(
                        text = label,
                        style = style,
                        color = color,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (config.sweep && !isMini && idx == currentIndex) {
                        val start = startMs(item)
                        val fallback = items.getOrNull(idx + 1)?.let { startMs(it) }?.takeIf { it > start }
                            ?: (start + DEFAULT_LINE_DURATION_MS)
                        KaraokeSweep(
                            text = label,
                            style = style,
                            progress = {
                                LyricFocusMath.lineProgress(
                                    smoothPosition.longValue,
                                    start,
                                    endMs(item),
                                    fallback,
                                )
                            },
                        )
                    }
                }
                }
            }
            if (footer != null) {
                item(key = "subtitle-footer") { footer() }
            }
        }
        if (config.showAnchorLine && config.variant == SubtitleVariant.FULLSCREEN) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .offset(y = topPadding)
                    .background(brightColor.copy(alpha = 0.85f)),
            )
        }
    }
}

/** 排印公式与设置页预览同源：全屏 16sp×1.25，小卡 14sp×1.1，字号与行高同倍放大。 */
@Composable
private fun subtitleStyle(variant: SubtitleVariant, fontScale: Float): androidx.compose.ui.text.TextStyle {
    val base = if (variant == SubtitleVariant.MINI) {
        MaterialTheme.typography.bodyMedium
    } else {
        MaterialTheme.typography.titleMedium
    }
    val factor = if (variant == SubtitleVariant.MINI) 1.1f * fontScale else 1.25f * fontScale
    return base.copy(fontSize = base.fontSize * factor, lineHeight = base.lineHeight * factor)
}