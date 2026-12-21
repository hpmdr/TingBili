package cn.debubu.tingbili.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import cn.debubu.tingbili.core.ui.LocalCoverDisplayMode
import cn.debubu.tingbili.core.ui.rememberPinnedImageFormat
import cn.debubu.tingbili.core.ui.LocalShowQueueNumber
import cn.debubu.tingbili.core.ui.LocalSinglePartUsesBvCover
import cn.debubu.tingbili.core.ui.formatDurationMs
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import coil3.compose.AsyncImage
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * mini 播放条：底边 3dp 进度线，层级只有三层：标题（主）→ 章节 + 等宽时间（次/辅）
 * → 圆形播放键（唯一强调色）。
 * - [visible] 只管有无（无曲目时调用方直接不组合，平时恒 true；保留参数给预览/测试）；
 * - [scrollVisible] 只做位移+淡出，不改布局：内容内边距全程不动，滑到底不弹；
 * - [floating] 悬浮卡片样式：圆角 + 阴影，盖在内容上，列表从它后面滚过；
 *   为 false 时是贴底全宽矩形（与底栏连成一体）。
 * - [bottomFlush] 只在悬浮时有效：底部直角、顶部 16dp 圆角，视觉上与底栏连成一体。
 * - 封面 16:9 满条高左缘贴边显示（128×72dp）：与底栏融合时封面即条的左半截海报，
 *   进度线只走文字区（起点与文字左对齐），不压封面；
 * - 条上上滑超过阈值（或快速上甩）打开全屏（[onOpen]）；
 * - 不提供滑动关闭：关闭后同首歌无召回入口、进不去播放页，误触代价太大故禁用；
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
) {
    if (track == null) return
    val trackKey = "${track.bvid}:${track.cid}"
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
) {
    // 格式按曲目快照：切格式不重载正在播的封面只对后续请求生效切歌/切章才用新格式
    val imageFormat = rememberPinnedImageFormat(trackKey)
    val coverDisplayMode = LocalCoverDisplayMode.current
    val singlePartUsesBvCover = LocalSinglePartUsesBvCover.current
    // 槽位每 500ms 跟进度重组一次：URL 与文案缓存，不重复拼串
    val coverUrl = remember(track, coverDisplayMode, singlePartUsesBvCover, imageFormat) {
        track.playbackCover(coverDisplayMode, singlePartUsesBvCover)
            .biliImage(BiliImageVariant.ListThumb, imageFormat)
    }
    val title = remember(track) {
        track.videoTitle?.takeIf { it.isNotBlank() } ?: track.title.ifBlank { track.bvid }
    }
    // 副标题=当前歌曲：`03 · 章节名`（队列序号口径；主标题仍是合集名，回答“在听哪本书”）
    val showQueueNumber = LocalShowQueueNumber.current
    val subtitle = remember(track, queueIndex, showQueueNumber) {
        if (queueIndex >= 0) track.queueLabel(queueIndex, showQueueNumber)
        else track.title.ifBlank { track.bvid }
    }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val timeText = remember(positionMs, durationMs) {
        if (durationMs > 0L) "${formatDurationMs(positionMs)} / ${formatDurationMs(durationMs)}" else null
    }
    // 封面左缘 bleed：左侧圆角跟随条形（融合时底边直角、悬浮时四角圆），右侧直角接文字区
    val coverWidth = 128.dp
    val coverGap = 12.dp
    val coverShape = when {
        !floating -> RectangleShape
        bottomFlush -> RoundedCornerShape(topStart = 16.dp)
        else -> RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)
    }
    val offsetY = remember { Animatable(0f) }
    var barHeightPx by remember { mutableFloatStateOf(0f) }
    // 滚动隐藏只改位移：Scaffold 内边距不动，内容不重测、不弹跳
    val scrollOffsetY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // 切歌后复位手势位移
    LaunchedEffect(trackKey) {
        offsetY.snapTo(0f)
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
    // 上滑打开全屏的阈值
    val openThreshold = max(72f, barHeightPx * OPEN_FRACTION)

    // 滚走（scrollVisible=false）时立即禁交互：250ms 滑出动画期间条子还看得见，
    // 点它会误触打开；位移+淡出只管视觉，不管点击，所以这里要显式禁。
    Surface(
        onClick = onOpen,
        enabled = scrollVisible,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("miniPlayerBar")
            .onSizeChanged { barHeightPx = it.height.toFloat() }
            .graphicsLayer {
                translationY = offsetY.value + scrollOffsetY.value
                // 上滑打开（负位移）与滚动隐藏（正位移）各自淡出，相乘叠加
                val dragAlpha = if (barHeightPx > 0f) {
                    (1f + offsetY.value / barHeightPx).coerceIn(0f, 1f)
                } else {
                    1f
                }
                val scrollAlpha = if (barHeightPx > 0f) {
                    (1f - scrollOffsetY.value / barHeightPx).coerceIn(0f, 1f)
                } else {
                    1f
                }
                alpha = dragAlpha * scrollAlpha
            }
            .draggable(
                orientation = Orientation.Vertical,
                enabled = scrollVisible,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        offsetY.snapTo((offsetY.value + delta).coerceAtMost(0f))
                    }
                },
                onDragStopped = { velocity ->
                    scope.launch {
                        if (offsetY.value < -openThreshold || velocity < -FLING_VELOCITY_PX_S) {
                            // 直接打开：飞行动画下一帧就被全屏盖住，只加延迟不加效果
                            onOpen()
                            offsetY.snapTo(0f)
                        } else {
                            offsetY.animateTo(0f)
                        }
                    }
                },
            ),
        shape = when {
            !floating -> RectangleShape
            bottomFlush -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
            else -> RoundedCornerShape(16.dp)
        },
        // 悬浮时与内容分离：圆角卡片 + 阴影；贴底时与底栏同色连成一体
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (floating) 3.dp else 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // 用最小高度而不是固定高度：系统字体放大到 200% 时两行文本需要更多空间（REVIEW_REPORT H-05）；
                    // 72dp 封面高即 16:9 宽 128dp，字体放大时封面保持该尺寸居中、行随文字长高
                    .heightIn(min = 72.dp)
                    // 左侧不留内边距：封面贴条左缘满高显示
                    .padding(start = 0.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(coverWidth)
                        .height(72.dp)
                        .clip(coverShape),
                )
                Spacer(Modifier.width(coverGap))
                // 层级：标题（主）> 章节（次）> 时间（辅，等宽数字）
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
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
            // 进度线落在底边、只走文字区（起点=封面宽+间隙，与标题左对齐）：不压封面读作"时间轴"
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = coverWidth + coverGap, end = 14.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp))
                    .testTag("miniProgress"),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                strokeCap = StrokeCap.Round,
                // M3 默认在轨道末端画 4dp stop 圆点，细线上像一颗"脏点"，去掉
                drawStopIndicator = {},
            )
            Spacer(Modifier.height(7.dp))
        }
    }
}

private const val OPEN_FRACTION = 0.35f
private const val FLING_VELOCITY_PX_S = 500f
