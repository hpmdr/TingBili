package cn.debubu.tingbili.navigation

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.component.LocalSheetOverlayCount
import cn.debubu.tingbili.core.ui.theme.MediaOnScrim
import cn.debubu.tingbili.core.ui.theme.MediaScrimSoft
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import coil3.compose.AsyncImage
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** v4 收起盘面外径（含环进度）：76dp 正圆，整盘即 ≥48dp 热区。 */
private val DISC_SIZE = 76.dp

/** 盘面内封面圆直径（环宽 5dp 之内）：76 - 2×5 ≈ 66，取 64 留 1dp 呼吸间隙。 */
private val DISC_COVER_SIZE = 64.dp

/** 环进度线宽（量级 5dp，规格 §12.3）。 */
private val DISC_RING_WIDTH = 5.dp

/** 中央轴帽钮视觉/热区：48dp（暂停时现身；播放时仅 9dp 静态轴点，无按钮语义）。 */
private val DISC_CENTER_HOTSPOT = 48.dp

/** 展开条与内容区右缘的内缩（规格 §8.1：右缘平齐、内缩 12dp）。 */
private val EXPANDED_EDGE_PADDING = 12.dp

/** 展开态总宽量级（现行宽屏条 320dp）：收起钮 48dp + 条占余宽，不改条内播控语义。 */
private val EXPANDED_MAX_WIDTH = 320.dp

/** 单容器形变时长（ms）：展开 300 / 收起 240（规格区间 260–340，收短于展），FastOutSlowIn 强调减速。 */
private const val DISC_EXPAND_MS = 300
private const val DISC_COLLAPSE_MS = 240

/** 松手吸附动画（ms）：沿用现行 225ms tween 口径不变（原型弹性口径的等价替换，见留痕偏差）。 */
private const val DISC_SNAP_MS = 225

/** 展开回正时长（ms）：慢转在展开开始时 150ms 内衰减回正（§13.2）。 */
private const val DISC_UPRIGHT_MS = 150

/** 当前系统动画时长倍率（读失败回 1f=正常）。 */
private fun readDiscAnimatorDurationScale(resolver: android.content.ContentResolver): Float =
    try {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    } catch (_: Exception) {
        1f
    }

/**
 * 系统减弱动效判定（运行中监听）：动画时长倍率 0 视为减弱（与系统「移除动画」同口径，纯判定见政策层
 * [isReducedMotionFromScale]）。经 ContentObserver 观察 `Settings.Global.ANIMATOR_DURATION_SCALE` 的 Uri
 * 变化实时回读刷新状态（官方 Settings 观察口径；锁定版动画库无倍率 Flow），不再只在首帧读一次缓存。
 * 减弱时：形变关插值走 ≤120ms 淡入淡出、慢转停、律动静态中位点阵、吸附瞬置（调用方门控）。
 */
@Composable
private fun rememberDiscReducedMotion(): Boolean {
    val context = LocalContext.current
    var reducedMotion by remember(context) {
        mutableStateOf(isReducedMotionFromScale(readDiscAnimatorDurationScale(context.contentResolver)))
    }
    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reducedMotion = isReducedMotionFromScale(
                    readDiscAnimatorDurationScale(context.contentResolver),
                )
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
                false,
                observer,
            )
        } catch (_: Exception) {
            // 注册失败时保持首读值（降级为静态判定，不崩）
        }
        onDispose {
            try {
                context.contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
                // 已注销/未注册，忽略
            }
        }
    }
    return reducedMotion
}

/**
 * 横屏宽屏（轨形态）贴边坨叶子：订阅下沉到本叶（壳根只 hoist 位置/展开态，不 collect 播放进度）。
 * 无曲目不组合；模态浮层在场时仅显示坨且禁交互，浮层关闭后按 hoist 的展开态恢复。
 */
@Composable
internal fun LandscapeMiniPlayer(
    viewModel: MainViewModel,
    navController: NavHostController,
    fractionY: Float,
    onFractionYChange: (Float) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerManager = viewModel.playerManager
    val state by playerManager.state.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val modalSheetCount = LocalSheetOverlayCount.current.intValue
    ImageFormatScope(viewModel) {
        LandscapeMiniBlobContent(
            track = track,
            queueIndex = state.currentIndex,
            isPlaying = state.isPlaying,
            isLoading = state.isLoading,
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            onToggle = { playerManager.toggle() },
            onOpen = { navController.navigateToPlayer() },
            fractionY = fractionY,
            onFractionYChange = onFractionYChange,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            modalSheetCount = modalSheetCount,
            modifier = modifier,
        )
    }
}

