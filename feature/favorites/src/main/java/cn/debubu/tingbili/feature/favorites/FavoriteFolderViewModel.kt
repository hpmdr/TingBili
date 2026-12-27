package cn.debubu.tingbili.feature.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.latestPerTrack
import cn.debubu.tingbili.core.data.model.toTrack
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.core.media.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 当前队列曲目快照（仅队列来源为本夹时非空），供列表行渲染进度与音波状态 */
data class PlayingTrack(val key: String, val positionMs: Long, val isPlaying: Boolean)

/**
 * 列表里被重点标出的那一项。一个列表同时只会有一个，且只认队列来源为本夹的当前曲。
 * @param index 夹内下标
 * @param isPlaying true=真正在播（显示实时进度）；false=暂停在这一集（音波静止）
 */
data class TrackFocus(val index: Int, val isPlaying: Boolean)

/**
 * 本夹播放列表的历史落点（非当前来源时按钮与列表行的唯一历史标记）。
 * @param index 夹内下标
 * @param positionMs 历史行记的续播位置
 */
data class HistoryPoint(val index: Int, val positionMs: Long)

/** 当前绑定收藏夹的原子快照：folder/tracks 同源同帧更新，切夹时不出现新标题配旧曲目。 */
data class FavoriteFolderContent(
    val folderId: Long,
    val folder: FavoriteFolderEntity?,
    val tracks: List<FavoriteTrackEntity>,
)

