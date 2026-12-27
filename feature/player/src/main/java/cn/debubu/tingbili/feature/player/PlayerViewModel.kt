package cn.debubu.tingbili.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cn.debubu.tingbili.core.data.model.SweepStyle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.network.AlwaysOnlineNetworkMonitor
import cn.debubu.tingbili.core.data.network.NetworkMonitor
import cn.debubu.tingbili.core.data.network.isConnectivityErrorText
import cn.debubu.tingbili.core.data.db.DEFAULT_FOLDER_ID
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.media.PlaybackMode
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.media.PositionRollback
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.SubtitleCache
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import cn.debubu.tingbili.data.bilibili.dto.DashAudio
import cn.debubu.tingbili.data.bilibili.dto.pickAudio
import cn.debubu.tingbili.data.bilibili.dto.toTracks
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.model.LyricLine
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import javax.inject.Named
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 播放失败弹窗门控（纯函数，便于单测）：
 * - 在线还失败 → 弹，让用户决策；
 * - 自动重试已用完 → 弹，别让用户干等；
 * - 断网类错误 → 即使仍离线也弹：顶部横幅只说"网络断开"，不讲这一集起播失败，
 *   而旧的字幕区内联报错已移除（74ad19b），静默等于零反馈。
 * 其它离线错误（风控/解析失败等）维持不弹，避免把深夜自动切歌的偶发失败做成阻塞框。
 */
internal fun shouldShowPlaybackErrorDialog(
    errorMessage: String?,
    isLoading: Boolean,
    online: Boolean,
    autoRetryExhausted: Boolean,
): Boolean = errorMessage != null &&
    !isLoading &&
    (online || autoRetryExhausted || isConnectivityErrorText(errorMessage))

/**
 * 位置回拨诊断提示只在 debuggable 包（debug）生效：
 * 正式包 / perfDebug 按 FLAG_DEBUGGABLE=false 注入（见 PlayerModule），不订阅诊断流、
 * 不弹开发 Snackbar，也不覆盖正式播放提示（正式播放错误仍走 errorMessage 弹窗/横幅）。
 */
internal fun shouldShowRollbackDiagnostic(debuggable: Boolean): Boolean = debuggable

/** 位置回拨诊断文案（仅 [shouldShowRollbackDiagnostic] 为 true 时显示）。 */
internal fun rollbackDiagnosticMessage(rollback: PositionRollback): String =
    "音频时钟回拨 ${rollback.gapMs}ms（第${rollback.count}次）"

/**
 * 播放信息页展示阶段。判定依据是「有没有读到管线参数」，不是「是否正在播放」：
 * 旧口径用 isPlaying || isLoading，一暂停整组技术行就消失，看不到当前音频的解码/格式/码率。
 * 参数在起播时由系统回调填入，暂停、播完都仍然有效，只有换曲未起播时才真的没有。
 */
internal enum class PlaybackInfoStage {
    /** 没有在播曲目：技术行隐藏，只留开关与偏好 */
    NoTrack,

    /** 有曲目但参数尚未回调（刚点播放/切集瞬间）：给引导，不编造参数 */
    Preparing,

    /** 参数已就绪：播放、暂停、播完都完整展示 */
    Ready,
}

internal fun playbackInfoStage(hasTrack: Boolean, hasParameters: Boolean): PlaybackInfoStage = when {
    !hasTrack -> PlaybackInfoStage.NoTrack
    hasParameters -> PlaybackInfoStage.Ready
    else -> PlaybackInfoStage.Preparing
}

/** 播放信息页「当前状态」行：暂停、播完都仍属于当前这一曲，不能当成没有信息。 */
internal fun playbackInfoStatusText(hasTrack: Boolean, isLoading: Boolean, isPlaying: Boolean): String = when {
    !hasTrack -> "暂无在播"
    isLoading -> "正在加载"
    isPlaying -> "播放中"
    else -> "已暂停"
}

/**
 * 播放页右侧辅助面板内容（Supporting pane 2.0 / H media console 2.0，R0）：
 * 歌词 / 章节 / 信息 / 定时 / 倍速 / 音质共用同一套内容与状态，收起/展开与当前内容挂 ViewModel 跨旋转保持。
 * 切换入口为辅助栏按钮（章节等已激活时再按一次回到歌词，2026-12-27 用户定），顶部不再设 Tab 行（故无展示用 label）。
 */
enum class PlayerSidePaneTab {
    LYRICS,
    CHAPTERS,
    INFO,
    TIMER,
    SPEED,
    QUALITY,
}

data class PlayerUiState(
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val sourceTitle: String? = null,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val stepSec: Int = 15,
    val speed: Float = 1f,
    val repeatMode: Int = 0,
    val track: cn.debubu.tingbili.core.data.model.Track? = null,
    val queue: List<cn.debubu.tingbili.core.data.model.Track> = emptyList(),
    val currentIndex: Int = -1,
    val lyrics: List<LyricLine> = emptyList(),
    val currentLyricIndex: Int = -1,
    /** 当前字幕轨标注（AI 轨会写明），无字幕时为 null */
    val subtitleLabel: String? = null,
    val subtitleIsAi: Boolean = false,
    /** 可用字幕轨（已排序），单轨/无轨时切换入口隐藏 */
    val subtitleTracks: List<cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack> = emptyList(),
    val subtitleIndex: Int = 0,
    /** 字幕栏状态：加载中 / 就绪 / 无字幕 / 未登录 / 失败可重试 */
    val subtitleLoadState: SubtitleLoadState = SubtitleLoadState.Loading,
    /** 字幕字号缩放（0.85/1.0/1.15/1.3，全屏+迷你一起跟） */
    val subtitleScale: Float = 1f,

    /** 睡眠定时剩余秒数，null=关闭 */
    val sleepRemainSec: Int? = null,
    /** 倒计时总秒数（设定值，弹窗高亮用） */
    val sleepTotalSec: Int? = null,
    /** 倒计时进行中的“到点后播完本章再停”开关 */
    val sleepFinishChapter: Boolean = false,
    val sleepEndOfChapter: Boolean = false
)

