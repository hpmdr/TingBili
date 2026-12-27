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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.ui.LocalImageFormat
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.rememberCoverPlaceholderPainter
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import cn.debubu.tingbili.data.bilibili.dto.BiliImageVariant
import cn.debubu.tingbili.data.bilibili.dto.biliImage
import java.util.Locale

/** 概览仪表盘 XL 居中最大宽（ADAPTIVE_REFLOW_PLAN §3 页 5 / §10.5）。 */
private val OVERVIEW_MAX_WIDTH = 960.dp

/**
 * 「我的」宽窗（L/H）工作区：左栏 SettingsNavPane（紧凑资料 + 四宫格 2×2 + 5 类导航 + 登录/退出卡），
 * 右栏概览仪表盘（各设置摘要卡，可点进对应页）。
 */
@Composable
internal fun MeWorkspace(
    profile: MeProfileState,
    overview: MeOverviewState,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenLogout: () -> Unit,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val window = LocalWindowLayout.current
    val compact = window.heightCompact
    val leftWidth = resolveSettingsLeftWidth(window)
    val onOpenSection: (SettingsSection) -> Unit = { section ->
        when (section) {
            SettingsSection.APPEARANCE -> onOpenAppearance()
            SettingsSection.SETTINGS -> onOpenSettings()
            SettingsSection.STORAGE -> onOpenStorage()
            SettingsSection.GENERAL -> onOpenGeneral()
            SettingsSection.ABOUT -> onOpenAbout()
        }
    }
    AdaptiveSplitLayout(
        split = true,
        leftPaneWidth = leftWidth,
        singlePane = {},
        leftPane = {
            SettingsNavPane(
                current = null,
                onOpenSection = onOpenSection,
                header = {
                    MeWorkspaceHeader(
                        profile = profile,
                        overview = overview,
                        compact = compact,
                        onToggleDark = onToggleDark,
                        onUserClick = onUserClick,
                        onOpenBiliFav = onOpenBiliFav,
                        onOpenBiliHistory = onOpenBiliHistory,
                        onOpenBiliToview = onOpenBiliToview,
                        onOpenStorage = onOpenStorage,
                    )
                },
                footer = {
                    MeAccountCard(
                        session = profile.session,
                        onOpenLogin = onOpenLogin,
                        onOpenLogout = onOpenLogout,
                        compact = compact,
                        modifier = Modifier.padding(
                            horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                            vertical = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                        ),
                    )
                },
            )
        },
        rightPane = {
            MeOverviewDashboard(
                overview = overview,
                compact = compact,
                onOpenAppearance = onOpenAppearance,
                onOpenSettings = onOpenSettings,
                onOpenStorage = onOpenStorage,
                onOpenGeneral = onOpenGeneral,
                onOpenAbout = onOpenAbout,
            )
        },
    )
}

@Composable
private fun MeWorkspaceHeader(
    profile: MeProfileState,
    overview: MeOverviewState,
    compact: Boolean,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
    onOpenBiliFav: () -> Unit,
    onOpenBiliHistory: () -> Unit,
    onOpenBiliToview: () -> Unit,
    onOpenStorage: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                vertical = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
            ),
        verticalArrangement = Arrangement.spacedBy(
            if (compact) TingBiliDimens.space2 else TingBiliDimens.space3
        ),
    ) {
        CompactProfileCard(
            profile = profile,
            compact = compact,
            onToggleDark = onToggleDark,
            onUserClick = onUserClick,
        )
        CompactDashboardGrid(
            isLogin = profile.session != null,
            cacheBytes = overview.cacheBytes,
            compact = compact,
            onBiliFav = onOpenBiliFav,
            onBiliHistory = onOpenBiliHistory,
            onBiliToview = onOpenBiliToview,
            onCache = onOpenStorage,
        )
    }
}

@Composable
private fun CompactProfileCard(
    profile: MeProfileState,
    compact: Boolean,
    onToggleDark: () -> Unit,
    onUserClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val session = profile.session
    val avatarSize = if (compact) 40.dp else 56.dp
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = if (compact) 10.dp else TingBiliDimens.space3,
                    vertical = if (compact) 10.dp else TingBiliDimens.space3,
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
                if (session != null && session.face.isNotBlank()) {
                    val imageFormat = LocalImageFormat.current
                    val faceUrl = remember(session.face, imageFormat) {
                        session.face.biliImage(BiliImageVariant.Avatar, imageFormat)
                    }
                    coil3.compose.AsyncImage(
                        placeholder = rememberCoverPlaceholderPainter(),
                        model = faceUrl,
                        contentDescription = "用户头像",
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .border(1.5.dp, colors.outlineVariant, CircleShape)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(avatarSize)
                            .clip(CircleShape)
                            .background(colors.surface)
                            .border(1.5.dp, colors.outlineVariant, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Person,
                            contentDescription = "未登录头像",
                            tint = colors.primary,
                            modifier = Modifier.size(if (compact) 20.dp else 28.dp),
                        )
                    }
                }
                Spacer(Modifier.width(if (compact) TingBiliDimens.space2 else TingBiliDimens.space3))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = session?.userName?.ifBlank { null } ?: "未登录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (session != null) "UID ${session.uid}" else "登录后同步你的收藏与历史",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // H 232dp 左栏文字列仅约 112dp：标签与数值分行，保证数值不被省略
                    val listen = compactListenDisplay(profile.totalListenMs)
                    Text(
                        text = listen.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    listen.value?.let { value ->
                        Text(
                            text = value,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(TingBiliDimens.space1))
            HeaderDarkToggle(darkTheme = profile.darkTheme, onClick = onToggleDark)
        }
    }
}