/**
 * 收藏夹内容 VM（可切换绑定收藏夹）：
 * - 独立路由 `FavoriteFolderRoute` 仍从 SavedStateHandle 的 `folderId` 初始化，行为不变；
 * - 收藏 Tab 宽窗 List-Detail / 收藏夹详情宽窗 List-Detail 通过 [openFolder] 在同一实例内切夹，
 *   不新增路由、不复制播放/历史/重命名/删除逻辑；
 * - 所有订阅经 [folderIdFlow] 的 flatMapLatest 重建，切夹时旧夹订阅取消。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FavoriteFolderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: FavoritesRepository,
    private val historyRepository: HistoryRepository,
    private val player: PlayerManager,
) : ViewModel() {

    private val initialFolderId: Long =
        savedStateHandle.get<Long>("folderId")
            ?: savedStateHandle.get<Int>("folderId")?.toLong()
            ?: savedStateHandle.get<String>("folderId")?.toLongOrNull()
            ?: 0L

    private val activeFolderId = MutableStateFlow(initialFolderId)

    /** 当前绑定收藏夹 id（可观察；0=未绑定，宽窗由页面调用 [openFolder]）。 */
    val folderIdFlow: StateFlow<Long> = activeFolderId.asStateFlow()

    /** 当前绑定收藏夹 id 的同步快照（独立路由初始值来自 SavedStateHandle）。 */
    val folderId: Long get() = activeFolderId.value

    /**
     * 当前绑定收藏夹的 folder + tracks 原子快照；切夹时旧夹订阅取消并清空（首个新夹发射前保留空态），
     * 列表 UI 用该状态避免 folder/tracks 两个独立流先后到达造成「新夹标题 + 旧夹曲目」错配。
     */
    val content: StateFlow<FavoriteFolderContent> = activeFolderId
        .flatMapLatest { id ->
            if (id <= 0L) {
                flowOf(FavoriteFolderContent(folderId = 0L, folder = null, tracks = emptyList()))
            } else {
                combine(repo.observeFolder(id), repo.observeTracks(id)) { folder, tracks ->
                    FavoriteFolderContent(folderId = id, folder = folder, tracks = tracks)
                }
            }
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            FavoriteFolderContent(folderId = initialFolderId, folder = null, tracks = emptyList()),
        )

    val folder: StateFlow<FavoriteFolderEntity?> = content
        .map { it.folder }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tracks: StateFlow<List<FavoriteTrackEntity>> = content
        .map { it.tracks }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 本夹相关 BV 的全部历史行（任意来源）：进度图与夹历史落点共用同一订阅 */
    private val historyRows: StateFlow<List<HistoryEntity>> = content
        .map { snapshot -> snapshot.tracks.map { it.bvid }.distinct() }
        .distinctUntilChanged()
        .flatMapLatest { bvids ->
            if (bvids.isEmpty()) flowOf(emptyList())
            else historyRepository.observeByBvids(bvids)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** "bvid:cid" -> 该集的播放记录（只订阅本夹相关 BV，空夹直接空 Map，防 Room IN() 空集崩） */
    val progress: StateFlow<Map<String, HistoryEntity>> = historyRows
        .map { list -> list.latestPerTrack() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // ── 弹窗状态放 VM：跨 600dp 壳分支/转屏保留弹层与草稿 ──
    var showRename by mutableStateOf(false)
    var renameDraft by mutableStateOf("")
    var showDelete by mutableStateOf(false)
    var removeTarget by mutableStateOf<FavoriteTrackEntity?>(null)

    private val _startingPlay = MutableStateFlow(false)
    private val _pendingIndex = MutableStateFlow<Int?>(null)

    // 起播任务与代次：切夹取消旧取轨任务，旧任务 finally 不得清掉新任务状态
    private var playJob: Job? = null
    private var playGeneration = 0

    val startingPlay: StateFlow<Boolean> =
        combine(_startingPlay, player.state) { starting, s -> starting || s.isLoading }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val pendingIndex: StateFlow<Int?> = _pendingIndex.asStateFlow()

    /** 只认来源：队列的 sourceFolderId 就是当前绑定夹时才认当前曲，别处播的同曲不亮本夹 */
    val playingTrack: StateFlow<PlayingTrack?> =
        combine(player.state, activeFolderId) { s, activeId ->
            val current = s.currentTrack
            if (activeId > 0L && s.sourceFolderId == activeId && current != null) {
                PlayingTrack(
                    key = "${current.bvid}:${current.cid}",
                    positionMs = s.positionMs / 1000L * 1000L,
                    isPlaying = s.isPlaying,
                )
            } else null
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 唯一重点项即当前曲：来源匹配且曲目还在当前绑定夹里才有，否则为 null（按钮回到「全部播放」） */
    val focus: StateFlow<TrackFocus?> =
        combine(content, playingTrack) { snapshot, playing ->
            if (snapshot.folderId <= 0L) return@combine null
            val key = playing?.key ?: return@combine null
            val idx = snapshot.tracks.indexOfFirst { "${it.bvid}:${it.cid}" == key }.takeIf { it >= 0 }
                ?: return@combine null
            TrackFocus(idx, isPlaying = playing.isPlaying)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * 本夹播放列表的历史落点：只认本夹来源行（sourceType=收藏夹、sourceId=当前绑定夹 id），
     * 行里记的那一集还在夹里才非空。供顶部按钮在非当前来源时「继续播放」接上次那一集，
     * 也供列表行在无当前行时着重强调那一集。注意从原始历史行取，不能从 progress 图取——
     * 同一集被别的来源更新后，图里会把夹行覆盖掉。
     */
    val historyPoint: StateFlow<HistoryPoint?> =
        combine(content, historyRows) { snapshot, rows ->
            val activeId = snapshot.folderId
            if (activeId <= 0L) return@combine null
            val row = rows.firstOrNull {
                it.sourceType == HistoryEntity.SOURCE_FOLDER && it.sourceId == activeId.toString()
            } ?: return@combine null
            val idx = snapshot.tracks.indexOfFirst { it.bvid == row.bvid && it.cid == row.cid }
                .takeIf { it >= 0 } ?: return@combine null
            HistoryPoint(idx, row.positionMs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * 切换当前绑定收藏夹（宽窗 List-Detail 页内切换，不导航/不堆栈）。
     * 切夹时关闭针对旧夹的弹层并清掉待移除目标/待播行，避免误操作或旧夹 spinner 落到新夹；
     * 相同 id 为 no-op（不打断当前弹层）。
     */
    fun openFolder(id: Long) {
        if (id <= 0L || activeFolderId.value == id) return
        activeFolderId.value = id
        cancelPendingPlay()
        showRename = false
        renameDraft = ""
        showDelete = false
        removeTarget = null
    }

    /**
     * 取消旧夹的取轨/起播任务并复位「准备中」：切夹后旧夹结果不得落地，
     * 也不能让旧任务占着 startingPlay 阻塞新夹起播。
     */
    private fun cancelPendingPlay() {
        playGeneration += 1
        playJob?.cancel()
        playJob = null
        _startingPlay.value = false
        _pendingIndex.value = null
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun playAll(startIndex: Int = 0) {
        if (_startingPlay.value) return
        val activeId = activeFolderId.value
        if (activeId <= 0L) return
        playJob?.cancel()
        val generation = ++playGeneration
        _pendingIndex.value = startIndex
        _startingPlay.value = true
        playJob = viewModelScope.launch {
            try {
                val entities = repo.getTracks(activeId)
                // 切夹竞态：加载期间若已切到别的夹（或已被新起播顶替），放弃旧夹起播
                if (activeFolderId.value != activeId || generation != playGeneration) return@launch
                if (entities.isEmpty()) {
                    _message.value = "暂无内容"
                    return@launch
                }
                val safe = startIndex.coerceIn(0, entities.lastIndex)
                // 同集去重：正在播则只跳转，暂停则原进度续播，不重建队列
                player.playOrResume(
                    entities.map { it.toTrack() },
                    safe,
                    folder.value?.takeIf { it.id == activeId }?.name ?: "收藏夹",
                    sourceFolderId = activeId,
                )
            } finally {
                // 只有当前任务才负责收尾：旧任务被取消/顶替后不得复位新任务状态
                if (generation == playGeneration) {
                    _startingPlay.value = false
                    _pendingIndex.value = null
                    playJob = null
                }
            }
        }
    }

    fun playAt(index: Int) = playAll(index)

    fun remove(entity: FavoriteTrackEntity) {
        val activeId = activeFolderId.value
        if (activeId <= 0L) return
        viewModelScope.launch {
            repo.removeTrack(activeId, entity.bvid, entity.cid)
        }
    }

    fun rename(newName: String) {
        val activeId = activeFolderId.value
        if (activeId <= 0L) return
        val name = newName.trim()
        if (name.isBlank()) {
            _message.value = "名称不能为空"
            return
        }
        viewModelScope.launch {
            runCatching { repo.renameFolder(activeId, name) }
                .onFailure { _message.value = it.message ?: "重命名失败" }
        }
    }

    fun deleteFolder(onDone: () -> Unit = {}) {
        val activeId = activeFolderId.value
        if (activeId <= 0L) {
            _message.value = "默认收藏夹不能删除"
            return
        }
        viewModelScope.launch {
            val deleted = runCatching { repo.deleteFolder(activeId) }
                .getOrElse { false }
            if (deleted) {
                onDone()
            } else {
                _message.value = "默认收藏夹不能删除"
            }
        }
    }
}
