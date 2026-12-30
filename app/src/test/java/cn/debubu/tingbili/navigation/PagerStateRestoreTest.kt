package cn.debubu.tingbili.navigation

import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.PreserveScrollOffset
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 回归：`HorizontalPager` 页内 `rememberSaveable`/`LazyGridState` 在「MainTabsRoute 离开 NavHost 组合」
 * （进我的域子路由再返回）后保持。
 *
 * 根因：pager 自带的 saveable holder 对「已滑出组合的页」只存内存态，MainTabsRoute 离开 NavHost
 * 组合时嵌套保存丢失；修复为在 NavHost 之外（AppRootNavHost）上提 `rememberSaveableStateHolder`
 * 并用 [tabPageSaveableKey] 包每页（见 MainTabsPager）。本测试用同结构复现并锁定行为。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PagerStateRestoreTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `navigation suite layout type switch keeps content state`() {
        var layoutType by mutableStateOf(NavigationSuiteType.NavigationBar)
        composeTestRule.setContent {
            NavigationSuiteScaffold(
                layoutType = layoutType,
                navigationSuiteItems = {
                    item(selected = true, onClick = {}, icon = { Icon(Icons.Filled.Person, null) })
                },
            ) {
                var v by rememberSaveable { mutableStateOf(0) }
                Text("suite:$v", Modifier.clickable { v++ })
            }
        }
        composeTestRule.onNodeWithText("suite:0").performClick()
        composeTestRule.onNodeWithText("suite:1").assertIsDisplayed()
        composeTestRule.runOnIdle { layoutType = NavigationSuiteType.None }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("suite:1").assertIsDisplayed()
        composeTestRule.runOnIdle { layoutType = NavigationSuiteType.NavigationBar }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("suite:1").assertIsDisplayed()
    }

    @Test
    fun `tab page saveable keys are unique per page`() {
        val keys = (0..3).map { tabPageSaveableKey(it) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `pager disposed page saveable survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var pagerState: PagerState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            pagerState = rememberPagerState(initialPage = 0) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                0 -> Text("page0")
                                1 -> {
                                    var v by rememberSaveable { mutableStateOf(0) }
                                    Text("p1:$v", Modifier.clickable { v++ })
                                }
                                2 -> Text("page2")
                                else -> Text("page3")
                            }
                        }
                    }
                }
                composable<AppearanceRoute> { Text("appearance") }
            }
        }
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(1) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("p1:0").performClick()
        composeTestRule.onNodeWithText("p1:1").assertIsDisplayed()
        // 切到页 3：页 1 被 pager 移出组合，状态进入保存态
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(3) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("page3").assertIsDisplayed()
        // 进入我的域子路由（MainTabsRoute 离开 NavHost 组合）再返回
        composeTestRule.runOnIdle { navController.navigate(AppearanceRoute) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("page3").assertIsDisplayed()
        // 回页 1：保存态仍在
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(1) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("p1:1").assertIsDisplayed()
    }

    @Test
    fun `pager disposed page lazy grid scroll survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var pagerState: PagerState
        lateinit var gridState: LazyGridState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            pagerState = rememberPagerState(initialPage = 0) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                1 -> {
                                    gridState = rememberLazyGridState()
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(1),
                                        state = gridState,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        items(60) { Text("item$it") }
                                    }
                                }
                                else -> Text("page$page")
                            }
                        }
                    }
                }
                composable<AppearanceRoute> { Text("appearance") }
            }
        }
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(1) } }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { scope.launch { gridState.scrollToItem(30) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("item30").assertIsDisplayed()
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(3) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("page3").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(AppearanceRoute) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(1) } }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(30, gridState.firstVisibleItemIndex) }
        composeTestRule.onNodeWithText("item30").assertIsDisplayed()
    }

    @Test
    fun `pager page vertical scroll survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            val pagerState = rememberPagerState(initialPage = 3) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            NavHost(
                navController = navController,
                startDestination = MainTabsRoute,
                enterTransition = SharedAxisXEnter,
                exitTransition = SharedAxisXExit,
                popEnterTransition = SharedAxisXPopEnter,
                popExitTransition = SharedAxisXPopExit,
            ) {
                composable<MainTabsRoute>(
                    enterTransition = SettingsPaneEnter,
                    exitTransition = SettingsPaneExit,
                    popEnterTransition = SettingsPanePopEnter,
                    popExitTransition = SettingsPanePopExit,
                ) {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                3 -> {
                                    Box(Modifier.fillMaxSize()) {
                                        val split = false
                                        if (split) {
                                            Text("split")
                                        } else {
                                            scrollState = rememberScrollState()
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .centeredContentWidth(720.dp)
                                                    .verticalScroll(scrollState)
                                                    .background(Color.Gray),
                                            ) {
                                                repeat(60) {
                                                    Text("row$it", Modifier.height(60.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                                else -> Text("page$page")
                            }
                        }
                    }
                }
                composable<AboutRoute>(
                    enterTransition = SettingsPaneEnter,
                    exitTransition = SettingsPaneExit,
                    popEnterTransition = SettingsPanePopEnter,
                    popExitTransition = SettingsPanePopExit,
                ) { Text("about") }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(600) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("row10").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(AboutRoute) }
        composeTestRule.onNodeWithText("about").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(600, scrollState.value) }
    }

    @Test
    fun `scroll state clamps when navigation bar hides`() {
        var layoutType by mutableStateOf(NavigationSuiteType.NavigationBar)
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(300.dp)) {
                NavigationSuiteScaffold(
                    modifier = Modifier.fillMaxSize(),
                    layoutType = layoutType,
                    navigationSuiteItems = {
                        item(selected = true, onClick = {}, icon = { Icon(Icons.Filled.Person, null) })
                    },
                ) {
                    scrollState = rememberScrollState()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        repeat(26) { Box(Modifier.fillMaxWidth().height(10.dp)) }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(scrollState.maxValue) } }
        composeTestRule.waitForIdle()
        val scrolled = scrollState.value
        assertTrue("expected scrollable content, max=${scrollState.maxValue}", scrolled > 0)
        // 底栏隐藏：视口从 220dp 变 300dp，内容 260dp 不再可滚，maxValue=0 把 value clamp 到 0
        composeTestRule.runOnIdle { layoutType = NavigationSuiteType.None }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            assertTrue("expected clamp, was $scrolled now ${scrollState.value}", scrollState.value < scrolled)
        }
    }

    @Test
    fun `preserved scroll offset restores after navigation bar hides and returns`() {
        var layoutType by mutableStateOf(NavigationSuiteType.NavigationBar)
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        val savedOffset = mutableStateOf(0)
        composeTestRule.setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(300.dp)) {
                NavigationSuiteScaffold(
                    modifier = Modifier.fillMaxSize(),
                    layoutType = layoutType,
                    navigationSuiteItems = {
                        item(selected = true, onClick = {}, icon = { Icon(Icons.Filled.Person, null) })
                    },
                ) {
                    scrollState = rememberScrollState()
                    PreserveScrollOffset(scrollState = scrollState, savedOffset = savedOffset)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        repeat(26) { Box(Modifier.fillMaxWidth().height(10.dp)) }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(scrollState.maxValue) } }
        composeTestRule.waitForIdle()
        val scrolled = scrollState.value
        assertTrue(scrolled > 0)
        composeTestRule.runOnIdle { layoutType = NavigationSuiteType.None }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { layoutType = NavigationSuiteType.NavigationBar }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(scrolled, scrollState.value) }
    }

    @Test
    fun `multi step clamp keeps largest saved offset`() {
        var viewportHeight by mutableStateOf(300.dp)
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        val savedOffset = mutableStateOf(0)
        composeTestRule.setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(300.dp, viewportHeight)) {
                scrollState = rememberScrollState()
                PreserveScrollOffset(scrollState = scrollState, savedOffset = savedOffset)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                ) {
                    repeat(40) { Box(Modifier.fillMaxWidth().height(10.dp)) }
                }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(scrollState.maxValue) } }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(100, scrollState.value) }
        // 第一步视口变大：max 100 → 50
        composeTestRule.runOnIdle { viewportHeight = 350.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(50, scrollState.value) }
        // 第二步视口继续变大：max 50 → 0（pending 不能被中间值 50 覆盖）
        composeTestRule.runOnIdle { viewportHeight = 400.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(0, scrollState.value) }
        // 视口恢复：应回到最大保存偏移 100，而非 50
        composeTestRule.runOnIdle { viewportHeight = 300.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(100, scrollState.value) }
    }

    @Test
    fun `user scroll wins over pending restore`() {
        var viewportHeight by mutableStateOf(300.dp)
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        val savedOffset = mutableStateOf(0)
        composeTestRule.setContent {
            scope = rememberCoroutineScope()
            Box(Modifier.size(300.dp, viewportHeight)) {
                scrollState = rememberScrollState()
                PreserveScrollOffset(scrollState = scrollState, savedOffset = savedOffset)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState),
                ) {
                    repeat(40) { Box(Modifier.fillMaxWidth().height(10.dp)) }
                }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(100) } }
        composeTestRule.waitForIdle()
        // 视口变大：max 100 → 50，value 被 clamp 到 50，pending=100 暂不可还原
        composeTestRule.runOnIdle { viewportHeight = 350.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(50, scrollState.value) }
        // 用户在 pending 期间主动滚动到 30（保持一帧 isScrollInProgress=true）
        composeTestRule.runOnIdle {
            scope.launch {
                scrollState.scroll(MutatePriority.UserInput) {
                    scrollBy(-20f)
                    withFrameNanos { }
                    withFrameNanos { }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(30, scrollState.value) }
        // 视口恢复后应以用户最新位置 30 为准，不被 pending=100 抢回
        composeTestRule.runOnIdle { viewportHeight = 300.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(30, scrollState.value) }
    }

    @Test
    fun `saved offset restores after recomposition with clamped scroll state`() {
        var visible by mutableStateOf(true)
        var viewportHeight by mutableStateOf(300.dp)
        val scrollState = ScrollState(0)
        val savedOffset = mutableStateOf(0)
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            scope = rememberCoroutineScope()
            if (visible) {
                Box(Modifier.size(300.dp, viewportHeight)) {
                    PreserveScrollOffset(scrollState = scrollState, savedOffset = savedOffset)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        repeat(40) { Box(Modifier.fillMaxWidth().height(10.dp)) }
                    }
                }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(100) } }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(100, scrollState.value) }
        // 视口变大：value clamp 到 0，savedOffset 保持 100
        composeTestRule.runOnIdle { viewportHeight = 400.dp }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(0, scrollState.value) }
        // 离开组合（类似进子路由）后返回：新 effect 由 savedOffset 初始 pending 还原
        composeTestRule.runOnIdle { visible = false }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            viewportHeight = 300.dp
            visible = true
        }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(100, scrollState.value) }
    }

    @Test
    fun `hoisted page scroll state survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var scrollState: ScrollState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            val pagerState = rememberPagerState(initialPage = 3) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            // 与 AppRootNavHost 同结构：滚动状态在 NavHost 之外上提持有，经参数传入页 3 单列。
            val hoistedScrollState = rememberSaveable(saver = ScrollState.Saver) { ScrollState(0) }
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                3 -> {
                                    scrollState = hoistedScrollState
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .verticalScroll(hoistedScrollState),
                                    ) {
                                        repeat(60) {
                                            Text("row$it", Modifier.height(60.dp))
                                        }
                                    }
                                }
                                else -> Text("page$page")
                            }
                        }
                    }
                }
                composable<AboutRoute> { Text("about") }
            }
        }
        composeTestRule.runOnIdle { scope.launch { scrollState.scrollTo(600) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("row10").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(AboutRoute) }
        composeTestRule.onNodeWithText("about").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { assertEquals(600, scrollState.value) }
        composeTestRule.onNodeWithText("row10").assertIsDisplayed()
    }

    @Test
    fun `pager active page saveable survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var pagerState: PagerState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            pagerState = rememberPagerState(initialPage = 1) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                0 -> Text("page0")
                                1 -> {
                                    var v by rememberSaveable { mutableStateOf(0) }
                                    Text("p1:$v", Modifier.clickable { v++ })
                                }
                                2 -> Text("page2")
                                else -> Text("page3")
                            }
                        }
                    }
                }
                composable<AppearanceRoute> { Text("appearance") }
            }
        }
        composeTestRule.onNodeWithText("p1:0").performClick()
        composeTestRule.onNodeWithText("p1:1").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(AppearanceRoute) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("p1:1").assertIsDisplayed()
    }

    @Test
    fun `pager neighbor page saveable survives nav host destination change`() {
        lateinit var navController: TestNavHostController
        lateinit var pagerState: PagerState
        lateinit var scope: CoroutineScope
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            pagerState = rememberPagerState(initialPage = 2) { 4 }
            scope = rememberCoroutineScope()
            val pageStateHolder = rememberSaveableStateHolder()
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> {
                    HorizontalPager(state = pagerState, beyondViewportPageCount = 1) { page ->
                        pageStateHolder.SaveableStateProvider(tabPageSaveableKey(page)) {
                            when (page) {
                                0 -> Text("page0")
                                1 -> Text("page1")
                                2 -> {
                                    var v by rememberSaveable { mutableStateOf(0) }
                                    Text("p2:$v", Modifier.clickable { v++ })
                                }
                                else -> Text("page3")
                            }
                        }
                    }
                }
                composable<AppearanceRoute> { Text("appearance") }
            }
        }
        composeTestRule.onNodeWithText("p2:0").performClick()
        composeTestRule.onNodeWithText("p2:1").assertIsDisplayed()
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(3) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("page3").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(AppearanceRoute) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle { scope.launch { pagerState.scrollToPage(2) } }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("p2:1").assertIsDisplayed()
    }
}
