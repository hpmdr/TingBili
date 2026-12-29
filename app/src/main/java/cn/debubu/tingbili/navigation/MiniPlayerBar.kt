package cn.debubu.tingbili.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.model.playbackCover
import cn.debubu.tingbili.core.data.model.queueLabel
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.LocalCoverDisplayMode
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.LocalSinglePartUsesBvCover
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.rememberPinnedImageFormat
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage

/**
 * mini 播放条：底边 3dp 进度线，层级只有三层：标题（主）→ 章节 + 等宽时间（次/辅）
 * → 圆形播放键（唯一强调色）。
 * - [visible] 只管有无（无曲目时调用方直接不组合，平时恒 true；保留参数给预览/测试）；
 * - [scrollVisible] 只做位移+淡出，不改布局：内容内边距全程不动，滑到底不弹；
 * - [floating] 悬浮卡片样式：圆角 + 阴影，盖在内容上，列表从它后面滚过；
 *   为 false 时是贴底全宽矩形（与底栏连成一体）。
 * - [bottomFlush] 只在悬浮时有效：整条直角贴紧底栏连成一体，不加顶部圆角（同面板）；
 * - 封面 16:9 内嵌显示（112×63dp，8dp 圆角）：条顶留 8dp 间隙、左缘内收 8dp，不再满幅贴边；
 *   文字柱满行高、标题（最多两行）置顶/章节时间置底，与封面上下对齐（官方列表行同结构）；
 * - 进度线全宽贴条底兼作与底栏的分割线，与封面/文字隔 4dp 条面色带：
 *   直接贴封面底边会读作封面下划线（主流播放器封面内嵌留白、进度线不碰图，同一道理）；
 * - 点击打开全屏（[onOpen]）；不提供上滑打开或滑动关闭手势；
 * - 无曲目时由调用方隐藏（不占位）。
 */
@Composable
fun MiniPlayerBar(
    track: Track?,
    queueIndex: Int = -1,
    isPlaying: Boolean,
    isLoading: Boolean,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    visible: Boolean = true,
    scrollVisible: Boolean = true,
    floating: Boolean = false,
    bottomFlush: Boolean = false,
    onBarHeightPxChanged: (Int) -> Unit = {},
) {
    if (track == null) return
    val trackKey = "${track.bvid}:${track.cid}"
    val onHeightChanged by rememberUpdatedState(onBarHeightPxChanged)
    DisposableEffect(Unit) {
        onDispose { onHeightChanged(0) }
    }
    // modifier 必须挂在最外层：它是 Box 的直接孩子，align 等 ParentData 才有效；
    // 挂进里面会被 AnimatedVisibility 隔断，对齐丢失、掉到顶部。
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        modifier = modifier,
    ) {
        MiniPlayerBarContent(
            track = track,
            trackKey = trackKey,
            queueIndex = queueIndex,
            isPlaying = isPlaying,
            isLoading = isLoading,
            positionMs = positionMs,
            durationMs = durationMs,
            onToggle = onToggle,
            onOpen = onOpen,
            scrollVisible = scrollVisible,
            floating = floating,
            bottomFlush = bottomFlush,
            onBarHeightPxChanged = onBarHeightPxChanged,
        )
    }
}

