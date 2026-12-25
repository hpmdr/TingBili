package cn.debubu.tingbili.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.episodePageLabel
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.LocalCompactHeight
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HistoryScreen(
    onFolderClick: (Long) -> Unit = {},
    onPlayNavigate: () -> Unit = {},
    vm: HistoryViewModel = hiltViewModel(),
) {
    val list by vm.history.collectAsStateWithLifecycle()
    val info by vm.videoInfo.collectAsStateWithLifecycle()
    val folderIds by vm.folderIds.collectAsStateWithLifecycle()
    val startingResume by vm.startingResume.collectAsStateWithLifecycle()
    val pendingKey by vm.pendingKey.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    // 二期 C：矮窗顶栏单行化后，计数文案改由列表头部行承接（非矮窗仍走顶栏 subtitle）
    val compactHeight = LocalCompactHeight.current

    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(message) {
        message?.let {
            vm.consumeMessage()
            TingBiliMessageBus.show(it)
        }
    }

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "本地历史记录",
                compactScrollAway = false,
                subtitle = if (list.isNotEmpty()) "共 ${list.size} 条播放记录" else null,
                actions = {
                    if (list.isNotEmpty()) {
                        TextButton(onClick = { vm.clearAll() }) { Text("清空") }
                    }
                }
            )
        },
    ) { innerPadding ->
        if (list.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("暂无播放记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                // 大屏居中限宽 840dp：横屏下行文本不拉满整屏（双窗格二期再考虑）
                modifier = Modifier.fillMaxSize().padding(innerPadding).centeredContentWidth(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = 12.dp + MiniPlayerClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (compactHeight) {
                    item(key = "count_header") {
                        Text(
                            text = "共 ${list.size} 条播放记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 2.dp),
                        )
                    }
                }
                // 扁平列表 + 日期分组头（今天/昨天/更早），组内行以发丝线分隔
                list.forEachIndexed { index, item ->
                    val group = historyGroupLabel(item.updatedAt)
                    if (index == 0 || group != historyGroupLabel(list[index - 1].updatedAt)) {
                        item(key = "group_$group") {
                            Text(
                                text = group,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 16.dp, top = 18.dp, end = 16.dp, bottom = 6.dp),
                            )
                        }
                    }
                    item(key = "${item.sourceType}:${item.sourceId}") {
                        // 可见才拉：行进入组合才发 view 请求，进页不再 N 路齐发
                        LaunchedEffect(item.bvid) { vm.prefetch(item.bvid) }
                        val track = info[item.bvid].orEmpty().firstOrNull { it.cid == item.cid }
                        val isFolder = item.sourceType == HistoryEntity.SOURCE_FOLDER
                        val folderId = item.sourceId.toLongOrNull()
                        val folderExists = isFolder && folderId != null &&
                            (folderIds?.contains(folderId) ?: true)
                        Column {
                            HistoryRow(
                                entity = item,
                                track = track,
                                isFolder = isFolder,
                                folderExists = folderExists,
                                isPending = startingResume &&
                                    pendingKey == "${item.sourceType}:${item.sourceId}",
                                onResume = { vm.resume(item); onPlayNavigate() },
                                onFolderClick = { folderId?.let(onFolderClick) },
                                onDelete = { vm.delete(item) }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(
    entity: HistoryEntity,
    track: Track?,
    isFolder: Boolean,
    folderExists: Boolean,
    isPending: Boolean = false,
    onResume: () -> Unit,
    onFolderClick: () -> Unit,
    onDelete: () -> Unit
) {
    val imageFormat = LocalImageFormat.current
    val bvTitle = track?.videoTitle?.takeIf { it.isNotBlank() }
        ?: track?.title?.takeIf { it.isNotBlank() }
        ?: entity.sourceTitle?.takeIf { it.isNotBlank() }
        ?: entity.bvid
    // 收藏夹记录：主标题是夹名，副标题才是 BV 标题；BV 记录直接用 BV 标题
    val mainTitle = if (isFolder) {
        entity.sourceTitle?.takeIf { it.isNotBlank() } ?: "收藏夹"
    } else {
        bvTitle
    }
    val folderSubtitle = if (isFolder && bvTitle != mainTitle) bvTitle else null

    // 行内字符串拼装（trim/startsWith/SimpleDateFormat）每帧都贵，key 变化才重算
    val chapterText = remember(track, bvTitle) { historyChapterLine(track, bvTitle) }
    val coverUrl = remember(track?.cover, imageFormat) {
        track?.cover?.takeIf { it.isNotBlank() }?.biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
    val dateText = remember(entity.updatedAt) { formatDate(entity.updatedAt) }
    // 封面右下小标：播过显示「当前/总时长」，未播只显示总时长（官方历史行同口径）
    val durationText = remember(track?.durationMs, entity.positionMs) {
        track?.durationMs?.takeIf { it > 0 }?.let { duration ->
            if (entity.positionMs > 0) {
                "${formatDurationMs(entity.positionMs)} / ${formatDurationMs(duration)}"
            } else {
                formatDurationMs(duration)
            }
        }
    }
    // 行高预算：标题 2 行 + 章节行 + 日期/进度行，与封面等高；分P 已在章节行、总时长在封面小标，
    // 这行只留进度点 + 百分比，避免窄列截断
    val progressText = remember(entity.positionMs, track?.durationMs) {
        // 不带「上次听到」前缀：封面小标已是同一进度点，省宽度保日期与百分比同行完整
        val label = formatDurationMs(entity.positionMs)
        val duration = track?.durationMs?.takeIf { it > 0 }
        if (duration != null) {
            val pct = (entity.positionMs.toFloat() / duration * 100).toInt().coerceIn(0, 100)
            "$label（$pct%）"
        } else {
            label
        }
    }
    val metaLine = remember(folderSubtitle, chapterText) {
        listOfNotNull(folderSubtitle, chapterText.takeIf { it.isNotBlank() }).joinToString(" · ")
    }

    // 扁平列表行（无卡片底色/边框）：封面 + 标题 + 章节/日期/进度三行小字，行间由列表加发丝线
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
            .clickable(enabled = !isPending, onClick = onResume)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
            // 16:9 封面显示完整画面；进度压封面底边、时长小标在右下，不占文字区
            Box(
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                track?.durationMs?.takeIf { it > 0 }?.let { duration ->
                    val fraction = (entity.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(4.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.35f),
                        // 细线末端圆点会溢出封面圆角成脏点，去掉（与 mini 条一致）
                        drawStopIndicator = {},
                    )
                }
                durationText?.let { text ->
                    Text(
                        text = text,
                        // 长音频总时长可达两位数小时，小标用 10sp 等宽字保「当前 / 总时长」完整不溢出封面
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                        ),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = 9.dp)
                            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            // 文字柱满行高：标题置顶、元信息置底，与封面上下对齐（官方历史行同结构）
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = mainTitle,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    // BV 角标不显示（占标题宽度无信息量）；收藏夹角标是跳转入口，保留
                    if (isFolder) {
                        Spacer(Modifier.width(6.dp))
                        SourceBadge(
                            isFolder = isFolder,
                            folderExists = folderExists,
                            onClick = onFolderClick,
                        )
                    }
                }
                Column {
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                }
            }
            if (isPending) {
                // 续播要两跳网络等待，就地给反馈并禁掉重复点击
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            } else {
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
    }
}

/**
 * 类型 badge：收藏夹可点跳转（`收藏夹 ›`），删除后置灰；
 * BV 只做类型标识。中性色，不使用主题强调色。
 */
@Composable
private fun SourceBadge(
    isFolder: Boolean,
    folderExists: Boolean,
    onClick: () -> Unit,
) {
    val text = when {
        !isFolder -> "BV"
        folderExists -> "收藏夹 ›"
        else -> "收藏夹已删除"
    }
    val enabled = isFolder && folderExists
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = if (enabled || !isFolder) MaterialTheme.colorScheme.onSurfaceVariant
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * 章节行：`P7 · 云南虫谷07 · 肉饼搞机`。
 * 分 P 名常以 BV 总标题开头（如“国风版鬼吹灯第四季·云南虫谷07”），会剥掉这段重复前缀；
 * 剥完只剩纯数字（`07`）时整段省掉，避免出现“P7 · 07”。
 */
private fun historyChapterLine(track: Track?, bvTitle: String): String {
    if (track == null) return ""
    val name = track.title.trim()
    val redundant = bvTitle.isNotBlank() && name.startsWith(bvTitle)
    val short = if (redundant) {
        name.removePrefix(bvTitle).trim(' ', '·', '-', '_', '.', '　')
    } else {
        name
    }
    val keepName = short.isNotBlank() && short.any { !it.isDigit() } && short != bvTitle
    return buildList {
        val page = episodePageLabel(track.title, track.videoTitle, track.pageIndex)
        if (page != null) {
            add(if (keepName) "$page · $short" else page)
        } else if (keepName) {
            add(short)
        }
        track.author.takeIf { it.isNotBlank() }?.let { add(it) }
    }.joinToString(" · ")
}

private fun formatDate(epochMs: Long): String {
    return try {
        val sdf = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
        sdf.format(java.util.Date(epochMs))
    } catch (_: Exception) {
        "$epochMs"
    }
}

/** 历史分组头：今天 / 昨天 / 更早（按本地日期，列表已按更新时间倒序） */
private fun historyGroupLabel(epochMs: Long): String {
    val date = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (date) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> "更早"
    }
}
