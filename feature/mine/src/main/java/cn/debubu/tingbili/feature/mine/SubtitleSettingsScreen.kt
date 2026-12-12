package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Gradient
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerticalAlignCenter
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSliderRow
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.data.model.SweepStyle

/**
 * 字幕设置：顺序按生效范围从宽到窄——播放模式 → 基础（三模式通用）→
 * 滚动跟随（完整/均衡，省电置灰）→ 扫光（仅完整，非完整置灰）→ 高级。
 * 不生效的整组置灰保留位置（全置灰、页面长度不变）；所有改动即时落盘。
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
    val isPowerSaver = playbackMode == SubtitlePlaybackMode.POWER_SAVER
    val isFull = playbackMode == SubtitlePlaybackMode.FULL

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                SettingSectionLabel("播放模式")
                SettingsGroup(modifier = Modifier.selectableGroup()) {
                    PlaybackModeSegmented(
                        mode = playbackMode,
                        onSelect = { vm.setPlaybackMode(it) },
                    )
                }
            }

            Column {
                SettingSectionLabel("基础 · 三种模式都生效")
                SettingsGroup {
                    SettingSliderRow(
                        icon = Icons.Filled.FormatSize,
                        accent = SettingAccent.PURPLE,
                        title = "字号",
                        subtitle = "小卡与全屏共用",
                        valueText = "${(subtitleScale * 100).toInt()}%",
                        value = (subtitleScale * 100).toInt(),
                        valueRange = 85..130,
                        step = 1,
                        onValueChange = { vm.setSubtitleScale(it / 100f) },
                    )
                    SettingDivider()
                    SettingSliderRow(
                        icon = Icons.Filled.FormatLineSpacing,
                        accent = SettingAccent.BLUE,
                        title = "行间距",
                        subtitle = "小卡与全屏共用",
                        valueText = "${lineSpacing}dp",
                        value = lineSpacing,
                        valueRange = 0..12,
                        step = 1,
                        onValueChange = { vm.setSubtitleLineSpacing(it) },
                    )
                }
            }

            Column {
                SettingSectionLabel("滚动跟随 · 完整 / 均衡生效，省电置灰")
                SettingsGroup {
                    SettingSliderRow(
                        icon = Icons.Filled.VerticalAlignCenter,
                        accent = SettingAccent.INDIGO,
                        title = "锚点位置",
                        subtitle = "当前行在屏幕中的高度",
                        valueText = "$anchorRatio%",
                        value = anchorRatio,
                        valueRange = 10..55,
                        step = 1,
                        enabled = !isPowerSaver,
                        onValueChange = { vm.setFullscreenAnchorRatio(it) },
                    )
                    SettingDivider()
                    SettingSliderRow(
                        icon = Icons.Filled.CenterFocusStrong,
                        accent = SettingAccent.CYAN,
                        title = "焦点半径",
                        subtitle = "偏离多远开始缩小变淡",
                        valueText = "$radius%",
                        value = radius,
                        valueRange = 20..90,
                        step = 5,
                        enabled = !isPowerSaver,
                        onValueChange = { vm.setFullscreenFocusRadius(it) },
                    )
                    SettingDivider()
                    SettingSliderRow(
                        icon = Icons.Filled.ZoomOut,
                        accent = SettingAccent.BLUE,
                        title = "最小缩放",
                        subtitle = "离焦点最远行的大小",
                        valueText = "%.2f".format(scaleMin / 100f),
                        value = scaleMin,
                        valueRange = 80..100,
                        step = 1,
                        enabled = !isPowerSaver,
                        onValueChange = { vm.setFullscreenScaleMin(it) },
                    )
                    SettingDivider()
                    SettingSliderRow(
                        icon = Icons.Filled.ZoomIn,
                        accent = SettingAccent.BLUE,
                        title = "最大缩放",
                        subtitle = "当前行的放大",
                        valueText = "%.2f".format(scaleMax / 100f),
                        value = scaleMax,
                        valueRange = 100..130,
                        step = 1,
                        enabled = !isPowerSaver,
                        onValueChange = { vm.setFullscreenScaleMax(it) },
                    )
                    SettingDivider()
                    SettingSwitchRow(
                        icon = Icons.Filled.Gradient,
                        accent = SettingAccent.CYAN,
                        title = "行间渐变",
                        subtitle = if (isPowerSaver) "省电模式下不生效" else "开：连续流动；关：三档明暗",
                        checked = gradient,
                        onCheckedChange = { vm.setMiniGradient(it) },
                        enabled = !isPowerSaver,
                    )
                    SettingDivider()
                    SettingSwitchRow(
                        icon = Icons.Filled.BlurOn,
                        accent = SettingAccent.AMBER,
                        title = "视口边缘渐隐",
                        subtitle = "上下行淡入淡出",
                        checked = edgeFade,
                        onCheckedChange = { vm.setEdgeFade(it) },
                        enabled = !isPowerSaver,
                    )
                }
            }

            Column {
                SettingSectionLabel("扫光 · 仅完整生效")
                SettingsGroup(modifier = Modifier.selectableGroup()) {
                    SweepStyleSegmented(
                        style = sweepStyle,
                        enabled = isFull,
                        onSelect = { vm.setSweepStyle(it) },
                    )
                    SettingDivider()
                    SettingSliderRow(
                        icon = Icons.Filled.Timer,
                        accent = SettingAccent.PINK,
                        title = "扫光偏移",
                        subtitle = "正数提前、负数延后",
                        valueText = sweepOffsetText(sweepOffsetMs),
                        value = sweepOffsetMs / 100,
                        valueRange = -20..20,
                        step = 1,
                        enabled = isFull,
                        onValueChange = { vm.setKaraokeSweepOffsetMs(it * 100) },
                    )
                }
            }

            Column {
                SettingSectionLabel("高级")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.Straighten,
                        accent = SettingAccent.INDIGO,
                        title = "显示锚线",
                        subtitle = "调试辅助：在全屏字幕画出锚线",
                        checked = showAnchorLine,
                        onCheckedChange = { vm.setShowAnchorLine(it) },
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "字号叠加系统字体大小；缩放只改绘制、不改布局行高，保持顶边锚定。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 扫光偏移文案：正数提前、负数延后，100ms 一档。 */
private fun sweepOffsetText(offsetMs: Int): String = when {
    offsetMs > 0 -> "+%.1fs".format(offsetMs / 1000f)
    offsetMs < 0 -> "-%.1fs".format(-offsetMs / 1000f)
    else -> "0s"
}

/** 播放模式横向三段：唯一的渲染模式入口，一行三键。 */
@Composable
private fun PlaybackModeSegmented(
    mode: SubtitlePlaybackMode,
    onSelect: (SubtitlePlaybackMode) -> Unit,
) {
    val items = listOf(
        SubtitlePlaybackMode.FULL to ("完整" to "滚动跟随 + 扫光"),
        SubtitlePlaybackMode.BALANCED to ("均衡" to "滚动跟随 · 无扫光"),
        SubtitlePlaybackMode.POWER_SAVER to ("省电" to "闪现切换 · 无动画"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val selected = value == mode
            Surface(
                onClick = { onSelect(value) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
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

/** 扫光样式横向两段：一行两键；非完整模式整行置灰不可点。 */
@Composable
private fun SweepStyleSegmented(
    style: SweepStyle,
    enabled: Boolean,
    onSelect: (SweepStyle) -> Unit,
) {
    val items = listOf(
        SweepStyle.CLASSIC to ("经典" to "暗底 + 粉扫"),
        SweepStyle.BRIGHT to ("亮扫" to "主题底 + 亮层"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.38f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (value, label) ->
            val selected = value == style
            Surface(
                onClick = { onSelect(value) },
                enabled = enabled,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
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
