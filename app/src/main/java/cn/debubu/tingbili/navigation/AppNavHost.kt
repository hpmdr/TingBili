package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
) {

    NavHost(
        navController = navController,
        startDestination = MainTabsRoute,
        modifier = modifier,
        enterTransition = SharedAxisXEnter,
        exitTransition = SharedAxisXExit,
        popEnterTransition = SharedAxisXPopEnter,
        popExitTransition = SharedAxisXPopExit,
        predictivePopEnterTransition = PredictiveSharedAxisXPopEnter,
        predictivePopExitTransition = PredictiveSharedAxisXPopExit,
    ) {
        // 主页 Tab 容器（带底栏，见 MainTabsScaffold）
        // 主页 4 Tab：单个 destination + 横向分页（底栏点击与左右滑都在 pager 内）
        composable<MainTabsRoute> {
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
            )
        }
        // 独立全屏页：无底栏（登录）
        composable<LoginRoute> {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onSuccess = { navController.popBackStack() },
            )
        }
        // 独立全屏页：无底栏（「我的」的二级页）
        composable<AppearanceRoute> {
            AppearanceScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenAudioDecoders = { navController.navigate(AudioDecodersRoute) },
                onOpenQuality = { navController.navigate(QualityRoute) },
                onOpenCoverSettings = { navController.navigate(CoverSettingsRoute) },
                onOpenSubtitleSettings = { navController.navigate(SubtitleSettingsRoute) },
                onOpenShuffleRepeat = { navController.navigate(ShuffleRepeatSettingsRoute) },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<QualityRoute> {
            QualityScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<CoverSettingsRoute> {
            CoverSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<SubtitleSettingsRoute> {
            SubtitleSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<ShuffleRepeatSettingsRoute> {
            ShuffleRepeatSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<StorageRoute> {
            StorageSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<GeneralRoute> {
            GeneralSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenBackup = { navController.navigate(BackupRoute) },
                onOpenImageFormat = { navController.navigate(ImageFormatRoute) },
                onOpenHomeKeywords = { navController.navigate(HomeKeywordsRoute) },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<ImageFormatRoute> {
            ImageFormatScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<HomeKeywordsRoute> {
            HomeKeywordsScreen(onBack = { navController.popBackStack() })
        }
        composable<AboutRoute> {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<BackupRoute> {
            BackupScreen(onBack = { navController.popBackStack() })
        }
        composable<AudioDecodersRoute> {
            AudioDecodersScreen(
                onBack = { navController.popBackStack() },
                onOpenSection = { openSettingsSection(navController, it) },
            )
        }
        composable<BiliFavoritesRoute> {
            ImageFormatScope(mainViewModel) {
                BiliFavoritesScreen(
                    onBack = { navController.popBackStack() },
                    onFolderClick = { id, title -> navController.navigate(BiliFavDetailRoute(id, title)) },
                    onToviewClick = { navController.navigate(BiliToviewRoute) },
                    onLogin = { navController.navigate(LoginRoute) { launchSingleTop = true } },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                )
            }
        }
        composable<BiliFavDetailRoute> { entry ->
            val args = entry.toRoute<BiliFavDetailRoute>()
            ImageFormatScope(mainViewModel) {
                BiliFavDetailScreen(
                    mediaId = args.mediaId,
                    title = args.title,
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = { navController.navigate(LoginRoute) { launchSingleTop = true } },
                    onToviewClick = { navController.navigate(BiliToviewRoute) },
                )
            }
        }
        composable<BiliHistoryRoute> {
            ImageFormatScope(mainViewModel) {
                BiliHistoryScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = { navController.navigate(LoginRoute) { launchSingleTop = true } },
                )
            }
        }
        composable<BiliToviewRoute> {
            ImageFormatScope(mainViewModel) {
                BiliToviewScreen(
                    onBack = { navController.popBackStack() },
                    onVideoClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onLogin = { navController.navigate(LoginRoute) { launchSingleTop = true } },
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
                    onBiliClick = { navController.navigate(BiliFavoritesRoute) },
                    onBvClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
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

// 旧入口 AppNavHost 已删除：4 Tab 改为 HorizontalPager 后，唯一入口是 AppRootNavHost

/**
 * 设置工作区左栏切分类（宽窗 L/H 或用户点在左栏）：
 * - 目标是当前页（或当前页就在该一级分类路由上）→ no-op；
 * - 当前正处在任一设置工作区页 → 先弹出**整段连续的工作区回退栈**（含三级页/上一分类页）再压入目标一级路由，
 *   返回键仍一次回到进入工作区前的页面（Me/Player），不会越堆越深或退回旧分类页；
 * - 从非工作区页进入 → 普通 navigate（launchSingleTop 防重复）。
 * 不新增路由，复用 [Routes.kt] 既有二级/三级路由。
 */
internal fun openSettingsSection(navController: NavHostController, section: SettingsSection) {
    val current = navController.currentDestination ?: return
    if (current.matchesSection(section)) return
    val target: Any = section.workspaceRoute()
    if (current.isSettingsWorkspaceDestination()) {
        // 工作区页总是连续压在回退栈栈顶（Me/Player 之上）；整段弹出后再进入目标分类
        while (true) {
            val top = navController.currentDestination ?: break
            if (!top.isSettingsWorkspaceDestination()) break
            if (!navController.popBackStack()) break
        }
    }
    navController.navigate(target) { launchSingleTop = true }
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

/** 挂载了 SettingsWorkspace 外壳的 11 个设置页（Backup/HomeKeywords 尚未接入，见 ADAPTIVE_REFLOW_PLAN R2a）。 */
private fun NavDestination.isSettingsWorkspaceDestination(): Boolean =
    hasRoute<AppearanceRoute>() ||
        hasRoute<SettingsRoute>() ||
        hasRoute<StorageRoute>() ||
        hasRoute<GeneralRoute>() ||
        hasRoute<AboutRoute>() ||
        hasRoute<QualityRoute>() ||
        hasRoute<CoverSettingsRoute>() ||
        hasRoute<SubtitleSettingsRoute>() ||
        hasRoute<ShuffleRepeatSettingsRoute>() ||
        hasRoute<AudioDecodersRoute>() ||
        hasRoute<ImageFormatRoute>()
