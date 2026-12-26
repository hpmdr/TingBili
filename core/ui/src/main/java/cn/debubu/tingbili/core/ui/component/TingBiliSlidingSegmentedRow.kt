package cn.debubu.tingbili.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

/** 滑动分段的一个选项：标题必填，小字与图标按需。 */
data class TingBiliSegmentOption<T>(
    val value: T,
    val title: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
)

/** 滑动分段配色：轨道/药丸/选中与未选的标题小字颜色（动画前取值）。 */
data class TingBiliSegmentColors(
    val track: Color,
    val pill: Color,
    val selectedText: Color,
    val unselectedText: Color,
    val selectedSubtitle: Color,
    val unselectedSubtitle: Color,
)

/** 主色款：选中段整块主色（字幕播放模式/逐字点亮/登录方式）。 */
@Composable
fun TingBiliPrimarySegmentColors(): TingBiliSegmentColors {
    val scheme = MaterialTheme.colorScheme
    return TingBiliSegmentColors(
        track = scheme.surfaceVariant,
        pill = scheme.primary,
        selectedText = scheme.onPrimary,
        unselectedText = scheme.onSurfaceVariant,
        selectedSubtitle = scheme.onPrimary.copy(alpha = 0.8f),
        unselectedSubtitle = scheme.onSurfaceVariant,
    )
}

/**
 * 横排等宽分段单选，选中块是一枚会弹簧滑动的主题色药丸（全项目统一的弹性分段）。
 *
 * 行为统一约定：点击当帧按本地乐观序号起步弹簧，不等上层状态回流；上层须把
 * [onSelect] 的值回写到 [selected]（本项目三处均经 DataStore 回流），[selected]
 * 变化时目标段随之对齐（覆盖备份恢复等外部改值）；药丸与色板颜色 240ms 淡变到新主题；
 * 每段文字/图标颜色按药丸覆盖比例渐变，药丸滑到哪段反色跟到哪段；禁用时整组淡出
 * 至 0.38 且不可点。本组件要求恰有一段选中（[selected] 不在选项内时回落首段）。
 *
 * 几何：外部间距（padding/weight 等）由调用方经 [modifier] 给；轨道圆角 [trackRadius]、
 * 轨道与段之间的内边距 [internalPadding] 决定药丸圆角（trackRadius − internalPadding）；
 * 段高由 [segmentVerticalPadding] 或固定 [segmentHeight] 决定。
 */
