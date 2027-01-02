package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.feature.mine.GeneralSettingsViewModel
import cn.debubu.tingbili.feature.mine.HomeKeywordsDiscardTarget
import cn.debubu.tingbili.feature.mine.MeViewModel
import cn.debubu.tingbili.feature.mine.MineLeftDestination
import cn.debubu.tingbili.feature.mine.MineLeftSelection
import cn.debubu.tingbili.feature.mine.SettingsSplitShellHost
import cn.debubu.tingbili.feature.mine.resolveSettingsWorkspaceSplit
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import cn.debubu.tingbili.feature.player.PlayerViewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import cn.debubu.tingbili.feature.detail.CommentRepliesScreen
import cn.debubu.tingbili.feature.detail.CommentScreen
import cn.debubu.tingbili.feature.detail.DetailScreen
import cn.debubu.tingbili.feature.mine.LoginScreen
import cn.debubu.tingbili.feature.history.HistoryScreen
import cn.debubu.tingbili.feature.home.HomeScreen
import cn.debubu.tingbili.feature.space.SpaceScreen
import cn.debubu.tingbili.feature.player.PlayerScreen
import cn.debubu.tingbili.feature.favorites.FavoriteFolderScreen
import cn.debubu.tingbili.feature.mine.AboutScreen
import cn.debubu.tingbili.feature.mine.AppearanceScreen
import cn.debubu.tingbili.feature.mine.BackupScreen
import cn.debubu.tingbili.feature.mine.AudioDecodersScreen
import cn.debubu.tingbili.feature.mine.CoverSettingsScreen
import cn.debubu.tingbili.feature.mine.GeneralSettingsScreen
import cn.debubu.tingbili.feature.mine.HomeKeywordsScreen
import cn.debubu.tingbili.feature.mine.ImageFormatScreen
import cn.debubu.tingbili.feature.favorites.BiliFavDetailScreen
import cn.debubu.tingbili.feature.favorites.BiliFavoritesScreen
import cn.debubu.tingbili.feature.favorites.BiliToviewScreen
import cn.debubu.tingbili.feature.mine.BiliHistoryScreen
import cn.debubu.tingbili.feature.mine.MeScreen
import cn.debubu.tingbili.feature.mine.StorageSettingsScreen
import cn.debubu.tingbili.feature.mine.SubtitleSettingsScreen
import cn.debubu.tingbili.feature.mine.QualityScreen
import cn.debubu.tingbili.feature.mine.SettingsScreen
import cn.debubu.tingbili.feature.mine.SettingsSection
import cn.debubu.tingbili.feature.mine.ShuffleRepeatSettingsScreen

