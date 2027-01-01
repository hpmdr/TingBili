package cn.debubu.tingbili.feature.detail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.model.BiliComment
import cn.debubu.tingbili.data.bilibili.model.CommentSort
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommentUiState(
    val sort: CommentSort = CommentSort.HOT,
    val comments: List<BiliComment> = emptyList(),
    val total: Int = 0,
    val upMid: Long = 0,
    /** resolveAid 后的真实 oid：楼中楼详情页要拿它调 reply/reply */
    val aid: Long = 0,
    /** 首屏 / 切换排序中：整页转圈 */
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val end: Boolean = false,
    /** 首屏失败（整页错误 + 重试） */
    val error: String? = null,
    /** 加载更多失败：列表保留，底部给重试 */
    val appendError: String? = null,
)

/**
 * 宽窗 List-Detail 右栏线程状态（评论页内打开，不新增路由/返回栈）。
 * 与主列表状态隔离：左栏排序/分页/展开不影响右栏，右栏加载也不阻塞左栏。
 */
data class CommentThreadUiState(
    val root: BiliComment? = null,
    val replies: List<BiliComment> = emptyList(),
    val total: Int = 0,
    val upMid: Long = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val end: Boolean = false,
    val error: String? = null,
    val appendError: String? = null,
)

/**
 * BV 评论列表：游标分页 + 热门/最新切换。
 *
 * aid 由详情页带进来（路由参数）；缺失时用 bvid 走一次 view 接口兜底——
 * 那条请求命中 BiliRepository 的 5 分钟内存 memo，从详情页进来等于不花网络。
 */
