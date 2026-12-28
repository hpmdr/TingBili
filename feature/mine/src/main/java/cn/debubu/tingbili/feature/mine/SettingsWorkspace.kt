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
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import cn.debubu.tingbili.core.ui.component.SettingAccent
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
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
internal fun resolveSettingsWorkspaceSplit(window: AppWindowLayout): Boolean =
    window.panePolicy != PanePolicy.Single && window.allowsTextSplit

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
 * 设置工作区左导航面板（任一设置子页及「我的」宽窗共用）。
 *
 * - 背景走 `background`，顶部自行避让状态栏与横向挖孔（左栏无页级顶栏）；
 * - 5 项整行可点/`selectable`，选中项 `tingBiliSelectionBrush()` 底 + 左侧 3dp `primary` 指示 +
 *   1dp `tingBiliSelectionBorder`；图标容器 34dp 用 `SettingAccent` 分类色；
 * - 行高 ≥56dp（L）/ ≥48dp（H 紧凑）；文本承担语义（图标 `contentDescription = null`）；
 * - [header] 可放紧凑资料/四宫格（「我的」宽窗左栏），[footer] 放登录/退出卡。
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
private fun SettingsNavItem(
    section: SettingsSection,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val accent = section.accent.colors()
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
                .background(accent.background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = section.icon,
                contentDescription = null,
                tint = accent.tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(if (compact) TingBiliDimens.space2 else TingBiliDimens.space3))
        Text(
            text = section.title,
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
 * - 双栏（L/H，allowsTextSplit）：左 [SettingsNavPane] 固定宽 + 1dp 分隔，右栏顶栏**无返回箭头**
 *   （官方 list-detail 语义，A 档手工对齐）；二级页 pane 头以面包屑「父分类 / 本页」呈现，
 *   点父分类经 [onOpenSection] 回一级页（与系统返回同路 popTo 父路由）；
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