@Composable
fun AppRootNavHost(
    navController: NavHostController,
    /** 4 Tab 的分页状态：与底栏共享，冷启动首 Tab 由调用方的 initialPage 决定 */
    pagerState: PagerState,
    modifier: Modifier = Modifier,
    mainViewModel: MainViewModel = hiltViewModel(),
    /**
     * 首页推荐词页确认丢弃后的轨签执行体（由 MainTabsScaffold 下发其无守卫半段：先 pop 回
     * MainTabs 再切 pager，含首页双击回顶实例）：页内确认 Tab 目标时直达本回调执行完整两步，
     * 不再过轨签守卫，无二次拦截/递归。默认空实现仅供无壳调用方兜底。
     */
    onRailTabSwitchConfirmed: (Int) -> Unit = {},
) {
    // 设置域常驻分栏壳判定（纯函数单点，见 SettingsSplitPolicy）：仅我的域子路由（设置/登录/B站三列表/
    // 收藏夹详情）时 NavHost 整体嵌进壳右 pane、左栏只组合一次；MainTabsRoute 恒 Hidden——四 Tab pager
    // 全程全幅等宽，Expanded 下「我的」三区由页 3（MeScreen）自身渲染，绝不由 pager 拖动中间值切壳换父
    // （2026-12-30 结构修复裁决，见 MINE_LANDSCAPE_SWITCH_REDESIGN.md §14）。
    val backStackEntry by navController.currentBackStackEntryAsState()
    val shellSelection = resolveSettingsShellSelection(
        route = backStackEntry?.destination?.let { settingsRouteObjectOf(it) },
    )
    val embeddedSplit = shellSelection !is SettingsShellSelection.Hidden &&
        resolveSettingsWorkspaceSplit(LocalWindowLayout.current)
    // 左面板滚动状态上提至壳分支之上（saveable）：切页签离开「我的」域（壳卸载）回来仍保留左栏滚动位
    // （§5；区别于 Q7 右栏主级页回顶销毁——保留的是左面板滚动，不是右栏页面）。
    val mineLeftScrollState = androidx.compose.runtime.saveable.rememberSaveable(
        saver = androidx.compose.foundation.ScrollState.Saver,
    ) { androidx.compose.foundation.ScrollState(0) }
    // 竖屏「我的」单列页滚动状态同样上提至 NavHost 之外（saveable）：与左面板滚动同层，进出我的域
    // 子路由（如关于页）后返回位置保持，不依赖 pager 页内 rememberSaveable 的恢复时点。
    val mineSingleColumnScrollState = rememberSaveable(
        saver = androidx.compose.foundation.ScrollState.Saver,
    ) { androidx.compose.foundation.ScrollState(0) }
    // 单列用户滚动偏移（独立于 ScrollState.value）：竖屏离开 Tab 页时底栏隐藏会临时抬高视口，
    // ScrollState.maxValue 缩小会把 value clamp 掉；由 PreserveScrollOffset 在返回后按此偏移还原。
    val mineSingleColumnScrollOffset = rememberSaveable { mutableIntStateOf(0) }
    // Tab 页 saveable 状态持有器上提到 NavHost 之外（AppRootNavHost 常驻）：HorizontalPager 自带
    // saveable holder 在「已滑出组合的页」上只存内存态，MainTabsRoute 离开 NavHost 组合（进我的域子路由）
    // 时嵌套保存丢失 → 页 1 收藏网格等回顶；上提后页 1..3 的 rememberSaveable（含 LazyGridState）
    // 在进出子路由/切页签后均保持（见 MainTabsPager 页包装与 ADAPTIVE_REFLOW_PLAN §9 2026-12-31 条目）。
    val tabsPageStateHolder = rememberSaveableStateHolder()
    // 首页推荐词页条目作用域 VM（仅当栈顶为 HomeKeywordsRoute 时取同一实例）：供下方壳层
    // 左栏/分类拦截在点击回调里同步读 dirty 并置同一确认框（L-06 P1）。取法同 meViewModel
    // 的 MainTabs 条目作用域先例（当前条目即页面条目，与页内 hiltViewModel() 同一实例）；
    // 非推荐词页为 null、拦截不触发。这里只取实例引用、不读其状态，壳顶层不订阅草稿流。
    val currentEntry = backStackEntry
    val homeKeywordsViewModel: GeneralSettingsViewModel? =
        if (currentEntry != null && currentEntry.destination.hasRoute<HomeKeywordsRoute>()) {
            hiltViewModel<GeneralSettingsViewModel>(currentEntry)
        } else {
            null
        }
    // 壳层统一拦截（L-06 P1）：常驻左栏与分类入口离开推荐词页前，dirty 先经条目 VM 置
    // 待确认目标（复用页内同一确认框），取消留页不导航、确认（页内先显式丢弃草稿）后
    // 回到同一有守卫入口执行首次目标；clean/保存后直达。栈操作本身（下面两函数）不变。
    val onOpenLeftDestinationGuarded: (MineLeftDestination) -> Unit = { dest ->
        if (!requestDiscardConfirmIfHomeKeywordsDirty(
                homeKeywordsViewModel,
                HomeKeywordsDiscardTarget.LeftDestination(dest),
            )
        ) {
            openLeftDestinationEmbedded(navController, dest)
        }
    }
    // 双栏嵌入态切分类走原地替换（见 openSettingsSectionEmbedded）；单栏保持现压栈语义。
    val onOpenSectionDynamic: (SettingsSection) -> Unit = { section ->
        if (!requestDiscardConfirmIfHomeKeywordsDirty(
                homeKeywordsViewModel,
                HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Section(section)),
            )
        ) {
            if (embeddedSplit) {
                openSettingsSectionEmbedded(navController, section)
            } else {
                openSettingsSection(navController, section)
            }
        }
    }
    // 登录入口与左栏目的地同守卫（B 站页内未登录登录跳转经此；推荐词页在栈顶时其 VM 才非 null）。
    val onLoginGuarded: () -> Unit = {
        if (!requestDiscardConfirmIfHomeKeywordsDirty(
                homeKeywordsViewModel,
                HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
            )
        ) {
            openLoginDynamic(navController, embeddedSplit)
        }
    }

    val navHostContent: @Composable () -> Unit = {
    NavHost(
        navController = navController,
        startDestination = MainTabsRoute,
        modifier = Modifier.fillMaxSize(),
        enterTransition = SharedAxisXEnter,
        exitTransition = SharedAxisXExit,
        popEnterTransition = SharedAxisXPopEnter,
        popExitTransition = SharedAxisXPopExit,
        predictivePopEnterTransition = PredictiveSharedAxisXPopEnter,
        predictivePopExitTransition = PredictiveSharedAxisXPopExit,
    ) {
        // 主页 Tab 容器（带底栏，见 MainTabsScaffold）
        // 主页 4 Tab：单个 destination + 横向分页（底栏点击与左右滑都在 pager 内）
        composable<MainTabsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            // 通知点击直达播放页（P1）：在 Tab 容器内部消费事件，此时导航图必然已挂好。
            // 事件放 VM 里而不是当参数传：destination lambda 会捕获旧布尔值（实测「冷启动能跳、热启动不跳」）。
            val openPlayer by mainViewModel.openPlayerRequest.collectAsStateWithLifecycle()
            LaunchedEffect(openPlayer) {
                if (openPlayer) {
                    mainViewModel.consumeOpenPlayer()
                    navController.navigateToPlayer()
                }
            }
            MainTabsPager(
                navController = navController,
                mainViewModel = mainViewModel,
                pagerState = pagerState,
                pageStateHolder = tabsPageStateHolder,
                leftScrollState = mineLeftScrollState,
                singleColumnScrollState = mineSingleColumnScrollState,
                singleColumnScrollOffset = mineSingleColumnScrollOffset,
                onOpenLeftDestination = onOpenLeftDestinationGuarded,
            )
        }
        // 登录：单栏独立全屏页；宽屏入三区右面板（D1，Q5/T4，嵌入分支在 LoginScreen 内）。
        composable<LoginRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onSuccess = { navController.popBackStack() },
            )
        }
        // 独立全屏页：无底栏（「我的」的二级页）
        composable<AppearanceRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            AppearanceScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<SettingsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAudioDecoders = { navController.navigate(AudioDecodersRoute) },
                onOpenQuality = { navController.navigate(QualityRoute) },
                onOpenCoverSettings = { navController.navigate(CoverSettingsRoute) },
                onOpenSubtitleSettings = { navController.navigate(SubtitleSettingsRoute) },
                onOpenShuffleRepeat = { navController.navigate(ShuffleRepeatSettingsRoute) },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<QualityRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            QualityScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<CoverSettingsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            CoverSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<SubtitleSettingsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            SubtitleSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<ShuffleRepeatSettingsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            ShuffleRepeatSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<StorageRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            StorageSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<GeneralRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            GeneralSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenBackup = { navController.navigate(BackupRoute) },
                onOpenImageFormat = { navController.navigate(ImageFormatRoute) },
                onOpenHomeKeywords = { navController.navigate(HomeKeywordsRoute) },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<ImageFormatRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            ImageFormatScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<HomeKeywordsRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            HomeKeywordsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
                onOpenLeftDestination = onOpenLeftDestinationGuarded,
                onOpenTab = onRailTabSwitchConfirmed,
            )
        }
        composable<AboutRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<BackupRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            BackupScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<AudioDecodersRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            AudioDecodersScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = onOpenSectionDynamic,
            )
        }
        composable<BiliFavoritesRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            ImageFormatScope(mainViewModel) {
                BiliFavoritesScreen(
                    onBack = { navController.popBackStack() },
                    onFolderClick = { id, title -> navController.navigate(BiliFavDetailRoute(id, title)) },
                    // 宽屏嵌入：稍后再看/登录走左面板主级替换（栈不增长，#3/#13）；单栏普通压栈。
                    onToviewClick = {
                        if (embeddedSplit) {
                            onOpenLeftDestinationGuarded(MineLeftDestination.BiliToview)
                        } else {
                            navController.navigate(BiliToviewRoute)
                        }
                    },
                    onLogin = onLoginGuarded,
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                )
            }
        }
        composable<BiliFavDetailRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) { entry ->
            val args = entry.toRoute<BiliFavDetailRoute>()
            ImageFormatScope(mainViewModel) {
                BiliFavDetailScreen(
                    mediaId = args.mediaId,
                    title = args.title,
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = onLoginGuarded,
                    onToviewClick = {
                        if (embeddedSplit) {
                            onOpenLeftDestinationGuarded(MineLeftDestination.BiliToview)
                        } else {
                            navController.navigate(BiliToviewRoute)
                        }
                    },
                )
            }
        }
        composable<BiliHistoryRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            ImageFormatScope(mainViewModel) {
                BiliHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = onLoginGuarded,
                )
            }
        }
        composable<BiliToviewRoute>(
            enterTransition = SettingsPaneEnter,
            exitTransition = SettingsPaneExit,
            popEnterTransition = SettingsPanePopEnter,
            popExitTransition = SettingsPanePopExit,
        ) {
            ImageFormatScope(mainViewModel) {
                BiliToviewScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = onLoginGuarded,
                )
            }
        }
        composable<VideoDetailRoute> {
            ImageFormatScope(mainViewModel) {
                DetailScreen(
                    onBack = { navController.popBackStack() },
                    onPlayNavigate = { navController.navigateToPlayer() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onUpClick = { mid -> navController.navigate(UpSpaceRoute(mid)) },
                    onCommentsClick = { target ->
                        navController.navigate(
                            VideoCommentsRoute(
                                bvid = target.bvid,
                                aid = target.aid,
                                title = target.title,
                                upMid = target.upMid,
                            )
                        )
                    },
                )
            }
        }
        composable<VideoCommentsRoute> {
            ImageFormatScope(mainViewModel) {
                CommentScreen(
                    onBack = { navController.popBackStack() },
                    onOpenReplies = { aid, title, upMid, root ->
                        if (aid > 0L && root.rpid > 0L) {
                            navController.navigate(
                                VideoCommentRepliesRoute(
                                    aid = aid,
                                    root = root.rpid,
                                    title = title,
                                    upMid = upMid,
                                )
                            )
                        }
                    },
                )
            }
        }
        composable<VideoCommentRepliesRoute> {
            ImageFormatScope(mainViewModel) {
                CommentRepliesScreen(onBack = { navController.popBackStack() })
            }
        }
        composable<UpSpaceRoute> {
            ImageFormatScope(mainViewModel) {
                SpaceScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) }
                )
            }
        }
        composable<FavoriteFolderRoute> {
            ImageFormatScope(mainViewModel) {
                FavoriteFolderScreen(
                    onBack = { navController.popBackStack() },
                    onPlayNavigate = { navController.navigateToPlayer() },
                )
            }
        }
        composable<PlayerRoute>(
            enterTransition = PlayerEnter,
            exitTransition = PlayerExit,
            popEnterTransition = PlayerPopEnter,
            popExitTransition = PlayerPopExit,
        ) { backStackEntry ->
            // 播放页 VM 挂到 Tabs 容器条目上：播着的时候退多少次、进多少次都是同一个 VM，
            // 状态（进度/歌词/字幕选择）不断，uiState 也不重建。Tabs 条目与应用前台同寿，
            // 进程起来它就在，退出应用才销毁；空闲时 VM 只剩轻量流，无实质占用。
            val tabsEntry = remember(backStackEntry) {
                navController.getBackStackEntry(MainTabsRoute)
            }
            val vm: PlayerViewModel = hiltViewModel(tabsEntry)
            ImageFormatScope(mainViewModel) {
                PlayerScreen(
                vm = vm,
                onBack = { navController.popBackStack() },
                onLoginClick = { navController.navigate(LoginRoute) { launchSingleTop = true } },
                onDetailClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                onUpClick = { mid -> navController.navigate(UpSpaceRoute(mid)) },
                onSettingsClick = { navController.navigate(SettingsRoute) },
                onSubtitleSettingsClick = { navController.navigate(SubtitleSettingsRoute) },
                onCoverSettingsClick = { navController.navigate(CoverSettingsRoute) },
                onShuffleRepeatSettingsClick = { navController.navigate(ShuffleRepeatSettingsRoute) },
            )
            }
        }
    }
    }

    // NavHost 单一稳定调用点（§14 结构修复）：壳宿主无条件组合，仅由 showShell 控制左面板显隐，
    // 不随 Hidden/壳切换换父——页 3 ↔ 我的域子路由进出不重建 NavHost（saveable/滚动/180ms 转场连续）。
    val shellVisible = shellSelection !is SettingsShellSelection.Hidden
    val tabsEntry = remember(navController, backStackEntry) {
        runCatching { navController.getBackStackEntry(MainTabsRoute) }.getOrNull()
    }
    val showShell = shellVisible && tabsEntry != null
    // MeViewModel 按 MainTabs 条目作用域取实例：与页 3（MeScreen）三区共用同一 VM
    // （退出确认/资料/缓存快照单份），壳左栏与页 3 左面板看到同一状态；无壳时不实例化。
    val meViewModel: MeViewModel? = if (shellVisible && tabsEntry != null) {
        hiltViewModel(tabsEntry)
    } else {
        null
    }
    SettingsSplitShellHost(
        viewModel = meViewModel,
        leftSelection = if (showShell) {
            mineLeftSelectionForRoute(
                backStackEntry?.destination?.let { settingsRouteObjectOf(it) },
            ) ?: MineLeftSelection.None
        } else {
            MineLeftSelection.None
        },
        onOpenLeftDestination = onOpenLeftDestinationGuarded,
        leftScrollState = mineLeftScrollState,
        showShell = showShell,
        modifier = modifier,
    ) {
        navHostContent()
    }
}

