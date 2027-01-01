package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 宽窗（L）右栏顶部收起条高度：行内放 48dp 收起键，不悬浮覆盖内容。 */
private val SIDE_PANE_COLLAPSE_HEADER_HEIGHT = 48.dp

/**
 * 辅助面板顶部收起条占高（纯函数，便于单测）：
 * 仅宽窗（L，[compact]=false）预留 48dp；横屏（H，[compact]=true）无收起态，占高 0。
 */
internal fun sidePaneCollapseHeaderHeight(compact: Boolean): Dp =
    if (compact) 0.dp else SIDE_PANE_COLLAPSE_HEADER_HEIGHT

/**
 * 播放页右侧辅助面板（L Supporting pane 2.0 / H media console 2.0 共用）：
 * 右侧单页切换区：歌词（默认）/ 章节 / 定时 / 倍速 / 音质 / 信息，点底部对应按钮显示哪一页，
 * 再按已激活键或按返回键回歌词（2026-12-27 用户定：横屏不弹窗、内容逐个切换不堆叠）。
 * 系统栏安全区由外层布局统一消费一次（L 顶层 Row / H 根 Column），这里不再重复加；
 * IME 例外：侧栏含文本输入（定时 → 自定义），由 [PlayerSidePaneContainer] 在侧栏范围内消费，
 * 让输入框与「开始定时」停在键盘上方，同时底层左栏不缩放（见 [playerSidePaneImePadding]）。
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
    // 腾出的高度全给内容区（默认歌词满高）；横屏不提供收起态（收起=封面展开空页，用户明确不要），
    // 仅宽窗（L）在内容上方预留 48dp 行内放收起键（不悬浮盖住章节模式按钮等页头控件）。
    val stateHolder = rememberSaveableStateHolder()
    PlayerSidePaneContainer(
        compact = compact,
        onCollapse = { vm.sidePaneCollapsed = true },
        modifier = modifier,
    ) {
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
    }
}

/**
 * 侧栏外壳（IME 避让容器 + 仅宽窗的顶部收起键行 + 内容槽）。
 * 系统栏安全区仍由外层布局消费；键盘 inset 只在这里消费一次（见 [playerSidePaneImePadding]），
 * 让侧栏页在键盘弹起时整体缩到键盘上方、内容可滚可达。
 * [imeInsets] 仅用于单测注入（默认系统 IME inset）。
 */
@Composable
internal fun PlayerSidePaneContainer(
    compact: Boolean,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    imeInsets: WindowInsets = WindowInsets.ime,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .playerSidePaneImePadding(imeInsets),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 收起键仅宽窗（L）提供：横屏收起会变成封面展开空页，用户明确不要。
            // 不再浮在内容右上角覆盖页头（章节模式按钮等会被误触）：统一在内容上方预留 48dp 行放收起键，
            // 所有右栏页从同一高度开始，触摸目标保持 48dp。
            val collapseHeaderHeight = sidePaneCollapseHeaderHeight(compact)
            if (collapseHeaderHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(collapseHeaderHeight)
                        .padding(end = 4.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "收起辅助面板",
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content()
            }
        }
    }
}

/** 悬浮 IME 兜底预留比例（滚动视口高度的一半，见 [sleepTimerImeReserveHeight]）。 */
private const val SLEEP_TIMER_IME_RESERVE_FRACTION = 0.5f

/**
 * 悬浮 IME 兜底预留（纯函数，可单测）：自定义输入聚焦时，定时页滚动内容底部追加的滚动余量。
 *
 * 部分悬浮键盘（如平板搜狗悬浮键盘）是独立悬浮窗，不产生 `WindowInsets.ime`，
 * [playerSidePaneImePadding] 拿不到键盘高度，右栏内容不会自动上移；此时按滚动视口高度的一半
 * 预留余量，让定时页内容超出视口可滚，从而能把输入框与「开始定时」滚到覆盖式键盘上方。
 * 只依赖视口高度、不按设备/方向判断；视口高度非正时返回 0。
 */
internal fun sleepTimerImeReserveHeight(viewportHeight: Dp): Dp {
    if (viewportHeight <= 0.dp) return 0.dp
    return viewportHeight * SLEEP_TIMER_IME_RESERVE_FRACTION
}

/**
 * 定时侧栏页是否需要键盘兜底余量（纯函数，可单测）。
 *
 * 搜狗悬浮键盘等场景下 `WindowInsets.ime` / `isImeVisible` 都不可靠（可能恒 0、瞬时抖动或稳定 >0
 * 但外层 `imePadding` 未真正让右栏可滚），所以任何基于系统输入法信号的开关都会把余量误关；
 * 只按「自定义输入展开 + 输入框聚焦 + 未被返回收起标记关掉」判定：
 * - 非内嵌（S 弹层，`inline=false`）或未展开自定义输入 → false（S 弹层根 `imePadding` 已处理）；
 * - 已按返回收起键盘（[dismissedByKeyboardHide]，焦点可能仍在输入框）→ false，余量立刻归零；
 *   再次点击输入框、重新聚焦或重开自定义清标记后恢复；
 * - 其余（自定义输入聚焦）→ true，按 [sleepTimerImeReserveHeight] 追加滚动余量。
 */
