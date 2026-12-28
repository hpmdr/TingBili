package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.PanePolicy
import cn.debubu.tingbili.core.ui.component.AdaptiveSplitLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.PaneHeader
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.settingsRightPaneColor
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBorder
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBrush

/**
 * 设置工作区一级分类（左侧导航 5 项）。
 *
 * 分类色沿用「我的」原有设置行语义：外观 INDIGO / 播放 GREEN / 存储 AMBER / 其他 PURPLE / 关于 CYAN；
 * PINK 不作主行动色（UI_DESIGN_SYSTEM §2.4）。
 */
enum class SettingsSection(
    val title: String,
    val icon: ImageVector,
    val accent: SettingAccent,
) {
    APPEARANCE("外观设置", Icons.Filled.Palette, SettingAccent.INDIGO),
    SETTINGS("播放设置", Icons.Filled.Settings, SettingAccent.GREEN),
    STORAGE("存储与缓存", Icons.Filled.Download, SettingAccent.AMBER),
    GENERAL("其他设置", Icons.Filled.Tune, SettingAccent.PURPLE),
    ABOUT("关于", Icons.Filled.Info, SettingAccent.CYAN),
}

/** XL 档（项目口径 宽≥1200dp 且高≥480）左栏放大到 360dp 封顶。 */
private val SETTINGS_LEFT_WIDTH_XL_BREAKPOINT = 1200.dp

/**
 * 设置工作区是否左右双栏（纯函数，可单测）：只消费 L1 派生结果 [AppWindowLayout.panePolicy] 与
 * [AppWindowLayout.allowsTextSplit]，不再二次比较 fontScale（判定收敛至 core/ui L1，§4.1）。
 */
fun resolveSettingsWorkspaceSplit(window: AppWindowLayout): Boolean =
    window.panePolicy != PanePolicy.Single && window.allowsTextSplit

/**
 * 当前设置页是否嵌在常驻分栏壳（[SettingsSplitShell]）右 pane 内。
 * 嵌入为真时页面只渲染右 pane 内容（无整份 Scaffold/全级顶栏，安全区与底部避让由壳承接）；
 * 单栏/壳外为假，走现状单栏目的地 + 返回箭头顶栏。仅壳在组合期提供，页面只读不写。
 */
val LocalSettingsEmbedded = compositionLocalOf { false }

/** 设置页宽内容字号门控单点读取（L1 派生结果，页面不自算 fontScale；审查 P1-2）。 */
@Composable
internal fun allowsSettingsTextSplit(): Boolean = LocalWindowLayout.current.allowsTextSplit

/**
 * 设置工作区左栏固定宽（纯函数，可单测）：
 * - 矮窗 H：232dp 紧凑；
 * - 宽窗 XL（宽≥1200dp）：360dp 封顶；
 * - 其余 L：320dp。
 */
internal fun resolveSettingsLeftWidth(window: AppWindowLayout): Dp = when {
    window.heightCompact -> 232.dp
    window.widthDp >= SETTINGS_LEFT_WIDTH_XL_BREAKPOINT -> 360.dp
    else -> 320.dp
}

/**
 * 设置工作区左导航面板（兜底专用，非嵌入 split 分支使用）。
 *
 * 常态双栏左栏已由常驻壳（`SettingsSplitShell`）恒定组合（紧凑资料行粘性 + 分类可滚 +
 * 账号卡粘性底），不再走本函数；本函数仅在非嵌入 split 兜底分支
 * （如 `tabsEntry == null` 时壳不可达，见 [SettingsSubpageScaffold] KDoc）保留。
 *
 * - 背景走 `background`，顶部自行避让状态栏与横向挖孔（左栏无页级顶栏）；
 * - 5 项整行可点/`selectable`，选中项 `tingBiliSelectionBrush()` 底 + 左侧 3dp `primary` 指示 +
 *   1dp `tingBiliSelectionBorder`；图标容器 34dp 用 `SettingAccent` 分类色；
 * - 行高 ≥56dp（L）/ ≥48dp（H 紧凑）；文本承担语义（图标 `contentDescription = null`）；
 * - [header] / [footer] 形参仅为兜底保留（旧「我的」宽窗形态已删除），常态不传。
 */
@Composable
internal fun SettingsNavPane(
    current: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) {
    val compact = LocalWindowLayout.current.heightCompact
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
    ) {
        header?.invoke()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .padding(
                    horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                    vertical = if (compact) TingBiliDimens.space1 else TingBiliDimens.space2,
                ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else TingBiliDimens.space1),
        ) {
            SettingsSection.values().forEach { section ->
                SettingsNavItem(
                    section = section,
                    selected = current == section,
                    compact = compact,
                    onClick = { onOpenSection(section) },
                )
            }
        }
        footer?.invoke()
        Spacer(Modifier.height(if (compact) TingBiliDimens.space2 else TingBiliDimens.space4))
    }
}

@Composable
internal fun SettingsNavItem(
    section: SettingsSection,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    SettingsNavRow(
        title = section.title,
        icon = section.icon,
        accent = section.accent,
        selected = selected,
        compact = compact,
        onClick = onClick,
    )
}

/** 常驻壳左栏顶部「我的（概览）」伪项（Q1）：选中态表示右 pane 为概览占位详情，点它从任意子页回概览。 */
@Composable
internal fun SettingsOverviewNavItem(
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    SettingsNavRow(
        title = "我的（概览）",
        icon = Icons.Filled.Person,
        accent = SettingAccent.PINK,
        selected = selected,
        compact = compact,
        onClick = onClick,
    )
}

