package cn.debubu.tingbili.feature.favorites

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
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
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

@HiltViewModel
class BiliToviewViewModel @Inject constructor(
    private val repo: BiliRepository,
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
     * 网格滚动状态随 VM 持有：我的域嵌入页进出域外详情时 embedded 翻转导致页面分支切树，
     * 页内 rememberSaveable 的 LazyGridState 会丢位；VM 持有后返回重组仍停在原位置。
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
    private val _hasMore = MutableStateFlow(false)
    val hasMore: StateFlow<Boolean> = _hasMore.asStateFlow()
    private var pn = 1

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

    /** 强制重新加载（错误重试/账号切换）：重拉首屏；同一账号下保留旧列表避免闪空。 */
    fun load() {
        val uid = auth.sessionFlow.value?.uid ?: return
        val gen = ++loadGeneration
        if (stateUid != uid) {
            // 切账号：清空旧账号列表/错误/翻页态，避免新账号加载期间短暂展示上一账号稍后再看
            stateUid = uid
            _list.value = emptyList()
            _error.value = null
            _hasMore.value = false
            _loadingMore.value = false
            _loaded.value = false
            loadedUid = null
            pn = 1
            // 新账号列表回到顶部：避免旧 gridState 锚点索引让新列表从旧位置起步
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
                when (val r = repo.getToview(pn = 1, ps = 20)) {
                    is Result.Success -> if (gen == loadGeneration) {
                        _list.value = r.data.first
                        _hasMore.value = r.data.first.size >= 20
                        pn = 1
                    }
                    is Result.Error -> if (gen == loadGeneration) {
                        _error.value = r.msg.ifBlank { "加载失败" }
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
        val nextPage = pn + 1
        _loadingMore.value = true
        loadMoreJob = viewModelScope.launch {
            try {
                when (val r = repo.getToview(pn = nextPage, ps = 20)) {
                    is Result.Success -> {
                        // 翻页在途切账号/刷新：代际或 uid 不符直接丢弃，避免旧账号条目/页码写入新列表
                        if (gen != loadGeneration || stateUid != uid) return@launch
                        // B 站翻页可能重复返回同一 BV：按 bvid 去重，避免 LazyColumn 重复 key 崩溃
                        val seen = _list.value.mapTo(HashSet()) { it.bvid }
                        _list.value = _list.value + r.data.first.filter { seen.add(it.bvid) }
                        _hasMore.value = r.data.first.size >= 20
                        pn = nextPage
                    }
                    is Result.Error -> Unit
                }
            } finally {
                if (gen == loadGeneration && stateUid == uid) _loadingMore.value = false
            }
        }
    }
}

@Composable
fun BiliToviewScreen(
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onLogin: () -> Unit,
    vm: BiliToviewViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    if (session == null) {
        BiliNoAuthGate(title = "稍后再看", onBack = onBack, onLogin = onLogin)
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
                    emptyText = "稍后再看是空的",
                    currentBvid = currentBvid,
                    isPlaying = isPlaying,
                    state = vm.gridState,
                )
            }
        }
    }
    if (cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current) {
        cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold(
            title = "稍后再看",
            compact = LocalWindowLayout.current.heightCompact,
            content = body,
        )
    } else {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = "稍后再看",
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                )
            },
            content = body,
        )
    }
}
