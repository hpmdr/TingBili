package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.settingsLeftPaneColor
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBorder
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBrush

/** 左面板四宫格两行两列的容器宽门控（格宽 <64dp 时 2×2，4 格即容器 <256dp）。 */
internal val MINE_PANEL_GRID_TWO_BY_TWO_MAX_WIDTH = 256.dp

/**
 * 宽屏三区左面板（= 竖屏概览整块）：账号头块 + 四宫格卡 + 带副标题分组行 + 底部登录/退出卡，
 * **整块单滚动**（Q4），滚动状态由调用方上提持有（壳域之上，切换页签离开再回来仍保留，区别于
 * Q7「主级页回顶」——保留的是左面板滚动，不是右栏页面）。与单栏 / 兜底共用同一组件（T6）。
 *
 * 订阅纪律：本组件不收集任何流；账号头/四宫格/分组行/账号卡各叶子只订阅自己需要的低频流
 * （session、缓存、偏好量），互不带动。选中项由 [selection]（栈顶路由派生）唯一决定，
 * 点任意主级项统一走 [onOpenDestination]，右栏整块替换。
 */
@Composable
internal fun MeLandscapePanel(
    viewModel: MeViewModel,
    selection: MineLeftSelection,
    onOpenDestination: (MineLeftDestination) -> Unit,
    scrollState: ScrollState,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(settingsLeftPaneColor())
            .verticalScroll(scrollState)
            .selectableGroup()
            .padding(
                horizontal = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
                vertical = if (compact) TingBiliDimens.space2 else TingBiliDimens.space3,
            ),
        verticalArrangement = Arrangement.spacedBy(if (compact) TingBiliDimens.space2 else TingBiliDimens.space3),
    ) {
        MinePanelHeaderLeaf(
            viewModel = viewModel,
            selected = selection is MineLeftSelection.Account,
            onOpenDestination = onOpenDestination,
        )
        MinePanelQuickGridLeaf(
            viewModel = viewModel,
            selection = selection,
            onOpenDestination = onOpenDestination,
        )
        MinePanelSectionRowsLeaf(
            viewModel = viewModel,
            selection = selection,
            compact = compact,
            onOpenDestination = onOpenDestination,
        )
        MinePanelAccountCardLeaf(
            viewModel = viewModel,
            compact = compact,
            onOpenDestination = onOpenDestination,
        )
        Spacer(Modifier.height(TingBiliDimens.space4))
    }
}

/**
 * 账号头块叶子：订阅 session + 收听时长 + 校验在途态；选中（右栏登录页）走选择底 + 边框高亮。
 * 点卡分发（L-04/L-26，与竖屏单列一致）：未登录直进登录，已登录先校验登录态，失效才进登录页（#5/#6 口径不变）。
 * 变体 C（用户决议）：卡面为 [MineCompactHeader]（surfaceContainerLow + large 圆角，无标题行/头内明暗钮——
 * 宽屏明暗钮在导航轨底），外层选中包覆改挂同为 large 的卡形。
 */
@Composable
private fun MinePanelHeaderLeaf(
    viewModel: MeViewModel,
    selected: Boolean,
    onOpenDestination: (MineLeftDestination) -> Unit,
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val totalListenMs by viewModel.totalListenMs.collectAsStateWithLifecycle()
    val checkingLoginValidity by viewModel.checkingLoginValidity.collectAsStateWithLifecycle()
    MeMessageEffect(viewModel)
    val shape = TingBiliShapes.large
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (selected) Modifier.background(tingBiliSelectionBrush()) else Modifier)
            .then(if (selected) Modifier.border(tingBiliSelectionBorder(), shape) else Modifier),
    ) {
        // 变体 C 统计行可用宽在此量取：maxWidth 为左面板内容宽（H 216/L 296/XL 336dp，已扣面板边距），
        // 再扣卡左右边距各 space3 得卡内可用宽（H≈192 分行 / L≈272 单行，门控见 mineHeaderStatsSingleLine）；
        // 以普通 Dp 传入头组件纯函数门控，不把整窗宽/方向带入。
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            MeHeader(
                // 紧凑档变体 C 不消费 darkTheme/onToggleDark（宽屏明暗钮在轨底、竖屏头钮才用），
                // 此处显式传未用值防误读为本叶子需要明暗状态；MeHeader 签名保留供竖屏单列复用
                darkTheme = false,
                totalListenMs = totalListenMs,
                session = session,
                onToggleDark = {},
                onUserClick = {
                    viewModel.onAccountHeaderClick(
                        isLoggedIn = session != null,
                        onOpenLogin = { onOpenDestination(MineLeftDestination.Login) },
                    )
                },
                userClickEnabled = !checkingLoginValidity,
                checkingLoginValidity = checkingLoginValidity,
                compact = true,
                compactStatsAvailableWidth = maxWidth - TingBiliDimens.space3 - TingBiliDimens.space3,
            )
        }
    }
}

