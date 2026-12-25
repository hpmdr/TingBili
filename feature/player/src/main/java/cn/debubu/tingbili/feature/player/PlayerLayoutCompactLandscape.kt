package cn.debubu.tingbili.feature.player

import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.findActivity
import coil3.compose.AsyncImage

@Composable
internal fun PlayerCompactLandscapeLayout(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    actions: PlayerLayoutActions,
) {
    val context = LocalContext.current
    // 矮窗横屏沉浸：隐藏状态栏（退出/缩窗自动恢复，上滑临时呼出）
    val activityWindow = remember(context) { findActivity(context)?.window }
    DisposableEffect(activityWindow) {
        val controller = activityWindow?.let {
            WindowCompat.getInsetsController(it, it.decorView)
        }
        val previousBehavior = controller?.systemBarsBehavior
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.statusBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.statusBars())
            if (controller != null && previousBehavior != null) {
                controller.systemBarsBehavior = previousBehavior
            }
        }
    }
    // 矮窗横屏两分栏（用户2026-12-25定）：顶栏 + 左[响应式封面/P名/播放按钮] / 右[字幕/其他5按钮]，底部按钮行与上下两栏同宽对齐，无卡片边框
    Column(
        modifier = Modifier
            .fillMaxSize()
            .playerSafeInsetsPadding()
            .padding(horizontal = 16.dp),
    ) {
        CompactTopBar(headerTitle = headerTitle, lyrUi = lyrUi, actions = actions)
        // 两分栏以封面为基准（用户2026-12-25纠正）：封面占左侧剩余垂直高度，按16:9由高度反推宽度；
        // 左栏宽度由此确定，右栏字幕用剩余横向空间；所有图标固定尺寸不缩放
        BoxWithConstraints(
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) {
            // 左栏底部控件高度不再写死 128dp：随字体缩放动态计算，避免大字体挤压封面与按钮。
            // 首帧按线性字号预算兜底，实际布局后用 onSizeChanged 回填准确高度（兼容系统非线性字体缩放）。
            var measuredBottomHeightPx by remember { mutableIntStateOf(0) }
            val density = LocalDensity.current
            val estimatedChapterTextHeight = with(density) {
                (MaterialTheme.typography.titleMedium.lineHeight.value * density.fontScale +
                    MaterialTheme.typography.bodySmall.lineHeight.value * density.fontScale).dp + 4.dp
            }
            val estimatedBottomControlsHeight =
                maxOf(48.dp, estimatedChapterTextHeight) + 8.dp + 48.dp + 48.dp
            val bottomControlsHeight = if (measuredBottomHeightPx > 0) {
                (measuredBottomHeightPx / density.density).dp
            } else {
                estimatedBottomControlsHeight
            }
            val coverHeight = (maxHeight - bottomControlsHeight).coerceAtLeast(0.dp)
            val coverByHeight = coverHeight * (16f / 9f)
            // 右栏字幕至少留160dp宽；封面超宽时以宽封顶，高度按比例回缩（下方weight间隔吸收差额）
            val maxLeftWidth = (maxWidth - 16.dp - 160.dp).coerceAtLeast(0.dp)
            val coverWidth = minOf(coverByHeight, maxLeftWidth)
            // 播控行 4×IconButton + 紧凑播放钮 = 5×48dp，左栏至少留出其最小宽度防止窄栏重叠
            val leftWidth = maxOf(coverWidth, 240.dp).coerceAtMost(maxLeftWidth)
            Row(modifier = Modifier.fillMaxSize()) {
                // 左栏：封面 / P名+UP主 / 进度 / 播放按钮，常态列宽 = 封面宽；
                // 矮窗大字体下为容纳 240dp 播控行会略宽于封面，封面居中保持 16:9 不拉伸。
                Column(modifier = Modifier.fillMaxHeight().width(leftWidth)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(coverWidth)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(16.dp))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(16.dp),
                            ),
                    ) {
                        AsyncImage(
                            placeholder = rememberCoverPlaceholderPainter(),
                            model = coverModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // 封面被宽度封顶时高度按比例缩小，差额由这段弹性间隔吸收，章节行起始终贴底
                    Spacer(Modifier.weight(1f))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { measuredBottomHeightPx = it.height },
                    ) {
                        Spacer(Modifier.height(8.dp))
                        CompactChapterRow(trackUi = trackUi, isFavorite = isFavorite, actions = actions)
                        ProgressBarSection(
                            vm = vm,
                            enabled = !trackUi.isLoading,
                            compact = true,
                        )
                        CompactTransportRow(vm = vm, trackUi = trackUi, modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(Modifier.width(16.dp))
                // 右栏：字幕吃剩余横向空间，其他5个按钮齐平右栏宽，无边框
                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (lyrUi.subtitleLoadState == SubtitleLoadState.Ready) {
                    FullscreenLyricsList(
                        state = lyrUi,
                        title = playerChapterLabel(
                            trackUi.track,
                            trackUi.currentIndex,
                            LocalShowQueueNumber.current,
                        ),
                        onSeekLyric = actions.onSeekLyricLine,
                        onExit = {},
                        isLoading = trackUi.isLoading,
                        positionFlow = progressFlow,
                        isPlaying = trackUi.isPlaying,
                        speed = trackUi.speed,
                    )
                    undoJump?.let { undo ->
                        UndoJumpHint(
                            label = undo.toLabel,
                            onUndo = actions.onUndoJump,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                        )
                    }
                } else {
                    MiniLyricCard(
                        lyrics = lyrUi.lyrics,
                        currentIndex = lyrUi.currentLyricIndex,
                        status = lyrUi.subtitleLoadState,
                        label = lyrUi.subtitleLabel,
                        trackCount = lyrUi.subtitleTracks.size,
                        onSwitchTrack = actions.onSwitchSubtitle,
                        fontScale = lyrUi.subtitleScale,
                        navigationGeneration = lyrUi.navigationGeneration,
                        lineSpacingDp = lyrUi.lineSpacingDp,
                        sweepOffsetMs = lyrUi.sweepOffsetMs.toLong(),
                        config = SubtitleFocusConfig(
                            variant = SubtitleVariant.MINI,
                            radiusPercent = lyrUi.focusRadius,
                            edgeFade = lyrUi.edgeFade,
                            sweep = lyrUi.karaokeSweep,
                            sweepStyle = lyrUi.sweepStyle,
                            miniGradient = lyrUi.miniGradient,
                            staticMode = lyrUi.staticLyrics,
                        ),
                        positionFlow = progressFlow,
                        isPlaying = trackUi.isPlaying,
                        speed = trackUi.speed,
                        modifier = Modifier.fillMaxSize(),
                        onCardClick = {
                            when (lyrUi.subtitleLoadState) {
                                SubtitleLoadState.Ready -> Unit
                                SubtitleLoadState.Empty -> TingBiliMessageBus.show("暂无字幕")
                                SubtitleLoadState.NoAuth -> actions.onLoginClick()
                                SubtitleLoadState.Error -> vm.retrySubtitles()
                                SubtitleLoadState.Loading -> Unit
                            }
                        },
                    )
                }
                    }
                    PlayerAuxBarSection(
                        vm = vm,
                        playbackMode = trackUi.playbackMode,
                        speedLabel = if (trackUi.speed == 1f) "倍速" else "${trackUi.speed}x",
                        qualityLabel = qualityLabel,
                        onTimerClick = actions.onTimerClick,
                        onChapterClick = actions.onChapterClick,
                        onQualityClick = actions.onQualityClick,
                        onSpeedClick = actions.onSpeedClick,
                        onInfoClick = actions.onInfoClick,
                        compact = true,
                        showDivider = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTopBar(
    headerTitle: String,
    lyrUi: PlayerViewModel.LyricUiState,
    actions: PlayerLayoutActions,
) {
    // 顶栏：返回 + 标题 + CC字幕切换 + 更多（横屏不放全屏字幕入口；UP主挪到左栏P名下）
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "返回",
            )
        }
        Text(
            text = headerTitle,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // 与竖屏字幕卡头同款：CC图标 + 当前轨道名（轨道名自带语言与（AI）标注）+ 多轨时SwapHoriz提示可切换
        val canSwitchSubtitle =
            lyrUi.subtitleLoadState == SubtitleLoadState.Ready &&
                lyrUi.subtitleTracks.size > 1
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = if (canSwitchSubtitle) {
                Modifier
                    .heightIn(min = 48.dp)
                    .widthIn(min = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { actions.onSwitchSubtitle() }
                    .semantics { contentDescription = "切换字幕" }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            } else {
                Modifier
            },
        ) {
            Icon(
                imageVector = Icons.Filled.ClosedCaption,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = lyrUi.subtitleLabel ?: "字幕",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
            )
            if (canSwitchSubtitle) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = actions.onMoreClick) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "播放设置",
            )
        }
    }
}