/**
 * v4 盘面/展开条纯 UI 本体（无 VM/导航依赖，供 UI 测试直接组合）。
 *
 * - 收起盘面（D 基底）：76dp 圆盘 = 环进度（顶起顺时针，已播 primary/轨道 onSurface 0.16）+
 *   圆裁封面（64dp）+ 环内律动小柱（24 枚，独立静止层）。播放中中央仅 9dp 静态轴点（无按钮语义），
 *   慢转（40s/圈，只转封面层）+ 律动两层指示播放；暂停中央 48dp 半透明轴帽播放钮现身（点按直恢），
 *   盘面其余区点按=展开，慢转停当前角、律动固定中位电平；加载环压暗定格 + 中央加载圈（优先级高于律动）。
 * - 展开：单容器形变（progress 0→1 插值宽/高/圆角/顶位，300ms FastOutSlowIn），
 *   内容交叉淡化（盘面前 40% 退、横条后 60% 进）；横条复用 [MiniPlayerBar(floating=true)]，
 *   无上一首/下一首（全站一致），收起钮回盘面；展开态不可拖。
 * - 拖动不变：仅纵拖，12dp 量级点拖判定由系统 touchSlop 承担（detectTapGestures 未过 slop 判点按分区），
 *   松手 1/8 吸附 + 225ms tween，取消瞬跳回原位（现行口径，见留痕）。
 * - 模态期间（[modalSheetCount]>0）：强制盘面态（progress snap 0）且整体禁交互（pointer/focus/semantics），
 *   hoist 的 [expanded] 不被改写，浮层关闭后自动恢复。
 */