@HiltViewModel
class CommentViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repo: BiliRepository,
) : ViewModel() {

    private val bvid: String = savedStateHandle["bvid"] ?: ""
    private val routeAid: Long = savedStateHandle["aid"] ?: 0L

    /** 副标题用：评论接口不带视频标题，从详情页带过来 */
    val videoTitle: String = savedStateHandle["title"] ?: ""

    private val routeUpMid: Long = savedStateHandle["upMid"] ?: 0L

    private val _ui = MutableStateFlow(CommentUiState())
    val ui: StateFlow<CommentUiState> = _ui.asStateFlow()

    private var nextOffset = ""
    private var generation = 0
    private var loadJob: Job? = null

    /** 长评展开的 rpid 集合：放 VM 以跨 600dp 壳分支/转屏保留展开态 */
    var expandedCommentIds by mutableStateOf<Set<Long>>(emptySet())

    // ---- 宽窗 List-Detail 右栏（选中评论的楼中楼线程），与主列表互不干扰 ----
    private val _selectedRoot = MutableStateFlow<BiliComment?>(null)
    val selectedRoot: StateFlow<BiliComment?> = _selectedRoot.asStateFlow()

    private val _threadUi = MutableStateFlow(CommentThreadUiState())
    val threadUi: StateFlow<CommentThreadUiState> = _threadUi.asStateFlow()

    private var threadGeneration = 0
    private var threadPageNum = 1
    private var threadJob: Job? = null

    /** 打开右栏线程：同一 root 幂等不重置；切换 root 取消旧请求并从头拉第一页 */
    fun openThread(root: BiliComment) {
        if (root.rpid <= 0L) return
        if (_selectedRoot.value?.rpid == root.rpid) return
        _selectedRoot.value = root
        reloadThread()
    }

    /** 关闭右栏：清空选中与线程状态，在途请求靠 generation 丢弃 */
    fun closeThread() {
        if (_selectedRoot.value == null && _threadUi.value == CommentThreadUiState()) return
        threadJob?.cancel()
        threadGeneration++
        _selectedRoot.value = null
        _threadUi.value = CommentThreadUiState()
    }

    /** 右栏首屏失败重试：保持当前选中 root 重新拉第一页 */
    fun retryThread() {
        if (_selectedRoot.value == null) return
        reloadThread()
    }

    private fun reloadThread() {
        val root = _selectedRoot.value ?: return
        threadJob?.cancel()
        val gen = ++threadGeneration
        threadPageNum = 1
        _threadUi.value = CommentThreadUiState(root = root, loading = true)
        threadJob = viewModelScope.launch {
            val aid = resolveAidForThread()
            if (aid <= 0L) {
                if (gen == threadGeneration) {
                    _threadUi.update { it.copy(loading = false, error = "评论不存在或已被删除") }
                }
                return@launch
            }
            when (val result = repo.getCommentReplies(aid, root.rpid, pn = 1)) {
                is Result.Success -> if (gen == threadGeneration) {
                    val page = result.data
                    threadPageNum = page.pageNum
                    _threadUi.update {
                        it.copy(
                            root = page.root,
                            replies = page.replies,
                            total = page.total,
                            upMid = _ui.value.upMid.takeIf { mid -> mid > 0L }
                                ?: routeUpMid.takeIf { mid -> mid > 0L }
                                ?: page.upMid,
                            loading = false,
                            end = page.isEnd,
                        )
                    }
                }
                is Result.Error -> if (gen == threadGeneration) {
                    _threadUi.update {
                        it.copy(loading = false, error = result.msg.ifBlank { "评论加载失败" })
                    }
                }
            }
        }
    }

    /** 右栏上拉触底：同一时刻只允许一个追加请求，到底/首屏未完成时忽略 */
    fun loadMoreThread() {
        val state = _threadUi.value
        val root = _selectedRoot.value ?: return
        if (state.loading || state.loadingMore || state.end || state.appendError != null) return
        val gen = threadGeneration
        val next = threadPageNum + 1
        _threadUi.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            val aid = resolveAidForThread()
            if (aid <= 0L) {
                if (gen == threadGeneration) {
                    _threadUi.update {
                        it.copy(loadingMore = false, appendError = "评论不存在或已被删除")
                    }
                }
                return@launch
            }
            when (val result = repo.getCommentReplies(aid, root.rpid, pn = next)) {
                is Result.Success -> if (gen == threadGeneration) {
                    val page = result.data
                    threadPageNum = page.pageNum
                    _threadUi.update {
                        // pn 翻页理论上不重复，按 rpid 去重兜底
                        val merged = (it.replies + page.replies).distinctBy { c -> c.rpid }
                        it.copy(
                            replies = merged,
                            total = page.total,
                            loadingMore = false,
                            end = page.isEnd,
                        )
                    }
                }
                is Result.Error -> if (gen == threadGeneration) {
                    _threadUi.update {
                        it.copy(
                            loadingMore = false,
                            appendError = result.msg.ifBlank { "评论加载失败" },
                        )
                    }
                }
            }
        }
    }

    /** 右栏加载更多失败后点重试：先清掉错误标记再复用同一入口 */
    fun retryThreadLoadMore() {
        val state = _threadUi.value
        if (state.loading || state.loadingMore || state.appendError == null) return
        _threadUi.update { it.copy(appendError = null) }
        loadMoreThread()
    }

    private suspend fun resolveAidForThread(): Long =
        _ui.value.aid.takeIf { it > 0L } ?: resolveAid()

    fun toggleExpanded(rpid: Long) {
        expandedCommentIds = if (rpid in expandedCommentIds) {
            expandedCommentIds - rpid
        } else {
            expandedCommentIds + rpid
        }
    }

    init {
        reload()
    }

    fun setSort(sort: CommentSort) {
        if (_ui.value.sort == sort) return
        // 切排序会重排/重拉左列表，旧选中线程不再对应新列表可见区（L-20）：
        // 在 VM 内统一关闭右栏（清 _selectedRoot/_threadUi、取消 threadJob 并推进 threadGeneration 防回写）。
        closeThread()
        _ui.update { it.copy(sort = sort) }
        reload()
    }

    /** 首屏 / 重试 / 换排序：清空列表从头拉。in-flight 请求靠 [generation] 丢弃过期结果。 */
    fun reload() {
        loadJob?.cancel()
        val gen = ++generation
        nextOffset = ""
        val sort = _ui.value.sort
        _ui.update {
            it.copy(
                comments = emptyList(),
                loading = true,
                loadingMore = false,
                end = false,
                error = null,
                appendError = null,
            )
        }
        loadJob = viewModelScope.launch {
            val aid = resolveAid()
            if (aid <= 0L) {
                if (gen == generation) _ui.update { it.copy(loading = false, error = "BV 号无效，暂时读不到评论") }
                return@launch
            }
            when (val result = repo.getComments(aid, sort, offset = "")) {
                is Result.Success -> if (gen == generation) {
                    val page = result.data
                    nextOffset = page.nextOffset
                    _ui.update {
                        it.copy(
                            comments = page.comments,
                            total = page.total,
                            upMid = routeUpMid.takeIf { mid -> mid > 0 } ?: page.upMid,
                            aid = aid,
                            loading = false,
                            end = page.isEnd,
                        )
                    }
                }
                is Result.Error -> if (gen == generation) {
                    _ui.update { it.copy(loading = false, error = result.msg.ifBlank { "评论加载失败" }) }
                }
            }
        }
    }

    /** 上拉触底：同一时刻只允许一个追加请求，到底/首屏未完成时直接忽略 */
    fun loadMore() {
        val state = _ui.value
        if (state.loading || state.loadingMore || state.end || state.appendError != null) return
        val gen = generation
        val offset = nextOffset
        if (offset.isBlank()) return
        _ui.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            val aid = resolveAid()
            if (aid <= 0L) {
                if (gen == generation) _ui.update { it.copy(loadingMore = false, appendError = "BV 号无效") }
                return@launch
            }
            when (val result = repo.getComments(aid, state.sort, offset)) {
                is Result.Success -> if (gen == generation) {
                    val page = result.data
                    nextOffset = page.nextOffset
                    _ui.update {
                        // 游标分页理论上不重复，热门排序偶有榜单挪位，按 rpid 去重兜底
                        val merged = (it.comments + page.comments).distinctBy { c -> c.rpid }
                        it.copy(
                            comments = merged,
                            total = page.total,
                            loadingMore = false,
                            end = page.isEnd,
                        )
                    }
                }
                is Result.Error -> if (gen == generation) {
                    _ui.update { it.copy(loadingMore = false, appendError = result.msg.ifBlank { "评论加载失败" }) }
                }
            }
        }
    }

    /** 加载更多失败后点重试：先清掉错误标记再复用同一入口 */
    fun retryLoadMore() {
        if (_ui.value.appendError == null) return
        _ui.update { it.copy(appendError = null) }
        loadMore()
    }

    private suspend fun resolveAid(): Long =
        routeAid.takeIf { it > 0L } ?: when (val r = repo.getViewDetail(bvid)) {
            is Result.Success -> r.data.aid
            is Result.Error -> 0L
        }
}