internal fun shouldReserveSleepTimerIme(
    inline: Boolean,
    customOpen: Boolean,
    customFocused: Boolean,
    dismissedByKeyboardHide: Boolean,
): Boolean {
    if (!inline || !customOpen) return false
    if (dismissedByKeyboardHide) return false
    return customFocused
}

/** docked 键盘弹起/收起时侧栏视口高度变化阈值（Dp）：超过即认为键盘改变了视口。 */
internal val DOCKED_VIEWPORT_DELTA_THRESHOLD = 48.dp

/**
 * docked 键盘收起检测（纯状态机，可单测）：跟踪定时页滚动视口高度。
 *
 * 手机 H 等 docked 键盘弹起时 [PlayerSidePaneContainer] 的 `imePadding` 压缩侧栏视口
 * （`maxHeight` 明显变小），收起后视口明显回升；而悬浮键盘（平板搜狗悬浮窗）不报 IME inset、
 * 视口不变，因此只对「显著缩小后又显著回升」这一高度轨迹判为 docked 键盘收起，
 * 不影响平板悬浮键盘靠 pre-IME Back 收起的路径。
 *
 * - 首次取值只记基线，不误触发；
 * - 视口变小（键盘弹起/动画逐帧缩小）只记录最低点，不判收起；
 * - 曾显著缩小（相对基线 ≥ [threshold]）且从最低点回升 ≥ [threshold] → 返回 true（收起）；
 * - 未缩小过的窗口变大（如旋转/分屏）只更新基线。
 */
internal class TimerViewportHeightTracker(
    private val threshold: Dp = DOCKED_VIEWPORT_DELTA_THRESHOLD,
) {
    private var baseline: Dp? = null
    private var lowest: Dp? = null
    private var shrunk: Boolean = false

    fun reset() {
        baseline = null
        lowest = null
        shrunk = false
    }

    fun onViewportHeight(height: Dp): Boolean {
        val base = baseline
        if (base == null) {
            baseline = height
            lowest = height
            return false
        }
        val low = lowest ?: height
        if (height < low) {
            // 视口变小（docked 键盘弹起或动画继续）：只跟踪最低点，累计缩小达到阈值才标记曾缩小
            lowest = height
            if (base - height >= threshold) shrunk = true
            return false
        }
        if (shrunk) {
            // 曾显著缩小：从最低点明显回升 → docked 键盘已收起（回升未达阈值前不判，继续等待）
            if (height - low >= threshold) {
                baseline = height
                lowest = height
                shrunk = false
                return true
            }
            return false
        }
        // 未显著缩小过：跟随窗口变大（旋转/分屏）更新基线；首次/同值不触发
        if (height >= base) {
            baseline = maxOf(base, height)
            lowest = baseline
        }
        return false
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
    // 视口高在滚动容器外面取：进入 verticalScroll 后子约束高度无界，拿不到可用高。
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val scrollState = rememberScrollState()
        val scope = rememberCoroutineScope()
        val viewportHeight = maxHeight
        val imeReserve = sleepTimerImeReserveHeight(viewportHeight)
        // 页内滚动容器：内容超高时可滚（浮层内容 inline 后不再自带滚动，避免嵌套）。
        // 悬浮 IME 覆盖时（见 shouldReserveSleepTimerIme）在内容底部追加 imeReserve，
        // 让输入框与「开始定时」可滚到悬浮键盘上方；docked 键盘收起时由视口高度回升检测
        // 清掉收起标记并把滚动位置滚回顶部，避免残留滚动/底部大空白/顶部裁切。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(top = if (compact) 8.dp else 12.dp, bottom = 16.dp),
        ) {
            SleepTimerSheetSection(
                vm = vm,
                onDismiss = onBackToLyrics,
                inline = true,
                inlineImeReserve = imeReserve,
                viewportHeight = viewportHeight,
                onDockedKeyboardHide = {
                    scope.launch { scrollState.scrollTo(0) }
                },
            )
        }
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
        // 收起键已移到顶部独立 48dp 行，不再需要右侧避让（横屏还可多恢复 44dp 内容宽）
        SpeedSheet(
            currentSpeed = trackUi.speed,
            onCommit = onCommit,
            onDismiss = {},
            showDoneButton = false,
            inline = true,
        )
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