// 旧入口 AppNavHost 已删除：4 Tab 改为 HorizontalPager 后，唯一入口是 AppRootNavHost

/**
 * 设置工作区左栏切分类 / 面包屑回父级（A 档手工对齐官方 List-Detail 语义，§2.1 状态图）：
 * - 目标是当前页（或当前页就在该一级分类路由上）→ no-op；
 * - 目标路由已在回退栈中（如二级页点面包屑回一级、点左栏回栈内分类）→
 *   `popBackStack(target, inclusive=false)` 只退到该路由，保留其下工作区根与之前页面；
 * - 目标不在栈中且当前在工作区页 → `popUpTo` 工作区根（栈中第一个工作区条目，含它）后再 navigate，
 *   返回一次回到进入工作区前的页面，不整段循环弹栈、栈深不增；
 * - 从非工作区页进入 → 普通 navigate（launchSingleTop 防重复）；单栏压栈语义不变。
 * 跨形态（旋转/分屏）选中保留：路由栈不变、由外壳按 panePolicy 自动切单/双栏，
 * 冷启动概览页（selected=None）不触发任何导航。不新增路由，复用 [Routes.kt] 既有路由。
 */
internal fun openSettingsSection(navController: NavHostController, section: SettingsSection) {
    val current = navController.currentDestination ?: return
    if (current.matchesSection(section)) return
    val target: Any = section.workspaceRoute()
    // 目标已在栈中（面包屑/左栏回栈内分类）：退到该路由即可，不新压栈。
    // 用公开 API getBackStackEntry(route) 探测（currentBackStack 为 RestrictedApi，lint 不过）。
    if (runCatching { navController.getBackStackEntry(target) }.isSuccess) {
        navController.popBackStack(target, inclusive = false)
        return
    }
    if (current.isSettingsWorkspaceDestination()) {
        // 目标不在栈中：先退到工作区根之下，再压入目标一级路由。
        // 工作区根 = 栈中最靠下的工作区条目：实际栈形至多「一级页 + 其下二级页」或
        // 播放页直推的单个二级页，故按一级路由优先、二级路由兜底逐个探测公开 API。
        val workspaceRoot = WORKSPACE_ROUTES.firstOrNull { route ->
            runCatching { navController.getBackStackEntry(route) }.isSuccess
        }
        if (workspaceRoot != null) {
            navController.popBackStack(workspaceRoot, inclusive = true)
        }
    }
    navController.navigate(target) { launchSingleTop = true }
}

