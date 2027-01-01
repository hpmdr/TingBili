package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.cache.CacheStats
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.SettingDivider
import cn.debubu.tingbili.core.ui.component.SettingRow
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliChoiceOption
import cn.debubu.tingbili.core.ui.component.TingBiliChoiceSheet
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.TingBiliType

/** 二级页：存储与缓存（用量总览 / 分别清理 / 音频上限 / 全部清空，单页）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageSettingsScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: StorageSettingsViewModel = hiltViewModel(),
) {
    val stats by vm.cacheStats.collectAsStateWithLifecycle()
    val cacheMaxMb by vm.cacheMaxMb.collectAsStateWithLifecycle()
    val notice by vm.notice.collectAsStateWithLifecycle()
    val showClearAll = vm.showClearAll
    val showLimitSheet = vm.showLimitSheet
    // 单项清理先记类型（保存枚举名，旋转/保存态恢复不丢），确认后才调对应 VM 清理
    var pendingClearName by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingClear = pendingClearName?.let { name ->
        CacheClearKind.entries.firstOrNull { it.name == name }
    }
    val onRequestClear: (CacheClearKind) -> Unit = { pendingClearName = it.name }

    LaunchedEffect(Unit) { vm.refreshCacheStats() }
    // 一次性提示走全局总线：发消息即可，显示位置/队列由壳层唯一宿主负责
    LaunchedEffect(notice) {
        notice?.let {
            vm.consumeNotice()
            TingBiliMessageBus.show(it)
        }
    }

    val pageScrollState = rememberScrollState()
    val previewScrollState = rememberScrollState()
    // 页内确认/选择浮层须与页面内容同根 Box（否则弹层被遮/不显示，与历史页同一约束）
    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubpageScaffold(
            currentSection = SettingsSection.STORAGE,
            onBack = onBack,
            onOpenSection = onOpenSection,
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                val wide = isWideSettingsContent(maxWidth, allowsSettingsTextSplit())
                val onRefresh: () -> Unit = { vm.refreshCacheStats() }
                if (wide) {
                    // 总览 + 操作（容器 ≥720dp）：左 38% 粘性用量总览卡，右 62% 清理/上限/危险区滚动。
                    val contentWidth = maxWidth.coerceAtMost(SettingsWideContentMaxWidth)
                    val widths = resolvePreviewControlWidths(contentWidth, previewFraction = 0.38f)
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
                                .width(widths.previewWidth)
                                .fillMaxHeight()
                                .verticalScroll(previewScrollState)
                                .padding(bottom = MiniPlayerClearance),
                        ) {
                            StorageUsageCard(
                                audioBytes = stats.audioBytes,
                                imageBytes = stats.imageBytes,
                                subtitleBytes = stats.subtitleBytes,
                                cacheMaxMb = cacheMaxMb,
                                onRefresh = onRefresh,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .width(widths.controlsWidth)
                                .fillMaxHeight()
                                .verticalScroll(pageScrollState)
                                .padding(bottom = MiniPlayerClearance),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            StorageClearSection(
                                stats = stats,
                                cacheMaxMb = cacheMaxMb,
                                onRequestClear = onRequestClear,
                            )
                            StorageLimitSection(
                                cacheMaxMb = cacheMaxMb,
                                onOpenLimit = { vm.showLimitSheet = true },
                            )
                            StorageDangerSection(
                                onRequestClearAll = { vm.showClearAll = true },
                                modifier = Modifier.padding(top = 8.dp),
                            )
                            Text(
                                text = "清理只删除本地缓存，不影响收藏、历史与账号；缓存上限在重启后生效。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp),
                            )
                        }
                    }
                } else {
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
                            SettingSectionLabel("用量")
                            StorageUsageCard(
                                audioBytes = stats.audioBytes,
                                imageBytes = stats.imageBytes,
                                subtitleBytes = stats.subtitleBytes,
                                cacheMaxMb = cacheMaxMb,
                                onRefresh = onRefresh,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        StorageClearSection(
                            stats = stats,
                            cacheMaxMb = cacheMaxMb,
                            onRequestClear = onRequestClear,
                        )

                        StorageLimitSection(
                            cacheMaxMb = cacheMaxMb,
                            onOpenLimit = { vm.showLimitSheet = true },
                        )

                        StorageDangerSection(
                            onRequestClearAll = { vm.showClearAll = true },
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        if (showLimitSheet) {
            CacheLimitSheet(
                currentMb = cacheMaxMb,
                onApply = {
                    vm.setCacheMaxMb(it)
                    vm.showLimitSheet = false
                },
                onDismiss = { vm.showLimitSheet = false },
            )
        }

        if (showClearAll) {
            TingBiliConfirmDialog(
                title = "全部清空？",
                text = "将清除音频 + 图片 + 字幕全部缓存，该操作不可撤销。",
                confirmLabel = "确认清空",
                destructive = true,
                onConfirm = {
                    vm.showClearAll = false
                    vm.clearAllCaches()
                },
                onDismiss = { vm.showClearAll = false },
            )
        }

        if (pendingClear != null) {
            val copy = cacheClearConfirmCopy(pendingClear, stats)
            TingBiliConfirmDialog(
                title = copy.title,
                text = copy.text,
                confirmLabel = copy.confirmLabel,
                destructive = true,
                onConfirm = {
                    pendingClearName = null
                    when (pendingClear) {
                        CacheClearKind.Audio -> vm.clearAudioCache()
                        CacheClearKind.Image -> vm.clearImageCache()
                        CacheClearKind.Subtitle -> vm.clearSubtitleCache()
                    }
                },
                onDismiss = { pendingClearName = null },
            )
        }
    }
}

/** 单项清理的缓存类型（待确认状态按枚举名经 rememberSaveable 保存，转屏/重建可恢复）。 */
internal enum class CacheClearKind { Audio, Image, Subtitle }