/** 四宫格叶子：订阅 session + 缓存字节；格宽 <64dp（容器 <256dp）或字号 ≥1.5 退 2×2（后者由 MeQuickGrid 内部门控）。 */
@Composable
private fun MinePanelQuickGridLeaf(
    viewModel: MeViewModel,
    selection: MineLeftSelection,
    onOpenDestination: (MineLeftDestination) -> Unit,
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val cacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val selectedTitle = when (selection) {
        is MineLeftSelection.QuickGrid -> when (selection.item) {
            MineQuickGridItem.BILI_FAVORITES -> "B站收藏"
            MineQuickGridItem.BILI_HISTORY -> "B站历史"
            MineQuickGridItem.BILI_TOVIEW -> "稍后再看"
        }
        else -> null
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        MeQuickGrid(
            isLogin = session != null,
            cacheBytes = cacheBytes,
            onBiliFav = { onOpenDestination(MineLeftDestination.BiliFavorites) },
            onBiliHistory = { onOpenDestination(MineLeftDestination.BiliHistory) },
            onBiliToview = { onOpenDestination(MineLeftDestination.BiliToview) },
            onCache = { onOpenDestination(MineLeftDestination.LocalCache) },
            compact = maxWidth < MINE_PANEL_GRID_TWO_BY_TWO_MAX_WIDTH,
            selectedTitle = selectedTitle,
        )
    }
}

/** 分组行叶子：订阅副标题所需的低频偏好量，副标题文案与竖屏单列共用 [meSectionSubtitle] 单点。 */
@Composable
private fun MinePanelSectionRowsLeaf(
    viewModel: MeViewModel,
    selection: MineLeftSelection,
    compact: Boolean,
    onOpenDestination: (MineLeftDestination) -> Unit,
) {
    val cacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val cacheMaxMb by viewModel.cacheMaxMb.collectAsStateWithLifecycle()
    val darkMode by viewModel.darkMode.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val stepSec by viewModel.stepSec.collectAsStateWithLifecycle()
    val subtitlePlaybackMode by viewModel.subtitlePlaybackMode.collectAsStateWithLifecycle()
    val audioQuality by viewModel.audioQuality.collectAsStateWithLifecycle()
    val imageFormat by viewModel.imageFormat.collectAsStateWithLifecycle()
    val homeKeywords by viewModel.homeKeywords.collectAsStateWithLifecycle()
    val coverDisplayMode by viewModel.coverDisplayMode.collectAsStateWithLifecycle()
    val randomPlayMode by viewModel.randomPlayMode.collectAsStateWithLifecycle()
    val loopAfterListEnd by viewModel.loopAfterListEnd.collectAsStateWithLifecycle()
    val overview = MeOverviewState(
        cacheBytes = cacheBytes,
        cacheMaxMb = cacheMaxMb,
        darkMode = darkMode,
        themeMode = themeMode,
        stepSec = stepSec,
        subtitlePlaybackMode = subtitlePlaybackMode,
        audioQuality = audioQuality,
        coverDisplayMode = coverDisplayMode,
        randomPlayMode = randomPlayMode,
        loopAfterListEnd = loopAfterListEnd,
        imageFormat = imageFormat,
        homeKeywords = homeKeywords,
    )
    val selectedSection = (selection as? MineLeftSelection.Section)?.section
    SettingSectionLabel("个性化与播放")
    Column(verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1)) {
        listOf(SettingsSection.APPEARANCE, SettingsSection.SETTINGS).forEach { section ->
            SettingsNavItem(
                section = section,
                selected = selectedSection == section,
                compact = compact,
                onClick = { onOpenDestination(MineLeftDestination.Section(section)) },
                subtitle = meSectionSubtitle(section, overview),
            )
        }
    }
    SettingSectionLabel("空间与其他")
    Column(verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1)) {
        listOf(SettingsSection.STORAGE, SettingsSection.GENERAL, SettingsSection.ABOUT).forEach { section ->
            SettingsNavItem(
                section = section,
                selected = selectedSection == section,
                compact = compact,
                onClick = { onOpenDestination(MineLeftDestination.Section(section)) },
                subtitle = meSectionSubtitle(section, overview),
            )
        }
    }
}

/** 底部登录/退出卡叶子：随整块单滚动置底（Q3）；仅订阅 session，已登录点卡只弹退出确认（#7）。 */
@Composable
private fun MinePanelAccountCardLeaf(
    viewModel: MeViewModel,
    compact: Boolean,
    onOpenDestination: (MineLeftDestination) -> Unit,
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    MeAccountCard(
        session = session,
        onOpenLogin = { onOpenDestination(MineLeftDestination.Login) },
        onOpenLogout = { viewModel.showLogoutConfirm = true },
        compact = compact,
    )
}