/**
 * 双栏嵌入态左栏切分类（常驻壳）：泛化入口 [openLeftDestinationEmbedded] 的分类别名，签名保留供既有调用点/测试。
 * 目的地只在右面板内替换，左面板在壳外恒定组合、实例/滚动/选中不触碰。
 */
internal fun openSettingsSectionEmbedded(navController: NavHostController, section: SettingsSection) {
    openLeftDestinationEmbedded(navController, MineLeftDestination.Section(section))
}

/**
 * 壳层离开推荐词页的统一拦截判定（L-06 P1）：[viewModel] 非 null 当且仅当栈顶为
 * HomeKeywordsRoute（门控只看当前路由 + 条目 VM 的 dirty 状态，不按设备/方向硬编码）；
 * dirty 时经同一 VM 置待确认目标（页内同一确认框据此弹出）并返回 true，调用方不得继续
 * 导航；clean（含保存后、确认丢弃后）或非推荐词页返回 false 直放行原栈操作。
 * 已在确认中时 VM 内部不覆盖首次目标，连按左栏/系统返回只等用户选择。
 */
internal fun requestDiscardConfirmIfHomeKeywordsDirty(
    viewModel: GeneralSettingsViewModel?,
    target: HomeKeywordsDiscardTarget,
): Boolean {
    if (viewModel == null || !viewModel.hasUnsavedHomeKeywordChanges()) return false
    viewModel.requestDiscardKeywordsConfirm(target)
    return true
}

