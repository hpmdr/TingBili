package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import cn.debubu.tingbili.core.data.update.UpdateChecker
import cn.debubu.tingbili.core.ui.BaseMiniPlayerClearance
import cn.debubu.tingbili.core.ui.LocalMiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.DarkModeToggleButton
import cn.debubu.tingbili.core.ui.component.LocalSheetOverlayCount
import cn.debubu.tingbili.core.ui.component.UpdateAvailableDialog
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.util.openUrlInBrowser
import cn.debubu.tingbili.feature.mine.GeneralSettingsViewModel
import cn.debubu.tingbili.feature.mine.HomeKeywordsDiscardTarget
import cn.debubu.tingbili.feature.mine.resolveSettingsWorkspaceSplit
import kotlinx.coroutines.launch

/**
 * 全设备唯一主壳：按窗口宽度尺寸类选择底栏（Compact）或左侧收起导航轨（Medium+）。
 *
 * 关键约束：`NavigationSuiteScaffold` 与 `AppRootNavHost` 在全进程只有这一个调用点。
 * 以前手机走 `MainActivity` 里的 `Scaffold`、宽屏走本文件 `NavigationSuiteScaffold`，
 * 两处 `NavHost` 跨 600dp（如手机横竖屏）切换时会重建整棵导航树，导致目的地
 * `rememberSaveable` 状态丢失、列表回首页、转场动画跳过。单壳单调用点后壳层随窗口
 * 重组只改导航形态，导航栈与页面组合状态保持连续。
 */
