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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * 字幕设置：顶部播放模式总开关 + 扫光效果 + 通用 + 全屏字幕 + 高级。
 * 与播放设置/播放封面/外观同视觉语言：SettingSectionLabel + SettingsGroup，
 * 滑杆为行内整宽细轨（免弹层、拖动即生效），所有改动即时落盘。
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
                    SettingRadioRow(
                        title = "完整",
                        subtitle = "滚动跟随 + 扫光",
                        selected = playbackMode == SubtitlePlaybackMode.FULL,
                        onClick = { vm.setPlaybackMode(SubtitlePlaybackMode.FULL) },
                    )
                    SettingDivider()
                    SettingRadioRow(
                        title = "均衡",
                        subtitle = "滚动跟随 · 无扫光",
                        selected = playbackMode == SubtitlePlaybackMode.BALANCED,
                        onClick = { vm.setPlaybackMode(SubtitlePlaybackMode.BALANCED) },
                    )
                    SettingDivider()
                    SettingRadioRow(
                        title = "省电",
                        subtitle = "闪现切换 · 无动画",
                        selected = isPowerSaver,
                        onClick = { vm.setPlaybackMode(SubtitlePlaybackMode.POWER_SAVER) },
                    )
                }
            }

            if (isFull) {
                Column {
                    SettingSectionLabel("扫光效果")
                    SettingsGroup(modifier = Modifier.selectableGroup()) {
                        SettingRadioRow(
                            title = "经典",
                            subtitle = "暗底 + 粉扫",
                            selected = sweepStyle == SweepStyle.CLASSIC,
                            onClick = { vm.setSweepStyle(SweepStyle.CLASSIC) },
                        )
                        SettingDivider()
                        SettingRadioRow(
                            title = "亮扫",
                            subtitle = "主题底 + 亮层",
                            selected = sweepStyle == SweepStyle.BRIGHT,
                            onClick = { vm.setSweepStyle(SweepStyle.BRIGHT) },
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
                            onValueChange = { vm.setKaraokeSweepOffsetMs(it * 100) },
                        )
                    }
                }
            }

            Column {
                SettingSectionLabel("通用")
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
                }
            }

            Column {
                SettingSectionLabel("全屏字幕")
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
                        subtitle = "偏离当前行多远开始缩小变淡",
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
                }
            }

            Column {
                SettingSectionLabel("高级")
                SettingsGroup {
                    SettingSwitchRow(
                        icon = Icons.Filled.BlurOn,
                        accent = SettingAccent.AMBER,
                        title = "视口边缘渐隐",
                        subtitle = "上下行淡入淡出",
                        checked = edgeFade,
                        onCheckedChange = { vm.setEdgeFade(it) },
                        enabled = !isPowerSaver,
                    )
                    SettingDivider()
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