/** 单项清理确认框文案（纯函数，口径与页面现有大小格式一致；确认框统一复用 TingBiliConfirmDialog）。 */
internal data class CacheClearConfirmSpec(
    val title: String,
    val text: String,
    val confirmLabel: String = "确认清理",
)

internal fun cacheClearConfirmCopy(kind: CacheClearKind, stats: CacheStats): CacheClearConfirmSpec =
    when (kind) {
        CacheClearKind.Audio -> CacheClearConfirmSpec(
            title = "清理音频缓存？",
            text = "将删除约 ${formatCacheSize(stats.audioBytes)} 本地音频缓存，不影响账号与收藏；下次播放会重新缓存。",
        )
        CacheClearKind.Image -> CacheClearConfirmSpec(
            title = "清理图片缓存？",
            text = "将删除约 ${formatCacheSize(stats.imageBytes)} 本地图片缓存，不影响账号与收藏；下次查看会重新缓存。",
        )
        CacheClearKind.Subtitle -> CacheClearConfirmSpec(
            title = "清理字幕缓存？",
            text = "将删除约 ${formatCacheSize(stats.subtitleBytes)} 本地字幕缓存（约 ${stats.subtitleCount} 集），不影响账号与收藏；下次查看会重新缓存。",
        )
    }

@Composable
private fun StorageClearSection(
    stats: CacheStats,
    cacheMaxMb: Int,
    onRequestClear: (CacheClearKind) -> Unit,
) {
    Column {
        SettingSectionLabel("分别清理")
        SettingsGroup {
            CacheClearRow(
                title = "音频缓存",
                desc = "上次播放的音频本地缓存，二次播放秒开且省流量",
                value = "${formatCacheSize(stats.audioBytes)} / ${cacheMaxMb}MB",
                onRequestClear = { onRequestClear(CacheClearKind.Audio) },
            )
            SettingDivider()
            CacheClearRow(
                title = "图片缓存",
                desc = "看过的内容封面都在本地，离线秒显且省流量",
                value = formatCacheSize(stats.imageBytes),
                onRequestClear = { onRequestClear(CacheClearKind.Image) },
            )
            SettingDivider()
            CacheClearRow(
                title = "字幕缓存",
                desc = "只留最近 50 集，看过的字幕秒显",
                value = "${formatCacheSize(stats.subtitleBytes)}（约 ${stats.subtitleCount} 集）",
                onRequestClear = { onRequestClear(CacheClearKind.Subtitle) },
            )
        }
    }
}

@Composable
private fun StorageLimitSection(
    cacheMaxMb: Int,
    onOpenLimit: () -> Unit,
) {
    Column {
        SettingSectionLabel("缓存上限（调整后重启生效）")
        SettingsGroup {
            SettingRow(
                icon = Icons.Filled.Storage,
                accent = SettingAccent.BLUE,
                title = "共用上限",
                subtitle = "图片按上限四分之一自动配给",
                value = StorageSettingsViewModel.limitLabel(cacheMaxMb),
                onClick = onOpenLimit,
            )
        }
    }
}

@Composable
private fun StorageDangerSection(
    onRequestClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = TingBiliShapes.large
    Column(modifier = modifier) {
        SettingSectionLabel("危险区")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f), shape)
                .clickable(onClick = onRequestClearAll)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "全部清空",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    "清除音频 + 图片 + 字幕全部缓存，该操作不可撤销",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CacheLimitSheet(
    currentMb: Int,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = StorageSettingsViewModel.LIMIT_OPTIONS_MB.map { mb ->
        val imageMb = PreferencesRepository.imageCacheMaxMb(mb)
        TingBiliChoiceOption(
            value = mb,
            title = StorageSettingsViewModel.limitLabel(mb),
            supportingText = "音频 ${StorageSettingsViewModel.limitLabel(mb)} · 图片 ${StorageSettingsViewModel.limitLabel(imageMb)}",
        )
    }
    TingBiliChoiceSheet(
        title = "缓存上限",
        subtitle = "音频缓存上限；图片按上限四分之一自动配给，上限在启动时读取。",
        options = options,
        selected = currentMb,
        onApply = onApply,
        onDismiss = onDismiss,
    )
}

