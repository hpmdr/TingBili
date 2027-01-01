package cn.debubu.tingbili.feature.player

import androidx.compose.ui.keepScreenOn
import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_EXPANDED_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.playbackCover
import cn.debubu.tingbili.core.ui.LocalCoverDisplayMode
import cn.debubu.tingbili.core.ui.rememberPinnedImageFormat
import cn.debubu.tingbili.core.ui.LocalSinglePartUsesBvCover
import cn.debubu.tingbili.core.ui.component.FavoriteFolderOption
import cn.debubu.tingbili.core.ui.component.FavoriteFolderSinglePickerContent
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.SheetOverlayHost
import cn.debubu.tingbili.core.ui.util.BiliOpenResult
import cn.debubu.tingbili.core.ui.util.openInBiliApp
import cn.debubu.tingbili.data.bilibili.model.LyricLine
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage

internal data class PlayerLayoutActions(
    val onBack: () -> Unit,
    val onMoreClick: () -> Unit,
    val onSwitchSubtitle: () -> Unit,
    val onChapterClick: () -> Unit,
    val onTimerClick: () -> Unit,
    val onQualityClick: () -> Unit,
    val onSpeedClick: () -> Unit,
    val onInfoClick: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onFavoriteLongClick: () -> Unit,
    val onAuthorClick: () -> Unit,
    val onSeekLyricLine: (LyricLine) -> Unit,
    val onUndoJump: () -> Unit,
    val onLoginClick: () -> Unit,
    val onEnterLyricFullscreen: () -> Unit,
    val onExitLyricFullscreen: () -> Unit,
    /** 横屏右上角关闭：非歌词页时点此回歌词页（歌词页该位置仍是字幕轨名） */
    val onCloseSidePage: () -> Unit = {},
)

internal enum class PlayerLayoutMode {
    /** 单列竖排（竖屏、平板竖屏、窄窗），全屏歌词也走此模式的单列全屏分支 */
    SINGLE_PANE,

    /** 宽且高足够（≥840dp 宽、≥480dp 高）：主窗格 + 右侧字幕窗格 */
    SUPPORTING_PANE,

    /** 矮窗广窗（高 <480dp、宽 ≥600dp）：沉浸横屏双栏，如手机横屏 904×407、旧 16:9 手机横屏 640×360 */
    COMPACT_LANDSCAPE,

    /** 矮窗窄窗（高 <480dp、宽 <600dp）：紧凑单列 + 滚动兜底，覆盖小屏横屏/窄分屏/自由窗口 */
    COMPACT_NARROW,
}

/**
 * 播放页布局模式单点判定（纯函数，可单测）。
 *
 * 对齐官方 Window Size Class 断点：
 * - 高 Compact：< [HEIGHT_DP_MEDIUM_LOWER_BOUND]（480dp）
 * - 宽 Medium：≥ [WIDTH_DP_MEDIUM_LOWER_BOUND]（600dp）
 * - 宽 Expanded：≥ [WIDTH_DP_EXPANDED_LOWER_BOUND]（840dp）
 *
 * 不按设备类型/方向判断；全屏歌词强制单列（由单列布局渲染全屏歌词分支）。
 *
 * 与公共 `resolvePanePolicy` 的**有意差异**（不要为了"对齐"而加 fontScale 回退）：
 * 播放页 H（高 Compact + 宽 Medium）是媒体控制台设计例外——即使 `fontScale ≥ 1.5` 也仍保持
 * `COMPACT_LANDSCAPE` 双栏：左栏隐藏 UP 等次要行、保留章节标题+进度+5 键（播放键 ≥48dp），
 * 右栏内容独立滚动，不套用文本类页面 `fontScale > 1.3` 回退单栏的规则
 * （见 UI_DESIGN_SYSTEM §6.3/§7、ADAPTIVE_REFLOW_PLAN §7-3）。故本函数刻意不接收 `fontScale`。
 */
internal fun resolvePlayerLayoutMode(
    widthDp: Dp,
    heightDp: Dp,
    lyricFullscreen: Boolean,
): PlayerLayoutMode {
    if (lyricFullscreen) return PlayerLayoutMode.SINGLE_PANE
    val heightCompact = heightDp < HEIGHT_DP_MEDIUM_LOWER_BOUND.dp
    val widthMedium = widthDp >= WIDTH_DP_MEDIUM_LOWER_BOUND.dp
    val widthExpanded = widthDp >= WIDTH_DP_EXPANDED_LOWER_BOUND.dp
    return when {
        heightCompact && widthMedium -> PlayerLayoutMode.COMPACT_LANDSCAPE
        heightCompact -> PlayerLayoutMode.COMPACT_NARROW
        widthExpanded -> PlayerLayoutMode.SUPPORTING_PANE
        else -> PlayerLayoutMode.SINGLE_PANE
    }
}

