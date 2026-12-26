package cn.debubu.tingbili.feature.detail

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.PaneHeader
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.data.bilibili.model.BiliComment
import cn.debubu.tingbili.data.bilibili.model.CommentSort
import kotlinx.coroutines.launch

/** 详情页 → 评论页要带的信息：aid 是评论接口的 oid，标题/UP 只用于评论页头部与 UP 标 */
data class CommentTarget(
    val bvid: String,
    val aid: Long,
    val title: String,
    val upMid: Long,
)

/**
 * BV 评论页（详情页右上角「…」→ 查看 BV 评论）。
 *
 * 只读：展示根评论 + 楼中楼预览，支持热门/最新切换与游标翻页。
 * - 窄窗 / 2x：保持原单列 720dp 阅读列；点预览盒/回复数进楼中楼详情页（[onOpenReplies] 路由）。
 * - 宽窗 L/H（fontScale≤1.3）：List-Detail 双栏，页级顶栏跨两栏；左栏评论列表（选中高亮），
 *   右栏选中评论的楼中楼线程（页内切换，不新增路由）；返回键先收右栏再退页。
 * 不做点赞/回复（需要 csrf + 登录态，等真要做再补）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentScreen(
    onBack: () -> Unit = {},
    onOpenReplies: (aid: Long, title: String, upMid: Long, root: BiliComment) -> Unit = { _, _, _, _ -> },
    viewModel: CommentViewModel = hiltViewModel(),
) {
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val selectedRoot by viewModel.selectedRoot.collectAsStateWithLifecycle()
    val threadUi by viewModel.threadUi.collectAsStateWithLifecycle()
    val window = LocalWindowLayout.current
    val split = commentListDetailEnabled(window)
    val compactHeight = LocalCompactHeight.current
    val videoTitle = viewModel.videoTitle.takeIf { it.isNotBlank() }
    // 左栏滚动状态提到 Screen：右栏开关/加载不重建左栏列表，位置保持
    val masterListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val onSort: (CommentSort) -> Unit = { sort ->
        if (state.sort != sort) {
            viewModel.setSort(sort)
            scope.launch { masterListState.scrollToItem(0) }
        }
    }
    // 双栏右栏打开时返回先收右栏；再按一次才退页（窄窗不拦截，保持原返回栈）
    BackHandler(enabled = split && selectedRoot != null) { viewModel.closeThread() }

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "评论",
                // 评论接口不带视频标题：详情页带过来，长标题靠 TopAppBar 自己省略
                subtitle = videoTitle,
                navigationIcon = { BackNavIcon(onBack = onBack) },
                // H 紧凑高度常驻顶栏：双栏左列表滚动时返回/标题不随滚动隐藏（R1 真机 P2 修正）
                compactScrollAway = false,
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (split) {
                CommentSplitContent(
                    state = state,
                    selectedRoot = selectedRoot,
                    threadUi = threadUi,
                    compactHeight = compactHeight,
                    videoTitle = videoTitle,
                    masterListState = masterListState,
                    onSort = onSort,
                    onLoadMore = viewModel::loadMore,
                    onRetryLoadMore = viewModel::retryLoadMore,
                    onReload = viewModel::reload,
                    onOpenThread = viewModel::openThread,
                    onCloseThread = viewModel::closeThread,
                    onRetryThread = viewModel::retryThread,
                    onLoadMoreThread = viewModel::loadMoreThread,
                    onRetryThreadLoadMore = viewModel::retryThreadLoadMore,
                    expandedIds = viewModel.expandedCommentIds,
                    onToggleExpand = viewModel::toggleExpanded,
                )
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 矮窗顶栏会隐藏 subtitle：正文顶部补一行视频标题，避免丢失「这条评论属于哪个视频」上下文
                    if (compactHeight && videoTitle != null) {
                        CommentVideoTitleLine(
                            text = videoTitle,
                            modifier = Modifier.centeredContentWidth(TingBiliDimens.readingMaxWidth),
                        )
                    }
                    CommentMasterPane(
                        state = state,
                        onSort = onSort,
                        onLoadMore = viewModel::loadMore,
                        onRetryLoadMore = viewModel::retryLoadMore,
                        onRetry = viewModel::reload,
                        onOpenReplies = { root ->
                            onOpenReplies(state.aid, viewModel.videoTitle, state.upMid, root)
                        },
                        expandedIds = viewModel.expandedCommentIds,
                        onToggleExpand = viewModel::toggleExpanded,
                        listState = masterListState,
                        singleColumn = true,
                    )
                }
            }
        }
    }
}

/** 宽窗 List-Detail：左 40% 评论列表（选中高亮）+ 1dp 分隔 + 右 60% 选中评论线程/未选占位。 */
@Composable
private fun CommentSplitContent(
    state: CommentUiState,
    selectedRoot: BiliComment?,
    threadUi: CommentThreadUiState,
    compactHeight: Boolean,
    videoTitle: String?,
    masterListState: LazyListState,
    onSort: (CommentSort) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onReload: () -> Unit,
    onOpenThread: (BiliComment) -> Unit,
    onCloseThread: () -> Unit,
    onRetryThread: () -> Unit,
    onLoadMoreThread: () -> Unit,
    onRetryThreadLoadMore: () -> Unit,
    expandedIds: Set<Long>,
    onToggleExpand: (Long) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widths = resolveCommentSplitWidths(maxWidth)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AdaptiveSplitLayout(
                split = true,
                modifier = Modifier.width(widths.total).fillMaxHeight(),
                leftPaneWidth = widths.left,
                leftPane = {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (compactHeight && videoTitle != null) {
                            CommentVideoTitleLine(text = videoTitle, modifier = Modifier.fillMaxWidth())
                        }
                        CommentMasterPane(
                            state = state,
                            onSort = onSort,
                            onLoadMore = onLoadMore,
                            onRetryLoadMore = onRetryLoadMore,
                            onRetry = onReload,
                            onOpenReplies = onOpenThread,
                            expandedIds = expandedIds,
                            onToggleExpand = onToggleExpand,
                            listState = masterListState,
                            singleColumn = false,
                            selectedRpid = selectedRoot?.rpid,
                            onRowClick = onOpenThread,
                        )
                    }
                },
                rightPane = {
                    if (selectedRoot == null) {
                        CommentThreadPlaceholder()
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PaneHeader(title = "评论详情", onClose = onCloseThread)
                            CommentThreadContent(
                                root = threadUi.root,
                                replies = threadUi.replies,
                                total = threadUi.total,
                                upMid = threadUi.upMid.takeIf { it > 0L } ?: state.upMid,
                                loading = threadUi.loading,
                                loadingMore = threadUi.loadingMore,
                                end = threadUi.end,
                                error = threadUi.error,
                                appendError = threadUi.appendError,
                                expandedIds = expandedIds,
                                onToggleExpand = onToggleExpand,
                                onLoadMore = onLoadMoreThread,
                                onRetry = onRetryThread,
                                onRetryLoadMore = onRetryThreadLoadMore,
                                singleColumn = false,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    }
                },
                singlePane = {},
            )
        }
    }
}