@Composable
fun MainTabsScaffold(
    navController: NavHostController,
    pagerState: PagerState,
    // 尺寸类决策单点在壳根部（rememberAppWindowLayout），这里只接收结果不重算
    layoutType: NavigationSuiteType,
    viewModel: MainViewModel = hiltViewModel(),
    /** 上报壳层内容区实测像素尺寸（扣掉导航轨/安全区后），用于按内容宽重算页面分栏策略。 */
    onContentSizeChanged: (IntSize) -> Unit = {},
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val destination = navBackStackEntry?.destination
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage
    val window = LocalWindowLayout.current
    // T7 轨恒在：宽屏「我的」域内（含设置子页/登录/B站列表/D2 详情）导航轨恒显、「我的」恒亮；
    // 判定复用 SettingsSplitPolicy 单点（域成员）+ resolveSettingsWorkspaceSplit（宽屏三区成立），
    // 单栏压栈页无栏总则不变（split 不成立时此项恒假）。
    val inMineDomainSibling = destination != null &&
        settingsRouteObjectOf(destination) != null &&
        !isMainTabDestination(destination)
    val mineDomainRail = inMineDomainSibling &&
        resolveSettingsWorkspaceSplit(window)
    val isHomeSelected = currentPage == 0 && !mineDomainRail
    val isFavoritesSelected = currentPage == 1 && !mineDomainRail
    val isHistorySelected = currentPage == 2 && !mineDomainRail
    val isMeSelected = currentPage == 3 || mineDomainRail
    // M3 默认配色：选中指示块为 secondaryContainer 胶囊
    val itemColors = NavigationSuiteDefaults.itemColors()
    // 推荐 tab 双击回顶（item{} 是 DSL 非组合作用域，helper 必须在外层调）
    val homeTabClick = rememberHomeTabClick(pagerState, viewModel)

    val miniPlayerVisibility = rememberMiniPlayerVisibility()
    // 壳常驻、NavHost 调用点唯一：在 tab 与独立页之间导航时不重建，转场动画才跑得起来
    val inTabs = isMainTabDestination(destination)
    // 用户裁决 Q1/Q10/Q11：Expanded 档全站常显轨，仅 PlayerRoute 例外；M/S 维持现行显隐
    val railPinned = resolveRailPinned(window, isPlayerDestination = isPlayerDestination(destination))
    val showSuite = inTabs || mineDomainRail || railPinned
    // #16 我的域点其他页签：先退栈到 MainTabs 再切 pager（sibling 栈顶时滚 pager 无效），
    // 我的域条目随之销毁（Q7）；#15/Q8 轨上点「我的」在我的域内自指无反应。
    // Expanded 档二级/详情页（非 tabs）点页签：先 pop 回 MainTabs 再切页，栈底无 MainTabs 时 navigate 兜底。
    // onTabClick 与其无守卫执行体 executeRailTabSwitch 一并下移至本组合末尾的 rememberSaveable
    // 之后定义（见下方）：推荐词条目 VM 的条件取实例须避开上方 saveable 槽位序列。
    // 除全屏播放页/登录页外，二级页也常驻 mini；
    // 有播放页垫底的二级页不显示（掐掉“播放页→二级页→迷你条→播放页”的成环入口）。
    val onPlayerOrLogin = destination?.hierarchy?.any {
        it.hasRoute<PlayerRoute>() || it.hasRoute<LoginRoute>()
    } == true
    val playerBelowTop = remember(navBackStackEntry) {
        !onPlayerOrLogin && navController.hasPlayerInBackStack()
    }
    val showMiniPlayer = !onPlayerOrLogin && !playerBelowTop

    // 横屏贴边坨状态 hoist 到壳根（仅位置比例+展开态，禁在此 collect 播放进度——叶子自订）：
    // rememberSaveable 会话内记忆（旋转/折叠按比例恢复），不落 DataStore/Room（冷启动回默认位）。
    // 条件卸载（showMiniPlayer 假）不丢状态；切页签/切 destination 自动收坨（位置不变）。
    var blobFractionY by rememberSaveable { mutableFloatStateOf(LANDSCAPE_BLOB_DEFAULT_FRACTION_Y) }
    var blobExpanded by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(destination, currentPage) { blobExpanded = false }
    // 页内模态浮层计数共享实例：SheetOverlayHost 组合时增、dispose 减，坨叶子据此禁交互
    val sheetOverlayCounter = remember { mutableIntStateOf(0) }

    // mini 条避让高度：基准随 fontScale 放大，同时取 mini 条实测高度（大字体换行更准）。
    // 竖屏底栏分支原公式原样不动；轨形态贴边坨无布局预留，clearance 归 0
    // （SettingsSplitShell 容器 padding 自动归零，无曲目时不再多垫 ≥76dp——预期行为变化）。
    var miniBarHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val baseClearance = BaseMiniPlayerClearance * maxOf(1f, density.fontScale)
    val measuredClearance = with(density) { miniBarHeightPx.toDp() }
    val miniPlayerClearance =
        if (layoutType == NavigationSuiteType.NavigationBar) maxOf(baseClearance, measuredClearance) else 0.dp
    val onMiniBarHeightChanged: (Int) -> Unit = { miniBarHeightPx = it }

    // 首页推荐词页条目作用域 VM（仅当栈顶为 HomeKeywordsRoute 时取同一实例，同 AppRootNavHost
    // 的 currentEntry + hiltViewModel 先例）：供轨签守卫在点击回调里同步读 dirty 并置页内
    // 同一确认框（L-06 剩余绕过）。只取实例引用、不读其状态，壳顶层不订阅草稿流；
    // 条件取实例放在上方全部 rememberSaveable 之后，避免插入 saveable 槽位序列中间。
    val currentScaffoldEntry = navBackStackEntry
    val homeKeywordsViewModel: GeneralSettingsViewModel? =
        if (currentScaffoldEntry != null && currentScaffoldEntry.destination.hasRoute<HomeKeywordsRoute>()) {
            hiltViewModel<GeneralSettingsViewModel>(currentScaffoldEntry)
        } else {
            null
        }

    // 无守卫执行体（确认丢弃后经 AppRootNavHost.onRailTabSwitchConfirmed 回到这里，完整重演
    // 「先 pop 回 MainTabs 再切 pager」两步）：内部重算动作（mineDomainRail/inTabs 取本组合
    // 的最新值），随后委托 executeRailTabDestination 单点执行。不经守卫，故确认路径无
    // 二次拦截、无递归（discard 后 dirty=false 也不依赖其放行）。首页双击回顶的计时实例
    // 仍是上方 rememberHomeTabClick 那一份，不另起实例拆分双击窗口状态。
    val executeRailTabSwitch: (Int) -> Unit = { page ->
        executeRailTabDestination(
            navController = navController,
            action = resolveRailTabAction(
                page = page,
                mineDomainRail = mineDomainRail,
                inTabs = inTabs,
                mainTabsInBackStack = navController.hasMainTabsInBackStack(),
            ),
            page = page,
            onHomeTabClick = homeTabClick,
            scrollToPage = { targetPage -> scope.launch { pagerState.scrollToPage(targetPage) } },
        )
    }

    // 轨/底栏页签点击守卫（L-06 剩余绕过）：动作会离开并销毁推荐词条目（PopToTabs/
    // NavigateTabs，见 shouldInterceptRailTabForHomeKeywords）且条目 VM dirty 时，先置
    // Tab(page) 待确认目标并返回（不 pop、不切页）；取消留页、确认后页内先 discard 再经
    // 上方执行体完整重演。Ignore（我的域点「我的」自指 no-op）与 SwitchPage（已在 MainTabs
    // 内、推荐词页不可能同栈顶）不拦截、原样放行；clean 同样直达执行体。
    val onTabClick: (Int) -> Unit = { page ->
        val action = resolveRailTabAction(
            page = page,
            mineDomainRail = mineDomainRail,
            inTabs = inTabs,
            mainTabsInBackStack = navController.hasMainTabsInBackStack(),
        )
        val intercepted = shouldInterceptRailTabForHomeKeywords(action) &&
            requestDiscardConfirmIfHomeKeywordsDirty(
                homeKeywordsViewModel,
                HomeKeywordsDiscardTarget.Tab(page),
            )
        if (!intercepted) {
            executeRailTabSwitch(page)
        }
    }

    // 宽屏导航轨会自己避让起始侧挖孔/系统栏；内容区只需补上结束侧与底部安全区。
    // NavigationSuiteScaffold 会把导航条/轨自身占用的 insets 从 content 的查询里消费掉，
    // 所以这里在手机底栏 Tab 页底部为 0（上面已经让出底栏），二级页/横屏则拿到有效安全区。
    val shellInsets = WindowInsets.systemBars
        .union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

    CompositionLocalProvider(
        LocalMiniPlayerClearance provides miniPlayerClearance,
        LocalSheetOverlayCount provides sheetOverlayCounter,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        NavigationSuiteScaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(miniPlayerVisibility.connection),
        navigationSuiteItems = {
            if (showSuite) {
                item(
                    selected = isHomeSelected,
                    onClick = { onTabClick(0) },
                    icon = {
                        Icon(
                            imageVector = if (isHomeSelected) Icons.AutoMirrored.Filled.ManageSearch else Icons.AutoMirrored.Outlined.ManageSearch,
                            contentDescription = null
                        )
                    },
                    colors = itemColors,
                    label = { Text("搜索") }
                )
                item(
                    selected = isFavoritesSelected,
                    onClick = { onTabClick(1) },
                    icon = {
                        Icon(
                            imageVector = if (isFavoritesSelected) Icons.AutoMirrored.Filled.List else Icons.AutoMirrored.Outlined.List,
                            contentDescription = null
                        )
                    },
                    colors = itemColors,
                    label = { Text("收藏") }
                )
                item(
                    selected = isHistorySelected,
                    onClick = { onTabClick(2) },
                    icon = {
                        Icon(
                            imageVector = if (isHistorySelected) Icons.Filled.History else Icons.Outlined.History,
                            contentDescription = null
                        )
                    },
                    colors = itemColors,
                    label = { Text("历史") }
                )
                item(
                    selected = isMeSelected,
                    onClick = { onTabClick(3) },
                    icon = {
                        Icon(
                            imageVector = if (isMeSelected) Icons.Filled.Person else Icons.Outlined.Person,
                            contentDescription = null
                        )
                    },
                    colors = itemColors,
                    label = { Text("我的") }
                )
            }
        },
        layoutType = if (showSuite) layoutType else NavigationSuiteType.None,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(shellInsets)
                .onSizeChanged(onContentSizeChanged)
        ) {
            AppRootNavHost(
                navController = navController,
                pagerState = pagerState,
                mainViewModel = viewModel,
                onRailTabSwitchConfirmed = executeRailTabSwitch,
                modifier = Modifier.fillMaxSize(),
            )
            // 悬浮 mini：盖在列表上、不占位，列表从它后面（坨足迹外直达）滚过。
            // 手机底栏模式铺满宽度贴底栏上沿；宽屏轨模式右缘贴边坨（E1）。
            if (showMiniPlayer) {
                when (layoutType) {
                    NavigationSuiteType.NavigationBar -> MiniPlayerOverlay(
                        navController = navController,
                        visibility = miniPlayerVisibility,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        onBarHeightPxChanged = onMiniBarHeightChanged,
                    )
                    // 轨形态（Medium+）：贴边坨（内容 Box 内 NavHost 的兄弟节点，足迹外滚动直达右栏）。
                    // 位置/展开态已 hoist 到壳根；onBarHeightPxChanged 不再需要（轨形态 clearance 归 0，
                    // 竖屏分支仍走 MiniPlayerOverlay 原路径逐字节不变）。
                    else -> LandscapeMiniPlayer(
                        viewModel = viewModel,
                        navController = navController,
                        fractionY = blobFractionY,
                        onFractionYChange = { blobFractionY = it },
                        expanded = blobExpanded,
                        onExpandedChange = { blobExpanded = it },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
        // 轨底明暗钮（用户决议 O2）：锁定版 NavigationSuiteScaffold(1.5.0) 无 header/footer 槽
        // （签名仅 navigationSuiteItems/layoutType/colors/content），故不重写 Scaffold 导航行为，
        // 在轨列底部以独立覆盖叶子放钮——四签居中布局、shellInsets 一次消费与 mini 避让口径全部不动。
        // 钮随轨存废：轨形态且轨在场（showSuite）时全页签恒显；轨隐藏的压栈全幅页随轨消失（Q-H9）。
        // 竖屏底栏形态恒不渲染（竖屏「我的」头钮原位不动，两套落位同一偏好源、状态同步）；
        // 矮窗下叶子内门控隐藏（见 shouldShowRailDarkToggle），407dp 横屏正常显示。
        if (showSuite && layoutType == NavigationSuiteType.NavigationRail) {
            RailDarkToggleLeaf(
                viewModel = viewModel,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .width(NAV_RAIL_WIDTH)
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Start))
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp),
            )
        }
    }
    }
}