/** 播放页返回目标（顶栏返回与系统返回共用同一优先级，L-16）。 */
internal enum class PlayerBackAction {
    /** 右栏非歌词子页：先回歌词页 */
    CloseSidePage,

    /** 宽窗 Supporting 右栏未收起：先收右栏 */
    CollapseSidePane,

    /** 退页 */
    Exit,
}

/**
 * 播放页返回优先级（纯函数，可单测）：
 * 宽窗 Supporting 已收起 → 退页（收起态下残留的子页 tab 不可见，不应被"回歌词"空耗一次返回）→
 * 右栏非歌词子页回歌词（L/H 侧栏布局）→ 宽窗 Supporting 未收起时收右栏 → 退页。
 *
 * 手机横屏 COMPACT_LANDSCAPE 无收起态（[CollapseSidePane] 仅 SUPPORTING_PANE），
 * SINGLE_PANE / COMPACT_NARROW 不启用侧栏子页拦截，均直接退页。
 */
internal fun resolvePlayerBackAction(
    layoutMode: PlayerLayoutMode,
    sidePaneTab: PlayerSidePaneTab,
    sidePaneCollapsed: Boolean,
): PlayerBackAction {
    // 收起态右栏不可见：即使 sidePaneTab 仍停在收起前子页（如点右上角收起键），
    // 也直接退页，避免"回歌词"看似无反应、要再按一次。
    if (layoutMode == PlayerLayoutMode.SUPPORTING_PANE && sidePaneCollapsed) {
        return PlayerBackAction.Exit
    }
    val sidePaneLayout = layoutMode == PlayerLayoutMode.SUPPORTING_PANE ||
        layoutMode == PlayerLayoutMode.COMPACT_LANDSCAPE
    return when {
        sidePaneLayout && sidePaneTab != PlayerSidePaneTab.LYRICS -> PlayerBackAction.CloseSidePage
        layoutMode == PlayerLayoutMode.SUPPORTING_PANE && !sidePaneCollapsed -> PlayerBackAction.CollapseSidePane
        else -> PlayerBackAction.Exit
    }
}

