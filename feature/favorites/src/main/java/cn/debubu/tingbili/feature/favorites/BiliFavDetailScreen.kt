package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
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
import cn.debubu.tingbili.core.biliui.BiliVideoList
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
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
class BiliFavDetailViewModel @Inject constructor(
    private val repo: BiliRepository,
    val auth: AuthRepository,
    player: PlayerManager,
) : ViewModel() {
    /** BV 来源队列的 BV 号（收藏夹队列时为空）：只认来源，夹队列播到的曲不在此标 */
    val currentBvid: StateFlow<String?> = player.state
        .map { s -> s.currentTrack?.takeIf { s.sourceFolderId == null }?.bvid }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** 是否真正在播（决定封面音波动画还是静止） */
    val isPlaying: StateFlow<Boolean> = player.state
        .map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val session = auth.sessionFlow

    /**
     * 单列详情列表滚动状态随 VM 持有：嵌入三区（D2）点视频进域外详情再返回时 embedded 翻转
     * 导致页面分支切树，页内 rememberSaveable 的 LazyListState 会丢位而回顶；VM 持有后保持。
     */
    val listState = LazyListState()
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
    private val _title = MutableStateFlow("")
    /** 当前绑定收藏夹标题（bind 时同步更新，页面标题优先取此值）。 */
    val boundTitle: StateFlow<String> = _title.asStateFlow()
    private var pn = 1
    private var mediaId = 0L

    // 竞态防护：每次 bind/load 递增 generation 并取消旧请求；旧响应回来后按 generation 丢弃
    private var generation = 0
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    fun bind(mediaId: Long, title: String? = null) {
        if (title != null) _title.value = title
        if (this.mediaId != mediaId) {
            this.mediaId = mediaId
            _list.value = emptyList()
            _hasMore.value = false
            _loadingMore.value = false
            _error.value = null
            pn = 1
            // 换收藏夹列表回到顶部：避免新夹列表沿用旧 listState 锚点位置
            listState.requestScrollToItem(0)
            load(reset = true)
        }
    }

    fun load() {
        load(reset = true)
    }

    private fun load(reset: Boolean) {
        if (mediaId == 0L) return
        val folderId = mediaId
        generation += 1
        val gen = generation
        loadJob?.cancel()
        loadMoreJob?.cancel()
        _loadingMore.value = false
        if (reset) {
            pn = 1
            // 保留刷新前的 hasMore：刷新失败时仍可继续翻页，不被永久锁死
        }
        _loading.value = true
        _error.value = null
        loadJob = viewModelScope.launch {
            when (val r = repo.getFavMedias(folderId, pn = 1, ps = 20)) {
                is Result.Success -> {
                    if (gen != generation) return@launch
                    _list.value = r.data.first
                    _hasMore.value = r.data.second
                    pn = 1
                }
                is Result.Error -> if (gen == generation) {
                    _error.value = r.msg.ifBlank { "加载失败" }
                }
            }
            if (gen == generation) _loading.value = false
        }
    }

    fun loadMore() {
        if (_loading.value || !_hasMore.value || _loadingMore.value) return
        val folderId = mediaId
        if (folderId == 0L) return
        val gen = generation
        val nextPage = pn + 1
        _loadingMore.value = true
        loadMoreJob = viewModelScope.launch {
            when (val r = repo.getFavMedias(folderId, pn = nextPage, ps = 20)) {
                is Result.Success -> {
                    if (gen != generation) return@launch
                    // B 站翻页可能重复返回同一 BV：按 bvid 去重，避免 LazyColumn 重复 key 崩溃
                    val seen = _list.value.mapTo(HashSet()) { it.bvid }
                    _list.value = _list.value + r.data.first.filter { seen.add(it.bvid) }
                    _hasMore.value = r.data.second
                    pn = nextPage
                }
                is Result.Error -> if (gen == generation) {
                    _error.value = r.msg.ifBlank { "加载失败" }
                }
            }
            if (gen == generation) _loadingMore.value = false
        }
    }
}

/**
 * B 站收藏夹详情页（`BiliFavDetailRoute(mediaId, title)`）：单列 [BiliVideoList]
 * （宽度限 readingMaxWidth 居中），列表绑定以路由参数 [mediaId] 为准。
 * 嵌入三区右面板（D2）走 PaneHeader 返回箭头回列表，单栏走全幅顶栏（带返回箭头）；
 * 页内不再自建独立 List-Detail（L-25/D-01：该分支在现行壳层下恒不可达，已删除）。
 */
@Composable
fun BiliFavDetailScreen(
    mediaId: Long,
    title: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    onLogin: () -> Unit,
    vm: BiliFavDetailViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    if (session == null) {
        BiliNoAuthGate(
            title = title.ifBlank { "收藏详情" },
            onBack = onBack,
            onLogin = onLogin,
            embeddedBackArrow = true,
        )
        return
    }
    LaunchedEffect(mediaId, title) {
        vm.bind(mediaId = mediaId, title = title)
    }
    BiliFavDetailSingleScreen(
        title = title,
        onBack = onBack,
        onVideoClick = onVideoClick,
        vm = vm,
    )
}

@Composable
private fun BiliFavDetailSingleScreen(
    title: String,
    onBack: () -> Unit,
    onVideoClick: (String) -> Unit,
    vm: BiliFavDetailViewModel,
) {
    val loading by vm.loading.collectAsStateWithLifecycle()
    val loadingMore by vm.loadingMore.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val list by vm.list.collectAsStateWithLifecycle()
    val hasMore by vm.hasMore.collectAsStateWithLifecycle()
    val currentBvid by vm.currentBvid.collectAsStateWithLifecycle()
    val isPlaying by vm.isPlaying.collectAsStateWithLifecycle()
    val boundTitle by vm.boundTitle.collectAsStateWithLifecycle()
    val displayTitle = boundTitle.ifBlank { title }.ifBlank { "收藏详情" }
    val body: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .centeredContentWidth(TingBiliDimens.readingMaxWidth),
            ) {
                when {
                    loading && list.isEmpty() -> Box(
                        Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    error != null && list.isEmpty() -> BiliErrorBox(
                        message = error ?: "加载失败",
                        onRetry = { vm.load() },
                    )

                    else -> BiliVideoList(
                        list = list,
                        hasMore = hasMore,
                        loadingMore = loadingMore,
                        onLoadMore = { vm.loadMore() },
                        onItemClick = { onVideoClick(it.bvid) },
                        emptyText = "该收藏夹暂无视频",
                        currentBvid = currentBvid,
                        isPlaying = isPlaying,
                        state = vm.listState,
                    )
                }
            }
        }
    }
    // Q5/T4 嵌入右面板（D2）：PaneHeader 返回箭头+收藏夹名标题回列表；单栏维持全幅顶栏不变。
    if (cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current) {
        cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold(
            title = displayTitle,
            onBack = onBack,
            compact = LocalWindowLayout.current.heightCompact,
            content = body,
        )
    } else {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = displayTitle,
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                )
            },
            content = body,
        )
    }
}
