package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.theme.MediaScrimSoft
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/**
 * 播放页统一安全区：系统栏（状态栏/导航栏）+ 横屏挖孔/刘海；不含 IME。
 * 播放页本身无文本输入，键盘由页内弹层根节点自行 imePadding 消费，
 * 避免定时器键盘弹起时底层播放页跟着缩放。
 */
@Composable
internal fun Modifier.playerSafeInsetsPadding(): Modifier =
    windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))

@Composable
internal fun SkipIcon(
    seconds: Int,
    forward: Boolean,
    contentDescription: String,
    color: Color = LocalContentColor.current,
) {
    Box(
        modifier = Modifier.size(34.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (forward) Icons.Default.Refresh else Icons.Default.Replay,
            contentDescription = contentDescription,
            tint = color,
            modifier = Modifier.size(34.dp),
        )
        Text(
            text = seconds.toString(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.offset(y = 1.dp),
        )
    }
}

/**
 * 播放/暂停按钮：固定 64dp 圆形容器（紧凑 48dp），三态（播放/暂停/加载）只换内容不换尺寸，
 * 上方字幕组件高度不会因加载或状态切换而跳动。
 */
@Composable
internal fun PlayPauseButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    // 矮窗横屏播控台紧凑钮：48dp（常态 64dp 在矮窗下把底栏顶高近一倍）
    compact: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "pressScale",
    )
    // 播放↔暂停交叉淡入 + 弹性缩放（Apple Music 风格）。
    // seek/缓冲期间 ExoPlayer 会瞬时把 isPlaying 报 false（STATE_BUFFERING 定义如此），
    // 加载中冻结在上一个稳定态，避免图标在快进快退时弹离暂停又弹回。
    var stablePlaying by remember { mutableStateOf(isPlaying) }
    if (!isLoading) stablePlaying = isPlaying
    val glyphPlaying = if (isLoading) stablePlaying else isPlaying
    val playScale by animateFloatAsState(
        targetValue = if (glyphPlaying) 0f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "playScale",
    )
    val pauseScale by animateFloatAsState(
        targetValue = if (glyphPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pauseScale",
    )
    // 加载态延迟 300ms 才出现，快速加载不闪转圈
    var spinnerOn by remember { mutableStateOf(false) }
    LaunchedEffect(isLoading) {
        if (isLoading) {
            delay(300)
            spinnerOn = true
        } else {
            spinnerOn = false
        }
    }

    Box(
        modifier = Modifier
            .size(if (compact) 48.dp else 64.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .shadow(TingBiliElevation.floating, CircleShape)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLoading,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = if (glyphPlaying) null else "播放",
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                    alpha = playScale
                },
        )
        Icon(
            imageVector = Icons.Default.Pause,
            contentDescription = if (glyphPlaying) "暂停" else null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .size(36.dp)
                .graphicsLayer {
                    scaleX = pauseScale
                    scaleY = pauseScale
                    alpha = pauseScale
                },
        )
        // 加载：圆内叠半透明压暗 + 转圈，容器尺寸不变
        AnimatedVisibility(
            visible = spinnerOn,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MediaScrimSoft),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(if (compact) 26.dp else 36.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
internal fun PlayerTopBar(
    title: String,
    onMoreClick: () -> Unit,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
            )
        }

        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            // 长标题自适应：14sp~22sp 逐档缩放，最多两行，仍放不下才省略
            autoSize = TextAutoSize.StepBased(
                minFontSize = 14.sp,
                maxFontSize = 22.sp,
                stepSize = 1.sp,
            ),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                // 右侧只剩 ⋮ 一个动作位，左右留白同步收窄，长合集名多露一行
                .padding(horizontal = 56.dp, vertical = 6.dp),
        )

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                // 实际打开「更多操作」弹层（刷新/详情/字幕设置/播放封面/设置入口等），非直接进播放设置页
                contentDescription = "更多",
            )
        }
    }
}