/** 登录入口分流：宽屏嵌入走左面板主级替换（#13 栈不增长）；单栏普通压栈（launchSingleTop）。 */
internal fun openLoginDynamic(navController: NavHostController, embeddedSplit: Boolean) {
    if (embeddedSplit) {
        openLeftDestinationEmbedded(navController, MineLeftDestination.Login)
    } else {
        navController.navigate(LoginRoute) { launchSingleTop = true }
    }
}

/**
 * 宽屏三区左面板主级目的地统一替换（泛化 openSettingsSectionEmbedded，零新路由）：
 * - 当前页即目标路由 → no-op；
 * - 目标已在回退栈中（如 D2 点父分类行/返回箭头）→ popBackStack 到该路由（保留其下条目）；
 * - 目标不在栈且栈顶属我的域 → popUpTo 我的域根（含它）后压入目标：栈形收敛「Tabs + 目标主级」，
 *   系统返回一次直达 D0；域根探测扩至 Login/B站路由，播放页直推子页无父级时同样以子页为根补建；
 * - 栈顶为 MainTabs（D0）→ 直接压入目标主级；
 * - 其余（域外垫底且无域根）→ 普通压栈，不弹域外条目。
 * 主级页条目被 popUpTo inclusive 销毁、回来重建回顶（Q7，不改压栈模型）。
 */
