package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliTabRow
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import kotlinx.coroutines.flow.StateFlow

/**
 * 播放页右侧辅助面板（L Supporting pane 2.0 / H media console 2.0 共用）：
 * 顶部 Tab 歌词 / 章节 / 信息 + 收起按钮；内容按 Tab 复用同一套组件，不复制第二份列表。
 * 安全区由外层布局统一消费一次（L 顶层 Row / H 根 Column），这里不再重复加 inset。
 */
@Composable
internal fun PlayerSidePane(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    undoJump: JumpUndo?,
    actions: PlayerLayoutActions,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val tab = vm.sidePaneTab
    // 切 Tab 不丢各自滚动位置：每个 Tab 独立保存 rememberSaveable 状态（收起态由 VM 保存当前 Tab）。
    val stateHolder = rememberSaveableStateHolder()
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TingBiliTabRow(
                tabs = PLAYER_SIDE_PANE_TABS.map { it.label },
                selectedIndex = sidePaneTabIndex(tab),
                onSelect = { index -> vm.sidePaneTab = sidePaneTabAt(index) },
                compact = compact,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { vm.sidePaneCollapsed = true }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "收起辅助面板",
                )
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            stateHolder.SaveableStateProvider(tab.name) {
                when (tab) {
                    PlayerSidePaneTab.LYRICS -> PlayerSidePaneLyrics(
                        trackUi = trackUi,
                        lyrUi = lyrUi,
                        progressFlow = progressFlow,
                        undoJump = undoJump,
                        actions = actions,
                        onRetrySubtitles = vm::retrySubtitles,
                        compact = compact,
                    )
                    PlayerSidePaneTab.CHAPTERS -> PlayerSidePaneChapters(
                        vm = vm,
                        trackUi = trackUi,
                        compact = compact,
                    )
                    PlayerSidePaneTab.INFO -> PlayerSidePaneInfo(
                        vm = vm,
                        trackUi = trackUi,
                    )
                }
            }
        }
    }
}

/** 辅助面板收起态：48dp 宽展开条（状态存 VM，旋转保持）。 */
@Composable
internal fun PlayerSidePaneCollapsedStrip(
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxHeight(),
        contentAlignment = Alignment.TopCenter,
    ) {
        IconButton(onClick = onExpand) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "展开辅助面板",
            )
        }
    }
}

@Composable
private fun PlayerSidePaneLyrics(
    trackUi: PlayerViewModel.TrackUiState,
    lyrUi: PlayerViewModel.LyricUiState,
    progressFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    undoJump: JumpUndo?,
    actions: PlayerLayoutActions,
    onRetrySubtitles: () -> Unit,
    compact: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = if (compact) 0.dp else 12.dp),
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
                        SubtitleLoadState.Error -> onRetrySubtitles()
                        SubtitleLoadState.Loading -> Unit
                    }
                },
            )
        }
    }
}

@Composable
private fun PlayerSidePaneChapters(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
    compact: Boolean,
) {
    // 复用底部弹层同一份章节队列（正序/倒序/播放模式/定位当前）；点选后保持当前 Tab 不关闭面板。
    ChapterQueueContent(
        queue = trackUi.queue,
        currentIndex = trackUi.currentIndex,
        isPlaying = trackUi.isPlaying,
        sourceTitle = trackUi.sourceTitle,
        playOrder = trackUi.playOrder,
        playbackMode = trackUi.playbackMode,
        onPlayOrderChange = vm::setPlayOrder,
        onPlaybackModeChange = vm::setPlaybackMode,
        onSelect = vm::playAt,
        fillHeight = true,
        compact = compact,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PlayerSidePaneInfo(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
) {
    // 高频管线参数（500ms 上游）只在切到「信息」Tab 且面板展开时由本叶子订阅，
    // 主页面顶层不订阅（WhileSubscribed 5s 后自动停上游）。
    val pipelineInfo by vm.pipelineInfo.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp),
    ) {
        PlaybackInfoSheetContent(
            info = pipelineInfo,
            hasTrack = trackUi.track != null,
            statusText = playbackInfoStatusText(
                hasTrack = trackUi.track != null,
                isLoading = trackUi.isLoading,
                isPlaying = trackUi.isPlaying,
            ),
            // 面板已有 Tab 头，不再重复居中标题
            showTitle = false,
        )
    }
}