/**
 * 章节标题行：左侧标题列 + 右侧固定爱心（方案 A）。
 * 长标题时文字列内部省略（两行截断 + UP 名单行截断），爱心 48dp 不参与挤压；
 * 点标题进章节目录看全文。UP 名可点进主页。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerChapterHeader(
    chapterLabel: String,
    author: String?,
    favoriteAvailable: Boolean,
    isFavorite: Boolean,
    onChapterClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onFavoriteClick: () -> Unit,
    onFavoriteLongClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = chapterLabel,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(TingBiliShapes.small)
                    .clickable(onClick = onChapterClick),
            )
            // UP 名可点：进 UP 主主页（Track 不带 mid，由 VM 走 view 接口解析）
            author?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(TingBiliShapes.small)
                        .clickable { onAuthorClick() }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = "UP主 · $it",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "进入 UP 主主页",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (favoriteAvailable) {
            Spacer(Modifier.width(8.dp))
            FavoriteHeartButton(
                isFavorite = isFavorite,
                onClick = onFavoriteClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onFavoriteLongClick()
                },
            )
        }
    }
}

/**
 * 收藏爱心（方案 B）：收藏/取消都做 spring 弹跳 + 空心↔实心交叉，
 * 收藏方向额外一圈扩散圆环（取消不放，保持不对称）。
 * 所有动画值只在 graphicsLayer / Canvas 绘制阶段读取，不触发每帧重组；
 * 容器 48dp 恒定，不参与布局变化。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FavoriteHeartButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val filledTint = MaterialTheme.colorScheme.primary
    val outlineTint = MaterialTheme.colorScheme.onSurface
    // 空心↔实心交叉比例：只在 graphicsLayer lambda 里读，Draw 阶段生效
    val crossfade by animateFloatAsState(
        targetValue = if (isFavorite) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "heartCrossfade",
    )
    val popScale = remember { Animatable(1f) }
    val ringProgress = remember { Animatable(0f) }
    // 跳过首次组合：只在状态真正翻转时弹跳/放环
    var prevFavorite by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite) {
        if (prevFavorite == isFavorite) return@LaunchedEffect
        prevFavorite = isFavorite
        // 连点会取消上一次动画并把 Animatable 停在中间值（圆环/缩放残留），先复位静止态。
        ringProgress.snapTo(0f)
        popScale.snapTo(1f)
        coroutineScope {
            launch {
                popScale.snapTo(0.86f)
                popScale.animateTo(
                    1f,
                    spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            if (isFavorite) launch {
                ringProgress.snapTo(0f)
                ringProgress.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
            }
        }
    }
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClickLabel = if (isFavorite) "取消收藏到我的最爱" else "收藏到我的最爱",
                onLongClickLabel = "选择收藏夹",
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // 扩散圆环：绘制阶段读 ringProgress；静止时 0/1 都不画
        Canvas(modifier = Modifier.matchParentSize()) {
            val p = ringProgress.value
            if (p > 0f && p < 1f) {
                val maxR = size.minDimension / 2f
                drawCircle(
                    color = filledTint.copy(alpha = (1f - p) * 0.7f),
                    radius = maxR * (0.35f + 0.75f * p),
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
        }
        Box(
            modifier = Modifier.graphicsLayer {
                scaleX = popScale.value
                scaleY = popScale.value
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.FavoriteBorder,
                // 外层 combinedClickable 已设标签，这里再给描述会被 TalkBack 念两遍（REVIEW_REPORT H-04）
                contentDescription = null,
                tint = outlineTint,
                modifier = Modifier.graphicsLayer { alpha = 1f - crossfade },
            )
            Icon(
                imageVector = Icons.Filled.Favorite,
                contentDescription = null,
                tint = filledTint,
                modifier = Modifier.graphicsLayer { alpha = crossfade },
            )
        }
    }
}

/**
 * 进度条的真实订阅点：1Hz 进度只让这一块重组，播放页 body 不再每秒重跑（REVIEW_REPORT B-03）。
 */