@Composable
fun PlayerScreen(
    onBack: () -> Unit = {},
    onLoginClick: () -> Unit = {},
    onDetailClick: (String) -> Unit = {},
    onUpClick: (Long) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onSubtitleSettingsClick: () -> Unit = {},
    onCoverSettingsClick: () -> Unit = {},
    onShuffleRepeatSettingsClick: () -> Unit = {},
    vm: PlayerViewModel = hiltViewModel()
) {
    val coverDisplayMode = LocalCoverDisplayMode.current
    val singlePartUsesBvCover = LocalSinglePartUsesBvCover.current
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val trackUi by vm.trackUi.collectAsStateWithLifecycle()
    val keepScreenOnInPlayer by vm.keepScreenOnInPlayer.collectAsStateWithLifecycle()
    // 格式按曲目快照：切格式不重载正在播的封面只对后续请求生效切歌/切章才用新格式
    val imageFormat = rememberPinnedImageFormat(trackUi.track?.let { it.bvid + ":" + it.cid })
    // 注意：进度流（1Hz）不在这里订阅——它只被「进度条 / 辅助栏 / 定时弹层」用，
    // 顶层订阅会让整个播放页 body 每秒重跑一次（REVIEW_REPORT B-03）。
    // 各子组件自己收（见 ProgressBarSection / PlayerAuxBarSection / SleepTimerSheetSection）。
    val lyrUi by vm.lyricUi.collectAsStateWithLifecycle()
    val progressFlow = vm.progressUi
    // pipelineInfo 只在信息页打开时订阅：500ms tick 的上游已在 VM 内按 speed 去重，
    // 这里再省掉关闭期间的订阅（WhileSubscribed 5s 后上游停）。抄 SleepTimerSheetSection 模式。
    val qualityLabel by vm.audioQualityLabel.collectAsStateWithLifecycle()
    val audioOptions by vm.audioOptions.collectAsStateWithLifecycle()
    val loggedIn by vm.isLoggedIn.collectAsStateWithLifecycle()
    val isRefreshing by vm.isRefreshing.collectAsStateWithLifecycle()
    val isDefaultFavorite by vm.isDefaultFavorite.collectAsStateWithLifecycle()
    val favoriteFolders by vm.favoriteFolders.collectAsStateWithLifecycle()
    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    val refreshMessage by vm.message.collectAsStateWithLifecycle()
    LaunchedEffect(refreshMessage) {
        refreshMessage?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }
    // 顶栏=合集名（“在听哪本书”）；章节行在封面下方，显示 “P1 · 章节名”
    // 全屏歌词的 P 名标题行只在全屏分支里算（见 FullscreenLyricsList 调用处），
    // 封面态不订阅 LocalShowQueueNumber。
    val headerTitle = playerHeaderTitle(trackUi.track, trackUi.sourceTitle, trackUi.sourceFolderId)

    val lyricFullscreen = vm.lyricFullscreen
    // 全屏字幕时拦截返回：先退回封面态，再按一次才退出播放页
    BackHandler(enabled = lyricFullscreen) { vm.lyricFullscreen = false }
    val showTimerSheet = vm.showTimerSheet
    val showChapterSheet = vm.showChapterSheet
    val showSubtitleSheet = vm.showSubtitleSheet
    val showMoreSheet = vm.showMoreSheet
    val showInfoSheet = vm.showInfoSheet
    val showQualitySheet = vm.showQualitySheet
    val showSpeedSheet = vm.showSpeedSheet
    val showFavoriteSheet = vm.showFavoriteSheet

    // 歌词行跳转的撤销提示：误触跳走时 4s 内可一键回到原位置
    var undoJump by remember { mutableStateOf<JumpUndo?>(null) }
    val undoScope = rememberCoroutineScope()
    LaunchedEffect(lyricFullscreen) {
        if (!lyricFullscreen) undoJump = null
    }

    // 歌词行点击跳转（全屏字幕与宽屏字幕窗格共用）：记下跳转前位置，4s 内可撤销
    val onSeekLyricLine: (cn.debubu.tingbili.data.bilibili.model.LyricLine) -> Unit = { line ->
        val from = vm.currentPositionMs()
        vm.seekToLyric(line)
        val token = (undoJump?.token ?: 0L) + 1L
        undoJump = JumpUndo(from, formatMs(line.timeMs), token)
        undoScope.launch {
            delay(UNDO_HINT_MS)
            if (undoJump?.token == token) undoJump = null
        }
    }

    val onCopyBv: () -> Unit = {
        trackUi.track?.bvid?.takeIf { it.isNotBlank() }?.let { bv ->
            undoScope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("BV号", bv)))
                TingBiliMessageBus.show("已复制 BV：$bv")
            }
        }
    }

    // 「在 Bilibili 打开」行：点击拉起官方客户端看当前分 P；长按才是复制 BV
    val onOpenInBili: () -> Unit = {
        val track = trackUi.track
        track?.bvid?.takeIf { it.isNotBlank() }?.let { bv ->
            when (openInBiliApp(context, bv, track.cid, track.pageIndex)) {
                BiliOpenResult.APP -> Unit
                BiliOpenResult.BROWSER -> TingBiliMessageBus.show("B 站未安装，已在浏览器打开")
                BiliOpenResult.FAILED -> TingBiliMessageBus.show("无法打开 B 站或浏览器")
            }
        }
    }

    val coverModel = trackUi.track
        ?.playbackCover(coverDisplayMode, singlePartUsesBvCover)
        ?.takeIf { it.isNotBlank() }
        ?.biliImage(BiliImageVariant.LargeCover, imageFormat)
    // 纯色背景：曾试过“全屏模糊封面 + 渐变罩子”，罩子压完几乎看不见，还多一层全屏 RenderEffect，已移除
    // 设置开启时只在「有曲目且播放/加载中」的播放页保持亮屏；暂停、切页或退后台即释放。
    // 封面态与全屏歌词都在同一棵 PlayerScreen 树里，所以常亮范围自然覆盖全屏歌词。
    val keepScreenOn = keepScreenOnInPlayer &&
        trackUi.track != null &&
        (trackUi.isPlaying || trackUi.isLoading)
    // 提示走全局总线（TingBiliMessageBus）：整个 App 只有一个 Snackbar 宿主，挂在壳层顶栏下方。
    TingBiliScaffold { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .then(if (keepScreenOn) Modifier.keepScreenOn() else Modifier)
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            val paneMaxWidth = maxWidth
            val paneMaxHeight = maxHeight
            val layoutMode = resolvePlayerLayoutMode(
                widthDp = maxWidth,
                heightDp = maxHeight,
                lyricFullscreen = lyricFullscreen,
            )
            // L/H 辅助面板启用时，辅助栏五键切右栏单页（已激活再按回歌词）；S 仍开居中弹层。
            // 不再有顶部 Tab 行（2026-12-27 用户定：横屏不弹窗、一个按钮一页）。
            val sidePaneLayout = layoutMode == PlayerLayoutMode.SUPPORTING_PANE ||
                layoutMode == PlayerLayoutMode.COMPACT_LANDSCAPE
            fun sidePaneToggle(target: PlayerSidePaneTab): () -> Unit = {
                vm.openSidePaneTab(
                    if (vm.sidePaneTab == target) PlayerSidePaneTab.LYRICS else target,
                )
            }
            // 顶栏返回箭头与系统返回共用同一优先级（L-16）：先关右栏子页 → 再收宽窗右栏 → 再退页。
            // 事件触发时读取最新 sidePaneTab/collapsed，避免闭包捕获旧值。
            val onNavigateBack: () -> Unit = {
                when (resolvePlayerBackAction(layoutMode, vm.sidePaneTab, vm.sidePaneCollapsed)) {
                    PlayerBackAction.CloseSidePage -> vm.sidePaneTab = PlayerSidePaneTab.LYRICS
                    PlayerBackAction.CollapseSidePane -> vm.sidePaneCollapsed = true
                    PlayerBackAction.Exit -> onBack()
                }
            }
            val actions = PlayerLayoutActions(
                onBack = onNavigateBack,
                onMoreClick = { vm.showMoreSheet = true },
                onSwitchSubtitle = { vm.showSubtitleSheet = true },
                onChapterClick = if (sidePaneLayout) {
                    sidePaneToggle(PlayerSidePaneTab.CHAPTERS)
                } else {
                    { vm.showChapterSheet = true }
                },
                onTimerClick = if (sidePaneLayout) {
                    sidePaneToggle(PlayerSidePaneTab.TIMER)
                } else {
                    { vm.showTimerSheet = true }
                },
                onQualityClick = if (sidePaneLayout) {
                    vm.loadAudioOptions()
                    sidePaneToggle(PlayerSidePaneTab.QUALITY)
                } else {
                    {
                        vm.loadAudioOptions()
                        vm.showQualitySheet = true
                    }
                },
                onSpeedClick = if (sidePaneLayout) {
                    sidePaneToggle(PlayerSidePaneTab.SPEED)
                } else {
                    { vm.showSpeedSheet = true }
                },
                onInfoClick = if (sidePaneLayout) {
                    sidePaneToggle(PlayerSidePaneTab.INFO)
                } else {
                    { vm.showInfoSheet = true }
                },
                onToggleFavorite = { vm.toggleDefaultFavorite() },
                onFavoriteLongClick = { vm.showFavoriteSheet = true },
                onAuthorClick = { vm.openUpSpace(onUpClick) },
                onSeekLyricLine = onSeekLyricLine,
                onUndoJump = {
                    undoJump?.let { undo ->
                        vm.seekTo(undo.fromMs)
                        undoJump = null
                    }
                },
                onLoginClick = onLoginClick,
                onEnterLyricFullscreen = { vm.lyricFullscreen = true },
                onExitLyricFullscreen = { vm.lyricFullscreen = false },
                onCloseSidePage = { vm.sidePaneTab = PlayerSidePaneTab.LYRICS },
            )
            // 返回键优先级（2026-12-27 用户定，L-16 与顶栏返回统一到 resolvePlayerBackAction）：
            // 弹层（SheetOverlayHost 后组合优先）→ 右栏非歌词页回歌词 → 收宽窗右栏 → 退页
            val backAction = resolvePlayerBackAction(layoutMode, vm.sidePaneTab, vm.sidePaneCollapsed)
            val sidePaneOnSubPage = backAction == PlayerBackAction.CloseSidePage
            BackHandler(enabled = sidePaneOnSubPage) {
                vm.sidePaneTab = PlayerSidePaneTab.LYRICS
            }
            // 收右栏拦截只剩宽窗（L Supporting）：横屏已无收起态，该拦截会吞掉一次返回致退不出去
            val canCollapseOnBack = backAction == PlayerBackAction.CollapseSidePane
            BackHandler(enabled = canCollapseOnBack) {
                vm.sidePaneCollapsed = true
            }
            when (layoutMode) {
                PlayerLayoutMode.COMPACT_LANDSCAPE -> PlayerCompactLandscapeLayout(
                    vm = vm,
                    trackUi = trackUi,
                    lyrUi = lyrUi,
                    headerTitle = headerTitle,
                    coverModel = coverModel,
                    progressFlow = progressFlow,
                    qualityLabel = qualityLabel,
                    isFavorite = isDefaultFavorite,
                    undoJump = undoJump,
                    actions = actions,
                )
                PlayerLayoutMode.COMPACT_NARROW -> PlayerCompactNarrowLayout(
                    vm = vm,
                    trackUi = trackUi,
                    lyrUi = lyrUi,
                    headerTitle = headerTitle,
                    coverModel = coverModel,
                    progressFlow = progressFlow,
                    qualityLabel = qualityLabel,
                    isFavorite = isDefaultFavorite,
                    undoJump = undoJump,
                    paneMaxHeight = paneMaxHeight,
                    actions = actions,
                )
                PlayerLayoutMode.SUPPORTING_PANE -> PlayerSupportingPaneLayout(
                    vm = vm,
                    trackUi = trackUi,
                    lyrUi = lyrUi,
                    headerTitle = headerTitle,
                    coverModel = coverModel,
                    progressFlow = progressFlow,
                    qualityLabel = qualityLabel,
                    isFavorite = isDefaultFavorite,
                    undoJump = undoJump,
                    paneMaxWidth = paneMaxWidth,
                    paneMaxHeight = paneMaxHeight,
                    actions = actions,
                )
                PlayerLayoutMode.SINGLE_PANE -> PlayerSinglePaneLayout(
                    vm = vm,
                    trackUi = trackUi,
                    lyrUi = lyrUi,
                    headerTitle = headerTitle,
                    coverModel = coverModel,
                    progressFlow = progressFlow,
                    qualityLabel = qualityLabel,
                    isFavorite = isDefaultFavorite,
                    undoJump = undoJump,
                    lyricFullscreen = lyricFullscreen,
                    paneMaxWidth = paneMaxWidth,
                    paneMaxHeight = paneMaxHeight,
                    actions = actions,
                )
            }
        }
    }

    // 播放页弹窗统一走页内浮层外壳（横竖共用同一容器、同一份内容，与页面同窗口）：
    // 横屏沉浸隐藏状态栏不会被独立弹窗窗口打断，竖屏外观与原底部弹窗一致
    if (showFavoriteSheet && trackUi.track != null) {
        SheetOverlayHost(onDismiss = { vm.showFavoriteSheet = false }) {
            FavoriteFolderSinglePickerContent(
                title = "收藏到收藏夹",
                subtitle = trackUi.track?.title,
                folders = favoriteFolders.map {
                    FavoriteFolderOption(it.id, it.name, it.isDefault, it.checked)
                },
                onDismiss = { vm.showFavoriteSheet = false },
                onToggle = { folderId ->
                    vm.toggleFavoriteFolder(folderId)
                    vm.showFavoriteSheet = false
                },
                onCreateFolder = { name ->
                    vm.createFavoriteFolderAndAdd(name)
                    vm.showFavoriteSheet = false
                },
            )
        }
    }

    if (showTimerSheet) {
        SheetOverlayHost(onDismiss = { vm.showTimerSheet = false }) {
            SleepTimerSheetSection(vm = vm, onDismiss = { vm.showTimerSheet = false })
        }
    }
    if (showChapterSheet) {
        SheetOverlayHost(onDismiss = { vm.showChapterSheet = false }) {
            ChapterSheetContent(
                queue = trackUi.queue,
                currentIndex = trackUi.currentIndex,
                isPlaying = trackUi.isPlaying,
                sourceTitle = trackUi.sourceTitle,
                playOrder = trackUi.playOrder,
                playbackMode = trackUi.playbackMode,
                onPlayOrderChange = vm::setPlayOrder,
                onPlaybackModeChange = vm::setPlaybackMode,
                onSelect = {
                    vm.playAt(it)
                    vm.showChapterSheet = false
                },
            )
        }
    }
    if (showSubtitleSheet) {
        SheetOverlayHost(onDismiss = { vm.showSubtitleSheet = false }) {
            SubtitleSheet(
                tracks = lyrUi.subtitleTracks,
                selectedIndex = lyrUi.subtitleIndex,
                onSelect = {
                    vm.selectSubtitle(it)
                    vm.showSubtitleSheet = false
                },
            )
        }
    }
    // 阻塞式播放失败提示：errorMessage 非空 + 非加载中 +（在线 || 自动重试已用完 || 断网类错误）。
    // 断网类错误即使仍离线也要弹（顶部横幅只讲"网络断开"，不讲起播失败）；
    // 返回键/点外部 = 知道了（只关框不清队列，同一错误不再自动重试打扰）。居中面板同容器。
    val playbackError = trackUi.errorMessage
    if (trackUi.showErrorDialog && playbackError != null) {
        SheetOverlayHost(onDismiss = { vm.dismissPlaybackError() }, centered = true) {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)) {
                Text(
                    text = if (trackUi.isOfflineError) "网络已断开" else "播放失败",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = if (trackUi.isOfflineError) {
                        "$playbackError\n\n网络恢复后会自动重试，也可以现在点「重试」。"
                    } else {
                        playbackError
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = { vm.dismissPlaybackError() }) { Text("知道了") }
                    TextButton(
                        onClick = {
                            vm.next()
                            vm.dismissPlaybackError()
                        },
                        enabled = trackUi.queue.isNotEmpty(),
                    ) { Text("下一首") }
                    TextButton(
                        onClick = { vm.playAt(trackUi.currentIndex) },
                        enabled = trackUi.queue.isNotEmpty() && !trackUi.isLoading,
                    ) { Text("重试") }
                }
            }
        }
    }
    if (showMoreSheet) {
        SheetOverlayHost(onDismiss = { vm.showMoreSheet = false }) {
            PlayerMoreSheetContent(
                bv = trackUi.track?.bvid?.takeIf { it.isNotBlank() },
                refreshing = isRefreshing,
                onRefresh = { vm.refreshBv() },
                onDetail = {
                    trackUi.track?.bvid?.takeIf { it.isNotBlank() }?.let(onDetailClick)
                    vm.showMoreSheet = false
                },
                onCopyBv = {
                    onCopyBv()
                    vm.showMoreSheet = false
                },
                onOpenInBili = {
                    onOpenInBili()
                    vm.showMoreSheet = false
                },
                onSubtitleSettings = {
                    vm.showMoreSheet = false
                    onSubtitleSettingsClick()
                },
                onCoverSettings = {
                    vm.showMoreSheet = false
                    onCoverSettingsClick()
                },
                onShuffleRepeat = {
                    vm.showMoreSheet = false
                    onShuffleRepeatSettingsClick()
                },
                onSettings = {
                    vm.showMoreSheet = false
                    onSettingsClick()
                },
            )
        }
    }
    if (showInfoSheet) {
        val pipelineInfo by vm.pipelineInfo.collectAsStateWithLifecycle()
        SheetOverlayHost(onDismiss = { vm.showInfoSheet = false }) {
            PlaybackInfoSheetContent(
                info = pipelineInfo,
                hasTrack = trackUi.track != null,
                statusText = playbackInfoStatusText(
                    hasTrack = trackUi.track != null,
                    isLoading = trackUi.isLoading,
                    isPlaying = trackUi.isPlaying,
                ),
            )
        }
    }
    if (showQualitySheet) {
        SheetOverlayHost(onDismiss = { vm.showQualitySheet = false }) {
            AudioQualitySheet(
                options = audioOptions,
                onRetry = { vm.loadAudioOptions() },
                onSelect = { code ->
                    vm.showQualitySheet = false
                    if (!vm.selectAudioQuality(code)) onLoginClick()
                },
                showLoginHint = !loggedIn,
                onLoginClick = { vm.showQualitySheet = false; onLoginClick() },
            )
        }
    }
    if (showSpeedSheet) {
        SheetOverlayHost(onDismiss = { vm.showSpeedSheet = false }) {
            SpeedSheet(
                currentSpeed = trackUi.speed,
                onCommit = vm::setSpeed,
                onDismiss = { vm.showSpeedSheet = false },
            )
        }
    }
}
