package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 楼中楼详情页（抄 PiliPlus VideoReplyReplyPanel 的结构，精简成独立页）。
 *
 * 结构对位：楼主头部（不挂预览盒）→ 粗分割线 → 「相关回复共 X 条」→ 子评论列表 → 底部翻页。
 * - 窄窗 / 2x：保持原单列 720dp 阅读列路由页；
 * - 宽窗 L/H（fontScale≤1.3）：List-Detail 双栏——左栏复用评论列表（定位并高亮当前 root），
 *   右栏本页回复内容；左栏点击其他评论页内换 root（不导航/不堆栈），返回/关闭 X 回评论页。
 * PiliPlus 还有排序切换 / 查看对话 / 对话列表，REST 语义不明 + 只读，先不抄。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentRepliesScreen(
    onBack: () -> Unit = {},
    viewModel: CommentRepliesViewModel = hiltViewModel(),
) {
    val videoTitle = viewModel.videoTitle.takeIf { it.isNotBlank() }
    if (commentListDetailEnabled(LocalWindowLayout.current)) {
        CommentRepliesSplitScreen(
            videoTitle = videoTitle,
            repliesViewModel = viewModel,
            onBack = onBack,
        )
        return
    }
    val state by viewModel.ui.collectAsStateWithLifecycle()
    val compactHeight = LocalCompactHeight.current
    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "评论详情",
                subtitle = videoTitle,
                navigationIcon = { BackNavIcon(onBack = onBack) },
                // H 紧凑高度常驻顶栏，返回/标题滚动不隐藏
                compactScrollAway = false,
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 矮窗顶栏隐藏 subtitle 时，正文顶部补视频标题上下文
            if (compactHeight && videoTitle != null) {
                CommentVideoTitleLine(
                    text = videoTitle,
                    modifier = Modifier.centeredContentWidth(TingBiliDimens.readingMaxWidth),
                )
            }
            CommentThreadContent(
                root = state.root,
                replies = state.replies,
                total = state.total,
                upMid = state.upMid,
                loading = state.loading,
                loadingMore = state.loadingMore,
                end = state.end,
                error = state.error,
                appendError = state.appendError,
                expandedIds = viewModel.expandedCommentIds,
                onToggleExpand = viewModel::toggleExpanded,
                onLoadMore = viewModel::loadMore,
                onRetry = viewModel::reload,
                onRetryLoadMore = viewModel::retryLoadMore,
                singleColumn = true,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
        }
    }
}