@Composable
private fun MiniPlayerBarContent(
    track: Track,
    trackKey: String,
    queueIndex: Int = -1,
    isPlaying: Boolean,
    isLoading: Boolean,
    positionMs: Long,
    durationMs: Long,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    scrollVisible: Boolean = true,
    floating: Boolean = false,
    bottomFlush: Boolean = false,
    onBarHeightPxChanged: (Int) -> Unit = {},
) {
    // 封面/文案/进度口径全走下方共享 helper（横屏贴边坨与条共用同一份，禁止两份口径）
    val coverUrl = rememberMiniCoverUrl(track, trackKey)
    val title = remember(track) { miniPlayerTitle(track) }
    // 副标题=当前歌曲：`03 · 章节名`（队列序号口径；主标题仍是合集名，回答“在听哪本书”）
    val showQueueNumber = LocalShowQueueNumber.current
    val subtitle = remember(track, queueIndex, showQueueNumber) {
        miniPlayerSubtitle(track, queueIndex, showQueueNumber)
    }
    val progress = miniPlayerProgress(positionMs, durationMs)
    val timeText = remember(positionMs, durationMs) {
        if (durationMs > 0L) "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}" else null
    }
    // 封面内嵌小图：顶部/左缘各留 8dp 间隙（见下方行内边距），四角 8dp 圆角
    val coverWidth = 112.dp
    val coverHeight = 63.dp
    val coverGap = 12.dp
    val coverShape = TingBiliShapes.small
    var barHeightPx by remember { mutableFloatStateOf(0f) }
    // 滚动隐藏只改位移：Scaffold 内边距不动，内容不重测、不弹跳
    val scrollOffsetY = remember { Animatable(0f) }
    // 切歌后复位滚动位移
    LaunchedEffect(trackKey) {
        scrollOffsetY.snapTo(0f)
    }
    // 滚动显隐：下滑到底也不改布局，只把条子滑到底栏后面并淡出
    LaunchedEffect(scrollVisible, barHeightPx) {
        if (barHeightPx > 0f) {
            if (scrollVisible) {
                scrollOffsetY.animateTo(0f, animationSpec = androidx.compose.animation.core.tween(250))
            } else {
                scrollOffsetY.animateTo(barHeightPx, animationSpec = androidx.compose.animation.core.tween(250))
            }
        } else {
            scrollOffsetY.snapTo(0f)
        }
    }
    // 滚走（scrollVisible=false）时立即禁交互：250ms 滑出动画期间条子还看得见，
    // 点它会误触打开；位移+淡出只管视觉，不管点击，所以这里要显式禁。
    Surface(
        onClick = onOpen,
        enabled = scrollVisible,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("miniPlayerBar")
            .onSizeChanged {
                barHeightPx = it.height.toFloat()
                onBarHeightPxChanged(it.height)
            }
            .graphicsLayer {
                translationY = scrollOffsetY.value
                // 滚动隐藏（正位移）淡出
                alpha = if (barHeightPx > 0f) {
                    (1f - scrollOffsetY.value / barHeightPx).coerceIn(0f, 1f)
                } else {
                    1f
                }
            },
        shape = when {
            !floating -> RectangleShape
            bottomFlush -> RectangleShape
            else -> TingBiliShapes.large
        },
        // 悬浮时与内容分离：圆角卡片 + 阴影；贴底时与底栏同色连成一体
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (floating) 3.dp else 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 行高取封面高（文字满高对齐靠它）：字体放大到 200% 时 IntrinsicSize 随文字长高，
                    // 封面保持 63dp 居中（REVIEW_REPORT H-05）
                    .height(IntrinsicSize.Max)
                    // 顶部留 8dp 间隙、封面左缘内收 8dp；heightIn(min) 在 padding 内侧：
                    // 最小高只管内容行（63dp 封面），8dp 顶间隙另加，避免内容被压矮
                    .padding(start = 8.dp, top = 8.dp, end = 10.dp)
                    .heightIn(min = coverHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    placeholder = rememberCoverPlaceholderPainter(),
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(coverWidth)
                        .height(coverHeight)
                        .clip(coverShape),
                )
                Spacer(Modifier.width(coverGap))
                // 层级：标题（主）> 章节（次）> 时间（辅，等宽数字）
                // 文字柱满行高：标题置顶、章节时间置底，与封面上下对齐，不再整体居中悬空
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        // 允许换行（最多两行）：长合集名不再被单行省略号吞掉尾巴
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = subtitle,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (timeText != null) {
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                // 高亮：与进度线、高亮字幕同色，不再是辅灰
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.testTag("miniTime"),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                // 固定 48dp 槽位：加载/播放切换不改变文字宽度，避免布局跳动
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(20.dp)
                                .testTag("miniLoading"),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        FilledTonalIconButton(
                            onClick = onToggle,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("miniPlayPause"),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "暂停" else "播放",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            // 进度线全宽贴条底兼作与底栏的分割线：轨道即界限，不另加描边；
            // 与封面/文字隔 4dp 条面色带（主流播放器靠缩略图内边距实现同一隔离）
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    // 真悬浮圆角卡的底角是圆的：全宽线会顶出卡外，收进 14dp 内边距（无生产调用方，仅预览/测试路径）
                    .padding(
                        start = if (floating && !bottomFlush) 14.dp else 0.dp,
                        end = if (floating && !bottomFlush) 14.dp else 0.dp,
                    )
                    .height(3.dp)
                    .testTag("miniProgress"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                strokeCap = StrokeCap.Round,
                // M3 默认在轨道末端画 4dp stop 圆点，细线上像一颗"脏点"，去掉
                drawStopIndicator = {},
            )
        }
    }
}

// ---- 坨/条共享口径（唯一来源：横屏贴边坨直接复用，竖屏条行为不变） ----

/** 进度比例：[durationMs]<=0 时为 0，否则钳制 0..1。 */
internal fun miniPlayerProgress(positionMs: Long, durationMs: Long): Float =
    if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

/** 主标题：合集名优先，空回章节名，再空回 bvid。 */
internal fun miniPlayerTitle(track: Track): String =
    track.videoTitle?.takeIf { it.isNotBlank() } ?: track.title.ifBlank { track.bvid }

/** 副标题/章节口径：有队列序号走 `queueLabel`，否则章节名（坨语义标签同用此口径）。 */
internal fun miniPlayerSubtitle(track: Track, queueIndex: Int, showQueueNumber: Boolean): String =
    if (queueIndex >= 0) track.queueLabel(queueIndex, showQueueNumber)
    else track.title.ifBlank { track.bvid }

/**
 * 封面 URL（条与坨同一口径）：格式按曲目快照，切格式只对后续请求生效；
 * 封面来源/单P 模式读壳层注入值。槽位每 500ms 跟进度重组时 URL 缓存不重复拼串。
 */
@Composable
internal fun rememberMiniCoverUrl(track: Track, trackKey: String): String {
    val imageFormat = rememberPinnedImageFormat(trackKey)
    val coverDisplayMode = LocalCoverDisplayMode.current
    val singlePartUsesBvCover = LocalSinglePartUsesBvCover.current
    return remember(track, coverDisplayMode, singlePartUsesBvCover, imageFormat) {
        track.playbackCover(coverDisplayMode, singlePartUsesBvCover)
            .biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
}

