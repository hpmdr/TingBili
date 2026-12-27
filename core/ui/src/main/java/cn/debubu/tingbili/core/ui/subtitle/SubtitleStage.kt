package cn.debubu.tingbili.core.ui.subtitle

import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

private const val FOLLOW_RESUME_DELAY_MS = 4_000L
private const val DEFAULT_LINE_DURATION_MS = 2_500L
private const val TOP_SPACER_KEY = "subtitle-top-spacer"
private const val BOTTOM_SPACER_KEY = "subtitle-bottom-spacer"
private const val FOOTER_KEY = "subtitle-footer"

/**
 * 上下 edge fade：只盖首尾约 11% 视口（与 demo 一致），小卡与全屏共用。
 * 之前是 DstIn 离屏（每帧全视口 offscreen + 新建 brush）；歌词区背后是纯色底，
 * 等价于直接罩一层底色渐变（SrcOver，无 offscreen），brush 只随主题变、remember 缓存。
 * 小卡底是 surfaceContainer 55% 透明叠在页面 bg 上，渐隐用同样的合成色，避免边缘发黑一圈。
 */
@Composable
private fun edgeFadeModifier(miniCard: Boolean): Modifier {
    val background = MaterialTheme.colorScheme.background
    val surfaceContainer = MaterialTheme.colorScheme.surfaceContainer
    val bg = remember(background, surfaceContainer, miniCard) {
        if (miniCard) {
            surfaceContainer.copy(alpha = 0.55f).compositeOver(background)
        } else {
            background
        }
    }
    // 用 bg.copy(alpha=0) 而不是 Transparent：避免经黑色的插值发灰边。
    val scrim = remember(bg) {
        Brush.verticalGradient(
            0f to bg,
            0.11f to bg.copy(alpha = 0f),
            0.89f to bg.copy(alpha = 0f),
            1f to bg,
        )
    }
    return Modifier.drawWithContent {
        drawContent()
        drawRect(brush = scrim)
    }
}

/**
 * 静态权重刷新：按当前可见行几何重算焦点权重，供静态模式落位与返回动画逐帧复用。
 * 与帧循环顺滑开分支同公式（[LyricFocusMath.anchoredFocus]，增益纯由几何决定、
 * 不再按下标锁行）；不可见行清零。[spacingPx] 为行间距像素值，行高增益范围取
 * item.size + spacingPx。
 */
private fun refreshStaticWeights(
    weights: Array<MutableFloatState>,
    visible: List<LazyListItemInfo>,
    anchorLinePx: Float,
    radiusPx: Float,
    seen: HashSet<Int>,
    shiftPx: Float = 0f,
    spacingPx: Float = 0f,
) {
    seen.clear()
    visible.forEach { item ->
        val idx = item.index - 1
        if (idx !in weights.indices) return@forEach
        seen.add(idx)
        val center = item.offset + item.size / 2f + shiftPx
        val base = LyricFocusMath.weight(kotlin.math.abs(center - anchorLinePx), radiusPx)
        val topDistance = item.offset + shiftPx - anchorLinePx
        val e = LyricFocusMath.anchoredFocus(base, topDistance, item.size + spacingPx)
        val w = weights[idx]
        if (LyricFocusMath.focusChanged(w.floatValue, e)) w.floatValue = e
    }
    weights.forEachIndexed { idx, w ->
        if (idx !in seen && w.floatValue != 0f) w.floatValue = 0f
    }
}

