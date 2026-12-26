package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSliderRow
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliSegmentOption
import cn.debubu.tingbili.core.ui.component.TingBiliSlidingSegmentedRow
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/**
 * 字幕设置：顺序按生效范围从宽到窄——播放模式 → 基础（三模式通用）→
 * 滚动跟随（完整/均衡，省电置灰）→ 扫光（仅完整，非完整置灰）→ 高级。
 * 不生效的整组置灰保留位置（全置灰、页面长度不变）；所有改动即时落盘。
 *
 * 宽内容（容器 ≥720dp）：左 40% 粘性实时预览卡 + 右 60% 原有全部分组控件可滚动；
 * 窄内容保持原单列顺序。不新增控件/不改变写库语义。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSettingsScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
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

    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        title = "字幕",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fontScale = LocalWindowLayout.current.fontScale
            val wide = isWideSettingsContent(maxWidth, fontScale)
            val sections: @Composable ColumnScope.() -> Unit = {
                Column {
                    SettingSectionLabel("播放模式 · 越往右越省电")
                    SettingsGroup {
                        PlaybackModeSegmented(
                            mode = playbackMode,
                            onSelect = { vm.setPlaybackMode(it) },
                        )
                    }
                    PlaybackModeDesc(mode = playbackMode)
                }

                Column {
                    SettingSectionLabel("基础 · 所有模式都生效")
                    SettingsGroup {
                        SettingSliderRow(
                            icon = Icons.Filled.FormatSize,
                            accent = SettingAccent.PURPLE,
                            title = "文字大小",
                            subtitle = "小字幕和全屏字幕一起变",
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
                            subtitle = "行与行隔多远，小字幕和全屏字幕一起变",
                            valueText = "${lineSpacing}dp",
                            value = lineSpacing,
                            valueRange = 0..12,
                            step = 1,
                            onValueChange = { vm.setSubtitleLineSpacing(it) },
                        )
                    }
                }

                Column {
                    SettingSectionLabel("全屏字幕 · 当前行怎么跟")
                    SettingsGroup {
                        SettingSliderRow(
                            icon = Icons.Filled.VerticalAlignCenter,
                            accent = SettingAccent.INDIGO,
                            title = "当前行停在多高",
                            subtitle = "正在唱的那行，停在偏上还是居中",
                            valueText = "$anchorRatio%",
                            value = anchorRatio,
                            valueRange = 10..55,
                            step = 1,
                            onValueChange = { vm.setFullscreenAnchorRatio(it) },
                        )
                        SettingDivider()
                        SettingSliderRow(
                            icon = Icons.Filled.CenterFocusStrong,
                            accent = SettingAccent.CYAN,
                            title = "清楚范围多大",
                            subtitle = "离当前行多远的字开始变小变淡",
                            valueText = "$radius%",
                            value = radius,
                            valueRange = 20..90,
                            step = 5,
                            onValueChange = { vm.setFullscreenFocusRadius(it) },
                        )
                        SettingDivider()
                        SettingSliderRow(
                            icon = Icons.Filled.ZoomOut,
                            accent = SettingAccent.BLUE,
                            title = "远处的字多小",
                            subtitle = "离当前行最远的字能缩到多小",
                            valueText = "%.2f".format(scaleMin / 100f),
                            value = scaleMin,
                            valueRange = 80..100,
                            step = 1,
                            onValueChange = { vm.setFullscreenScaleMin(it) },
                        )
                        SettingDivider()
                        SettingSliderRow(
                            icon = Icons.Filled.ZoomIn,
                            accent = SettingAccent.BLUE,
                            title = "正在唱的字多大",
                            subtitle = "把正在唱的那行突出到多大",
                            valueText = "%.2f".format(scaleMax / 100f),
                            value = scaleMax,
                            valueRange = 100..130,
                            step = 1,
                            onValueChange = { vm.setFullscreenScaleMax(it) },
                        )
                        SettingDivider()
                        SettingSwitchRow(
                            icon = Icons.Filled.Gradient,
                            accent = SettingAccent.CYAN,
                            title = "亮度顺滑过渡",
                            subtitle = if (isPowerSaver) "省电下固定渐变过渡" else "开：由近到远顺滑变小变暗；关：只有最亮和最暗两档",
                            checked = gradient,
                            onCheckedChange = { vm.setMiniGradient(it) },
                            enabled = !isPowerSaver,
                        )
                        SettingDivider()
                        SettingSwitchRow(
                            icon = Icons.Filled.BlurOn,
                            accent = SettingAccent.AMBER,
                            title = "边缘淡入淡出",
                            subtitle = "滑到顶部和底部的字慢慢消失",
                            checked = edgeFade,
                            onCheckedChange = { vm.setEdgeFade(it) },
                        )
                    }
                }

                Column {
                    SettingSectionLabel("逐字点亮 · 只在完整里能调")
                    SettingsGroup {
                        SweepStyleSegmented(
                            style = sweepStyle,
                            enabled = isFull,
                            onSelect = { vm.setSweepStyle(it) },
                        )
                        SettingDivider()
                        SettingSliderRow(
                            icon = Icons.Filled.Timer,
                            accent = SettingAccent.PINK,
                            title = "点亮早晚",
                            subtitle = "点亮和歌声对不上就调这个，往大调提前",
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
                            title = "显示定位线（调试用）",
                            subtitle = "画条线标出当前行位置，平时不用开",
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
                        text = "文字大小会再叠加手机系统字体；放大缩小只改变观感，不影响排版，行不会乱跳。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (wide) {
                val contentWidth = maxWidth.coerceAtMost(SettingsWideContentMaxWidth)
                val widths = resolvePreviewControlWidths(contentWidth, previewFraction = 0.40f)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(SettingsWideContentMaxWidth)
                        .padding(
                            horizontal = SettingsContentHorizontalPadding,
                            vertical = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTwoColumnGap),
                ) {
                    SubtitlePreviewCard(
                        playbackMode = playbackMode,
                        subtitleScale = subtitleScale,
                        lineSpacing = lineSpacing,
                        anchorRatio = anchorRatio,
                        radius = radius,
                        scaleMin = scaleMin,
                        scaleMax = scaleMax,
                        gradient = gradient,
                        edgeFade = edgeFade,
                        sweepStyle = sweepStyle,
                        sweepOffsetMs = sweepOffsetMs,
                        showAnchorLine = showAnchorLine,
                        modifier = Modifier
                            .width(widths.previewWidth)
                            .fillMaxHeight(),
                    )
                    Column(
                        modifier = Modifier
                            .width(widths.controlsWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        content = sections,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = sections,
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

/**
 * 播放模式横向三段：只放标题大字，说明由下面的 PlaybackModeDesc 整宽讲，选中谁讲谁。
 * 弹性滑动走全局 TingBiliSlidingSegmentedRow（主色款）；几何与原三段块一致
 * （16/12 内边距、8dp 间距、12dp 圆角、总高度不变）。
 */
