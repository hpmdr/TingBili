package cn.debubu.tingbili.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.component.LocalSheetOverlayCount
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** 坨视觉尺寸（整坨即 ≥48dp 热区：宽 64dp、高 88dp）。 */
private val BLOB_WIDTH = 64.dp
private val BLOB_HEIGHT = 88.dp

/** 展开条与内容区右缘的内缩（规格 §8.1：右缘平齐、内缩 12dp）。 */
private val EXPANDED_EDGE_PADDING = 12.dp

/** 展开态总宽量级（现行宽屏条 320dp）：收起钮 48dp + 条占余宽，不改条内播控语义。 */
private val EXPANDED_MAX_WIDTH = 320.dp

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
 * 坨/展开条纯 UI 本体（无 VM/导航依赖，供 UI 测试直接组合）。
 *
 * - 坨态：右缘竖胶囊（封面 48dp 缩略 + 状态字形/加载圈 + 底部 3dp 进度线，无文字、字体免疫），
 *   沿边纵拖跟手、松手吸附最近 1/8 档（动画 225ms）；未过 touchSlop 抬手 = 点按展开。
 * - 展开态：复用现行 [MiniPlayerBar(floating=true)] 横条（播放/暂停、进度与竖屏同口径；
 *   现行条本体无上下首钮，仅播放/暂停钮，不新增播控语义），不可拖（v1 明示），
 *   外层最小收起钮回坨；点条面仍进播放页。
 * - 模态期间（[modalSheetCount]>0）：强制显示坨、整体禁交互（pointer/focus/semantics），
 *   hoist 的 [expanded] 不被改写，浮层关闭后自动恢复展开前 settled 态。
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
    val playStateText = if (isPlaying) "播放中" else "已暂停"
    val modalOpen = modalSheetCount > 0
    val effectiveExpanded = expanded && !modalOpen
    val interactionEnabled = !modalOpen

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val availHeightPx = with(density) { maxHeight.toPx() }
        val blobHeightPx = with(density) { BLOB_HEIGHT.toPx() }
        val edgeInsetDp = with(density) { LANDSCAPE_BLOB_EDGE_INSET_PX.toDp() }
        val settledTopPx = fractionToTopPx(fractionY, availHeightPx, blobHeightPx)
        // Animatable 按可用高重置：旋转后按比例瞬时落位，不播长距离滑动
        val topAnimatable = remember(availHeightPx, blobHeightPx) {
            Animatable(fractionToTopPx(fractionY, availHeightPx, blobHeightPx))
        }
        var dragTopPx by remember { mutableFloatStateOf(-1f) }
        var dragging by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()

        LaunchedEffect(settledTopPx) {
            if (!dragging) {
                topAnimatable.animateTo(settledTopPx, animationSpec = tween(durationMillis = 225))
            }
        }

        if (effectiveExpanded) {
            var expandedHeightPx by remember { mutableFloatStateOf(with(density) { 78.dp.toPx() }) }
            val expandedTopDp = with(density) {
                expandedTopPx(fractionY, availHeightPx, blobHeightPx, expandedHeightPx).toDp()
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = expandedTopDp)
                    .padding(end = EXPANDED_EDGE_PADDING + edgeInsetDp)
                    .widthIn(max = EXPANDED_MAX_WIDTH)
                    .fillMaxWidth()
                    .onSizeChanged { expandedHeightPx = it.height.toFloat() }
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
                                onExpandedChange(false); true
                            }
                            else -> false
                        }
                    }
                    .semantics(mergeDescendants = false) {
                        contentDescription =
                            "迷你播放器，$playStateText：$chapterLabel。点按打开播放页"
                        customActions = listOf(
                            CustomAccessibilityAction("收起迷你播放器") {
                                if (interactionEnabled) { onExpandedChange(false); true } else false
                            },
                            CustomAccessibilityAction("播放/暂停") {
                                if (interactionEnabled) { onToggle(); true } else false
                            },
                            CustomAccessibilityAction("上移一档") {
                                if (interactionEnabled) {
                                    onFractionYChange(stepBlobFraction(fractionY, -1)); true
                                } else false
                            },
                            CustomAccessibilityAction("下移一档") {
                                if (interactionEnabled) {
                                    onFractionYChange(stepBlobFraction(fractionY, 1)); true
                                } else false
                            },
                        )
                        if (!interactionEnabled) disabled()
                    }
                    .testTag("landscapeMiniExpanded"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 最小收起 affordance（现行横条无收起钮）：贴条左侧的显式收起钮，不改条内语义
                    IconButton(
                        onClick = { onExpandedChange(false) },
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
                        onToggle = onToggle,
                        onOpen = onOpen,
                        modifier = Modifier.weight(1f),
                        positionMs = positionMs,
                        durationMs = durationMs,
                        floating = true,
                    )
                }
            }
        } else {
            val displayTopPx = if (dragTopPx >= 0f) dragTopPx else topAnimatable.value
            val displayTopDp = with(density) { displayTopPx.toDp() }
            val blobShape = RoundedCornerShape(
                topStart = TingBiliShapes.large.topStart,
                topEnd = CornerSize(0),
                bottomEnd = CornerSize(0),
                bottomStart = TingBiliShapes.large.bottomStart,
            )
            var dragModifier: Modifier = Modifier
            if (interactionEnabled) {
                dragModifier = dragModifier
                    // 点按：位移未过 touchSlop 由 detectTapGestures 自身取消（拖动过阈值不触发点按）
                    .pointerInput(Unit) {
                        detectTapGestures { onExpandedChange(true) }
                    }
                    // 纵拖：仿 TingBiliBottomSheet 手柄先例（pointerInput + detectVerticalDragGestures，
                    // 不用 draggable/anchoredDraggable）；第二指/取消走 onDragCancel 回原位不触发点击
                    .pointerInput(availHeightPx, blobHeightPx) {
                        detectVerticalDragGestures(
                            // 本版 API 的 onDragStart 入参为起始 Offset（无可消费事件）；
                            // 防父级滚动/点击穿透的消费由 onVerticalDrag 的 PointerInputChange.consume() 每帧承担
                            onDragStart = {
                                dragging = true
                                dragTopPx = topAnimatable.value
                            },
                            onVerticalDrag = { change, dragAmount ->
                                val maxTop = blobMaxTopPx(availHeightPx, blobHeightPx)
                                dragTopPx = (dragTopPx + dragAmount).coerceIn(0f, maxTop)
                                change.consume()
                            },
                            onDragEnd = {
                                val landed = topPxToFraction(dragTopPx, availHeightPx, blobHeightPx)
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
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = 3.dp,
                shape = blobShape,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = displayTopDp)
                    .padding(end = edgeInsetDp)
                    .width(BLOB_WIDTH)
                    .height(BLOB_HEIGHT)
                    .then(dragModifier)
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
                                onExpandedChange(true); true
                            }
                            else -> false
                        }
                    }
                    .semantics(mergeDescendants = true) {
                        contentDescription =
                            "迷你播放器，已${if (isPlaying) "播放中" else "暂停"}：$chapterLabel。点按展开播放控制"
                        role = Role.Button
                        onClick {
                            if (interactionEnabled) { onExpandedChange(true); true } else false
                        }
                        customActions = listOf(
                            CustomAccessibilityAction("展开迷你播放器") {
                                if (interactionEnabled) { onExpandedChange(true); true } else false
                            },
                            CustomAccessibilityAction("播放/暂停") {
                                if (interactionEnabled) { onToggle(); true } else false
                            },
                            CustomAccessibilityAction("上移一档") {
                                if (interactionEnabled) {
                                    onFractionYChange(stepBlobFraction(fractionY, -1)); true
                                } else false
                            },
                            CustomAccessibilityAction("下移一档") {
                                if (interactionEnabled) {
                                    onFractionYChange(stepBlobFraction(fractionY, 1)); true
                                } else false
                            },
                        )
                        if (!interactionEnabled) disabled()
                    }
                    .testTag("landscapeMiniBlob")
                    .clip(blobShape),
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(8.dp))
                    AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = coverUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(TingBiliShapes.small)
                            .testTag("landscapeMiniBlobCover"),
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(modifier = Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag("landscapeMiniBlobLoading"),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag("landscapeMiniBlobStatus"),
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .width(48.dp)
                            .height(3.dp)
                            .testTag("landscapeMiniBlobProgress"),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                        strokeCap = StrokeCap.Round,
                        drawStopIndicator = {},
                    )
                    Spacer(Modifier.height(4.dp))
                }
            }
        }
    }
}
