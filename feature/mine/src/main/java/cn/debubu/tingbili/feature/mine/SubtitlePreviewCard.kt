package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.ui.subtitle.SubtitleFocusConfig
import cn.debubu.tingbili.core.ui.subtitle.SubtitleStage
import cn.debubu.tingbili.core.ui.subtitle.SubtitleVariant
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

private data class SubtitlePreviewLine(
    val text: String,
    val startMs: Long,
    val endMs: Long,
)

private val PreviewLines = listOf(
    SubtitlePreviewLine("晚风吹过安静的街角", 0L, 2_600L),
    SubtitlePreviewLine("路灯把影子拉得很长", 2_600L, 5_200L),
    SubtitlePreviewLine("我们就这样慢慢走着", 5_200L, 7_800L),
    SubtitlePreviewLine("把今天说给夜色听", 7_800L, 10_400L),
    SubtitlePreviewLine("明天还会有新的故事", 10_400L, 13_000L),
)

private const val PREVIEW_CURRENT_INDEX = 2
/** 静态示例位置：停在当前行中段（扫光可见已唱/未唱分界），不订阅任何播放进度流。 */
private const val PREVIEW_POSITION_MS = 5_200L + 900L

/**
 * 字幕设置宽内容左侧的实时预览卡（ADAPTIVE_REFLOW_PLAN §3 页 14 / §10.14）：
 * 复用全屏同一套 [SubtitleStage] 渲染，用当前设置参数重放 5 行静态示例字幕，
 * 实时应用播放模式（省电=静态/完整=扫光/均衡=无扫光）、字号、行距、锚点、清楚范围、
 * 缩放、亮度过渡、边缘淡入、扫光样式/偏移与定位线；不新增"应用"按钮、不订阅播放流。
 */
@Composable
internal fun SubtitlePreviewCard(
    playbackMode: SubtitlePlaybackMode,
    subtitleScale: Float,
    lineSpacing: Int,
    anchorRatio: Int,
    radius: Int,
    scaleMin: Int,
    scaleMax: Int,
    gradient: Boolean,
    edgeFade: Boolean,
    sweepStyle: SweepStyle,
    sweepOffsetMs: Int,
    showAnchorLine: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val isPowerSaver = playbackMode == SubtitlePlaybackMode.POWER_SAVER
    val isFull = playbackMode == SubtitlePlaybackMode.FULL
    val config = SubtitleFocusConfig(
        variant = SubtitleVariant.FULLSCREEN,
        anchorRatioPercent = anchorRatio,
        radiusPercent = radius,
        scaleMinPercent = scaleMin,
        scaleMaxPercent = scaleMax,
        sweep = isFull,
        sweepStyle = sweepStyle,
        edgeFade = edgeFade,
        miniGradient = gradient,
        staticMode = isPowerSaver,
        showAnchorLine = showAnchorLine,
    )
    val shape = TingBiliShapes.xLarge
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), shape)
            .padding(TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "实时预览",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = subtitleModeLabel(playbackMode),
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(TingBiliShapes.full)
                    .background(scheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Text(
            text = "按全屏字幕效果实时渲染，修改左侧任意项即时生效",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(TingBiliShapes.large)
                .background(scheme.background)
                .semantics { contentDescription = "字幕实时预览" },
        ) {
            // 设置参数变化时用 key 重建渲染器：静态示例不播放帧循环，参数一变即可重算焦点排布。
            key(config, subtitleScale, lineSpacing, sweepOffsetMs, PREVIEW_POSITION_MS) {
                SubtitleStage(
                    items = PreviewLines,
                    currentIndex = PREVIEW_CURRENT_INDEX,
                    navigationGeneration = 0,
                    config = config,
                    fontScale = subtitleScale,
                    positionMs = PREVIEW_POSITION_MS,
                    isPlaying = false,
                    speed = 1f,
                    modifier = Modifier.fillMaxSize(),
                    lineSpacing = lineSpacing.dp,
                    sweepOffsetMs = sweepOffsetMs.toLong(),
                    key = { index, _ -> index },
                    text = { it.text },
                    startMs = { it.startMs },
                    endMs = { it.endMs },
                )
            }
        }
    }
}
