package cn.debubu.tingbili.core.media

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.PlayQueueDao
import cn.debubu.tingbili.core.data.db.PlayUrlCacheDao
import cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.episodeLabel
import cn.debubu.tingbili.core.data.model.playbackCover
import cn.debubu.tingbili.core.data.model.queueLabel
import cn.debubu.tingbili.core.data.network.AlwaysOnlineNetworkMonitor
import cn.debubu.tingbili.core.data.network.CONNECTIVITY_MARK
import cn.debubu.tingbili.core.data.network.NetworkMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs

/**
 * Queue owner + playback controller. Single source of truth for UI.
 * Audio-only: builds MediaItems via PlayUrlResolver, sets ExoPlayer.
 * History throttle 1s — periodic save while playing.
 * Step seek respects PreferencesRepository.stepSec.
 * 传输层为 PlayerHandle（生产经 MediaController），ExoPlayer 唯一释放权在 Service。
 */
/**
 * 诊断用（扫光回退取证）：位置源自发回拨。定案后（修或不修）连上报链路一起删。
 * [count] 是进程内累计次数，方便用户口述“第几次”对照扫光目击。
 */
data class PositionRollback(
    val fromMs: Long,
    val toMs: Long,
    val gapMs: Long,
    val count: Long,
)

@Singleton
class PlayerManager @Inject constructor(
    private val transport: PlayerHandle,
    private val historyDao: HistoryDao,
    private val prefs: PreferencesRepository,
    private val playUrls: PlayUrlResolver,
    private val catalog: CatalogResolver,
    private val artwork: ArtworkResolver,
    private val playUrlCache: PlayUrlCacheDao,
    private val audioQualityRecords: cn.debubu.tingbili.core.data.db.AudioQualityRecordDao,
    private val playQueue: PlayQueueDao,
    @ApplicationContext private val appContext: Context,
    private val networkMonitor: NetworkMonitor = AlwaysOnlineNetworkMonitor,
) {
    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    // ── 队列：唯一真相源在 QueueManager；这里只读镜像（赋值一律走 manager）──
    private val queueManager = QueueManager(playQueue, prefs)

    private val queueListener = object : QueueManager.Listener {
        override fun onQueueChanged(queue: List<Track>, index: Int, sourceTitle: String?) {
            _state.update {
                it.copy(
                    queue = queue,
                    currentIndex = index,
                    currentTrack = queue.getOrNull(index),
                    sourceTitle = sourceTitle,
                    sourceFolderId = queueManager.sourceFolderId,
                    playOrder = queueManager.playOrder,
                    playbackMode = queueManager.playbackMode,
                    shuffleEnabled = queueManager.shuffleEnabled,
                )
            }
        }
    }

    private val queue: List<Track> get() = queueManager.queue
    private val currentIndex: Int get() = queueManager.currentIndex

    /**
     * transport 恒按来源顺序（正序）装载，与队列正/倒序解耦：倒序时 transport 下标是逻辑下标的镜像。
     * 切正/倒序只换队列口径、不重建播放源，正在播的那一集零中断。
     */
    private val queueReversed: Boolean get() = queueManager.playOrder == PlayOrder.REVERSE
    private fun toTransportIndex(logicalIndex: Int): Int =
        if (queueReversed && queue.size > 1) queue.size - 1 - logicalIndex else logicalIndex
    private fun toLogicalIndex(transportIndex: Int): Int =
        if (queueReversed && queue.size > 1) queue.size - 1 - transportIndex else transportIndex
    /** 队列（展示）顺序 ↔ transport（来源）顺序：倒序时互为镜像，正序时相同。 */
    private fun List<Track>.asTransportOrder(): List<Track> = if (queueReversed) reversed() else this
    private fun List<Track>.asLogicalOrder(): List<Track> = if (queueReversed) reversed() else this

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /** Test hook — inject TestScope to control virtual time for throttle tests. */
    internal var testScope: CoroutineScope? = null
        set(value) {
            field = value
            // 睡眠任务跟随当前有效作用域：单测注入后切过去，避免旧 Main 作用域泄漏
            value?.let { sleepTimer.attach(it, sleepListener) }
            value?.let { historyTracker.attach(it, historyListener) }
            value?.let { queueManager.attach(it, queueListener) }
            value?.let { eventHandler.attach(it, eventListener) }
            value?.let { attachNetworkMonitor(it) }
        }
    private fun effectiveScope(): CoroutineScope = testScope ?: scope
    /** Test hook — clock for sleep deadline; production=wall clock, tests inject virtual time. */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    /** 当前随机方式（播放设置里的全局偏好；开关本身属于当前队列）。 */
    @Volatile
    private var randomMode: RandomPlayMode = RandomPlayMode.SHUFFLE

    /** 纯随机自动切歌时，正在改跳到的目标下标（SEEK 回调用来清标记，避免递归）。 */
    private var randomRedirectTarget: Int = -1

    // ── 历史/进度：单 tick（位置轮询 + 历史节流合并），逻辑在 HistoryTracker ──
    private val historyTracker: HistoryTracker =
        HistoryTracker(
            transport,
            historyDao,
            underrunCount = { AudioPipelineMonitor.audioUnderruns.value },
        ).also { it.clockMs = { clock() } }

    private var lastRealignAtMs = 0L

    /**
     * 位置对表抑制窗口：刚 seek/play 后 MediaController 缓存仍可能是旧值，
     * 这段时间内不接受轮询采样，避免把字幕闪回旧位置。
     */
    private var positionSyncGraceUntilMs = 0L

    /**
     * 诊断用（扫光回退取证，行为未定案前只观测）：位置源自发回拨事件。
     * VM 收到后转提示条给用户看，logcat 留档；定案后（修或不修）整套连测试一起删。
     */
    private val _rollbackNotices = MutableSharedFlow<PositionRollback>(extraBufferCapacity = 1)
    val rollbackNotices: SharedFlow<PositionRollback> = _rollbackNotices.asSharedFlow()
    private var rollbackCount = 0L
    // 初始即允许提示：首次回拨必须上报，不能依赖墙钟足够大（单测虚拟时钟从 0 起）
    private var lastRollbackNoticeAtMs = -ROLLBACK_NOTICE_THROTTLE_MS

    /**
     * 深度睡眠时钟：elapsedRealtime（含深度睡眠）- uptimeMillis（不含），
     * 两次采样的差值就是"设备真睡了多久"，不受改时钟影响。单测可注入。
     */
    internal var deepSleepClock: () -> Long = { SystemClock.elapsedRealtime() - SystemClock.uptimeMillis() }

    /** 上次采样时的深度睡眠累计值；-1 = 尚未建立基线（首次调用不判定）。 */
    private var lastDeepSleepMs = -1L

    /** 上次可见时的 underrun 累计值；用它算增量，避免一次旧 underrun 长期给 realign 放行。 */
    private var lastVisibleUnderruns = -1L

    private val historyListener = object : HistoryTracker.Listener {
        override fun currentTrack(): Track? = _state.value.currentTrack
        override fun statePositionMs(): Long = _state.value.positionMs
        override fun sourceFolderId(): Long? = queueManager.sourceFolderId
        override fun sourceTitle(): String? = _state.value.sourceTitle
        override fun playbackMode(): PlaybackMode = queueManager.playbackMode

        /**
         * 进程被系统冻结期间 DSP 仍在出声，解冻后位置源可能落后于实际播放。
         * 同位置 seek 触发 AudioSink flush + AudioTrack 重建，让播放头重新向 HAL 取值，
         * 字幕/进度随后按正确位置重算。普通模式冻结会直接停音，不需要这一步。
         */
        override fun onPlaybackStalled(gapMs: Long, positionMs: Long) {
            // 只有 DSP offload 接管时，进程冻结才会出现「声音继续、位置没动」。
            // 用粘性标记：部分机型只回调 sleeping 不回调 offloaded，且 sleeping 只是瞬时值。
            val offloadInUse = AudioPipelineMonitor.offloadEverActive.value
            if (!offloadInUse) return
            if (realignCoolingDown()) return
            realignTo(transport.currentPosition, "after stall gap=${gapMs}ms")
        }

        /**
         * 暂停/缓冲态的兜底采样：只对表，不碰 isPlaying、不落盘、不计收听时长。
         * isPlaying 在缓冲/offload 出声时可能为假，位置却仍在推进。
         */
        override fun onPositionSampled(positionMs: Long) {
            applyPositionFromPlayer(positionMs)
        }
        override fun onTick(positionMs: Long, bufferedMs: Long) {
            // 纯内存态更新：持久化并入节流落盘，这里不再碰 DataStore
            // 热路径无门限直写：回拨原样透传，诊断钩子记一笔（VM 转提示条给用户看）
            notePositionRollback(_state.value.positionMs, positionMs, force = false)
            _state.update {
                it.copy(
                    positionMs = positionMs,
                    bufferedPositionMs = bufferedMs,
                    isPlaying = true,
                )
            }
        }
        override suspend fun onPersistPosition(pos: Long) {
            prefs.setLastPosition(pos)
        }
    }
    // ── 网络恢复自动重试：深夜省电断网导致播放失败（errorMessage 粘着）后，
    // 网络回来只靠手动点"重试"才能恢复。这里监听断开→恢复的跳变，自动重走一次
    // 手动重试同一入口 playAt（不另开恢复链路）。只认"网能修好的"错误
    //（[PlayUrlPipeline.isNetworkRestorable]：IO 建连/超时或 cause 链断网；
    // 风控/403/过期不认，那些靠重解析修）；上限 MAX 次防抖动网络下无限重播，
    // 冷却 NETWORK_RETRY_COOLDOWN_MS 防连击；进行中（isLoading）不抢跑。
    private var networkMonitorJob: Job? = null
    private var lastNetworkOnline: Boolean? = null
    private var lastNetworkRetryAtMs = -NETWORK_RETRY_COOLDOWN_MS
    /** 最近一次 fatal 的原始播放器异常：网络恢复门控认它（message 只剩文案，分不了类）。 */
    private var lastPlaybackError: PlaybackException? = null
    /** 网络恢复自动重试已用次数：用户手动播放/真正在出声即清零，见 Phase 3 弹窗接管上限。 */
    private var restoreAttempts = 0

    private fun attachNetworkMonitor(monitorScope: CoroutineScope) {
        networkMonitorJob?.cancel()
        networkMonitorJob = monitorScope.launch {
            networkMonitor.isOnline.collect { online ->
                val prev = lastNetworkOnline
                lastNetworkOnline = online
                // 只认"断开→恢复"跳变：注册瞬间/启动时的初始值不触发，避免冷启动误重试
                if (prev == false && online) onNetworkRestored()
            }
        }
    }

    private fun onNetworkRestored() {
        // play() 同步失败路径没有异常对象：能走到这里且带 CONNECTIVITY_MARK 的文案，
        // 一定是 AudioUrlResolver 透传的断网（Phase 0b 起风控 MARK 不再认），可认。
        val stashed = lastPlaybackError
        val restorable = (stashed != null && playUrlPipeline.isNetworkRestorable(stashed)) ||
            (_state.value.errorMessage?.let { CONNECTIVITY_MARK in it } == true)
        if (!restorable) return
        if (queue.isEmpty() || _state.value.isLoading) return
        if (restoreAttempts >= MAX_NETWORK_RESTORE_ATTEMPTS) {
            // 停手即升级：告诉 UI 别再等自动恢复，等用户拍板（弹窗）。
            _state.update { it.copy(autoRetryExhausted = true) }
            return
        }
        val now = clock()
        if (now - lastNetworkRetryAtMs < NETWORK_RETRY_COOLDOWN_MS) return
        lastNetworkRetryAtMs = now
        restoreAttempts++
        Log.i(
            "TingBiliAudio",
            "network restored, auto retry track idx=$currentIndex " +
                "attempt=$restoreAttempts err=${_state.value.errorMessage}",
        )
        playAt(currentIndex, manual = false)
    }

    /** 用户手动起播/重试/知道了：接管控制权，自动重试计数、旧异常与"已用完"标记即过期。 */
    private fun resetRestoreState() {
        restoreAttempts = 0
        lastPlaybackError = null
        _state.update { it.copy(autoRetryExhausted = false) }
    }

    /**
     * 用户在错误弹窗点"知道了"：只关框不清队列。
     * 错误本身清掉 + 计数清零：同一错误不再自动重试打扰；新错误来了重起一轮（onFatalError 暂存新异常）。
     */
    fun dismissPlaybackError() {
        resetRestoreState()
        _state.update { it.copy(errorMessage = null) }
    }

    // ── 直链管线：cid 补齐 + 惰性直链 item 组装（真正的 playurl 解析在 Service 的 DataSource 里）──
    private val playUrlPipeline = PlayUrlPipeline(catalog, artwork)

    private val playMutex = Mutex()

    // ── 睡眠定时：时间逻辑在 SleepTimer；PlayerManager 只做状态合入 + 到点暂停 ──
    private val sleepTimer: SleepTimer = SleepTimer(
        clock = { clock() },
        store = object : SleepTimer.Store {
            override suspend fun loadTail(): Boolean =
                try { prefs.sleepTail.first() } catch (_: Exception) { false }
            override suspend fun loadFinishChapter(fallback: Boolean): Boolean =
                try { prefs.sleepFinishChapter.first() } catch (_: Exception) { fallback }
            override suspend fun loadDeadlineMs(): Long =
                try { prefs.sleepDeadlineMs.first() } catch (_: Exception) { 0L }
            override suspend fun loadTotalSec(): Int =
                try { prefs.sleepTotalSec.first() } catch (_: Exception) { 0 }
            override suspend fun saveCountdown(deadlineMs: Long, totalSec: Int, finishChapter: Boolean) =
                prefs.saveSleepTimerState(deadlineMs, totalSec, finishChapter)
            override suspend fun saveTail() = prefs.saveSleepTailState()
            override suspend fun setFinishChapter(finishChapter: Boolean) =
                prefs.setSleepFinishChapter(finishChapter)
            override suspend fun clear() = prefs.clearSleepTimerState()
        },
        // Doze 会忽略 wakelock、推迟普通闹钟；到点必须靠系统 allow-while-idle 闹钟叫醒
        alarm = AlarmManagerSleepScheduler(appContext),
    )

    private val sleepListener = object : SleepTimer.Listener {
        override fun chapter(): SleepTimer.ChapterSnapshot {
            val s = _state.value
            val key = s.currentTrack?.let { it.bvid to it.cid }
            // 章尾判定余量：距结束不足此时长即视为播完（与旧 watchChapterTail 一致）
            val over = s.durationMs > 0 && s.positionMs >= s.durationMs - SleepTimer.CHAPTER_END_MARGIN_MS
            return SleepTimer.ChapterSnapshot(key, over)
        }
        override fun onStateChanged(state: SleepTimer.SleepUiState) {
            _state.update {
                it.copy(
                    sleepRemainSec = state.remainSec,
                    sleepTotalSec = state.totalSec,
                    sleepFinishChapter = state.finishChapter,
                    sleepEndOfChapter = state.endOfChapter,
                )
            }
        }
        // pause() 内已落盘进度，满足"定时停止必须记好进度"；落盘清定时由 SleepTimer 先做
        override suspend fun onFire() = pause()
    }

    /**
     * 倒计时定时：seconds 秒后停止，60 秒起（恢复路径可小于 60，不钳制）。
     * 按绝对 deadline 走，Doze 冻结 delay 后能一次跳变追齐。
     * @param finishChapter 到点后是否播完本章再停（到点后转入播完即停阶段，不立即暂停）。
     */


    // ── 音频管线策略：offload×倍速互斥 + 开关镜像（选型/下发逻辑在组件内）──
    private val audioPolicy = AudioPipelinePolicy(prefs, transport)

    private val audioListener = object : AudioPipelinePolicy.Listener {
        override fun currentSpeed(): Float = _state.value.speed
        override fun onSpeedResetTo1x() { _state.update { it.copy(speed = 1f) } }
    }
    private var coverSettingsJob: Job? = null

    /** 封面/标题偏好只在值变化时更新，避免进度写 DataStore 引起无关的 MediaItem 替换。 */
    private fun observeCoverSettings(monitorScope: CoroutineScope) {
        coverSettingsJob?.cancel()
        coverSettingsJob = monitorScope.launch {
            combine(
                prefs.coverDisplayMode,
                prefs.singlePartUsesBvCover,
                prefs.imageFormat,
                prefs.audioQuality,
                prefs.showQueueNumber,
            ) { mode, singlePartUsesBvCover, imageFormat, audioQuality, showQueueNumber ->
                CoverSettings(mode, singlePartUsesBvCover, imageFormat, audioQuality, showQueueNumber)
            }.distinctUntilChanged().collect(::refreshNotificationArtwork)
        }
    }

    init {
        // 冷启动静默恢复上次队列与进度（暂停态，仅恢复 UI 状态，不自动播放）
        sleepTimer.attach(scope, sleepListener)
        historyTracker.attach(scope, historyListener)
        queueManager.attach(scope, queueListener)
        audioPolicy.attach(scope, audioListener)
        attachNetworkMonitor(scope)
        observeCoverSettings(scope)
        // 使用 scope 而非 effectiveScope：构造时 testScope 尚未来得及注入，测试可显式调用 restoreLastPlayback()
        scope.launch {
            restoreLastPlayback()
            restoreSleepTimer()
        }
        // B 修复：切集时补回「这一集实际用的档位」，让底部音质标签说真话。
        // 背景：CacheDataSource 命中 SimpleCache 时根本不走 ResolvingDataSource，
        // resolveBlocking 不被调用，AudioBitrateRegistry 永远是空，标签只能回落到偏好
        // （偏好 Hi-Res 但本集只有 192K / 实为杜比时就撒谎）。
        // 现在优先读不过期的 AudioQualityRecordEntity（上次真实用过的档），
        // 没有记录才退回直链缓存（旧路径，兼容升级前的数据）。
        scope.launch {
            var lastKey: String? = null
            state.collect { st ->
                val t = st.currentTrack ?: return@collect
                val key = "${t.bvid}:${t.cid}"
                if (key == lastKey) return@collect
                lastKey = key
                prewarmAudioCode(t)
                prefetchAvailableCodes(t)
            }
        }
        // 随机方式改了且当前队列开着随机：立即换下发策略（洗牌 / 纯随机）
        scope.launch {
            prefs.randomPlayMode.collect { mode ->
                randomMode = mode
                if (queueManager.shuffleEnabled) applyShuffleToTransport()
            }
        }
        // 「列表播完后循环」改了立刻下发（设置页只写偏好，不直接碰 transport）。
        // 统一走 applyShuffleToTransport：纯随机优先级更高，恒为列表循环，开关不生效。
        scope.launch {
            prefs.loopAfterListEnd.collect { applyShuffleToTransport() }
        }
        // 把「随机开关」同步到进程级单例，供拿不到 PlayerManager 的模块只读消费
        // （播放设置页据此说明循环方式为何被动失效）。订阅 state 而不是在各处手写，
        // 免得漏掉清空队列/恢复/换队列这些把 shuffleEnabled 复位成 false 的路径。
        scope.launch {
            state.map { it.shuffleEnabled }.distinctUntilChanged().collect {
                AudioPipelineMonitor.onShuffleEnabledChanged(it)
            }
        }
        scope.launch {
            try {
                val legacy = prefs.drainPlayUrlCache()
                if (legacy.isNotEmpty()) {
                    playUrlCache.putAll(legacy.map { (k, v) -> PlayUrlCacheEntity(k, v.url, v.fetchedAtMs) })
                }
            } catch (_: Exception) {
            }
        }
    }

    /**
     * 后台补「这一集有哪几档」。
     *
     * 为什么需要：播放命中音频字节缓存时不会走直链解析，档位列表就没有任何来源。
     * 列表缺失的后果是**改偏好后降档不生效**——离线算档只能沿用上次的实测档，
     * 因为不知道新偏好那一档在不在可用列表里。
     *
     * 做成切集后主动预取（而不是等用户点音质按钮时才查），是为了点开面板立刻就有列表。
     * 已有列表就跳过，不重复请求；失败静默，不影响播放。单测可直接调。
     */
    internal suspend fun prefetchAvailableCodes(track: Track) {
        // 已有列表就不用再打一次
        if (AudioBitrateRegistry.entryOf(track.bvid, track.cid)?.availableCodes?.isNotEmpty() == true) return
        try {
            val codes = playUrls.availableCodes(track.bvid, track.cid)
            if (codes.isNotEmpty()) {
                // 只补列表，不改动已登记的实测档：档位以真正解析出来的为准
                AudioBitrateRegistry.putAvailableCodes(track.bvid, track.cid, codes)
            }
        } catch (_: Exception) {
        }
    }

    /**
     * 用历史实测档预热内存登记表（见 init 注释）。
     * 先查长期记录表（不过期，缓存直放场景的唯一依据），没有再退回直链缓存（旧数据兼容）。
     * 内存已有本轮解析结果时不覆盖（那是更新的真相）。单测可直接调。
     */
    internal suspend fun prewarmAudioCode(track: Track) {
        if (AudioBitrateRegistry.codeOf(track.bvid, track.cid) != null) return
        try {
            val recorded = withContext(Dispatchers.IO) {
                audioQualityRecords.get("${track.bvid}:${track.cid}")
            }
            if (recorded != null && (recorded.audioCode > 0 || recorded.availableCodeList().isNotEmpty())) {
                AudioBitrateRegistry.restore(
                    track.bvid, track.cid, recorded.audioCode, recorded.bandwidthBps,
                    recorded.availableCodeList(),
                )
                return
            }
            val cached = withContext(Dispatchers.IO) { playUrlCache.get("${track.bvid}:${track.cid}") }
                ?: return
            if (cached.audioCode > 0 || cached.bandwidthBps > 0) {
                AudioBitrateRegistry.restore(track.bvid, track.cid, cached.audioCode, cached.bandwidthBps)
                // 直链缓存里的旧数据顺手迁进长期记录表，下次不依赖 90 分钟 TTL
                if (cached.audioCode > 0) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            audioQualityRecords.putAll(
                                listOf(
                                    cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity(
                                        key = "${track.bvid}:${track.cid}",
                                        audioCode = cached.audioCode,
                                        bandwidthBps = cached.bandwidthBps,
                                        updatedAt = System.currentTimeMillis(),
                                    )
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    @Volatile
    private var coverSettings = CoverSettings(
        CoverDisplayMode.BV_COVER, true, ImageFormat.default(), DEFAULT_AUDIO_QUALITY, true,
    )

    @Volatile
    private var lastCoverSettings: CoverSettings? = null

    /** MediaItem 元数据偏好：封面来源 + 图片格式 + 音质（进缓存键） + 通知栏序号显示。 */
    private data class CoverSettings(
        val mode: CoverDisplayMode,
        val singlePartUsesBvCover: Boolean,
        val imageFormat: ImageFormat,
        val audioQuality: Int,
        val showQueueNumber: Boolean,
    )

    /**
     * [audioQuality] 是**音质偏好**（决定这次要请求哪一档），不是缓存键。
     * 缓存键必须用「这一集实际用哪一档」，见 [cacheQualityFor] —— 两者经常不相等
     * （偏好 Hi-Res 但该集只有 192K 时会落到 192K）。
     */
    private fun buildItem(
        track: Track,
        queueIndex: Int? = null,
        imageFormat: ImageFormat = coverSettings.imageFormat,
        audioQuality: Int = coverSettings.audioQuality,
        cacheAudioQuality: Int = cacheQualityFor(track, audioQuality),
    ): MediaItem = playUrlPipeline.buildItem(
        track = track,
        imageFormat = imageFormat,
        audioQuality = cacheAudioQuality,
        queueIndex = queueIndex,
        coverDisplayMode = coverSettings.mode,
        singlePartUsesBvCover = coverSettings.singlePartUsesBvCover,
        showQueueNumber = coverSettings.showQueueNumber,
    )

    /**
     * 缓存键第三段：这一集**实际会用的档位**。
     *
     * 用偏好直接当键是错的：偏好 Hi-Res 但该集只有 192K/杜比时，不同真实档会撞在同一个键上，
     * 换档复用上一档字节 → 播放器按新格式解析旧 MP4 直接 EOF。
     *
     * 现在改成离线算：登记过「这一集有哪几档」就用 `pickAudio` 语义算出 Q，与解析结果必然一致；
     * 从没播过这一集时 `cacheCodeFor` 返回 null，退回偏好占位——它本来就没有缓存字节，
     * 必然要解析，解析后档位 + 可用档列表一起入档，下次就走精确路径。
     */
    private fun cacheQualityFor(track: Track, prefer: Int): Int =
        AudioBitrateRegistry.cacheCodeFor(track.bvid, track.cid, prefer) ?: prefer

    /**
     * 只改当前 MediaItem 的封面与标题元数据，保留原 URI、缓存键和播放位置。
     * 「显示序号」开关也走这里：标题随开关实时更新，不用重建整个队列。
     */
    private fun refreshNotificationArtwork(settings: CoverSettings) {
        lastCoverSettings = settings
        coverSettings = settings
        val count = transport.mediaItemCount
        if (count == 0 || count != queue.size) return
        val current = _state.value.currentTrack ?: return
        val currentTransportIndex = toTransportIndex(currentIndex)
        if (currentTransportIndex !in 0 until count || currentIndex !in queue.indices) return
        var replaced = false
        for (i in 0 until count) {
            // i 是 transport（来源顺序）下标；标题序号与高亮都要按逻辑队列口径
            val logicalIndex = toLogicalIndex(i)
            val track = if (i == currentTransportIndex) current else queue.getOrNull(logicalIndex) ?: continue
            val item = runCatching { transport.getMediaItemAt(i) }.getOrNull() ?: continue
            val artworkUri = artwork.artwork(
                track.playbackCover(settings.mode, settings.singlePartUsesBvCover),
                settings.imageFormat,
            )
            val title = if (logicalIndex in queue.indices) {
                track.queueLabel(logicalIndex, settings.showQueueNumber)
            } else {
                track.episodeLabel()
            }
            if (item.mediaMetadata.artworkUri == artworkUri && item.mediaMetadata.title == title) continue
            val metadata = item.mediaMetadata.buildUpon()
                .setArtworkUri(artworkUri)
                .setTitle(title)
                .build()
            runCatching { transport.replaceMediaItem(i, item.buildUpon().setMediaMetadata(metadata).build()) }
            replaced = true
        }
        if (replaced) positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
    }

    /** 恢复上次播放的队列与进度到 UI 状态，暂停态；损坏/空队列时静默忽略 */
    suspend fun restoreLastPlayback() {
        val r = queueManager.restore() ?: return
        val track = r.queue.getOrNull(r.index) ?: return
        _state.update {
            it.copy(
                queue = r.queue,
                currentIndex = r.index,
                currentTrack = track,
                sourceTitle = r.sourceTitle,
                sourceFolderId = r.sourceFolderId,
                playOrder = r.playOrder,
                playbackMode = r.playbackMode,
                shuffleEnabled = r.shuffleEnabled,
                positionMs = r.positionMs,
                durationMs = track.durationMs,
                isPlaying = false,
                speed = r.speed,
                repeatMode = r.repeatMode
            )
        }
        randomMode = prefs.randomPlayMode.first()
        applyShuffleToTransport()
    }

    private fun persistPosition(pos: Long) {
        if (queue.isEmpty()) return
        effectiveScope().launch { prefs.setLastPosition(pos.coerceAtLeast(0L)) }
    }

    // ── 位置对表：字幕/进度只认播放器，不认可能被冻结过的缓存 ──

    /**
     * 把 UI 位置对表到播放器当前值。暂停/缓冲/播放都适用：
     * [PlayerHandle.isPlaying] 在缓冲、offload 出声、焦点抑制时不可靠，不能拿它当门槛。
     *
     * 未 prepare（冷启动仅恢复队列）、加载中、刚 seek/play 的抑制窗口内不采样，
     * 避免把 0 或旧值写回 UI。
     */
    internal fun syncPositionFromPlayer(force: Boolean = false): Long {
        if (transport.mediaItemCount == 0) return _state.value.positionMs
        return applyPositionFromPlayer(transport.currentPosition, force)
    }

    private fun applyPositionFromPlayer(p: Long, force: Boolean = false): Long {
        val s = _state.value
        if (s.currentTrack == null || s.isLoading) return s.positionMs
        if (transport.mediaItemCount == 0) return s.positionMs
        if (!force && clock() < positionSyncGraceUntilMs) return s.positionMs
        if (p < 0L || abs(p - s.positionMs) < POSITION_SYNC_EPS_MS) return s.positionMs
        notePositionRollback(s.positionMs, p, force)
        _state.update { it.copy(positionMs = p) }
        return p
    }

    /**
     * 诊断用（扫光回退取证）：记录位置源自发回拨。只收
     * [POSITION_SYNC_EPS_MS, ROLLBACK_REPORT_MAX_MS] 窗口：200ms 以下到不了 UI；
     * 1500ms 以上一定是真 seek/回卷（用户手势或单曲循环），不是音频时钟修正，不掺进数据。
     * force 对表（seek/play 后 transport 未跟上）和抑制窗口内的不算——那是用户动作相邻的旧值。
     * 提示条 10s 节流（蓝牙抖动密集时不刷屏），计数照累，log 每条都记方便事后对时间。
     */
    private fun notePositionRollback(fromMs: Long, toMs: Long, force: Boolean) {
        val gap = fromMs - toMs
        if (gap < POSITION_SYNC_EPS_MS || gap > ROLLBACK_REPORT_MAX_MS) return
        if (force) return
        if (clock() < positionSyncGraceUntilMs) return
        rollbackCount++
        Log.i(
            "TingBiliAudio",
            "posRollback: ${fromMs}->${toMs} gap=${gap} count=${rollbackCount} " +
                "offload=${AudioPipelineMonitor.offloadEverActive.value} " +
                "underruns=${AudioPipelineMonitor.audioUnderruns.value}",
        )
        val now = clock()
        if (now - lastRollbackNoticeAtMs < ROLLBACK_NOTICE_THROTTLE_MS) return
        lastRollbackNoticeAtMs = now
        _rollbackNotices.tryEmit(PositionRollback(fromMs, toMs, gap, rollbackCount))
    }

    /** 冷却判定：0 表示本次进程还没 realign 过，不算冷却中。 */
    private fun realignCoolingDown(): Boolean =
        lastRealignAtMs != 0L && clock() - lastRealignAtMs < REALIGN_COOLDOWN_MS

    /**
     * UI 回到可见（解锁/回前台）：深度睡眠后唯一可靠的恢复点。
     *
     * 1. 先校正章节索引——夜间自动切章时进程可能被冻，transition 事件会晚到甚至丢；
     * 2. 再以播放器为准对表位置（字幕行号完全由它决定）；
     * 3. 仅当「确实深度睡过 + 正在播 + DSP 接管 + 有断流/失步证据」时同位置 seek，
     *    让 AudioTrack 重建、播放头重新向 HAL 取值。暂停态绝不 seek（起播本来就从播放器位置续）。
     */
    fun onUiVisible() {
        reconcileMediaItem()
        // 兜底：协程倒计时可能整夜没跑（Doze/冻结），回前台按墙钟把睡眠定时追平，
        // 避免"已经过点却还在播，解锁瞬间才归零"
        sleepTimer.syncDeadline()
        val beforeSync = _state.value.positionMs
        val sleptMs = consumeDeepSleepDelta()
        val underrunDelta = consumeUnderrunDelta()
        syncPositionFromPlayer()
        if (sleptMs < REALIGN_DEEP_SLEEP_MS) return
        if (!transport.isPlaying) return
        if (!AudioPipelineMonitor.offloadEverActive.value) return
        if (realignCoolingDown()) return
        val pos = _state.value.positionMs
        val mismatch = abs(pos - beforeSync)
        // 证据不足（这次睡眠期间没断流、状态与播放器也没差）就别制造断音
        if (mismatch < REALIGN_MISMATCH_MS && underrunDelta == 0L) return
        realignTo(pos, "on visible slept=${sleptMs}ms mismatch=${mismatch}ms underruns=$underrunDelta")
    }

    /** 本次可见与上次可见之间新增的 underrun 次数（断流硬证据）。 */
    private fun consumeUnderrunDelta(): Long {
        val now = AudioPipelineMonitor.audioUnderruns.value
        val prev = lastVisibleUnderruns
        lastVisibleUnderruns = now
        return if (prev < 0L) 0L else (now - prev).coerceAtLeast(0L)
    }

    /** 深度睡眠增量（本次调用与上次之间的真实睡眠时长），首次调用只建基线。 */
    private fun consumeDeepSleepDelta(): Long {
        val now = deepSleepClock()
        val prev = lastDeepSleepMs
        lastDeepSleepMs = now
        return if (prev < 0L) 0L else (now - prev).coerceAtLeast(0L)
    }

    /**
     * 以 transport 的当前项为准校正 UI 队列下标。
     * 夜间自动切章 + 进程冻结时，UI 可能还停在上一条，字幕随后会错章。
     */
    private fun reconcileMediaItem() {
        val q = queue
        // 起播准备中 state 是乐观值，transport 还没跟上，别反向覆盖
        if (q.isEmpty() || _state.value.isLoading || transport.mediaItemCount == 0) return
        val transportIndex = transport.currentMediaItemIndex
        if (transportIndex !in q.indices) return
        val idx = toLogicalIndex(transportIndex)
        if (idx !in q.indices) return
        val s = _state.value
        if (idx != s.currentIndex) {
            queueManager.moveCurrentTo(idx)
        }
        if (idx != _state.value.currentIndex || _state.value.currentTrack?.queueKey() != q[idx].queueKey()) {
            _state.update { it.copy(currentIndex = idx, currentTrack = q[idx], durationMs = q[idx].durationMs) }
        }
    }

    /** 同位置 seek：AudioSink flush + AudioTrack 重建，让播放头重新向 HAL 取值。 */
    private fun realignTo(pos: Long, reason: String) {
        lastRealignAtMs = clock()
        Log.i(
            "TingBiliAudio",
            "realign($reason): pos=$pos underruns=${AudioPipelineMonitor.audioUnderruns.value}"
        )
        transport.seekTo(pos)
        positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
        _state.update { it.copy(positionMs = pos) }
    }



    /** 队列刷新结果：给 Toast 文案用（added>0 报新增，否则报已是最新/已更新） */
    data class QueueRefreshResult(val added: Int, val removed: Int, val updated: Int)

    /**
     * 播放页“刷新当前内容”：B 站侧分 P 增减/改名后，不断播把队列对齐到最新。
     *
     * - 新增：解析 playurl 后插到新顺序对应位置（解析失败的跳过）。
     * - 删除：只删非在播项；在播的分 P 被删则原位保留（拍板语义），播完再消失。
     * - 改名/封面/时长：非在播项原位 replace；在播项只更新 UI 态（transport 里的还连着旧元数据，
     *   uri 没变不断播，下一切歌自然对齐）。
     * - transport 与 queue 对不上（理论上不会）时只更新 UI、不碰 transport，绝不崩。
     * - 与 play() 互斥（同一把锁），空新列表直接忽略。
     */
    suspend fun refreshQueue(
        newTracks: List<Track>,
        sourceTitle: String?,
        /** 队列来源收藏夹；BV 手动刷新等换了来源的场景传 null（默认清空跟随） */
        sourceFolderId: Long? = null,
    ): QueueRefreshResult =
        playMutex.withLock {
            if (newTracks.isEmpty()) return QueueRefreshResult(0, 0, 0)
            val title = sourceTitle?.takeIf { it.isNotBlank() }
            // 当前列表是倒序时，新内容也要按倒序参与落库；transport 侧始终按来源顺序对齐
            val ordered = newTracks.asLogicalOrder()
            val old = queue
            if (old.isEmpty() || currentIndex !in old.indices) {
                // 无有效队列：收下新列表等用户点（本来也没在播，不碰 transport）
                queueManager.adoptTracks(ordered, title, sourceFolderId)
                _state.update {
                    it.copy(
                        queue = ordered,
                        currentIndex = -1,
                        currentTrack = null,
                        sourceTitle = title,
                        sourceFolderId = sourceFolderId,
                    )
                }
                return QueueRefreshResult(0, 0, 0)
            }
            // 增量手术在 transport 的下标空间做：plan.base/final/deletions 都是来源顺序
            val plan = QueueRefreshPlanner.compute(
                old.asTransportOrder(),
                toTransportIndex(currentIndex),
                ordered.asTransportOrder(),
            )
            val transportOk = try {
                transport.mediaItemCount == old.size
            } catch (_: Exception) {
                false
            }
            var added = 0
            if (transportOk) {
                // 删：倒序，只动非在播；删到当前下标之前的要同步挪 cur
                plan.deletions.forEach { i ->
                    try {
                        transport.removeMediaItem(i)
                    } catch (_: Exception) {
                    }
                }
                // 增/改：按最终顺序走一遍（B 站分 P 只增删不重排，走位必然对齐；
                // 万一重排，对不上就停手：UI 照新，transport 不再动，绝不插出重复项）
                val imageFormat = prefs.imageFormat.first()
                val audioQuality = prefs.audioQuality.first()
                added = spliceTransport(plan, imageFormat, audioQuality, queueReversed)
            }
            // 队列真相唯一在 QueueManager（同步经 listener）：transport 计划换回展示顺序
            queueManager.applyRefresh(
                plan.final.asLogicalOrder(),
                if (queueReversed) plan.final.lastIndex - plan.playingFinalIdx else plan.playingFinalIdx,
                title,
                sourceFolderId,
            )
            return QueueRefreshResult(
                if (transportOk) added else plan.addedIfNoTransport,
                plan.removed,
                plan.updated,
            )
        }


    /**
     * transport 不断播手术：按最终顺序走一遍，base 对齐则原位 replace 元数据
     * （在播项不动，换 uri 会打断当前播放），新增项插空，返回实际插入数。
     * 重排（某项在 base 里但位置对不上）直接停手：UI 照新，transport 不再动。
     */
    private fun spliceTransport(
        plan: RefreshPlan,
        imageFormat: ImageFormat,
        audioQuality: Int,
        reversed: Boolean,
    ): Int {
        val expected = plan.base.toMutableList()
        var playIdx = plan.playingTransportIdx
        var added = 0
        for ((i, item) in plan.final.withIndex()) {
            // i 是 transport（来源顺序）下标；通知标题的序号要按展示顺序给
            val labelIndex = if (reversed) plan.final.lastIndex - i else i
            val m = expected.getOrNull(i)
            if (m != null && m.queueKey() == item.queueKey()) {
                if (i != playIdx) {
                    // 标题带队列序号：前面增删会导致后面序号移位，非在播项一律按新下标重写；
                    // 在播项不动（换 uri 会打断当前播放），它的通知标题最多滞后到切歌。
                    // 元数据变了但直链要等真正开播才解析，直接换惰性 item 即可
                    try {
                        transport.replaceMediaItem(i, buildItem(item, labelIndex, imageFormat, audioQuality))
                    } catch (_: Exception) {
                    }
                }
                continue
            }
            if (expected.any { it.queueKey() == item.queueKey() }) break // 重排：停手保平安
            try {
                transport.addMediaItem(i, buildItem(item, labelIndex, imageFormat, audioQuality))
            } catch (_: Exception) {
                continue
            }
            expected.add(i, item)
            if (i <= playIdx) playIdx++
            added++
        }
        return added
    }

    /**
     * 收藏夹内容变化后把播放列表对齐到夹内最新内容（不断播）。
     *
     * - 只在当前队列来源就是 [folderId] 时生效；其它来源（搜索/历史/BV 分 P）不受影响。
     * - 增删/改名：复用 [refreshQueue] 的增量 splice，正在播的 P 不断。
     * - 拖拽排序：transport 的旧顺序已经错了，按最终顺序重建播放列表并回到原进度。
     * - 整夹被清空/删除：按 Media3 规范（删掉在播项且没有后继 → ended）停止播放并清空队列；
     *   停之前先落一次历史，重新收藏后还能续播。
     * - 只删在播的这一集、夹里还有别的：不打断当前声音，播完继续放剩下的。
     *
     * @return 是否真的改动了队列
     */
    suspend fun syncFolderQueue(
        folderId: Long,
        newTracks: List<Track>,
        folderName: String?,
    ): Boolean {
        if (queueManager.sourceFolderId != folderId) return false
        val old = queue
        if (currentIndex !in old.indices) return false
        val title = folderName?.takeIf { it.isNotBlank() } ?: _state.value.sourceTitle
        // 当前列表倒序时，收藏夹的新内容也按倒序落库
        val ordered = newTracks.asLogicalOrder()
        if (old.size == ordered.size && old.zip(ordered).all { (a, b) -> a == b }) {
            // 内容/顺序没变，只有夹名可能改了：只更新来源名，不动 transport
            if (title != _state.value.sourceTitle) {
                queueManager.applyRefresh(old, currentIndex, title, folderId)
            }
            return false
        }
        if (newTracks.isEmpty()) {
            playMutex.withLock {
                // 等待锁期间来源/队列可能已被别的 play 换掉
                if (queueManager.sourceFolderId != folderId) return false
                stopAndClearQueue()
            }
            return true
        }
        // 计划按 transport（来源顺序）下标算，最终再换回展示顺序应用
        val plan = QueueRefreshPlanner.compute(
            old.asTransportOrder(),
            toTransportIndex(currentIndex),
            ordered.asTransportOrder(),
        )
        val baseKeys = plan.base.map { it.queueKey() }
        val finalSurvivorKeys = plan.final.map { it.queueKey() }.filter { it in baseKeys }
        val reordered = finalSurvivorKeys != baseKeys
        if (!reordered) {
            refreshQueue(newTracks, title, folderId)
            return true
        }
        // 重排：transport 里的旧顺序已经和收藏夹对不上了，按来源顺序重建
        playMutex.withLock {
            // 等待锁期间来源/队列可能已被别的 play 换掉：放弃这次，等下一次夹变更再对齐
            if (queueManager.sourceFolderId != folderId || queue != old) return false
            val pos = _state.value.positionMs
            val wasPlaying = _state.value.isPlaying
            val imageFormat = prefs.imageFormat.first()
            val audioQuality = prefs.audioQuality.first()
            queueManager.applyRefresh(
                plan.final.asLogicalOrder(),
                if (queueReversed) plan.final.lastIndex - plan.playingFinalIdx else plan.playingFinalIdx,
                title,
                folderId,
            )
            _state.update { it.copy(isPlaying = wasPlaying, positionMs = pos) }
            try {
                transport.setMediaItems(
                    plan.final.mapIndexed { i, track ->
                        val labelIndex = if (queueReversed) plan.final.lastIndex - i else i
                        buildItem(track, labelIndex, imageFormat, audioQuality)
                    },
                    plan.playingFinalIdx,
                    pos,
                )
                transport.prepare()
                if (wasPlaying) transport.play()
            } catch (e: Exception) {
                // 重建失败只影响 transport，队列真相已在 QueueManager；下次起播自然对齐
                Log.w("TingBiliPlay", "syncFolderQueue rebuild transport failed", e)
            }
        }
        return true
    }

    /**
     * 来源夹被清空/删除：先落历史，再停声、清 transport 与队列。
     * 队列无剩余项时进入 ended（Media3 对「删掉在播项且无后继」的规范行为）。
     */
    private suspend fun stopAndClearQueue() {
        runCatching { historyTracker.flush() }
        transport.pause()
        try {
            transport.setMediaItems(emptyList(), 0, 0L)
        } catch (e: Exception) {
            Log.w("TingBiliPlay", "clear transport failed", e)
        }
        queueManager.clearQueue()
        _state.update {
            it.copy(
                queue = emptyList(),
                currentIndex = -1,
                currentTrack = null,
                sourceTitle = null,
                sourceFolderId = null,
                playOrder = PlayOrder.FORWARD,
                playbackMode = PlaybackMode.SEQUENTIAL,
                shuffleEnabled = false,
                isPlaying = false,
                isLoading = false,
                positionMs = 0L,
                bufferedPositionMs = 0L,
                durationMs = 0L,
                errorMessage = null,
            )
        }
    }

    /**
     * 切换当前播放列表的正/倒序：只反转这条队列，当前在播项与进度保持不变。
     * transport 始终按来源顺序装载，这里只换队列口径与下标映射，**不重建播放源**，声音零中断。
     * 收藏夹/BV 的来源顺序不受影响。
     */
    suspend fun setPlayOrder(order: PlayOrder) = playMutex.withLock {
        if (order == queueManager.playOrder) return@withLock
        syncPositionFromPlayer(force = true)
        queueManager.setPlayOrder(order)
    }

    /** 互斥播放模式（顺序/随机/单曲循环），只属于这条队列。 */
    suspend fun setPlaybackMode(mode: PlaybackMode) = playMutex.withLock {
        randomMode = prefs.randomPlayMode.first()
        queueManager.setPlaybackMode(mode)
        if (mode == PlaybackMode.SHUFFLE && randomMode == RandomPlayMode.SHUFFLE) {
            // 洗牌顺序 App 自持并落盘：当前项恒为第一位，恢复后沿同一套顺序接着播
            queueManager.setShuffleOrder(buildShuffleOrder(queue.size, currentIndex))
        }
        applyShuffleToTransport()
        // 模式属于这个播单：不等 10s 节流立刻刷历史，改完就杀进程也不会丢
        historyTracker.flush()
    }

    /** 兼容旧的随机开关入口（测试/历史调用）：等价于切到或切出随机模式。 */
    suspend fun setShuffleEnabled(enabled: Boolean) =
        setPlaybackMode(if (enabled) PlaybackMode.SHUFFLE else PlaybackMode.SEQUENTIAL)

    /**
     * 本轮有效的洗牌顺序（queue 下标排列）；空/损坏 = 需要开新一轮。
     * 刷新/反转/换队列后 QueueManager 会清空或重映射，这里只做最后一道校验。
     */
    private fun validShuffleOrder(): List<Int> {
        val q = queue
        val o = queueManager.shuffleOrder
        if (o.size != q.size || o.toSet() != q.indices.toSet()) return emptyList()
        return o
    }

    /**
     * Fisher-Yates 洗牌：startIdx 恒为第一位（当前播的不跳走）；
     * randomStart 则起点也随机且不等于 startIdx（换轮用，保证真的“换一批”）。
     */
    private fun buildShuffleOrder(size: Int, startIdx: Int, randomStart: Boolean = false): List<Int> {
        if (size <= 0) return emptyList()
        val safeStart = startIdx.coerceIn(0, size - 1)
        val rest = (0 until size).filter { it != safeStart }.shuffled()
        if (!randomStart || rest.isEmpty()) return listOf(safeStart) + rest
        val start = rest.random()
        return listOf(start) + (listOf(safeStart) + rest.filter { it != start }).shuffled()
    }

    /**
     * 章节列表点某一集：在当前 transport 上跳，不重建队列、不改顺序。
     * 例外：洗牌模式下手动点选**另一集**时，以该集为起点重洗剩余顺序并重建 transport，
     * 用户预期「点一首新歌、从它开始换一批顺序」；重播当前集不重洗。
     */
    fun playAt(index: Int, manual: Boolean = true) {
        if (index !in queue.indices) return
        if (manual) resetRestoreState()
        // 重试即清旧错：成功靠播放事件续上，失败由错误链重写，避免"恢复正常了还一直显示"
        _state.update { it.copy(errorMessage = null) }
        val reshuffleOnPick = manual &&
            queueManager.shuffleEnabled &&
            randomMode == RandomPlayMode.SHUFFLE &&
            index != currentIndex &&
            transport.mediaItemCount == queue.size
        if (!reshuffleOnPick && transport.mediaItemCount == queue.size) {
            transport.seekTo(toTransportIndex(index), 0L)
            transport.play()
            return
        }
        effectiveScope().launch {
            playMutex.withLock {
                if (reshuffleOnPick) {
                    // 所点为新起点，剩余重洗并落盘（恢复后沿这套顺序走）
                    queueManager.setShuffleOrder(buildShuffleOrder(queue.size, index))
                }
                rebuildTransport(index, 0L, startPlaying = true)
            }
        }
    }

    /**
     * 根据当前队列/顺序/随机开关，把 transport 的 shuffle/repeat 状态对齐。
     *
     * shuffle 恒关：顺序由 App 自持（QueueManager.shuffleOrder + 落盘），transport
     * 永远按逻辑顺序放。之前曾打开 Exo 洗牌，但 MediaController 拿不到 Exo 内部牌序，
     * 杀进程恢复只能重洗，“每轮每集一次”保证不了。
     */
    private suspend fun applyShuffleToTransport() {
        transport.shuffleModeEnabled = false
        val mode = queueManager.playbackMode
        val loop = prefs.loopAfterListEnd.first()
        transport.repeatMode = when {
            // 单曲循环与随机互斥：选它时随机已关闭
            mode == PlaybackMode.REPEAT_ONE -> Player.REPEAT_MODE_ONE
            // 纯随机需要「永远有下一首」，优先级高于全局循环开关（开关在纯随机下不生效）
            mode == PlaybackMode.SHUFFLE && randomMode == RandomPlayMode.PURE_RANDOM -> Player.REPEAT_MODE_ALL
            loop -> Player.REPEAT_MODE_ALL
            else -> Player.REPEAT_MODE_OFF
        }
        _state.update {
            it.copy(
                repeatMode = transport.repeatMode,
                playbackMode = mode,
                shuffleEnabled = queueManager.shuffleEnabled,
            )
        }
    }

    /**
     * 重建 transport：始终按来源顺序装载，startIndex 是展示队列的逻辑下标。
     * 用于冷恢复、洗牌重开一轮、transport 与队列对不上等场景；切正/倒序不走这里。
     */
    private suspend fun rebuildTransport(
        startIndex: Int = currentIndex,
        startPositionMs: Long = _state.value.positionMs,
        startPlaying: Boolean = _state.value.isPlaying,
    ) {
        val q = queue
        if (q.isEmpty()) return
        // 不手动拉起前台服务：awaitReady 内部 connect() 会绑定并创建 Service；
        // Media3 在真正开始播放时才 startForeground，提前起服务会让「5s 内没 startForeground」变成被杀的理由（G-12）。
        if (!transport.awaitReady()) return
        val safe = startIndex.coerceIn(0, q.lastIndex)
        val pos = startPositionMs.coerceIn(
            0L,
            q[safe].durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE,
        )
        randomMode = prefs.randomPlayMode.first()
        val imageFormat = prefs.imageFormat.first()
        val audioQuality = prefs.audioQuality.first()
        val base = q.asTransportOrder()
        transport.setMediaItems(
            base.mapIndexed { i, track ->
                buildItem(track, toLogicalIndex(i), imageFormat, audioQuality)
            },
            toTransportIndex(safe),
            pos,
        )
        applyShuffleToTransport()
        val speed = _state.value.speed
        if (speed != 1f) transport.setPlaybackSpeed(speed)
        transport.prepare()
        if (startPlaying) transport.play()
        attachPlayerListener()
        historyTracker.start(clock())
        eventHandler.resetRetry()
        positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
        queueManager.moveCurrentTo(safe)
        _state.update {
            it.copy(
                currentIndex = safe,
                currentTrack = q[safe],
                positionMs = pos,
                bufferedPositionMs = 0L,
                durationMs = q[safe].durationMs,
                isPlaying = startPlaying,
            )
        }
    }

    /** 纯随机：从当前列表随机取一首（可重复），手动/自动切歌都走这里。 */
    private fun jumpToRandom(excludeCurrent: Boolean) {
        val q = queue
        if (q.isEmpty()) return
        val candidates = q.indices.filter { !excludeCurrent || it != currentIndex }
        if (candidates.isEmpty()) return
        val target = candidates.random()
        if (transport.mediaItemCount == q.size) {
            transport.seekTo(toTransportIndex(target), 0L)
            transport.play()
        } else {
            effectiveScope().launch {
                playMutex.withLock { rebuildTransport(target, 0L, startPlaying = true) }
            }
        }
    }

    /**
     * 洗牌开新一轮：整套顺序重洗（起点随机且不等于当前），落盘后从新起点接着播。
     * 只在整轮播完/顺序损坏时发生，频率低；单集队列则回到当前。
     */
    private fun startNewShuffleRound() {
        val q = queue
        if (q.isEmpty()) return
        effectiveScope().launch {
            playMutex.withLock {
                if (queue.isEmpty()) return@withLock
                queueManager.setShuffleOrder(
                    buildShuffleOrder(queue.size, currentIndex, randomStart = true)
                )
                val target = queueManager.shuffleOrder.firstOrNull() ?: currentIndex
                rebuildTransport(target, 0L, startPlaying = true)
            }
        }
    }

    /**
     * Play queue starting at [index]. Builds MediaItems via PlayUrlResolver (audio-only),
     * calls transport.setMediaItems, prepare, play. Launches history save throttle 1s.
     * 加载期间 isLoading=true 且互斥，防止重复点击。
     */
    suspend fun play(
        tracks: List<Track>,
        index: Int,
        sourceTitle: String? = null,
        startPositionMs: Long? = null,
        /** 队列来源收藏夹 id：非空时队列会跟随该夹实时同步（[syncFolderQueue]） */
        sourceFolderId: Long? = null,
        /** 兜底播放模式：目标列表已有历史行时以历史行模式为准，查不到才用它（历史页恢复用） */
        playbackMode: PlaybackMode? = null,
    ) {
        if (tracks.isEmpty()) return
        // 防重入：正在加载时忽略新的播放请求
        if (!playMutex.tryLock()) return
        resetRestoreState()
        // 旧状态留作失败回滚：解析失败时不能让界面停在「新标题 + 旧声音/旧进度」
        var previous: PlaybackState? = null
        var wasPlaying = false
        try {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            // 不手动拉起前台服务（同 rebuildTransport）：awaitReady 内部 connect() 会创建 Service。
            // 冷启动时 MediaController 可能还没连上：这期间 setMediaItems 会被静默丢弃，
            // 表现就是「切了歌还在放上一集」。先等连接就绪，超时直接失败，不制造混合态。
            if (!transport.awaitReady()) {
                _state.update { it.copy(isLoading = false, errorMessage = "播放服务未就绪，请重试") }
                return
            }
            val safeIndex = index.coerceIn(0, tracks.lastIndex)

            // 解析直链要几秒，先把旧声停掉：否则界面已换成新曲目，耳朵里还是上一集。
            wasPlaying = transport.isPlaying
            if (wasPlaying) pause()
            previous = _state.value

            // 先改队列来源再乐观更新：后面解析 cid / 读图片格式会挂起，
            // 期间历史 tick 若看到“新曲目 + 旧收藏夹”会把新曲写成旧来源。
            val resolvedSourceTitle = sourceTitle?.takeIf { it.isNotBlank() }
            queueManager.setSource(resolvedSourceTitle, sourceFolderId)
            // 播放模式与续播位置都要在 setMediaItems 之前按目标列表定死：
            // - 模式：优先目标列表自己的历史行，查不到才用兜底模式；
            // - 位置：作为 setMediaItems 的初始位置交给播放器。缓冲中再 seek 大位置可能被丢弃
            //   （真机实测 1:11:45 续播丢失、小位置正常），且 setMediaItems 触发的 transition
            //   若在事后 seek 之前先把 0 刷进历史行，事后查到的也会是 0。
            val startTrack0 = tracks[safeIndex]
            val startHistory = sourceHistoryFor(startTrack0, sourceFolderId)
            val resolvedPlaybackMode = startHistory?.let { PlaybackMode.fromCode(it.playbackMode) }
                ?: playbackMode ?: PlaybackMode.SEQUENTIAL
            val capturedStartPositionMs = when {
                startPositionMs != null -> startPositionMs
                startHistory != null && startHistory.bvid == startTrack0.bvid && startHistory.cid == startTrack0.cid ->
                    startHistory.positionMs
                startTrack0.cid != 0L -> latestHistoryPositionMs(startTrack0)
                else -> 0L // cid=0 的搜索轨解析出真实分P后再兜底 seek（见起播后）
            }

            // 乐观更新：URL 逐个解析很慢，先让播放页/mini-player 立刻显示队列归属。
            // 进度与时长一并换成新曲目的，避免「新标题配旧进度」。
            _state.update {
                it.copy(
                    queue = tracks,
                    currentIndex = safeIndex,
                    currentTrack = tracks.getOrNull(safeIndex),
                    sourceTitle = resolvedSourceTitle,
                    sourceFolderId = sourceFolderId,
                    playOrder = PlayOrder.FORWARD,
                    playbackMode = resolvedPlaybackMode,
                    shuffleEnabled = resolvedPlaybackMode == PlaybackMode.SHUFFLE,
                    isPlaying = false,
                    positionMs = capturedStartPositionMs.coerceAtLeast(0L)
                        .coerceAtMost(tracks[safeIndex].durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE),
                    bufferedPositionMs = 0L,
                    durationMs = tracks[safeIndex].durationMs,
                )
            }

            // 搜索结果不带 cid（cid=0），先用 view() 解析出真实分P
            val resolved = tracks.map { t -> if (t.cid == 0L) playUrlPipeline.resolveCid(t) else t }

            // 直链不再在这里批量解析：item 存惰性 URI，播到哪一集才解析哪一集。
            // 这样 67 P 的视频不会一起打接口触发风控，也能立刻起播。
            val imageFormat = prefs.imageFormat.first()
            val audioQuality = prefs.audioQuality.first()
            val startIndex = safeIndex
            val playableTracks = resolved
            val resolvedStartPosition = capturedStartPositionMs.coerceAtLeast(0L)
                .coerceAtMost(playableTracks[startIndex].durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)

            // 持久化队列与起点，供下次冷启动恢复（Room 单行原子快照 + DataStore 进度）
            queueManager.setActiveQueue(
                playableTracks,
                startIndex,
                resolvedSourceTitle,
                sourceFolderId,
                playOrder = PlayOrder.FORWARD,
                playbackMode = resolvedPlaybackMode,
            )
            randomMode = prefs.randomPlayMode.first()
            if (resolvedPlaybackMode == PlaybackMode.SHUFFLE && randomMode == RandomPlayMode.SHUFFLE) {
                // 恢复随机：以起播集为第一位重开一轮牌序（原牌序只属于上次的队列快照，不跨列表搬）
                queueManager.setShuffleOrder(buildShuffleOrder(playableTracks.size, startIndex))
            }
            persistPosition(resolvedStartPosition)
            // 先清 transport 旧随机状态，下面 applyShuffleToTransport 按恢复出的模式重设（含单曲循环）
            transport.shuffleModeEnabled = false
            transport.setMediaItems(
                playableTracks.mapIndexed { i, track ->
                    buildItem(track, i, imageFormat, audioQuality)
                },
                startIndex,
                resolvedStartPosition,
            )
            transport.prepare()
            transport.play()

            // Restore preferences: speed（经 AudioPipelinePolicy 判定本机能否变速；不支持时只在内存回退，
            // 盘上偏好保留，播到支持变速的格式会自动恢复）；repeat 由模式 + 全局开关统一推导。
            val speed = when (val r = audioPolicy.requestSpeed(prefs.speed.first())) {
                is AudioPipelinePolicy.SpeedResult.Applied -> r.speed
                is AudioPipelinePolicy.SpeedResult.UnsupportedByOffload -> r.actualSpeed
            }
            if (speed != 1f) transport.setPlaybackSpeed(speed)
            applyShuffleToTransport()

            _state.update {
                it.copy(
                    queue = playableTracks,
                    currentIndex = startIndex,
                    currentTrack = playableTracks[startIndex],
                    sourceTitle = resolvedSourceTitle,
                    sourceFolderId = sourceFolderId,
                    playOrder = PlayOrder.FORWARD,
                    playbackMode = resolvedPlaybackMode,
                    shuffleEnabled = resolvedPlaybackMode == PlaybackMode.SHUFFLE,
                    isPlaying = true,
                    isLoading = false,
                    positionMs = resolvedStartPosition,
                    bufferedPositionMs = 0L,
                    durationMs = playableTracks[startIndex].durationMs,
                    speed = speed,
                )
            }

            if (startPositionMs == null && resolvedStartPosition == 0L) {
                // 兜底 seek 只留给 cid=0 的搜索轨：起播前拿不到真实分P，setMediaItems 已从 0 起播，
                // 解析出 cid 后再按通例（优先当前来源、否则该分 P 最近一条）seek 过去。
                val startTrack = playableTracks[startIndex]
                val saved = savedHistoryFor(startTrack, sourceFolderId)
                if (saved != null && saved.positionMs > 0L) {
                    transport.seekTo(saved.positionMs)
                    _state.update { it.copy(positionMs = saved.positionMs) }
                    persistPosition(saved.positionMs)
                }
            }

            historyTracker.start(clock())
            attachPlayerListener()
            eventHandler.resetRetry()
            // 刚起播：位置以 startPosition/历史落点为准，抑制采样直到播放器跟上
            positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
        } catch (e: Exception) {
            revertToPrevious(previous, wasPlaying, e.message ?: "播放失败")
        } finally {
            // 确保加载态在异常或正常路径都收敛；若 play 已将 isLoading 置为 false 则保持
            if (_state.value.isLoading) {
                _state.update { it.copy(isLoading = false) }
            }
            if (playMutex.isLocked) playMutex.unlock()
        }
    }

    /**
     * 同集去重入口：点到的就是正在播的同一集时不重建队列。
     * - 正在播（含加载中）：直接返回 true，调用方只做页面跳转；
     * - 同一集但已暂停：resume() 原进度继续播，返回 true；
     * - 不同集：走 [play] 从头播，返回 false。
     * 同集判断 = bvid:cid 相同【且】队列来源相同（cid==0 的未解析 track 走 play 正常流程）。
     * 只比曲目会把「夹里点同一集」吞成原 BV 队列的续播，来源/模式跟着错（夹行随机、BV 行顺序时尤甚）。
     * 来源一致的同集才忽略 [startPositionMs]（保持现进度）；来源不同则转调 play——
     * 当前集暂停中以现内存位置为显式起点（同集切换不回拨），正在播则按新列表自己的历史行恢复。
     * @return true=同集已处理（无需再 play）；false=已转调 play 起播新集。
     */
    suspend fun playOrResume(
        tracks: List<Track>,
        index: Int,
        sourceTitle: String? = null,
        startPositionMs: Long? = null,
        sourceFolderId: Long? = null,
        playbackMode: PlaybackMode? = null,
    ): Boolean {
        if (tracks.isEmpty()) return true
        val safeIndex = index.coerceIn(0, tracks.lastIndex)
        val target = tracks.getOrNull(safeIndex) ?: return true
        if (target.cid != 0L) {
            val s = _state.value
            val cur = s.currentTrack
            if (cur != null && cur.bvid == target.bvid && cur.cid == target.cid) {
                if (s.sourceFolderId == sourceFolderId) {
                    if (!s.isPlaying && !s.isLoading) resume()
                    return true
                }
                // 来源不同：走正常起播换队列。暂停在同一集时保留现进度（显式起点），
                // 避免 play() 按新列表历史行把位置拨回旧值；正在播则不在此传参，按新列表行恢复。
                val keepPositionMs = if (!s.isPlaying && !s.isLoading) s.positionMs else null
                play(tracks, index, sourceTitle, startPositionMs ?: keepPositionMs, sourceFolderId, playbackMode)
                return false
            }
        }
        play(tracks, index, sourceTitle, startPositionMs, sourceFolderId, playbackMode)
        return false
    }

    /**
     * 目标来源（收藏夹/BV）的历史行，起播模式与续播位置的共同来源（必须在 setMediaItems 之前读）。
     * 模式是列表的、与这一集是不是行里记的那一集无关；位置则只在行里记的就是这一集时才用（见 play）。
     */
    private suspend fun sourceHistoryFor(track: Track, sourceFolderId: Long?): HistoryEntity? = try {
        if (sourceFolderId != null) {
            historyDao.getSource(HistoryEntity.SOURCE_FOLDER, sourceFolderId.toString())
        } else {
            historyDao.getSource(HistoryEntity.SOURCE_BV, track.bvid)
        }
    } catch (_: Exception) {
        null
    }

    /** 该分 P 跨来源最近一条历史的位置（起播前捕获的续播兜底口径）；没有记 0。 */
    private suspend fun latestHistoryPositionMs(track: Track): Long = try {
        historyDao.getLatestForTrack(track.bvid, track.cid)?.positionMs ?: 0L
    } catch (_: Exception) {
        0L
    }

    /**
     * 起播时的续播位置：
     * 1. 优先当前来源（收藏夹/BV）且就是这一集的记录；
     * 2. 否则取该分 P 跨来源最近一条（同一集从别处听过也能续上）。
     */
    private suspend fun savedHistoryFor(
        track: Track,
        sourceFolderId: Long?,
    ): HistoryEntity? {
        val source = try {
            if (sourceFolderId != null) {
                historyDao.getSource(HistoryEntity.SOURCE_FOLDER, sourceFolderId.toString())
            } else {
                historyDao.getSource(HistoryEntity.SOURCE_BV, track.bvid)
            }
        } catch (_: Exception) {
            null
        }
        if (source != null && source.bvid == track.bvid && source.cid == track.cid) return source
        return try {
            historyDao.getLatestForTrack(track.bvid, track.cid)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 起播失败：回到上一首的界面态并恢复原播放。
     * 两样都必须还原——否则会留下「界面是新曲目、声音和进度还是上一集」的错位状态。
     */
    private fun revertToPrevious(previous: PlaybackState?, wasPlaying: Boolean, message: String) {
        if (previous == null) {
            _state.update { it.copy(isPlaying = false, isLoading = false, errorMessage = message) }
            return
        }
        // 起播前已经把 QueueManager 的来源改成新队列；回滚时一并对齐，避免历史写入错来源
        queueManager.setSource(previous.sourceTitle, previous.sourceFolderId)
        queueManager.setPlaybackMode(previous.playbackMode)
        _state.value = previous.copy(
            isLoading = false,
            isPlaying = wasPlaying,
            errorMessage = message,
        )
        if (wasPlaying) runCatching { transport.play() }
    }

    fun pause() {
        // 先对表再停：暂停落点必须以播放器为准。不能只看 isPlaying——
        // 缓冲/offload 出声时它为假，位置却已经走远，直接 stop 会把旧位置写进字幕与历史。
        // force：暂停是显式落点，必须接受播放器读数（抑制窗口只针对轮询采样）。
        syncPositionFromPlayer(force = true)
        transport.pause()
        _state.update { it.copy(isPlaying = false) }
        persistPosition(_state.value.positionMs)
        // 暂停即时刷一次历史：节流 10s 下，退出/切后台不再丢最后一段
        effectiveScope().launch { historyTracker.flush() }
    }

    fun startSleepTimer(seconds: Int, finishChapter: Boolean = false) {
        Log.i("TingBiliSleep", "start ${seconds}s finishChapter=$finishChapter at=${clock()}")
        sleepTimer.start(seconds, finishChapter)
    }

    /** 冷启动/进程重建后恢复定时：未来→继续倒计时；已过期→直接停或转尾；无落盘→忽略 */
    suspend fun restoreSleepTimer() = sleepTimer.restore()

    /**
     * 倒计时进行中改"到点后播完本章再停"开关。播完即停阶段关掉=整单取消
     *（否则关了开关定时还会停在章尾，不符合直觉）。
     */
    fun setSleepFinishChapter(v: Boolean) = sleepTimer.setFinishChapter(v)

    fun cancelSleepTimer() = sleepTimer.cancel()

    /** 系统闹钟到点（[SleepTimerAlarmReceiver]）：按墙钟 deadline 决定停还是补预约。 */
    fun onSleepAlarmFired() {
        Log.i("TingBiliSleep", "alarm fired at=${clock()} remain=${_state.value.sleepRemainSec}")
        sleepTimer.syncDeadline()
    }

    // currentKey 已收进 SleepTimer.Listener.chapter() 快照，此处不再需要

    fun resume() {
        // 起播前先对表：冷恢复分支拿的就是这个位置，宁可信播放器也不信被冻结过的缓存
        syncPositionFromPlayer()
        // 队列已恢复但 transport 尚未 prepare（冷启动后）：按当前顺序/随机状态重建并回原进度
        if (queue.isNotEmpty() && (transport.mediaItemCount == 0 || transport.currentMediaItemIndex !in queue.indices)) {
            val idx = currentIndex.coerceIn(0, queue.lastIndex)
            val pos = _state.value.positionMs
            effectiveScope().launch {
                playMutex.withLock { rebuildTransport(idx, pos, startPlaying = true) }
            }
            return
        }
        // 暂停态切换过音质：目标档已记、旧缓存已删，按新偏好重建当前集再播（不复用旧档）
        val track = _state.value.currentTrack
        val pending = track?.let { AudioBitrateRegistry.displayCodeOf(it.bvid, it.cid) }
        if (track != null && pending != null) {
            val idx = currentIndex
            if (idx in queue.indices) {
                val pos = _state.value.positionMs
                effectiveScope().launch {
                    playMutex.withLock {
                        runCatching { playUrlCache.delete("${track.bvid}:${track.cid}") }
                        rebuildTransport(idx, pos, startPlaying = true)
                    }
                }
                return
            }
        }
        transport.play()
        _state.update { it.copy(isPlaying = true) }
        positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
    }

    fun toggle() {
        if (transport.isPlaying) pause() else resume()
    }

    fun seekTo(positionMs: Long) {
        val target = positionMs.coerceIn(0L, transport.duration.coerceAtLeast(0L).let { if (it == 0L) Long.MAX_VALUE else it }.coerceAtLeast(0L))
        // coerce to valid range — if duration unknown (0), just clamp at 0..MAX
        val clamped = target.coerceAtLeast(0L)
        transport.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
        persistPosition(clamped)
        // seek 落点即时刷一次历史，进度页“上次听到”立刻对齐
        effectiveScope().launch { historyTracker.flush() }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    /**
     * Step seek respects config [PreferencesRepository.stepSec].
     * dir: +1 forward, -1 backward.
     */
    suspend fun seekStep(dir: Int) {
        val stepSec = prefs.stepSec.first()
        val cur = transport.currentPosition
        val dur = transport.duration
        val max = if (dur > 0L && dur != androidx.media3.common.C.TIME_UNSET) dur else Long.MAX_VALUE
        val target = (cur + dir * stepSec * 1000L).coerceIn(0L, max)
        transport.seekTo(target)
        _state.update { it.copy(positionMs = target) }
        positionSyncGraceUntilMs = clock() + POSITION_SYNC_GRACE_MS
        persistPosition(target)
    }

    /**
     * 倍速调整（用户主动请求）。流程见 `docs/PLAYBACK_STRATEGY.md` §4：
     * offload 接管时先经 [AudioPipelinePolicy] 判定本机能否变速（未知则真发一次 + 回读验证）。
     *
     * 持久化规则：**只有真正生效时才写盘**。本机不支持变速时保持 1.0x 并提示，
     * 但盘上的用户偏好（如 1.5x）保留——否则下次播放会莫名发现"倍速设置丢了"且永不恢复。
     *
     * @return true=已生效并记住了偏好；false=本机 DSP 不接受变速（已保持 1.0x，调用方提示）。
     */
    suspend fun setSpeed(speed: Float): Boolean {
        return when (val r = audioPolicy.requestSpeed(speed)) {
            is AudioPipelinePolicy.SpeedResult.Applied -> {
                prefs.setSpeed(r.speed)
                _state.update { it.copy(speed = r.speed, errorMessage = null) }
                true
            }
            is AudioPipelinePolicy.SpeedResult.UnsupportedByOffload -> {
                // 内存态回真实速度让 UI 与声音一致；**不写 prefs**，保留用户偏好
                _state.update { it.copy(speed = r.actualSpeed, errorMessage = null) }
                false
            }
        }
    }

    /**
     * 展示顺序的下一首/上一首：正/倒序都按当前队列下标 ±1（倒序已体现在队列本身），
     * transport 下标的镜像转换交给 [toTransportIndex]。到边界仅 repeat all 回卷。
     */
    private fun nextLogicalIndex(): Int? {
        val size = queue.size
        if (size == 0) return null
        val next = currentIndex + 1
        if (next in 0 until size) return next
        return if (transport.repeatMode == Player.REPEAT_MODE_ALL) 0 else null
    }

    private fun previousLogicalIndex(): Int? {
        val size = queue.size
        if (size == 0) return null
        val prev = currentIndex - 1
        if (prev in 0 until size) return prev
        return if (transport.repeatMode == Player.REPEAT_MODE_ALL) size - 1 else null
    }

    fun next() {
        if (queue.isEmpty()) return
        if (queueManager.shuffleEnabled && randomMode == RandomPlayMode.PURE_RANDOM) {
            jumpToRandom(excludeCurrent = true)
            return
        }
        // 洗牌：沿本轮顺序走；走完开新一轮（transport 恒是来源顺序，不靠 Exo 洗）
        if (queueManager.shuffleEnabled && randomMode == RandomPlayMode.SHUFFLE) {
            nextShuffled()
            return
        }
        val nextIdx = nextLogicalIndex() ?: return
        if (transport.mediaItemCount != queue.size) {
            effectiveScope().launch {
                playMutex.withLock { rebuildTransport(nextIdx, 0L, startPlaying = true) }
            }
            return
        }
        transport.seekTo(toTransportIndex(nextIdx), 0L)
        transport.play()
    }

    /** 洗牌模式下一首：沿本轮顺序走；走完/顺序损坏开新一轮，不死在队尾。 */
    private fun nextShuffled() {
        val order = validShuffleOrder()
        if (order.isEmpty()) {
            startNewShuffleRound()
            return
        }
        val pos = order.indexOf(currentIndex)
        if (pos in 0 until order.lastIndex) {
            val target = order[pos + 1]
            if (transport.mediaItemCount == queue.size) {
                transport.seekTo(toTransportIndex(target), 0L)
                transport.play()
            } else {
                effectiveScope().launch {
                    playMutex.withLock { rebuildTransport(target, 0L, startPlaying = true) }
                }
            }
            return
        }
        startNewShuffleRound()
    }

    fun previous() {
        if (queue.isEmpty()) return
        val prevIdx = previousLogicalIndex()
        if (transport.mediaItemCount != queue.size) {
            if (prevIdx == null) return
            effectiveScope().launch {
                playMutex.withLock { rebuildTransport(prevIdx, 0L, startPlaying = true) }
            }
            return
        }
        // 洗牌：沿本轮顺序回退；已在轮首则从头播当前（transport 是来源顺序，不靠 Exo 洗）
        if (queueManager.shuffleEnabled && randomMode == RandomPlayMode.SHUFFLE) {
            val order = validShuffleOrder()
            val pos = order.indexOf(currentIndex)
            val target = if (pos > 0) order[pos - 1] else currentIndex.coerceIn(queue.indices)
            transport.seekTo(toTransportIndex(target), 0L)
            transport.play()
            return
        }
        if (prevIdx == null) return
        transport.seekTo(toTransportIndex(prevIdx), 0L)
        transport.play()
    }

    fun release() {
        coverSettingsJob?.cancel()
        coverSettingsJob = null
        networkMonitorJob?.cancel()
        networkMonitorJob = null
        historyTracker.release()
        sleepTimer.release()
        audioPolicy.release()
        eventHandler.release()
    }

    // ── 播放器事件：切歌/播停/缓冲/错误 + 过期重试决策（计时与判定在组件内）──
    private val eventHandler = PlaybackEventHandler(transport, playUrlPipeline)

    private val eventListener = object : PlaybackEventHandler.Listener {
        override fun queueSnapshot(): List<Track> = queueManager.queue
        override fun onTransition(index: Int, reason: Int) {
            // 参数 index 是 transport（来源顺序）下标；UI/队列用展示顺序，先换算
            val logical = toLogicalIndex(index)
            if (logical !in queue.indices) return
            // 倒序 + 顺序模式：transport 按来源顺序自动前进一格，落到的是展示顺序的「上一首」。
            // 立刻改跳到展示顺序的下一首，让自动连播跟着列表方向走（洗牌/纯随机各自另有改跳）。
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                queueReversed &&
                !queueManager.shuffleEnabled &&
                queue.size > 1 &&
                !_state.value.sleepEndOfChapter
            ) {
                val desired = nextLogicalIndex()
                if (desired != null) {
                    val target = toTransportIndex(desired)
                    if (target != index) {
                        // 先把上一集在章尾的进度落到历史，再改跳
                        effectiveScope().launch { runCatching { historyTracker.flush() } }
                        transport.pause()
                        transport.seekTo(target, 0L)
                        transport.play()
                        return
                    }
                }
            }
            // 纯随机：自动连播先落到来源顺序下一首，立即改跳随机项（手动下一首走 next()）
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                randomRedirectTarget == -1 &&
                queueManager.shuffleEnabled &&
                randomMode == RandomPlayMode.PURE_RANDOM &&
                queue.size > 1 &&
                !_state.value.sleepEndOfChapter
            ) {
                val target = queue.indices.filter { it != logical }.random()
                if (target != logical) {
                    // 先把上一集在章尾的进度落到历史，再改跳
                    effectiveScope().launch { runCatching { historyTracker.flush() } }
                    randomRedirectTarget = target
                    transport.pause()
                    transport.seekTo(toTransportIndex(target), 0L)
                    transport.play()
                    return
                }
            }
            randomRedirectTarget = -1
            lastCoverSettings?.let(::refreshNotificationArtwork)
            // 洗牌：transport 恒是来源顺序，自动连播会先落到来源下一首；
            // 不是本轮顺序的下一位就改跳过去，保证“每轮每集一次”。手动点播（SEEK）不干预。
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                queueManager.shuffleEnabled &&
                randomMode == RandomPlayMode.SHUFFLE &&
                queue.size > 1 &&
                !_state.value.sleepEndOfChapter
            ) {
                val order = validShuffleOrder()
                if (order.isNotEmpty()) {
                    val oldPos = order.indexOf(_state.value.currentIndex)
                    val expected = if (oldPos in 0 until order.lastIndex) order[oldPos + 1] else -1
                    if (expected != -1 && expected != logical) {
                        // 先把上一集在章尾的进度落到历史，再改跳
                        effectiveScope().launch { runCatching { historyTracker.flush() } }
                        transport.pause()
                        transport.seekTo(toTransportIndex(expected), 0L)
                        transport.play()
                        return
                    }
                    if (expected == -1 && logical != _state.value.currentIndex) {
                        // 本轮刚好走完但逻辑上还有下一首：直接开新一轮
                        effectiveScope().launch { runCatching { historyTracker.flush() } }
                        startNewShuffleRound()
                        return
                    }
                }
            }
            // play() 初始加载：setMediaItems 的 PLAYLIST_CHANGED 会在缓冲就绪前到达，
            // 此时 transport.currentPosition 还是 0——覆盖状态或把 0 刷进历史行都会毁掉续播落点。
            val initialLoad = reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                _state.value.isLoading
            queueManager.moveCurrentTo(logical)
            _state.update {
                it.copy(
                    currentIndex = logical,
                    currentTrack = queue[logical],
                    positionMs = if (initialLoad) it.positionMs else transport.currentPosition,
                    bufferedPositionMs = transport.bufferedPosition,
                    durationMs = queue[logical].durationMs,
                )
            }
            // 切歌即时刷一次历史：节流 10s 下，播完一切就落盘，不用等下一 tick
            if (!initialLoad) {
                effectiveScope().launch { historyTracker.flush() }
            }
        }
        override fun onPlayingChanged(isPlaying: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    // 只在真正出声时收敛加载态；变 false 多为 seek/缓冲的瞬时回落，
                    // 此时清 isLoading 会与 onPlayerStateChanged(BUFFERING) 竞态、把转圈闪没
                    isLoading = if (isPlaying) false else it.isLoading,
                    // 真正在出声了，之前的错误横幅即过期（各重试入口不断播 swap 时靠这一句收敛）
                    errorMessage = if (isPlaying) null else it.errorMessage,
                )
            }
            // 出声即健康：自动重试计数与旧异常清零，下一次断网重来一轮
            if (isPlaying) resetRestoreState()
            // 停下的落点以播放器为准（缓冲/offload 时 isPlaying 会假，位置才是真相）
            if (!isPlaying) {
                positionSyncGraceUntilMs = 0L
                syncPositionFromPlayer()
            }
        }
        override fun onPlayerStateChanged(buffering: Boolean) {
            _state.update {
                it.copy(
                    isPlaying = transport.isPlaying,
                    isLoading = buffering,
                    bufferedPositionMs = transport.bufferedPosition,
                )
            }
            // READY 后位置可信；BUFFERING 期间位置可能还在推进，交给轮询低频采样
            if (!buffering) syncPositionFromPlayer()
        }
        override fun onPlaybackEnded() {
            // 洗牌：逻辑队尾自然播完（repeat off 到队尾才 ended）。
            // 本轮还有剩就沿本轮接着走，刚好走完才开新一轮。
            // 睡眠定时「到章停」到此为止，不续轮；repeat all 由 ExoPlayer 自己回卷，不会 ended。
            if (!queueManager.shuffleEnabled || randomMode != RandomPlayMode.SHUFFLE) return
            if (_state.value.sleepEndOfChapter) return
            val order = validShuffleOrder()
            val pos = order.indexOf(_state.value.currentIndex)
            if (pos in 0 until order.lastIndex) {
                val target = order[pos + 1]
                transport.seekTo(toTransportIndex(target), 0L)
                transport.play()
            } else {
                startNewShuffleRound()
            }
        }
        override fun onPositionDiscontinuity() {
            // 播放器权威事件（seek/切章/自动跳变）到达：解除抑制并按它对齐
            positionSyncGraceUntilMs = 0L
            syncPositionFromPlayer()
        }
        override fun onFatalError(message: String?, error: PlaybackException?) {
            lastPlaybackError = error
            _state.update { it.copy(isLoading = false, errorMessage = message ?: "播放出错") }
        }
        override fun onRetryStarted() {
            lastPlaybackError = null
            _state.update { it.copy(isLoading = true, errorMessage = null) }
        }
        override suspend fun onRetryRecover(): PlaybackEventHandler.RecoverResult {
            val track = _state.value.currentTrack
                ?: return PlaybackEventHandler.RecoverResult.Failed("音源失效")
            val pos = _state.value.positionMs.coerceAtLeast(transport.currentPosition)
            val idx = currentIndex
            if (idx !in queue.indices) {
                return PlaybackEventHandler.RecoverResult.Failed("刷新失败")
            }
            // 惰性直链：失效旧档缓存，换惰性 item 再 prepare，DataSource 打开时按当前偏好重新解析
            val imageFormat = prefs.imageFormat.first()
            val audioQuality = prefs.audioQuality.first()
            runCatching { playUrlCache.delete("${track.bvid}:${track.cid}") }
            transport.replaceMediaItem(
                toTransportIndex(idx),
                buildItem(track, idx, imageFormat, audioQuality),
            )
            transport.prepare()
            transport.seekTo(pos)
            transport.play()
            _state.update { it.copy(isLoading = true) }
            return PlaybackEventHandler.RecoverResult.Recovered
        }
    }
    /**
     * 音质切换（播放页手动切）：偏好已由调用方先落盘。
     *
     * - **播放中**：立即删缓存 → 换惰性 item → prepare → 继续播，DataSource 打开时按新偏好重新解析；
     * - **暂停中**：只删缓存 + 记目标档（标签立即变），**不 prepare**，等 [resume] 时按新偏好重建加载。
     *
     * 无在播返回 false；正常返回 true。
     */
    suspend fun refreshCurrentUrl(): Boolean {
        val track = _state.value.currentTrack ?: return false
        val idx = currentIndex
        if (idx !in queue.indices) return false
        // 旧档直链可能还是"新鲜"缓存，必须失效，否则换音质后仍复用旧 URL
        runCatching { playUrlCache.delete("${track.bvid}:${track.cid}") }
        val audioQuality = prefs.audioQuality.first()
        AudioBitrateRegistry.setPending(track.bvid, track.cid, audioQuality)
        // 暂停态：不 prepare，目标档已够标签反馈；等用户点播放时 resume() 按新偏好重建
        if (!_state.value.isPlaying) return true
        val pos = _state.value.positionMs.coerceAtLeast(transport.currentPosition)
        transport.replaceMediaItem(
            toTransportIndex(idx),
            buildItem(track, idx, prefs.imageFormat.first(), audioQuality),
        )
        transport.prepare()
        transport.seekTo(pos)
        transport.play()
        return true
    }

    private companion object {
        const val DEFAULT_AUDIO_QUALITY: Int = PreferencesRepository.DEFAULT_AUDIO_QUALITY
        /** 网络恢复自动重试的冷却：抖动网络下别连击，同位置重试间隔至少它 */
        const val NETWORK_RETRY_COOLDOWN_MS = 30_000L
        /** 网络恢复自动重试上限：超过即停手，等用户手动（Phase 3 弹窗接管决策）。 */
        const val MAX_NETWORK_RESTORE_ATTEMPTS = 3
        /** 冻结后重同步的冷却：seek 会重建 AudioTrack，别让它连续触发 */
        const val REALIGN_COOLDOWN_MS = 60_000L
        /** 位置对表死区：小于它不写回，避免 tick 抖动带来无意义重组 */
        const val POSITION_SYNC_EPS_MS = 200L
        /** 回拨观测上限：超过它一定是真 seek/回卷，不是音频时钟修正，不上报 */
        const val ROLLBACK_REPORT_MAX_MS = 1_500L
        /** 回拨提示节流：蓝牙抖动密集时最多 10s 提示一次（计数照累） */
        const val ROLLBACK_NOTICE_THROTTLE_MS = 10_000L
        /** seek/play 后暂停采样的抑制窗口：控制器缓存可能还没跟上 */
        const val POSITION_SYNC_GRACE_MS = 1_000L
        /** 深度睡眠超过它才考虑重建音频路径（暂停一晚不算：不 seek） */
        const val REALIGN_DEEP_SLEEP_MS = 60_000L
        /** 状态位置与播放器位置差超过它才算真失步 */
        const val REALIGN_MISMATCH_MS = 1_000L
    }

    private var listenerAttached = false
    private fun attachPlayerListener() {
        if (listenerAttached) return
        listenerAttached = true
        eventHandler.attach(effectiveScope(), eventListener)
    }
}
