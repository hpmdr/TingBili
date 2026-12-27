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
 * 右侧单页切换区：歌词（默认）/ 章节 / 定时 / 倍速 / 音质 / 信息，点底部对应按钮显示哪一页，
 * 再按已激活键或按返回键回歌词（2026-12-27 用户定：横屏不弹窗、内容逐个切换不堆叠）。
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
    // 切内容不丢各自滚动位置：每个内容独立保存 rememberSaveable 状态。
    // 顶部不再设 Tab 行（2026-12-27 用户定）：切换走辅助栏按钮（已激活再按回歌词、返回键回歌词），
    // 腾出的约 48dp 高度全给内容区（默认歌词满高）；横屏不再提供收起态（收起=封面展开空页，用户明确不要）。
    val stateHolder = rememberSaveableStateHolder()
    Box(modifier = modifier.fillMaxSize()) {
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
                PlayerSidePaneTab.TIMER -> PlayerSidePaneTimer(
                    vm = vm,
                    onBackToLyrics = { vm.sidePaneTab = PlayerSidePaneTab.LYRICS },
                    compact = compact,
                )
                PlayerSidePaneTab.SPEED -> PlayerSidePaneSpeed(
                    trackUi = trackUi,
                    onCommit = vm::setSpeed,
                    compact = compact,
                )
                PlayerSidePaneTab.QUALITY -> PlayerSidePaneQuality(
                    vm = vm,
                    actions = actions,
                )
            }
        }
        // 收起键仅宽窗（L）提供：横屏收起会变成封面展开空页，用户明确不要；L 收起仍由返回键/展开条进出
        if (!compact) {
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
        hideRowMeta = compact,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PlayerSidePaneInfo(
    vm: PlayerViewModel,
    trackUi: PlayerViewModel.TrackUiState,
) {
    // 高频管线参数（500ms 上游）只在切到「信息」页且面板展开时由本叶子订阅，
    // 主页面顶层不订阅（WhileSubscribed 5s 后自动停上游）。
    val pipelineInfo by vm.pipelineInfo.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 24.dp),
    ) {
        // 只显示播放信息本身（2026-12-27 用户定）：倍速/音质各有自己独立的右栏页，不再拼进本页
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
    }
}

/** 定时页：复用居中浮层同一份睡眠定时内容（选定后回歌词；取消定时保留歌词页）。 */
@Composable
private fun PlayerSidePaneTimer(
    vm: PlayerViewModel,
    onBackToLyrics: () -> Unit,
    compact: Boolean,
) {
    // 页内滚动容器：内容超高时可滚（浮层内容 inline 后不再自带滚动，避免嵌套）
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = if (compact) 8.dp else 12.dp, bottom = 16.dp),
    ) {
        SleepTimerSheetSection(
            vm = vm,
            onDismiss = onBackToLyrics,
            inline = true,
        )
    }
}

/** 倍速页：复用倍速浮层内容（inline 无自带滚动/无「完成」键；预设点选即生效）。 */
@Composable
private fun PlayerSidePaneSpeed(
    trackUi: PlayerViewModel.TrackUiState,
    onCommit: (Float) -> kotlinx.coroutines.Deferred<Boolean>,
    compact: Boolean,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = if (compact) 8.dp else 12.dp, bottom = 24.dp),
    ) {
        // 右侧避让 44dp：宽窗收起箭头浮动右上角会压住头部倍速读数
        Box(modifier = Modifier.padding(end = 44.dp)) {
            SpeedSheet(
                currentSpeed = trackUi.speed,
                onCommit = onCommit,
                onDismiss = {},
                showDoneButton = false,
                inline = true,
            )
        }
    }
}

/** 音质页：复用浮层选项列表（选中即生效不切页；需登录档位点击仍走登录页）。 */
@Composable
private fun PlayerSidePaneQuality(
    vm: PlayerViewModel,
    actions: PlayerLayoutActions,
) {
    val audioOptions by vm.audioOptions.collectAsStateWithLifecycle()
    val loggedIn by vm.isLoggedIn.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadAudioOptions() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 24.dp, start = 20.dp, end = 20.dp),
    ) {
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
