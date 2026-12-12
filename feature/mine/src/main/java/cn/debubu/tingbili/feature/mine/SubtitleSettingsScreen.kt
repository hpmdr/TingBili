package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliStepSlider
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.ui.subtitle.KaraokeSweep
import cn.debubu.tingbili.core.ui.subtitle.sweepPalette
import cn.debubu.tingbili.core.ui.subtitle.LyricFocusMath
import cn.debubu.tingbili.core.ui.subtitle.TIGHT_LINE_HEIGHT

/**
 * 字幕设置：顶部新三档（完整/均衡/省电）+ 通用（小卡与全屏共用）+ 全屏字幕 + 高级。
 * 所有改动即时落盘；预览卡与播放页共用同一套焦点公式。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSettingsScreen(
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val subtitleScale by vm.subtitleScale.collectAsStateWithLifecycle()
    val anchorRatio by vm.fullscreenAnchorRatio.collectAsStateWithLifecycle()
    val radius by vm.fullscreenFocusRadius.collectAsStateWithLifecycle()
    val scaleMin by vm.fullscreenScaleMin.collectAsStateWithLifecycle()
    val scaleMax by vm.fullscreenScaleMax.collectAsStateWithLifecycle()
    val lineSpacing by vm.subtitleLineSpacing.collectAsStateWithLifecycle()
    val gradient by vm.miniGradient.collectAsStateWithLifecycle()
    val sweepStyle by vm.sweepStyle.collectAsStateWithLifecycle()
    val sweepOffsetMs by vm.karaokeSweepOffsetMs.collectAsStateWithLifecycle()
    val playbackMode by vm.playbackMode.collectAsStateWithLifecycle()
    val edgeFade by vm.edgeFade.collectAsStateWithLifecycle()
    val showAnchorLine by vm.showAnchorLine.collectAsStateWithLifecycle()

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "字幕",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = MiniPlayerClearance)
                .padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            SubtitlePreviewCard(
                subtitleScale = subtitleScale,
                anchorText = "$anchorRatio%",
                radius = radius,
                scaleMin = scaleMin,
                scaleMax = scaleMax,
                sweep = playbackMode == SubtitlePlaybackMode.FULL,
                lineSpacingDp = lineSpacing,
                staticMode = playbackMode == SubtitlePlaybackMode.POWER_SAVER,
                sweepStyle = sweepStyle,
            )

            SectionLabel("播放模式")
            SettingCard {
                PlaybackModeSegmented(
                    mode = playbackMode,
                    onSelect = { vm.setPlaybackMode(it) },
                )
            }

            SectionLabel("通用（小卡与全屏共用）")
            SettingCard {
                SettingSliderRow("字号", "${(subtitleScale * 100).toInt()}%", (subtitleScale * 100).toInt(), 85..130, 1) {
                    vm.setSubtitleScale(it / 100f)
                }
                SettingSliderRow("行间距", "${lineSpacing}dp", lineSpacing, 0..12, 1) { vm.setSubtitleLineSpacing(it) }
                SettingCheckRow(
                    "行间渐变", "开：连续流动；关：三档明暗", gradient,
                    enabled = playbackMode != SubtitlePlaybackMode.POWER_SAVER,
                    onChange = { vm.setMiniGradient(it) },
                )
                if (playbackMode == SubtitlePlaybackMode.FULL) {
                    SettingSliderRow(
                        "扫光偏移",
                        sweepOffsetText(sweepOffsetMs),
                        sweepOffsetMs / 100,
                        -20..20,
                        1,
                    ) { vm.setKaraokeSweepOffsetMs(it * 100) }
                    SweepStyleSegmented(
                        style = sweepStyle,
                        onSelect = { vm.setSweepStyle(it) },
                    )
                }
            }

            SectionLabel("全屏字幕")
            SettingCard {
                val staticOff = playbackMode != SubtitlePlaybackMode.POWER_SAVER
                SettingSliderRow("锚点位置", "$anchorRatio%", anchorRatio, 10..55, 1, enabled = staticOff) { vm.setFullscreenAnchorRatio(it) }
                SettingSliderRow("焦点半径", "$radius%", radius, 20..90, 5, enabled = staticOff) { vm.setFullscreenFocusRadius(it) }
                SettingSliderRow("最小缩放", "%.2f".format(scaleMin / 100f), scaleMin, 80..100, 1, enabled = staticOff) { vm.setFullscreenScaleMin(it) }
                SettingSliderRow("最大缩放", "%.2f".format(scaleMax / 100f), scaleMax, 100..130, 1, enabled = staticOff) { vm.setFullscreenScaleMax(it) }
                SettingCheckRow(
                    "视口边缘渐隐", "上下行淡入淡出，可关闭", edgeFade,
                    enabled = staticOff,
                    onChange = { vm.setEdgeFade(it) },
                )
            }

            SectionLabel("高级")
            SettingCard {
                SettingCheckRow("显示锚线", "调试辅助：在全屏字幕画出锚线", showAnchorLine) { vm.setShowAnchorLine(it) }
            }

            Text(
                text = "字号叠加系统字体大小；缩放只改绘制、不改布局行高，保持顶边锚定。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

/** 扫光偏移文案：正数提前、负数延后，100ms 一档。 */
private fun sweepOffsetText(offsetMs: Int): String = when {
    offsetMs > 0 -> "+%.1fs".format(offsetMs / 1000f)
    offsetMs < 0 -> "-%.1fs".format(-offsetMs / 1000f)
    else -> "0s"
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 2.dp),
    )
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) { content() }
}