@Composable
internal fun LandscapeMiniBlobContent(
    track: Track?,
    queueIndex: Int = -1,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    fractionY: Float,
    onFractionYChange: (Float) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modalSheetCount: Int = 0,
    modifier: Modifier = Modifier,
) {
    if (track == null) return
    val trackKey = "${track.bvid}:${track.cid}"
    val coverUrl = rememberMiniCoverUrl(track, trackKey)
    val progress = miniPlayerProgress(positionMs, durationMs)
    val showQueueNumber = LocalShowQueueNumber.current
    val chapterLabel = remember(track, queueIndex, showQueueNumber) {
        miniPlayerSubtitle(track, queueIndex, showQueueNumber)
    }
    val playStateText = if (isLoading) "加载中" else if (isPlaying) "播放中" else "已暂停"
    val modalOpen = modalSheetCount > 0
    val effectiveExpanded = expanded && !modalOpen
    val interactionEnabled = !modalOpen
    val reducedMotion = rememberDiscReducedMotion()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val availHeightPx = with(density) { maxHeight.toPx() }
        val availWidthPx = with(density) { maxWidth.toPx() }
        val discHeightPx = with(density) { DISC_SIZE.toPx() }
        val edgeInsetDp = with(density) { LANDSCAPE_BLOB_EDGE_INSET_PX.toDp() }
        val settledTopPx = fractionToTopPx(fractionY, availHeightPx, discHeightPx)
        // Animatable 按可用高重置：旋转后按比例瞬时落位，不播长距离滑动
        val topAnimatable = remember(availHeightPx, discHeightPx) {
            Animatable(fractionToTopPx(fractionY, availHeightPx, discHeightPx))
        }
        var dragTopPx by remember { mutableFloatStateOf(-1f) }
        var dragging by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(settledTopPx, reducedMotion) {
            if (!dragging) {
                if (reducedMotion) {
                    // 减弱动效：吸附动画同步降级为瞬置（无 tween 滑动）
                    topAnimatable.snapTo(settledTopPx)
                } else {
                    topAnimatable.animateTo(settledTopPx, animationSpec = tween(durationMillis = DISC_SNAP_MS))
                }
            }
        }

        // 单容器形变进度：expanded 翻转驱动；模态打开直接定格盘面（不续播动画）
        val expandAnimatable = remember { Animatable(if (effectiveExpanded) 1f else 0f) }
        LaunchedEffect(effectiveExpanded, modalOpen, reducedMotion) {
            if (modalOpen) {
                expandAnimatable.snapTo(0f)
            } else {
                expandAnimatable.animateTo(
                    targetValue = if (effectiveExpanded) 1f else 0f,
                    animationSpec = tween(
                        // 减弱动效：形变时长降为 ≤120ms 纯淡入淡出（宽高/圆角插值由 sizeMorphP 跳变关闭，见下）
                        durationMillis = if (reducedMotion) {
                            LANDSCAPE_DISC_REDUCED_MORPH_MS
                        } else if (effectiveExpanded) {
                            DISC_EXPAND_MS
                        } else {
                            DISC_COLLAPSE_MS
                        },
                        easing = FastOutSlowInEasing,
                    ),
                )
            }
        }
        val morphP = expandAnimatable.value
        val settledExpanded = effectiveExpanded && morphP >= 1f
        val settledCollapsed = !effectiveExpanded && morphP <= 0f

        // 播放指示动画：慢转角度 + 律动相位，均 Animatable 按播放态启停（暂停冻结当前值，不回正）
        val spinAnimatable = remember { Animatable(0f) }
        val pulseAnimatable = remember { Animatable(0f) }
        val indicatorsActive = isPlaying && !isLoading && !effectiveExpanded && !modalOpen && !reducedMotion
        LaunchedEffect(indicatorsActive) {
            if (!indicatorsActive) return@LaunchedEffect
            launch {
                while (isActive) {
                    pulseAnimatable.snapTo(0f)
                    pulseAnimatable.animateTo(
                        1f,
                        tween(durationMillis = LANDSCAPE_DISC_PULSE_PERIOD_MS, easing = LinearEasing),
                    )
                }
            }
            while (isActive) {
                val current = spinAnimatable.value % 360f
                val remain = 360f - current
                val duration = (remain / 360f * LANDSCAPE_DISC_SPIN_PERIOD_MS).toInt().coerceAtLeast(1)
                spinAnimatable.animateTo(current + remain, tween(durationMillis = duration, easing = LinearEasing))
                spinAnimatable.snapTo(0f)
            }
        }
        // 展开开始：慢转 150ms 内回正到 upright 后归零（环/律动层不随转、独立静止）
        LaunchedEffect(effectiveExpanded, reducedMotion) {
            if (effectiveExpanded && !reducedMotion) {
                val current = spinAnimatable.value
                val target = current + nearestUprightAngleDelta(current)
                if (target != current) {
                    spinAnimatable.animateTo(target, tween(durationMillis = DISC_UPRIGHT_MS, easing = LinearEasing))
                }
                spinAnimatable.snapTo(0f)
            }
        }

        // 固有高（终高）：只来自下方无限高测量层（条在无高度上限约束下测得），渲染高（形变插值）只读不回写。
        // 初值 78dp 为 1x 条固有高（封面行 63 + 顶 8 + 底进度带 7，MiniPlayerBar 配方）；测得后以实测覆盖。
        var intrinsicExpandedHeightPx by remember { mutableFloatStateOf(with(density) { 78.dp.toPx() }) }
        val expandedTopPxValue = expandedTopPx(fractionY, availHeightPx, discHeightPx, intrinsicExpandedHeightPx)
        val collapsedTopPxValue = if (dragTopPx >= 0f) dragTopPx else topAnimatable.value
        // 尺寸形变进度：减弱动效时关插值（宽高/圆角/顶位直接跳到目标态），仅 alpha 交叉淡化走 morphP
        val sizeMorphP = if (reducedMotion) (if (effectiveExpanded) 1f else 0f) else morphP
        val displayTopPx = collapsedTopPxValue + (expandedTopPxValue - collapsedTopPxValue) * sizeMorphP
        val displayTopDp = with(density) { displayTopPx.toDp() }

        // 容器尺寸插值：宽 76→展开总宽（320 量级且钳可用宽）、高 76→固有高（终高）、圆角 50%→Token large
        val maxExpandedWidthPx = (availWidthPx - with(density) { (EXPANDED_EDGE_PADDING).toPx() } - with(density) { LANDSCAPE_BLOB_EDGE_INSET_PX })
            .coerceAtLeast(with(density) { DISC_SIZE.toPx() })
        val expandedWidthPxTarget = minOf(with(density) { EXPANDED_MAX_WIDTH.toPx() }, maxExpandedWidthPx)
        val containerWidthDp = with(density) {
            (discHeightPx + (expandedWidthPxTarget - discHeightPx) * sizeMorphP).toDp()
        }
        val containerHeightDp = with(density) {
            (discHeightPx + (intrinsicExpandedHeightPx - discHeightPx) * sizeMorphP).toDp()
        }
        // 展开终圆角直接引 TingBiliShapes.large Token 本值：large 为 RoundedCornerShape，其 topStart(CornerSize)
        // 的 value/isAbsolute 在锁定版为 internal 不可直读，改走 Shape 公开 createOutline 取角半径 px 再换 dp
        // （Token 改值自动跟随，禁止硬编码字面量双写）；非圆角描边时回退盘面半圆角。
        val layoutDirection = LocalLayoutDirection.current
        val largeOutline = TingBiliShapes.large.createOutline(
            size = Size(10_000f, 10_000f),
            layoutDirection = layoutDirection,
            density = density,
        )
        val largeRoundRect: RoundRect? = (largeOutline as? Outline.Rounded)?.roundRect
        val expandedCornerPx: Float? = largeRoundRect?.topLeftCornerRadius?.x
        val expandedCornerDp = if (expandedCornerPx != null) {
            with(density) { expandedCornerPx.toDp() }
        } else {
            DISC_SIZE / 2f
        }
        val cornerDp = DISC_SIZE / 2f + (expandedCornerDp - DISC_SIZE / 2f) * sizeMorphP
        val containerShape = RoundedCornerShape(cornerDp)
        val endPaddingDp = edgeInsetDp + EXPANDED_EDGE_PADDING * sizeMorphP

        // 手势选型（形变折返）：统一外层点按按当前 progress 折返新目标（Animatable 从当前值续算，不跳起点）。
        // 收起目标态：中央暂停钮直恢（盘面可见相位 p<0.4）/ 其余展开；展开目标态形变中（0<p<1）：中央暂停例外直恢、其余收起；
        // 落定展开态外层不吞点按（横条子钮/点面走条内既有路径）。纵拖仅落定收起态，展开态不可拖。
        val morphAnimating = morphP > 0f && morphP < 1f
        // 形变进度用 UpdatedState 供手势回调读最新值（pointerInput 长驻回调不随 progress 逐帧重启）
        val currentMorphP by rememberUpdatedState(morphP)
        var containerDragModifier: Modifier = Modifier
        if (interactionEnabled) {
            containerDragModifier = containerDragModifier
                .pointerInput(isPlaying, isLoading, effectiveExpanded, morphAnimating) {
                    detectTapGestures { tapped ->
                        val centerTap = !isPlaying && !isLoading &&
                            isDiscCenterTap(tapped.x, tapped.y, size.width.toFloat(), with(density) { DISC_CENTER_HOTSPOT.toPx() })
                        when {
                            !effectiveExpanded -> if (centerTap && currentMorphP < 0.4f) onToggle() else onExpandedChange(true)
                            morphAnimating -> if (centerTap && currentMorphP < 0.4f) onToggle() else onExpandedChange(false)
                            else -> Unit
                        }
                    }
                }
                .pointerInput(availHeightPx, discHeightPx, settledCollapsed) {
                    if (!settledCollapsed) return@pointerInput
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragging = true
                            dragTopPx = topAnimatable.value
                        },
                        onVerticalDrag = { change, dragAmount ->
                            val maxTop = blobMaxTopPx(availHeightPx, discHeightPx)
                            dragTopPx = (dragTopPx + dragAmount).coerceIn(0f, maxTop)
                            change.consume()
                        },
                        onDragEnd = {
                            val landed = topPxToFraction(dragTopPx, availHeightPx, discHeightPx)
                            val fromPx = dragTopPx
                            dragging = false
                            dragTopPx = -1f
                            scope.launch { topAnimatable.snapTo(fromPx) }
                            onFractionYChange(snapBlobFraction(landed))
                        },
                        onDragCancel = {
                            dragging = false
                            dragTopPx = -1f
                        },
                    )
                }
        }

        // 语义动作集：播放态不挂播停（暂停收敛到展开条操作，防误导）；暂停非加载时挂恢复动作（中央钮另有独立节点）；
        // 加载模板只保留展开/步进——中央实际是加载圈、触控走展开，禁用播停恢复类动作与文案（与加载优先一致）
        val discCustomActions = buildList {
            add(CustomAccessibilityAction("展开迷你播放器") {
                if (interactionEnabled) { onExpandedChange(true); true } else false
            })
            if (!isPlaying && !isLoading) {
                add(CustomAccessibilityAction("暂停时播放") {
                    if (interactionEnabled) { onToggle(); true } else false
                })
            }
            add(CustomAccessibilityAction("上移一档") {
                if (interactionEnabled) { onFractionYChange(stepBlobFraction(fractionY, -1)); true } else false
            })
            add(CustomAccessibilityAction("下移一档") {
                if (interactionEnabled) { onFractionYChange(stepBlobFraction(fractionY, 1)); true } else false
            })
        }
        val discDescription = when {
            isLoading -> "迷你播放器，加载中：$chapterLabel。点按展开播放控制"
            isPlaying -> "迷你播放器，播放中：$chapterLabel。点按展开播放控制，暂停请展开后操作"
            else -> "迷你播放器，已暂停：$chapterLabel。点中央播放恢复，点其余展开播放控制"
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 3.dp,
            shape = containerShape,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(y = displayTopDp)
                .padding(end = endPaddingDp)
                .size(containerWidthDp, containerHeightDp)
                .then(containerDragModifier)
                .focusable(enabled = interactionEnabled)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || !interactionEnabled) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionUp -> {
                            onFractionYChange(stepBlobFraction(fractionY, -1)); true
                        }
                        Key.DirectionDown -> {
                            onFractionYChange(stepBlobFraction(fractionY, 1)); true
                        }
                        Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                            onExpandedChange(!effectiveExpanded); true
                        }
                        else -> false
                    }
                }
                .semantics(mergeDescendants = false) {
                    contentDescription = if (effectiveExpanded) {
                        "迷你播放器，$playStateText：$chapterLabel。点按打开播放页"
                    } else {
                        discDescription
                    }
                    if (!effectiveExpanded) {
                        role = Role.Button
                        onClick {
                            if (interactionEnabled) { onExpandedChange(true); true } else false
                        }
                        customActions = discCustomActions
                        if (durationMs > 0L) {
                            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
                        }
                    } else {
                        customActions = listOf(
                            CustomAccessibilityAction("收起迷你播放器") {
                                if (interactionEnabled) { onExpandedChange(false); true } else false
                            },
                            CustomAccessibilityAction("播放/暂停") {
                                if (interactionEnabled) { onToggle(); true } else false
                            },
                            CustomAccessibilityAction("上移一档") {
                                if (interactionEnabled) { onFractionYChange(stepBlobFraction(fractionY, -1)); true } else false
                            },
                            CustomAccessibilityAction("下移一档") {
                                if (interactionEnabled) { onFractionYChange(stepBlobFraction(fractionY, 1)); true } else false
                            },
                        )
                    }
                    if (!interactionEnabled) disabled()
                }
                .testTag(if (effectiveExpanded) "landscapeMiniExpanded" else "landscapeMiniBlob")
                .clip(containerShape),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // 收起盘面层：仅盘面可见相位（p<0.4，alpha>0）组合——不可见层不组合，避免隐形层吞形变期点按
                if (morphP < 0.4f) {
                    val discAlpha = (1f - morphP / 0.4f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = discAlpha },
                    ) {
                        DiscFace(
                            coverUrl = coverUrl,
                            progress = progress,
                            durationMs = durationMs,
                            isPlaying = isPlaying,
                            isLoading = isLoading,
                            reducedMotion = reducedMotion,
                            spinAnimatable = spinAnimatable,
                            pulseAnimatable = pulseAnimatable,
                            centerEnabled = settledCollapsed && interactionEnabled,
                            modalBlocked = modalOpen,
                            onCenterToggle = onToggle,
                        )
                    }
                }
                // 展开横条层：仅后 60% 可见相位（p>0.4，alpha>0）组合；形变期条面点按作折返（见 onOpen 守卫），播控钮落定前锁
                if (morphP > 0.4f) {
                    val barAlpha = ((morphP - 0.4f) / 0.6f).coerceIn(0f, 1f)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = barAlpha },
                    ) {
                        IconButton(
                            // 形变中（含展开途中）收起钮同样可点并从当前 progress 折返，不吞首击；落定后同语义
                            onClick = { if (interactionEnabled) onExpandedChange(false) },
                            enabled = interactionEnabled,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("landscapeMiniCollapse"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "收起迷你播放器",
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        MiniPlayerBar(
                            track = track,
                            queueIndex = queueIndex,
                            isPlaying = isPlaying,
                            isLoading = isLoading,
                            onToggle = { if (settledExpanded) onToggle() },
                            // 形变期条面点按折返：展开途中点条面→收起、收起途中点条面→展开（Animatable 从当前 progress 续算）；
                            // 落定后点面进播放页不变。播控钮（onToggle）形变期仍锁、只折进入口不吞首击。
                            onOpen = {
                                when {
                                    settledExpanded -> onOpen()
                                    morphAnimating && effectiveExpanded -> onExpandedChange(false)
                                    morphAnimating && !effectiveExpanded -> onExpandedChange(true)
                                    else -> Unit
                                }
                            },
                            // 不限高测量层：以 Constraints.Infinity 测条固有高（官方 LayoutModifier 测量口径），
                            // 固有高只回写 intrinsicExpandedHeightPx（终高来源）；形变中容器以插值高裁切渲染，
                            // 禁止以受限渲染高回写终高（防 76dp 自锁）。本层只包真实条一次组合，无重复语义节点。
                            modifier = Modifier
                                .weight(1f)
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(
                                        Constraints(
                                            minWidth = 0,
                                            maxWidth = constraints.maxWidth,
                                            minHeight = 0,
                                            maxHeight = Constraints.Infinity,
                                        ),
                                    )
                                    if (placeable.height.toFloat() != intrinsicExpandedHeightPx) {
                                        intrinsicExpandedHeightPx = placeable.height.toFloat()
                                    }
                                    layout(placeable.width, placeable.height) {
                                        placeable.placeRelative(0, 0)
                                    }
                                },
                            positionMs = positionMs,
                            durationMs = durationMs,
                            floating = true,
                        )
                    }
                }
            }
        }
    }
}

