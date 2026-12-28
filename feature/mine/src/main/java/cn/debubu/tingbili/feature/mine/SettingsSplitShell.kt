package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.LocalMiniPlayerClearance
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.settingsLeftPaneColor
import cn.debubu.tingbili.core.ui.theme.settingsRightPaneColor

/**
 * 设置域常驻分栏壳（A 档手工 List-Detail）：只组合一次，左栏与目的地无关、恒定不变；
 * 目的地切换只替换右 pane 的 NavHost 内部内容（壳内切换左栏零重组、bounds 与滚动零变化）。
 *
 * - 双栏（L/H 文本门控内）：Row{ 左 pane（粘性资料行 + 唯一可滚分类区 + 粘性账号卡）;
 *   1dp 分隔; 右 pane（底色层差 + PaneHeader 由页面经 [SettingsSubpageScaffold] 嵌入分支渲染 + 内容） }；
 *   横向安全区由外层 `MainTabsScaffold` 的 shellInsets（Horizontal+Bottom）统一消费、壳内不再重复声明；
 *   顶部状态栏外层未消费，由壳根 `statusBarsPadding()` 消费一次（各 pane 不再各自声明）。
 * - 非双栏：仅渲染 [rightPane] 全幅（嵌入标记为假，页面走现状单栏 + 返回箭头顶栏，语义不变）。
 * - 右 pane 底部 MiniPlayer 避让由壳容器统一承接：嵌入时把 [LocalMiniPlayerClearance] 置 0，
 *   各页内容自带的 MiniPlayerClearance 自动失效、只由容器 padding 生效一次，不双倍。
 *
 * [MeViewModel] 由宿主按 MainTabs 条目作用域下发（与嵌入态 MeScreen 同一实例）。
 * 本 Host 不在壳顶层收集任何偏好/概览流：左栏资料行与账号卡各自在叶子组件内订阅
 * `session`（低频登录态），四宫格/概览数据只由右 pane 内 MeScreen 消费，
 * 故 HomeKeywords 等无关流变化不会触发壳体或右 pane 的 NavHost lambda 重组。
 */
@Composable
fun SettingsSplitShellHost(
    viewModel: MeViewModel,
    overviewSelected: Boolean,
    currentSection: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenOverview: () -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    // 本 Host 不收集任何偏好/概览流（见类 KDoc）：仅把 VM 下发给左栏叶子组件自行订阅 session；
    // 概览/四宫格数据由右 pane 内 MeScreen 自行收集，本壳不构造、不透传。
    val split = resolveSettingsWorkspaceSplit(LocalWindowLayout.current)

    Box(modifier = modifier.fillMaxSize()) {
        SettingsSplitShell(
            viewModel = viewModel,
            overviewSelected = overviewSelected,
            currentSection = currentSection,
            onOpenSection = onOpenSection,
            onOpenOverview = onOpenOverview,
            onOpenLogin = onOpenLogin,
            rightPane = rightPane,
        )
        // 退出确认：双栏时由壳渲染（子页停留时「我的」目的地不在组合内，页内弹层不会出现）；
        // 单栏时由 MeScreen 页内渲染，两处按 split 互斥，不重复弹窗。
        if (split && viewModel.showLogoutConfirm) {
            TingBiliConfirmDialog(
                title = "退出登录",
                text = "将清除本机保存的登录凭证，需要重新登录。",
                confirmLabel = "退出",
                destructive = true,
                onConfirm = { viewModel.logout() },
                onDismiss = { viewModel.showLogoutConfirm = false },
            )
        }
    }
}