internal fun openLeftDestinationEmbedded(navController: NavHostController, destination: MineLeftDestination) {
    val current = navController.currentDestination ?: return
    val target: Any = destinationTargetRoute(destination)
    if (current.matchesRouteObject(target)) return
    if (runCatching { navController.getBackStackEntry(target) }.isSuccess) {
        navController.popBackStack(target, inclusive = false)
        return
    }
    val currentRoute = settingsRouteObjectOf(current)
    if (currentRoute == MainTabsRoute) {
        navController.navigate(target) { launchSingleTop = true }
        return
    }
    val domainRoot = MINE_DOMAIN_ROUTES.firstOrNull { route ->
        runCatching { navController.getBackStackEntry(route) }.isSuccess
    }
    if (domainRoot != null) {
        navController.navigate(target) {
            popUpTo(domainRoot) { inclusive = true }
            launchSingleTop = true
        }
    } else if (currentRoute != null) {
        // 栈顶属我的域但无对象型域根可探（如收藏夹详情垫底）：收敛到 MainTabs 之上再压目标。
        navController.navigate(target) {
            popUpTo(MainTabsRoute) { inclusive = false }
            launchSingleTop = true
        }
    } else {
        navController.navigate(target) { launchSingleTop = true }
    }
}

/** 左面板主级目的地 → 既有路由对象（零新路由，§8 复用清单）。 */
private fun destinationTargetRoute(destination: MineLeftDestination): Any = when (destination) {
    is MineLeftDestination.Section -> destination.section.workspaceRoute()
    MineLeftDestination.LocalCache -> StorageRoute
    MineLeftDestination.BiliFavorites -> BiliFavoritesRoute
    MineLeftDestination.BiliHistory -> BiliHistoryRoute
    MineLeftDestination.BiliToview -> BiliToviewRoute
    MineLeftDestination.Login -> LoginRoute
}

