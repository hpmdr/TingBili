package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus

@Composable
internal fun PlayerSupportingPaneLayout(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    headerTitle: String,
    coverModel: Any?,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    qualityLabel: String,
    isFavorite: Boolean,
    undoJump: JumpUndo?,
    paneMaxWidth: Dp,
    paneMaxHeight: Dp,
    actions: PlayerLayoutActions,
) {
    Box(modifier = Modifier.fillMaxSize()) {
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
            lyricFullscreen = false,
            twoPane = true,
            paneMaxHeight = paneMaxHeight,
            actions = actions,
        )
        // 分隔线贴在主窗格右缘（62% 处）
        Box(
            modifier = Modifier
                .offset(x = paneMaxWidth * 0.62f)
                .fillMaxHeight()
                .width(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        )
        // 支撑窗格：字幕常驻（与全屏歌词同一份 FullscreenLyricsList；无字幕时退迷你卡状态面）
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.38f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 12.dp)
        ) {
            if (lyrUi.subtitleLoadState == SubtitleLoadState.Ready) {
                FullscreenLyricsList(
                    state = lyrUi,
                    title = playerChapterLabel(
                        trackUi.track,
                        trackUi.currentIndex,
                        LocalShowQueueNumber.current,
                    ),
                    onSeekLyric = actions.onSeekLyricLine,
                    // 窗格内点空白不退出（没有全屏可退）；行内标题行点击同样无动作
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
    
    }
}