@Composable
private fun HeaderDarkToggle(darkTheme: Boolean, onClick: () -> Unit) {
    // 48dp 热区；视觉 34dp 圆，与 S 头部明暗切换同一配方
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (darkTheme) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                contentDescription = if (darkTheme) "切换到浅色模式" else "切换到深色模式",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CompactDashboardGrid(
    isLogin: Boolean,
    cacheBytes: Long,
    compact: Boolean,
    onBiliFav: () -> Unit,
    onBiliHistory: () -> Unit,
    onBiliToview: () -> Unit,
    onCache: () -> Unit,
) {
    val items = dashboardItems(isLogin, cacheBytes, onBiliFav, onBiliHistory, onBiliToview, onCache)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = if (compact) TingBiliDimens.space1 else TingBiliDimens.space2)
        ) {
            items.chunked(2).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    rowItems.forEach { item ->
                        CompactGridItem(
                            item = item,
                            compact = compact,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactGridItem(
    item: DashboardItem,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = item.accent.colors()
    Column(
        modifier = modifier
            .clip(TingBiliShapes.medium)
            .clickable(onClick = item.onClick)
            .padding(vertical = if (compact) 6.dp else TingBiliDimens.space2),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 32.dp else 40.dp)
                .clip(CircleShape)
                .background(accent.background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = accent.tint,
                modifier = Modifier.size(if (compact) 17.dp else 20.dp),
            )
        }
        Spacer(Modifier.height(TingBiliDimens.space1))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (!item.value.isNullOrBlank()) {
            Text(
                text = item.value,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private data class OverviewEntry(
    val icon: ImageVector,
    val accent: SettingAccent,
    val title: String,
    val summary: String,
    val progress: Float? = null,
    val onClick: () -> Unit,
)

@Composable
private fun MeOverviewDashboard(
    overview: MeOverviewState,
    compact: Boolean,
    onOpenAppearance: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenGeneral: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val entries = listOf(
        OverviewEntry(
            icon = Icons.Filled.Palette,
            accent = SettingAccent.INDIGO,
            title = "外观设置",
            summary = "当前${darkModeLabel(overview.darkMode)} · 主题色${themeModeLabel(overview.themeMode)}",
            onClick = onOpenAppearance,
        ),
        OverviewEntry(
            icon = Icons.Filled.Settings,
            accent = SettingAccent.GREEN,
            title = "播放设置",
            summary = buildPlaybackSummary(overview),
            onClick = onOpenSettings,
        ),
        OverviewEntry(
            icon = Icons.Filled.Download,
            accent = SettingAccent.AMBER,
            title = "存储与缓存",
            summary = "已用 ${formatCacheGb(overview.cacheBytes)} · 上限 ${formatCacheLimit(overview.cacheMaxMb)}",
            progress = cacheUsageFraction(overview.cacheBytes, overview.cacheMaxMb),
            onClick = onOpenStorage,
        ),
        OverviewEntry(
            icon = Icons.Filled.Tune,
            accent = SettingAccent.PURPLE,
            title = "其他设置",
            summary = "${overview.imageFormat.name} · ${overview.homeKeywords.size} 个推荐词",
            onClick = onOpenGeneral,
        ),
        OverviewEntry(
            icon = Icons.Filled.Info,
            accent = SettingAccent.CYAN,
            title = "关于",
            summary = "版本信息 · 更新与声明",
            onClick = onOpenAbout,
        ),
    )
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
    ) {
        val twoColumns = maxWidth >= TingBiliDimens.readingMaxWidth
        val listModifier = Modifier
            .fillMaxSize()
            .centeredContentWidth(OVERVIEW_MAX_WIDTH)
            .verticalScroll(rememberScrollState())
            .padding(bottom = MiniPlayerClearance)
            .padding(
                horizontal = if (compact) TingBiliDimens.space3 else TingBiliDimens.space4,
                vertical = if (compact) TingBiliDimens.space3 else TingBiliDimens.space4,
            )
        if (twoColumns) {
            Column(
                modifier = listModifier,
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
            ) {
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
