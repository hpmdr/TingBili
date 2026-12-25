package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Surface
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleStage
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.subtitle.TIGHT_LINE_HEIGHT
import cn.debubu.tingbili.data.bilibili.model.LyricLine

@Composable
internal fun MiniLyricCard(
    lyrics: List<cn.debubu.tingbili.data.bilibili.model.LyricLine>,
    currentIndex: Int,
    status: SubtitleLoadState,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    trackCount: Int = 0,
    onSwitchTrack: () -> Unit = {},
    fontScale: Float = 1f,
    navigationGeneration: Int = 0,
    config: SubtitleFocusConfig = SubtitleFocusConfig(SubtitleVariant.MINI),
    positionFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    isPlaying: Boolean = false,
    speed: Float = 1f,
    /** 行间距 dp（设置页统一下发；小卡网格锚点按它推导，见内层注释） */
    lineSpacingDp: Int = 2,
    /** 扫光偏移 ms（正数提前，小卡与全屏共用） */
    sweepOffsetMs: Long = 0L,
) {
    val progress by positionFlow.collectAsStateWithLifecycle()
    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // header 顶部 16dp 边距保留；底部不再留白，歌词区吃满卡片下半部分
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val canSwitch = status == SubtitleLoadState.Ready && trackCount > 1
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.ClosedCaption,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                // 标题写真实轨道名（AI 轨由 label 自带标注）；多轨时可点这里切换，不再占用底部辅助栏
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (canSwitch) {
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onSwitchTrack)
                            .padding(horizontal = 2.dp)
                    } else {
                        Modifier
                    },
                ) {
                    Text(
                        text = label ?: "字幕",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (canSwitch) {
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "切换字幕",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                // 只有真有字幕才给全屏入口：没字幕点进去也是空的，直接在外层提示
                Text(
                    text = when (status) {
                        SubtitleLoadState.Ready -> "全屏字幕 ›"
                        SubtitleLoadState.NoAuth -> "去登录 ›"
                        SubtitleLoadState.Error -> "重试"
                        SubtitleLoadState.Loading -> "加载中…"
                        SubtitleLoadState.Empty -> ""
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when (status) {
                SubtitleLoadState.Loading -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "字幕加载中…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    }
                }
                SubtitleLoadState.NoAuth -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "登录后查看字幕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    }
                }
                SubtitleLoadState.Error -> {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "字幕加载失败，点击重试",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    }
                }
                SubtitleLoadState.Empty -> {
                    // 真没字幕才到这里：登录有效 + 接口回空轨/空正文。
                    // 只有 AI 字幕的视频在登录掉线后不会走这里（走 NoAuth），
                    // 所以看到暂无字幕先看登录态，不要直接判视频问题。
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                    Text(
                        text = "暂无字幕",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    }
                }
                // Ready + currentIndex==-1（进度在首行之前）走列表头、无高亮，与全屏一致：
                // SubtitleStage 对 -1 已处理（不滚动、全行封顶 0.5，无行锁满亮）。
                // “暂无字幕”只留给列表真空（Ready 不应发生，防竞态兜底）。
                SubtitleLoadState.Ready -> if (lyrics.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "暂无字幕",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    // 小卡锚点取整两节行距：单行时停稳视口上沿正好落在行分界上，顶部不出现半截行。
                    // 一节 = 正文行高 + 上下各 1dp 行内边距 + 行间距。正文行高与 SubtitleStage 内同源
                    // （字号 × TIGHT_LINE_HEIGHT）。小卡现允许换行（最多两行），长句行顶部偶见半截行是已知代价；
                    // 边缘渐隐走与全屏共用的 edgeFade 开关。
                    val bodyLineHeight = with(LocalDensity.current) {
                        (MaterialTheme.typography.bodyMedium.fontSize * TIGHT_LINE_HEIGHT * fontScale).toDp()
                    }
                    val spacing = lineSpacingDp.dp
                    SubtitleStage(
                        items = lyrics,
                        currentIndex = currentIndex,
                        navigationGeneration = navigationGeneration,
                        config = config,
                        fontScale = fontScale,
                        positionMs = progress.positionMs,
                        isPlaying = isPlaying,
                        speed = speed,
                        anchorPx = bodyLineHeight * 2 + (2.dp + spacing) * 2,
                        lineSpacing = spacing,
                        // 与全屏一致：手动拖动时暂停跟随 4 秒，松手不立即跳回当前行。
                        allowDragSuspend = true,
                        sweepOffsetMs = sweepOffsetMs,
                        key = { idx, line -> line.timeMs * 100 + idx },
                        text = { it.text },
                        startMs = { it.timeMs },
                        endMs = { it.endMs },
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * 全屏歌词的标题行（当前 P 名）：在真实歌词前凭空多一行普通歌词，不另起样式、不改 SubtitleStage。
 * - 下标 0 是标题行，真实歌词整体后移一位，显示序号 = 真实序号 + 1；
 * - 显示序号换回真实序号用 [realLyricIndex]，两处必须同步改（列表组装、点击映射、key）；
 * - 标题行 timeMs=0、结束于第一句开始：进度在首句前（VM 给 -1）时标题自动成为
 *   当前行、高亮到第一句出来；无歌词时 endMs=0、标题常亮；首句 timeMs<=0 时标题
 *   永不点亮（退化为普通暗行，可接受）。
 * - 标题行与歌词共用普通歌词样式，用书名号《》把标题和歌词区分开；已带书名号时不重复套。
 */
internal fun prependTitleRow(title: String, lyrics: List<LyricLine>): List<LyricLine> {
    val firstStart = lyrics.firstOrNull()?.timeMs
    val displayTitle = when {
        title.isBlank() -> title
        title.startsWith("《") && title.endsWith("》") -> title
        else -> "《$title》"
    }
    return listOf(LyricLine(timeMs = 0L, text = displayTitle, endMs = firstStart ?: 0L)) + lyrics
}

/**
 * 显示序号 → 真实歌词序号：0 是标题行（返回 null，调用方按空白处理），其余 -1。
 * 与 [prependTitleRow] 的 +1 偏移配对，改一边必须改另一边。
 */
internal fun realLyricIndex(displayIndex: Int): Int? =
    if (displayIndex <= 0) null else displayIndex - 1

/**
 * 全屏字幕：当前行主题色大字 + 上下文小字灰，当前行锚在视口 1/3 高度跟随，末尾带 AI 标注。
 *
 * 交互：点文字 = 跳到该行；点行以外的空白（上下留白、行间隙）= 收起全屏。
 * 列表第一行是当前 P 名（普通歌词样式，随列表滚动），点中按空白处理。
 * 点击区域只到文字边界，行两侧空白不再算“点中”，从根上减少误触跳转。
 *
 * 滚动、锚定、拖动接管与焦点渐变与小卡共用 [SubtitleStage]，差异只在锚点/配置与点击行为。
 */
@Composable
internal fun FullscreenLyricsList(
    state: PlayerViewModel.LyricUiState,
    title: String,
    onSeekLyric: (cn.debubu.tingbili.data.bilibili.model.LyricLine) -> Unit,
    onExit: () -> Unit,
    isLoading: Boolean,
    positionFlow: StateFlow<PlayerViewModel.ProgressUiState>,
    isPlaying: Boolean,
    speed: Float,
) {
    val progress by positionFlow.collectAsStateWithLifecycle()
    // P 名就是歌词列表的第一行（普通歌词样式，随列表滚动）：组装逻辑见 prependTitleRow。
    // 显示序号 = 真实序号 + 1；改映射必须同步改 onRowClick 里的 realLyricIndex。
    val displayLyrics = remember(title, state.lyrics) { prependTitleRow(title, state.lyrics) }
    val displayCurrentIndex = state.currentLyricIndex + 1
    val config = SubtitleFocusConfig(
        variant = SubtitleVariant.FULLSCREEN,
        anchorRatioPercent = state.anchorRatio,
        radiusPercent = state.focusRadius,
        scaleMinPercent = state.scaleMin,
        scaleMaxPercent = state.scaleMax,
        sweep = state.karaokeSweep,
        sweepStyle = state.sweepStyle,
        edgeFade = state.edgeFade,
        miniGradient = state.miniGradient,
        staticMode = state.staticLyrics,
        showAnchorLine = state.showAnchorLine,
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 空白处单击收起全屏：用 clickable 而不是 detectTapGestures——
            // 后者会在父层提前消费 down，抢掉子项（歌词行）的点击。
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = "收起全屏字幕",
            ) { onExit() },
    ) {
        SubtitleStage(
            items = displayLyrics,
            currentIndex = displayCurrentIndex,
            navigationGeneration = state.navigationGeneration,
            config = config,
            fontScale = state.subtitleScale,
            positionMs = progress.positionMs,
            isPlaying = isPlaying,
            speed = speed,
            // 标题行 key 恒定，歌词行 key 按真实序号：标题文本变化（切 P/开关序号显示）
            // 时歌词 key 不变，LazyColumn 认得原来各行，不整列重测、不跳滚；
            // timeMs 会重（AI 字幕同秒多行），后缀 idx 保证同一秒内多行也不撞 key
            key = { idx, line -> if (idx == 0) "fullscreen-title" else "${idx - 1}-${line.timeMs}" },
            text = { it.text },
            startMs = { it.timeMs },
            endMs = { it.endMs },
            anchorPx = Dp.Unspecified,
            lineSpacing = state.lineSpacingDp.dp,
            sweepOffsetMs = state.sweepOffsetMs.toLong(),
            allowDragSuspend = true,
            // 只有文字可点：包装层用 exact 尺寸且行两侧空白留给“点空白退出”
            onRowClick = { idx ->
                // 下标 0 是标题行：点中按空白处理（外层收起全屏），不跳转
                val realIdx = realLyricIndex(idx)
                if (realIdx == null) {
                    onExit()
                } else {
                    state.lyrics.getOrNull(realIdx)?.let { line ->
                        if (!isLoading) onSeekLyric(line)
                    }
                }
            },
            footer = if (state.lyrics.isNotEmpty() && state.subtitleLabel != null) {
                {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (state.subtitleIsAi) {
                                "字幕由 AI 生成，可能有误 · ${state.subtitleLabel}"
                            } else {
                                "字幕 · ${state.subtitleLabel}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                null
            },
        )
        // 顶部药丸已去掉（会压住第一屏字幕）：退出靠点空白处，读屏走外层容器的“收起全屏字幕”操作
    }
}

/** 歌词行跳转的撤销快照：fromMs=跳转前位置，token 用于丢弃过期的自动消失 */
internal data class JumpUndo(val fromMs: Long, val toLabel: String, val token: Long)

/** 字幕行间距由设置页统一下发（小卡与全屏共用，默认 2dp），此处不再各自硬编码。 */

/** 撤销提示停留时长：够用户反应过来点“撤销”，又不至于长期遮挡 */
internal const val UNDO_HINT_MS = 4_000L

/** 跳转提示：给误触一个“撤销”出口，超时自动消失 */
@Composable
internal fun UndoJumpHint(
    label: String,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onUndo,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(text = "已跳到 $label", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "撤销",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.inversePrimary,
            )
        }
    }
}
