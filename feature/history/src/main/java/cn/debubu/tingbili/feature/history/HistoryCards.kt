package cn.debubu.tingbili.feature.history

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.episodePageLabel
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.MediaOnScrim
import cn.debubu.tingbili.core.ui.theme.MediaScrimStrong
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 单列卡片行封面宽（16:9 ≈ 120×68，控宽以给 2x 标题留空间）。 */
private val HistoryRowCoverWidth = 136.dp
/** H 紧凑卡片封面宽（16:9 ≈ 104×58）。 */
private val HistoryCompactCoverWidth = 104.dp
private const val HISTORY_MUTED_ALPHA = 0.55f

/** 拉取一次记录展示所需的标题/封面/章节/日期/进度，避免每帧重复拼字符串。 */
private data class HistoryCardModel(
    val mainTitle: String,
    val coverUrl: String?,
    val metaLine: String,
    val dateText: String,
    val progressText: String,
    val durationText: String?,
    val percentText: String?,
    val fraction: Float?,
)

@Composable
private fun rememberHistoryCardModel(
    entity: HistoryEntity,
    track: Track?,
    isFolder: Boolean,
): HistoryCardModel {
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
    val chapterText = remember(track, bvTitle) { historyChapterLine(track, bvTitle) }
    val coverUrl = remember(track?.cover, imageFormat) {
        track?.cover?.takeIf { it.isNotBlank() }?.biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
    val dateText = remember(entity.updatedAt) { formatDate(entity.updatedAt) }
    val durationMs = track?.durationMs
    val progressText = remember(entity.positionMs, durationMs) {
        historyProgressLabel(entity.positionMs, durationMs)
    }
    val durationText = remember(durationMs) { historyDurationLabel(durationMs) }
    val percentText = remember(entity.positionMs, durationMs) {
        historyProgressPercent(entity.positionMs, durationMs)?.let { "$it%" }
    }
    val fraction = remember(entity.positionMs, durationMs) {
        historyProgressFraction(entity.positionMs, durationMs)
    }
    val metaLine = remember(folderSubtitle, chapterText) {
        listOfNotNull(folderSubtitle, chapterText.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    return HistoryCardModel(
        mainTitle = mainTitle,
        coverUrl = coverUrl,
        metaLine = metaLine,
        dateText = dateText,
        progressText = progressText,
        durationText = durationText,
        percentText = percentText,
        fraction = fraction,
    )
}

/** 日期分组头（全宽 item）：labelLarge onSurfaceVariant + 顶部间距。 */
@Composable
internal fun HistoryGroupHeader(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = TingBiliDimens.space1),
    )
}

/** 单列（S/M/2x 回退）卡片行：封面 120×68 + 标题 2 行 + 章节/UP + 日期/进度 + 4dp 细条 + 删除 48dp。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryRowCard(
    entity: HistoryEntity,
    track: Track?,
    isFolder: Boolean,
    folderExists: Boolean,
    isPending: Boolean,
    onResume: () -> Unit,
    onFolderClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val model = rememberHistoryCardModel(entity, track, isFolder)
    HistoryCardSurface(onClick = { if (!isPending) onResume() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
            verticalAlignment = Alignment.Top,
        ) {
            HistoryCover(
                coverUrl = model.coverUrl,
                percentText = null,
                durationText = model.durationText,
                shape = TingBiliShapes.medium,
                modifier = Modifier.width(HistoryRowCoverWidth).aspectRatio(16f / 9f),
            )
            Spacer(Modifier.width(TingBiliDimens.space3))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = model.mainTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isFolder) {
                        HistorySourceBadge(folderExists = folderExists, onClick = onFolderClick)
                    }
                }
                if (model.metaLine.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = model.metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(TingBiliDimens.space1))
                // FlowRow：2x 字体下日期与进度自动换行，不挤成省略号也不重叠
                FlowRow(horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2)) {
                    Text(
                        text = model.dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Text(
                        text = model.progressText,
                        style = TingBiliType.numericOf(MaterialTheme.typography.bodySmall),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (model.fraction != null) {
                    Spacer(Modifier.height(6.dp))
                    HistoryProgressBar(model.fraction)
                }
            }
            HistoryCardAction(isPending = isPending, onDelete = onDelete)
        }
    }
}

/** L/XL 纵向自适应卡片：16:9 封面（进度/时长角标）+ 标题 2 行 + meta + 日期/进度/来源/删除 + 细条。 */
@Composable
internal fun HistoryGridCard(
    entity: HistoryEntity,
    track: Track?,
    isFolder: Boolean,
    folderExists: Boolean,
    isPending: Boolean,
    onResume: () -> Unit,
    onFolderClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val model = rememberHistoryCardModel(entity, track, isFolder)
    HistoryCardSurface(onClick = { if (!isPending) onResume() }) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HistoryCover(
                coverUrl = model.coverUrl,
                percentText = model.percentText,
                durationText = model.durationText,
                shape = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            Column(modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3)) {
                Text(
                    text = model.mainTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (model.metaLine.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = model.metaLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(TingBiliDimens.space1))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = model.dateText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(TingBiliDimens.space2))
                    Text(
                        text = model.progressText,
                        style = TingBiliType.numericOf(MaterialTheme.typography.bodySmall),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isFolder) {
                        HistorySourceBadge(folderExists = folderExists, onClick = onFolderClick)
                    }
                    HistoryCardAction(isPending = isPending, onDelete = onDelete)
                }
                if (model.fraction != null) {
                    Spacer(Modifier.height(6.dp))
                    HistoryProgressBar(model.fraction)
                }
            }
        }
    }
}