/** 当前目的地是否就是目标路由对象本身（同页 no-op 判定）。 */
private fun NavDestination.matchesRouteObject(target: Any): Boolean = when (target) {
    AppearanceRoute -> hasRoute<AppearanceRoute>()
    SettingsRoute -> hasRoute<SettingsRoute>()
    StorageRoute -> hasRoute<StorageRoute>()
    GeneralRoute -> hasRoute<GeneralRoute>()
    AboutRoute -> hasRoute<AboutRoute>()
    LoginRoute -> hasRoute<LoginRoute>()
    BiliFavoritesRoute -> hasRoute<BiliFavoritesRoute>()
    BiliHistoryRoute -> hasRoute<BiliHistoryRoute>()
    BiliToviewRoute -> hasRoute<BiliToviewRoute>()
    else -> false
}

/** 我的域根探测序（popUpTo 用）：一级主级路由优先，其次二级/三级页（播放页直推场景）。 */
private val MINE_DOMAIN_ROUTES: List<Any> = listOf(
    AppearanceRoute,
    SettingsRoute,
    StorageRoute,
    GeneralRoute,
    AboutRoute,
    LoginRoute,
    BiliFavoritesRoute,
    BiliHistoryRoute,
    BiliToviewRoute,
    QualityRoute,
    CoverSettingsRoute,
    SubtitleSettingsRoute,
    ShuffleRepeatSettingsRoute,
    AudioDecodersRoute,
    ImageFormatRoute,
    HomeKeywordsRoute,
    BackupRoute,
)

/** 工作区全部路由（探测工作区根用）：一级分类优先，其次二级/三级页（播放页直推场景）。 */
private val WORKSPACE_ROUTES: List<Any> = listOf(
    AppearanceRoute,
    SettingsRoute,
    StorageRoute,
    GeneralRoute,
    AboutRoute,
    QualityRoute,
    CoverSettingsRoute,
    SubtitleSettingsRoute,
    ShuffleRepeatSettingsRoute,
    AudioDecodersRoute,
    ImageFormatRoute,
    HomeKeywordsRoute,
    BackupRoute,
)

/** 工作区目的地 → 其路由对象（无参路由直接用类型对象；三级页同理），供 popUpTo 工作区根定位。 */
private fun NavDestination.workspaceRouteObject(): Any? = when {
    hasRoute<AppearanceRoute>() -> AppearanceRoute
    hasRoute<SettingsRoute>() -> SettingsRoute
    hasRoute<StorageRoute>() -> StorageRoute
    hasRoute<GeneralRoute>() -> GeneralRoute
    hasRoute<AboutRoute>() -> AboutRoute
    hasRoute<QualityRoute>() -> QualityRoute
    hasRoute<CoverSettingsRoute>() -> CoverSettingsRoute
    hasRoute<SubtitleSettingsRoute>() -> SubtitleSettingsRoute
    hasRoute<ShuffleRepeatSettingsRoute>() -> ShuffleRepeatSettingsRoute
    hasRoute<AudioDecodersRoute>() -> AudioDecodersRoute
    hasRoute<ImageFormatRoute>() -> ImageFormatRoute
    hasRoute<HomeKeywordsRoute>() -> HomeKeywordsRoute
    hasRoute<BackupRoute>() -> BackupRoute
    else -> null
}

private fun SettingsSection.workspaceRoute(): Any = when (this) {
    SettingsSection.APPEARANCE -> AppearanceRoute
    SettingsSection.SETTINGS -> SettingsRoute
    SettingsSection.STORAGE -> StorageRoute
    SettingsSection.GENERAL -> GeneralRoute
    SettingsSection.ABOUT -> AboutRoute
}

/** 当前页是否就落在该一级分类（用于同分类 no-op；三级页高亮父分类但不视为同页）。 */
private fun NavDestination.matchesSection(section: SettingsSection): Boolean = when (section) {
    SettingsSection.APPEARANCE -> hasRoute<AppearanceRoute>()
    SettingsSection.SETTINGS -> hasRoute<SettingsRoute>()
    SettingsSection.STORAGE -> hasRoute<StorageRoute>()
    SettingsSection.GENERAL -> hasRoute<GeneralRoute>()
    SettingsSection.ABOUT -> hasRoute<AboutRoute>()
}

/** 挂载了 SettingsWorkspace 外壳的设置页（含阶段3 接入的 HomeKeywords/Backup；Login 独立工作流页除外）。 */
private fun NavDestination.isSettingsWorkspaceDestination(): Boolean =
    workspaceRouteObject() != null
