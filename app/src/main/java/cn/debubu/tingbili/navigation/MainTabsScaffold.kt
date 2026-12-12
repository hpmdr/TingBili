package cn.debubu.tingbili.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Scaffold
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import cn.debubu.tingbili.core.data.update.UpdateChecker
import cn.debubu.tingbili.core.ui.component.UpdateAvailableDialog
import cn.debubu.tingbili.core.ui.util.openUrlInBrowser

/** 主页 4 Tab 的壳：窄屏底栏 + 贴底 mini 条；宽屏 Rail + 右下 mini 条 */
@Composable
fun MainTabsScaffold(
    navController: NavHostController,
    pagerState: PagerState,
    viewModel: MainViewModel = hiltViewModel(),
) {
    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    // 宽 >= 600dp 一律 Rail：实测本机横屏（约 904dp）官方默认映射仍返回
    // NavigationBar，且 Expanded 会走向抽屉——手机横屏要的是左侧 Rail。
    val layoutType = if (!adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(600)) {
        NavigationSuiteType.NavigationBar
    } else {
        NavigationSuiteType.NavigationRail
    }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val destination = navBackStackEntry?.destination
    val scope = rememberCoroutineScope()
    val currentPage = pagerState.currentPage
    val isHomeSelected = currentPage == 0
    val isFavoritesSelected = currentPage == 1
    val isHistorySelected = currentPage == 2
    val isMeSelected = currentPage == 3
    // M3 默认配色：选中指示块为 secondaryContainer 胶囊
    val itemColors = NavigationSuiteDefaults.itemColors()
    // 推荐 tab 双击回顶（item{} 是 DSL 非组合作用域，helper 必须在外层调）
    val homeTabClick = rememberHomeTabClick(pagerState, viewModel)

    val miniPlayerVisibility = rememberMiniPlayerVisibility()
    // 壳常驻、NavHost 调用点唯一：在 tab 与独立页之间导航时不重建，转场动画才跑得起来
    val inTabs = isMainTabDestination(destination)
    // 与手机壳一致：除全屏播放页/登录页外，二级页也常驻 mini；
    // 有播放页垫底的二级页不显示（掐掉“播放页→二级页→迷你条→播放页”的成环入口）。
    val onPlayerOrLogin = destination?.hierarchy?.any {
        it.hasRoute<PlayerRoute>() || it.hasRoute<LoginRoute>()
    } == true
    val playerBelowTop = remember(navBackStackEntry) {
        !onPlayerOrLogin && navController.hasPlayerInBackStack()
    }
    val showMiniPlayer = !onPlayerOrLogin && !playerBelowTop
    if (layoutType == NavigationSuiteType.NavigationBar) {
        Scaffold(
            modifier = Modifier.nestedScroll(miniPlayerVisibility.connection),
            bottomBar = {
                if (inTabs) {
                    MainBottomNav(pagerState)
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                AppRootNavHost(navController = navController, pagerState = pagerState, mainViewModel = viewModel, modifier = Modifier.fillMaxSize())
                // 悬浮 mini：盖在列表上、不占位，列表从它后面滚过
                if (showMiniPlayer) {
                    MiniPlayerOverlay(
                        navController = navController,
                        visibility = miniPlayerVisibility,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    } else {
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                if (inTabs) {
                item(
                    selected = isHomeSelected,
                    onClick = homeTabClick,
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
                    onClick = { scope.launch { pagerState.scrollToPage(1) } },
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
                    onClick = { scope.launch { pagerState.scrollToPage(2) } },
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
                    onClick = { scope.launch { pagerState.scrollToPage(3) } },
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
            layoutType = if (inTabs) layoutType else NavigationSuiteType.None
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AppRootNavHost(navController = navController, pagerState = pagerState, mainViewModel = viewModel, modifier = Modifier.fillMaxSize())
                // 平板壳的 mini 条：订阅下沉到独立 composable，壳体（含 NavHost）不再每 500ms 失效。
                // 手机分支早已这么修（BottomNavWithCenterPlayer.MiniPlayerSlot），这里是漏掉的同一处（REVIEW_REPORT B-03 / R1）。
                if (inTabs) {
                    TabletMiniPlayer(
                        viewModel = viewModel,
                        navController = navController,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(16.dp)
                            .width(320.dp),
                    )
                }
            }
        }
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

/**
 * 平板/大屏壳里的 mini 播放条：自己订阅 player.state（播放中 500ms tick），
 * 让 2Hz 失效只发生在这个子组件的重组范围内，而不是整棵 NavHost（REVIEW_REPORT B-03 / R1）。
 */
@Composable
private fun TabletMiniPlayer(
    viewModel: MainViewModel,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    val playerManager = viewModel.playerManager
    val state by playerManager.state.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val trackKey = "${track.bvid}:${track.cid}"
    var dismissedKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(trackKey) { if (dismissedKey != trackKey) dismissedKey = null }
    ImageFormatScope(viewModel) {
        MiniPlayerBar(
            track = track,
            queueIndex = state.currentIndex,
            isPlaying = state.isPlaying,
            isLoading = state.isLoading,
            onToggle = { playerManager.toggle() },
            onOpen = { navController.navigateToPlayer() },
            modifier = modifier,
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            visible = dismissedKey != trackKey,
            onDismiss = { dismissedKey = trackKey },
        )
    }
}
