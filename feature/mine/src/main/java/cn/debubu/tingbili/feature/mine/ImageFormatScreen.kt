package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens

/** 三级页：B 站图片格式（其他设置 → 图片格式进入，唯一入口）。点选即生效。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageFormatScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val current by vm.imageFormat.collectAsStateWithLifecycle()
    val specs = remember { imageFormatSpecs() }
    val currentSpec = specs.firstOrNull { it.format == current } ?: specs.first()

    SettingsSubpageScaffold(
        currentSection = SettingsSection.GENERAL,
        title = "B 站图片格式",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val fontScale = LocalWindowLayout.current.fontScale
            if (isWideSettingsContent(maxWidth, fontScale)) {
                // 宽内容（≥720dp）：左 52% 大预览 + 详情，右 48% 纵向单选卡 + 提示。
                val widths = resolveProportionalSplitWidths(maxWidth, IMAGE_FORMAT_PREVIEW_FRACTION)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(SettingsWideContentMaxWidth)
                        .padding(
                            horizontal = SettingsContentHorizontalPadding,
                            vertical = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTwoColumnGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .width(widths.startWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ImageFormatPreviewCard(
                            spec = currentSpec,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        ImageFormatDetail(
                            format = current,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(widths.endWidth)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            specs.forEach { spec ->
                                ImageFormatOptionCard(
                                    spec = spec,
                                    selected = spec.format == current,
                                    onClick = { vm.setImageFormat(spec.format) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        ImageFormatHint(modifier = Modifier.padding(top = 4.dp))
                    }
                }
            } else {
                // 窄内容：保持 1x 三卡横排 / 2x 2+1 + 下方详情 + 提示。
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ImageFormatChooser(
                        specs = specs,
                        current = current,
                        onSelect = { vm.setImageFormat(it) },
                    )
                    ImageFormatDetail(format = current)
                    ImageFormatHint()
                }
            }
        }
    }
}

@Composable
private fun ImageFormatChooser(
    specs: List<ImageFormatSpec>,
    current: ImageFormat,
    onSelect: (ImageFormat) -> Unit,
) {
    // 大字体（≥1.5x）三列会把标题/后缀/标签挤爆：自适应改两列换行，高度随内容自然撑开
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    if (largeFont) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageFormatCardFor(specs[0], current, onSelect, Modifier.weight(1f))
                ImageFormatCardFor(specs[1], current, onSelect, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ImageFormatCardFor(specs[2], current, onSelect, Modifier.weight(1f))
                Spacer(Modifier.weight(1f))
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            specs.forEach { spec ->
                ImageFormatCardFor(spec, current, onSelect, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ImageFormatCardFor(
    spec: ImageFormatSpec,
    current: ImageFormat,
    onSelect: (ImageFormat) -> Unit,
    modifier: Modifier,
) {
    ImageFormatCard(
        spec = spec,
        selected = current == spec.format,
        onClick = { onSelect(spec.format) },
        modifier = modifier,
    )
}
