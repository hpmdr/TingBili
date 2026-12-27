package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import coil3.compose.AsyncImage

@Composable
internal fun PlayerMainPane(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    lyricFullscreen: Boolean,
    twoPane: Boolean,
    paneMaxWidth: Dp,
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
    modifier: Modifier = Modifier,
    applySafeInsets: Boolean = true,
) {
    // 双栏时外层 Row 统一消费安全区（只消费一次，左右栏都避开 cutout），此处不再重复加内边距。
    val safeInsetsModifier = if (applySafeInsets) Modifier.playerSafeInsetsPadding() else Modifier
    Column(
        modifier = modifier
            .then(safeInsetsModifier)
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlayerTopBar(
            title = headerTitle,
            onMoreClick = actions.onMoreClick,
            onBack = actions.onBack,
        )

        Spacer(Modifier.height(12.dp))

        if (!lyricFullscreen) {
            val coverShape = TingBiliShapes.large
            // 单列：宽约容器 72% 且封顶 300dp（按外层容器约束计算，避免平板竖屏封面无限大）；
            // 双栏：保留按窗高 48% 封顶 + 16:9 反推的响应式封面逻辑。
            val coverModifier = if (twoPane) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = paneMaxHeight * 0.48f)
                    .aspectRatio(16f / 9f, matchHeightConstraintsFirst = true)
            } else {
                val availableWidth = (paneMaxWidth - 40.dp).coerceAtLeast(0.dp)
                Modifier
                    .width(minOf(availableWidth * 0.72f, 300.dp))
                    .aspectRatio(16f / 9f)
            }
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = coverModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = coverModifier
                    .clip(coverShape)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        coverShape,
                    ),
            )

            Spacer(Modifier.height(12.dp))

            // 章节标题行：左标题列吃剩余宽度（weight=1f，最多两行省略），
            // 右侧爱心固定 48dp 再长也挤不动；点标题进章节目录看全文。
            PlayerChapterHeader(
                chapterLabel = playerChapterLabel(
                    trackUi.track,
                    trackUi.currentIndex,
                    LocalShowQueueNumber.current,
                ),
                author = trackUi.track?.author,
                favoriteAvailable = trackUi.track != null,
                isFavorite = isFavorite,
                onChapterClick = actions.onChapterClick,
                onAuthorClick = actions.onAuthorClick,
                onFavoriteClick = actions.onToggleFavorite,
                onFavoriteLongClick = actions.onFavoriteLongClick,
            )
        }

        // 音源错误不再放字幕卡上方（张冠李戴）：阻塞式失败走下面的 PlaybackErrorDialog，
        // 非阻塞断网走顶部全局横幅。字幕卡只显字幕自己的状态。
        Spacer(Modifier.height(12.dp))

        if (!lyricFullscreen && twoPane) {
            // 字幕已分到右侧窗格：主窗格此区只留弹性空格，把进度/控件推到底部。
            // 矮窗滚动模式禁 weight（无限高约束下会崩），改固定小空格靠滚兜底。
            Spacer(Modifier.weight(1f))
        } else if (!lyricFullscreen) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                contentAlignment = Alignment.TopCenter,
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
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 全屏才算：与封面态章节行同口径（P 名）；放分支里，封面态不订阅序号显示设置
                    val fullscreenTitle = playerChapterLabel(
                        trackUi.track,
                        trackUi.currentIndex,
                        LocalShowQueueNumber.current,
                    )
                    FullscreenLyricsList(
                        state = lyrUi,
                        title = fullscreenTitle,
                        onSeekLyric = actions.onSeekLyricLine,
                        onExit = actions.onExitLyricFullscreen,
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
                }
            }
        }

        // 进度与字幕卡间距取 10dp：时间已移至线下，上方是 32dp 触摸盒顶部 27dp 透明，
        // 18dp 会显空，收至 10dp 后卡底到视觉线约 37dp，与下方视觉相当；下方按钮区仍 8dp。
        Spacer(Modifier.height(10.dp))

        ProgressBarSection(vm = vm, enabled = !trackUi.isLoading)

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 加载期 enabled=false 只为挡住点击与读屏语义；Material3 的 disabled 会把
            // LocalContentColor 压暗造成闪灰，这里把内容色钉回环境原色，视觉保持不变。
            val sideIconColor = LocalContentColor.current
            IconButton(onClick = { vm.previous() }, enabled = !trackUi.isLoading) {
                Icon(
                    Icons.Default.SkipPrevious,
                    contentDescription = "上一首",
                    tint = sideIconColor,
                    modifier = Modifier.size(30.dp),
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
                    Icons.Default.SkipNext,
                    contentDescription = "下一首",
                    tint = sideIconColor,
                    modifier = Modifier.size(30.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // 底部辅助栏固定 5 项：定时 / 章节 / 倍速 / 音质 / 信息（字幕切换在字幕卡头部，避免条目增减导致整排跳动）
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
            showDivider = twoPane,
            grouped = !twoPane,
            activeTab = if (twoPane) vm.sidePaneTab else null,
        )

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun PlayerSinglePaneLayout(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    lyricFullscreen: Boolean,
    paneMaxWidth: Dp,
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
) {
    PlayerMainPane(
        vm = vm,
        trackUi = trackUi,
        lyrUi = lyrUi,
        headerTitle = headerTitle,
        coverModel = coverModel,
        progressFlow = progressFlow,
        qualityLabel = qualityLabel,
        isFavorite = isFavorite,
        undoJump = undoJump,
        lyricFullscreen = lyricFullscreen,
        twoPane = false,
        paneMaxWidth = paneMaxWidth,
        paneMaxHeight = paneMaxHeight,
        modifier = Modifier.fillMaxSize(),
        applySafeInsets = true,
        actions = actions,
    )
}

