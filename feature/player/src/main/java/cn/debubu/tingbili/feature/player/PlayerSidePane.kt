package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import kotlinx.coroutines.flow.StateFlow

/**
 * 播放页右侧辅助面板（L Supporting pane 2.0 / H media console 2.0 共用）：
 * 内容为歌词 / 章节 / 信息三段，切换走辅助栏按钮（章节/信息再按一次回歌词）；收起按钮浮动右上角。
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
    // 切内容不丢各自滚动位置：每个内容独立保存 rememberSaveable 状态（收起态由 VM 保存当前内容）。
    // 顶部不再设 Tab 行（2026-12-27 用户定）：切换走辅助栏按钮（章节/信息再按一次回歌词），
    // 腾出的约 48dp 高度全给内容区（默认歌词满高）；收起键浮动右上角不占行高。
    val stateHolder = rememberSaveableStateHolder()
    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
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
                        actions = actions,
                    )
                }
            }
        }
        IconButton(
            onClick = { vm.sidePaneCollapsed = true },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .background(
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    TingBiliShapes.full,
                ),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "收起辅助面板",
            )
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
            // 顶部留 8dp 让首行歌词不贴边被切（2026-12-27 横屏反馈）；非紧凑保持 12dp 间距
            .padding(top = if (compact) 8.dp else 12.dp),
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
    actions: PlayerLayoutActions,
) {
    // 高频管线参数（500ms 上游）只在切到「信息」页且面板展开时由本叶子订阅，
    // 主页面顶层不订阅（WhileSubscribed 5s 后自动停上游）。
    val pipelineInfo by vm.pipelineInfo.collectAsStateWithLifecycle()
    val audioOptions by vm.audioOptions.collectAsStateWithLifecycle()
    val loggedIn by vm.isLoggedIn.collectAsStateWithLifecycle()
    // 进信息页时加载音质档位（与底部「音质」键开弹层同一入口；重复调用由 VM 内部状态复用）
    LaunchedEffect(Unit) { vm.loadAudioOptions() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 24.dp),
    ) {
        // 播放信息在首段（2026-12-27 用户反馈纠正）：点「信息」首屏须见播放信息本身；
        // 倍速/音质区段下移（底部键仍可直接开弹层调速/换档，不靠本页滚动找入口）
        PlaybackInfoSheetContent(
            info = pipelineInfo,
            hasTrack = trackUi.track != null,
            statusText = playbackInfoStatusText(
                hasTrack = trackUi.track != null,
                isLoading = trackUi.isLoading,
                isPlaying = trackUi.isPlaying,
            ),
            showTitle = true,
        )
        Spacer(Modifier.height(12.dp))
        // 倍速区：复用倍速弹层内容（inline 无自带滚动/无「完成」键；底部键仍开弹层，两处同源）。
        // 右侧避让 44dp：收起箭头浮动右上角会压住头部倍速读数（真机截图确认）
        Box(modifier = Modifier.padding(end = 44.dp)) {
            SpeedSheet(
                currentSpeed = trackUi.speed,
                onCommit = vm::setSpeed,
                onDismiss = {},
                showDoneButton = false,
                inline = true,
            )
        }
        Spacer(Modifier.height(20.dp))
        // 音质区：复用弹层选项列表（选中即生效不关闭；需登录档位点击仍走登录页）
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Text(
                text = "切换音质",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "只列出本视频实际提供的档位（从高到低）；换档不断播。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            AudioQualityOptionsContent(
                options = audioOptions,
                onRetry = vm::loadAudioOptions,
                onSelect = { code ->
                    if (!vm.selectAudioQuality(code)) actions.onLoginClick()
                },
                showLoginHint = !loggedIn,
                onLoginClick = actions.onLoginClick,
            )
        }
    }
}
