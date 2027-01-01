package cn.debubu.tingbili.feature.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.model.BiliComment
import cn.debubu.tingbili.data.bilibili.model.CommentSort
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 评论页 / 楼中楼页共享的 master / thread 窗格（R1b List-Detail）。
 *
 * - [CommentMasterPane]：排序栏（吸顶，background + 底分隔，FilterChip M3 默认）+ 评论列表 / 分页 / 空错加载；
 *   单列模式阅读列居中 720dp，双栏窗格内占满 pane 不二次限宽；
 * - [CommentThreadContent]：楼主全文置顶卡 + 粗分隔 + 相关回复计数 + 回复列表 + 分页 footer；
 *   单列模式同样 720dp 居中，窗格内满宽；
 * - 两处均消费 `MiniPlayerClearance` 做底部避让；列表滚动状态由调用方 hoist（master）或内部按 root 重置（thread）。
 * - 长评展开/回复数/预览盒入口沿用 [CommentRow]。
 */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CommentMasterPane(
    state: CommentUiState,
    onSort: (CommentSort) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenReplies: (BiliComment) -> Unit,
    expandedIds: Set<Long>,
    onToggleExpand: (Long) -> Unit,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    singleColumn: Boolean = true,
    selectedRpid: Long? = null,
    onRowClick: ((BiliComment) -> Unit)? = null,
) {
    val widthModifier = if (singleColumn) {
        Modifier.centeredContentWidth(TingBiliDimens.readingMaxWidth)
    } else {
        Modifier.fillMaxWidth()
    }
    Column(modifier = modifier.fillMaxSize()) {
        CommentSortBar(
            sort = state.sort,
            total = state.total,
            onSort = onSort,
            modifier = widthModifier,
        )
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val error = state.error
            when {
                state.loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                error != null -> CommentErrorBlock(
                    message = error,
                    onRetry = onRetry,
                    modifier = Modifier.align(Alignment.Center),
                )
                state.comments.isEmpty() -> Text(
                    text = "暂无评论",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> CommentList(
                    state = state,
                    onLoadMore = onLoadMore,
                    onRetryLoadMore = onRetryLoadMore,
                    onOpenReplies = onOpenReplies,
                    expandedIds = expandedIds,
                    onToggleExpand = onToggleExpand,
                    listState = listState,
                    singleColumn = singleColumn,
                    selectedRpid = selectedRpid,
                    onRowClick = onRowClick,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CommentSortBar(
    sort: CommentSort,
    total: Int,
    onSort: (CommentSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TingBiliDimens.space4, vertical = TingBiliDimens.space1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (total > 0) "共 ${formatCommentCount(total.toLong())} 条评论" else "评论",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FilterChip(
                selected = sort == CommentSort.HOT,
                onClick = { onSort(CommentSort.HOT) },
                label = { Text("热门") },
            )
            Spacer(Modifier.width(TingBiliDimens.space2))
            FilterChip(
                selected = sort == CommentSort.LATEST,
                onClick = { onSort(CommentSort.LATEST) },
                label = { Text("最新") },
            )
        }
        // 排序栏固定在列表上方（等效吸顶），背景 + 底分隔避免滚动内容贴脸
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    }
}

@Composable
private fun CommentList(
    state: CommentUiState,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    onOpenReplies: (BiliComment) -> Unit,
    expandedIds: Set<Long>,
    onToggleExpand: (Long) -> Unit,
    listState: LazyListState,
    singleColumn: Boolean,
    selectedRpid: Long?,
    onRowClick: ((BiliComment) -> Unit)?,
) {
    // 触底前 3 个列表项就预取，滚动不会明显顿一下；等待首次布局后再判，避免空列表误触发
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            total > 0 && last >= total - 3
        }.distinctUntilChanged().collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
    val listModifier = if (singleColumn) {
        Modifier.fillMaxHeight().centeredContentWidth(TingBiliDimens.readingMaxWidth)
    } else {
        Modifier.fillMaxSize()
    }
    LazyColumn(
        state = listState,
        modifier = listModifier,
        contentPadding = PaddingValues(
            start = TingBiliDimens.space4,
            end = TingBiliDimens.space4,
            bottom = TingBiliDimens.space4 + MiniPlayerClearance,
        ),
    ) {
        items(items = state.comments, key = { it.rpid }) { comment ->
            CommentRow(
                comment = comment,
                upMid = state.upMid,
                onOpenReplies = onOpenReplies,
                expanded = comment.rpid in expandedIds,
                onToggleExpand = onToggleExpand,
                selected = selectedRpid != null && comment.rpid == selectedRpid,
                onRowClick = onRowClick?.let { click -> { click(comment) } },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
        item(key = "comment-footer") {
            CommentFooter(
                loadingMore = state.loadingMore,
                appendError = state.appendError,
                end = state.end,
                onRetry = onRetryLoadMore,
            )
        }
    }
}

/**
 * 楼中楼正文（评论页右栏与评论详情页共用）：
 * 首屏 loading / error / 评论被删 / 正常列表；楼主全文置顶卡 + 粗分隔 + 计数 + 回复 + 分页 footer。
 */
@Composable
internal fun CommentThreadContent(
    root: BiliComment?,
    replies: List<BiliComment>,
    total: Int,
    upMid: Long,
    loading: Boolean,
    loadingMore: Boolean,
    end: Boolean,
    error: String?,
    appendError: String?,
    expandedIds: Set<Long>,
    onToggleExpand: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRetryLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
    singleColumn: Boolean = false,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when {
            loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            error != null -> CommentErrorBlock(
                message = error,
                onRetry = onRetry,
                modifier = Modifier.align(Alignment.Center),
            )
            root == null -> Text(
                text = "评论可能已被删除",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center),
            )
            else -> CommentThreadList(
                root = root,
                replies = replies,
                total = total,
                upMid = upMid,
                loadingMore = loadingMore,
                end = end,
                appendError = appendError,
                expandedIds = expandedIds,
                onToggleExpand = onToggleExpand,
                onLoadMore = onLoadMore,
                onRetryLoadMore = onRetryLoadMore,
                singleColumn = singleColumn,
            )
        }
    }
}

/**
 * 楼中楼头部「相关回复共 X 条」的计数口径（L-19）：取大值兜底。
 * 根评论 [BiliComment.replyCount] 与主列表预览盒「共 X 条回复」同源
 * （主列表根评论 count/rcount 口径），故同源优先、使左右一致；
 * 但若详情 root 的 count/rcount 陈旧或偏小而 [pageTotal]（回复接口 `page.count`，
 * 即 VM 的 `total`）更大，头部不能小于实际可加载条数，故返回两者最大值；
 * 根计数为 0/缺失（root 为 null 或未带 count/rcount）视为无、自然落到 pageTotal，
 * 两者皆无时返回 0，头部沿用既有「相关回复」无数字文案。
 * 本函数只派生显示值，不回写 VM 的 page 数据：回复列表与 `end` 仍由接口 page 驱动。
 */
internal fun resolveThreadHeaderCount(root: BiliComment?, pageTotal: Int): Int {
    val rootCount = if (root == null) 0 else root.replyCount.takeIf { it > 0 } ?: 0
    val safePageTotal = pageTotal.takeIf { it > 0 } ?: 0
    return maxOf(rootCount, safePageTotal)
}

@Composable
private fun CommentThreadList(
    root: BiliComment,
    replies: List<BiliComment>,
    total: Int,
    upMid: Long,
    loadingMore: Boolean,
    end: Boolean,
    appendError: String?,
    expandedIds: Set<Long>,
    onToggleExpand: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRetryLoadMore: () -> Unit,
    singleColumn: Boolean,
) {
    val listState = rememberLazyListState()
    // 触底前 3 个列表项就预取，滚动不会明显顿一下
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val totalItems = info.totalItemsCount
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && last >= totalItems - 3
        }.distinctUntilChanged().collect { nearEnd -> if (nearEnd) onLoadMore() }
    }
    val listModifier = if (singleColumn) {
        Modifier.fillMaxHeight().centeredContentWidth(TingBiliDimens.readingMaxWidth)
    } else {
        Modifier.fillMaxSize()
    }
    // 头部计数与预览同源取 root.replyCount，偏小时以 pageTotal 取大兜底（L-19）；分页仍走 VM 的 page 数据
    val headerCount = resolveThreadHeaderCount(root, total)
    LazyColumn(
        state = listState,
        modifier = listModifier,
        contentPadding = PaddingValues(
            start = TingBiliDimens.space4,
            end = TingBiliDimens.space4,
            bottom = TingBiliDimens.space4 + MiniPlayerClearance,
        ),
    ) {
        // 楼主全文置顶卡：不挂预览盒（对 PiliPlus _header）
        item(key = "replies-root-${root.rpid}") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = TingBiliDimens.space2, bottom = TingBiliDimens.space1)
                    .clip(TingBiliShapes.large)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = TingBiliDimens.space3, vertical = TingBiliDimens.space1),
            ) {
                CommentRow(
                    comment = root,
                    upMid = upMid,
                    showPreview = false,
                    expanded = root.rpid in expandedIds,
                    onToggleExpand = onToggleExpand,
                )
            }
        }
        item(key = "replies-divider") {
            HorizontalDivider(
                thickness = 6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
            )
        }
        // 相关回复计数（对 PiliPlus _sortWidget；排序切换先不抄；计数口径见 resolveThreadHeaderCount，L-19）
        item(key = "replies-count") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = TingBiliDimens.space2),
            ) {
                Text(
                    text = if (headerCount > 0) {
                        "相关回复共 ${formatCommentCount(headerCount.toLong())} 条"
                    } else {
                        "相关回复"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(items = replies, key = { "reply-${it.rpid}" }) { reply ->
            CommentRow(
                comment = reply,
                upMid = upMid,
                showPreview = false,
                expanded = reply.rpid in expandedIds,
                onToggleExpand = onToggleExpand,
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
        item(key = "replies-footer") {
            CommentFooter(
                loadingMore = loadingMore,
                appendError = appendError,
                end = end,
                onRetry = onRetryLoadMore,
            )
        }
    }
}

/** 双栏右栏未选中任何评论时的占位（§5.7 空态：primaryContainer 图标圆底 + 说明）。 */
@Composable
internal fun CommentThreadPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize().padding(TingBiliDimens.space6),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(TingBiliDimens.space4))
            Text(
                text = "选择一条评论查看回复",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 矮窗评论页顶栏隐藏 subtitle 时，正文/左栏顶部补一行视频标题上下文（单列居中 720，双栏满 pane 宽）。 */
@Composable
internal fun CommentVideoTitleLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(
            horizontal = TingBiliDimens.space4,
            vertical = TingBiliDimens.space1,
        ),
    )
}

/**
 * 楼中楼宽窗左栏页头：48dp 起，返回键 48dp 热区 + "评论" 标题 + 1 行视频标题；
 * 与右栏 [cn.debubu.tingbili.core.ui.component.PaneHeader] 等高对齐，不重复整页顶栏。
 */
@Composable
internal fun CommentRepliesMasterHeader(
    videoTitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = TingBiliDimens.minTouchTarget)
            .padding(start = TingBiliDimens.space1, end = TingBiliDimens.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackNavIcon(onBack = onBack)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "评论",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (videoTitle != null) {
                Text(
                    text = videoTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
