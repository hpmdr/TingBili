package cn.debubu.tingbili.core.biliui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliLocateCurrentButtonOverlay
import cn.debubu.tingbili.core.ui.component.TingBiliPlayingChip
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.scrollToItemCentered
import kotlinx.coroutines.launch
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.BiliSpaceVideo
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage

fun formatSpaceDuration(sec: Long): String {
    if (sec <= 0) return "--:--"
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

@Composable
fun BiliNoAuthGate(
    title: String,
    onBack: () -> Unit = {},
    onLogin: () -> Unit,
    /** 嵌入宽屏三区右面板且为窗格内二级深度（收藏夹详情 D2）时带返回箭头；D1 主级页不传。 */
    embeddedBackArrow: Boolean = false,
) {
    // 宽屏三区嵌入：PaneHeader 承接标题（D1 无箭头 / D2 带箭头），不渲染整份 Scaffold；内容与门禁按钮不变。
    if (cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current) {
        cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold(
            title = title,
            onBack = if (embeddedBackArrow) onBack else null,
            compact = cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout.current.heightCompact,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "未登录哔哩哔哩",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "登录后查看你的B站数据",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onLogin) { Text("去登录") }
                }
            }
        }
        return
    }
    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = title,
                navigationIcon = { BackNavIcon(onBack = onBack) },
                // H 矮窗非播放页 40dp 常驻顶栏（UI_DESIGN_SYSTEM §5.2）
                compactScrollAway = false,
            )
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "未登录哔哩哔哩",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "登录后查看你的B站数据",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Button(onClick = onLogin) { Text("去登录") }
            }
        }
    }
}

@Composable
fun BiliErrorBox(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                message,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = onRetry) { Text("重试") }
        }
    }
}

@Composable
fun BiliVideoRow(
    item: BiliSpaceVideo,
    onClick: () -> Unit,
    /** 当前队列里正在加载/播放的 BV（与播放页章节行同语义，暂停也算当前行） */
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val imageFormat = LocalImageFormat.current
    Card(
        onClick = onClick,
        enabled = item.playable,
        modifier = Modifier.fillMaxWidth().alpha(if (item.playable) 1f else 0.55f),
        // 当前卡用成对角色（primaryContainer/onPrimaryContainer），明暗都由色板保证对比，不另加 alpha 或明暗分支
        colors = if (isCurrent) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        },
        border = if (isCurrent) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else null,
    ) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(120.dp).aspectRatio(16f / 9f).clip(MaterialTheme.shapes.medium)) {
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
                            .padding(4.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        if (item.upper.isNotBlank()) append(item.upper)
                        append(" · ")
                        append(formatSpaceDuration(item.durationSec))
                        if (!item.playable && item.tag.isNotBlank()) append(" · ").append(item.tag)
                        if (!item.playable && item.tag.isBlank()) append(" · 非视频")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun BiliVideoList(
    list: List<BiliSpaceVideo>,
    hasMore: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    onItemClick: (BiliSpaceVideo) -> Unit,
    emptyText: String = "暂无内容",
    currentBvid: String? = null,
    isPlaying: Boolean = false,
    /** 可选外部持有滚动状态（「我的」域嵌入页进出域外详情由 ViewModel 持有，避免嵌入切树丢位）。 */
    state: LazyListState? = null,
) {
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(emptyText, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val listState = state ?: rememberLazyListState()
    val scope = rememberCoroutineScope()
    val currentIndex = remember(list, currentBvid) {
        list.indexOfFirst { currentBvid != null && it.bvid == currentBvid }
    }
    val currentVisible by remember(listState, currentIndex) {
        derivedStateOf {
            if (currentIndex < 0) return@derivedStateOf true
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == currentIndex }
            item != null && item.offset >= info.viewportStartOffset &&
                item.offset + item.size <= info.viewportEndOffset
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxHeight().centeredContentWidth(),
        contentPadding = PaddingValues(
            start = 12.dp,
            top = 12.dp,
            end = 12.dp,
            bottom = 12.dp + MiniPlayerClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(list, key = { it.bvid.ifBlank { "title:${it.title.hashCode()}" } }, contentType = { "video" }) { item ->
            BiliVideoRow(
                item = item,
                onClick = { if (item.playable) onItemClick(item) },
                isCurrent = currentBvid != null && item.bvid == currentBvid,
                isPlaying = isPlaying,
            )
        }
        if (hasMore) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    if (loadingMore) CircularProgressIndicator(Modifier.size(24.dp))
                    else TextButton(onClick = onLoadMore) { Text("加载更多") }
                }
            }
        }
    }
    if (currentIndex >= 0 && !currentVisible) {
        TingBiliLocateCurrentButtonOverlay(
            onClick = { scope.launch { listState.scrollToItemCentered(currentIndex) } },
        )
    }
    }
}
