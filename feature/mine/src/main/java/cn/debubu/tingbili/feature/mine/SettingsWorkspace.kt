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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded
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
 * 宽屏三区左面板选中项（由栈顶路由纯函数派生，不单独存；D0 无选中）：
 * - [None]：右栏初始占位态（Q1-A），左面板无高亮；
 * - [Account]：右栏为登录页（D1），账号头块高亮（底部登录按钮仅入口不表选中）；
 * - [QuickGrid]：右栏为 B 站收藏/历史/稍后再看（D1）或收藏夹详情（D2，归收藏格）；
 * - [Section]：右栏为某设置分类一级页（D1）或其子页（D2，归父分类）。
 */
sealed interface MineLeftSelection {
    data object None : MineLeftSelection
    data object Account : MineLeftSelection
    data class QuickGrid(val item: MineQuickGridItem) : MineLeftSelection
    data class Section(val section: SettingsSection) : MineLeftSelection
}

/** 四宫格中可单独高亮的三格（本地缓存格是存储分类的别名，走 [MineLeftDestination.LocalCache]，不单独高亮）。 */
enum class MineQuickGridItem { BILI_FAVORITES, BILI_HISTORY, BILI_TOVIEW }

/**
 * 左面板主级目的地（点账号头/四宫格/分组行/底部登录按钮统一走此回调）：
 * 宿主按「目标在栈→pop 到它；栈顶属我的域→popUpTo 域根 inclusive 后压目标；栈顶 MainTabs→直接压」
 * 泛化替换（见 app `openLeftDestinationEmbedded`），主级互跳栈深不增、右栏整块替换。
 */
sealed interface MineLeftDestination {
    data class Section(val section: SettingsSection) : MineLeftDestination
    /** 四宫格·本地缓存：别名到存储与缓存一级页，高亮存储行。 */
    data object LocalCache : MineLeftDestination
    data object BiliFavorites : MineLeftDestination
    data object BiliHistory : MineLeftDestination
    data object BiliToview : MineLeftDestination
    data object Login : MineLeftDestination
}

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
 * 设置工作区左面板（兜底分支专用）：与常态三区左面板共用同一 [MeLandscapePanel] 组件（T6，
 * 旧纯标题版退役，不再保留分叉）。仅非嵌入 split 兜底分支
 * （如 `tabsEntry == null` 时壳不可达，见 [SettingsSubpageScaffold] KDoc）走此路，正常宽屏不达；
 * 此路 VM 按当前条目作用域取（数据流单份，选中/副标题口径与常态一致）。
 * 顶部自行避让状态栏与横向挖孔（左栏无页级顶栏；常态由壳根一次消费，见 SettingsSplitShell）。
 */
@Composable
internal fun SettingsNavPane(
    current: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val compact = LocalWindowLayout.current.heightCompact
    val viewModel: MeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    MeLandscapePanel(
        viewModel = viewModel,
        selection = current?.let { MineLeftSelection.Section(it) } ?: MineLeftSelection.None,
        onOpenDestination = { dest ->
            if (dest is MineLeftDestination.Section) onOpenSection(dest.section)
        },
        scrollState = rememberScrollState(),
        compact = compact,
        modifier = modifier
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
    )
}

@Composable
internal fun SettingsNavItem(
    section: SettingsSection,
    selected: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    /** 非空时行内展示副标题 + 右箭头（竖屏概览同款分组行；兜底旧纯标题行传 null）。 */
    subtitle: String? = null,
) {
    SettingsNavRow(
        title = section.title,
        icon = section.icon,
        accent = section.accent,
        selected = selected,
        compact = compact,
        onClick = onClick,
        subtitle = subtitle,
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
    subtitle: String? = null,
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
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (subtitle != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 设置子页统一外壳（只换外壳，不改各页内容布局）：
 * - 嵌入常驻壳右 pane（主链，[LocalSettingsEmbedded] 为真）：只渲染 PaneHeader
 *   （主级仅标题无箭头；子级返回箭头+本页标题、无面包屑，Q6/T5）+ 内容，左栏由壳恒定组合，不再自建 split；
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
            // Q6 子页头：返回箭头 + 本页标题，不加面包屑（T5）；主级（pageTitle==null）无箭头。
            // 箭头走 onOpenSection(currentSection)：栈内父级 pop 到它，深链无父级时嵌入替换补建父一级（迁移 #9/#23）。
            PaneHeader(
                title = displayTitle,
                compact = window.heightCompact,
                trailing = { Row(content = actions) },
                onBack = if (pageTitle != null) ({ onOpenSection(currentSection) }) else null,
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