@Composable
internal fun ProgressBarSection(vm: PlayerViewModel, enabled: Boolean, compact: Boolean = false) {
    val progUi by vm.progressUi.collectAsStateWithLifecycle()
    PlaybackProgressBar(
        positionMs = progUi.positionMs,
        bufferedPositionMs = progUi.bufferedPositionMs,
        durationMs = progUi.durationMs,
        enabled = enabled,
        onSeek = vm::seekTo,
        compact = compact,
    )
}

/** 辅助栏的睡眠定时文案每秒变：订阅下沉到这里，避免整页 body 跟着重跑。 */
@Composable
internal fun PlayerAuxBarSection(
    vm: PlayerViewModel,
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    speedLabel: String,
    qualityLabel: String,
    onTimerClick: () -> Unit,
    onChapterClick: () -> Unit,
    onQualityClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onInfoClick: () -> Unit,
    // 窄栏（如矮窗三栏右栏）紧凑模式：缩小项内边距/图标，否则 5 项溢出
    compact: Boolean = false,
    showDivider: Boolean = true,
    // 单列竖屏用 surfaceContainerLow 圆角 20dp 分组（UI_DESIGN_SYSTEM §10.2）；H 紧凑保持无卡片一屏
    grouped: Boolean = false,
    /** 右栏当前内容（L/H）：章节/信息键激活高亮；S 弹层模式传 null 不高亮 */
    activeTab: PlayerSidePaneTab? = null,
) {
    val progUi by vm.progressUi.collectAsStateWithLifecycle()
    PlayerAuxBar(
        playbackMode = playbackMode,
        sleepLabel = sleepLabel(progUi.sleepRemainSec, progUi.sleepEndOfChapter),
        sleepActive = progUi.sleepRemainSec != null || progUi.sleepEndOfChapter,
        speedLabel = speedLabel,
        qualityLabel = qualityLabel,
        onTimerClick = onTimerClick,
        onChapterClick = onChapterClick,
        onQualityClick = onQualityClick,
        onSpeedClick = onSpeedClick,
        onInfoClick = onInfoClick,
        compact = compact,
        showDivider = showDivider,
        grouped = grouped,
        activeTab = activeTab,
    )
}