/** 单行调节项：标题 + 滑杆 + 数值挤在一行，标题与数值定宽保证各组滑杆左右对齐。 */
@Composable
private fun SettingSliderRow(
    title: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    step: Int,
    enabled: Boolean = true,
    onValueChange: (Int) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.38f),
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(64.dp))
        TingBiliStepSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            step = step,
            enabled = enabled,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
            modifier = Modifier.width(56.dp),
        )
    }
}

@Composable
private fun SettingCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .alpha(if (enabled) 1f else 0.38f),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (enabled) subtitle else "$subtitle（静态歌词下不生效）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Checkbox(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** 播放模式三段总开关（方案 A）：唯一的渲染模式入口，替代原来的两个分散开关。 */
@Composable
private fun PlaybackModeSegmented(
    mode: SubtitlePlaybackMode,
    onSelect: (SubtitlePlaybackMode) -> Unit,
) {
    val items = listOf(
        SubtitlePlaybackMode.FULL to "完整",
        SubtitlePlaybackMode.BALANCED to "均衡",
        SubtitlePlaybackMode.POWER_SAVER to "省电",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val selected = value == mode
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 10.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = when (value) {
                            SubtitlePlaybackMode.FULL -> "滚动跟随 + 扫光"
                            SubtitlePlaybackMode.BALANCED -> "滚动跟随 · 无扫光"
                            SubtitlePlaybackMode.POWER_SAVER -> "闪现切换 · 无动画"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 实时预览：三行样例与播放页共用 LyricFocusMath 同一套 smoothstep 焦点公式；
 * 中行 e=1，两侧按半径行数衰减，扫光开关决定中行亮层。 */
@Composable
private fun SweepStyleSegmented(
    style: SweepStyle,
    onSelect: (SweepStyle) -> Unit,
) {
    val items = listOf(
        SweepStyle.CLASSIC to ("经典" to "暗底 + 粉扫"),
        SweepStyle.BRIGHT to ("亮扫" to "主题底 + 亮扫"),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val selected = value == style
            Surface(
                onClick = { onSelect(value) },
                shape = RoundedCornerShape(12.dp),
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(vertical = 10.dp),
                ) {
                    Text(
                        text = label.first,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = label.second,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubtitlePreviewCard(
    subtitleScale: Float,
    anchorText: String,
    radius: Int,
    scaleMin: Int,
    scaleMax: Int,
    sweep: Boolean,
    lineSpacingDp: Int,
    staticMode: Boolean = false,
    sweepStyle: SweepStyle = SweepStyle.CLASSIC,
) {
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val bright = MaterialTheme.colorScheme.primary
    val radiusRows = radius / 20f
    val style = MaterialTheme.typography.titleMedium.copy(
        fontSize = MaterialTheme.typography.titleMedium.fontSize * subtitleScale,
        lineHeight = MaterialTheme.typography.titleMedium.fontSize * TIGHT_LINE_HEIGHT * subtitleScale,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // 预览即所得：行间距同样作用于三行样例，拖滑杆立刻能看到松紧。
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(lineSpacingDp.dp),
    ) {
        Text(text = "预览 · 锚点 $anchorText", style = MaterialTheme.typography.labelSmall, color = bright)
        Spacer(Modifier.height(4.dp))
        listOf("和喜欢的人一起去看海吧", "今晚的月色真美", "风也温柔，你也一样").forEachIndexed { idx, sample ->
            val e = LyricFocusMath.weight(kotlin.math.abs(idx - 1).toFloat(), radiusRows)
            val s = LyricFocusMath.lerpFloat(scaleMin / 100f, scaleMax / 100f, e)
            val a = LyricFocusMath.lerpFloat(0.25f, 1f, e)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.graphicsLayer { scaleX = s; scaleY = s; alpha = a }) {
                // 静态预览：中行直接全亮单层，不画扫光（与播放页静态分支同语义）。
                if (idx == 1 && sweep && !staticMode) {
                    KaraokeSweep(
                        text = sample,
                        style = style,
                        progress = { 0.62f },
                        unsungColor = sweepPalette(sweepStyle, LocalDarkTheme.current, bright, dim).first,
                        sungColor = sweepPalette(sweepStyle, LocalDarkTheme.current, bright, dim).second,
                    )
                } else {
                    Text(text = sample, style = style, color = lerp(dim, bright, e), textAlign = TextAlign.Center)
                }
            }
        }
    }
}