@Composable
private fun SettingsSplitShell(
    viewModel: MeViewModel,
    overviewSelected: Boolean,
    currentSection: SettingsSection?,
    onOpenSection: (SettingsSection) -> Unit,
    onOpenOverview: () -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    val window = LocalWindowLayout.current
    val split = resolveSettingsWorkspaceSplit(window)
    if (!split) {
        // 单栏：壳不消费任何安全区（页面顶栏自理），只透传右 pane 全幅。
        CompositionLocalProvider(LocalSettingsEmbedded provides false) {
            Box(modifier = modifier.fillMaxSize()) { rightPane() }
        }
        return
    }
    val compact = window.heightCompact
    val leftWidth = resolveSettingsLeftWidth(window)
    // 左栏滚动由壳持有（saveable 工厂）：切分类/旋转/回概览均不重置。
    val navScrollState = rememberScrollState()
    val miniClearance = MiniPlayerClearance
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(settingsRightPaneColor()),
    ) {
        // 横向安全区（含 cutout）已由外层 MainTabsScaffold shellInsets 消费，壳内不重复声明，
        // 避免挖孔侧起始 padding 双倍；仅顶部 statusBars 为外层未消费部分，在此消费一次。
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            // ── 左 pane（恒定组合）：粘性资料行 / 唯一可滚分类区 / 粘性账号卡 ──
            Column(
                modifier = Modifier
                    .width(leftWidth)
                    .fillMaxHeight()
                    .background(settingsLeftPaneColor()),
            ) {
                ShellProfileRowLeaf(
                    viewModel = viewModel,
                    compact = compact,
                    onOpenLogin = onOpenLogin,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(navScrollState)
                        .selectableGroup()
                        .padding(
                            horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                            vertical = if (compact) TingBiliDimens.space1 else TingBiliDimens.space2,
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else TingBiliDimens.space1),
                ) {
                    SettingsOverviewNavItem(
                        selected = overviewSelected,
                        compact = compact,
                        onClick = onOpenOverview,
                    )
                    SettingsSection.values().forEach { section ->
                        SettingsNavItem(
                            section = section,
                            selected = currentSection == section,
                            compact = compact,
                            onClick = { onOpenSection(section) },
                        )
                    }
                }
                ShellAccountCardLeaf(
                    viewModel = viewModel,
                    compact = compact,
                    onOpenLogin = onOpenLogin,
                )
                Spacer(Modifier.height(TingBiliDimens.space2))
            }
            Box(
                modifier = Modifier
                    .width(TingBiliDimens.paneDividerThickness)
                    .fillMaxHeight()
                    .background(
                        MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = TingBiliDimens.paneDividerAlpha,
                        ),
                    ),
            )
            // ── 右 pane：容器统一底部避让；内部页面的 MiniPlayerClearance 经本地值置 0 去重 ──
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(settingsRightPaneColor())
                    .padding(bottom = miniClearance),
            ) {
                CompositionLocalProvider(
                    LocalSettingsEmbedded provides true,
                    LocalMiniPlayerClearance provides 0.dp,
                ) {
                    rightPane()
                }
            }
        }
    }
}

/** 左栏资料行叶子：仅本组件订阅登录态 session（低频），明暗态读本地值；未登录点行走登录。 */
@Composable
private fun ShellProfileRowLeaf(
    viewModel: MeViewModel,
    compact: Boolean,
    onOpenLogin: () -> Unit,
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val darkTheme = LocalDarkTheme.current
    MeCompactProfileRow(
        session = session,
        darkTheme = darkTheme,
        compact = compact,
        onToggleDark = { viewModel.toggleDarkMode(darkTheme) },
        onUserClick = { if (session == null) onOpenLogin() },
    )
}

/** 左栏账号卡叶子：仅本组件订阅 session；H/L 分档由 [compact]（window.heightCompact）决定。 */
@Composable
private fun ShellAccountCardLeaf(
    viewModel: MeViewModel,
    compact: Boolean,
    onOpenLogin: () -> Unit,
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    MeAccountCard(
        session = session,
        onOpenLogin = onOpenLogin,
        onOpenLogout = { viewModel.showLogoutConfirm = true },
        compact = compact,
        modifier = Modifier.padding(
            horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
            vertical = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
        ),
    )
}