@Composable
private fun PlaybackModeSegmented(
    mode: SubtitlePlaybackMode,
    onSelect: (SubtitlePlaybackMode) -> Unit,
) {
    TingBiliSlidingSegmentedRow(
        options = listOf(
            TingBiliSegmentOption(SubtitlePlaybackMode.FULL, "完整"),
            TingBiliSegmentOption(SubtitlePlaybackMode.BALANCED, "均衡"),
            TingBiliSegmentOption(SubtitlePlaybackMode.POWER_SAVER, "省电"),
        ),
        selected = mode,
        onSelect = onSelect,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        trackRadius = 12.dp,
        internalPadding = 0.dp,
        gap = 8.dp,
        segmentVerticalPadding = 14.dp,
    )
}

/** 选中模式的整宽说明：标题 + 一句话（效果/代价/适合什么时候），切模式即换文案。 */
@Composable
private fun PlaybackModeDesc(mode: SubtitlePlaybackMode) {
    val (title, body) = when (mode) {
        SubtitlePlaybackMode.FULL ->
            "完整 · 效果全开" to "字幕平滑滚动，正在唱的字逐个点亮。最费电，适合插着电或不在乎耗电的时候用。"
        SubtitlePlaybackMode.BALANCED ->
            "均衡 · 日常推荐" to "字幕照样平滑滚动，只是不逐字点亮。效果和省电折中，平时用这个就行。"
        SubtitlePlaybackMode.POWER_SAVER ->
            "省电 · 最省电" to "没有滚动动画，切行直接闪现，也不逐字点亮。适合长时间听、或电量吃紧的时候用。"
    }
    Column(
        // 三档文案行数不同，钉最小高度避免切模式时页面跳动。
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .padding(horizontal = 8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 扫光样式横向两段：弹性滑动走全局 TingBiliSlidingSegmentedRow；非完整模式整行置灰不可点。 */
@Composable
private fun SweepStyleSegmented(
    style: SweepStyle,
    enabled: Boolean,
    onSelect: (SweepStyle) -> Unit,
) {
    TingBiliSlidingSegmentedRow(
        options = listOf(
            TingBiliSegmentOption(SweepStyle.CLASSIC, "经典", "灰字一个一个变亮"),
            TingBiliSegmentOption(SweepStyle.BRIGHT, "明亮", "整行先亮起，再扫过加亮"),
        ),
        selected = style,
        onSelect = onSelect,
        enabled = enabled,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        trackRadius = 12.dp,
        internalPadding = 0.dp,
        gap = 8.dp,
        segmentVerticalPadding = 10.dp,
        titleTextStyle = MaterialTheme.typography.bodyMedium,
    )
}
