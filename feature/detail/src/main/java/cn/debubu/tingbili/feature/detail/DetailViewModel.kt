package cn.debubu.tingbili.feature.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.BvFavoritePageEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.latestPerTrack
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.toTrack
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.dto.Owner
import cn.debubu.tingbili.data.bilibili.dto.ViewData
import cn.debubu.tingbili.data.bilibili.dto.ViewPage
import cn.debubu.tingbili.data.bilibili.dto.toFavoriteSnapshot
import cn.debubu.tingbili.data.bilibili.dto.toTracks
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data class Success(
        val video: ViewData,
        val tracks: List<Track>,
        /** true=本地 BV 缓存兜底（简介/统计/评论 aid 等线上字段缺失），联网刷新成功后变 false */
        val fromCache: Boolean = false,
        /** 后台刷新失败时保留当前内容只给横幅提示 */
        val refreshError: BvRefreshFailure? = null,
    ) : DetailUiState
    data class Error(val message: String) : DetailUiState
}

/** 刷新失败分类：原 BV 收藏页口径，统一详情后沿用（横幅文案按 invalid 分支）。 */
data class BvRefreshFailure(val reason: String, val invalid: Boolean = false)

internal fun Result.Error.toBvRefreshFailure(): BvRefreshFailure {
    val text = msg
    val invalid = listOf("不可见", "不存在", "已删除", "失效", "啥都木有", "审核").any {
        text.contains(it)
    }
    val network = throwable is IOException
    val reason = when {
        invalid -> text.ifBlank { "BV 已失效或不可见" }
        network -> "网络异常，请检查网络连接"
        text.isNotBlank() -> text
        else -> "刷新失败"
    }
    return BvRefreshFailure(reason = reason, invalid = invalid)
}

/**
 * 相关推荐区状态：与详情主内容独立加载，失败不影响主内容展示。
 */
sealed interface RelatedUiState {
    /** 从未加载过：相关推荐是懒加载，用户首次切到该 Tab 时才请求 */
    data object Idle : RelatedUiState
    data object Loading : RelatedUiState
    data class Success(val tracks: List<Track>) : RelatedUiState
    data class Error(val message: String) : RelatedUiState
}

/**
 * 列表里被重点标出的那一项。一个列表同时只会有一个。
 * 只认队列来源：队列来自本 BV 时当前曲即重点项；队列来自别处时本页无重点项。
 * @param index 分P 下标
 * @param isPlaying true=真正在播；false=暂停在这一集（音波静止、标签保留）
 */
data class DetailFocus(val index: Int, val isPlaying: Boolean)

/**
 * 本 BV 播放列表的历史落点（非当前来源时尾部按钮与列表行的唯一历史标记）。
 * @param index 分P 下标
 * @param positionMs 历史行记的续播位置
 */
data class HistoryPoint(val index: Int, val positionMs: Long)

/** 当前队列曲目快照（仅队列来源为本 BV 时非空），供列表行渲染进度与音波状态 */
data class PlayingTrack(val key: String, val positionMs: Long, val isPlaying: Boolean)

