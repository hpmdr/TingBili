package cn.debubu.tingbili.feature.mine

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingSwitchRow
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliMotion
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/**
 * 二级页：播放封面（播放设置 → 播放封面进入，唯一入口）。
 *
 * 来源模式用单选而非选择弹层：依赖型子项「单 P 仍用 BV 封面」要与父项同屏、
 * 随选随变（Android/Microsoft 设置指南的渐进披露），弹层选完再回外层会把操作链拆断。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoverSettingsScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: SettingsViewModel = hiltViewModel(),
) {
    val mode by vm.coverDisplayMode.collectAsStateWithLifecycle()
    val singlePartUsesBvCover by vm.singlePartUsesBvCover.collectAsStateWithLifecycle()

    val pageScrollState = rememberScrollState()
    val previewScrollState = rememberScrollState()
    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        pageTitle = "播放封面",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val heightCompact = LocalWindowLayout.current.heightCompact
            if (isWideSettingsContent(maxWidth, allowsSettingsTextSplit())) {
                // 宽内容（≥720dp）：左 44% 粘性示意卡，右 56% 来源单选 + 条件开关 + 说明。
                val widths = resolveProportionalSplitWidths(maxWidth, COVER_PREVIEW_FRACTION)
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
                            .verticalScroll(previewScrollState)
                            .padding(bottom = MiniPlayerClearance),
                    ) {
                        CoverIllustrationCard(
                            mode = mode,
                            singlePartUsesBvCover = singlePartUsesBvCover,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .width(widths.endWidth)
                            .fillMaxHeight()
                            .verticalScroll(pageScrollState)
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        CoverSourceSection(
                            mode = mode,
                            singlePartUsesBvCover = singlePartUsesBvCover,
                            onModeChange = { vm.setCoverDisplayMode(it) },
                            onSinglePartChange = vm::setSinglePartUsesBvCover,
                        )
                        CoverFootnote()
                    }
                }
            } else {
                // 窄内容：顶部轻量示意卡（S/M）+ 单选 + 条件开关 + 说明；H 紧凑高度省略示意卡，保证首屏控件可达。
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(pageScrollState)
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (!heightCompact) {
                        CoverIllustrationCard(
                            mode = mode,
                            singlePartUsesBvCover = singlePartUsesBvCover,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    CoverSourceSection(
                        mode = mode,
                        singlePartUsesBvCover = singlePartUsesBvCover,
                        onModeChange = { vm.setCoverDisplayMode(it) },
                        onSinglePartChange = vm::setSinglePartUsesBvCover,
                    )
                    CoverFootnote()
                }
            }
        }
    }
}

@Composable
private fun CoverSourceSection(
    mode: CoverDisplayMode,
    singlePartUsesBvCover: Boolean,
    onModeChange: (CoverDisplayMode) -> Unit,
    onSinglePartChange: (Boolean) -> Unit,
) {
    val transitionMs = TingBiliMotion.STATE_CHANGE_MS
    Column {
        SettingSectionLabel("封面来源")
        SettingsGroup(modifier = Modifier.selectableGroup()) {
            SettingRadioRow(
                title = "BV 封面",
                subtitle = "所有分 P 使用稿件封面",
                selected = mode == CoverDisplayMode.BV_COVER,
                onClick = { onModeChange(CoverDisplayMode.BV_COVER) },
            )
            SettingDivider()
            SettingRadioRow(
                title = "BV 首帧",
                subtitle = "多 P 视频随分 P 展示不同首帧；缺失时自动回退 BV 封面",
                selected = mode == CoverDisplayMode.FIRST_FRAME,
                onClick = { onModeChange(CoverDisplayMode.FIRST_FRAME) },
            )
            // 依赖型子项：紧贴父项、仅首帧模式下展示，选完即生效；AnimatedVisibility 轻过渡不改语义
            AnimatedVisibility(
                visible = mode == CoverDisplayMode.FIRST_FRAME,
                enter = fadeIn(tween(transitionMs, easing = TingBiliMotion.Easing)) +
                    expandVertically(tween(transitionMs, easing = TingBiliMotion.Easing)),
                exit = fadeOut(tween(transitionMs, easing = TingBiliMotion.Easing)) +
                    shrinkVertically(tween(transitionMs, easing = TingBiliMotion.Easing)),
            ) {
                Column {
                    SettingDivider()
                    SettingSwitchRow(
                        icon = Icons.Filled.Image,
                        accent = SettingAccent.CYAN,
                        title = "单 P 仍用 BV 封面",
                        subtitle = "开启时单 P 视频继续用稿件封面，仅多 P 用首帧",
                        checked = singlePartUsesBvCover,
                        onCheckedChange = onSinglePartChange,
                    )
                }
            }
        }
    }
}

@Composable
private fun CoverFootnote() {
    Text(
        text = "只影响播放页、迷你播放器与系统媒体封面；详情、收藏、历史等列表仍用 BV 封面。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

/**
 * 封面效果示意卡（纯主题角色占位，不加载网络图）：
 * - 两张 16:9 占位缩略图，选中模式对应描边 primary 高亮；
 * - 底部说明随「首帧 + 单 P 仍用 BV 封面」开关联动；
 * - [compact] 为窄内容顶部小示意，非 compact 为宽内容左 44% 粘性卡。
 */
@Composable
private fun CoverIllustrationCard(
    mode: CoverDisplayMode,
    singlePartUsesBvCover: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val outerShape = TingBiliShapes.large
    val bvSelected = mode == CoverDisplayMode.BV_COVER
    val firstFrameSelected = mode == CoverDisplayMode.FIRST_FRAME
    Column(
        modifier = modifier
            .clip(outerShape)
            .background(scheme.surfaceContainerLow)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.55f), outerShape)
            .padding(if (compact) 12.dp else TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else TingBiliDimens.space3),
    ) {
        if (!compact) {
            Text(
                text = "封面效果示意",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
            verticalAlignment = Alignment.Top,
        ) {
            CoverModePreview(
                selected = bvSelected,
                label = "BV 封面：所有分 P 同一张",
                compact = compact,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(if (compact) 24.dp else 32.dp),
                    )
                }
            }
            CoverModePreview(
                selected = firstFrameSelected,
                label = "首帧：多 P 各不相同",
                compact = compact,
                modifier = Modifier.weight(1f),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(scheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = scheme.onSecondaryContainer,
                            modifier = Modifier.size(if (compact) 18.dp else 24.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(scheme.tertiaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = scheme.onTertiaryContainer,
                            modifier = Modifier.size(if (compact) 18.dp else 24.dp),
                        )
                    }
                }
            }
        }
        Text(
            text = coverModeSummary(mode, singlePartUsesBvCover),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CoverModePreview(
    selected: Boolean,
    label: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.medium
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
                shape = shape,
            )
            .padding(if (compact) 6.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(TingBiliShapes.small),
        ) {
            content()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
        )
    }
}

/** 示意卡底部说明：随来源模式与「单 P 仍用 BV 封面」开关联动，不改播放语义。 */
private fun coverModeSummary(mode: CoverDisplayMode, singlePartUsesBvCover: Boolean): String = when (mode) {
    CoverDisplayMode.BV_COVER -> "当前：所有分 P 共用同一张稿件封面"
    CoverDisplayMode.FIRST_FRAME -> if (singlePartUsesBvCover) {
        "当前：多 P 按分 P 展示首帧，单 P 仍用 BV 封面"
    } else {
        "当前：多 P 按分 P 展示首帧，单 P 也优先用首帧"
    }
}
