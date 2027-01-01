package cn.debubu.tingbili.core.biliui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.resolveAdaptiveGridColumns
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

/** 多列卡片网格整体居中最大宽度（L/XL 居中封顶 1200dp，不无限拉伸，ADAPTIVE_REFLOW_PLAN §3 页 19/20）。 */
internal val BILI_CARD_GRID_MAX_WIDTH = 1200.dp

/** 单列卡片行封面宽（16:9 ≈ 120×68）。 */
private val BILI_CARD_ROW_COVER_WIDTH = 120.dp

/** 不可播放（非视频/已失效）整卡置灰透明度（UI_DESIGN_SYSTEM §2.2 禁用口径附近，沿用 BiliVideoRow 0.55）。 */
private const val BILI_CARD_DISABLED_ALPHA = 0.55f

/** 卡片/行 meta 文案：`UP · 时长`，不可播放时追加 tag 或「非视频」。 */
internal fun biliVideoMetaLine(item: BiliSpaceVideo): String = buildList {
    if (item.upper.isNotBlank()) add(item.upper)
    add(formatSpaceDuration(item.durationSec))
    if (!item.playable) add(item.tag.ifBlank { "非视频" })
}.joinToString(" · ")

/**
 * 稳定 item key：优先 bvid；空 bvid 用标题 hash；
 * B 站翻页可能重复返回同一 BV，重复 key 追加序号避免 LazyGrid 崩溃。
 */
fun biliVideoItemKeys(list: List<BiliSpaceVideo>): List<String> {
    val seen = HashMap<String, Int>()
    return list.map { item ->
        val base = item.bvid.ifBlank { "title:${item.title.hashCode()}" }
        val count = seen.getOrDefault(base, 0)
        seen[base] = count + 1
        if (count == 0) base else "$base#$count"
    }
}

/**
 * B 站历史 / 稍后再看 共用自适应视频卡片网格（不改既有 [BiliVideoList]/[BiliVideoRow] 行为）：
 *
 * - 列数按自身容器宽 + 字体缩放走 [resolveAdaptiveGridColumns]：
 *   412→1、720→2、904→2、1280→3、1600→3；fontScale > 1.3（2x）回退 1 列；
 * - 单列（S/M/2x）：卡片行（封面 120×68 圆角 12 + 标题 2 行 + UP/时长 meta），居中限宽 720dp；
 * - 多列（L/H）：纵向卡片（16:9 封面 + 标题 2 行 + 单行 meta），居中最大宽 1200dp、间距 12dp、左右 16dp；
 * - 当前播放项：primaryContainer 卡 + 1dp primary 边 + 封面左下 [TingBiliPlayingChip]；
 *   不在可见区域时右下显示定位当前胶囊（避让 mini 条）；
 * - `!playable`：整卡 0.55 置灰且不可点；分页 `hasMore` 时底部全宽「加载更多」/加载圈；
 * - 空列表：居中显示 [emptyText]（不拉宽）；底部 `MiniPlayerClearance` 避让；滚动位置默认内部
 *   `rememberLazyGridState` 保态；宿主页面若在「我的」域嵌入壳内（进出域外详情会翻
 *   `LocalSettingsEmbedded` 切树，页内 rememberSaveable 不可靠）可经 [state] 由 ViewModel 持有提升。
 */
@Composable
fun BiliVideoCardGrid(
    list: List<BiliSpaceVideo>,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    onItemClick: (BiliSpaceVideo) -> Unit,
    emptyText: String,
    modifier: Modifier = Modifier,
    currentBvid: String? = null,
    isPlaying: Boolean = false,
    state: LazyGridState? = null,
) {
    if (list.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().padding(TingBiliDimens.space6),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }
    val keys = remember(list) { biliVideoItemKeys(list) }
    val fontScale = LocalWindowLayout.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columns = resolveAdaptiveGridColumns(widthDp = maxWidth, fontScale = fontScale)
        val singleColumn = columns == 1
        val gridMaxWidth = if (singleColumn) TingBiliDimens.readingMaxWidth else BILI_CARD_GRID_MAX_WIDTH
        val gridState = state ?: rememberLazyGridState()
        val scope = rememberCoroutineScope()
        val currentIndex = remember(list, currentBvid) {
            if (currentBvid == null) -1 else list.indexOfFirst { it.bvid == currentBvid }
        }
        val currentVisible by remember(gridState, currentIndex) {
            derivedStateOf {
                if (currentIndex < 0) return@derivedStateOf true
                val info = gridState.layoutInfo
                val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
                if (item == null) {
                    false
                } else {
                    // LazyGrid 的 item.offset 是 IntOffset（LazyList 是 Int），按纵轴比较
                    val top = item.offset.y
                    top >= info.viewportStartOffset && top + item.size.height <= info.viewportEndOffset
                }
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.fillMaxSize().centeredContentWidth(gridMaxWidth),
                contentPadding = PaddingValues(
                    start = TingBiliDimens.space4,
                    end = TingBiliDimens.space4,
                    top = TingBiliDimens.space3,
                    bottom = TingBiliDimens.space3 + MiniPlayerClearance,
                ),
                horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
            ) {
                itemsIndexed(
                    items = list,
                    key = { index, _ -> keys[index] },
                    contentType = { _, _ -> if (singleColumn) "bili_card_row" else "bili_card_grid" },
                ) { _, item ->
                    val isCurrent = currentBvid != null && item.bvid == currentBvid
                    val onClick = { if (item.playable) onItemClick(item) }
                    if (singleColumn) {
                        BiliVideoCardRow(
                            item = item,
                            isCurrent = isCurrent,
                            isPlaying = isPlaying,
                            onClick = onClick,
                        )
                    } else {
                        BiliVideoGridCard(
                            item = item,
                            isCurrent = isCurrent,
                            isPlaying = isPlaying,
                            onClick = onClick,
                        )
                    }
                }
                if (hasMore) {
                    item(
                        key = "bili_load_more",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = "bili_load_more",
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = TingBiliDimens.space2),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (loadingMore) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                TextButton(onClick = onLoadMore) { Text("加载更多") }
                            }
                        }
                    }
                }
            }
            if (currentIndex >= 0 && !currentVisible) {
                TingBiliLocateCurrentButtonOverlay(
                    onClick = { scope.launch { gridState.scrollToItemCentered(currentIndex) } },
                    contentMaxWidth = gridMaxWidth,
                )
            }
        }
    }
}

