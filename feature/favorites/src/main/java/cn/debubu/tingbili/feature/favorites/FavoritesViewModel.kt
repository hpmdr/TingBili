package cn.debubu.tingbili.feature.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 统一混排列表项：手动收藏夹或 BV 收藏，共用同一套统一序号（sortOrder）。 */
data class UnifiedFavorite(
    val key: String,
    val entryKey: FavoriteEntryKey,
    val sortOrder: Int,
    /** 破平局用时间：文件夹取创建时间、BV 取收藏时间。 */
    val addedAt: Long,
    val folder: FavoriteFolderSummary? = null,
    val bv: BvFavoriteEntity? = null,
)

/** 两表按统一序号合并：sortOrder 升序，同值按添加时间倒序，再按 key 兜底保证确定性。 */
internal fun mergeUnified(
    folders: List<FavoriteFolderSummary>,
    bvFavorites: List<BvFavoriteEntity>,
): List<UnifiedFavorite> {
    val folderItems = folders
        .filterNot { it.folder.isDefault }
        .map {
            UnifiedFavorite(
                key = "folder_${it.folder.id}",
                entryKey = FavoriteEntryKey.Folder(it.folder.id),
                sortOrder = it.folder.sortOrder,
                addedAt = it.folder.createdAt,
                folder = it,
            )
        }
    val bvItems = bvFavorites.map {
        UnifiedFavorite(
            key = "bv_${it.bvid}",
            entryKey = FavoriteEntryKey.Bv(it.bvid),
            sortOrder = it.sortOrder,
            addedAt = it.addedAt,
            bv = it,
        )
    }
    return (folderItems + bvItems).sortedWith(
        compareBy<UnifiedFavorite> { it.sortOrder }
            .thenByDescending { it.addedAt }
            .thenBy { it.key }
    )
}

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val favoritesRepository: FavoritesRepository,
    auth: AuthRepository,
    player: PlayerManager,
) : ViewModel() {

    /** 当前队列来源收藏夹 id（null=BV 来源或无队列）：供卡片标记来源 */
    val sourceFolderId: StateFlow<Long?> = player.state
        .map { it.sourceFolderId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 当前 BV 来源队列的 BV 号（仅 sourceFolderId 为空且有当前曲时非空） */
    val sourceBvid: StateFlow<String?> = player.state
        .map { s -> s.currentTrack?.takeIf { s.sourceFolderId == null }?.bvid }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 是否真正在播（决定来源卡音波动画还是静止） */
    val isPlaying: StateFlow<Boolean> = player.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val folders: StateFlow<List<FavoriteFolderSummary>> =
        favoritesRepository.observeFolderSummaries()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bvFavorites: StateFlow<List<BvFavoriteEntity>> =
        favoritesRepository.observeBvFavorites()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val loggedIn: StateFlow<Boolean> = auth.sessionFlow
        .map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // ── 弹窗状态放 VM：跨 600dp 壳分支/转屏保留弹层与草稿 ──
    var showCreateFolder by mutableStateOf(false)
    var newFolderName by mutableStateOf("")
    var cancelBvTarget by mutableStateOf<BvFavoriteEntity?>(null)

    /**
     * 宽窗 List-Detail 当前选中的收藏夹 id（窄窗不消费）。
     * 存 VM：旋转/跨断点保持；null 表示未选，由 UI 回退默认「我的最爱」。
     */
    var selectedFolderId by mutableStateOf<Long?>(null)
        private set

    fun selectFolder(folderId: Long?) {
        selectedFolderId = folderId
    }

    // ── 排序模式 ──────────────────────────────────────────
    private val _sortMode = MutableStateFlow(false)
    val sortMode: StateFlow<Boolean> = _sortMode.asStateFlow()

    /** 拖拽中的本地影子顺序；非空时 entries 按它排，松手落库后清空（Room 回写权威顺序）。 */
    private val _dragOrder = MutableStateFlow<List<FavoriteEntryKey>?>(null)

    val entries: StateFlow<List<UnifiedFavorite>> =
        combine(folders, bvFavorites, _dragOrder) { folderList, bvList, dragOrder ->
            val merged = mergeUnified(folderList, bvList)
            if (dragOrder == null) {
                merged
            } else {
                val byEntry = merged.associateBy { it.entryKey }
                val ordered = dragOrder.mapNotNull { byEntry[it] }
                val rest = merged.filter { it.entryKey !in dragOrder.toSet() }
                ordered + rest
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            runCatching { favoritesRepository.ensureDefaultFolder() }
                .onFailure { _message.value = it.message ?: "收藏夹初始化失败" }
            _loaded.value = true
        }
    }

    fun enterSortMode() {
        if (entries.value.size >= 2) _sortMode.value = true
    }

    fun exitSortMode() {
        _sortMode.value = false
        finishDrag()
    }

    /** 拖拽经过一项时更新本地影子顺序（不落库）。 */
    fun onDragMove(from: FavoriteEntryKey, to: FavoriteEntryKey) {
        if (from == to) return
        val base = _dragOrder.value ?: entries.value.map { it.entryKey }
        val fromIndex = base.indexOf(from)
        val toIndex = base.indexOf(to)
        if (fromIndex < 0 || toIndex < 0) return
        _dragOrder.value = base.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }

    /** 松手（或退出排序模式）时把影子顺序落库一次，Room 回写后清影子。 */
    fun finishDrag() {
        val order = _dragOrder.value ?: return
        viewModelScope.launch {
            runCatching { favoritesRepository.reorderUnified(order) }
                .onFailure { _message.value = it.message ?: "排序保存失败" }
            // 只清自己那份影子：回写期间用户可能已开始下一拖，误清会让界面跳回旧序
            if (_dragOrder.value == order) _dragOrder.value = null
        }
    }

    /** 无障碍替代：上移/下移一项；拖拽中则只改影子，松手统一落库。返回是否真的移动了。 */
    fun moveEntry(entry: FavoriteEntryKey, delta: Int): Boolean {
        val current = entries.value.map { it.entryKey }
        val index = current.indexOf(entry)
        if (index < 0) return false
        val target = (index + delta).coerceIn(0, current.lastIndex)
        if (target == index) return false
        val reordered = current.toMutableList().apply { add(target, removeAt(index)) }
        if (_dragOrder.value != null) {
            _dragOrder.value = reordered
        } else {
            viewModelScope.launch {
                runCatching { favoritesRepository.reorderUnified(reordered) }
                    .onFailure { _message.value = it.message ?: "排序保存失败" }
            }
        }
        return true
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            runCatching { favoritesRepository.createFolder(trimmed) }
                .onSuccess { _message.value = "已新建「$trimmed」" }
                .onFailure { _message.value = it.message ?: "新建收藏夹失败" }
        }
    }

    fun removeBvFavorite(bvid: String) {
        viewModelScope.launch {
            runCatching { favoritesRepository.removeBvFavorite(bvid) }
                .onSuccess { _message.value = "已取消 BV 收藏" }
                .onFailure { _message.value = it.message ?: "取消收藏失败" }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}