/**
 * v4 收起盘面：环进度（静止层）+ 旋转封面层 + 环内律动层（独立静止）+ 中央区（轴点/播放钮/加载圈）。
 * 旋转只作用于封面层（graphicsLayer rotationZ），环/轴点/律动不随转。
 */
@Composable
private fun DiscFace(
    coverUrl: String,
    progress: Float,
    durationMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    reducedMotion: Boolean,
    spinAnimatable: Animatable<Float, AnimationVector1D>,
    pulseAnimatable: Animatable<Float, AnimationVector1D>,
    centerEnabled: Boolean,
    modalBlocked: Boolean,
    onCenterToggle: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val ringTrackColor = colorScheme.onSurface.copy(alpha = if (isLoading) 0.08f else 0.16f)
    val ringProgressColor = if (isLoading) {
        colorScheme.primary.copy(alpha = 0.38f)
    } else {
        colorScheme.primary
    }
    val pulseColor = colorScheme.primary
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // 旋转封面层：暂停即停当前角（spinAnimatable 停值）；减弱动效恒 0；封面缺失走占位画刷（不崩）
        Box(
            modifier = Modifier
                .size(DISC_COVER_SIZE)
                .clip(CircleShape)
                .clearAndSetSemantics {}
                // 动画值在绘制期读（graphicsLayer 块）：逐帧只重绘不重组，限坨叶子范围
                .graphicsLayer { rotationZ = if (reducedMotion) 0f else spinAnimatable.value % 360f },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                error = rememberCoverPlaceholderPainter(),
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("landscapeMiniDiscCover"),
            )
        }
        // 暂停压暗一档（封面层之上、中央钮之下）：与中央钮现身同帧完成，loading 时不压
        if (!isPlaying && !isLoading) {
            Box(
                modifier = Modifier
                    .size(DISC_COVER_SIZE)
                    .clip(CircleShape)
                    .background(colorScheme.scrim.copy(alpha = 0.25f)),
            )
        }
        // 律动小柱层（独立静止，不随盘面转、不跨环线）：24 枚沿环内侧均布，无方向相位脉动；
        // 暂停/减弱固定中位电平静态点阵；加载态不画（让位于加载圈，防混淆）
        if (!isLoading) {
            Canvas(
                // 同轴点：Canvas 本无语义子节点，不前置 clearAndSetSemantics（会清掉内层 testTag 使测试不可见）
                modifier = Modifier
                    .size(DISC_SIZE)
                    .testTag("landscapeMiniDiscPulse"),
            ) {
                val tickRadiusPx = size.minDimension / 2f - (DISC_RING_WIDTH + 4.dp).toPx()
                val tickLengthPx = 5.dp.toPx()
                val tickWidthPx = 3.dp.toPx()
                val center = Offset(size.width / 2f, size.height / 2f)
                for (index in 0 until LANDSCAPE_DISC_TICK_COUNT) {
                    val angleRad = index.toFloat() / LANDSCAPE_DISC_TICK_COUNT * 2f * PI.toFloat()
                    val dirX = cos(angleRad)
                    val dirY = sin(angleRad)
                    // 相位在绘制期读：同上，只重绘不重组；暂停/减弱固定中位电平（不冻结任意相位）
                    val level = discPulseLevelForState(isPlaying, reducedMotion, pulseAnimatable.value, index)
                    val alpha = 0.35f + 0.6f * level
                    val innerR = tickRadiusPx - tickLengthPx / 2f
                    val outerR = tickRadiusPx + tickLengthPx / 2f
                    drawLine(
                        color = pulseColor.copy(alpha = alpha),
                        start = Offset(center.x + dirX * innerR, center.y + dirY * innerR),
                        end = Offset(center.x + dirX * outerR, center.y + dirY * outerR),
                        strokeWidth = tickWidthPx,
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        // 环进度层（静止，只作视觉）：起点正上（-90°）顺时针；无时长只显轨道圈；加载定格当前比例并整体压暗。
        // 进度语义只挂外层盘面节点一处（可聚焦且带自定义动作），本层清语义防 TalkBack 重复停靠/重复播报。
        Canvas(
            modifier = Modifier
                .size(DISC_SIZE)
                .clearAndSetSemantics {}
                .testTag("landscapeMiniBlobProgress"),
        ) {
            val strokeWidthPx = DISC_RING_WIDTH.toPx()
            val inset = strokeWidthPx / 2f
            val arcSize = Size(size.width - strokeWidthPx, size.height - strokeWidthPx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = ringTrackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidthPx),
            )
            if (durationMs > 0L && progress > 0f) {
                drawArc(
                    color = ringProgressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
                )
            }
        }
        // 中央区：加载圈 > 暂停播放钮（48dp 热区视觉）> 播放静态轴点（9dp，无语义无交互）
        when {
            isLoading -> {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(48.dp)
                        .padding(14.dp)
                        // 模态禁交互：加载圈子节点语义同步清除（恢复后自动回原）
                        .then(if (modalBlocked) Modifier.clearAndSetSemantics {} else Modifier)
                        .testTag("landscapeMiniBlobLoading"),
                    strokeWidth = 2.dp,
                )
            }
            !isPlaying -> {
                Box(
                    modifier = Modifier
                        .size(DISC_CENTER_HOTSPOT)
                        .clip(CircleShape)
                        .background(MediaScrimSoft)
                        .focusable(enabled = centerEnabled)
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown || !centerEnabled) return@onKeyEvent false
                            when (event.key) {
                                Key.Enter, Key.NumPadEnter, Key.Spacebar -> {
                                    onCenterToggle(); true
                                }
                                else -> false
                            }
                        }
                        // 模态期整节点清语义（无 desc/无动作/不可聚焦由 centerEnabled=false 同步门控）；
                        // 非模态挂独立「播放」节点（mergeDescendants=true 只合自身图标子节点，不吞盘面自定义动作）
                        .then(
                            if (modalBlocked) {
                                Modifier.clearAndSetSemantics {}
                            } else {
                                Modifier.semantics(mergeDescendants = true) {
                                    contentDescription = "播放"
                                    role = Role.Button
                                    onClick {
                                        if (centerEnabled) { onCenterToggle(); true } else false
                                    }
                                    if (!centerEnabled) disabled()
                                }
                            },
                        )
                        .testTag("landscapeMiniCenterPlay"),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MediaOnScrim,
                    )
                }
            }
            else -> {
                Box(
                    // 纯装饰空 Box 本无语义子节点，无需 clear（前置 clearAndSetSemantics 会把内层 testTag 一并清掉、
                    // 合并树找不到节点）；testTag 仅测试可见性挂载，不赋 clickable/semantics（播放态无中央钮规格不变）
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MediaOnScrim.copy(alpha = 0.9f))
                        .testTag("landscapeMiniSpindle"),
                )
            }
        }
    }
}
