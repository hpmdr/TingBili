package cn.debubu.tingbili.navigation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import cn.debubu.tingbili.feature.history.HistoryScreen
import cn.debubu.tingbili.feature.home.HomeScreen
import cn.debubu.tingbili.feature.mine.MeScreen
import cn.debubu.tingbili.feature.mine.MineLeftDestination
import cn.debubu.tingbili.feature.favorites.FavoritesScreen

/** Tab 页在宿主上提 `SaveableStateHolder` 中的 key（页序号唯一，避免与其它 SaveableStateProvider key 冲突）。 */
internal fun tabPageSaveableKey(page: Int): String = "tab_page_$page"

/**
 * 主页 4 个 Tab 的唯一容器：横向分页，跟手左右滑切换（微信式）。
 *
 * - 底栏不在 pager 内，滑动只动内容区；
 * - 点击底栏用 scrollToPage（瞬时，符合 M3“同层级视图不做转场动画”），
 *   手势拖动才产生横移动画；
 * - 相邻页常驻（beyondViewportPageCount=1），来回滑不重建；
 * - 每页内容包在宿主上提的 [pageStateHolder]（`SaveableStateProvider`，key 见 [tabPageSaveableKey]）：
 *   pager 自带的 saveable holder 在「已滑出组合的页」只存内存态，MainTabsRoute 离开 NavHost 组合
 *   （进我的域子路由）时嵌套保存会丢失；上提到 AppRootNavHost 后各页 `rememberSaveable`（含网格/列表
 *   滚动位）在进出子路由、切页签后均保持。
 */
@Composable
fun MainTabsPager(
    navController: NavHostController,
    mainViewModel: MainViewModel,
    pagerState: PagerState,
    /** 页 saveable 状态持有器（AppRootNavHost 上提，位于 NavHost 之外）：页 0..3 的 rememberSaveable 保态。 */
    pageStateHolder: SaveableStateHolder,
    /** 左面板滚动状态（AppRootNavHost 上提）：页 3 三区与我的域子路由壳共用同一实例。 */
    leftScrollState: ScrollState,
    /** 竖屏「我的」单列页滚动状态（AppRootNavHost 上提）：进出我的域子路由返回位置保持。 */
    singleColumnScrollState: ScrollState,
    /** 竖屏「我的」单列页用户滚动偏移（AppRootNavHost 上提）：对抗底栏隐藏时 ScrollState.maxValue clamp。 */
    singleColumnScrollOffset: MutableState<Int>,
    /** 页 3 左面板主级点击：与壳左面板同一泛化替换（openLeftDestinationEmbedded）。 */
    onOpenLeftDestination: (MineLeftDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    HorizontalPager(
        state = pagerState,
        modifier = modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
    ) { page ->
        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
            when (page) {
                0 -> ImageFormatScope(mainViewModel) {
                    // 搜索已内嵌到首页（顶部输入框 → 首页网格出结果）
                    HomeScreen(
                        onTrackToDetail = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                        onUpClick = { mid -> navController.navigate(UpSpaceRoute(mid)) }
                    )
                }

                1 -> ImageFormatScope(mainViewModel) {
                    FavoritesScreen(
                        onFolderClick = { id -> navController.navigate(FavoriteFolderRoute(id)) },
                        onBvClick = { bvid -> navController.navigate(VideoDetailRoute(bvid)) },
                        onBiliClick = { navController.navigate(BiliFavoritesRoute) },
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
                        leftScrollState = leftScrollState,
                        singleColumnScrollState = singleColumnScrollState,
                        singleColumnScrollOffset = singleColumnScrollOffset,
                        onOpenLeftDestination = onOpenLeftDestination,
                    )
                }
            }
        }
    }
}