@Composable
private fun SettingsNavRow(
    title: String,
    icon: ImageVector,
    accent: SettingAccent,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val accentColors = accent.colors()
    val shape = TingBiliShapes.medium
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 48.dp else TingBiliDimens.settingsRowMinHeight)
            .clip(shape)
            .then(if (selected) Modifier.background(tingBiliSelectionBrush()) else Modifier)
            .then(if (selected) Modifier.border(tingBiliSelectionBorder(), shape) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(
                horizontal = if (compact) TingBiliDimens.space2 else 10.dp,
                vertical = if (compact) 6.dp else 10.dp,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧 3dp 主色指示：未选中保留同宽占位，避免选中时文字左右跳动
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(if (compact) 20.dp else 24.dp)
                .clip(TingBiliShapes.full)
                .then(
                    if (selected) Modifier.background(MaterialTheme.colorScheme.primary) else Modifier
                ),
        )
        Spacer(Modifier.width(if (compact) 6.dp else TingBiliDimens.space2))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(TingBiliShapes.medium)
                .background(accentColors.background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColors.tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(if (compact) TingBiliDimens.space2 else TingBiliDimens.space3))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 设置子页统一外壳（只换外壳，不改各页内容布局）：
 * - 嵌入常驻壳右 pane（主链，[LocalSettingsEmbedded] 为真）：只渲染 PaneHeader
 *   （标题或面包屑、无返回箭头）+ 内容，左栏由壳恒定组合，不再自建 split；
 * - 兜底双栏（非嵌入且 split）：左 [SettingsNavPane] 固定宽 + 1dp 分隔，右栏顶栏**无返回箭头**；
 *   仅当壳不可达（如宿主 `tabsEntry == null` 回退全幅 NavHost）走此路，正常双栏不达；
 * - 单列（S/M 或字号回退）：仅 `TingBiliScaffold` + 返回箭头，压栈语义不变。
 *
 * 标题口径（Q5 全称归一）：一级页不传 [pageTitle]，顶栏直接用 [SettingsSection.title] 全称
 * （如「外观设置」）；二级页传 [pageTitle] 为本页名（如「字幕」）。单栏时二级页顶栏标题仍为本页名，
 * 与改前一致；仅一级页「外观」短名改为全称。
 *
 * [content] 收到的 PaddingValues 只含右栏/单列顶栏占用，由原页面照常 `.padding(innerPadding)`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsSubpageScaffold(
    currentSection: SettingsSection,
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit,
    pageTitle: String? = null,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val window = LocalWindowLayout.current
    val split = resolveSettingsWorkspaceSplit(window)
    val leftWidth = resolveSettingsLeftWidth(window)
    val displayTitle = pageTitle ?: currentSection.title
    // 嵌入常驻壳右 pane：无整份 Scaffold/全级顶栏，只渲染 PaneHeader + 内容；
    // 横向安全区由外层 MainTabsScaffold 消费、顶部状态栏由壳根消费，底部 MiniPlayer 避让由壳右 pane 容器承接
    // （壳在嵌入时把 LocalMiniPlayerClearance 置 0，各页自带避让自动去重，不双倍）。
    if (LocalSettingsEmbedded.current) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(settingsRightPaneColor()),
        ) {
            PaneHeader(
                title = displayTitle,
                compact = window.heightCompact,
                trailing = { Row(content = actions) },
                titleContent = if (pageTitle != null) {
                    {
                        SettingsBreadcrumb(
                            parent = currentSection,
                            pageTitle = pageTitle,
                            onClickParent = { onOpenSection(currentSection) },
                        )
                    }
                } else {
                    null
                },
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(
                        start = TingBiliDimens.space4,
                        top = TingBiliDimens.space1,
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TingBiliDimens.paneDividerThickness)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = TingBiliDimens.paneDividerAlpha,
                        ),
                    ),
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                content(PaddingValues(top = 0.dp))
            }
        }
        return
    }
    val topBar: @Composable () -> Unit = {
        TingBiliTopAppBar(
            title = displayTitle,
            subtitle = subtitle,
            titleContent = if (split && pageTitle != null) {
                {
                    SettingsBreadcrumb(
                        parent = currentSection,
                        pageTitle = pageTitle,
                        onClickParent = { onOpenSection(currentSection) },
                    )
                }
            } else {
                null
            },
            navigationIcon = if (split) null else ({ BackNavIcon(onBack = onBack) }),
            actions = actions,
            compactScrollAway = false,
        )
    }
    AdaptiveSplitLayout(
        split = split,
        leftPaneWidth = leftWidth,
        singlePane = { TingBiliScaffold(topBar = topBar, content = content) },
        leftPane = {
            SettingsNavPane(current = currentSection, onOpenSection = onOpenSection)
        },
        rightPane = { TingBiliScaffold(topBar = topBar, content = content) },
    )
}

/** 双栏 pane 头面包屑：「父分类 / 本页」，父分类可点回一级（≥48dp 命中高，视觉与标题同行）。 */
@Composable
private fun SettingsBreadcrumb(
    parent: SettingsSection,
    pageTitle: String,
    onClickParent: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = parent.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clickable(onClick = onClickParent)
                .semantics {
                    role = Role.Button
                    contentDescription = "返回${parent.title}"
                }
                .padding(vertical = 6.dp),
        )
        Text(
            text = " / ",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = pageTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
