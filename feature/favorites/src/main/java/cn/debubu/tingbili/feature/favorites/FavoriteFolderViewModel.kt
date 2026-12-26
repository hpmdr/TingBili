package cn.debubu.tingbili.feature.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.latestPerTrack
import cn.debubu.tingbili.core.data.model.toTrack
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.media.PlayerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

@HiltViewModel
class FavoriteFolderViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: FavoritesRepository,
    private val historyRepository: HistoryRepository,
    private val player: PlayerManager,
) : ViewModel() {

    val folderId: Long =
        savedStateHandle.get<Long>("folderId")
            ?: savedStateHandle.get<Int>("folderId")?.toLong()
            ?: savedStateHandle.get<String>("folderId")?.toLongOrNull()
            ?: error("Missing folderId in " + savedStateHandle.keys())

    val folder: StateFlow<FavoriteFolderEntity?> =
        repo.observeFolder(folderId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tracks: StateFlow<List<FavoriteTrackEntity>> =
        repo.observeTracks(folderId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 本夹相关 BV 的全部历史行（任意来源）：进度图与夹历史落点共用同一订阅 */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val historyRows: StateFlow<List<HistoryEntity>> = tracks
        .map { list -> list.map { it.bvid }.distinct() }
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

    val startingPlay: StateFlow<Boolean> =
        combine(_startingPlay, player.state) { starting, s -> starting || s.isLoading }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val pendingIndex: StateFlow<Int?> = _pendingIndex.asStateFlow()

    /** 只认来源：队列的 sourceFolderId 就是本夹时才认当前曲，别处播的同曲不亮本夹 */
    val playingTrack: StateFlow<PlayingTrack?> = player.state
        .map { s ->
            val current = s.currentTrack
            if (s.sourceFolderId == folderId && current != null) {
                PlayingTrack(
                    key = "${current.bvid}:${current.cid}",
                    positionMs = s.positionMs / 1000L * 1000L,
                    isPlaying = s.isPlaying,
                )
            } else null
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 唯一重点项即当前曲：来源匹配且曲目还在本夹里才有，否则为 null（按钮回到「全部播放」） */
    val focus: StateFlow<TrackFocus?> =
        combine(tracks, playingTrack) { list, playing ->
            val key = playing?.key ?: return@combine null
            val idx = list.indexOfFirst { "${it.bvid}:${it.cid}" == key }.takeIf { it >= 0 }
                ?: return@combine null
            TrackFocus(idx, isPlaying = playing.isPlaying)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * 本夹播放列表的历史落点：只认本夹来源行（sourceType=收藏夹、sourceId=本夹 id），
     * 行里记的那一集还在夹里才非空。供顶部按钮在非当前来源时「继续播放」接上次那一集，
     * 也供列表行在无当前行时着重强调那一集。注意从原始历史行取，不能从 progress 图取——
     * 同一集被别的来源更新后，图里会把夹行覆盖掉。
     */
    val historyPoint: StateFlow<HistoryPoint?> =
        combine(tracks, historyRows) { list, rows ->
            val row = rows.firstOrNull {
                it.sourceType == HistoryEntity.SOURCE_FOLDER && it.sourceId == folderId.toString()
            } ?: return@combine null
            val idx = list.indexOfFirst { it.bvid == row.bvid && it.cid == row.cid }.takeIf { it >= 0 }
                ?: return@combine null
            HistoryPoint(idx, row.positionMs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun consumeMessage() {
        _message.value = null
    }

    fun playAll(startIndex: Int = 0) {
        if (_startingPlay.value) return
        viewModelScope.launch {
            _pendingIndex.value = startIndex
            _startingPlay.value = true
            try {
                val entities = repo.getTracks(folderId)
                if (entities.isEmpty()) {
                    _message.value = "暂无内容"
                    return@launch
                }
                val safe = startIndex.coerceIn(0, entities.lastIndex)
                // 同集去重：正在播则只跳转，暂停则原进度续播，不重建队列
                player.playOrResume(
                    entities.map { it.toTrack() },
                    safe,
                    folder.value?.name ?: "收藏夹",
                    sourceFolderId = folderId,
                )
            } finally {
                _startingPlay.value = false
                _pendingIndex.value = null
            }
        }
    }

    fun playAt(index: Int) = playAll(index)

    fun remove(entity: FavoriteTrackEntity) {
        viewModelScope.launch {
            repo.removeTrack(folderId, entity.bvid, entity.cid)
        }
    }

    fun rename(newName: String) {
        val name = newName.trim()
        if (name.isBlank()) {
            _message.value = "名称不能为空"
            return
        }
        viewModelScope.launch {
            runCatching { repo.renameFolder(folderId, name) }
                .onFailure { _message.value = it.message ?: "重命名失败" }
        }
    }

    fun deleteFolder(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val deleted = runCatching { repo.deleteFolder(folderId) }
                .getOrElse { false }
            if (deleted) {
                onDone()
            } else {
                _message.value = "默认收藏夹不能删除"
            }
        }
    }
}