@Composable
private fun CompactChapterRow(
    trackUi: PlayerViewModel.TrackUiState,
    isFavorite: Boolean,
    actions: PlayerLayoutActions,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playerChapterLabel(
                    trackUi.track,
                    trackUi.currentIndex,
                    LocalShowQueueNumber.current,
                ),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { actions.onChapterClick() },
            )
            // UP主放P名（章节名）下
            trackUi.track?.author?.takeIf { it.isNotBlank() }?.let { author ->
                Text(
                    text = "UP主 · $author",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        FavoriteHeartButton(
            isFavorite = isFavorite,
            onClick = actions.onToggleFavorite,
            onLongClick = actions.onFavoriteLongClick,
        )
    }
}

@Composable
private fun CompactTransportRow(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    modifier: Modifier = Modifier,
) {
    // 播放按钮行：宽度齐平左栏（封面宽），SpaceBetween两端对齐封面边缘，图标固定尺寸
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val sideIconColor = LocalContentColor.current
        IconButton(onClick = { vm.previous() }, enabled = !trackUi.isLoading) {
            Icon(
                imageVector = Icons.Default.SkipPrevious,
                contentDescription = "上一首",
                tint = sideIconColor,
                modifier = Modifier.size(26.dp),
            )
        }
        IconButton(onClick = { vm.skipBackward() }, enabled = !trackUi.isLoading) {
            SkipIcon(
                seconds = trackUi.stepSec,
                forward = false,
                contentDescription = "后退${trackUi.stepSec}秒",
                color = sideIconColor,
            )
        }
        PlayPauseButton(
            isPlaying = trackUi.isPlaying,
            isLoading = trackUi.isLoading,
            onClick = vm::toggle,
            compact = true,
        )
        IconButton(onClick = { vm.skipForward() }, enabled = !trackUi.isLoading) {
            SkipIcon(
                seconds = trackUi.stepSec,
                forward = true,
                contentDescription = "前进${trackUi.stepSec}秒",
                color = sideIconColor,
            )
        }
        IconButton(onClick = { vm.next() }, enabled = !trackUi.isLoading) {
            Icon(
                imageVector = Icons.Default.SkipNext,
                contentDescription = "下一首",
                tint = sideIconColor,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

/**
 * 窄矮窗兜底（宽度 Compact <600dp 且高度 Compact <480dp，如小屏手机横屏、窄分屏/自由窗口）：
 * 单列紧凑布局，保留全部主功能，垂直滚动兜底，不隐藏状态栏。
 */
@Composable
internal fun PlayerCompactNarrowLayout(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
) {
    val scrollState = rememberScrollState()
    val fontScale = LocalDensity.current.fontScale
    Column(
        modifier = Modifier
            .fillMaxSize()
            .playerSafeInsetsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        CompactTopBar(headerTitle = headerTitle, lyrUi = lyrUi, actions = actions)
        Spacer(Modifier.height(4.dp))
        AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = coverModel,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .heightIn(max = (paneMaxHeight * 0.22f).coerceAtLeast(0.dp))
                .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
                .clip(RoundedCornerShape(12.dp))
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    RoundedCornerShape(12.dp),
                ),
        )
        Spacer(Modifier.height(8.dp))
        CompactChapterRow(trackUi = trackUi, isFavorite = isFavorite, actions = actions)
        Spacer(Modifier.height(4.dp))
        ProgressBarSection(
            vm = vm,
            enabled = !trackUi.isLoading,
            compact = true,
        )
        Spacer(Modifier.height(4.dp))
        CompactTransportRow(vm = vm, trackUi = trackUi, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 卡片最小高度随系统字体缩放，2.0x 时多给歌词区高度（外层可滚动，不会挤掉控件）
                .height((paneMaxHeight * 0.30f).coerceIn(72.dp * fontScale, 140.dp * fontScale)),
        ) {
            MiniLyricCard(
                lyrics = lyrUi.lyrics,
                currentIndex = lyrUi.currentLyricIndex,
                status = lyrUi.subtitleLoadState,
                label = lyrUi.subtitleLabel,
                trackCount = lyrUi.subtitleTracks.size,
                onSwitchTrack = actions.onSwitchSubtitle,
                fontScale = lyrUi.subtitleScale,
                navigationGeneration = lyrUi.navigationGeneration,
                lineSpacingDp = lyrUi.lineSpacingDp,
                sweepOffsetMs = lyrUi.sweepOffsetMs.toLong(),
                config = SubtitleFocusConfig(
                    variant = SubtitleVariant.MINI,
                    radiusPercent = lyrUi.focusRadius,
                    edgeFade = lyrUi.edgeFade,
                    sweep = lyrUi.karaokeSweep,
                    sweepStyle = lyrUi.sweepStyle,
                    miniGradient = lyrUi.miniGradient,
                    staticMode = lyrUi.staticLyrics,
                ),
                positionFlow = progressFlow,
                isPlaying = trackUi.isPlaying,
                speed = trackUi.speed,
                modifier = Modifier.fillMaxSize(),
                onCardClick = {
                    when (lyrUi.subtitleLoadState) {
                        SubtitleLoadState.Ready -> actions.onEnterLyricFullscreen()
                        SubtitleLoadState.Empty -> TingBiliMessageBus.show("暂无字幕")
                        SubtitleLoadState.NoAuth -> actions.onLoginClick()
                        SubtitleLoadState.Error -> vm.retrySubtitles()
                        SubtitleLoadState.Loading -> Unit
                    }
                },
            )
            undoJump?.let { undo ->
                UndoJumpHint(
                    label = undo.toLabel,
                    onUndo = actions.onUndoJump,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        PlayerAuxBarSection(
            vm = vm,
            playbackMode = trackUi.playbackMode,
            speedLabel = if (trackUi.speed == 1f) "倍速" else "${trackUi.speed}x",
            qualityLabel = qualityLabel,
            onTimerClick = actions.onTimerClick,
            onChapterClick = actions.onChapterClick,
            onQualityClick = actions.onQualityClick,
            onSpeedClick = actions.onSpeedClick,
            onInfoClick = actions.onInfoClick,
            compact = true,
        )
        Spacer(Modifier.height(8.dp))
    }
}
