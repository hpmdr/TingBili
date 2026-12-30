package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.LocalMiniPlayerClearance
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.settingsRightPaneColor

/**
 * 宽屏「我的」三区壳宿主（A 档手工 List-Detail 深化，2026-12-30 结构修复裁决 §14 后唯一调用点）：
 * **NavHost 单一稳定调用点**——宿主由 `AppRootNavHost` 无条件调用，`rightPane`（即 NavHost）始终在
 * 同一组合位置渲染；[showShell] 只控制左面板是否出现，不切换 NavHost 的父节点，因此「我的 Tab 页 3 ↔
 * 我的域子路由」进出不重建 NavHost（各目的地 `rememberSaveable`/滚动/转场连续）。
 *
 * - 三区（我的域子路由 + 双栏文本门控内）：Row{ 左面板（竖屏概览整块单滚动，[MeLandscapePanel]，滚动状态由
 *   宿主上提持有、跨页签离开再回来保留）; 1dp 分隔; 右面板（PaneHeader 由页面嵌入分支渲染 + 内容） }；
 *   横向安全区（含 cutout）由外层 `MainTabsScaffold` shellInsets 统一消费、壳内不重复声明
 *   （页面层不得再加横向 cutout）；顶部状态栏外层未消费，由根 `statusBarsPadding()` 消费一次。
 * - 无壳/非双栏（Hidden 路由、单栏子路由、栈内无 MainTabs 条目）：不消费安全区、不换背景，
 *   内容全幅（嵌入标记为假，页面走现状单栏 + 返回箭头顶栏，语义不变）。
 * - 右面板底部 MiniPlayer 避让由容器统一承接：三区时把 [LocalMiniPlayerClearance] 置 0，
 *   各页自带避让自动失效、只由容器 padding 生效一次，不双倍；其余情形透传外层下发的 clearance。
 *
 * [MeViewModel] 由宿主按 MainTabs 条目作用域下发（与页 3 `MeScreen` 按同一 `MainTabsRoute` 条目取到
 * 同一实例，退出确认/资料/缓存快照单份）；Hidden/无 MainTabs 条目时为 null。
 * 本 Host 不在壳顶层收集任何偏好/概览流：左面板各叶子各自订阅低频流（见 [MeLandscapePanel]），
 * 故无关流变化不会触发壳体或右面板 NavHost lambda 重组。
 */
@Composable
fun SettingsSplitShellHost(
    viewModel: MeViewModel?,
    leftSelection: MineLeftSelection,
    onOpenLeftDestination: (MineLeftDestination) -> Unit,
    /** 左面板滚动状态由宿主（AppRootNavHost 分支之上）持有：切页签离开「我的」域回来仍保留（§5）。 */
    leftScrollState: ScrollState,
    /** 当前目的地是否属我的域子路由且 MainTabs 条目可用；false 时仅全幅渲染 [rightPane]。 */
    showShell: Boolean,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    val split = resolveSettingsWorkspaceSplit(LocalWindowLayout.current)
    // 三区仅在我的域子路由（showShell）且双栏门控成立且有 MainTabs 条目 VM 时出现。
    val activeViewModel = viewModel?.takeIf { showShell && split }
    val showLeftPane = activeViewModel != null

    Box(modifier = modifier.fillMaxSize()) {
        MineThreePaneSurface(
            viewModel = activeViewModel,
            leftSelection = leftSelection,
            onOpenLeftDestination = onOpenLeftDestination,
            leftScrollState = leftScrollState,
            showLeftPane = showLeftPane,
            rightPane = rightPane,
        )
        // 退出确认：三区子路由停留时由壳渲染（此时「我的」目的地不在组合内，页内弹层不会出现）；
        // 页 3 三区由 MeScreen 页内渲染，两处按「子路由壳 / MainTabs 页 3」互斥，不重复弹窗。
        if (activeViewModel != null && activeViewModel.showLogoutConfirm) {
            TingBiliConfirmDialog(
                title = "退出登录",
                text = "将清除本机保存的登录凭证，需要重新登录。",
                confirmLabel = "退出",
                destructive = true,
                onConfirm = { activeViewModel.logout() },
                onDismiss = { activeViewModel.showLogoutConfirm = false },
            )
        }
    }
}

/**
 * 宽屏三区共享布局单点（2026-12-30 结构修复裁决 §14）：左 `MeLandscapePanel` + 1dp 分隔 + 右 pane，
 * 由我的域子路由常驻壳（[SettingsSplitShellHost]）与 pager 第 3 页自身（`MeScreen` split 分支）复用，
 * 保证两处视觉/尺寸/inset/`LocalSettingsEmbedded`/`LocalMiniPlayerClearance`/右 pane 底部避让逐项一致。
 *
 * **调用点稳定约束**：[showLeftPane] 只控制左面板块是否出现，右 pane 始终在同一组合位置调用
 * （条件块在右 pane 之前，右 pane 调用点无条件），不得按 [showLeftPane] 分叉调用 [rightPane]，
 * 否则 NavHost 会被换父重建、丢失各目的地状态与转场。
 *
 * - 横向安全区（含 cutout）由外层 `MainTabsScaffold` shellInsets 统一消费，此处不重复声明；
 *   三区时顶部状态栏由根 `statusBarsPadding()` 消费一次，非三区时不消费。
 */
@Composable
internal fun MineThreePaneSurface(
    viewModel: MeViewModel?,
    leftSelection: MineLeftSelection,
    onOpenLeftDestination: (MineLeftDestination) -> Unit,
    leftScrollState: ScrollState,
    showLeftPane: Boolean,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    val window = LocalWindowLayout.current
    val compact = window.heightCompact
    val leftWidth = resolveSettingsLeftWidth(window)
    val miniClearance = MiniPlayerClearance
    // 非三区时透传外层下发的 MiniPlayer 避让（三区时由右 pane 容器统一 padding 并置 0 去重）。
    val inheritedClearance = LocalMiniPlayerClearance.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (showLeftPane) Modifier.background(settingsRightPaneColor()) else Modifier),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showLeftPane) Modifier.statusBarsPadding() else Modifier),
        ) {
            if (showLeftPane && viewModel != null) {
                MeLandscapePanel(
                    viewModel = viewModel,
                    selection = leftSelection,
                    onOpenDestination = onOpenLeftDestination,
                    scrollState = leftScrollState,
                    compact = compact,
                    modifier = Modifier.width(leftWidth),
                )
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
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (showLeftPane) {
                            Modifier
                                .background(settingsRightPaneColor())
                                .padding(bottom = miniClearance)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                CompositionLocalProvider(
                    LocalSettingsEmbedded provides showLeftPane,
                    LocalMiniPlayerClearance provides if (showLeftPane) 0.dp else inheritedClearance,
                ) {
                    rightPane()
                }
            }
        }
    }
}
