package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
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
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
) {
    val compactTwoPane = false
    val mainScrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .then(
                if (twoPane) Modifier.fillMaxHeight().fillMaxWidth(0.62f)
                else Modifier.fillMaxSize()
            )
            // 矮窗横屏：主窗格可滚兜底（高度不足时辅助栏靠滚到达；常规不滚到）
            .then(if (compactTwoPane) Modifier.verticalScroll(mainScrollState) else Modifier)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlayerTopBar(
            title = headerTitle,
            onMoreClick = actions.onMoreClick,
            onBack = actions.onBack,
            titleMaxLines = if (compactTwoPane) 1 else 2,
        )

        Spacer(Modifier.height(if (compactTwoPane) 6.dp else 12.dp))

        if (!lyricFullscreen) {
            AsyncImage(
                placeholder = rememberCoverPlaceholderPainter(),
                model = coverModel,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    // 双窗格时封面高度封顶：平板(高≥480)放行到 48% 窗高让封面响应式占高、把章节/进度自然下推（再高辅助栏出屏，实测调）
                    // 矮窗已走下方三栏分支，此处 0.20 仅作兜底
                    .then(
                        if (twoPane) Modifier.heightIn(max = paneMaxHeight * if (compactTwoPane) 0.20f else 0.48f)
                        else Modifier
                    )
                    .aspectRatio(16f / 9f, matchHeightConstraintsFirst = twoPane)
                    .shadow(18.dp, RoundedCornerShape(16.dp), clip = false)
                    .clip(RoundedCornerShape(16.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(16.dp),
                    ),
            )

            Spacer(Modifier.height(if (compactTwoPane) 6.dp else 12.dp))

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
        Spacer(Modifier.height(if (compactTwoPane) 6.dp else 12.dp))

        if (!lyricFullscreen && twoPane) {
            // 字幕已分到右侧窗格：主窗格此区只留弹性空格，把进度/控件推到底部。
            // 矮窗滚动模式禁 weight（无限高约束下会崩），改固定小空格靠滚兜底。
            if (compactTwoPane) Spacer(Modifier.height(12.dp)) else Spacer(Modifier.weight(1f))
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
        paneMaxHeight = paneMaxHeight,
        actions = actions,
    )
}

