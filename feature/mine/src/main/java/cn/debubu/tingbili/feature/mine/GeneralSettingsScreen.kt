package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/** 二级页：其他设置（B 站图片格式 / 首页推荐词 / 备份恢复）。子项均为三级页入口，不再用弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(
    onBack: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenImageFormat: () -> Unit = {},
    onOpenHomeKeywords: () -> Unit = {},
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val imageFormat by vm.imageFormat.collectAsStateWithLifecycle()
    val homeKeywords by vm.homeKeywords.collectAsStateWithLifecycle()

    val pageScrollState = rememberScrollState()
    SettingsSubpageScaffold(
        currentSection = SettingsSection.GENERAL,
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (isWideGeneralSettingsContent(maxWidth, allowsSettingsTextSplit())) {
                GeneralSettingsCards(
                    imageFormat = imageFormat,
                    keywordCount = homeKeywords.size,
                    onOpenImageFormat = onOpenImageFormat,
                    onOpenHomeKeywords = onOpenHomeKeywords,
                    onOpenBackup = onOpenBackup,
                    pageScrollState = pageScrollState,
                )
            } else {
                GeneralSettingsList(
                    imageFormat = imageFormat,
                    keywordCount = homeKeywords.size,
                    onOpenImageFormat = onOpenImageFormat,
                    onOpenHomeKeywords = onOpenHomeKeywords,
                    onOpenBackup = onOpenBackup,
                    pageScrollState = pageScrollState,
                )
            }
        }
    }
}

/**
 * 宽内容（容器 ≥560dp，§3 页 9 / §10.9）：三入口卡片自适应网格（minCell 220dp、最多 3 列）。
 * H 672dp 右栏内宽 640dp → 2+1 换行；L 960dp → 3 卡一行；2x 字体靠 FlowRow 换行 + 整页滚动不裁切。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GeneralSettingsCards(
    imageFormat: ImageFormat,
    keywordCount: Int,
    onOpenImageFormat: () -> Unit,
    onOpenHomeKeywords: () -> Unit,
    onOpenBackup: () -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    val entries = generalEntries(imageFormat, keywordCount, onOpenImageFormat, onOpenHomeKeywords, onOpenBackup)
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
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SettingsCardGridGap),
                verticalArrangement = Arrangement.spacedBy(SettingsCardGridGap),
            ) {
                entries.forEach { entry ->
                    GeneralEntryCard(
                        entry = entry,
                        modifier = Modifier.width(cellWidth),
                    )
                }
            }
        }
    }
}

/** 窄内容（S/M、H 672 / 2x 等容器 <560dp）：保持原 3 组列表行，只收敛中央行宽。 */
@Composable
private fun GeneralSettingsList(
    imageFormat: ImageFormat,
    keywordCount: Int,
    onOpenImageFormat: () -> Unit,
    onOpenHomeKeywords: () -> Unit,
    onOpenBackup: () -> Unit,
    pageScrollState: androidx.compose.foundation.ScrollState,
) {
    val entries = generalEntries(imageFormat, keywordCount, onOpenImageFormat, onOpenHomeKeywords, onOpenBackup)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(TingBiliDimens.readingMaxWidth)
            .verticalScroll(pageScrollState)
            .padding(bottom = MiniPlayerClearance)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        entries.forEach { entry ->
            Column {
                SettingSectionLabel(entry.sectionLabel)
                SettingsGroup {
                    SettingRow(
                        icon = entry.icon,
                        accent = entry.accent,
                        title = entry.title,
                        subtitle = entry.subtitle,
                        value = entry.value,
                        onClick = entry.onClick,
                    )
                }
            }
        }
    }
}

private data class GeneralEntry(
    val key: String,
    val sectionLabel: String,
    val icon: ImageVector,
    val accent: SettingAccent,
    val title: String,
    val subtitle: String,
    val value: String?,
    val onClick: () -> Unit,
)

private fun generalEntries(
    imageFormat: ImageFormat,
    keywordCount: Int,
    onOpenImageFormat: () -> Unit,
    onOpenHomeKeywords: () -> Unit,
    onOpenBackup: () -> Unit,
): List<GeneralEntry> = listOf(
    GeneralEntry(
        key = "image",
        sectionLabel = "图片",
        icon = Icons.Filled.Image,
        accent = SettingAccent.CYAN,
        title = "B 站图片格式",
        subtitle = "遇到图片无法显示时可切换",
        value = imageFormatLabel(imageFormat),
        onClick = onOpenImageFormat,
    ),
    GeneralEntry(
        key = "keywords",
        sectionLabel = "发现",
        icon = Icons.Filled.Tag,
        accent = SettingAccent.PURPLE,
        title = "首页推荐词",
        subtitle = "首页发现流按这些词轮换搜索",
        value = "${keywordCount}个",
        onClick = onOpenHomeKeywords,
    ),
    GeneralEntry(
        key = "backup",
        sectionLabel = "数据",
        icon = Icons.Filled.Backup,
        accent = SettingAccent.AMBER,
        title = "备份与恢复",
        subtitle = "导出/导入收藏、历史与设置",
        value = null,
        onClick = onOpenBackup,
    ),
)

/** 入口卡：surfaceContainerLow / xLarge(20dp) / 整卡可点（≥48dp），图标底走 SettingAccent 分类色。 */
@Composable
private fun GeneralEntryCard(
    entry: GeneralEntry,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val accent = entry.accent.colors()
    Card(
        onClick = entry.onClick,
        modifier = modifier.heightIn(min = 148.dp),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TingBiliDimens.space4),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(TingBiliShapes.medium)
                        .background(accent.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = entry.icon,
                        contentDescription = null,
                        tint = accent.tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                if (!entry.value.isNullOrEmpty()) {
                    Text(
                        text = entry.value,
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                }
            }
        }
    }
}

private fun imageFormatLabel(format: ImageFormat): String = when (format) {
    ImageFormat.AVIF -> "AVIF"
    ImageFormat.WEBP -> "WebP"
    ImageFormat.JPEG -> "JPEG"
}