/** H 紧凑卡片（824 宽 2 列）：封面 104×58 + 标题 2 行 + 一行 meta（章节/日期）+ 删除 48dp。 */
@Composable
internal fun HistoryCompactGridCard(
    entity: HistoryEntity,
    track: Track?,
    isFolder: Boolean,
    folderExists: Boolean,
    isPending: Boolean,
    onResume: () -> Unit,
    onFolderClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val model = rememberHistoryCardModel(entity, track, isFolder)
    val compactMeta = remember(model.metaLine, model.dateText) {
        listOf(model.metaLine, model.dateText).filter { it.isNotBlank() }.joinToString(" · ")
    }
    // 紧凑卡只放一个封面角标：有进度优先百分比，否则总时长
    val coverBadge = model.percentText ?: model.durationText
    HistoryCardSurface(onClick = { if (!isPending) onResume() }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(TingBiliDimens.space3),
            verticalAlignment = Alignment.Top,
        ) {
            HistoryCover(
                coverUrl = model.coverUrl,
                percentText = coverBadge,
                durationText = null,
                shape = TingBiliShapes.medium,
                modifier = Modifier.width(HistoryCompactCoverWidth).aspectRatio(16f / 9f),
            )
            Spacer(Modifier.width(TingBiliDimens.space3))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = model.mainTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isFolder) {
                        HistorySourceBadge(folderExists = folderExists, onClick = onFolderClick)
                    }
                }
                if (compactMeta.isNotBlank()) {
                    Text(
                        text = compactMeta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (model.fraction != null) {
                    Spacer(Modifier.height(TingBiliDimens.space1))
                    HistoryProgressBar(model.fraction)
                }
            }
            HistoryCardAction(isPending = isPending, onDelete = onDelete)
        }
    }
}

/** 内容卡片统一底座：surfaceContainerLow / 圆角 16dp / 无外边框 / 1dp 低海拔。 */
@Composable
private fun HistoryCardSurface(
    onClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = TingBiliShapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
        content = content,
    )
}

/** 16:9 封面：占位图 + 可选 MediaScrimStrong 角标（进度百分比 / 总时长）。 */
@Composable
private fun HistoryCover(
    coverUrl: String?,
    percentText: String?,
    durationText: String?,
    shape: Shape?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = if (shape != null) modifier.clip(shape) else modifier) {
        AsyncImage(
            placeholder = rememberCoverPlaceholderPainter(),
            model = coverUrl,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        if (percentText != null) {
            HistoryCoverBadge(
                text = percentText,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(TingBiliDimens.space1),
            )
        }
        if (durationText != null) {
            HistoryCoverBadge(
                text = durationText,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(TingBiliDimens.space1),
            )
        }
    }
}

/**
 * 封面角标：MediaScrimStrong 底 + labelSmall 等宽数字。
 * 覆盖文字用 MediaOnScrim 白名单 Token（仅压暗遮罩之上）。
 */
@Composable
private fun HistoryCoverBadge(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TingBiliType.numericOf(MaterialTheme.typography.labelSmall),
        color = MediaOnScrim,
        maxLines = 1,
        modifier = modifier
            .background(MediaScrimStrong, TingBiliShapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 4dp 细进度条：primary 轨 + outlineVariant 底（不再用白色）。 */
@Composable
private fun HistoryProgressBar(progress: Float, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { progress },
        modifier = modifier.fillMaxWidth().height(TingBiliDimens.space1),
        color = MaterialTheme.colorScheme.primary,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        // 细线末端圆点会溢出圆角成脏点，去掉（与 mini 条同口径）
        drawStopIndicator = {},
    )
}

/** 行尾删除按钮（48dp 独立热区）/ 待播 loading（只占位不触发续播）。 */
@Composable
private fun HistoryCardAction(isPending: Boolean, onDelete: () -> Unit) {
    if (isPending) {
        Box(
            modifier = Modifier.size(TingBiliDimens.minTouchTarget),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        }
    } else {
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "删除记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 来源 badge（仅收藏夹记录显示）：可点跳转（`收藏夹 ›`），已删除置灰；中性色不使用主题强调色。
 * 视觉保持小 chip，命中区由 minimumInteractiveComponentSize 补到 48dp。
 */
@Composable
private fun HistorySourceBadge(
    folderExists: Boolean,
    onClick: () -> Unit,
) {
    val text = if (folderExists) "收藏夹 ›" else "收藏夹已删除"
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(TingBiliShapes.extraSmall)
            .clickable(enabled = folderExists, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (folderExists) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = HISTORY_MUTED_ALPHA)
            },
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, TingBiliShapes.extraSmall)
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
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
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        sdf.format(Date(epochMs))
    } catch (_: Exception) {
        "$epochMs"
    }
}
