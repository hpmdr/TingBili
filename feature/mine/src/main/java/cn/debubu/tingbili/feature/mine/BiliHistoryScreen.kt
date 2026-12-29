package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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

    fun load() {
        _loading.value = true
        _error.value = null
        viewModelScope.launch {
            when (val r = repo.getBiliHistory(ps = 20, max = 0L, viewAt = 0L)) {
                is cn.debubu.tingbili.core.data.Result.Error -> _error.value = r.msg
                is cn.debubu.tingbili.core.data.Result.Success -> {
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
            _loading.value = false
        }
    }

    fun loadMore() {
        if (!_hasMore.value || _loadingMore.value) return
        _loadingMore.value = true
        viewModelScope.launch {
            when (val r = repo.getBiliHistory(ps = 20, max = nextMax, viewAt = nextViewAt)) {
                is cn.debubu.tingbili.core.data.Result.Error -> Unit
                is cn.debubu.tingbili.core.data.Result.Success -> {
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
            _loadingMore.value = false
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
    LaunchedEffect(Unit) { vm.load() }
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