/** 收起导航轨宽（与 `rememberMainNavigationSuiteType` 的 Medium+ 轨形态同源，轨底钮热区居中其上）。 */
internal val NAV_RAIL_WIDTH = 80.dp

/**
 * 导航轨底明暗钮叶子：只读叶子级 `LocalDarkTheme`/`LocalWindowLayout`/`LocalDensity.fontScale`
 * （壳顶层不收集偏好流，订阅纪律）；矮窗门控 [shouldShowRailDarkToggle] 不满足时不组合
 *（零占位、零高度，不挤压四签居中组）。点击走 `MainViewModel.toggleDarkMode` 写同一
 * `PreferencesRepository.darkMode` 源（与竖屏头钮同口径），图标-only、48dp 热区/34dp 视觉圆。
 */
@Composable
private fun RailDarkToggleLeaf(viewModel: MainViewModel, modifier: Modifier = Modifier) {
    val windowHeight = LocalWindowLayout.current.heightDp
    val fontScale = LocalDensity.current.fontScale
    if (!shouldShowRailDarkToggle(windowHeight, fontScale)) return
    val darkTheme = LocalDarkTheme.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        DarkModeToggleButton(darkTheme = darkTheme, onClick = { viewModel.toggleDarkMode(darkTheme) })
    }
}

/**
 * 启动自动检查弹窗槽：订阅下沉到本组件（pendingUpdate 平时为 null 不重组），
 * 壳体（含 NavHost）不跟随失效——高频/低频状态都不许在壳顶层订阅（F4a）。
 *
 * 调用点在 MainActivity 的 AdaptiveMainScaffold 外层 Box：手机壳与平板壳共用同一个槽
 * （原先只在平板壳里挂了，窄屏手机检查到新版也没人渲染）。
 */
@Composable
fun UpdatePromptSlot(viewModel: MainViewModel) {
    val prompt by viewModel.pendingUpdate.collectAsStateWithLifecycle()
    val cur = prompt ?: return
    val context = LocalContext.current
    UpdateAvailableDialog(
        tag = cur.tag,
        body = cur.body,
        onSkipRelease = { viewModel.skipUpdate() },
        onDismiss = { viewModel.dismissUpdate() },
        onDownload = {
            viewModel.dismissUpdate()
            openUrlInBrowser(context, cur.apkUrl ?: UpdateChecker.RELEASES_PAGE)
        },
    )
}

