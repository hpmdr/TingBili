package cn.debubu.tingbili.navigation

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.testing.TestNavHostController
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import cn.debubu.tingbili.feature.mine.GeneralSettingsViewModel
import cn.debubu.tingbili.feature.mine.HomeKeywordsDiscardTarget
import cn.debubu.tingbili.feature.mine.MineLeftDestination
import cn.debubu.tingbili.feature.mine.SettingsSection
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NavigationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun demoTrack() = Track(
        bvid = "BV1xx",
        cid = 1L,
        title = "P1 · 测试章节",
        author = "测试UP",
        cover = "",
        durationMs = 60_000L,
        subtitleUrl = null,
        pageCount = 3,
        videoTitle = "测试书籍",
        pageIndex = 1
    )

    @Test
    fun `mini bar renders with track`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {}
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
        composeTestRule.onNodeWithText("测试书籍").assertIsDisplayed()
    }

    @Test
    fun `mini bar hidden without track`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = null,
                isPlaying = false,
                isLoading = false,
                onToggle = {},
                onOpen = {}
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").assertDoesNotExist()
    }

    @Test
    fun `mini bar shows pause when playing`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {}
            )
        }
        composeTestRule.onNodeWithContentDescription("暂停").assertIsDisplayed()
    }

    @Test
    fun `mini bar shows play when paused`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = false,
                isLoading = false,
                onToggle = {},
                onOpen = {}
            )
        }
        composeTestRule.onNodeWithContentDescription("播放").assertIsDisplayed()
    }

    @Test
    fun `mini bar toggle fires on pause button click`() {
        var toggled = 0
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = { toggled++ },
                onOpen = {}
            )
        }
        composeTestRule.onNodeWithTag("miniPlayPause").performClick()
        assert(toggled == 1)
    }

    @Test
    fun `mini bar renders progress line and time`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
                positionMs = 30_000L,
                durationMs = 60_000L
            )
        }
        composeTestRule.onNodeWithTag("miniProgress").assertExists()
        composeTestRule.onNodeWithTag("miniTime", useUnmergedTree = true).assertTextEquals("0:30 / 1:00")
    }

    @Test
    fun `mini bar hidden when visible is false`() {
        var visible by mutableStateOf(true)
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
                visible = visible
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
        visible = false
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2000)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsNotDisplayed()
    }

    @Test
    fun `mini bar tap opens player`() {
        var opened = 0
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = { opened++ },
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").performClick()
        composeTestRule.waitForIdle()
        assert(opened == 1)
    }

    @Test
    fun `mini bar swipe up does not open player`() {
        var opened = 0
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = { opened++ },
            )
        }
        // 上滑打开已移除：果断上滑不触发 onOpen，条子留在原地
        composeTestRule.onNodeWithTag("miniPlayerBar").performTouchInput {
            swipe(
                start = center,
                end = center.copy(y = center.y - 1200f),
                durationMillis = 300
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2000)
        assert(opened == 0)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
    }

    @Test
    fun `mini bar swipe sideways does not dismiss`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
            )
        }
        // 侧滑已禁用关闭：条子原地不动，不会消失
        composeTestRule.onNodeWithTag("miniPlayerBar").performTouchInput {
            swipe(
                start = center,
                end = center.copy(x = center.x - 1200f),
                durationMillis = 300
            )
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2000)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
    }

    @Test
    fun `mini bar floating renders as overlay`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
                floating = true
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
    }

    @Test
    fun `mini bar scroll hide keeps layout slot`() {
        // 滚动隐藏只做位移：节点仍在（占位），列表内边距不动，滑到底不弹
        var scrollVisible by mutableStateOf(true)
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
                visible = true,
                scrollVisible = scrollVisible
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
        scrollVisible = false
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2000)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertExists()
    }

    @Test
    fun `mini bar swipe down does not dismiss`() {
        composeTestRule.setContent {
            MiniPlayerBar(
                track = demoTrack(),
                isPlaying = true,
                isLoading = false,
                onToggle = {},
                onOpen = {},
            )
        }
        composeTestRule.onNodeWithTag("miniPlayerBar").performTouchInput { swipeDown() }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2000)
        composeTestRule.onNodeWithTag("miniPlayerBar").assertIsDisplayed()
    }

    @Test
    fun `bili space routes resolve in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = BiliFavoritesRoute) {
                composable<BiliFavoritesRoute> { Text("bili favs") }
                composable<BiliFavDetailRoute> { Text("bili fav detail") }
                composable<BiliHistoryRoute> { Text("bili history") }
                composable<BiliToviewRoute> { Text("bili toview") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(BiliFavDetailRoute(123L, "t")) }
        composeTestRule.onNodeWithText("bili fav detail").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(BiliHistoryRoute) }
        composeTestRule.onNodeWithText("bili history").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(BiliToviewRoute) }
        composeTestRule.onNodeWithText("bili toview").assertIsDisplayed()
    }

    @Test
    fun `loginRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MeRoute) {
                composable<MeRoute> { Text("me") }
                composable<LoginRoute> { Text("登录哔哩哔哩") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(LoginRoute) }
        composeTestRule.onNodeWithText("登录哔哩哔哩").assertIsDisplayed()
    }

    @Test
    fun `audioDecodersRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = SettingsRoute) {
                composable<SettingsRoute> { Text("settings") }
                composable<AudioDecodersRoute> { Text("audio decoders") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(AudioDecodersRoute) }
        composeTestRule.onNodeWithText("audio decoders").assertIsDisplayed()
    }

    @Test
    fun `storageRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MeRoute) {
                composable<MeRoute> { Text("me") }
                composable<StorageRoute> { Text("storage") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(StorageRoute) }
        composeTestRule.onNodeWithText("storage").assertIsDisplayed()
    }

    @Test
    fun `generalRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MeRoute) {
                composable<MeRoute> { Text("me") }
                composable<GeneralRoute> { Text("general") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(GeneralRoute) }
        composeTestRule.onNodeWithText("general").assertIsDisplayed()
    }

    @Test
    fun `aboutRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MeRoute) {
                composable<MeRoute> { Text("me") }
                composable<AboutRoute> { Text("about") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(AboutRoute) }
        composeTestRule.onNodeWithText("about").assertIsDisplayed()
    }

    @Test
    fun `backupRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = GeneralRoute) {
                composable<GeneralRoute> { Text("general") }
                composable<BackupRoute> { Text("backup") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(BackupRoute) }
        composeTestRule.onNodeWithText("backup").assertIsDisplayed()
    }

    @Test
    fun `upSpaceRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = HomeRoute) {
                composable<HomeRoute> { Text("home") }
                composable<UpSpaceRoute> { Text("up space") }
                composable<VideoDetailRoute> { Text("detail") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(UpSpaceRoute(12345L)) }
        composeTestRule.onNodeWithText("up space").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(VideoDetailRoute("BV1xx")) }
        composeTestRule.onNodeWithText("detail").assertIsDisplayed()
    }

    @Test
    fun `mainTab mapping roundtrips`() {
        // 底栏顺序：首页/听单/历史/我的，page↔route 必须互逆，否则选中态和 pager 错位
        assert(mainTabPageOf(HomeRoute) == 0)
        assert(mainTabPageOf(FavoritesRoute) == 1)
        assert(mainTabPageOf(HistoryRoute) == 2)
        assert(mainTabPageOf(MeRoute) == 3)
        assert(mainTabRouteOf(0) is HomeRoute)
        assert(mainTabRouteOf(1) is FavoritesRoute)
        assert(mainTabRouteOf(2) is HistoryRoute)
        assert(mainTabRouteOf(3) is MeRoute)
        assert(isMainTabRoute(MainTabsRoute))
        assert(!isMainTabRoute(PlayerRoute))
    }

    @Test
    fun `qualityRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = SettingsRoute) {
                composable<SettingsRoute> { Text("settings") }
                composable<QualityRoute> { Text("quality") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.onNodeWithText("quality").assertIsDisplayed()
    }

    @Test
    fun `coverSettingsRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = SettingsRoute) {
                composable<SettingsRoute> { Text("settings") }
                composable<CoverSettingsRoute> { Text("cover settings") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(CoverSettingsRoute) }
        composeTestRule.onNodeWithText("cover settings").assertIsDisplayed()
    }

    @Test
    fun `subtitleSettingsRoute resolves in nav graph`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = SettingsRoute) {
                composable<SettingsRoute> { Text("settings") }
                composable<SubtitleSettingsRoute> { Text("subtitle settings") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(SubtitleSettingsRoute) }
        composeTestRule.onNodeWithText("subtitle settings").assertIsDisplayed()
    }

    @Test
    fun `shuffleRepeatSettingsRoute resolves in nav graph`() {
        // 随机与循环合并成一个子页（原来各是一个弹层，耦合关系讲不清）
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = SettingsRoute) {
                composable<SettingsRoute> { Text("settings") }
                composable<ShuffleRepeatSettingsRoute> { Text("shuffle repeat settings") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(ShuffleRepeatSettingsRoute) }
        composeTestRule.onNodeWithText("shuffle repeat settings").assertIsDisplayed()
    }
    @Test
    fun `navigateToPlayer pushes when absent`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<PlayerRoute> { Text("player") }
                composable<UpSpaceRoute> { Text("space") }
            }
        }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigateToPlayer() }
        composeTestRule.onNodeWithText("player").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
    }

    @Test
    fun `navigateToPlayer pops back to existing player instead of duplicating`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<PlayerRoute> { Text("player") }
                composable<UpSpaceRoute> { Text("space") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(PlayerRoute) }
        composeTestRule.runOnIdle { navController.navigate(UpSpaceRoute(42L)) }
        composeTestRule.onNodeWithText("space").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigateToPlayer() }
        composeTestRule.onNodeWithText("player").assertIsDisplayed()
        // 二级页已弹出：上一条回到主页容器；重复调用不再压栈
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        composeTestRule.runOnIdle { navController.navigateToPlayer() }
        composeTestRule.onNodeWithText("player").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
    }

    @Test
    fun `openSettingsSection replaces current workspace page and returns to origin`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<SettingsRoute> { Text("settings") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<QualityRoute> { Text("quality") }
            }
        }
        // 从主页进入设置工作区
        composeTestRule.runOnIdle { navController.navigate(SettingsRoute) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        // 左栏切到外观：替换当前页（回退栈不堆叠）
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.APPEARANCE) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        // 三级页（Quality）高亮父分类，左栏点「播放设置」回到一级播放设置页
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.onNodeWithText("quality").assertIsDisplayed()
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        // 当前页就是该分类：no-op
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        // 返回一次直接回进入工作区前的页面
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
    }

    @Test
    fun `openSettingsSection pops to in-stack target and replaces when target absent`() {
        // A 档语义（计划 §2.1）：双栏无返回箭头由外壳保证；此处断言导航 popTo 语义：
        // 栈内目标→popBackStack 到该路由；栈外目标→popUpTo 工作区根再 navigate（栈深不增）。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<SettingsRoute> { Text("settings") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<QualityRoute> { Text("quality") }
                composable<BackupRoute> { Text("backup") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(SettingsRoute) }
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.onNodeWithText("quality").assertIsDisplayed()
        // 面包屑回父级：目标（播放设置）在栈内 → pop 到 Settings，栈只剩 tabs+settings
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        // 左栏切栈外分类（外观）：popUpTo 工作区根后 navigate，返回一次直达 tabs（不累积）
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.APPEARANCE) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
    }

    @Test
    fun `openSettingsSection handles player-pushed subpage and tertiary roots`() {
        // 审查 P2-6：播放页直推二级页（栈内无一级页）作工作区根、HomeKeywords/Backup 作根时 pop 路径正确
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<SettingsRoute> { Text("settings") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<GeneralRoute> { Text("general") }
                composable<SubtitleSettingsRoute> { Text("subtitle") }
                composable<HomeKeywordsRoute> { Text("keywords") }
                composable<BackupRoute> { Text("backup") }
            }
        }
        // 播放页直推字幕二级页作根：点左栏外观（不在栈）→ popUpTo 字幕根后压入外观，返回直达 tabs
        composeTestRule.runOnIdle { navController.navigate(SubtitleSettingsRoute) }
        composeTestRule.onNodeWithText("subtitle").assertIsDisplayed()
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.APPEARANCE) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // Backup 作根（一级页之上三级页）：General→Backup→点播放设置（不在栈）→ 回 tabs 只需一次
        composeTestRule.runOnIdle { navController.navigate(GeneralRoute) }
        composeTestRule.runOnIdle { navController.navigate(BackupRoute) }
        composeTestRule.onNodeWithText("backup").assertIsDisplayed()
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        // 面包屑等价：General 在原栈已被工作区根弹出（栈深不增），返回直达 tabs
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // HomeKeywords 作根（直推）：点其他设置（栈外）替换之，栈深不变
        composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
        composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
        composeTestRule.runOnIdle { openSettingsSection(navController, SettingsSection.GENERAL) }
        composeTestRule.onNodeWithText("general").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
    }

    @Test
    fun `embedded settings section replaces current pane entry without growing stack`() {
        // 常驻壳双栏语义：左栏切分类 = 右面板内弹至工作区根之下再压入目标（栈收敛、不堆叠），
        // 系统返回一次直达概览（§5.6-4）；D0 靠系统返回（#11），「我的（概览）」伪项已删除（T2）。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<SettingsRoute> { Text("settings") }
                composable<QualityRoute> { Text("quality") }
                composable<StorageRoute> { Text("storage") }
                composable<AppearanceRoute> { Text("appearance") }
            }
        }
        // 概览进入播放设置一级页，再进字幕级二级页（Quality 代表）
        composeTestRule.runOnIdle { navController.navigate(SettingsRoute) }
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.onNodeWithText("quality").assertIsDisplayed()
        // 左栏切存储（栈外）：弹至工作区根（Settings）之下再压入，栈形 tabs+storage，
        // 系统返回一次直达概览（不回落旧一级 Settings）
        composeTestRule.runOnIdle { openSettingsSectionEmbedded(navController, SettingsSection.STORAGE) }
        composeTestRule.onNodeWithText("storage").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // 概览直达播放设置一级页，再进二级后用左栏/面包屑语义：栈内目标 pop 回一级页
        composeTestRule.runOnIdle { navController.navigate(SettingsRoute) }
        composeTestRule.runOnIdle { navController.navigate(QualityRoute) }
        composeTestRule.runOnIdle { openSettingsSectionEmbedded(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        // 同分类 no-op
        composeTestRule.runOnIdle { openSettingsSectionEmbedded(navController, SettingsSection.SETTINGS) }
        composeTestRule.onNodeWithText("settings").assertIsDisplayed()
        // D1 系统返回一次直达 D0（MainTabs 占位，左面板无高亮），伪概览项已删除（T2）
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // 从概览直达外观：直接压入一级路由，返回一次回概览
        composeTestRule.runOnIdle { openSettingsSectionEmbedded(navController, SettingsSection.APPEARANCE) }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
    }

    @Test
    fun `openLeftDestinationEmbedded replaces login and bili destinations without growing stack`() {
        // 三区泛化（T4/§8）：设置分类/Login/B站列表同走主级替换——目标在栈 pop 到它，
        // 不在栈 popUpTo 域根 inclusive 后压入，栈形恒「Tabs + 目标主级」，返回一次直达 D0。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<SettingsRoute> { Text("settings") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<StorageRoute> { Text("storage") }
                composable<LoginRoute> { Text("login") }
                composable<BiliFavoritesRoute> { Text("bili favs") }
                composable<BiliFavDetailRoute> { Text("bili fav detail") }
                composable<BiliToviewRoute> { Text("bili toview") }
            }
        }
        // D0 点四宫格本地缓存（别名存储）：直接压入主级，左高亮派生为存储行
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(navController, cn.debubu.tingbili.feature.mine.MineLeftDestination.LocalCache)
        }
        composeTestRule.onNodeWithText("storage").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        // 点账号头（未登录）：替换为登录主级（D1），不经 D0、栈深不变
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(navController, cn.debubu.tingbili.feature.mine.MineLeftDestination.Login)
        }
        composeTestRule.onNodeWithText("login").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        // 同页 no-op
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(navController, cn.debubu.tingbili.feature.mine.MineLeftDestination.Login)
        }
        composeTestRule.onNodeWithText("login").assertIsDisplayed()
        // 点 B站收藏格：替换为 B站收藏主级；再压收藏夹详情（D2）后点稍后再看格——
        // 目标不在栈，popUpTo 域根（B站收藏）inclusive 后压稍后再看，返回一次直达 D0
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(navController, cn.debubu.tingbili.feature.mine.MineLeftDestination.BiliFavorites)
        }
        composeTestRule.onNodeWithText("bili favs").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(BiliFavDetailRoute(7L, "fav")) }
        composeTestRule.onNodeWithText("bili fav detail").assertIsDisplayed()
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(navController, cn.debubu.tingbili.feature.mine.MineLeftDestination.BiliToview)
        }
        composeTestRule.onNodeWithText("bili toview").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // 分类行替换：目标不在栈则 popUpTo 域根后压入外观一级（栈收敛 Tabs+目标）
        composeTestRule.runOnIdle { navController.navigate(SettingsRoute) }
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(
                navController,
                cn.debubu.tingbili.feature.mine.MineLeftDestination.Section(SettingsSection.APPEARANCE),
            )
        }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
    }

    /** 测试用推荐词 VM（真实构造，临时 DataStore 文件，与 feature/mine 测试同一口径）。 */
    private fun createHomeKeywordsViewModel(): Pair<GeneralSettingsViewModel, File> {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_nav_home_keywords_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file },
        )
        return GeneralSettingsViewModel(PreferencesRepository(dataStore)) to file
    }

    @Test
    fun `guarded shell destinations from dirty home keywords confirm before navigating`() {
        // L-06 P1：常驻左栏/登录目的地经壳层拦截器（requestDiscardConfirmIfHomeKeywordsDirty，
        // AppRootNavHost 以「栈顶为 HomeKeywordsRoute 才传入条目 VM」同口径门控）——
        // dirty 时不导航且置页内同一确认框的待确认目标，取消留页、确认（页内顺序：先
        // discardHomeKeywordDraft 再执行首次目标，此处按同一顺序模拟）才替换至首次目标；
        // clean 时拦截放行直达。栈收敛语义仍由 openLeftDestinationEmbedded 保证。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<LoginRoute> { Text("login") }
                composable<BiliFavoritesRoute> { Text("bili favs") }
                composable<HomeKeywordsRoute> { Text("keywords") }
            }
        }
        val (vm, prefsFile) = createHomeKeywordsViewModel()
        try {
            // 与生产门控同口径：仅栈顶为 HomeKeywordsRoute 时传入条目 VM
            fun homeKeywordsVmOnTop(): GeneralSettingsViewModel? =
                vm.takeIf { navController.currentDestination?.hasRoute<HomeKeywordsRoute>() == true }

            composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            vm.syncHomeKeywordDraft(PreferencesRepository.DEFAULT_HOME_KEYWORDS)
            vm.updateKeywordInput("未添加的词")
            composeTestRule.waitForIdle()
            assertTrue(vm.hasUnsavedHomeKeywordChanges())

            // 左栏切分类（外观）：dirty → 拦截、不导航、置待确认目标（确认框由页内据 VM 渲染）
            val sectionTarget = HomeKeywordsDiscardTarget.LeftDestination(
                MineLeftDestination.Section(SettingsSection.APPEARANCE),
            )
            val interceptedSection = requestDiscardConfirmIfHomeKeywordsDirty(
                viewModel = homeKeywordsVmOnTop(),
                target = sectionTarget,
            )
            assertTrue(interceptedSection)
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertTrue(vm.showDiscardKeywordsConfirm)
            assertEquals(sectionTarget, vm.pendingDiscardTarget)

            // 确认中再点登录目的地：仍拦截但不覆盖首次目标
            val interceptedLoginWhileShowing = requestDiscardConfirmIfHomeKeywordsDirty(
                viewModel = homeKeywordsVmOnTop(),
                target = HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
            )
            assertTrue(interceptedLoginWhileShowing)
            assertEquals(sectionTarget, vm.pendingDiscardTarget)
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()

            // 取消（页内 onDismiss 同路径）：留页不导航，输入保留
            vm.clearDiscardKeywordsConfirm()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertFalse(vm.showDiscardKeywordsConfirm)
            assertEquals(null, vm.pendingDiscardTarget)
            assertEquals("未添加的词", vm.keywordInput)

            // 再次以登录为首次目标并确认：页内顺序先 discard 再执行目标 → clean 放行替换
            val loginTarget = HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login)
            assertTrue(
                requestDiscardConfirmIfHomeKeywordsDirty(homeKeywordsVmOnTop(), loginTarget),
            )
            val pending = vm.pendingDiscardTarget
            vm.discardHomeKeywordDraft()
            assertEquals(loginTarget, pending)
            assertFalse(vm.hasUnsavedHomeKeywordChanges())
            assertEquals("", vm.keywordInput)
            composeTestRule.runOnIdle {
                openLeftDestinationEmbedded(
                    navController,
                    (pending as HomeKeywordsDiscardTarget.LeftDestination).destination,
                )
            }
            composeTestRule.onNodeWithText("login").assertIsDisplayed()
            assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)

            // 离开推荐词页后门控关闭：同 VM 不再被当作推荐词 VM 传入（route 门控）
            assertNull(homeKeywordsVmOnTop())
            assertFalse(
                requestDiscardConfirmIfHomeKeywordsDirty(homeKeywordsVmOnTop(), loginTarget),
            )

            // clean 直达：回到推荐词页（草稿已丢弃重置），拦截放行、直接替换至 B 站收藏
            composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertFalse(vm.hasUnsavedHomeKeywordChanges())
            val cleanIntercepted = requestDiscardConfirmIfHomeKeywordsDirty(
                homeKeywordsVmOnTop(),
                HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.BiliFavorites),
            )
            assertFalse(cleanIntercepted)
            assertFalse(vm.showDiscardKeywordsConfirm)
            composeTestRule.runOnIdle {
                openLeftDestinationEmbedded(navController, MineLeftDestination.BiliFavorites)
            }
            composeTestRule.onNodeWithText("bili favs").assertIsDisplayed()
            assertTrue(navController.previousBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
        } finally {
            if (prefsFile.exists()) prefsFile.delete()
        }
    }

    @Test
    fun `guarded rail tab from dirty home keywords confirms then pops to tabs and switches page`() {
        // L-06 剩余绕过：轨签 PopToTabs/NavigateTabs 会 pop 推荐词条目。守卫与执行体同
        // MainTabsScaffold 生产口径（shouldInterceptRailTabForHomeKeywords +
        // requestDiscardConfirmIfHomeKeywordsDirty(Tab(page)) 不拦截时才
        // executeRailTabDestination 两步执行）；pager 切页在测试中以记录器替代、
        // 首页分支以 onHomeTabClick 记录器替代，实际 homeTabClick/scrollToPage 接线在壳组合内。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<HomeKeywordsRoute> { Text("keywords") }
            }
        }
        val (vm, prefsFile) = createHomeKeywordsViewModel()
        val scrolledPages = mutableListOf<Int>()
        var homeTabClicks = 0
        try {
            fun homeKeywordsVmOnTop(): GeneralSettingsViewModel? =
                vm.takeIf { navController.currentDestination?.hasRoute<HomeKeywordsRoute>() == true }

            // 与 MainTabsScaffold.onTabClick 同口径的守卫+执行组合（测试内复演两步分发）
            fun guardedRailTabClick(page: Int, mineDomainRail: Boolean) {
                val action = resolveRailTabAction(
                    page = page,
                    mineDomainRail = mineDomainRail,
                    inTabs = false,
                    mainTabsInBackStack = navController.hasMainTabsInBackStack(),
                )
                val intercepted = shouldInterceptRailTabForHomeKeywords(action) &&
                    requestDiscardConfirmIfHomeKeywordsDirty(
                        homeKeywordsVmOnTop(),
                        HomeKeywordsDiscardTarget.Tab(page),
                    )
                if (!intercepted) {
                    composeTestRule.runOnIdle {
                        executeRailTabDestination(
                            navController = navController,
                            action = action,
                            page = page,
                            onHomeTabClick = { homeTabClicks++ },
                            scrollToPage = { scrolledPages += it },
                        )
                    }
                }
            }

            composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            vm.syncHomeKeywordDraft(PreferencesRepository.DEFAULT_HOME_KEYWORDS)
            vm.updateKeywordInput("未添加的词")
            composeTestRule.waitForIdle()
            assertTrue(vm.hasUnsavedHomeKeywordChanges())

            // 轨点「收藏」(1)：我的域轨 → PopToTabs，dirty → 拦截：不 pop、不切页、置 Tab(1)
            guardedRailTabClick(page = 1, mineDomainRail = true)
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertTrue(vm.showDiscardKeywordsConfirm)
            assertEquals(HomeKeywordsDiscardTarget.Tab(1), vm.pendingDiscardTarget)
            assertEquals(emptyList<Int>(), scrolledPages)
            assertEquals(0, homeTabClicks)

            // 取消：留页不导航，输入保留
            vm.clearDiscardKeywordsConfirm()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertEquals("未添加的词", vm.keywordInput)
            assertEquals(emptyList<Int>(), scrolledPages)

            // 确认：页内顺序先 discard 再经无守卫执行体完整重演 PopToTabs + scrollToPage(1)
            guardedRailTabClick(page = 1, mineDomainRail = true)
            assertEquals(HomeKeywordsDiscardTarget.Tab(1), vm.pendingDiscardTarget)
            val pending = vm.pendingDiscardTarget
            vm.discardHomeKeywordDraft()
            assertEquals(HomeKeywordsDiscardTarget.Tab(1), pending)
            assertFalse(vm.hasUnsavedHomeKeywordChanges())
            composeTestRule.runOnIdle {
                executeRailTabDestination(
                    navController = navController,
                    action = resolveRailTabAction(
                        page = 1,
                        mineDomainRail = true,
                        inTabs = false,
                        mainTabsInBackStack = navController.hasMainTabsInBackStack(),
                    ),
                    page = 1,
                    onHomeTabClick = { homeTabClicks++ },
                    scrollToPage = { scrolledPages += it },
                )
            }
            composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
            assertEquals(listOf(1), scrolledPages)
            assertEquals(0, homeTabClicks)
            assertNull(navController.previousBackStackEntry)

            // clean 直达（首页分支）：回推荐词页（草稿已重置），拦截放行 → PopToTabs + homeTabClick
            composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertFalse(vm.hasUnsavedHomeKeywordChanges())
            guardedRailTabClick(page = 0, mineDomainRail = true)
            composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
            assertEquals(1, homeTabClicks)
            assertEquals(listOf(1), scrolledPages)
            assertFalse(vm.showDiscardKeywordsConfirm)

            // Ignore 不受影响：我的域点「我的」(3) 为 no-op，即使 dirty 也不拦截、不弹确认、不动栈
            composeTestRule.runOnIdle { navController.navigate(HomeKeywordsRoute) }
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            vm.updateKeywordInput("未添加的词")
            composeTestRule.waitForIdle()
            assertTrue(vm.hasUnsavedHomeKeywordChanges())
            guardedRailTabClick(page = 3, mineDomainRail = true)
            composeTestRule.onNodeWithText("keywords").assertIsDisplayed()
            assertFalse(vm.showDiscardKeywordsConfirm)
            assertEquals(null, vm.pendingDiscardTarget)
            assertEquals(listOf(1), scrolledPages)
            assertEquals(1, homeTabClicks)
            vm.discardHomeKeywordDraft()
        } finally {
            if (prefsFile.exists()) prefsFile.delete()
        }
    }

    @Test
    fun `main tabs stays hidden from settings shell across subroute navigation and back`() {
        // 结构修复裁决（§14）：MainTabsRoute 恒 Hidden，仅我的域子路由进壳；pop 回 MainTabs 变 Hidden。
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<AppearanceRoute> { Text("appearance") }
                composable<LoginRoute> { Text("login") }
                composable<BiliFavoritesRoute> { Text("bili favs") }
            }
        }
        fun currentShellSelection(): SettingsShellSelection =
            resolveSettingsShellSelection(navController.currentDestination?.let { settingsRouteObjectOf(it) })

        // D0：MainTabs 恒 Hidden（壳不再随 pager 页号切换）
        composeTestRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<MainTabsRoute>() == true)
            assertEquals(SettingsShellSelection.Hidden, currentShellSelection())
        }
        // 页 3 左面板点入设置分类 → 壳选中态为该分类
        composeTestRule.runOnIdle {
            openLeftDestinationEmbedded(
                navController,
                MineLeftDestination.Section(SettingsSection.APPEARANCE),
            )
        }
        composeTestRule.onNodeWithText("appearance").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertEquals(
                SettingsShellSelection.Section(SettingsSection.APPEARANCE),
                currentShellSelection(),
            )
        }
        // 返回 MainTabs → 壳选择回 Hidden、栈底即 MainTabs（页 3 三区接管）
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<MainTabsRoute>() == true)
            assertEquals(SettingsShellSelection.Hidden, currentShellSelection())
            assertNull(navController.previousBackStackEntry)
        }
        // Login / B站收藏同样映射，返回后回 Hidden
        composeTestRule.runOnIdle { openLeftDestinationEmbedded(navController, MineLeftDestination.Login) }
        composeTestRule.onNodeWithText("login").assertIsDisplayed()
        composeTestRule.runOnIdle { assertEquals(SettingsShellSelection.Login, currentShellSelection()) }
        composeTestRule.runOnIdle { openLeftDestinationEmbedded(navController, MineLeftDestination.BiliFavorites) }
        composeTestRule.onNodeWithText("bili favs").assertIsDisplayed()
        composeTestRule.runOnIdle { assertEquals(SettingsShellSelection.BiliFavorites, currentShellSelection()) }
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assertTrue(navController.currentDestination?.hasRoute<MainTabsRoute>() == true)
            assertEquals(SettingsShellSelection.Hidden, currentShellSelection())
        }
    }

    private fun railWindow(width: Int, height: Int, fontScale: Float = 1f): AppWindowLayout {
        val widthClass = when {
            width >= 840 -> WindowWidthClass.Expanded
            width >= 600 -> WindowWidthClass.Medium
            else -> WindowWidthClass.Compact
        }
        return AppWindowLayout(
            widthDp = width.dp,
            heightDp = height.dp,
            fontScale = fontScale,
            widthClass = widthClass,
            heightCompact = height < 480,
            panePolicy = resolvePanePolicy(widthDp = width.dp, heightDp = height.dp, fontScale = fontScale),
        )
    }

    @Test
    fun `rail pinned policy covers expanded secondary routes player exception and m boundary`() {
        // Expanded 二级页（收藏夹详情/视频详情/评论/UP/登录/设置）轨恒显
        for (route in listOf(
            FavoriteFolderRoute(1L),
            VideoDetailRoute("BV1"),
            VideoCommentsRoute("BV1", aid = 1L),
            UpSpaceRoute(2L),
            LoginRoute,
            SettingsRoute,
        )) {
            assertTrue(resolveRailPinned(railWindow(904, 407), route))
            assertTrue(resolveRailPinned(railWindow(1280, 800), route))
        }
        // 唯一例外：全屏播放页
        assert(!resolveRailPinned(railWindow(904, 407), PlayerRoute))
        // Expanded 2x 轨仍显（字号不门控导航轨）
        assertTrue(resolveRailPinned(railWindow(904, 407, 2.0f), FavoriteFolderRoute(1L)))
        // M（600–839）/ S（<600）二级页仍隐藏轨
        assert(!resolveRailPinned(railWindow(720, 1280), FavoriteFolderRoute(1L)))
        assert(!resolveRailPinned(railWindow(720, 1280), VideoDetailRoute("BV1")))
        assert(!resolveRailPinned(railWindow(412, 904), FavoriteFolderRoute(1L)))
    }

    @Test
    fun `favorite folder detail returns to main tabs grid`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("收藏网格") }
                composable<FavoriteFolderRoute> { Text("收藏夹详情") }
            }
        }
        composeTestRule.onNodeWithText("收藏网格").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.navigate(FavoriteFolderRoute(7L)) }
        composeTestRule.onNodeWithText("收藏夹详情").assertIsDisplayed()
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.onNodeWithText("收藏网格").assertIsDisplayed()
    }

    @Test
    fun `rail tab click from detail pops back to main tabs and switches page`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<FavoriteFolderRoute> { Text("收藏夹详情") }
                composable<VideoDetailRoute> { Text("视频详情") }
            }
        }
        composeTestRule.runOnIdle { navController.navigate(VideoDetailRoute("BV1")) }
        composeTestRule.onNodeWithText("视频详情").assertIsDisplayed()
        composeTestRule.runOnIdle {
            val action = resolveRailTabAction(
                page = 1,
                mineDomainRail = false,
                inTabs = false,
                mainTabsInBackStack = navController.hasMainTabsInBackStack(),
            )
            assert(action == RailTabAction.PopToTabs)
            navController.prepareMainTabsDestination(action)
        }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
    }

    @Test
    fun `rail tab click from deep link without main tabs navigates to main tabs`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = FavoriteFolderRoute(7L)) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<FavoriteFolderRoute> { Text("收藏夹详情") }
            }
        }
        composeTestRule.onNodeWithText("收藏夹详情").assertIsDisplayed()
        composeTestRule.runOnIdle {
            assert(!navController.hasMainTabsInBackStack())
            val action = resolveRailTabAction(
                page = 2,
                mineDomainRail = false,
                inTabs = false,
                mainTabsInBackStack = navController.hasMainTabsInBackStack(),
            )
            assert(action == RailTabAction.NavigateTabs)
            navController.prepareMainTabsDestination(action)
        }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        // 再次点击已在 MainTabs：不重复压栈
        composeTestRule.runOnIdle {
            val action = resolveRailTabAction(
                page = 2,
                mineDomainRail = false,
                inTabs = true,
                mainTabsInBackStack = navController.hasMainTabsInBackStack(),
            )
            assert(action == RailTabAction.SwitchPage)
            navController.prepareMainTabsDestination(action)
        }
        composeTestRule.onNodeWithText("tabs").assertIsDisplayed()
        assertTrue(navController.currentBackStackEntry?.destination?.hasRoute<MainTabsRoute>() == true)
    }

    @Test
    fun `hasPlayerInBackStack tracks player entries`() {
        lateinit var navController: TestNavHostController
        composeTestRule.setContent {
            navController = TestNavHostController(LocalContext.current)
            navController.navigatorProvider.addNavigator(ComposeNavigator())
            NavHost(navController = navController, startDestination = MainTabsRoute) {
                composable<MainTabsRoute> { Text("tabs") }
                composable<PlayerRoute> { Text("player") }
                composable<UpSpaceRoute> { Text("space") }
            }
        }
        composeTestRule.runOnIdle { assertTrue(!navController.hasPlayerInBackStack()) }
        composeTestRule.runOnIdle { navController.navigate(PlayerRoute) }
        composeTestRule.runOnIdle { assertTrue(navController.hasPlayerInBackStack()) }
    }

}
