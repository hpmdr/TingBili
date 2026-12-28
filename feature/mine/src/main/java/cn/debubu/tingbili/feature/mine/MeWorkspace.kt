package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import java.util.Locale

/** 概览仪表盘 XL 居中最大宽（ADAPTIVE_REFLOW_PLAN §3 页 5 / §10.5）。 */
private val OVERVIEW_MAX_WIDTH = 960.dp

/**
 * 常驻壳左栏粘性紧凑资料行（与目的地无关，恒定组合）：头像 + 名称/UID 一行两段 + 明暗钮右置。
 * H 紧凑头像 32dp、行高约 52dp；未登录点资料行进登录（沿用旧资料卡语义）。
 * 四宫格已迁右 pane 概览顶部快捷区（见 [MeOverviewDashboard]），收听时长仍在单列头部展示。
 */
@Composable
internal fun MeCompactProfileRow(
    session: BiliSession?,
    darkTheme: Boolean,
    compact: Boolean,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(
                horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                vertical = TingBiliDimens.space1,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(TingBiliShapes.medium)
                .clickable(enabled = session == null, onClick = onUserClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MeAvatar(session = session, size = if (compact) 32.dp else 40.dp)
            Spacer(Modifier.width(TingBiliDimens.space2))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session?.userName?.ifBlank { null } ?: "未登录",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (session != null) "UID ${session.uid}" else "登录后同步收藏与历史",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        MeDarkToggle(darkTheme = darkTheme, onClick = onToggleDark)
    }
}

// 四宫格与明暗钮已收敛至 MeScreen 单点（MeQuickGrid / MeDarkToggle），常驻壳左栏与概览顶部直接复用。

private data class OverviewEntry(
    val icon: ImageVector,
    val accent: SettingAccent,
    val title: String,
    val summary: String,
    val progress: Float? = null,
    val onClick: () -> Unit,
)

/**
 * 概览占位详情（常驻壳右 pane，detailPlaceholder 语义）：顶部快捷区 = 四宫格，下面为分类摘要卡。
 * 安全区/cutout 与底部 MiniPlayer 避让由壳右 pane 容器统一承接，本组件不再自理 insets；
 * 页面自身 saveable 滚动（rememberScrollState 工厂）保留，与各设置页「各自滚动」口径一致。
 */
@Composable
internal fun MeOverviewDashboard(
    overview: MeOverviewState,
    compact: Boolean,
    isLogin: Boolean,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    // 概览卡由 SettingsSection 枚举单循环生成（标题/图标/分类色单点，§4.2/§5）
    val entries = SettingsSection.values().map { section ->
        OverviewEntry(
            icon = section.icon,
            accent = section.accent,
            title = section.title,
            summary = when (section) {
                SettingsSection.APPEARANCE ->
                    "当前${darkModeLabel(overview.darkMode)} · 主题色${themeModeLabel(overview.themeMode)}"
                SettingsSection.SETTINGS -> buildPlaybackSummary(overview)
                SettingsSection.STORAGE ->
                    "已用 ${formatCacheGb(overview.cacheBytes)} · 上限 ${formatCacheLimit(overview.cacheMaxMb)}"
                SettingsSection.GENERAL ->
                    "${overview.imageFormat.name} · ${overview.homeKeywords.size} 个推荐词"
                SettingsSection.ABOUT -> "版本信息 · 更新与声明"
            },
            progress = if (section == SettingsSection.STORAGE) {
                cacheUsageFraction(overview.cacheBytes, overview.cacheMaxMb)
            } else {
                null
            },
            onClick = {
                when (section) {
                    SettingsSection.APPEARANCE -> onOpenAppearance()
                    SettingsSection.SETTINGS -> onOpenSettings()
                    SettingsSection.STORAGE -> onOpenStorage()
                    SettingsSection.GENERAL -> onOpenGeneral()
                    SettingsSection.ABOUT -> onOpenAbout()
                }
            },
        )
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val twoColumns = maxWidth >= TingBiliDimens.readingMaxWidth
        val listModifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(OVERVIEW_MAX_WIDTH)
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = if (compact) TingBiliDimens.space3 else TingBiliDimens.space4,
                vertical = if (compact) TingBiliDimens.space3 else TingBiliDimens.space4,
            )
        // 顶部快捷区：四宫格（非紧凑 4 项一行；其 -16dp 悬浮位移由顶部 padding 抵消）
        val quickGrid: @Composable () -> Unit = {
            MeQuickGrid(
                isLogin = isLogin,
                cacheBytes = overview.cacheBytes,
                onBiliFav = onOpenBiliFav,
                onBiliHistory = onOpenBiliHistory,
                onBiliToview = onOpenBiliToview,
                onCache = onOpenStorage,
            )
            Spacer(Modifier.height(TingBiliDimens.space4))
        }
        if (twoColumns) {
            Column(
                modifier = listModifier,
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
            ) {
                quickGrid()
                Row(horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space4)) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
                    ) {
                        OverviewCard(entries[0])
                        OverviewCard(entries[2])
                        OverviewCard(entries[4])
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
                    ) {
                        OverviewCard(entries[1])
                        OverviewCard(entries[3])
                    }
                }
            }
        } else {
            Column(
                modifier = listModifier,
                verticalArrangement = Arrangement.spacedBy(
                    if (compact) TingBiliDimens.space3 else TingBiliDimens.space4
                ),
            ) {
                quickGrid()
                entries.forEach { entry -> OverviewCard(entry) }
            }
        }
    }
}