/**
 * 用量条填充比例：分母 = 音频上限 + 图片上限（图片按音频 1/4 派生），字幕不参与配额。
 * 超限（evictor 回收有滞后）时夹到 1，避免颜色溢出条宽。
 */
internal fun cacheUsageRatio(
    audioBytes: Long,
    imageBytes: Long,
    subtitleBytes: Long,
    cacheMaxMb: Int,
): Float {
    val capBytes =
        (cacheMaxMb.toLong() + PreferencesRepository.imageCacheMaxMb(cacheMaxMb).toLong()) * 1024L * 1024L
    if (capBytes <= 0L) return 0f
    val used = audioBytes + imageBytes + subtitleBytes
    return (used.toFloat() / capBytes.toFloat()).coerceIn(0f, 1f)
}

/**
 * 用量总览卡（窄内容置顶 / 宽内容左侧粘性）：总占用大数字（tabular）、三段用量条、
 * 图例（primary/secondary/tertiary 及 *Container 角色）、上限与刷新统计按钮（48dp）。
 */
@Composable
private fun StorageUsageCard(
    audioBytes: Long,
    imageBytes: Long,
    subtitleBytes: Long,
    cacheMaxMb: Int,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = audioBytes + imageBytes + subtitleBytes
    val scheme = MaterialTheme.colorScheme
    val ratio = cacheUsageRatio(audioBytes, imageBytes, subtitleBytes, cacheMaxMb)
    val imageMaxMb = PreferencesRepository.imageCacheMaxMb(cacheMaxMb)
    Card(
        modifier = modifier,
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "共占用",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                    )
                    Text(
                        formatCacheSize(total),
                        style = TingBiliType.numericOf(MaterialTheme.typography.headlineSmall),
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "刷新统计",
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(TingBiliShapes.full)
                    .background(scheme.surfaceContainerHighest),
            ) {
                // 外层只占「用量 / 上限」这一段；内层再按三类字节数分色，不能用 weight 直接铺满整条。
                if (ratio > 0f) {
                    Row(modifier = Modifier.fillMaxWidth(ratio).fillMaxHeight()) {
                        if (audioBytes > 0L) {
                            Box(Modifier.weight(audioBytes.toFloat()).fillMaxHeight().background(scheme.primary))
                        }
                        if (imageBytes > 0L) {
                            Box(Modifier.weight(imageBytes.toFloat()).fillMaxHeight().background(scheme.secondary))
                        }
                        if (subtitleBytes > 0L) {
                            Box(Modifier.weight(subtitleBytes.toFloat()).fillMaxHeight().background(scheme.tertiary))
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UsageLegendRow(
                    label = "音频",
                    value = formatCacheSize(audioBytes),
                    dotColor = scheme.primary,
                    containerColor = scheme.primaryContainer,
                    contentColor = scheme.onPrimaryContainer,
                )
                UsageLegendRow(
                    label = "图片",
                    value = formatCacheSize(imageBytes),
                    dotColor = scheme.secondary,
                    containerColor = scheme.secondaryContainer,
                    contentColor = scheme.onSecondaryContainer,
                )
                UsageLegendRow(
                    label = "字幕",
                    value = formatCacheSize(subtitleBytes),
                    dotColor = scheme.tertiary,
                    containerColor = scheme.tertiaryContainer,
                    contentColor = scheme.onTertiaryContainer,
                )
            }
            Text(
                "上限 音频 ${StorageSettingsViewModel.limitLabel(cacheMaxMb)} / 图片 ${StorageSettingsViewModel.limitLabel(imageMaxMb)}",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UsageLegendRow(
    label: String,
    value: String,
    dotColor: Color,
    containerColor: Color,
    contentColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.medium)
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(TingBiliShapes.full)
                .background(dotColor),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = TingBiliType.numericOf(MaterialTheme.typography.bodySmall),
            color = contentColor,
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CacheClearRow(
    title: String,
    desc: String,
    value: String,
    /** 点击「清理」只请求确认（不直接清），由页面根部确认弹层落 VM。 */
    onRequestClear: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 120.dp),
        )
        Spacer(Modifier.width(8.dp))
        TextButton(onClick = onRequestClear) { Text("清理") }
    }
}

internal fun formatCacheSize(bytes: Long): String = when {
    bytes <= 0L -> "0MB"
    bytes < 1024L * 1024L -> "${bytes / 1024L}KB"
    else -> String.format(java.util.Locale.ROOT, "%.1fMB", bytes / (1024.0 * 1024.0))
}
