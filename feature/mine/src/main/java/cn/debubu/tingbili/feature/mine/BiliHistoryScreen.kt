package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.biliui.BiliErrorBox
import cn.debubu.tingbili.core.biliui.BiliNoAuthGate
import cn.debubu.tingbili.core.biliui.BiliVideoCardGrid
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
import cn.debubu.tingbili.data.bilibili.dto.toSpaceVideos
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ── B站历史(游标:首屏 max=0,上拉用最后一条 history.oid/viewAt) ──
// 注意:BiliSpaceVideo 未带游标,这里用 ViewModel 另存 nextMax/nextViewAt。

@HiltViewModel
class BiliHistoryViewModel @Inject constructor(
    // 走仓储而不是直连 BiliApi（REVIEW_REPORT D-01）
    private val repo: cn.debubu.tingbili.data.bilibili.BiliRepository,
    val auth: AuthRepository,
    player: PlayerManager,
) : ViewModel() {
    /** BV 来源队列的 BV 号（收藏夹队列时为空）：只认来源，供列表标记与定位当前 */
    val currentBvid: StateFlow<String?> = player.state
        .map { s -> s.currentTrack?.takeIf { s.sourceFolderId == null }?.bvid }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isPlaying: StateFlow<Boolean> = player.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val session = auth.sessionFlow

    /**
     * 网格滚动状态随 VM（NavBackStackEntry 存活）持有：我的域嵌入页进出域外详情（VideoDetail 等）时
     * `SettingsSplitShellHost` 的 showShell 翻转 → `LocalSettingsEmbedded` 翻转，页面在
     * EmbeddedPaneScaffold/TingBiliScaffold 分支间切树，页内 rememberSaveable 的 LazyGridState
     * 会随分支销毁丢失而回顶；VM 持有后返回重组仍停在原位置（旋转亦保持）。
     */
    val gridState = LazyGridState()
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _loadingMore = MutableStateFlow(false)
    val loadingMore: StateFlow<Boolean> = _loadingMore.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _list = MutableStateFlow<List<BiliSpaceVideo>>(emptyList())
    val list: StateFlow<List<BiliSpaceVideo>> = _list.asStateFlow()
    private val _hasMore = MutableStateFlow(true)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()
    private var nextMax: Long = 0L
    private var nextViewAt: Long = 0L

    /** 当前账号是否已完成过首屏加载（成功/失败均置 true，避免组合重入自动重拉替换列表）。 */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null
    private var loadGeneration = 0
    private var stateUid: Long? = null
    private var loadedUid: Long? = null
    private var loadingUid: Long? = null

    /**
     * 组合进入/重建（如从视频详情返回列表）时调用：当前账号已加载过则不再重拉，避免整表替换打断
     * 滚动位置；首次进入、账号切换或旧账号在途时走 [load]。
     */
    fun ensureLoaded() {
        val uid = auth.sessionFlow.value?.uid ?: return
        if (loadJob?.isActive == true && loadingUid != uid) {
            load()
            return
        }
        if (_loaded.value && loadedUid == uid && stateUid == uid) return
        if (loadJob?.isActive == true && loadingUid == uid) return
        load()
    }

    /** 强制重新加载（错误重试/账号切换）：重拉首屏并更新游标；同一账号下保留旧列表避免闪空。 */
    fun load() {
        val uid = auth.sessionFlow.value?.uid ?: return
        val gen = ++loadGeneration
        if (stateUid != uid) {
            // 切账号：清空旧账号列表/游标/错误，避免新账号加载期间短暂展示上一账号历史
            stateUid = uid
            _list.value = emptyList()
            _error.value = null
            _hasMore.value = true
            _loadingMore.value = false
            _loaded.value = false
            loadedUid = null
            nextMax = 0L
            nextViewAt = 0L
            // 新账号列表回到顶部：置空列表后旧 gridState 的锚点索引会残留，新列表到达时从旧位置起步
            gridState.requestScrollToItem(0)
        }
        loadJob?.cancel()
        loadMoreJob?.cancel()
        _loadingMore.value = false
        loadingUid = uid
        _loading.value = true
        _error.value = null
        loadJob = viewModelScope.launch {
            try {
                when (val r = repo.getBiliHistory(ps = 20, max = 0L, viewAt = 0L)) {
                    is cn.debubu.tingbili.core.data.Result.Error ->
                        if (gen == loadGeneration) _error.value = r.msg
                    is cn.debubu.tingbili.core.data.Result.Success -> if (gen == loadGeneration) {
                        val dto = r.data
                        val items = dto.data?.list.orEmpty()
                        _list.value = dto.toSpaceVideosCompat()
                        if (items.isNotEmpty()) {
                            nextMax = items.last().history.oid
                            nextViewAt = items.last().viewAt
                        }
                        _hasMore.value = items.size >= 20
                    }
                }
                // 成功/失败都算“已加载过”，避免返回重组合/错误页反复自动请求
                if (gen == loadGeneration) {
                    _loaded.value = true
                    loadedUid = uid
                }
            } finally {
                if (gen == loadGeneration) {
                    _loading.value = false
                    if (loadingUid == uid) loadingUid = null
                }
            }
        }
    }

    fun loadMore() {
        if (!_hasMore.value || _loadingMore.value) return
        val uid = auth.sessionFlow.value?.uid ?: return
        val gen = loadGeneration
        val requestMax = nextMax
        val requestViewAt = nextViewAt
        _loadingMore.value = true
        loadMoreJob = viewModelScope.launch {
            try {
                when (val r = repo.getBiliHistory(ps = 20, max = requestMax, viewAt = requestViewAt)) {
                    is cn.debubu.tingbili.core.data.Result.Error -> Unit
                    is cn.debubu.tingbili.core.data.Result.Success -> {
                        // 翻页在途切账号/刷新：代际或 uid 不符直接丢弃，避免旧账号条目/游标写入新列表
                        if (gen != loadGeneration || stateUid != uid) return@launch
                        val dto = r.data
                        val items = dto.data?.list.orEmpty()
                        // B 站翻页可能重复返回同一 BV：按 bvid 去重，避免 LazyColumn 重复 key 崩溃
                        val seen = _list.value.mapTo(HashSet()) { it.bvid }
                        _list.value = _list.value + dto.toSpaceVideosCompat().filter { seen.add(it.bvid) }
                        if (items.isNotEmpty()) {
                            nextMax = items.last().history.oid
                            nextViewAt = items.last().viewAt
                        }
                        _hasMore.value = items.size >= 20
                    }
                }
            } finally {
                if (gen == loadGeneration && stateUid == uid) _loadingMore.value = false
            }
        }
    }
}