@Composable
private fun OverviewCard(entry: OverviewEntry, modifier: Modifier = Modifier) {
    val accent = entry.accent.colors()
    val shape = TingBiliShapes.xLarge
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = entry.onClick),
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = TingBiliDimens.space4, vertical = TingBiliDimens.space3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            Spacer(Modifier.width(TingBiliDimens.space3))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = entry.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val progress = entry.progress
                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = TingBiliDimens.space1)
                            .height(4.dp)
                            .clip(TingBiliShapes.full)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(4.dp)
                                .clip(TingBiliShapes.full)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
            Spacer(Modifier.width(TingBiliDimens.space2))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** 宽窗左栏紧凑资料卡收听时长展示：标签与数值分开，避免窄左栏单行省略把数值截掉。 */
internal data class CompactListenDisplay(
    val label: String,
    val value: String?,
)

internal fun compactListenDisplay(totalListenMs: Long): CompactListenDisplay {
    if (totalListenMs <= 0L) {
        return CompactListenDisplay(label = "开始收听，积累你的收听时长", value = null)
    }
    val hours = totalListenMs / 3600000.0
    val number = if (hours >= 1.0) "%.1f".format(Locale.ROOT, hours) else (totalListenMs / 60000).toString()
    val unit = if (hours >= 1.0) "小时" else "分钟"
    return CompactListenDisplay(label = "已累计听视频", value = "$number $unit")
}

private fun buildPlaybackSummary(overview: MeOverviewState): String {
    val behavior = "步长 ${overview.stepSec}s · 字幕${subtitleModeLabel(overview.subtitlePlaybackMode)} · " +
        AudioQuality.fromCode(overview.audioQuality).shortDesc
    val shuffle = if (overview.randomPlayMode == RandomPlayMode.PURE_RANDOM) {
        "纯随机 · 无限续播"
    } else {
        "${randomModeShort(overview.randomPlayMode)} · ${if (overview.loopAfterListEnd) "播完循环" else "播完停止"}"
    }
    return "$behavior\n封面${coverDisplayModeLabel(overview.coverDisplayMode)} · $shuffle"
}

/** 音频/图片/字幕缓存总占用对上限的比例（0..1），上限非法/空缓存回 0，不产生 NaN。 */
internal fun cacheUsageFraction(cacheBytes: Long, cacheMaxMb: Int): Float {
    if (cacheBytes <= 0L || cacheMaxMb <= 0) return 0f
    val capBytes = cacheMaxMb.toLong() * 1024L * 1024L
    return (cacheBytes.toDouble() / capBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}
