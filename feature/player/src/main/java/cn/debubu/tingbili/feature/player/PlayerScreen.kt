package cn.debubu.tingbili.feature.player

import androidx.compose.runtime.derivedStateOf

import androidx.compose.material.icons.filled.History

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.keepScreenOn

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Surface
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalTime
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.playbackCover
import cn.debubu.tingbili.core.ui.LocalCoverDisplayMode
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.rememberPinnedImageFormat
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.LocalSinglePartUsesBvCover
import cn.debubu.tingbili.core.ui.component.FavoriteFolderOption
import cn.debubu.tingbili.core.ui.component.FavoriteFolderSinglePickerContent
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleStage
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.subtitle.TIGHT_LINE_HEIGHT
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButton
import cn.debubu.tingbili.core.ui.component.TingBiliTrackRow
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SheetOverlayHost
import cn.debubu.tingbili.core.ui.component.TingBiliSheetContent
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.core.ui.trackMetaLabel
import cn.debubu.tingbili.core.ui.util.BiliOpenResult
import cn.debubu.tingbili.core.ui.util.openInBiliApp
import cn.debubu.tingbili.data.bilibili.model.LyricLine
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage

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

    var lyricFullscreen by rememberSaveable { mutableStateOf(false) }
    // 矮窗横屏双窗格时主窗格滚动状态（见 compactTwoPane）：无此分支时不滚动，状态闲置无害
    val mainScrollState = androidx.compose.foundation.rememberScrollState()
    // 全屏字幕时拦截返回：先退回封面态，再按一次才退出播放页
    BackHandler(enabled = lyricFullscreen) { lyricFullscreen = false }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showChapterSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showQualitySheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showFavoriteSheet by remember { mutableStateOf(false) }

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
        // 宽屏支撑窗格（Expanded+ 且非全屏歌词）：主窗格占 62%，右侧 38% 常驻字幕（全屏歌词列表同款内容）。
        // 章节/队列留在主窗格走原底部弹层。判定用本容器实际 constraints（官方对内容级组件的要求），不读设备/方向。
        val twoPane = !lyricFullscreen && maxWidth >= 840.dp
        // Column 作用域内读不到 BoxWithConstraints 接收者，先捕获为局部量
        val paneMaxWidth = maxWidth
        val paneMaxHeight = maxHeight
        // 矮窗横屏（如手机横屏高 ~407dp）：主窗格须紧凑（压封面/顶栏/间距），否则辅助栏出屏
        val compactTwoPane = twoPane && paneMaxHeight < 480.dp
    if (compactTwoPane) {
        // 矮窗横屏沉浸：隐藏状态栏（退出/缩窗自动恢复，上滑临时呼出）
        val activityWindow = remember {
            (context as? android.app.Activity)?.window
        }
        DisposableEffect(Unit) {
            val controller = activityWindow?.let {
                WindowCompat.getInsetsController(it, it.decorView)
            }
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.statusBars())
            onDispose { controller?.show(WindowInsetsCompat.Type.statusBars()) }
        }
        // 矮窗横屏两分栏（用户2026-12-25定）：顶栏 + 左[响应式封面/P名/播放按钮] / 右[字幕/其他5按钮]，底部按钮行与上下两栏同宽对齐，无卡片边框
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            // 顶栏：返回 + 标题 + CC字幕切换 + 更多（横屏不放全屏字幕入口；UP主挪到左栏P名下）
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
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
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showSubtitleSheet = true }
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
                IconButton(onClick = { showMoreSheet = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "播放设置",
                    )
                }
            }
            // 两分栏以封面为基准（用户2026-12-25纠正）：封面占左侧剩余垂直高度，按16:9由高度反推宽度；
            // 左栏宽度由此确定，右栏字幕用剩余横向空间；所有图标固定尺寸不缩放
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                // 左栏高度预算：章节行48（收藏钮高）+间隔8+紧凑进度24+播放按钮48 = 128dp，其余全给封面高
                val coverHeight = (maxHeight - 128.dp).coerceAtLeast(0.dp)
                val coverByHeight = coverHeight * (16f / 9f)
                // 右栏字幕至少留160dp宽；封面超宽时以宽封顶，高度按比例回缩（下方weight间隔吸收差额）
                val leftWidth = minOf(
                    coverByHeight,
                    (maxWidth - 16.dp - 160.dp).coerceAtLeast(0.dp),
                )
                Row(modifier = Modifier.fillMaxSize()) {
                    // 左栏：封面 / P名+UP主 / 进度 / 播放按钮，列宽 = 封面宽
                    Column(modifier = Modifier.fillMaxHeight().width(leftWidth)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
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
                        Spacer(Modifier.height(8.dp))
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
                                    modifier = Modifier.clickable { showChapterSheet = true },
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
                                isFavorite = isDefaultFavorite,
                                onClick = { vm.toggleDefaultFavorite() },
                                onLongClick = { showFavoriteSheet = true },
                            )
                        }
                        ProgressBarSection(
                            vm = vm,
                            enabled = !trackUi.isLoading,
                            compact = true,
                        )
                        // 播放按钮行：宽度齐平左栏（封面宽），SpaceBetween两端对齐封面边缘，图标固定尺寸
                        Row(
                            modifier = Modifier.fillMaxWidth(),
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
                            onSeekLyric = onSeekLyricLine,
                            onExit = {},
                            isLoading = trackUi.isLoading,
                            positionFlow = progressFlow,
                            isPlaying = trackUi.isPlaying,
                            speed = trackUi.speed,
                        )
                        undoJump?.let { undo ->
                            UndoJumpHint(
                                label = undo.toLabel,
                                onUndo = {
                                    vm.seekTo(undo.fromMs)
                                    undoJump = null
                                },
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
                            onSwitchTrack = { showSubtitleSheet = true },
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
                                    SubtitleLoadState.NoAuth -> onLoginClick()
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
                            onTimerClick = { showTimerSheet = true },
                            onChapterClick = { showChapterSheet = true },
                            onQualityClick = { vm.loadAudioOptions(); showQualitySheet = true },
                            onSpeedClick = { showSpeedSheet = true },
                            onInfoClick = { showInfoSheet = true },
                            compact = true,
                            showDivider = false,
                        )
                    }
                }
            }
        }
    } else {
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
            onMoreClick = { showMoreSheet = true },
            onBack = onBack,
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
                isFavorite = isDefaultFavorite,
                onChapterClick = { showChapterSheet = true },
                onAuthorClick = { vm.openUpSpace(onUpClick) },
                onFavoriteClick = { vm.toggleDefaultFavorite() },
                onFavoriteLongClick = { showFavoriteSheet = true },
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
                    onSwitchTrack = { showSubtitleSheet = true },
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
                            SubtitleLoadState.Ready -> lyricFullscreen = true
                            SubtitleLoadState.Empty -> TingBiliMessageBus.show("暂无字幕")
                            SubtitleLoadState.NoAuth -> onLoginClick()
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
                        onSeekLyric = onSeekLyricLine,
                        onExit = { lyricFullscreen = false },
                        isLoading = trackUi.isLoading,
                        positionFlow = progressFlow,
                        isPlaying = trackUi.isPlaying,
                        speed = trackUi.speed,
                    )
                    undoJump?.let { undo ->
                        UndoJumpHint(
                            label = undo.toLabel,
                            onUndo = {
                                vm.seekTo(undo.fromMs)
                                undoJump = null
                            },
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
            onTimerClick = { showTimerSheet = true },
            onChapterClick = { showChapterSheet = true },
            onQualityClick = { vm.loadAudioOptions(); showQualitySheet = true },
            onSpeedClick = { showSpeedSheet = true },
            onInfoClick = { showInfoSheet = true },
        )

        Spacer(Modifier.height(8.dp))
    }
        if (twoPane) {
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
                        onSeekLyric = onSeekLyricLine,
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
                            onUndo = {
                                vm.seekTo(undo.fromMs)
                                undoJump = null
                            },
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
                        onSwitchTrack = { showSubtitleSheet = true },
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
                                SubtitleLoadState.NoAuth -> onLoginClick()
                                SubtitleLoadState.Error -> vm.retrySubtitles()
                                SubtitleLoadState.Loading -> Unit
                            }
                        },
                    )
                }
            }
        }
    }
    }
    }

    // 播放页弹窗统一走页内浮层外壳（横竖共用同一容器、同一份内容，与页面同窗口）：
    // 横屏沉浸隐藏状态栏不会被独立弹窗窗口打断，竖屏外观与原底部弹窗一致
    if (showFavoriteSheet && trackUi.track != null) {
        SheetOverlayHost(onDismiss = { showFavoriteSheet = false }) {
            FavoriteFolderSinglePickerContent(
                title = "收藏到收藏夹",
                subtitle = trackUi.track?.title,
                folders = favoriteFolders.map {
                    FavoriteFolderOption(it.id, it.name, it.isDefault, it.checked)
                },
                onDismiss = { showFavoriteSheet = false },
                onToggle = { folderId ->
                    vm.toggleFavoriteFolder(folderId)
                    showFavoriteSheet = false
                },
                onCreateFolder = { name ->
                    vm.createFavoriteFolderAndAdd(name)
                    showFavoriteSheet = false
                },
            )
        }
    }

    if (showTimerSheet) {
        SheetOverlayHost(onDismiss = { showTimerSheet = false }) {
            SleepTimerSheetSection(vm = vm, onDismiss = { showTimerSheet = false })
        }
    }
    if (showChapterSheet) {
        SheetOverlayHost(onDismiss = { showChapterSheet = false }) {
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
                    showChapterSheet = false
                },
            )
        }
    }
    if (showSubtitleSheet) {
        SheetOverlayHost(onDismiss = { showSubtitleSheet = false }) {
            SubtitleSheet(
                tracks = lyrUi.subtitleTracks,
                selectedIndex = lyrUi.subtitleIndex,
                onSelect = {
                    vm.selectSubtitle(it)
                    showSubtitleSheet = false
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
        SheetOverlayHost(onDismiss = { showMoreSheet = false }) {
            PlayerMoreSheetContent(
                bv = trackUi.track?.bvid?.takeIf { it.isNotBlank() },
                refreshing = isRefreshing,
                onRefresh = { vm.refreshBv() },
                onDetail = {
                    trackUi.track?.bvid?.takeIf { it.isNotBlank() }?.let(onDetailClick)
                    showMoreSheet = false
                },
                onCopyBv = {
                    onCopyBv()
                    showMoreSheet = false
                },
                onOpenInBili = {
                    onOpenInBili()
                    showMoreSheet = false
                },
                onSubtitleSettings = {
                    showMoreSheet = false
                    onSubtitleSettingsClick()
                },
                onCoverSettings = {
                    showMoreSheet = false
                    onCoverSettingsClick()
                },
                onShuffleRepeat = {
                    showMoreSheet = false
                    onShuffleRepeatSettingsClick()
                },
                onSettings = {
                    showMoreSheet = false
                    onSettingsClick()
                },
            )
        }
    }
    if (showInfoSheet) {
        val pipelineInfo by vm.pipelineInfo.collectAsStateWithLifecycle()
        SheetOverlayHost(onDismiss = { showInfoSheet = false }) {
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
        SheetOverlayHost(onDismiss = { showQualitySheet = false }) {
            AudioQualitySheet(
                options = audioOptions,
                onRetry = { vm.loadAudioOptions() },
                onSelect = { code ->
                    showQualitySheet = false
                    if (!vm.selectAudioQuality(code)) onLoginClick()
                },
                showLoginHint = !loggedIn,
                onLoginClick = { showQualitySheet = false; onLoginClick() },
            )
        }
    }
    if (showSpeedSheet) {
        SheetOverlayHost(onDismiss = { showSpeedSheet = false }) {
            SpeedSheet(
                currentSpeed = trackUi.speed,
                onCommit = vm::setSpeed,
                onDismiss = { showSpeedSheet = false },
            )
        }
    }
}

/** 右上 ⋮ 动作表（A4 极简）：无图标细分割线，内容 / 播放两组；与底部 AuxBar 零重复。
 *  窗宽足够时两组左右并排（同一批行组件按宽排布，横屏矮窗下不滚页全见）；窄窗单列。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerMoreSheetContent(
    bv: String?,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDetail: () -> Unit,
    onCopyBv: () -> Unit,
    onOpenInBili: () -> Unit,
    onSubtitleSettings: () -> Unit,
    onCoverSettings: () -> Unit,
    onShuffleRepeat: () -> Unit,
    onSettings: () -> Unit,
) {
    // 页内浮层正文：外壳（遮罩/手柄/关闭）由 SheetOverlayHost 提供，本函数只负责内容排布
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 宽窗（横屏矮窗弹窗宽 640dp）两组并排：内容组左、播放组右，用宽换高不滚页
            val wide = maxWidth >= 560.dp
            // 并排行距收紧一档：单列高度约 520dp，双列后播放组 4 行决定高度，8dp 时约 345dp
            val rowPadding = if (wide) 5 else 12
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (wide) 8.dp else 32.dp),
            ) {
                Text(
                    text = "更多操作",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = if (wide) 4.dp else 8.dp),
                )
                @Composable
                fun contentGroup() {
                    MoreGroupTitle("内容", topPadding = if (wide) 4 else 12)
                    MoreBareRow(
                        title = if (refreshing) "正在刷新…" else "刷新当前内容",
                        subtitle = "重新拉取分P与播放地址",
                        busy = refreshing,
                        enabled = !refreshing,
                        onClick = onRefresh,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "查看 BV 详情",
                        subtitle = "跳转视频详情页",
                        onClick = onDetail,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "在 Bilibili 打开",
                        subtitle = if (bv != null) "长按可复制 BV" else "当前没有 BV",
                        onClick = onOpenInBili,
                        onLongClick = onCopyBv,
                        enabled = bv != null,
                        verticalPadding = rowPadding,
                    )
                }
                @Composable
                fun playGroup() {
                    MoreGroupTitle("播放", topPadding = if (wide) 4 else 12)
                    MoreBareRow(
                        title = "字幕设置",
                        subtitle = "播放模式 · 字号扫光 · 全屏效果",
                        onClick = onSubtitleSettings,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "播放封面",
                        subtitle = "播放页、迷你播放器与系统媒体封面",
                        onClick = onCoverSettings,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "随机循环方式",
                        subtitle = "随机决定下一首怎么挑，播完是否回头单独设置",
                        onClick = onShuffleRepeat,
                        verticalPadding = rowPadding,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                    MoreBareRow(
                        title = "全部播放设置",
                        subtitle = "可改：步进秒数 · 定时默认 · 睡眠偏好 · 默认音质",
                        onClick = onSettings,
                        verticalPadding = rowPadding,
                    )
                }
                if (wide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) { contentGroup() }
                        Column(modifier = Modifier.weight(1f)) { playGroup() }
                    }
                } else {
                    contentGroup()
                    playGroup()
                }
            }
        }
}

@Composable
private fun MoreGroupTitle(text: String, topPadding: Int = 12) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, top = topPadding.dp, bottom = 2.dp),
    )
}

/** A4 极简行：无图标，左标题 + 副标题，右 › / 转圈，行间细分割线。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MoreBareRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    busy: Boolean = false,
    enabled: Boolean = true,
    verticalPadding: Int = 12,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 8.dp, vertical = verticalPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            Text(
                text = "›",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
/**
 * 播放信息二级页（A4 极简，随更多菜单同语言）：‹ 返回上一级，当前状态 + 音频 / 播放分组 K-V + DSP 状态提示。
 * 只读。只有「没有在播曲目」时才隐藏技术行；**暂停、播完仍完整展示**——
 * 参数是起播时系统回调进来的真实值，暂停不会让它失效，隐藏等于看不到当前这一曲的格式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlaybackInfoSheetContent(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    hasTrack: Boolean,
    statusText: String,
) {
    val stage = playbackInfoStage(hasTrack, info.hasParameters)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 32.dp),
    ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "播放信息",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(),
                )
            }
            // 当前状态永远第一行：暂停/播完都是"当前这一曲"的状态，不是"没有信息"
            PlaybackInfoRow("当前状态", statusText)
            when (stage) {
                PlaybackInfoStage.NoTrack, PlaybackInfoStage.Preparing -> {
                    Text(
                        text = if (stage == PlaybackInfoStage.NoTrack) {
                            "还没有在播的音频。开始播放后，这里会显示解码器、格式、码率等真实管线参数；下面是当前开关与偏好，随时可改。"
                        } else {
                            "这一曲的管线参数还没读出来（起播或恢复播放后会显示）；下面是当前开关与偏好。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.height(4.dp))
                    PlaybackInfoPreferenceRows(info)
                }
                // 参数已就绪：暂停、播完都照常展示（值不会失效，只是不再变化）。
                // 宽窗（横屏矮窗弹窗内宽约600dp）音频/播放两组并排，用宽换高不滚页；同行组件仅收紧标签宽
                PlaybackInfoStage.Ready -> BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 540.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                PlaybackInfoAudioRows(info, labelWidth = 84.dp)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                PlaybackInfoPlayRows(info, labelWidth = 84.dp)
                            }
                        }
                    } else {
                        PlaybackInfoTechnicalRows(info)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // 固定科普：三级解码的功耗顺序 + SoC 侧实测通说，不随本机探测结果变化。
            Text(
                text = "解码功耗：DSP 卸载最低，硬件解码次之，CPU 软件解码最高。" +
                    "DSP 卸载由低功耗芯片解码、主芯片可休眠，比硬解更省电；硬解又比 CPU 软解省电。" +
                    "真机实测：高通旗舰 SoC 一般支持 DSP 卸载和音频硬解；联发科 SoC 一般只支持软解。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
}

/** 音频组技术行：单列与双列共用同一批行，仅标签列宽按列宽收紧。 */
@Composable
private fun PlaybackInfoAudioRows(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    MoreGroupTitle("音频")
    PlaybackInfoRow("封装/编码", info.mimeType ?: "读取中…", labelWidth)
    info.codecs?.let { PlaybackInfoRow("编码参数", it, labelWidth) }
    // 码率：容器写了就用真实值（AAC/E-AC-3）；没写（Hi-Res FLAC 是 VBR 且容器头
    // 不含码率）先用接口档位标称值兜底；整集命中本地缓存连解析都不发生时，
    // 给终态「无损 VBR」，不能永远停在「读取中…」误导成还在加载
    // 码率只认容器/解码格式里的**实际**码率：没读到就显示「读取中…」，
    // 绝不拿接口的档位标称值（192K/132K/64K）充数——那是"这一档标多少"，
    // 不是"这段字节实际多少"。Hi-Res FLAC 是 VBR、容器头不写码率，给终态「无损 VBR」。
    PlaybackInfoRow(
        "码率",
        when {
            info.bitrateKbps != null -> "${info.bitrateKbps} kbps"
            info.mimeType?.startsWith("audio/flac") == true -> "无损 VBR（无固定码率）"
            else -> "读取中…"
        },
        labelWidth,
    )
    PlaybackInfoRow("采样率", if (info.sampleRateHz > 0) "${info.sampleRateHz} Hz" else "读取中…", labelWidth)
    PlaybackInfoRow("声道", if (info.channelCount > 0) info.channelCount.toString() else "读取中…", labelWidth)
}

/** 播放组技术行：与音频组同理。 */
@Composable
private fun PlaybackInfoPlayRows(
    info: cn.debubu.tingbili.core.media.PipelineInfo,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    MoreGroupTitle("播放")
    PlaybackInfoRow(
        "解码器",
        info.decoderName ?: if (info.offloadActive) "DSP 芯片直接解码（不经过 CPU）" else "读取中…",
        labelWidth,
    )
    PlaybackInfoRow(
        "解码方式",
        when {
            info.offloadActive -> "DSP 硬件直解（功耗最低）"
            // 格式已回调但解码器名还没到（起播瞬间）：不写"未知"吓人
            info.decoderName == null -> "读取中…"
            else -> info.decoderKind
        },
        labelWidth,
    )
    PlaybackInfoRow(
        "DSP 卸载",
        when {
            !info.offloadEnabled -> "已关闭（可在设置里打开，灭屏听歌更省电）"
            info.offloadActive && info.offloadSleeping -> "生效中：低功耗芯片解码，主芯片已休眠"
            info.offloadActive -> "生效中：低功耗芯片解码，主芯片可休眠"
            else -> "已开启，当前音频不支持，已自动回落"
        },
        labelWidth,
    )
    PlaybackInfoRow("倍速", "${info.speed}x", labelWidth)
}

/** 技术行（音频 / 播放两组）：只在管线参数已就绪时出现，暂停时同样有效。窄窗单列依次排。 */
@Composable
private fun PlaybackInfoTechnicalRows(info: cn.debubu.tingbili.core.media.PipelineInfo) {
    PlaybackInfoAudioRows(info)
    PlaybackInfoPlayRows(info)
}

/** 开关与偏好行：无在播曲目 / 参数未就绪时展示，参数就绪后由技术行接替。 */
@Composable
private fun PlaybackInfoPreferenceRows(info: cn.debubu.tingbili.core.media.PipelineInfo) {
    PlaybackInfoRow(
        "DSP 卸载",
        if (!info.offloadEnabled) "已关闭（可在设置里打开，灭屏听歌更省电）"
        else "已开启，播放时条件满足会自动接管",
    )
    PlaybackInfoRow("倍速", "${info.speed}x")
}

@Composable
private fun PlaybackInfoRow(
    label: String,
    value: String,
    labelWidth: androidx.compose.ui.unit.Dp = 96.dp,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.width(labelWidth))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun AudioQualitySheet(
    options: PlayerViewModel.AudioOptionsUi,
    onRetry: () -> Unit,
    onSelect: (Int) -> Unit,
    showLoginHint: Boolean,
    onLoginClick: () -> Unit,
) {
    TingBiliSheetContent(
        title = "切换音质",
        subtitle = "只列出本视频实际提供的档位（从高到低）；换档不断播。",
    ) {
        when (options) {
            is PlayerViewModel.AudioOptionsUi.Hidden,
            is PlayerViewModel.AudioOptionsUi.Loading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
            is PlayerViewModel.AudioOptionsUi.Error -> {
                Text(
                    text = options.msg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Button(onClick = onRetry) { Text("重试") }
            }
            is PlayerViewModel.AudioOptionsUi.Ready -> {
                Column(
                    modifier = Modifier.selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    options.options.forEach { item ->
                        SettingRadioRow(
                            title = item.title,
                            subtitle = item.subTitle.takeIf { it.isNotBlank() },
                            selected = item.selected,
                            onClick = { onSelect(item.code) },
                        )
                    }
                    if (showLoginHint) {
                        Surface(
                            onClick = onLoginClick,
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("登录解锁更高音质", style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        "192K / 杜比 / Hi-Res 需登录（部分需大会员）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("去登录 ›", color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun SkipIcon(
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
 * 播放/暂停按钮：固定 68dp 圆形容器，三态（播放/暂停/加载）只换内容不换尺寸，
 * 上方字幕组件高度不会因加载或状态切换而跳动。
 */
@Composable
private fun PlayPauseButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
    // 矮窗横屏播控台紧凑钮：48dp（常态 68dp 在矮窗下把底栏顶高近一倍）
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
            .size(if (compact) 48.dp else 68.dp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .shadow(12.dp, CircleShape)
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
                    .background(Color.Black.copy(alpha = 0.35f)),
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
private fun PlayerTopBar(
    title: String,
    onMoreClick: () -> Unit,
    onBack: () -> Unit,
    // 矮窗横屏双窗格时限 1 行：给底部控件腾高度（见 compactTwoPane）
    titleMaxLines: Int = 2,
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
            maxLines = titleMaxLines,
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
                contentDescription = "播放设置",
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
private fun PlayerChapterHeader(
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
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onChapterClick),
            )
            // UP 名可点：进 UP 主主页（Track 不带 mid，由 VM 走 view 接口解析）
            author?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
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
private fun FavoriteHeartButton(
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
private fun ProgressBarSection(vm: PlayerViewModel, enabled: Boolean, compact: Boolean = false) {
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
private fun PlayerAuxBarSection(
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
    )
}

/** 定时弹层：只在打开时组合，倒计时每秒刷新也只影响弹层。 */
@Composable
private fun SleepTimerSheetSection(vm: PlayerViewModel, onDismiss: () -> Unit) {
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
    // 矮窗横屏紧凑：触摸盒 32->24dp、时间行小字（总高约 50->38dp）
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
        // 自绘进度线：线画在底部 5dp（时间数字紧贴进度线，时间在下，整体为一个模块），
        // 可点/可拖区域取 32dp：细长条进度线 48dp 留白过多、视觉头重脚轻，
        // 故相对 REVIEW_REPORT H-02 的 48dp 下限做例外（语义与手势范围不变，仅压缩透明区）。
        // 省出的高度由上方歌词区的 weight 吸收，多显示约半行歌词。
        val canSeek = enabled && safeDuration > 0L
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 24.dp else 32.dp)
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
                // 细线风：与 mini 播放器顶部的 2.dp 进度线统一，无常驻圆点
                // 常态时间在下方，线取底部 5dp；紧凑时时间与线同行，线居中
                val centerY = if (compact) size.height / 2f else size.height - 5.dp.toPx()
                val baseHeight = 3.dp.toPx()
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
                // 紧凑：时间与进度线同行两端（衬底色盖住线段），整模块只占触摸盒一个高度
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 每端文字自带surface底盖住身后线段，中段线条照常可见
                    Text(
                        text = formatMs(shownPositionMs) + " / " + formatMs(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "-${formatMs(remainingMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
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

private fun formatMs(ms: Long): String {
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
private fun sleepLabel(remainSec: Int?, endOfChapter: Boolean): String = when {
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
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showDivider) {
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
                tint = if (sleepActive) activeColor else idleColor,
                contentDescription = "睡眠定时",
                onClick = onTimerClick,
                compact = compact,
            )
            AuxItem(
                icon = if (playbackMode == cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL) {
                    Icons.AutoMirrored.Filled.List
                } else {
                    playbackModeIcon(playbackMode)
                },
                label = playbackModeShortLabel(playbackMode),
                tint = if (playbackMode == cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL) idleColor else activeColor,
                contentDescription = "章节目录",
                onClick = onChapterClick,
                compact = compact,
            )
            AuxItem(
                icon = Icons.Filled.Speed,
                label = speedLabel,
                tint = if (speedLabel != "倍速") activeColor else idleColor,
                contentDescription = "倍速",
                onClick = onSpeedClick,
                compact = compact,
            )
            AuxItem(
                icon = Icons.Filled.HighQuality,
                label = qualityLabel,
                tint = idleColor,
                contentDescription = "音质",
                onClick = onQualityClick,
                compact = compact,
            )
            AuxItem(
                icon = Icons.Filled.Info,
                label = "信息",
                tint = idleColor,
                contentDescription = "播放信息",
                onClick = onInfoClick,
                compact = compact,
            )
        }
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
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 16.dp, vertical = 6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(if (compact) 18.dp else 22.dp))
        Spacer(Modifier.height(2.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

/** 封面态实时字幕卡：撑满剩余高度，上2下6窗口 + 当前行自动跟随；空态居中。点击行为按字幕状态分流 */
@Composable
private fun MiniLyricCard(
    lyrics: List<cn.debubu.tingbili.data.bilibili.model.LyricLine>,
    currentIndex: Int,
    status: SubtitleLoadState,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    trackCount: Int = 0,
    onSwitchTrack: () -> Unit = {},
    fontScale: Float = 1f,
    navigationGeneration: Int = 0,
    config: SubtitleFocusConfig = SubtitleFocusConfig(SubtitleVariant.MINI),
    positionFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    isPlaying: Boolean = false,
    speed: Float = 1f,
    /** 行间距 dp（设置页统一下发；小卡网格锚点按它推导，见内层注释） */
    lineSpacingDp: Int = 2,
    /** 扫光偏移 ms（正数提前，小卡与全屏共用） */
    sweepOffsetMs: Long = 0L,
) {
    val progress by positionFlow.collectAsStateWithLifecycle()
    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // header 顶部 16dp 边距保留；底部不再留白，歌词区吃满卡片下半部分
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val canSwitch = status == SubtitleLoadState.Ready && trackCount > 1
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                // 标题写真实轨道名（AI 轨由 label 自带标注）；多轨时可点这里切换，不再占用底部辅助栏
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (canSwitch) {
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onSwitchTrack)
                            .padding(horizontal = 2.dp)
                    } else {
                        Modifier
                    },
                ) {
                    Text(
                        text = label ?: "字幕",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (canSwitch) {
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "切换字幕",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // 只有真有字幕才给全屏入口：没字幕点进去也是空的，直接在外层提示
                Text(
                    text = when (status) {
                        SubtitleLoadState.Ready -> "全屏字幕 ›"
                        SubtitleLoadState.NoAuth -> "去登录 ›"
                        SubtitleLoadState.Error -> "重试"
                        SubtitleLoadState.Loading -> "加载中…"
                        SubtitleLoadState.Empty -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (status) {
                SubtitleLoadState.Loading -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "字幕加载中…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    }
                }
                SubtitleLoadState.NoAuth -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "登录后查看字幕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    }
                }
                SubtitleLoadState.Error -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "字幕加载失败，点击重试",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    }
                }
                SubtitleLoadState.Empty -> {
                    // 真没字幕才到这里：登录有效 + 接口回空轨/空正文。
                    // 只有 AI 字幕的视频在登录掉线后不会走这里（走 NoAuth），
                    // 所以看到暂无字幕先看登录态，不要直接判视频问题。
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "暂无字幕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    }
                }
                // Ready + currentIndex==-1（进度在首行之前）走列表头、无高亮，与全屏一致：
                // SubtitleStage 对 -1 已处理（不滚动、全行封顶 0.5，无行锁满亮）。
                // “暂无字幕”只留给列表真空（Ready 不应发生，防竞态兜底）。
                SubtitleLoadState.Ready -> if (lyrics.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "暂无字幕",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    // 小卡锚点取整两节行距：单行时停稳视口上沿正好落在行分界上，顶部不出现半截行。
                    // 一节 = 正文行高 + 上下各 1dp 行内边距 + 行间距。正文行高与 SubtitleStage 内同源
                    // （字号 × TIGHT_LINE_HEIGHT）。小卡现允许换行（最多两行），长句行顶部偶见半截行是已知代价；
                    // 边缘渐隐走与全屏共用的 edgeFade 开关。
                    val bodyLineHeight = with(LocalDensity.current) {
                        (MaterialTheme.typography.bodyMedium.fontSize * TIGHT_LINE_HEIGHT * fontScale).toDp()
                    }
                    val spacing = lineSpacingDp.dp
                    SubtitleStage(
                        items = lyrics,
                        currentIndex = currentIndex,
                        navigationGeneration = navigationGeneration,
                        config = config,
                        fontScale = fontScale,
                        positionMs = progress.positionMs,
                        isPlaying = isPlaying,
                        speed = speed,
                        anchorPx = bodyLineHeight * 2 + (2.dp + spacing) * 2,
                        lineSpacing = spacing,
                        // 与全屏一致：手动拖动时暂停跟随 4 秒，松手不立即跳回当前行。
                        allowDragSuspend = true,
                        sweepOffsetMs = sweepOffsetMs,
                        key = { idx, line -> line.timeMs * 100 + idx },
                        text = { it.text },
                        startMs = { it.timeMs },
                        endMs = { it.endMs },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * 全屏歌词的标题行（当前 P 名）：在真实歌词前凭空多一行普通歌词，不另起样式、不改 SubtitleStage。
 * - 下标 0 是标题行，真实歌词整体后移一位，显示序号 = 真实序号 + 1；
 * - 显示序号换回真实序号用 [realLyricIndex]，两处必须同步改（列表组装、点击映射、key）；
 * - 标题行 timeMs=0、结束于第一句开始：进度在首句前（VM 给 -1）时标题自动成为
 *   当前行、高亮到第一句出来；无歌词时 endMs=0、标题常亮；首句 timeMs<=0 时标题
 *   永不点亮（退化为普通暗行，可接受）。
 * - 标题行与歌词共用普通歌词样式，用书名号《》把标题和歌词区分开；已带书名号时不重复套。
 */
internal fun prependTitleRow(title: String, lyrics: List<LyricLine>): List<LyricLine> {
    val firstStart = lyrics.firstOrNull()?.timeMs
    val displayTitle = when {
        title.isBlank() -> title
        title.startsWith("《") && title.endsWith("》") -> title
        else -> "《$title》"
    }
    return listOf(LyricLine(timeMs = 0L, text = displayTitle, endMs = firstStart ?: 0L)) + lyrics
}

/**
 * 显示序号 → 真实歌词序号：0 是标题行（返回 null，调用方按空白处理），其余 -1。
 * 与 [prependTitleRow] 的 +1 偏移配对，改一边必须改另一边。
 */
internal fun realLyricIndex(displayIndex: Int): Int? =
    if (displayIndex <= 0) null else displayIndex - 1

/**
 * 全屏字幕：当前行主题色大字 + 上下文小字灰，当前行锚在视口 1/3 高度跟随，末尾带 AI 标注。
 *
 * 交互：点文字 = 跳到该行；点行以外的空白（上下留白、行间隙）= 收起全屏。
 * 列表第一行是当前 P 名（普通歌词样式，随列表滚动），点中按空白处理。
 * 点击区域只到文字边界，行两侧空白不再算“点中”，从根上减少误触跳转。
 *
 * 滚动、锚定、拖动接管与焦点渐变与小卡共用 [SubtitleStage]，差异只在锚点/配置与点击行为。
 */
@Composable
private fun FullscreenLyricsList(
    state: PlayerViewModel.LyricUiState,
    title: String,
    onSeekLyric: (cn.debubu.tingbili.data.bilibili.model.LyricLine) -> Unit,
    onExit: () -> Unit,
    isLoading: Boolean,
    positionFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    isPlaying: Boolean,
    speed: Float,
) {
    val progress by positionFlow.collectAsStateWithLifecycle()
    // P 名就是歌词列表的第一行（普通歌词样式，随列表滚动）：组装逻辑见 prependTitleRow。
    // 显示序号 = 真实序号 + 1；改映射必须同步改 onRowClick 里的 realLyricIndex。
    val displayLyrics = remember(title, state.lyrics) { prependTitleRow(title, state.lyrics) }
    val displayCurrentIndex = state.currentLyricIndex + 1
    val config = SubtitleFocusConfig(
        variant = SubtitleVariant.FULLSCREEN,
        anchorRatioPercent = state.anchorRatio,
        radiusPercent = state.focusRadius,
        scaleMinPercent = state.scaleMin,
        scaleMaxPercent = state.scaleMax,
        sweep = state.karaokeSweep,
        sweepStyle = state.sweepStyle,
        edgeFade = state.edgeFade,
        miniGradient = state.miniGradient,
        staticMode = state.staticLyrics,
        showAnchorLine = state.showAnchorLine,
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 空白处单击收起全屏：用 clickable 而不是 detectTapGestures——
            // 后者会在父层提前消费 down，抢掉子项（歌词行）的点击。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "收起全屏字幕",
            ) { onExit() },
    ) {
        SubtitleStage(
            items = displayLyrics,
            currentIndex = displayCurrentIndex,
            navigationGeneration = state.navigationGeneration,
            config = config,
            fontScale = state.subtitleScale,
            positionMs = progress.positionMs,
            isPlaying = isPlaying,
            speed = speed,
            // 标题行 key 恒定，歌词行 key 按真实序号：标题文本变化（切 P/开关序号显示）
            // 时歌词 key 不变，LazyColumn 认得原来各行，不整列重测、不跳滚；
            // timeMs 会重（AI 字幕同秒多行），后缀 idx 保证同一秒内多行也不撞 key
            key = { idx, line -> if (idx == 0) "fullscreen-title" else "${idx - 1}-${line.timeMs}" },
            text = { it.text },
            startMs = { it.timeMs },
            endMs = { it.endMs },
            anchorPx = Dp.Unspecified,
            lineSpacing = state.lineSpacingDp.dp,
            sweepOffsetMs = state.sweepOffsetMs.toLong(),
            allowDragSuspend = true,
            // 只有文字可点：包装层用 exact 尺寸且行两侧空白留给“点空白退出”
            onRowClick = { idx ->
                // 下标 0 是标题行：点中按空白处理（外层收起全屏），不跳转
                val realIdx = realLyricIndex(idx)
                if (realIdx == null) {
                    onExit()
                } else {
                    state.lyrics.getOrNull(realIdx)?.let { line ->
                        if (!isLoading) onSeekLyric(line)
                    }
                }
            },
            footer = if (state.lyrics.isNotEmpty() && state.subtitleLabel != null) {
                {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (state.subtitleIsAi) {
                                "字幕由 AI 生成，可能有误 · ${state.subtitleLabel}"
                            } else {
                                "字幕 · ${state.subtitleLabel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                null
            },
        )
        // 顶部药丸已去掉（会压住第一屏字幕）：退出靠点空白处，读屏走外层容器的“收起全屏字幕”操作
    }
}

/** 歌词行跳转的撤销快照：fromMs=跳转前位置，token 用于丢弃过期的自动消失 */
private data class JumpUndo(val fromMs: Long, val toLabel: String, val token: Long)

/** 字幕行间距由设置页统一下发（小卡与全屏共用，默认 2dp），此处不再各自硬编码。 */

/** 撤销提示停留时长：够用户反应过来点“撤销”，又不至于长期遮挡 */
private const val UNDO_HINT_MS = 4_000L

/** 跳转提示：给误触一个“撤销”出口，超时自动消失 */
@Composable
private fun UndoJumpHint(
    label: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onUndo,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(text = "已跳到 $label", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "撤销",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.inversePrimary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SleepTimerSheet(
    remainSec: Int?,
    totalMin: Int?,
    finishChapter: Boolean,
    finishDefault: Boolean,
    lastMin: Int,
    endOfChapter: Boolean,
    onSelectMinutes: (Int, Boolean) -> Unit,
    onToggleFinish: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    val running = remainSec != null || endOfChapter
    // 自定义初值：运行中沿用本次设定，否则上次所选、无记忆则 60；钳制到 30~600，不再贴 30 分钟格（45 也能原样回来）
    // 带 key：冷启动时 flow 初值尚未落盘重组后要用最新值重算（无 key 会钉死初值 60/false）
    val initialMin = (totalMin ?: lastMin).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN)
    var customText by remember(totalMin, lastMin) { mutableStateOf(initialMin.toString()) }
    var customOpen by remember(totalMin, lastMin) { mutableStateOf(initialMin !in SLEEP_PRESETS) }
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var finish by remember(remainSec != null, endOfChapter, finishDefault) {
        mutableStateOf(if (remainSec != null) finishChapter else finishDefault)
    }
    val customError = sleepCustomError(customText)
    val validMin = customText.toIntOrNull()?.takeIf { customError == null }
    // 页内浮层正文：外壳由 SheetOverlayHost 提供
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            // 宽窗分两栏（同一批组件按宽换高）：左=数字读数+预设，右=自定义+开关+确认；窄窗单列到底
            val wide = maxWidth >= 560.dp
            @Composable
            fun heroBlock() {
                val endClock = validMin?.let { sleepEndClockLabel(it) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = validMin?.toString() ?: "—",
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = if (wide) 56.sp else 76.sp,
                            ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "分钟",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                    }
                    Text(
                        text = endClock?.let { "约 $it 后自动停止" } ?: (customError ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (customError != null && validMin == null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            @Composable
            fun presetsBlock() {
                // 预设 3x2：5 档 + 自定义（240 不再孤儿一行）
                val customActive = validMin !in SLEEP_PRESETS
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(listOf(30, 60, 90), listOf(120, 240, null)).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { preset ->
                                if (preset == null) {
                                    FilterChip(
                                        selected = customActive,
                                        onClick = {
                                            customOpen = true
                                            scope.launch { focusRequester.requestFocus() }
                                        },
                                        label = {
                                            Text(
                                                "自定义",
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                } else {
                                    FilterChip(
                                        selected = validMin == preset,
                                        onClick = {
                                            customText = preset.toString()
                                            customOpen = false
                                        },
                                        label = {
                                            Text(
                                                "$preset 分钟",
                                                modifier = Modifier.fillMaxWidth(),
                                                textAlign = TextAlign.Center,
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            @Composable
            fun customBlock() {
                if (customOpen) {
                    // 自定义行：仅自定义模式展开；圆形图标步进替代原来的 -10/+10 文字按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { customText = it.filter(Char::isDigit).take(4) },
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester),
                            singleLine = true,
                            isError = customError != null,
                            supportingText = {
                                Text(customError ?: "30~600 的任意整数")
                            },
                            suffix = { Text("分钟") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = {
                                validMin?.let { onSelectMinutes(it, finish); onDismiss() }
                            }),
                        )
                        FilledTonalIconButton(onClick = {
                            val base = customText.toIntOrNull() ?: SLEEP_MIN_MIN
                            customText = (base - 10).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN).toString()
                        }) { Icon(Icons.Filled.Remove, contentDescription = "减 10 分钟") }
                        FilledTonalIconButton(onClick = {
                            val base = customText.toIntOrNull() ?: SLEEP_MIN_MIN
                            customText = (base + 10).coerceIn(SLEEP_MIN_MIN, SLEEP_MAX_MIN).toString()
                        }) { Icon(Icons.Filled.Add, contentDescription = "加 10 分钟") }
                    }
                }
            }
            @Composable
            fun finishBlock() {
                // 到点后播完本章再停：倒计时结束转入播完即停，不立即暂停
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            finish = !finish
                            if (remainSec != null) onToggleFinish(finish)
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = "到点后播完本章再停", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = "定时结束时播完当前章节再暂停",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = finish, onCheckedChange = {
                        finish = it
                        if (remainSec != null) onToggleFinish(it)
                    })
                }
            }
            @Composable
            fun confirmBlock() {
                Button(
                    onClick = { validMin?.let { onSelectMinutes(it, finish); onDismiss() } },
                    enabled = validMin != null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (running) "更新定时（${validMin ?: "—"} 分钟）" else "开始定时（${validMin ?: "—"} 分钟）")
                }
            }
            // 高上限+滚动只是键盘弹起（面板可用高骤减）时的兜底：正常高度下内容装得下不触发滚动；
            // 键盘 inset 由浮层根部统一消费，这里不再加 imePadding
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (wide) 24.dp else 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(text = "睡眠定时", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (running) {
                    // 运行中提示只用字体颜色强调，不铺底色：图标 + 主色正文 + 文本按钮
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (endOfChapter) "播完本章后自动停止"
                            else "将在 ${sleepLabel(remainSec, false)} 后自动停止",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onCancel(); onDismiss() }) { Text("取消定时") }
                    }
                }
                if (!endOfChapter) {
                    if (wide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                heroBlock()
                                presetsBlock()
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                customBlock()
                                finishBlock()
                                confirmBlock()
                            }
                        }
                    } else {
                        heroBlock()
                        presetsBlock()
                        customBlock()
                        finishBlock()
                        confirmBlock()
                    }
                }
            }
        }
}

/** 睡眠定时：30~600 分钟，预设 30/60/90/120/240 + 自定义任意整数 */
internal const val SLEEP_MIN_MIN = 30
internal const val SLEEP_MAX_MIN = 600
internal val SLEEP_PRESETS = listOf(30, 60, 90, 120, 240)

/** 自定义输入校验：null=合法，否则为错误文案（超限时禁用确认，不做静默钳制） */
internal fun sleepCustomError(text: String): String? {
    if (text.isBlank()) return "请输入分钟数"
    val v = text.toIntOrNull() ?: return "请输入数字"
    if (v !in SLEEP_MIN_MIN..SLEEP_MAX_MIN) return "请输入 ${SLEEP_MIN_MIN}~${SLEEP_MAX_MIN} 分钟"
    return null
}

/** 预计停止时刻 HH:mm（Hero 副标题用，now 可注入便于单测） */
internal fun sleepEndClockLabel(min: Int, now: LocalTime = LocalTime.now()): String {
    val t = now.plusMinutes(min.toLong())
    return "%02d:%02d".format(t.hour, t.minute)
}

/** 模式分段按钮文案；与 [cn.debubu.tingbili.core.media.PlaybackMode] 一一对应，错位会让显示和实际行为相反。 */
internal fun playbackModeLabel(mode: cn.debubu.tingbili.core.media.PlaybackMode): String = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> "顺序播放"
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> "随机播放"
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> "单曲循环"
}

/** 播放页辅助栏短标签：顺序态仍显示章节入口，非顺序态直接显示当前模式。 */
internal fun playbackModeShortLabel(mode: cn.debubu.tingbili.core.media.PlaybackMode): String = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> "章节"
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> "随机"
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> "单曲"
}

/** 模式图标：与章节按钮共用，非顺序模式在辅助栏用突出色强调。 */
internal fun playbackModeIcon(mode: cn.debubu.tingbili.core.media.PlaybackMode): androidx.compose.ui.graphics.vector.ImageVector = when (mode) {
    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL -> Icons.AutoMirrored.Filled.List
    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE -> Icons.Rounded.Shuffle
    cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE -> Icons.Filled.RepeatOne
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterSheetContent(
    queue: List<cn.debubu.tingbili.core.data.model.Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    sourceTitle: String?,
    playOrder: cn.debubu.tingbili.core.media.PlayOrder,
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    onPlayOrderChange: (cn.debubu.tingbili.core.media.PlayOrder) -> Unit,
    onPlaybackModeChange: (cn.debubu.tingbili.core.media.PlaybackMode) -> Unit,
    onSelect: (Int) -> Unit,
) {
    // 页内浮层正文：外壳由 SheetOverlayHost 提供
    // 列表高上限 = 弹窗可用高减头部约110dp，再封顶420dp不变：竖屏与改前一致，横屏矮窗自动收矮不裁底
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sheetListMaxHeight = (maxHeight - 110.dp).coerceIn(140.dp, 420.dp)
        ChapterQueueContent(
            queue = queue,
            currentIndex = currentIndex,
            isPlaying = isPlaying,
            sourceTitle = sourceTitle,
            playOrder = playOrder,
            playbackMode = playbackMode,
            onPlayOrderChange = onPlayOrderChange,
            onPlaybackModeChange = onPlaybackModeChange,
            onSelect = onSelect,
            fillHeight = false,
            listMaxHeight = sheetListMaxHeight,
        )
    }
}

/** 章节队列内容：底部弹层与宽屏支撑窗格共用同一份（头部 + 正序/模式控制 + 列表 + 定位按钮）。 */
@Composable
private fun ChapterQueueContent(
    queue: List<cn.debubu.tingbili.core.data.model.Track>,
    currentIndex: Int,
    isPlaying: Boolean,
    sourceTitle: String?,
    playOrder: cn.debubu.tingbili.core.media.PlayOrder,
    playbackMode: cn.debubu.tingbili.core.media.PlaybackMode,
    onPlayOrderChange: (cn.debubu.tingbili.core.media.PlayOrder) -> Unit,
    onPlaybackModeChange: (cn.debubu.tingbili.core.media.PlaybackMode) -> Unit,
    onSelect: (Int) -> Unit,
    fillHeight: Boolean,
    modifier: Modifier = Modifier,
    listMaxHeight: androidx.compose.ui.unit.Dp = 420.dp,
) {
    val listState = rememberLazyListState()
    // 当前项完整可见时不显示「定位当前」；滚出可视区后才出现
    val currentItemVisible by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    val scope = rememberCoroutineScope()
    // 打开时、切顺序、跳到新集都定位到当前项（上方留两条上下文）
    LaunchedEffect(currentIndex, playOrder) {
        if (currentIndex in queue.indices) {
            listState.scrollToItem((currentIndex - 2).coerceAtLeast(0))
        }
    }
    Box(modifier = modifier) {
        Column {
            // 头部：标题 + 数量胶囊 + 来源胶囊 + 一行紧凑控制栏
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "播放列表",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = queue.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    sourceTitle?.takeIf { it.isNotBlank() }?.let { src ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "来自「" + src + "」",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // 左：正序 / 倒序紧凑胶囊
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                    ) {
                        OrderChip(
                            label = "正序",
                            icon = Icons.Filled.ArrowUpward,
                            selected = playOrder == cn.debubu.tingbili.core.media.PlayOrder.FORWARD,
                            onClick = {
                                onPlayOrderChange(cn.debubu.tingbili.core.media.PlayOrder.FORWARD)
                                TingBiliMessageBus.show("列表已按正序排列")
                            },
                        )
                        Spacer(Modifier.width(4.dp))
                        OrderChip(
                            label = "倒序",
                            icon = Icons.Filled.ArrowDownward,
                            selected = playOrder == cn.debubu.tingbili.core.media.PlayOrder.REVERSE,
                            onClick = {
                                onPlayOrderChange(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)
                                TingBiliMessageBus.show("列表已按倒序排列")
                            },
                        )
                    }
                    // 右：播放模式一键循环（顺序 → 随机 → 单曲循环）
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                                RoundedCornerShape(12.dp),
                            )
                            .clickable {
                                val next = when (playbackMode) {
                                    cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL ->
                                        cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE
                                    cn.debubu.tingbili.core.media.PlaybackMode.SHUFFLE ->
                                        cn.debubu.tingbili.core.media.PlaybackMode.REPEAT_ONE
                                    else -> cn.debubu.tingbili.core.media.PlaybackMode.SEQUENTIAL
                                }
                                onPlaybackModeChange(next)
                                TingBiliMessageBus.show("已切换为：" + playbackModeLabel(next))
                            }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = playbackModeIcon(playbackMode),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = playbackModeLabel(playbackMode),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "点击切换",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.lazy.LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().then(if (fillHeight) Modifier.weight(1f) else Modifier.heightIn(max = listMaxHeight)),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(items = queue, key = { _, track -> track.bvid + ":" + track.cid }) { idx, track ->
                    ChapterRow(
                        index = idx,
                        track = track,
                        selected = idx == currentIndex,
                        isPlaying = isPlaying,
                        onClick = { onSelect(idx) },
                    )
                }
            }
        }
        // 悬浮定位按钮：当前项滚出屏幕时才显示，一键回到正在播放
        if (!currentItemVisible) {
            TingBiliLocateCurrentButton(
                onClick = {
                    scope.launch {
                        if (currentIndex in queue.indices) {
                            listState.animateScrollToItem(currentIndex)
                        }
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 20.dp),
            )
        }
    }
}

/** 正序/倒序小胶囊：选中态用 B 站粉强调。 */
@Composable
private fun OrderChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 播放列表行：骨架已下沉到统一行组件 [TingBiliTrackRow]，这里只组装章节队列的数据。
 */
@Composable
private fun ChapterRow(
    index: Int,
    track: cn.debubu.tingbili.core.data.model.Track,
    selected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    TingBiliTrackRow(
        slotText = (index + 1).toString(),
        title = track.title.ifBlank { track.bvid },
        selected = selected,
        isPlaying = isPlaying,
        metaLabel = trackMetaLabel(track.title, track.videoTitle, track.pageIndex),
        durationMs = track.durationMs,
        onClick = onClick,
    )
}

@Composable
private fun SubtitleSheet(
    tracks: List<cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    TingBiliSheetContent(
        title = "切换字幕",
        subtitle = "点击字幕轨后立即切换。",
    ) {
        Column(modifier = Modifier.selectableGroup()) {
            tracks.forEachIndexed { index, track ->
                SettingRadioRow(
                    title = track.displayLabel,
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

