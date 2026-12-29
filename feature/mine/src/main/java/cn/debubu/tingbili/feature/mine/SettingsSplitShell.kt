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
 * 宽屏「我的」三区常驻壳（A 档手工 List-Detail 深化）：只组合一次，左面板与目的地无关、恒定不变；
 * 目的地切换只替换右面板的 NavHost 内部内容（壳内切换左面板零重组、bounds 与滚动零变化）。
 *
 * - 双栏（L/H 文本门控内）：Row{ 左面板（竖屏概览整块单滚动，[MeLandscapePanel]，滚动状态由
 *   宿主上提持有、跨页签离开再回来保留）; 1dp 分隔; 右面板（PaneHeader 由页面嵌入分支渲染 + 内容） }；
 *   横向安全区（含 cutout）由外层 `MainTabsScaffold` shellInsets 统一消费、壳内不重复声明
 *   （页面层不得再加横向 cutout）；顶部状态栏外层未消费，由壳根 `statusBarsPadding()` 消费一次。
 * - 非双栏：仅渲染 [rightPane] 全幅（嵌入标记为假，页面走现状单栏 + 返回箭头顶栏，语义不变）。
 * - 右面板底部 MiniPlayer 避让由壳容器统一承接：嵌入时把 [LocalMiniPlayerClearance] 置 0，
 *   各页自带避让自动失效、只由容器 padding 生效一次，不双倍。
 *
 * [MeViewModel] 由宿主按 MainTabs 条目作用域下发（与嵌入态 MeScreen 同一实例）。
 * 本 Host 不在壳顶层收集任何偏好/概览流：左面板各叶子各自订阅低频流（见 [MeLandscapePanel]），
 * 故无关流变化不会触发壳体或右面板 NavHost lambda 重组。
 */
@Composable
fun SettingsSplitShellHost(
    viewModel: MeViewModel,
    leftSelection: MineLeftSelection,
    onOpenLeftDestination: (MineLeftDestination) -> Unit,
    /** 左面板滚动状态由宿主（AppRootNavHost 分支之上）持有：切页签离开「我的」域回来仍保留（§5）。 */
    leftScrollState: ScrollState,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    val split = resolveSettingsWorkspaceSplit(LocalWindowLayout.current)

    Box(modifier = modifier.fillMaxSize()) {
        SettingsSplitShell(
            viewModel = viewModel,
            leftSelection = leftSelection,
            onOpenLeftDestination = onOpenLeftDestination,
            leftScrollState = leftScrollState,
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
    leftSelection: MineLeftSelection,
    onOpenLeftDestination: (MineLeftDestination) -> Unit,
    leftScrollState: ScrollState,
    modifier: Modifier = Modifier,
    rightPane: @Composable () -> Unit,
) {
    val window = LocalWindowLayout.current
    val split = resolveSettingsWorkspaceSplit(window)
    if (!split) {
        // 单栏：壳不消费任何安全区（页面顶栏自理），只透传右面板全幅。
        CompositionLocalProvider(LocalSettingsEmbedded provides false) {
            Box(modifier = modifier.fillMaxSize()) { rightPane() }
        }
        return
    }
    val compact = window.heightCompact
    val leftWidth = resolveSettingsLeftWidth(window)
    val miniClearance = MiniPlayerClearance
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(settingsRightPaneColor()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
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