/**
 * 字幕视口：全屏与小卡共用同一套连续焦点渲染，差异只在配置和锚点。
 *
 * 对齐 temp/lyric-scroll-demo.html 组合模式（⑤）：
 * - 滚动：每帧把当前行行顶向锚线指数逼近（k = 1-exp(-dt*16)，切行约 0.33s 收敛）；拖动后 4 秒自动回归
 *   走一次短暂动画（静态模式同样只在回归这一次动起来），切歌/跳转仍直接 SNAP；
 * - 焦点：每帧按可见行中心到锚线的像素距离算 e，颜色/透明度/缩放全由 e 派生；
 * - 扫光：当前行双层叠加，软边随播放时钟扫过，拖动暂停跟随也不停扫光。
 *
 * 锚定用 demo 同款上下 spacer 占位条（而不是 contentPadding）：LazyColumn 的
 * visibleItemsInfo.offset 是相对内边距边缘的，用 contentPadding 锚定会让
 * offset=锚点 收敛到 视口顶+padding+锚点 = 两倍锚点处。spacer 让行坐标与锚点
 * 同处内容坐标系，与 demo 的 targetScroll = 行顶 - 锚点完全一致。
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
    /** 扫光偏移（ms；正数提前、负数延后，只影响扫光进度，不影响行切换与滚动） */
    sweepOffsetMs: Long = 0L,
    onRowClick: ((Int) -> Unit)? = null,
    key: (index: Int, item: T) -> Any,
    text: (T) -> String,
    startMs: (T) -> Long,
    endMs: (T) -> Long,
    footer: (@Composable () -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val weights = remember(items.size) { Array(items.size) { mutableFloatStateOf(0f) } }
    var followSuspended by remember { mutableStateOf(false) }
    val autoReturningState = remember { mutableStateOf(false) }
    val smoothClock = remember { mutableLongStateOf(positionMs) }
    val clockBase = remember { mutableLongStateOf(positionMs) }
    val clockBaseNanos = remember { mutableLongStateOf(System.nanoTime()) }

    val itemsNow by rememberUpdatedState(items)
    val currentNow by rememberUpdatedState(currentIndex)
    val configNow by rememberUpdatedState(config)
    val playingNow by rememberUpdatedState(isPlaying)
    val speedNow by rememberUpdatedState(speed)
    val startNow by rememberUpdatedState(startMs)
    val endNow by rememberUpdatedState(endMs)
    val anchorParamNow by rememberUpdatedState(anchorPx)
    val spacingNow by rememberUpdatedState(lineSpacing)
    val suspendedNow by rememberUpdatedState(followSuspended)
    val navGenNow by rememberUpdatedState(navigationGeneration)
    val sweepOffsetNow by rememberUpdatedState(sweepOffsetMs)

    // 每次位置上报都对表：帧间按播放速度外推，保证扫光平滑。
    LaunchedEffect(positionMs, navigationGeneration) {
        clockBase.longValue = positionMs
        clockBaseNanos.longValue = System.nanoTime()
        smoothClock.longValue = positionMs
    }

    // 切轨/换曲/跳转代数变化：直接 SNAP 到当前行，不飞越长距离。
    // 歌词行 i 对应 item 下标 i+1（下标 0 是顶部 spacer）。
    // 注意 scrollToItem(index, s) 是 S = 内容坐标 + s：行顶落到锚线要传 -anchor。
    LaunchedEffect(navigationGeneration, items.size) {
        if (currentIndex !in items.indices) return@LaunchedEffect
        try {
            val vpH = listState.layoutInfo.viewportSize.height
            val anchorInt = if (anchorParamNow != Dp.Unspecified) {
                with(density) { anchorParamNow.roundToPx() }
            } else {
                (vpH * configNow.anchorRatioPercent / 100f).roundToInt()
            }
            listState.scrollToItem(currentIndex + 1, scrollOffset = -anchorInt)
        } catch (_: CancellationException) {
        }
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
                            var animated = false
                            val cur = currentNow
                            if (cur in itemsNow.indices) {
                                val vpH = listState.layoutInfo.viewportSize.height
                                if (vpH > 0) {
                                    val anchorLinePx = if (anchorParamNow != Dp.Unspecified) {
                                        with(density) { anchorParamNow.toPx() }
                                    } else {
                                        vpH * configNow.anchorRatioPercent / 100f
                                    }
                                    val row = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == cur + 1 }
                                    if (row == null || kotlin.math.abs(row.offset - anchorLinePx) >= 1f) {
                                        val anchorInt = if (anchorParamNow != Dp.Unspecified) {
                                            with(density) { anchorParamNow.roundToPx() }
                                        } else {
                                            (vpH * configNow.anchorRatioPercent / 100f).roundToInt()
                                        }
                                        animated = true
                                        // 先置动画态再放开 followSuspended：帧循环/静态分支看到 false
                                        // 时不会再走 scrollToItem 直跳，而是只更新权重，由动画驱动滚动。
                                        autoReturningState.value = true
                                        followSuspended = false
                                        var weightJob: Job? = null
                                        if (configNow.staticMode) {
                                            // 静态模式平时无帧循环；仅回归动画这几百毫秒临时逐帧刷权重，
                                            // 动画结束立即取消，恢复静态零帧。
                                            weightJob = launch {
                                                val seen = HashSet<Int>(32)
                                                while (autoReturningState.value) {
                                                    withFrameNanos {
                                                        val info = listState.layoutInfo
                                                        val vh = info.viewportSize.height
                                                        if (vh > 0) {
                                                            val cfg = configNow
                                                            val anchor = if (anchorParamNow != Dp.Unspecified) {
                                                                with(density) { anchorParamNow.toPx() }
                                                            } else {
                                                                vh * cfg.anchorRatioPercent / 100f
                                                            }
                                                            refreshStaticWeights(
                                                                weights = weights,
                                                                visible = info.visibleItemsInfo,
                                                                anchorLinePx = anchor,
                                                                radiusPx = vh * cfg.radiusPercent / 100f,
                                                                seen = seen,
                                                                spacingPx = with(density) { spacingNow.toPx() },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        try {
                                            listState.animateScrollToItem(cur + 1, scrollOffset = -anchorInt)
                                        } finally {
                                            weightJob?.cancel()
                                            autoReturningState.value = false
                                        }
                                    }
                                }
                            }
                            if (!animated) {
                                followSuspended = false
                            }
                        }
                    }
                }
            }
        } finally {
            resumeJob?.cancel()
        }
    }

    // 静态模式：无动画闪现。行切换/切歌/跳转/调参时先按预测几何写权重再 SNAP，
    // 缩放与滚动同帧落定（否则出现"先滚动、后缩放"的两拍错位）；落位后再读 settled 几何
    // 纠偏一次（处理新滚入的行与残差），行间零帧。公式与均衡同源：当前锁 1、
    // 其余按离锚线距离连续衰减封顶 0.5。拖动浏览保留，松手 4 秒后与普通模式一样平滑滚回。
    // 扫光层调用点另行门控（静态永不画）；miniGradient 在静态下恒走连续分支。
    if (config.staticMode) {
        val autoReturning = autoReturningState.value
        LaunchedEffect(
            currentIndex, items.size, navigationGeneration, followSuspended, autoReturning,
            config.staticMode, config.anchorRatioPercent, config.radiusPercent, anchorPx,
            lineSpacing, fontScale,
        ) {
            if (autoReturning) return@LaunchedEffect
            if (listState.isScrollInProgress) return@LaunchedEffect
            if (followSuspended) return@LaunchedEffect
            // 切歌首帧 LazyColumn 可能尚未量测（vpH=0）：此时读几何全是错的，
            // 且静态无帧循环自愈，必须等布局就绪再动手（最多 10 帧，还不好就等下次 key 变化）。
            var layWaits = 0
            while (listState.layoutInfo.viewportSize.height <= 0 && layWaits < 10) {
                withFrameNanos { }
                if (listState.isScrollInProgress || followSuspended) return@LaunchedEffect
                layWaits++
            }
            if (listState.layoutInfo.viewportSize.height <= 0) return@LaunchedEffect
            val cur = currentIndex
            // 与帧循环同公式的一次性版本（增益纯由几何决定，cur 非法时同样适用）；
            // 不可见行清零。shiftPx 用于 SNAP 前的预测（纯平移下精确，行高不变）。
            fun applyStaticWeights(
                visible: List<LazyListItemInfo>,
                anchorLinePx: Float,
                radiusPx: Float,
                shiftPx: Float = 0f,
            ) {
                refreshStaticWeights(
                    weights, visible, anchorLinePx, radiusPx, HashSet(32), shiftPx,
                    spacingPx = with(density) { spacingNow.toPx() },
                )
            }
            val anchorTarget = if (anchorParamNow != Dp.Unspecified) {
                with(density) { anchorParamNow.toPx() }
            } else {
                listState.layoutInfo.viewportSize.height * configNow.anchorRatioPercent / 100f
            }
            if (cur in items.indices) {
                val before = listState.layoutInfo.visibleItemsInfo
                val preRow = before.firstOrNull { it.index == cur + 1 }
                if (preRow == null || kotlin.math.abs(preRow.offset - anchorTarget) >= 1f) {
                    if (preRow != null) {
                        // 预测先行：滚动是纯平移，新偏移 = 旧偏移 + D（D = 锚线 - 当前行顶），
                        // 行高不变故预测几何精确，缩放与 SNAP 同一帧落定。
                        val vpH = listState.layoutInfo.viewportSize.height
                        val d = anchorTarget - preRow.offset.toFloat()
                        applyStaticWeights(
                            before, anchorTarget,
                            vpH * configNow.radiusPercent / 100f, d,
                        )
                    } else {
                        // 远跳（当前行不可见）：二进制先行与老静态同观感，落位后纠偏。
                        weights.forEachIndexed { idx, w ->
                            val e = if (idx == cur) 1f else 0f
                            if (LyricFocusMath.focusChanged(w.floatValue, e)) w.floatValue = e
                        }
                    }
                    try {
                        val anchorInt = if (anchorParamNow != Dp.Unspecified) {
                            with(density) { anchorParamNow.roundToPx() }
                        } else {
                            val vpH = listState.layoutInfo.viewportSize.height
                            (vpH * configNow.anchorRatioPercent / 100f).roundToInt()
                        }
                        listState.scrollToItem(cur + 1, scrollOffset = -anchorInt)
                    } catch (_: CancellationException) {
                        return@LaunchedEffect
                    }
                    // 等落位再纠偏：行顶收敛到锚线（容差 1px）才算数最多等 10 帧。
                    var waits = 0
                    while (waits < 10) {
                        withFrameNanos { }
                        if (listState.isScrollInProgress || followSuspended) return@LaunchedEffect
                        val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == cur + 1 }
                        if (row != null && kotlin.math.abs(row.offset - anchorTarget) < 1f) break
                        waits++
                    }
                }
            }
            // 最终纠偏：按 settled 几何重算（新滚入的行与残差；已收敛的调参只走这一遍）。
            val info = listState.layoutInfo
            val vpH = info.viewportSize.height
            if (vpH <= 0) return@LaunchedEffect
            val settled = info.visibleItemsInfo
            val anchorLinePx = if (anchorParamNow != Dp.Unspecified) {
                with(density) { anchorParamNow.toPx() }
            } else {
                vpH * configNow.anchorRatioPercent / 100f
            }
            applyStaticWeights(settled, anchorLinePx, vpH * configNow.radiusPercent / 100f)
        }
    }

    // 按需帧循环：外推播放时钟 + 连续跟随滚动 + 从可见行几何刷新焦点权重。
    // - 收敛 park（2026-12-27 §13.9）：几何/权重收敛、无扫光逐帧需求时挂起（均衡模式几乎全程零帧），
    //   由 snapshotFlow 等事件唤醒（切行/导航代数/列表或布局变化/播放态或倍速/拖动/跟随/回归动画/
    //   扫光窗口到来或 seek 回活跃段），唤醒后再跑到再次收敛；不再播放中常驻 60fps。
    // - 扫光按需：仅 config.sweep && !staticMode 且当前行处于扫光活跃窗口 [start,end) 内逐帧；
    //   行结束/未开始/暂停都停；窗口未开始可用定时唤醒等下一窗口。
    // - 几何收敛后扫光活跃期只推进时钟/重绘，不再每帧读 visibleItemsInfo/刷权重（等布局变化再算）。
    // 暂停 park 沿用原行为；静态模式不跑此循环（切模式时重启 effect 顺带取消旧循环）。
    LaunchedEffect(
        listState, items.size, config, fontScale, anchorPx, lineSpacing, sweepOffsetMs,
    ) {
        if (config.staticMode) return@LaunchedEffect
        var prevNanos = 0L
        var wasPlaying = playingNow
        var wasSpeed = speedNow
        var settled = false
        // S3-2 stall 猎杀：帧循环零分配。seen 复用（clear 不释放 backing，只在扩容时分配一次）；
        // pitch 只在小卡算（全屏走视口百分比，旧代码白算两份临时 list），且单遍手写求和代替 filter+map+average。
        val seen = HashSet<Int>(32)
        // 几何收敛标记与上次几何输入：扫光活跃帧不重复读布局/刷权重，布局或事件变化才重算。
        var geometryClean = false
        var geoInfo: LazyListLayoutInfo? = null
        var geoCur: Int = currentNow
        var geoNav: Int = navGenNow
        var geoItems: List<T>? = itemsNow
        var geoSuspended: Boolean = suspendedNow
        var layoutWaits = 0
        // 跟随滚动期间权重写回的节流时钟（0 = 尚未刷新过）。
        var lastWeightNanos = 0L

        fun currentSweepWindowStart(): Long? {
            val cur = currentNow
            if (cur !in itemsNow.indices) return null
            val start = startNow(itemsNow[cur])
            return sweepWindowStartMs(start, sweepOffsetNow)
        }

        fun currentSweepWindowEnd(): Long? {
            val cur = currentNow
            if (cur !in itemsNow.indices) return null
            val start = startNow(itemsNow[cur])
            val fallback = itemsNow.getOrNull(cur + 1)?.let { startNow(it) }?.takeIf { it > start }
                ?: (start + DEFAULT_LINE_DURATION_MS)
            return sweepWindowEndMs(start, endNow(itemsNow[cur]), fallback, sweepOffsetNow)
        }

        fun sweepNeedsForClock(clockMs: Long): Boolean {
            val cfg = configNow
            if (!cfg.sweep || cfg.staticMode || !playingNow) return false
            val winStart = currentSweepWindowStart() ?: return false
            val winEnd = currentSweepWindowEnd() ?: return false
            return sweepNeedsFrames(true, true, false, clockMs, winStart, winEnd)
        }

        while (true) {
            val sweepNeedsNow = if (settled) sweepNeedsForClock(smoothClock.longValue) else false
            val action = subtitleLoopAction(
                staticMode = false,
                settled = settled,
                scrollInProgress = listState.isScrollInProgress,
                autoReturning = autoReturningState.value,
                sweepNeedsFrames = sweepNeedsNow,
            )
            if (action == SubtitleLoopAction.PARK) {
                // 暂停/静置 park：等事件或扫光窗口开始的定时唤醒。
                val parkedInfo = listState.layoutInfo
                val parkedItems = itemsNow
                val parkedClock = smoothClock.longValue
                val sweepGateOn = playingNow && configNow.sweep && !configNow.staticMode
                val parkedWinStart = if (sweepGateOn) currentSweepWindowStart() else null
                val parkedWinEnd = if (parkedWinStart != null) currentSweepWindowEnd() else null
                val parkedPhase = if (parkedWinStart != null && parkedWinEnd != null) {
                    sweepWindowPhase(parkedClock, parkedWinStart, parkedWinEnd)
                } else {
                    SweepWindowPhase.NONE
                }
                val parkedWakeDelay = if (parkedPhase == SweepWindowPhase.BEFORE &&
                    parkedWinStart != null && parkedWinEnd != null
                ) {
                    sweepStartDelayMs(parkedClock, speedNow, parkedWinStart, parkedWinEnd)
                } else {
                    null
                }
                val parked = SubtitleParkSnapshot(
                    playing = playingNow,
                    speed = speedNow,
                    currentIndex = currentNow,
                    navigationGeneration = navGenNow,
                    itemsSize = parkedItems.size,
                    followSuspended = suspendedNow,
                    autoReturning = autoReturningState.value,
                    scrollInProgress = listState.isScrollInProgress,
                    sweepNeedsFrames = sweepNeedsNow,
                    sweepPhase = parkedPhase,
                    sweepWindowStartMs = parkedWinStart,
                    sweepWakeDelayMs = parkedWakeDelay,
                )
                val wakeFlow = snapshotFlow {
                    val nowItems = itemsNow
                    val nowConfig = configNow
                    val nowPlaying = playingNow
                    val nowInfo = listState.layoutInfo
                    var nowPhase = SweepWindowPhase.NONE
                    var nowWinStart: Long? = null
                    var nowSweepNeeds = false
                    var nowWakeDelay: Long? = null
                    if (nowConfig.sweep && !nowConfig.staticMode && nowPlaying) {
                        val winStart = currentSweepWindowStart()
                        val winEnd = if (winStart != null) currentSweepWindowEnd() else null
                        if (winStart != null && winEnd != null) {
                            val clock = smoothClock.longValue
                            nowWinStart = winStart
                            nowPhase = sweepWindowPhase(clock, winStart, winEnd)
                            nowSweepNeeds = nowPhase == SweepWindowPhase.ACTIVE
                            if (nowPhase == SweepWindowPhase.BEFORE) {
                                nowWakeDelay = sweepStartDelayMs(clock, speedNow, winStart, winEnd)
                            }
                        }
                    }
                    val now = SubtitleParkSnapshot(
                        playing = nowPlaying,
                        speed = speedNow,
                        currentIndex = currentNow,
                        navigationGeneration = navGenNow,
                        itemsSize = nowItems.size,
                        followSuspended = suspendedNow,
                        autoReturning = autoReturningState.value,
                        scrollInProgress = listState.isScrollInProgress,
                        sweepNeedsFrames = nowSweepNeeds,
                        itemsChanged = nowItems !== parkedItems,
                        layoutChanged = nowInfo !== parkedInfo,
                        sweepPhase = nowPhase,
                        sweepWindowStartMs = nowWinStart,
                        sweepWakeDelayMs = nowWakeDelay,
                    )
                    shouldWakeSubtitleLoop(parked, now)
                }
                if (parkedWakeDelay != null) {
                    withTimeoutOrNull(parkedWakeDelay) { wakeFlow.first { it } }
                } else {
                    wakeFlow.first { it }
                }
                // 出 park 后至少跑一帧再重新判定收敛/几何。
                settled = false
                geometryClean = false
                prevNanos = 0L
            }
            var scrollDelta = 0f
            var worked = false
            var geometryWorked = false
            var layoutMissing = false
            withFrameNanos { now ->
                val dt = if (prevNanos == 0L) 1f / 60f else ((now - prevNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                prevNanos = now
                if (playingNow != wasPlaying || speedNow != wasSpeed) {
                    clockBase.longValue = smoothClock.longValue
                    clockBaseNanos.longValue = now
                    wasPlaying = playingNow
                    wasSpeed = speedNow
                }
                val elapsedMs = ((now - clockBaseNanos.longValue).coerceAtLeast(0L)) / 1_000_000f
                // 拖动只暂停跟随滚动，不暂停扫光：扫光永远跟播放时钟走。
                val extClock = if (playingNow) {
                    clockBase.longValue + (elapsedMs * speedNow).toLong()
                } else {
                    clockBase.longValue
                }
                val sweepEnabled = configNow.sweep && !configNow.staticMode
                if (sweepEnabled) {
                    // 扫光时钟只在扫光开启时写（均衡模式无扫光读点，不必每帧写 State）。
                    if (smoothClock.longValue != extClock) smoothClock.longValue = extClock
                    if (sweepNeedsForClock(extClock)) worked = true
                }

                val cfg = configNow
                val cur = currentNow
                val scrolling = listState.isScrollInProgress
                val autoRet = autoReturningState.value
                val info = listState.layoutInfo
                val needGeometry = !geometryClean ||
                    info !== geoInfo ||
                    cur != geoCur ||
                    navGenNow != geoNav ||
                    itemsNow !== geoItems ||
                    suspendedNow != geoSuspended ||
                    scrolling || autoRet
                if (!needGeometry) return@withFrameNanos
                // 进入几何分支先视为未收敛；只有本帧刷新权重且无需滚动/SNAP 才重新置 clean。
                geometryClean = false

                val vpH = info.viewportSize.height
                if (vpH <= 0) {
                    // 布局未就绪：最多再等 10 帧（与静态分支同量级）；仍为零则 park 防空转，
                    // 之后布局就绪会通过 park 的 layoutInfo 变化唤醒。
                    layoutMissing = true
                    return@withFrameNanos
                }
                val anchorLinePx = if (anchorParamNow != Dp.Unspecified) {
                    with(density) { anchorParamNow.toPx() }
                } else {
                    vpH * cfg.anchorRatioPercent / 100f
                }
                val visible = info.visibleItemsInfo
                val radiusPx = vpH * cfg.radiusPercent / 100f
                val spacingPx = with(density) { spacingNow.toPx() }

                // 歌词行 i 对应 item 下标 i+1（下标 0 是顶部 spacer）。
                if (cur in itemsNow.indices && !suspendedNow && !autoRet) {
                    val row = visible.firstOrNull { it.index == cur + 1 }
                    if (row != null) {
                        // demo 语义：当前行行顶对齐锚线；焦点按行中心到锚线距离算。
                        // 无 contentPadding 时 offset 即内容坐标，与 spacer 锚点同系，无翻倍。
                        val delta = row.offset.toFloat() - anchorLinePx
                        if (kotlin.math.abs(delta) > 0.5f) {
                            // 切行跟随约 0.33s 收敛（FOLLOW_TIME_CONSTANT=16），单帧步进 ~23% 仍平滑。
                            scrollDelta = delta * LyricFocusMath.followFactor(dt)
                        }
                    } else {
                        scrollDelta = Float.NaN // 不可见：循环外 SNAP
                    }
                }

                val following = scrollDelta != 0f && !scrollDelta.isNaN()
                val inputChanged = cur != geoCur ||
                    navGenNow != geoNav ||
                    itemsNow !== geoItems ||
                    suspendedNow != geoSuspended
                // 切行尖峰削减：跟随滚动期间滚动位置每帧跟手，但权重写回会触发可见行
                // 缩放/透明度/颜色重组与文字重排，按 ~30fps 节流写；切行/拖动/回归/SNAP/
                // 收敛帧强制刷新，保证起点与最终落位精确。未刷新时不更新 geo*，下帧仍会进来算。
                val weightDue = followWeightDue(
                    lastRefreshNanos = lastWeightNanos,
                    nowNanos = now,
                    force = inputChanged || scrolling || autoRet || !following,
                )
                if (weightDue) {
                    // 当前行满亮、其余行封顶：相邻两行行中心到锚线的距离只差一个行间距，
                    // 纯中心距离公式算出来一个 0.94 一个 0.92（半径 55% 下甚至 0.98 对 0.97），
                    // 分不清谁是当前句。满亮增益改由**行顶**到锚线的距离决定（anchoredFocus）：
                    // 跟随滚动把当前行行顶对齐锚线，停稳时只有它增益满格、邻行增益归零，
                    // 与旧的「按下标锁 1」定版值逐行一致；滚动途中增益随行顶位置连续变化，
                    // 进出行一起渐亮渐暗，不再有换行瞬间先亮的阶跃。硬定位时几何瞬移、增益同帧到位。
                    seen.clear()
                    visible.forEach { item ->
                        val idx = item.index - 1
                        if (idx !in weights.indices) return@forEach
                        seen.add(idx)
                        // 离散三档（设置页“行间连续渐变”关）：只在切行瞬间变化，切行之间零重组，省电；
                        // 开则按离锚线距离连续渐变。之前仅小卡走离散，现全屏同样适用。
                        val e = if (!cfg.miniGradient) {
                            when {
                                idx == cur -> 1f
                                idx == cur - 1 -> 0.45f
                                else -> 0.12f
                            }
                        } else {
                            val center = item.offset + item.size / 2f
                            val base = LyricFocusMath.weight(kotlin.math.abs(center - anchorLinePx), radiusPx)
                            val topDistance = item.offset - anchorLinePx
                            LyricFocusMath.anchoredFocus(base, topDistance, item.size + spacingPx)
                        }
                        // S3-1(2)：微抖不写回，挡掉无意义重组
                        val w = weights[idx]
                        if (LyricFocusMath.focusChanged(w.floatValue, e)) {
                            w.floatValue = e
                            geometryWorked = true
                        }
                    }
                    weights.forEachIndexed { idx, w ->
                        if (idx !in seen && w.floatValue != 0f) {
                            w.floatValue = 0f
                            geometryWorked = true
                        }
                    }
                    geoInfo = info
                    geoCur = cur
                    geoNav = navGenNow
                    geoItems = itemsNow
                    geoSuspended = suspendedNow
                    lastWeightNanos = now
                    // scrollDelta != 0/NaN 表示下一帧要滚动或 SNAP，几何未收敛，不能算 clean。
                    geometryClean = !geometryWorked && scrollDelta == 0f && !scrolling && !autoRet
                    if (geometryWorked) worked = true
                }
            }
            if (layoutMissing) {
                layoutWaits++
                if (layoutWaits < 10) {
                    worked = true
                    settled = !worked
                    continue
                }
                // 布局一直没就绪：退出空转，待布局变化唤醒
            } else {
                layoutWaits = 0
            }
            if (scrollDelta.isNaN()) {
                val cur = currentNow
                if (cur in itemsNow.indices && !suspendedNow) {
                    try {
                        val anchorInt = if (anchorParamNow != Dp.Unspecified) {
                            with(density) { anchorParamNow.roundToPx() }
                        } else {
                            val vpH = listState.layoutInfo.viewportSize.height
                            (vpH * configNow.anchorRatioPercent / 100f).roundToInt()
                        }
                        // S = 内容坐标 + s，行顶落锚线传负值（见上方注释）。
                        listState.scrollToItem(cur + 1, scrollOffset = -anchorInt)
                    } catch (_: CancellationException) {
                    }
                }
            } else if (scrollDelta != 0f && !listState.isScrollInProgress) {
                worked = true
                try {
                    listState.scroll { scrollBy(scrollDelta) }
                } catch (_: CancellationException) {
                }
            }
            // SNAP 分支（scrollDelta.isNaN）同样算做功：不可见行多跑几帧直到滚回可视。
            if (scrollDelta.isNaN()) worked = true
            settled = !worked
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // demo 同款 spacer 锚定：顶部占位高度 = 锚线高度，行顶对齐锚线即 offset = 锚点。
        val topSpacer = if (anchorPx != Dp.Unspecified) anchorPx
        else maxHeight * config.anchorRatioPercent / 100f
        val bottomSpacer = (maxHeight - topSpacer).coerceAtLeast(0.dp)

        val style = subtitleStyle(config.variant, fontScale)
        val dimColor = MaterialTheme.colorScheme.onSurfaceVariant
        val brightColor = MaterialTheme.colorScheme.primary
        val isMini = config.variant == SubtitleVariant.MINI
        // 小卡字小，扫光对比弱：沿用 demo 小卡渐变 alpha 上限更高的映射。
        val dimAlpha = if (isMini) 0.45f else 0.25f
        // 焦点放大是绕行中心的外扩：行宽上限卡在 视口宽/scaleMax，放大后恰好填满视口，
        // 长句不再左右被裁。widthIn 只设上限不撑满，短句仍包裹内容，点击区不扩大。
        val rowMaxWidth = maxWidth / config.scaleMax
        // 小卡与全屏同样最多两行 + 省略：优先换行；只有超两行的极端长句才缩字（保卡片高度有界）。
        // 字号只降不升，行高尽量统一，网格锚点在 ±1 行内对齐（换行后顶部偶见半截行是已知代价）。
        val rowAutoSize: TextAutoSize? = if (isMini) {
            TextAutoSize.StepBased(
                minFontSize = style.fontSize * 0.7f,
                maxFontSize = style.fontSize,
                stepSize = 1.sp,
            )
        } else {
            null
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (config.edgeFade) edgeFadeModifier(miniCard = isMini) else Modifier),
            verticalArrangement = Arrangement.spacedBy(lineSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = TOP_SPACER_KEY) {
                Spacer(Modifier.fillMaxWidth().height(topSpacer))
            }
            itemsIndexed(items = items, key = { idx, item -> key(idx, item) }) { idx, item ->
                val e = weights[idx].floatValue
                val scale = LyricFocusMath.lerpFloat(config.scaleMin, config.scaleMax, e)
                val alpha = LyricFocusMath.lerpFloat(dimAlpha, 1f, e)
                val color = lerp(dimColor, brightColor, e)
                val label = text(item)
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = rowMaxWidth)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.5f)
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                            .then(if (onRowClick != null) Modifier.clickable { onRowClick(idx) } else Modifier)
                            // 行内边距只留点击所需的最小值，松紧全部交给行间距滑杆：
                            // 全屏 2dp、小卡 1dp，0dp 时即正文行高本身，不再有额外留白。
                            .padding(horizontal = if (isMini) 2.dp else 12.dp, vertical = if (isMini) 1.dp else 2.dp),
                    ) {
                        // 小卡与全屏同样最多两行 + 省略（换行优先，超两行才缩字）。当前行开扫光时走
                        // KaraokeSweep 双层（暗底 + 亮面），版式参数与单层完全一致，避免“底层省略、扫光层漏出第三行”。
                        // 静态模式不画扫光层（逐帧 progress 是 RenderThread 大头之一）：直接高亮单层。
                        val rowMaxLines = 2
                        if (config.sweep && !config.staticMode && idx == currentIndex) {
                            val start = startNow(item)
                            val fallback = items.getOrNull(idx + 1)?.let { startNow(it) }?.takeIf { it > start }
                                ?: (start + DEFAULT_LINE_DURATION_MS)
                            // 经典=暗底+主题色揭示；亮扫=整行主题色打底、亮/深层揭示（深/浅色模式自适应）。
                            val (unsungSweep, sungSweep) = sweepPalette(
                                style = config.sweepStyle,
                                darkTheme = LocalDarkTheme.current,
                                primary = brightColor,
                                dimUnsung = lerp(dimColor, brightColor, LyricFocusMath.NON_CURRENT_WEIGHT_MAX)
                                    .copy(alpha = LyricFocusMath.lerpFloat(dimAlpha, 1f, LyricFocusMath.NON_CURRENT_WEIGHT_MAX)),
                            )
                            KaraokeSweep(
                                text = label,
                                style = style,
                                progress = {
                                    // 偏移走“提前完成”映射而非整体平移：行首恒为 0，不会跳过前几个字。
                                    LyricFocusMath.sweepProgress(
                                        smoothClock.longValue,
                                        start,
                                        endNow(item),
                                        fallback,
                                        sweepOffsetMs,
                                    )
                                },
                                // 未唱用次级色打底（= 邻行封顶色 + 同级透明度，未扫部分与邻行连贯）、
                                // 已唱用焦点主题色揭示：落差减半，不再是灰底上突然 wipe 高亮。
                                unsungColor = unsungSweep,
                                sungColor = sungSweep,
                                maxLines = rowMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = rowAutoSize,
                            )
                        } else {
                            Text(
                                text = label,
                                style = style,
                                color = color,
                                textAlign = TextAlign.Center,
                                maxLines = rowMaxLines,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = rowAutoSize,
                            )
                        }
                    }
                }
            }
            if (footer != null) {
                item(key = FOOTER_KEY) { footer() }
            }
            item(key = BOTTOM_SPACER_KEY) {
                Spacer(Modifier.fillMaxWidth().height(bottomSpacer))
            }
        }
        // 锚线样式与 demo 一致：细线 + 水平透明→主题色→透明渐变，整体 0.7 透明。
        // demo 的 1px 线在 380px 宽 mock 里，换算到本机屏幕约等于 1.dp；不要用
        // Dp.Hairline——它是描边语义，当布局高度会被压成 0 导致整条线消失。
        if (config.showAnchorLine && config.variant == SubtitleVariant.FULLSCREEN) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .offset(y = topSpacer)
                    .background(
                        Brush.horizontalGradient(
                            0f to Color.Transparent,
                            0.5f to brightColor.copy(alpha = 0.7f),
                            1f to Color.Transparent,
                        ),
                    ),
            )
        }
    }
}

/** 排印与交互原型 demo ⑤ 一致：全屏 titleMedium(16sp)、小卡 bodyMedium(14sp)，
 * 只乘用户的字号系数，不再额外放大；焦点缩放由 graphicsLayer 的 min~max 负责。 */
@Composable
private fun subtitleStyle(variant: SubtitleVariant, fontScale: Float): androidx.compose.ui.text.TextStyle {
    val base = if (variant == SubtitleVariant.MINI) {
        MaterialTheme.typography.bodyMedium
    } else {
        MaterialTheme.typography.titleMedium
    }
    return base.copy(
        fontSize = base.fontSize * fontScale,
        // 行高收紧到 1.2 倍字号：行间距为 0 时上下行基本贴住（见 TIGHT_LINE_HEIGHT）。
        lineHeight = base.fontSize * TIGHT_LINE_HEIGHT * fontScale,
    )
}

/**
 * 字幕行高统一收紧到字号的 [TIGHT_LINE_HEIGHT] 倍：行间距滑杆为 0 时上下行基本贴住，
 * 松紧全部交给滑杆。小卡网格锚点与该行高同源推导（见 MiniLyricCard），改一处要同步。
 */
const val TIGHT_LINE_HEIGHT = 1.2f