private fun cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto.toSpaceVideosCompat(): List<BiliSpaceVideo> =
    toSpaceVideos()

@Composable
fun BiliHistoryScreen(
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onLogin: () -> Unit,
    vm: BiliHistoryViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    if (session == null) {
        BiliNoAuthGate(title = "B站历史", onBack = onBack, onLogin = onLogin)
        return
    }
    LaunchedEffect(session?.uid) { vm.ensureLoaded() }
    val loading by vm.loading.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val list by vm.list.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()
    val currentBvid by vm.currentBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val body: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && list.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                error != null && list.isEmpty() -> BiliErrorBox(
                    error ?: "加载失败",
                    onRetry = { vm.load() },
                )

                else -> BiliVideoCardGrid(
                    list = list,
                    hasMore = hasMore,
                    loadingMore = loadingMore,
                    onLoadMore = { vm.loadMore() },
                    onItemClick = { onVideoClick(it.bvid) },
                    emptyText = "暂无B站历史",
                    currentBvid = currentBvid,
                    isPlaying = isPlaying,
                    state = vm.gridState,
                )
            }
        }
    }
    if (cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current) {
        cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold(
            title = "B站历史",
            compact = LocalWindowLayout.current.heightCompact,
            content = body,
        )
    } else {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = "B站历史",
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                )
            },
            content = body,
        )
    }
}