/** 定时弹层：只在打开时组合，倒计时每秒刷新也只影响弹层。 */
@Composable
internal fun SleepTimerSheetSection(
    vm: PlayerViewModel,
    onDismiss: () -> Unit,
    /** 内嵌右栏页时去掉自带纵向滚动（外层页容器已滚动，避免嵌套） */
    inline: Boolean = false,
) {
    val progUi by vm.progressUi.collectAsStateWithLifecycle()
    SleepTimerSheet(
        remainSec = progUi.sleepRemainSec,
        totalMin = progUi.sleepTotalSec?.div(60),
        finishChapter = progUi.sleepFinishChapter,
        finishDefault = vm.sleepFinishDefault.collectAsStateWithLifecycle().value,
        lastMin = vm.sleepLastMin.collectAsStateWithLifecycle().value,
        endOfChapter = progUi.sleepEndOfChapter,
        onSelectMinutes = { min, finish -> vm.startSleepTimer(min * 60, finish) },
        onToggleFinish = { vm.setSleepFinishChapter(it) },
        onCancel = { vm.cancelSleepTimer() },
        onDismiss = onDismiss,
        inline = inline,
    )
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun PlaybackProgressBar(
    positionMs: Long,
    bufferedPositionMs: Long,
    durationMs: Long,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
    // 矮窗横屏紧凑：时间与进度线同行、不另占时间行
    compact: Boolean = false,
) {
    var dragRatio by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(0L)
    val positionRatio = ratio(positionMs, safeDuration)
    val bufferedRatio = ratio(bufferedPositionMs, safeDuration).coerceAtLeast(positionRatio)
    val shownRatio = (dragRatio ?: positionRatio).coerceIn(0f, 1f)
    val shownPositionMs = if (dragRatio != null) (shownRatio * safeDuration).toLong() else positionMs
    val remainingMs = (safeDuration - shownPositionMs).coerceAtLeast(0L)

    val activeColor = MaterialTheme.colorScheme.primary
    val bufferedColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)

    Column(modifier = Modifier.fillMaxWidth()) {
        // 自绘进度线：视觉线统一 3dp 细线并贴盒底 5dp，紧邻下方时间行。
        // 非紧凑态触摸盒 24dp（全宽）：细线贴底 5dp 占 17.5–20.5dp，上方 17.5dp 透明、下方 3.5dp 到盒底，
        // 整盒 24dp 全宽仍是触摸热区；触摸高度由 48dp 降到 24dp 是用户接受的取舍。
        // 紧凑态时间文字与线同行，保留 48dp 触摸盒、线仍贴底 5dp（占 41.5–44.5dp）。
        val canSeek = enabled && safeDuration > 0L
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 48.dp else 24.dp)
                .semantics {
                    if (canSeek) {
                        progressBarRangeInfo = ProgressBarRangeInfo(shownRatio, 0f..1f)
                        setProgress { target ->
                            onSeek((target.coerceIn(0f, 1f) * safeDuration).toLong())
                            true
                        }
                    }
                }
                .pointerInput(canSeek, safeDuration) {
                    if (!canSeek) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        dragRatio = (down.position.x / size.width).coerceIn(0f, 1f)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                dragRatio?.let { onSeek((it * safeDuration).toLong()) }
                                dragRatio = null
                                break
                            }
                            if (change.positionChanged()) {
                                dragRatio = (change.position.x / size.width).coerceIn(0f, 1f)
                                change.consume()
                            }
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // 细线风：与 mini 播放器顶部的 2.dp 进度线统一，无常驻圆点。
                // 统一贴底 5dp：非紧凑 24dp 盒内线在 17.5–20.5dp（上方 17.5dp 透明、下方 3.5dp 到盒底）；
                // 紧凑态时间文字放线上方同一 48dp 触摸盒内（线在 41.5–44.5dp），整模块高度不变。
                val baseHeight = 3.dp.toPx()
                val centerY = size.height - 5.dp.toPx()
                val buffered = bufferedRatio.coerceAtLeast(shownRatio).coerceIn(0f, 1f)

                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(0f, centerY - baseHeight / 2f),
                    size = Size(size.width, baseHeight),
                    cornerRadius = CornerRadius(baseHeight / 2f),
                )
                drawRoundRect(
                    color = bufferedColor,
                    topLeft = Offset(0f, centerY - baseHeight / 2f),
                    size = Size(size.width * buffered, baseHeight),
                    cornerRadius = CornerRadius(baseHeight / 2f),
                )
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, centerY - baseHeight / 2f),
                    size = Size(size.width * shownRatio, baseHeight),
                    cornerRadius = CornerRadius(baseHeight / 2f),
                )
                // 只在手指拖动时画手柄点，静止时不占位、不晃
                if (dragRatio != null) {
                    drawCircle(
                        color = activeColor,
                        radius = 5.dp.toPx(),
                        center = Offset(size.width * shownRatio, centerY),
                    )
                }
            }
            if (compact) {
                // 紧凑：时间文字放进度线上方（不铺底色、不叠线），整模块仍只占 48dp 触摸盒一个高度，
                // 已播段（起点附近即使只有十几 dp）也始终完整可见。
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 左侧 Box 吃剩余宽度，内部文字单行省略，避免与右侧时间重叠。
                    Box(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatMs(shownPositionMs) + " / " + formatMs(durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                    }
                    Text(
                        text = "-${formatMs(remainingMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }

        // 时间行在进度线下方：与进度线为同一模块，紧贴（0dp），不另加间距。紧凑模式已同行，不另占行。
        if (!compact) Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatMs(shownPositionMs) + " / " + formatMs(durationMs),
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "-${formatMs(remainingMs)}",
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun ratio(value: Long, durationMs: Long): Float {
    if (durationMs <= 0L) return 0f
    return (value.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
}

internal fun formatMs(ms: Long): String {
    if (ms <= 0) return "0:00"
    val sec = (ms / 1000).toInt()
    val m = sec / 60
    val s = sec % 60
    return if (m >= 60) {
        val h = m / 60
        val mm = m % 60
        "%d:%02d:%02d".format(h, mm, s)
    } else {
        "%d:%02d".format(m, s)
    }
}

/** 睡眠定时辅助栏文案：倒计时 mm:ss / 播完本章 / 定时 */
internal fun sleepLabel(remainSec: Int?, endOfChapter: Boolean): String = when {
    endOfChapter -> "本章止"
    remainSec != null -> String.format(java.util.Locale.ROOT, "%d:%02d", remainSec / 60, remainSec % 60)
    else -> "定时"
}

@Composable
private fun PlayerAuxBar(
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    sleepLabel: String,
    sleepActive: Boolean,
    speedLabel: String,
    qualityLabel: String,
    onTimerClick: () -> Unit,
    onChapterClick: () -> Unit,
    onQualityClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onInfoClick: () -> Unit,
    compact: Boolean = false,
    showDivider: Boolean = true,
    grouped: Boolean = false,
    activeTab: PlayerSidePaneTab? = null,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    val barContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!grouped && showDivider) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuxItem(
                    icon = Icons.Filled.Timer,
                    label = sleepLabel,
                    // 定时页激活高亮优先于倒计时活动色；再按一次回歌词见 PlayerScreen 的 actions
                    tint = if (activeTab == PlayerSidePaneTab.TIMER || sleepActive) activeColor else idleColor,
                    contentDescription = "睡眠定时",
                    onClick = onTimerClick,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                AuxItem(
                    icon = if (playbackMode == cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL) {
                        Icons.AutoMirrored.Filled.List
                    } else {
                        playbackModeIcon(playbackMode)
                    },
                    label = playbackModeShortLabel(playbackMode),
                    // 章节页激活时主色高亮（优先于播放模式指示）；再按一次回歌词见 PlayerScreen 的 actions
                    tint = if (activeTab == PlayerSidePaneTab.CHAPTERS ||
                        playbackMode != cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL
                    ) {
                        activeColor
                    } else {
                        idleColor
                    },
                    contentDescription = "章节目录",
                    onClick = onChapterClick,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                AuxItem(
                    icon = Icons.Filled.Speed,
                    label = speedLabel,
                    tint = if (activeTab == PlayerSidePaneTab.SPEED || speedLabel != "倍速") activeColor else idleColor,
                    contentDescription = "倍速",
                    onClick = onSpeedClick,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                AuxItem(
                    icon = Icons.Filled.HighQuality,
                    label = qualityLabel,
                    tint = if (activeTab == PlayerSidePaneTab.QUALITY) activeColor else idleColor,
                    contentDescription = "音质",
                    onClick = onQualityClick,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
                AuxItem(
                    icon = Icons.Filled.Info,
                    label = "信息",
                    tint = if (activeTab == PlayerSidePaneTab.INFO) activeColor else idleColor,
                    contentDescription = "播放信息",
                    onClick = onInfoClick,
                    compact = compact,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
    if (grouped) {
        Surface(
            shape = TingBiliShapes.xLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                barContent()
            }
        }
    } else {
        barContent()
    }
}

@Composable
private fun AuxItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: androidx.compose.ui.graphics.Color,
    contentDescription: String,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clip(TingBiliShapes.medium)
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 2.dp else 4.dp, vertical = 6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(if (compact) 18.dp else 22.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 封面态实时字幕卡：撑满剩余高度，上2下6窗口 + 当前行自动跟随；空态居中。点击行为按字幕状态分流 */