@HiltViewModel
class DetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: BiliRepository,
    private val player: PlayerManager,
    private val favoritesRepository: FavoritesRepository,
    private val historyRepository: HistoryRepository
) : ViewModel() {

    val bvid: String = checkNotNull(savedStateHandle["bvid"])

    // 页面选中 Tab 与弹层状态放 ViewModel：手机横竖屏跨 600dp 壳分支切换后仍保留
    var selectedTab by mutableIntStateOf(0)
    var showFolderPicker by mutableStateOf(false)
        private set
    var showCommentsMenu by mutableStateOf(false)
    var showCancelFavorite by mutableStateOf(false)

    /** 未收藏时短点「收藏BV」的确认弹层（L-14：确认前不落库，取消不改状态） */
    var showFavoriteConfirm by mutableStateOf(false)
    var pickerSelectedTrackKeys by mutableStateOf<Set<String>>(emptySet())
    var pickerSelectedFolderIds by mutableStateOf<Set<Long>>(emptySet())
    var pickerShowCreate by mutableStateOf(false)
    var pickerNewFolderName by mutableStateOf("")

    fun openFolderPicker(tracks: List<Track>) {
        pickerSelectedTrackKeys = if (tracks.size <= 1) {
            tracks.map { "${it.bvid}:${it.cid}" }.toSet()
        } else {
            emptySet()
        }
        pickerSelectedFolderIds = emptySet()
        pickerShowCreate = false
        pickerNewFolderName = ""
        showFolderPicker = true
    }

    fun closeFolderPicker() {
        showFolderPicker = false
        pickerShowCreate = false
        pickerNewFolderName = ""
    }

    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private val _related = MutableStateFlow<RelatedUiState>(RelatedUiState.Idle)
    val related: StateFlow<RelatedUiState> = _related.asStateFlow()

    private val _isFavorited = MutableStateFlow(false)
    val isFavorited: StateFlow<Boolean> = _isFavorited.asStateFlow()

    val folders: StateFlow<List<FavoriteFolderEntity>> = favoritesRepository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** 本 BV 的收藏缓存行（null=未收藏）：供横幅显示上次同步时间 */
    val favorite: StateFlow<BvFavoriteEntity?> = favoritesRepository.observeBvFavorite(bvid)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _refreshing = MutableStateFlow(false)

    /** 是否正在刷新；已有内容时菜单刷新/后台刷新走顶部进度条，不整页转圈 */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _startingPlay = MutableStateFlow(false)
    private val _pendingIndex = MutableStateFlow<Int?>(null)

    /**
     * 播放启动中，取音源要等网络。接 [PlayerManager.isLoading]，
     * 让「播放全部 / 某个分P」在等待期间有明确反馈并禁止重复点击。
     */
    val startingPlay: StateFlow<Boolean> =
        combine(_startingPlay, player.state) { starting, s -> starting || s.isLoading }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** 正在等起播的那一行索引 */
    val pendingIndex: StateFlow<Int?> = _pendingIndex.asStateFlow()

    /** "bvid:cid" -> 播放记录（只订阅本 BV，播放器每秒写全表时不再全量 associateBy） */
    val progress: StateFlow<Map<String, HistoryEntity>> = historyRepository.observeByBvid(bvid)
        .map { list -> list.latestPerTrack() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    /**
     * 当前是否有队列曲目（决定壳层浮动 mini 播放条是否可见）；只随「有无曲」变化，
     * 进度 tick 不触发发射。宽屏详情 H 右栏据此真实预留底部空间。
     */
    val hasCurrentTrack: StateFlow<Boolean> = player.state
        .map { it.currentTrack != null }
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            player.state.value.currentTrack != null,
        )

    /**
     * 当前队列曲目（键 + 整秒进度 + 是否真播）：只认来源——队列来自本 BV 才非空，
     * 收藏夹队列播到本 BV 的某一集时本页不标（那张单不是当前播放列表）。
     */
    val playingTrack: StateFlow<PlayingTrack?> = player.state
        .map { s ->
            val current = s.currentTrack
            if (s.sourceFolderId == null && current != null && current.bvid == bvid) {
                PlayingTrack(
                    key = "${current.bvid}:${current.cid}",
                    positionMs = s.positionMs / 1000L * 1000L,
                    isPlaying = s.isPlaying,
                )
            } else null
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 唯一重点项，同时也是「继续播放」的落点：必须是当前队列曲目且队列来源为本 BV；
     * 否则为 null（按钮回到「播放全部」），本页历史行不再单独点亮。
     */
    val focus: StateFlow<DetailFocus?> =
        combine(state, playingTrack) { s, playing ->
            val list = (s as? DetailUiState.Success)?.tracks ?: return@combine null
            val key = playing?.key ?: return@combine null
            val idx = list.indexOfFirst { "${it.bvid}:${it.cid}" == key }.takeIf { it >= 0 }
                ?: return@combine null
            DetailFocus(idx, isPlaying = playing.isPlaying)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * 本 BV 播放列表的历史落点：只认本 BV 来源行（sourceType=BV、sourceId=bvid），
     * 行里记的 cid 还在当前分P列表里才非空。供顶部按钮「继续播放」在非当前来源时接上次那一集，
     * 也供列表行在无当前行时着重强调那一集（小字「上次听到」用行里记的位置）。
     */
    val historyPoint: StateFlow<HistoryPoint?> =
        combine(state, historyRepository.observeByBvid(bvid)) { s, rows ->
            val list = (s as? DetailUiState.Success)?.tracks ?: return@combine null
            val row = rows.firstOrNull {
                it.sourceType == HistoryEntity.SOURCE_BV && it.sourceId == bvid
            } ?: return@combine null
            val idx = list.indexOfFirst { it.cid == row.cid }.takeIf { it >= 0 } ?: return@combine null
            HistoryPoint(idx, row.positionMs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        load()
        observeFavorite()
        viewModelScope.launch {
            runCatching { favoritesRepository.ensureDefaultFolder() }
        }
    }

    private fun observeFavorite() {
        viewModelScope.launch {
            favoritesRepository.observeIsBvFavorited(bvid).collect { favorited ->
                _isFavorited.value = favorited
            }
        }
    }

    private var loadJob: Job? = null

    /**
     * 首次加载（兼失败页重试）：已收藏则先拿本地缓存秒开（离线/失效时靠它继续播），
     * 再强制联网刷新替换成完整数据；未收藏走原来的在线加载。
     */
    fun load() {
        resetFavoriteDialogs()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val cached = favoritesRepository.observeBvFavorite(bvid).first()
            val cachedPages = cached?.let { favoritesRepository.observeBvPages(bvid).first() }.orEmpty()
            if (cached != null && cachedPages.isNotEmpty()) {
                if (_state.value !is DetailUiState.Success) {
                    _state.value = DetailUiState.Success(
                        video = cached.toSyntheticViewData(cachedPages),
                        tracks = cachedPages.map { it.toTrack(cached) },
                        fromCache = true,
                    )
                }
                fetchDetail(forceRefresh = true)
            } else {
                if (_state.value !is DetailUiState.Success) _state.value = DetailUiState.Loading
                fetchDetail(forceRefresh = false)
            }
        }
    }

    /** 收藏确认/取消确认弹层状态在重新加载/刷新时统一收口，避免旧弹框跨状态复现。 */
    private fun resetFavoriteDialogs() {
        showFavoriteConfirm = false
        showCancelFavorite = false
    }

    /** 菜单「刷新」/横幅重试：已有内容不整页转圈，只顶部进度 + 失败横幅 */
    fun refresh() {
        resetFavoriteDialogs()
        if (_refreshing.value) return
        if (_state.value !is DetailUiState.Success) {
            load()
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch { fetchDetail(forceRefresh = true) }
    }

    private suspend fun fetchDetail(forceRefresh: Boolean) {
        val previous = _state.value as? DetailUiState.Success
        _refreshing.value = true
        try {
            when (val result = repo.getViewDetail(bvid, forceRefresh = forceRefresh)) {
                is Result.Success -> {
                    val video = result.data
                    // 已收藏才回写缓存（仓储对未收藏是 no-op），保留收藏时间/手动序，只更新内容与同步时间
                    runCatching { favoritesRepository.refreshBvFavorite(video.toFavoriteSnapshot()) }
                        .onFailure { _message.value = it.message ?: "更新缓存失败" }
                    _state.value = DetailUiState.Success(video, video.toTracks())
                }
                is Result.Error -> {
                    if (previous != null) {
                        _state.value = previous.copy(refreshError = result.toBvRefreshFailure())
                    } else {
                        _state.value = DetailUiState.Error(result.msg)
                    }
                }
            }
        } finally {
            _refreshing.value = false
        }
    }

    /** 菜单/收藏按钮确认后取消收藏：删缓存行与分P，就地更新为未收藏态，不退出详情页（L-14） */
    fun removeFavorite() {
        viewModelScope.launch {
            try {
                favoritesRepository.removeBvFavorite(bvid)
                _message.value = "已取消 BV 收藏"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = "取消收藏失败"
            }
        }
    }

    /** 缓存快照组装降级版详情：只有封面/标题/UP名/分P，简介/统计/aid 缺失由 UI 按空值隐藏或禁用 */
    private fun BvFavoriteEntity.toSyntheticViewData(pages: List<BvFavoritePageEntity>) = ViewData(
        bvid = bvid,
        aid = 0,
        title = title,
        pic = cover,
        desc = "",
        owner = Owner(name = author, mid = authorMid ?: 0L, face = ""),
        pages = pages.map { page ->
            ViewPage(
                cid = page.cid,
                page = page.pageIndex,
                part = page.title,
                duration = (page.durationMs / 1000).toInt(),
                firstFrame = page.firstFrame,
            )
        },
        duration = (durationMs / 1000).toInt(),
        videos = pageCount,
        cid = pages.firstOrNull()?.cid ?: 0L,
    )

    /**
     * 相关推荐懒加载：只在从未加载过时请求。切回 Tab / 重组 / 旋转恢复都不会重复请求，
     * 出错停在 Error 由推荐区重试按钮显式重拉。
     */
    fun ensureRelatedLoaded() {
        if (_related.value is RelatedUiState.Idle) loadRelated()
    }

    fun loadRelated() {
        _related.value = RelatedUiState.Loading
        viewModelScope.launch {
            when (val result = repo.getRelated(bvid)) {
                is Result.Success -> _related.value = RelatedUiState.Success(result.data)
                is Result.Error -> _related.value = RelatedUiState.Error(result.msg)
            }
        }
    }

    fun play(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty()) return
        // 重复点击在这里就被挡下并保持 loading 反馈，不让互斥锁静默丢弃
        if (_startingPlay.value) return
        viewModelScope.launch {
            _pendingIndex.value = index
            _startingPlay.value = true
            try {
                // 同集去重：正在播则只跳转（调用方负责 onPlayNavigate），暂停则原进度续播，不重建队列
                player.playOrResume(tracks, index)
            } finally {
                _startingPlay.value = false
                _pendingIndex.value = null
            }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }

    /**
     * 短点「收藏BV」（L-14）：未收藏只弹确认弹层、确认后才落库；已收藏仍弹取消确认（确认后移除不退页）。
     */
    fun onFavoriteShortPress() {
        if (_isFavorited.value) showCancelFavorite = true else showFavoriteConfirm = true
    }

    /** 收藏确认弹层点「收藏」：落库整本 BV 一次（取消弹层只关状态、不调用本方法）。 */
    fun confirmFavorite() {
        showFavoriteConfirm = false
        val current = state.value as? DetailUiState.Success ?: run {
            _message.value = "视频信息尚未加载"
            return
        }
        viewModelScope.launch {
            try {
                favoritesRepository.addBvFavorite(current.video.toFavoriteSnapshot())
                _message.value = "已收藏整本 BV"
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _message.value = "收藏失败"
            }
        }
    }

    /** 长按弹层确认：把选中的 P 加入选中的收藏夹，只加不删。 */
    fun addTracksToFolders(folderIds: Set<Long>, tracks: List<Track>) {
        if (folderIds.isEmpty() || tracks.isEmpty()) return
        viewModelScope.launch {
            runCatching { favoritesRepository.addTracksToFolders(folderIds, tracks) }
                .onSuccess { result ->
                    _message.value = when {
                        result.added > 0 && result.skipped > 0 ->
                            "已收藏 ${result.added} 个P，${result.skipped} 个已存在"
                        result.added > 0 -> "已收藏 ${result.added} 个P"
                        else -> "这些 P 已在所选收藏夹中"
                    }
                }
                .onFailure { _message.value = it.message ?: "加入收藏夹失败" }
        }
    }

    /** 弹层内新建收藏夹：创建后立即收取当前选中的 P。 */
    fun createFolderAndAdd(name: String, tracks: List<Track>) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || tracks.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val folderId = favoritesRepository.createFolder(trimmed)
                favoritesRepository.addTracksToFolders(setOf(folderId), tracks)
            }.onSuccess { result ->
                _message.value = "已新建「$trimmed」并收藏 ${result.added} 个P"
            }.onFailure { _message.value = it.message ?: "新建收藏夹失败" }
        }
    }
}
