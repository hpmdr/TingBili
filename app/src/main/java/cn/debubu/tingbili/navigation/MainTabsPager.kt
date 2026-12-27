package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import cn.debubu.tingbili.feature.history.HistoryScreen
import cn.debubu.tingbili.feature.home.HomeScreen
import cn.debubu.tingbili.feature.mine.MeScreen
import cn.debubu.tingbili.feature.favorites.FavoritesScreen

/**
 * 主页 4 个 Tab 的唯一容器：横向分页，跟手左右滑切换（微信式）。
 *
 * - 底栏不在 pager 内，滑动只动内容区；
 * - 点击底栏用 scrollToPage（瞬时，符合 M3“同层级视图不做转场动画”），
 *   手势拖动才产生横移动画；
 * - 相邻页常驻（beyondViewportPageCount=1），来回滑不重建；
 *   更远的页销毁后由各页的 rememberSaveable 恢复滚动位置。
 */
@Composable
fun MainTabsPager(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    pagerState: PagerState,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        when (page) {
            0 -> ImageFormatScope(mainViewModel) {
                // 搜索已内嵌到首页（顶部输入框 → 首页网格出结果）
                HomeScreen(
                    onTrackToDetail = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onUpClick = { mid -> navController.navigate(UpSpaceRoute(mid)) }
                )
            }

            1 -> ImageFormatScope(mainViewModel) {
                // beyondViewportPageCount=1 会预组合相邻页：只有当前页且未在滑动时才算可见活跃，
                // 避免其他 Tab 上旋转 L→S 时离屏收藏页误把默认选中当作有效选中自动进详情。
                val favoritesActive by remember(pagerState) {
                    derivedStateOf {
                        pagerState.currentPage == 1 && !pagerState.isScrollInProgress
                    }
                }
                FavoritesScreen(
                    isActive = favoritesActive,
                    onFolderClick = { id -> navController.navigate(FavoriteFolderRoute(id)) },
                    onBvClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                    onBiliClick = { navController.navigate(BiliFavoritesRoute) },
                    onPlayNavigate = { navController.navigateToPlayer() },
                )
            }

            2 -> ImageFormatScope(mainViewModel) {
                HistoryScreen(
                    onFolderClick = { id -> navController.navigate(FavoriteFolderRoute(id)) },
                    onPlayNavigate = { navController.navigateToPlayer() },
                )
            }

            else -> ImageFormatScope(mainViewModel) {
                MeScreen(
                    onOpenAppearance = { navController.navigate(AppearanceRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenStorage = { navController.navigate(StorageRoute) },
                    onOpenGeneral = { navController.navigate(GeneralRoute) },
                    onOpenAbout = { navController.navigate(AboutRoute) },
                    onOpenBiliFav = { navController.navigate(BiliFavoritesRoute) },
                    onOpenBiliHistory = { navController.navigate(BiliHistoryRoute) },
                    onOpenBiliToview = { navController.navigate(BiliToviewRoute) },
                    onOpenLogin = { navController.navigate(LoginRoute) { launchSingleTop = true } },
                )
            }
        }
    }
}
