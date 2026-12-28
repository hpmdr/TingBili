package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRadioRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality

/** 二级页：默认音质（播放设置 → 默认音质进入，唯一入口）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: SettingsViewModel = hiltViewModel()
) {
    val audioQuality by vm.audioQuality.collectAsStateWithLifecycle()
    val pageScrollState = rememberScrollState()

    SettingsSubpageScaffold(
        currentSection = SettingsSection.SETTINGS,
        pageTitle = "默认音质",
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isWideQualityContent(maxWidth, allowsSettingsTextSplit())) {
                // 宽内容（≥720dp）：等宽可选卡（minCell 220dp、最多 3 列）；保留全部音质档位不删语义。
                QualityCards(
                    currentCode = audioQuality,
                    onSelect = { vm.setAudioQuality(it) },
                    pageScrollState = pageScrollState,
                )
            } else {
                // 窄内容（S/M、H 672）：保持 radio 行列表，仅收敛徽章字阶与行宽。
                QualityRadioList(
                    currentCode = audioQuality,
                    onSelect = { vm.setAudioQuality(it) },
                    pageScrollState = pageScrollState,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QualityCards(
    currentCode: Int,
    onSelect: (Int) -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(SettingsWideContentMaxWidth),
    ) {
        val innerWidth = (maxWidth - SettingsContentHorizontalPadding * 2f).coerceAtLeast(0.dp)
        val columns = resolveSettingsCardColumns(
            innerWidth = innerWidth,
            minCellWidth = SettingsCardMinCellWidth,
            maxColumns = SETTINGS_CARD_MAX_COLUMNS,
        )
        val cellWidth = resolveSettingsCardWidth(innerWidth, columns, SettingsCardGridGap)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(pageScrollState)
                .padding(bottom = MiniPlayerClearance)
                .padding(
                    horizontal = SettingsContentHorizontalPadding,
                    vertical = 16.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(SettingsCardGridGap),
                verticalArrangement = Arrangement.spacedBy(SettingsCardGridGap),
            ) {
                AudioQuality.values.forEach { quality ->
                    QualityOptionCard(
                        quality = quality,
                        selected = quality.code == currentCode,
                        onClick = { onSelect(quality.code) },
                        modifier = Modifier.width(cellWidth),
                    )
                }
            }
            QualityFootnote()
        }
    }
}

@Composable
private fun QualityRadioList(
    currentCode: Int,
    onSelect: (Int) -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(TingBiliDimens.readingMaxWidth)
            .verticalScroll(pageScrollState)
            .padding(bottom = MiniPlayerClearance)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            SettingSectionLabel("新播放默认使用这档")
            SettingsGroup(modifier = Modifier.selectableGroup()) {
                AudioQuality.values.forEachIndexed { index, q ->
                    if (index > 0) SettingDivider()
                    val selected = q.code == currentCode
                    SettingRadioRow(
                        title = q.desc,
                        subtitle = qualityRequirement(q),
                        selected = selected,
                        onClick = { onSelect(q.code) },
                        trailing = {
                            QualityBadge(
                                text = qualityBadgeText(q),
                                vip = q.vipOnly,
                                login = q.requiresLogin && !q.vipOnly,
                            )
                        },
                    )
                }
            }
        }
        QualityFootnote()
    }
}

/** 宽内容可选卡：surfaceContainerLow / xLarge(20dp)，选中 2dp primary 边 + radio 点。 */
@Composable
private fun QualityOptionCard(
    quality: AudioQuality,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.xLarge
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.35f)
                else scheme.surfaceContainerLow,
            )
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) scheme.primary else scheme.outlineVariant.copy(alpha = 0.55f),
                shape = shape,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 112.dp)
            .padding(TingBiliDimens.space4),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = quality.desc,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(TingBiliDimens.space1))
            RadioButton(selected = selected, onClick = null)
        }
        QualityBadge(
            text = qualityBadgeText(quality),
            vip = quality.vipOnly,
            login = quality.requiresLogin && !quality.vipOnly,
        )
        Text(
            text = qualityHint(quality),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QualityFootnote() {
    Text(
        text = "实际能拿到哪档由登录和会员状态决定，拿不到自动用可用最高档，不断播。切换后下一首生效。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

private fun qualityBadgeText(q: AudioQuality): String = when {
    q.vipOnly -> "大会员"
    q.requiresLogin -> "需登录"
    else -> "免登录"
}

/** 窄内容行副标题保持既有口径（需登录/大会员 / 需登录 / 免登录）。 */
private fun qualityRequirement(q: AudioQuality): String = when {
    q.vipOnly -> "需登录/大会员"
    q.requiresLogin -> "需登录"
    else -> "免登录"
}

/** 宽内容卡片一句话说明：仅复述同一登录/会员门槛，不改音质语义。 */
private fun qualityHint(q: AudioQuality): String = when {
    q.vipOnly -> "需登录并开通大会员"
    q.requiresLogin -> "登录后可用"
    else -> "免登录即可使用"
}

/**
 * 徽章：labelSmall(11sp) 故事 Token，胶囊 padding 6×2、1x 约 20dp 高；
 * heightIn(min=20dp) 不锁死高度，2x 字体自动撑高换行不挤压。
 */
@Composable
private fun QualityBadge(text: String, vip: Boolean, login: Boolean, modifier: Modifier = Modifier) {
    val accent = when {
        vip -> SettingAccent.AMBER
        login -> SettingAccent.CYAN
        else -> SettingAccent.GREEN
    }.colors()
    Box(
        modifier = modifier
            .heightIn(min = 20.dp)
            .clip(TingBiliShapes.full)
            .background(accent.background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent.tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