/** 字幕栏五态：Loading 首帧即出（不挡标题），NoAuth 提示登录，Error 给重试 */
enum class SubtitleLoadState {
    Loading, Ready, Empty, NoAuth, Error
}

/**
 * 拿不到实测音频档时的标签文案。
 * 不用「192K」之类冒充：档位未知只有说未知才是诚实的（见 audioQualityLabel 注释）。
 */
const val UNKNOWN_QUALITY_LABEL = "音质"

/** 每集字幕选轨记忆上限（S1-3 M，与 SubtitleCache 轨 LRU 同量级，最久未用逐出） */
private const val MAX_REMEMBERED_SUBTITLE_INDICES = 20

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val player: PlayerManager,
    private val subtitles: SubtitleCache,
    private val auth: AuthRepository,
    private val prefs: PreferencesRepository,
    private val repo: BiliRepository,
    private val favoritesRepository: FavoritesRepository,
    /** 字幕管线 IO 调度器（`PlayerModule` 提供 IO；单测传入 StandardTestDispatcher 保虚拟时间确定性） */
    @Named("subtitleIo") private val subtitleIo: CoroutineDispatcher = Dispatchers.IO,
    /** 是否 debuggable 包（FLAG_DEBUGGABLE，由 `PlayerModule` 注入）：仅 debug 显示位置回拨诊断 */
    @Named("debuggable") private val debuggable: Boolean = false,
    /** 网络恢复时字幕 Error 态自动重拉（只认断网失败的粘滞标记，不碰其他状态）。放最后：前面全有默认值的历史包袱，positional 调用方不受影响。 */
    private val networkMonitor: NetworkMonitor = AlwaysOnlineNetworkMonitor,
) : ViewModel() {

    // 播放页瞬时 UI 状态（全屏歌词 / 弹层开关）：放 ViewModel 随 backstack entry 存活。
    // 手机旋转跨 600dp 时壳层会在 NavigationBar / Rail 两个 NavHost 调用点间切换，
    // 仅靠 rememberSaveable 会丢状态；挂到同一 entry 的 VM 后两种方向都能保留，
    // 进程重建后回到默认关闭即可（弹层不是需要跨进程恢复的业务状态）。
    var lyricFullscreen by mutableStateOf(false)
    var showTimerSheet by mutableStateOf(false)
    var showChapterSheet by mutableStateOf(false)
    var showSubtitleSheet by mutableStateOf(false)
    var showMoreSheet by mutableStateOf(false)
    var showInfoSheet by mutableStateOf(false)
    var showQualitySheet by mutableStateOf(false)
    var showSpeedSheet by mutableStateOf(false)
    var showFavoriteSheet by mutableStateOf(false)

    // 宽屏/横屏右栏辅助面板状态（R0）：当前 Tab 与收起态随 ViewModel 跨旋转/跨断点保持。
    var sidePaneTab by mutableStateOf(PlayerSidePaneTab.LYRICS)
    var sidePaneCollapsed by mutableStateOf(false)

    /** 辅助栏五键入口：切到对应内容页；已激活时再按一次回歌词（由 PlayerScreen 的 actions 做 toggle）；面板收起时先展开。竖屏仍走各自居中浮层。 */
    fun openSidePaneTab(tab: PlayerSidePaneTab) {
        sidePaneTab = tab
        sidePaneCollapsed = false
    }

    /** 点击瞬间的播放位置：直接读 StateFlow.value，不建立组合订阅（避免把 1Hz 进度拖进整页重组） */
    fun currentPositionMs(): Long = player.state.value.positionMs

    private val trackFlow = player.state
        .map { it.currentTrack }
        .distinctUntilChanged()

    /** 每集上次选的字幕轨 key=`bvid:cid`（S1-3 M：切集单遍 + 记忆选轨，不再清零跑两遍） */
    private val selectedSubtitleIndices = MutableStateFlow<Map<String, Int>>(emptyMap())

    private fun subtitleKeyOf(track: cn.debubu.tingbili.core.data.model.Track) = "${track.bvid}:${track.cid}"

    private data class SubState(
        val tracks: List<cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack> = emptyList(),
        val index: Int = 0,
        val lines: List<LyricLine> = emptyList(),
        val label: String? = null,
        val isAi: Boolean = false,
        val status: SubtitleLoadState = SubtitleLoadState.Loading,
    )

    /** 未登录：B 站字幕拉不出来，直接提示登录，不发网络请求 */
    val isLoggedIn: StateFlow<Boolean> = auth.sessionFlow
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, auth.sessionFlow.value != null)

    /** 当前 P 所在的收藏夹 id；换集自动重订阅 */
    private val favoriteFolderIds: StateFlow<Set<Long>> = trackFlow
        .flatMapLatest { track ->
            if (track == null) {
                flowOf(emptySet())
            } else {
                favoritesRepository.observeFolderIdsContaining(track.bvid, track.cid)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    /** 爱心实心只表示当前 P 在「我的最爱」，不反映手动夹 */
    val isDefaultFavorite: StateFlow<Boolean> = favoriteFolderIds
        .map { DEFAULT_FOLDER_ID in it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    data class PlayerFavoriteFolder(
        val id: Long,
        val name: String,
        val isDefault: Boolean,
        val checked: Boolean,
    )

    /** 长按弹层：我的最爱 + 手动夹，带当前 P 是否已在 */
    val favoriteFolders: StateFlow<List<PlayerFavoriteFolder>> =
        combine(favoritesRepository.observeFolders(), favoriteFolderIds) { folders, ids ->
            folders.map { folder ->
                PlayerFavoriteFolder(
                    id = folder.id,
                    name = folder.name,
                    isDefault = folder.isDefault,
                    checked = folder.id in ids,
                )
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 字幕失败重试计数：+1 即按当前曲目重走一遍 */
    private val _subtitleRetryTick = MutableStateFlow(0)

    /** 歌词导航代数：变化时列表强制闪现归位，避免跳转飞越几十行 */
    private val _lyricNavigationGeneration = MutableStateFlow(0)

    /**
     * 字幕是否停在断网失败上：Error 发射点置位，Ready/Empty 清零，Loading 不动
     *（加载中被断网打断时，失败稍后才到，网络恢复事件不能提前消费掉）。
     * 写在 subtitleIo、读在 Main，volatile 保可见性（与 BiliMediaResolvers 同例）。
     */
    @Volatile
    private var subtitleFailed = false

    fun retrySubtitles() {
        _subtitleRetryTick.value += 1
        _lyricNavigationGeneration.value += 1
    }

    // 首帧即发 Loading 占位：combine 不等字幕网络，track/进度秒出，字幕到了再补。
    // 否则打开播放页必先闪一帧“未播放”（uiState 初始值 track=null），字幕越慢闪得越明显。
    private val subtitleFlow: Flow<SubState> =
        combine(trackFlow, selectedSubtitleIndices, _subtitleRetryTick, isLoggedIn) { track, indices, _, loggedIn ->
            // S1-3 M：按到播曲目取记忆 idx（没来过即 0），单次发射，无 (新轨, 旧idx) 中间态
            Triple(track, track?.let { indices[subtitleKeyOf(it)] } ?: 0, loggedIn)
        }
            .flatMapLatest { (track, idx, loggedIn) ->
                if (track == null) {
                    flowOf(SubState(status = SubtitleLoadState.Empty))
                } else if (!loggedIn) {
                    // 未登录直接 NoAuth（UI 显示「登录可享」），连接口都不打：
                    // B 站 AI 字幕必须登录才下发，UP 主手动字幕游客可读。
                    // 死 Cookie 时 AI 轨不下发——只有 AI 字幕的视频会落到暂无字幕，
                    // 看起来像没字幕实际是登录掉了，不要当成视频问题查。
                    flowOf(SubState(status = SubtitleLoadState.NoAuth))
                } else {
                    flow {
                        emit(SubState(status = SubtitleLoadState.Loading))
                        // SWR：磁盘快照先秒显（冷启动恢复播放零等待），新鲜快照直接免网络；
                        // 失败/过期才走网络，有旧快照时失败也不闪错误（静默保留旧字幕）。
                        val cached = subtitles.cached(track.bvid, track.cid)
                        val cachedTracks = cached?.tracks.orEmpty()
                        val cachedHit = cached != null && idx == cached.index && cached.lines.isNotEmpty()
                        if (cachedHit) {
                            emit(SubState(cachedTracks, cached.index, cached.lines, cached.label, cached.isAi, SubtitleLoadState.Ready))
                        } else if (cachedTracks.isNotEmpty()) {
                            // 轨列表秒出（切轨/旧快照），正文按需拉
                            emit(SubState(cachedTracks, idx.coerceIn(0, (cachedTracks.size - 1).coerceAtLeast(0)), status = SubtitleLoadState.Loading))
                        }
                        if (cachedHit && cached.isFresh()) return@flow
                        when (val tr = subtitles.tracksResult(track.bvid, track.cid)) {
                            is Result.Error -> if (cached == null) {
                                subtitleFailed = true
                                emit(SubState(status = SubtitleLoadState.Error))
                            }
                            is Result.Success -> {
                                val tracks = tr.data
                                if (tracks.isEmpty()) {
                                    subtitleFailed = false
                                    emit(SubState(status = SubtitleLoadState.Empty))
                                } else {
                                    val safeIdx = idx.coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
                                    val chosen = tracks.getOrNull(safeIdx)
                                    val lr = chosen?.let { subtitles.linesResult(it.url) }
                                    if (lr is Result.Success && lr.data.isNotEmpty()) {
                                        subtitles.store(track.bvid, track.cid, tracks, safeIdx, lr.data, chosen.displayLabel, chosen.isAi)
                                        subtitleFailed = false
                                        emit(SubState(tracks, safeIdx, lr.data, chosen.displayLabel, chosen.isAi, SubtitleLoadState.Ready))
                                    } else if (lr is Result.Error) {
                                        if (cached == null) {
                                            subtitleFailed = true
                                            emit(SubState(tracks, safeIdx, status = SubtitleLoadState.Error))
                                        }
                                    } else {
                                        // 正文为空按没字幕处理，label 也不带
                                        subtitleFailed = false
                                        emit(SubState(tracks, safeIdx, status = SubtitleLoadState.Empty))
                                    }
                                }
                            }
                        }
                    }
                        // Room 读 + 万行 JSON 编解码放 IO：下游 emit 照常回主线程刷 UI
                        .flowOn(subtitleIo)
                }
            }
            .onStart { emit(SubState()) }

    init {
        // 诊断用（扫光回退取证）：位置源自发回拨直接提示，用户目击扫光退格时对照条数即可定案。
        // 只限 debug 包：正式包不弹诊断 Snackbar（会遮封面且可能覆盖正式播放提示）。
        if (shouldShowRollbackDiagnostic(debuggable)) {
            viewModelScope.launch {
                player.rollbackNotices.collect { r ->
                    _message.value = rollbackDiagnosticMessage(r)
                }
            }
        }
        viewModelScope.launch {
            trackFlow.collect {
                // 换曲/换集：不清零（记忆每集选轨，S1-3 M）；歌词整体替换，列表必须直接归位
                _lyricNavigationGeneration.value += 1
            }
        }
        // 网络断开→恢复且字幕正粘在失败上：等价手动点一次卡片重试（同一入口，不开第二链路）。
        // 只认 subtitleFailed：登录态/空字幕/加载中都不动；combine 里没有网络因子就永远粘住，
        // 这就是之前"恢复正常了错误提示一直显示"的根因。
        viewModelScope.launch {
            var wasOnline: Boolean? = null
            networkMonitor.isOnline.collect { online ->
                val prev = wasOnline
                wasOnline = online
                if (prev == false && online && subtitleFailed) retrySubtitles()
            }
        }
        viewModelScope.launch {
            runCatching { favoritesRepository.ensureDefaultFolder() }
        }
    }

    // ---- 本地收藏（我的最爱 / 手动收藏夹）----

    fun toggleDefaultFavorite() {
        val track = player.state.value.currentTrack ?: return
        viewModelScope.launch {
            runCatching { favoritesRepository.toggleDefaultTrack(track) }
                .onSuccess { nowFavorite ->
                    _message.value = if (nowFavorite) "已收藏到我的最爱" else "已从我的最爱移除"
                }
                .onFailure { _message.value = it.message ?: "操作失败" }
        }
    }

    fun toggleFavoriteFolder(folderId: Long) {
        val track = player.state.value.currentTrack ?: return
        val name = favoriteFolders.value.firstOrNull { it.id == folderId }?.name
        viewModelScope.launch {
            runCatching { favoritesRepository.toggleTrackInFolder(folderId, track) }
                .onSuccess { nowFavorite ->
                    _message.value = when {
                        nowFavorite && name != null -> "已加入「$name」"
                        nowFavorite -> "已加入收藏夹"
                        name != null -> "已从「$name」移除"
                        else -> "已从收藏夹移除"
                    }
                }
                .onFailure { _message.value = it.message ?: "操作失败" }
        }
    }

    fun createFavoriteFolderAndAdd(name: String) {
        val trimmed = name.trim()
        val track = player.state.value.currentTrack ?: return
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val folderId = favoritesRepository.createFolder(trimmed)
                favoritesRepository.addTracksToFolders(setOf(folderId), listOf(track))
            }.onSuccess {
                _message.value = "已新建「$trimmed」并收藏本集"
            }.onFailure { _message.value = it.message ?: "新建收藏夹失败" }
        }
    }

    /**
     * 低频：曲目/队列/播放态/步进/倍速。position 每 500ms 变一次，
     * 但 distinct 后仅实质变化才下发——封面/标题/控制区不再跟 tick 重组。
     * （uiState 保留给单测与事件函数，屏幕不再收它。）
     */
    data class TrackUiState(
        val track: cn.debubu.tingbili.core.data.model.Track? = null,
        val queue: List<cn.debubu.tingbili.core.data.model.Track> = emptyList(),
        val currentIndex: Int = -1,
        val isPlaying: Boolean = false,
        val isLoading: Boolean = false,
        val errorMessage: String? = null,
        /**
         * 阻塞弹窗开关：errorMessage 非空 + 非加载中 +（在线 || 自动重试已用完 || 断网类错误）。
         * 断网类错误即使仍离线也要弹：顶部横幅只说明"网络断开"，不讲这一集起播失败；
         * 字幕区的内联报错已移除（74ad19b），再静默用户会以为"播放坏了却没人说"。
         */
        val showErrorDialog: Boolean = false,
        /** 当前错误发生在离线状态且属于断网类：弹窗按"网络已断开"措辞展示。 */
        val isOfflineError: Boolean = false,
        val sourceTitle: String? = null,
        /** 队列来源收藏夹 id（非空=顶栏显示夹名，见 playerHeaderTitle） */
        val sourceFolderId: Long? = null,
        val speed: Float = 1f,
        /** 当前队列的互斥播放模式（顺序/随机/单曲循环） */
        val playbackMode: PlaybackMode = PlaybackMode.SEQUENTIAL,
        val stepSec: Int = 15,
        /** 当前播放列表的正/倒序（只属于这条队列） */
        val playOrder: cn.debubu.tingbili.core.media.PlayOrder = cn.debubu.tingbili.core.media.PlayOrder.FORWARD,
        /** 当前播放列表的随机开关 */
        val shuffleEnabled: Boolean = false,
    )

    val trackUi: StateFlow<TrackUiState> = combine(
        player.state,
        prefs.stepSec,
        networkMonitor.isOnline,
    ) { p, stepSec, online ->
        val connectivityError = isConnectivityErrorText(p.errorMessage)
        TrackUiState(
            track = p.currentTrack,
            queue = p.queue,
            currentIndex = p.currentIndex,
            isPlaying = p.isPlaying,
            isLoading = p.isLoading,
            errorMessage = p.errorMessage,
            showErrorDialog = shouldShowPlaybackErrorDialog(
                errorMessage = p.errorMessage,
                isLoading = p.isLoading,
                online = online,
                autoRetryExhausted = p.autoRetryExhausted,
            ),
            isOfflineError = !online && connectivityError,
            sourceTitle = p.sourceTitle,
            sourceFolderId = p.sourceFolderId,
            speed = p.speed,
            playbackMode = p.playbackMode,
            stepSec = stepSec,
            playOrder = p.playOrder,
            shuffleEnabled = p.shuffleEnabled,
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrackUiState())

    /**
     * 高频：进度三件套 + 睡眠倒计时。500ms 一推，只有进度条/辅助栏订阅，
     * 不再带着封面/歌词整页重组。
     */
    data class ProgressUiState(
        val positionMs: Long = 0L,
        val bufferedPositionMs: Long = 0L,
        val durationMs: Long = 0L,
        val isLoading: Boolean = false,
        val sleepRemainSec: Int? = null,
        val sleepTotalSec: Int? = null,
        val sleepFinishChapter: Boolean = false,
        val sleepEndOfChapter: Boolean = false,
    )

    @OptIn(FlowPreview::class)
    val progressUi: StateFlow<ProgressUiState> = player.state
        .map { p ->
            ProgressUiState(
                positionMs = p.positionMs,
                bufferedPositionMs = p.bufferedPositionMs,
                durationMs = p.durationMs,
                isLoading = p.isLoading,
                sleepRemainSec = p.sleepRemainSec,
                sleepTotalSec = p.sleepTotalSec,
                sleepFinishChapter = p.sleepFinishChapter,
                sleepEndOfChapter = p.sleepEndOfChapter,
            )
        }
        // 1Hz 下发：进度条/睡眠倒计时秒级精度足够，主线程 tick 开销减半；
        // 字幕行切换走 lyricUi（仍 500ms），不受影响。
        .sample(1_000)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProgressUiState())

    /**
     * 中频：歌词区。position 每 tick 都参与算行号（二分），
     * 但 distinct 后只在行号/字幕态变化时下发——歌词按行刷，不按 tick 刷。
     */
    data class LyricUiState(
        val lyrics: List<LyricLine> = emptyList(),
        val currentLyricIndex: Int = -1,
        val subtitleLoadState: SubtitleLoadState = SubtitleLoadState.Loading,
        val subtitleLabel: String? = null,
        val subtitleIsAi: Boolean = false,
        val subtitleTracks: List<cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack> = emptyList(),
        val subtitleIndex: Int = 0,
        val subtitleScale: Float = 1f,
        /** 全屏歌词锚点位置（视口百分比，默认 33） */
        val anchorRatio: Int = 33,
        /** 全屏歌词焦点半径（视口百分比，默认 40） */
        val focusRadius: Int = 40,
        /** 全屏当前行最小/最大缩放（百分比，默认 88 / 114） */
        val scaleMin: Int = 88,
        val scaleMax: Int = 114,
        /** 字幕行间距（小卡与全屏共用，dp，默认 2） */
        val lineSpacingDp: Int = 2,
        /** 行内软边扫光（小卡与全屏共用，默认开） */
        val karaokeSweep: Boolean = true,
        /** 扫光偏移（ms；正数提前、负数延后，默认提前 1000） */
        val sweepOffsetMs: Int = 1000,
        /** 扫光样式（默认经典） */
        val sweepStyle: SweepStyle = SweepStyle.CLASSIC,
        /** 字幕视口上下渐隐（小卡与全屏共用，默认开） */
        val edgeFade: Boolean = true,
        /** 小卡行间连续渐变（默认开） */
        val miniGradient: Boolean = true,
        /** 静态歌词无动画闪现（默认关） */
        val staticLyrics: Boolean = false,
        /** 全屏显示歌词锚线（默认关） */
        val showAnchorLine: Boolean = false,
        /** 导航代数：跳转/切轨/换曲/重试时 +1，强制列表 SNAP 归位而不是飞越长距离 */
        val navigationGeneration: Int = 0,
    )

    private data class LyricConfig(
        val subtitleScale: Float,
        val anchorRatio: Int,
        val focusRadius: Int,
        val scaleMin: Int,
        val scaleMax: Int,
        val lineSpacingDp: Int,
        val karaokeSweep: Boolean,
        val sweepOffsetMs: Int,
        val sweepStyle: SweepStyle,
        val edgeFade: Boolean,
        val miniGradient: Boolean,
        val staticLyrics: Boolean,
        val showAnchorLine: Boolean,
    )

    val lyricUi: StateFlow<LyricUiState> = buildLyricUi()

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun buildLyricUi(): StateFlow<LyricUiState> {
        val visualFlow = combine(
            prefs.subtitleScale,
            prefs.fullscreenAnchorRatio,
            prefs.fullscreenFocusRadius,
            prefs.fullscreenScaleMin,
            prefs.fullscreenScaleMax,
        ) { scale, anchor, radius, min, max ->
            LyricConfig(
                subtitleScale = scale,
                anchorRatio = anchor,
                focusRadius = radius,
                scaleMin = min,
                scaleMax = max,
                lineSpacingDp = 2,
                karaokeSweep = true,
                sweepOffsetMs = 1000,
                sweepStyle = SweepStyle.CLASSIC,
                edgeFade = true,
                miniGradient = true,
                staticLyrics = false,
                showAnchorLine = false,
            )
        }
        // 6 个流没有显式 combine 重载：先合 5 个，再叠行间距，避免掉进 vararg 推导。
        val spacedFlow = combine(visualFlow, prefs.subtitleLineSpacing) { cfg, spacing ->
            cfg.copy(lineSpacingDp = spacing)
        }
        val displayFlow = combine(
            prefs.karaokeSweep,
            prefs.edgeFade,
            prefs.miniGradient,
            prefs.showAnchorLine,
            prefs.karaokeSweepOffsetMs,
        ) { sweep, fade, mini, anchorLine, offsetMs ->
            Triple(Triple(sweep, fade, mini), anchorLine, offsetMs)
        }
        // displayFlow 5 个流已占满 combine 重载：静态开关单独叠一层，避免掉进 vararg 推导。
        val configFlow = combine(spacedFlow, displayFlow, prefs.staticLyrics) { visual, display, static ->
            visual.copy(
                karaokeSweep = display.first.first,
                edgeFade = display.first.second,
                miniGradient = display.first.third,
                staticLyrics = static,
                showAnchorLine = display.second,
                sweepOffsetMs = display.third,
            )
        }
        // 扫光样式单独叠一层（combine 重载已占满，仿 staticLyrics 模式）。
        val styledFlow = combine(configFlow, prefs.sweepStyle) { cfg, style -> cfg.copy(sweepStyle = style) }
        return combine(
            player.state.map { it.positionMs }.distinctUntilChanged(),
            subtitleFlow,
            styledFlow,
            _lyricNavigationGeneration,
        ) { positionMs, sub, cfg, navigationGeneration ->
            val lyrics = sub.lines
            val idx = if (lyrics.isEmpty()) -1 else LyricState(lyrics).indexFor(positionMs)
            LyricUiState(
                lyrics = lyrics,
                currentLyricIndex = idx,
                subtitleLoadState = sub.status,
                subtitleLabel = sub.label,
                subtitleIsAi = sub.isAi,
                subtitleTracks = sub.tracks,
                subtitleIndex = sub.index,
                subtitleScale = cfg.subtitleScale,
                anchorRatio = cfg.anchorRatio,
                focusRadius = cfg.focusRadius,
                scaleMin = cfg.scaleMin,
                scaleMax = cfg.scaleMax,
                lineSpacingDp = cfg.lineSpacingDp,
                karaokeSweep = cfg.karaokeSweep,
                sweepOffsetMs = cfg.sweepOffsetMs,
                sweepStyle = cfg.sweepStyle,
                edgeFade = cfg.edgeFade,
                miniGradient = cfg.miniGradient,
                staticLyrics = cfg.staticLyrics,
                showAnchorLine = cfg.showAnchorLine,
                navigationGeneration = navigationGeneration,
            )
        }.distinctUntilChanged()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LyricUiState())
    }


    /**
     * 播放信息快照: 解码器/方式/offload/格式/倍速, 右上播放信息入口读取.
     * 上游只收 speed（distinct 后）：positionMs 每 500ms tick 不能拖着 combine 重跑
     * PipelineInfo.of()（S1-2；stateIn 的 equals 只能挡下发，挡不住本次计算）。
     */
    private val pipeSpeed = player.state.map { it.speed }.distinctUntilChanged()
    val pipelineInfo: StateFlow<cn.debubu.tingbili.core.media.PipelineInfo> = combine(
        pipeSpeed,
        cn.debubu.tingbili.core.media.AudioPipelineMonitor.decoderName,
        combine(
            cn.debubu.tingbili.core.media.AudioPipelineMonitor.offloadSleeping,
            cn.debubu.tingbili.core.media.AudioPipelineMonitor.offloadEverActive,
            cn.debubu.tingbili.core.media.AudioPipelineMonitor.offloadSpeedSupported,
        ) { sleeping, active, speedSupported -> Triple(sleeping, active, speedSupported) },
        cn.debubu.tingbili.core.media.AudioPipelineMonitor.audioFormat,
        prefs.audioOffload,
    ) { speed, decoder, offload, format, offloadOn ->
        cn.debubu.tingbili.core.media.PipelineInfo.of(
            decoder, offload.first, offload.second, offloadOn, format, speed,
            offloadSpeedChangeSupported = offload.third,
            // 运行时探测的本机能力（不预设机型）；未探测过则为空表，界面据此不给结论
            offloadCapability = cn.debubu.tingbili.core.media.OffloadProbe.capability.value.orEmpty(),
            // 解码器清单：让"解码方式"按系统标志判定，与"本机对此格式有硬解"同源
            decoders = cn.debubu.tingbili.core.media.AudioCapability.state.value?.decoders.orEmpty(),
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), cn.debubu.tingbili.core.media.PipelineInfo())

    /**
     * 全量聚合（单测与旧调用兼容用）：生产屏幕改收 trackUi/progressUi/lyricUi，
     * 此处无生产订阅者；事件函数一律读 player.state，禁止回退到 uiState.value。
     */
    val uiState: StateFlow<PlayerUiState> = combine(player.state, subtitleFlow, prefs.stepSec, prefs.subtitleScale) { p, sub, stepSec, subtitleScale ->
        val lyrics = sub.lines
        val idx = if (lyrics.isEmpty()) -1 else LyricState(lyrics).indexFor(p.positionMs)
        PlayerUiState(
            isPlaying = p.isPlaying,
            isLoading = p.isLoading,
            errorMessage = p.errorMessage,
            sourceTitle = p.sourceTitle,
            positionMs = p.positionMs,
            bufferedPositionMs = p.bufferedPositionMs,
            durationMs = p.durationMs,
            stepSec = stepSec,
            subtitleScale = subtitleScale,
            speed = p.speed,
            repeatMode = p.repeatMode,
            track = p.currentTrack,
            queue = p.queue,
            currentIndex = p.currentIndex,
            lyrics = lyrics,
            currentLyricIndex = idx,
            subtitleLoadState = sub.status,
            subtitleLabel = sub.label,
            subtitleIsAi = sub.isAi,
            subtitleTracks = sub.tracks,
            subtitleIndex = sub.index,
            sleepRemainSec = p.sleepRemainSec,
            sleepTotalSec = p.sleepTotalSec,
            sleepFinishChapter = p.sleepFinishChapter,
            sleepEndOfChapter = p.sleepEndOfChapter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), PlayerUiState())

    // ---- 播放控制（委托 PlayerManager）----

    fun toggle() = player.toggle()

    fun previous() = player.previous()

    fun next() = player.next()

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    fun skipBackward() {
        viewModelScope.launch { player.seekStep(-1) }
    }

    fun skipForward() {
        viewModelScope.launch { player.seekStep(1) }
    }

    /** 点击歌词行跳转到该行时间 */
    fun seekToLyric(line: LyricLine) {
        _lyricNavigationGeneration.value += 1
        player.seekTo(line.timeMs)
    }

    /** 字幕轨切换：记到当前集名下（S1-3 M），越界由管线钳制 */
    fun selectSubtitle(index: Int) {
        player.state.value.currentTrack?.let { track ->
            val key = subtitleKeyOf(track)
            selectedSubtitleIndices.update { old ->
                val next = old + (key to index)
                if (next.size > MAX_REMEMBERED_SUBTITLE_INDICES) {
                    next.entries.drop(next.size - MAX_REMEMBERED_SUBTITLE_INDICES)
                        .associate { it.key to it.value }
                } else next
            }
        }
        _lyricNavigationGeneration.value += 1
    }

    /** 章节点播（读常热的 player.state：uiState 自屏幕改收三层流后已无生产订阅者，读它会拿到过期初值） */
    fun playAt(index: Int) {
        player.playAt(index)
    }

    /** 错误弹窗"知道了"：只关框不清队列，同一错误不再自动重试打扰。 */
    fun dismissPlaybackError() {
        player.dismissPlaybackError()
    }

    /** 当前播放列表切正序/倒序（只重排这条队列，不碰收藏夹/BV）。 */
    fun setPlayOrder(order: cn.debubu.tingbili.core.media.PlayOrder) {
        viewModelScope.launch { player.setPlayOrder(order) }
    }

    /** 切换当前队列的互斥播放模式（顺序/随机/单曲循环）。 */
    fun setPlaybackMode(mode: PlaybackMode) {
        viewModelScope.launch { player.setPlaybackMode(mode) }
    }

    /** 兼容旧的随机开关调用：等价于切到/切出随机模式。 */
    fun setShuffleEnabled(enabled: Boolean) =
        setPlaybackMode(if (enabled) PlaybackMode.SHUFFLE else PlaybackMode.SEQUENTIAL)

    /** 播放页常亮开关（默认关）；实际只在播放中且停留在播放页时生效 */
    val keepScreenOnInPlayer: StateFlow<Boolean> = prefs.keepScreenOnInPlayer
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** “到点后播完本章再停”默认开关（持久化，下次弹窗沿用） */
    val sleepFinishDefault: StateFlow<Boolean> = prefs.sleepFinishChapter
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** 上次所选定时分钟（滚轮初值，下次打开沿用） */
    val sleepLastMin: StateFlow<Int> = prefs.sleepLastMinutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 60)

    /** 睡眠定时透传（Manager 内内存态，触发自带落盘）；启动即记住分钟+开关偏好 */
    fun startSleepTimer(seconds: Int, finishChapter: Boolean = false) {
        viewModelScope.launch {
            prefs.setSleepFinishChapter(finishChapter)
            prefs.setSleepLastMinutes(seconds / 60)
        }
        player.startSleepTimer(seconds, finishChapter)
    }

    /** 倒计时进行中改开关（同步 Manager + 记住偏好） */
    fun setSleepFinishChapter(v: Boolean) {
        viewModelScope.launch { prefs.setSleepFinishChapter(v) }
        player.setSleepFinishChapter(v)
    }

    fun cancelSleepTimer() = player.cancelSleepTimer()

    /** 刷新转圈（顶栏 ⋮ 变菊花，防连点） */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    /** 一次性提示（Detail 页同款：界面 Toast 后调 consumeMessage 清掉） */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() {
        _message.value = null
    }

    /** 倍速提交串行化：滑杆松手/预设/± 连点时避免 DataStore 写入与播放器状态竞态 */
    private val speedMutex = Mutex()

    /**
     * 刷新当前 BV：分 P 增减/改名不断播对齐 + 字幕缓存作废重拉。
     * 失败绝不清空旧队列（Toast 报“已保留旧数据”）。
     */
    /**
     * 打开当前视频的 UP 主主页：Track 不携带 mid，这里走 view 接口解析（memo 命中时无网络）。
     */
    fun openUpSpace(onResolved: (Long) -> Unit) {
        val cur = player.state.value.currentTrack ?: return
        viewModelScope.launch {
            when (val r = repo.getViewDetail(cur.bvid)) {
                is Result.Success -> r.data.owner?.mid?.takeIf { it > 0 }?.let(onResolved)
                is Result.Error -> _message.value = r.msg
            }
        }
    }

    fun refreshBv() {
        if (_isRefreshing.value) return
        // 同上：读 player.state 而非 uiState，避免无订阅者时的过期初值导致静默 return
        val cur = player.state.value.currentTrack ?: return
        if (player.state.value.isLoading) {
            _message.value = "正在加载，稍后再试"
            return
        }
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                // 显式刷新跳过 view memo，直取 B 站最新分P
                when (val r = repo.getViewDetail(cur.bvid, forceRefresh = true)) {
                    is Result.Error -> _message.value = "刷新失败，已保留旧数据"
                    is Result.Success -> {
                        val res = player.refreshQueue(r.data.toTracks(), r.data.title, sourceFolderId = null)
                        // 字幕可能后补/改版：作废该 BV 缓存，管线重走按需重拉
                        subtitles.invalidateBv(cur.bvid)
                        retrySubtitles()
                        _message.value = when {
                            res.added > 0 -> "已更新，新增 ${res.added} 集"
                            res.removed > 0 || res.updated > 0 -> "已更新到最新"
                            else -> "已是最新"
                        }
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    /**
     * 倍速提交（面板松手/预设/± 按钮统一入口）。
     * 先真发一次再回读验证：DSP 接受了就正常变速；不接受才提示（避免误伤支持 offload 变速的机型）。
     * 返回 false 表示本机 DSP 不吃变速，调用方据此把界面草稿回落到实际速度。
     */
    fun setSpeed(speed: Float): Deferred<Boolean> = viewModelScope.async {
        speedMutex.withLock {
            val applied = player.setSpeed(speed)
            if (!applied) {
                _message.value = "本机 DSP 播放不支持调速，可在设置里关闭 DSP 省电"
            }
            applied
        }
    }
    // ---------- 音质（播放页底部第四入口；档位定义见 data:bilibili AudioQuality，对标 PiliPlus） ----------

    /**
     * 底部音质入口短标签（64K/132K/192K/杜比/Hi-Res）。
     * 显示**实际生效档**：解析直链时登记的选中档。
     *
     * 拿不到实测档时显示 [UNKNOWN_QUALITY_LABEL]，**不回落偏好值**。
     * 历史教训：以前回落 `prefs.audioQuality`，于是「偏好 Hi-Res、实际在放杜比」
     * 时标签写 Hi-Res（2026-11 实测 BV1kX4y197P4，直链是 -1-30250.m4s）。
     * 偏好是「用户想要什么」，不是「实际放了什么」，后者未知只能诚实说未知。
     */
    val audioQualityLabel: StateFlow<String> = combine(
        // 上游只收 track（trackFlow 自带 distinct）：positionMs tick 不重算（S1-2）
        trackFlow,
        // 注册表写入后版本号递增，驱动这里重组刷新标签（map 本身不是响应式的）
        cn.debubu.tingbili.core.media.AudioBitrateRegistry.version,
    ) { track, _ ->
        val effective = track?.let {
            // 目标档优先（暂停态切换后立即反馈），否则实际生效档
            cn.debubu.tingbili.core.media.AudioBitrateRegistry.displayCodeOf(it.bvid, it.cid)
        }
        // 无在播曲目时也没有档位可言
        if (effective == null || effective <= 0) UNKNOWN_QUALITY_LABEL
        else AudioQuality.fromCode(effective).shortDesc
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UNKNOWN_QUALITY_LABEL,
    )

    /** 音质面板行：canonical 全档位 × 服务端可用性 × 当前有效选择。 */
    data class AudioOptionUi(
        val code: Int,
        val title: String,
        val subTitle: String,
        val locked: Boolean,
        val selected: Boolean,
    )

    sealed interface AudioOptionsUi {
        data object Hidden : AudioOptionsUi
        data object Loading : AudioOptionsUi
        data class Ready(val options: List<AudioOptionUi>, val effectiveCode: Int?) : AudioOptionsUi
        data class Error(val msg: String) : AudioOptionsUi
    }

    private val _audioOptions = MutableStateFlow<AudioOptionsUi>(AudioOptionsUi.Hidden)
    val audioOptions: StateFlow<AudioOptionsUi> = _audioOptions.asStateFlow()
    /** 面板原始轨缓存（供切换后本地重算有效档，不额外打接口）。 */
    private var audioRawTracks: List<DashAudio> = emptyList()
    private var audioOptionsKey: String? = null

    /**
     * 打开音质面板时调用：按当前曲目拉服务端可用轨（登录态变化/换集即失效重拉，内存 memo 去重）。
     * 未登录时高档本就拿不到，面板照实展示“需登录”，不断播。
     */
    fun loadAudioOptions() {
        val cur = player.state.value.currentTrack
        if (cur == null) {
            _audioOptions.value = AudioOptionsUi.Error("暂无在播")
            return
        }
        val key = "${cur.bvid}:${cur.cid}:${isLoggedIn.value}"
        if (key == audioOptionsKey && _audioOptions.value is AudioOptionsUi.Ready) return
        audioOptionsKey = key
        _audioOptions.value = AudioOptionsUi.Loading
        viewModelScope.launch {
            // qn 口径 = 当前实际生效档（注册表优先）：设置页改了偏好但还没重新加载时，
            // 服务端按旧生效档鉴权，面板列表与正在播的档位一致，不会列出拿不到的档。
            val effective = cn.debubu.tingbili.core.media.AudioBitrateRegistry.codeOf(cur.bvid, cur.cid)
            val prefer = effective ?: prefs.audioQuality.first()
            when (val r = repo.getAudioOptions(cur.bvid, cur.cid, prefer)) {
                is Result.Error -> _audioOptions.value = AudioOptionsUi.Error(r.msg.ifBlank { "音质列表获取失败" })
                is Result.Success -> {
                    audioRawTracks = r.data
                    _audioOptions.value = buildOptions(r.data, prefer, effective, isLoggedIn.value)
                }
            }
        }
    }

    /**
     * 面板只列本视频实际拿到的档位（服务端已按登录/会员态过滤，未登录通常只有 64K/132K），
     * 从高到低排，✓ 落在**实际生效档**（[effectiveCode] 来自解析登记，优先于按偏好推算）。
     * 拿不到更高档时屏端用底部“登录解锁”入口引导（见 AudioQualitySheet showLoginHint），
     * 列表里不再出现点不了的档位。
     *
     * @param effectiveCode 实际生效档（注册表优先）；为空时才按偏好推算
     */
    private fun buildOptions(
        raw: List<DashAudio>,
        prefer: Int,
        effectiveCode: Int?,
        loggedIn: Boolean,
    ): AudioOptionsUi.Ready {
        if (raw.isEmpty()) {
            val q = AudioQuality.fromCode(prefer)
            return AudioOptionsUi.Ready(
                listOf(AudioOptionUi(prefer, q.desc, "本视频仅单轨", locked = false, selected = true)),
                prefer,
            )
        }
        val deduped = raw
            .sortedWith(compareByDescending<DashAudio> { AudioQuality.fromCode(it.id).rank }.thenByDescending { it.bandwidth })
            .distinctBy { it.id }
            .distinctBy { AudioQuality.fromCode(it.id).desc } // 同名档（如双杜比码）只留一行
        // 实际生效档优先：设置页改了偏好但当前还在播旧档时，✓ 落在旧档（与底部标签一致）
        val effective = effectiveCode?.takeIf { code -> deduped.any { it.id == code } }
            ?: deduped.pickAudio(prefer)?.id
        val rows = deduped
            .map { a ->
                val q = AudioQuality.fromCode(a.id)
                AudioOptionUi(
                    code = a.id,
                    title = q.desc,
                    // 档位名（192K/杜比/Hi-Res）是 B 站原始音轨档位，bandwidth 是该档实际转码码率，
                    // 两者经常差很多（如 192K 档实际 ~85kbps）。并排展示会被误读成"标称 192 实测 85"，
                    // 故不再展示带宽；真实解码码率以播放信息页的"码率"为准。
                    subTitle = "",
                    locked = false,
                    selected = a.id == effective,
                )
            }
        return AudioOptionsUi.Ready(rows, effective)
    }

    /**
     * 选中档位：高档需登录，未登录返回 false（已写提示，屏端跳登录页）；
     * 已登录则落盘偏好→[PlayerManager.refreshCurrentUrl]（播放中立即换链，暂停中记目标档）
     * →面板本地重算有效档。返回 true 表示已受理。
     */
    fun selectAudioQuality(code: Int): Boolean {
        val q = AudioQuality.fromCode(code)
        if (q.requiresLogin && isLoggedIn.value != true) {
            _message.value = "该音质需登录后使用，请先登录"
            return false
        }
        viewModelScope.launch {
            prefs.setAudioQuality(code)
            // 面板即时反馈：本地按新偏好重算有效档（服务端实际档位以换链结果为准）。
            // 播放页切换是「立即生效」语义：✓ 直接落在用户点的这档。
            if (audioRawTracks.isNotEmpty()) {
                _audioOptions.value = buildOptions(audioRawTracks, code, code, isLoggedIn.value)
            }
            val ok = player.refreshCurrentUrl()
            // 成功不提示：面板 ✓ 与底部标签已即时变化，本身就是反馈；只报失败。
            if (!ok) _message.value = "切换失败，已保留当前播放"
        }
        return true
    }

}