/** 单列卡片行（S/M/2x）：封面 120×68 圆角 12 + 标题 2 行 + UP/时长 meta。 */
@Composable
private fun BiliVideoCardRow(
    item: BiliSpaceVideo,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val metaLine = remember(item) { biliVideoMetaLine(item) }
    BiliVideoCardSurface(
        item = item,
        isCurrent = isCurrent,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiliVideoCover(
                item = item,
                isCurrent = isCurrent,
                isPlaying = isPlaying,
                shape = TingBiliShapes.medium,
                modifier = Modifier.width(BILI_CARD_ROW_COVER_WIDTH).aspectRatio(16f / 9f),
            )
            Spacer(Modifier.width(TingBiliDimens.space3))
            Column(modifier = Modifier.weight(1f)) {
                BiliVideoTitle(item.title, isCurrent)
                Spacer(Modifier.height(TingBiliDimens.space1))
                BiliVideoMeta(metaLine)
            }
        }
    }
}

/** 多列纵向卡片（L/H）：16:9 封面 + 标题 2 行 + 单行 meta。 */
@Composable
private fun BiliVideoGridCard(
    item: BiliSpaceVideo,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val metaLine = remember(item) { biliVideoMetaLine(item) }
    BiliVideoCardSurface(
        item = item,
        isCurrent = isCurrent,
        onClick = onClick,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BiliVideoCover(
                item = item,
                isCurrent = isCurrent,
                isPlaying = isPlaying,
                shape = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            Column(modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3)) {
                BiliVideoTitle(item.title, isCurrent)
                Spacer(Modifier.height(TingBiliDimens.space1))
                BiliVideoMeta(metaLine)
            }
        }
    }
}

/** 统一卡片底座：surfaceContainerLow 圆角 16dp + 1dp 低海拔；当前播放 primaryContainer + 1dp primary 边。 */
@Composable
private fun BiliVideoCardSurface(
    item: BiliSpaceVideo,
    isCurrent: Boolean,
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val containerColor = if (isCurrent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isCurrent) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Card(
        onClick = onClick,
        enabled = item.playable,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.playable) 1f else BILI_CARD_DISABLED_ALPHA),
        shape = TingBiliShapes.large,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
            // 禁用态保持与正常同色，仅由外层 alpha 统一 0.55 置灰（避免 M3 disabled 色叠加双重置灰）
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor,
        ),
        border = if (isCurrent) {
            BorderStroke(TingBiliDimens.selectionBorderWidth, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
        content = content,
    )
}

@Composable
private fun BiliVideoTitle(title: String, isCurrent: Boolean) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = if (isCurrent) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun BiliVideoMeta(metaLine: String) {
    Text(
        text = metaLine,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 16:9 封面 + 占位图；当前播放项左下叠 [TingBiliPlayingChip]。 */
@Composable
private fun BiliVideoCover(
    item: BiliSpaceVideo,
    isCurrent: Boolean,
    isPlaying: Boolean,
    shape: Shape?,
    modifier: Modifier = Modifier,
) {
    val imageFormat = LocalImageFormat.current
    val base = if (shape != null) modifier.clip(shape) else modifier
    Box(modifier = base) {
        AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = item.cover.biliImage(BiliImageVariant.ListThumb, imageFormat),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (isCurrent) {
            TingBiliPlayingChip(
                isPlaying = isPlaying,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(TingBiliDimens.space1),
            )
        }
    }
}