@Composable
fun <T> TingBiliSlidingSegmentedRow(
    options: List<TingBiliSegmentOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    colors: TingBiliSegmentColors = TingBiliPrimarySegmentColors(),
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    trackRadius: Dp = 12.dp,
    internalPadding: Dp = 0.dp,
    gap: Dp = 8.dp,
    segmentVerticalPadding: Dp = 14.dp,
    segmentHeight: Dp? = null,
    titleTextStyle: TextStyle? = null,
    subtitleTextStyle: TextStyle? = null,
) {
    val titleStyle = titleTextStyle ?: MaterialTheme.typography.titleMedium
    val subStyle = subtitleTextStyle ?: MaterialTheme.typography.labelSmall
    val selectedIndex = options.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    // 乐观目标段：点击立即更新让药丸先动；selected 回流不一致时再对齐
    var targetIndex by remember { mutableIntStateOf(selectedIndex) }
    LaunchedEffect(selectedIndex) { targetIndex = selectedIndex }
    val pillAnim = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(targetIndex) {
        pillAnim.animateTo(
            targetIndex.toFloat(),
            spring(dampingRatio = 0.82f, stiffness = 250f),
        )
    }
    // 色板动画淡变：主题翻转时新色在弹簧途中跟上，落定时已稳定（外观页方案 A 的协调方式）
    val trackColor by animateColorAsState(
        colors.track, tween(240, easing = FastOutSlowInEasing), label = "segTrack",
    )
    val pillColor by animateColorAsState(
        colors.pill, tween(240, easing = FastOutSlowInEasing), label = "segPill",
    )
    val selectedTextColor by animateColorAsState(
        colors.selectedText, tween(240, easing = FastOutSlowInEasing), label = "segSelText",
    )
    val unselectedTextColor by animateColorAsState(
        colors.unselectedText, tween(240, easing = FastOutSlowInEasing), label = "segUnselText",
    )
    val selectedSubtitleColor by animateColorAsState(
        colors.selectedSubtitle, tween(240, easing = FastOutSlowInEasing), label = "segSelSub",
    )
    val unselectedSubtitleColor by animateColorAsState(
        colors.unselectedSubtitle, tween(240, easing = FastOutSlowInEasing), label = "segUnselSub",
    )
    val alpha by animateFloatAsState(
        if (enabled) 1f else 0.38f,
        tween(220, easing = FastOutSlowInEasing),
        label = "segAlpha",
    )
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val padPx = with(density) { internalPadding.toPx() }
    val gapPx = with(density) { gap.toPx() }
    val pillRadius = (trackRadius - internalPadding).coerceAtLeast(0.dp)
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var rowHeightPx by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha },
    ) {
        if (rowWidthPx > 0 && rowHeightPx > 0 && options.isNotEmpty()) {
            val segWPx = (rowWidthPx - padPx * 2 - gapPx * (options.size - 1)) / options.size
            val segHPx = rowHeightPx - padPx * 2
            // 连续轨道：填满组件行区域（外部 padding 已由 modifier 决定组件边界）
            Box(
                modifier = Modifier
                    .size(
                        width = with(density) { rowWidthPx.toDp() },
                        height = with(density) { rowHeightPx.toDp() },
                    )
                    .background(trackColor, RoundedCornerShape(trackRadius)),
            )
            // 选中药丸：弹簧滑动（RTL 时按行方向镜像偏移）
            Box(
                modifier = Modifier
                    .offset {
                        val step = segWPx + gapPx
                        val x = if (rtl) {
                            rowWidthPx - padPx - segWPx - pillAnim.value * step
                        } else {
                            padPx + pillAnim.value * step
                        }
                        IntOffset(x = x.roundToInt(), y = padPx.roundToInt())
                    }
                    .size(
                        width = with(density) { segWPx.toDp() },
                        height = with(density) { segHPx.toDp() },
                    )
                    .graphicsLayer {
                        // 快速移动时药丸轻微拉伸，落定后回正
                        scaleX = 1f + (abs(pillAnim.velocity) * 0.015f).coerceAtMost(0.07f)
                    }
                    .background(pillColor, RoundedCornerShape(pillRadius)),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    rowWidthPx = size.width
                    rowHeightPx = size.height
                }
                .padding(internalPadding)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            options.forEachIndexed { index, option ->
                val selectedSeg = targetIndex == index
                // 药丸覆盖比例：1 = 文字全反为选中色，0 = 未选色，途中在相邻段间渐变
                val coverage = (1f - abs(pillAnim.value - index)).coerceIn(0f, 1f)
                val textColor = lerp(unselectedTextColor, selectedTextColor, coverage)
                val subColor = lerp(unselectedSubtitleColor, selectedSubtitleColor, coverage)
                // 大字体（≥1.5x）不再用固定段高，图标改上下排、标题/小字允许两行，避免 2x 下文字被裁
                val largeFont = density.fontScale >= 1.5f
                val fixedHeight = segmentHeight != null && !largeFont
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(pillRadius))
                        .selectable(
                            selected = selectedSeg,
                            enabled = enabled,
                            role = role,
                            onClick = {
                                targetIndex = index
                                onSelect(option.value)
                            },
                        )
                        .then(
                            if (fixedHeight) Modifier.height(segmentHeight!!)
                            else Modifier.padding(
                                vertical = if (largeFont) segmentVerticalPadding.coerceAtMost(8.dp) else segmentVerticalPadding,
                            ),
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = if (fixedHeight) {
                        Arrangement.Center
                    } else {
                        Arrangement.Top
                    },
                ) {
                    if (largeFont) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (option.icon != null) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = null,
                                    tint = textColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                text = option.title,
                                style = titleStyle,
                                color = textColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (option.icon != null) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = null,
                                    tint = textColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = option.title,
                                style = titleStyle,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    if (!option.subtitle.isNullOrEmpty()) {
                        Text(
                            text = option.subtitle,
                            style = subStyle,
                            color = subColor,
                            maxLines = if (largeFont) 2 else 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
