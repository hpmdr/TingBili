package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.PaneHeader
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import kotlinx.coroutines.launch

/**
 * 宽窗楼中楼 List-Detail（路由复用，不新增路由/不堆栈）：
 * - 左栏：48dp 页头（返回 + "评论" + 1 行视频标题）+ 共享评论列表（本路由 SavedStateHandle 的 aid/title/upMid
 *   另起 [CommentViewModel] 加载；当前 root 高亮；进入时尽量定位当前 root）；
 * - 右栏：PaneHeader "评论详情"+关闭 + [CommentThreadContent]（本路由 [CommentRepliesViewModel]）；
 * - 左栏点击其他评论走 [CommentRepliesViewModel.openRoot] 页内替换右栏；返回/关闭 X 回评论页；
 * - 排序切换只重载左栏（右栏线程保留，与评论页双栏决策一致）。
 */
@Composable
internal fun CommentRepliesSplitScreen(
    videoTitle: String?,
    repliesViewModel: CommentRepliesViewModel,
    onBack: () -> Unit,
    masterViewModel: CommentViewModel = hiltViewModel(),
) {
    val masterState by masterViewModel.ui.collectAsStateWithLifecycle()
    val repliesState by repliesViewModel.ui.collectAsStateWithLifecycle()
    // 左栏滚动状态提升：右栏换 root 时左栏列表不重建、位置保持
    val masterListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var initialLocateDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(masterState.comments) {
        if (initialLocateDone || masterState.comments.isEmpty()) return@LaunchedEffect
        initialLocateDone = true
        val index = masterState.comments.indexOfFirst { it.rpid == repliesViewModel.currentRootRpid }
        if (index > 0) masterListState.scrollToItem(index)
    }
    TingBiliScaffold { padding ->
        // 双栏不显示整页顶栏：内容贴状态栏下方，左右 pane 页头均 48dp 起
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().padding(padding).statusBarsPadding(),
        ) {
            val widths = resolveCommentSplitWidths(maxWidth)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AdaptiveSplitLayout(
                    split = true,
                    modifier = Modifier.width(widths.total).fillMaxHeight(),
                    leftPaneWidth = widths.left,
                    leftPane = {
                        Column(modifier = Modifier.fillMaxSize()) {
                            CommentRepliesMasterHeader(videoTitle = videoTitle, onBack = onBack)
                            CommentMasterPane(
                                state = masterState,
                                onSort = { sort ->
                                    if (masterState.sort != sort) {
                                        masterViewModel.setSort(sort)
                                        scope.launch { masterListState.scrollToItem(0) }
                                    }
                                },
                                onLoadMore = masterViewModel::loadMore,
                                onRetryLoadMore = masterViewModel::retryLoadMore,
                                onRetry = masterViewModel::reload,
                                onOpenReplies = { comment -> repliesViewModel.openRoot(comment.rpid) },
                                expandedIds = masterViewModel.expandedCommentIds,
                                onToggleExpand = masterViewModel::toggleExpanded,
                                listState = masterListState,
                                singleColumn = false,
                                selectedRpid = repliesViewModel.currentRootRpid,
                                onRowClick = { comment -> repliesViewModel.openRoot(comment.rpid) },
                            )
                        }
                    },
                    rightPane = {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PaneHeader(title = "评论详情", onClose = onBack)
                            CommentThreadContent(
                                root = repliesState.root,
                                replies = repliesState.replies,
                                total = repliesState.total,
                                upMid = repliesState.upMid,
                                loading = repliesState.loading,
                                loadingMore = repliesState.loadingMore,
                                end = repliesState.end,
                                error = repliesState.error,
                                appendError = repliesState.appendError,
                                expandedIds = repliesViewModel.expandedCommentIds,
                                onToggleExpand = repliesViewModel::toggleExpanded,
                                onLoadMore = repliesViewModel::loadMore,
                                onRetry = repliesViewModel::reload,
                                onRetryLoadMore = repliesViewModel::retryLoadMore,
                                singleColumn = false,
                                modifier = Modifier.fillMaxWidth().weight(1f),
                            )
                        }
                    },
                    singlePane = {},
                )
            }
        }
    }
}
