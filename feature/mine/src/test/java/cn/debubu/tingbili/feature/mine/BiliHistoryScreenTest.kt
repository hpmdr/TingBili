package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * L-23 回归（B站历史嵌入列表 + 滚动保持）：
 * 滚到中部点视频进详情再系统返回，列表不重拉（VM ensureLoaded 门控）、不整表替换、滚动位保持。
 *
 * 注意两层结构差异（第一版漏检原因）：
 * - `returning from detail...` 仅用裸 NavHost：NavHost 自带 SaveableStateProvider 能恢复
 *   目的地内 rememberSaveable，因此**第一版修复后仍会通过**，测不出真机回顶；
 * - `shell hide on detail...` 复刻真实壳形态：我的域嵌入页 showShell=true/`LocalSettingsEmbedded=true`
 *   → 点视频进域外详情 showShell=false/`LocalSettingsEmbedded=false`（左栏隐藏、`MineThreePaneSurface`
 *   右槽位仍在）。历史页离场转场期间 `LocalSettingsEmbedded` 翻转使其在 EmbeddedPaneScaffold ↔
 *   TingBiliScaffold 两分支切树，页内 rememberSaveable 的 LazyGridState 随分支销毁丢失（NavHost
 *   目的地状态救不回已从组合摘除的子树），故须 VM 持有滚动状态（`vm.gridState`）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BiliHistoryScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // Compose 测试需要 viewModelScope(Main) 内的加载立即完成，才能断言首屏列表与滚动恢复
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var env: BiliHistoryTestEnv

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        env = BiliHistoryTestEnv(dispatcher)
        env.auth.save(BiliSession(sessdata = "s", biliJct = "j", uid = 42L))
    }

    @After
    fun tearDown() {
        env.playerManager.release()
        Dispatchers.resetMain()
    }

    @Test
    fun `returning from detail keeps history list scroll position without refetch`() {
        var calls = 0
        val bvids = (0 until 30).map { "BV%02d".format(it) }.toTypedArray()
        env.fakeApi.onHistory = { _, _, _ ->
            calls += 1
            biliHistoryDto(*bvids)
        }
        val vm = BiliHistoryViewModel(env.repo, env.auth, env.playerManager)
        lateinit var navController: NavHostController
        var clickedBvid: String? = null

        composeTestRule.setContent {
            TingBiliTheme {
                navController = rememberNavController()
                NavHost(navController = navController, startDestination = "history") {
                    composable("history") {
                        BiliHistoryScreen(
                            onBack = {},
                            onVideoClick = { bvid ->
                                clickedBvid = bvid
                                navController.navigate("detail")
                            },
                            onLogin = {},
                            vm = vm,
                        )
                    }
                    composable("detail") { Text("detail-page") }
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1, calls)
        composeTestRule.onNodeWithText("BV00").assertIsDisplayed()

        // 滚到中部后再进详情
        composeTestRule.onNode(hasScrollAction()).performScrollToIndex(15)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("BV15").assertIsDisplayed()
        composeTestRule.onNodeWithText("BV00").assertDoesNotExist()

        composeTestRule.onNodeWithText("BV15").performClick()
        composeTestRule.waitForIdle()
        assertEquals("BV15", clickedBvid)
        composeTestRule.onNodeWithText("detail-page").assertIsDisplayed()
        assertEquals("详情页不触发列表重拉", 1, calls)

        // 系统返回：不重拉、不清列表、不整表替换；LazyGridState 恢复原滚动位
        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        assertEquals("返回列表不得重新加载", 1, calls)
        composeTestRule.onNodeWithText("BV15").assertIsDisplayed()
        composeTestRule.onNodeWithText("BV00").assertDoesNotExist()
    }

    /**
     * 真机形态回归：我的域嵌入页（showShell=true / LocalSettingsEmbedded=true）→ 点视频进域外详情
     * （showShell=false，壳左栏隐藏、LocalSettingsEmbedded 翻 false）→ 系统返回。
     * 真实 AppRootNavHost/MineThreePaneSurface 中，嵌入页在离场转场期间会因 embedded 翻转而在
     * EmbeddedPaneScaffold ↔ TingBiliScaffold 两个分支间切树；仅需记住「返回不重拉、滚动位保持」，
     * 页面内部 rememberSaveable 的 Lazy 状态不可靠，须由 VM 持有列表滚动状态。
     */
    @Test
    fun `shell hide on detail navigation then return keeps history scroll position`() {
        var calls = 0
        val bvids = (0 until 30).map { "BV%02d".format(it) }.toTypedArray()
        env.fakeApi.onHistory = { _, _, _ ->
            calls += 1
            biliHistoryDto(*bvids)
        }
        val vm = BiliHistoryViewModel(env.repo, env.auth, env.playerManager)
        lateinit var navController: NavHostController

        composeTestRule.setContent {
            TingBiliTheme {
                navController = rememberNavController()
                val entry by navController.currentBackStackEntryAsState()
                // 模拟真实壳：只有我的域子路由（history）showShell=true，域外详情页为 Hidden
                val showShell = entry?.destination?.route == "history"
                Row(Modifier.fillMaxSize()) {
                    if (showShell) {
                        Box(Modifier.width(160.dp).fillMaxHeight()) { Text("left-pane") }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        CompositionLocalProvider(LocalSettingsEmbedded provides showShell) {
                            NavHost(navController = navController, startDestination = "history") {
                                composable("history") {
                                    BiliHistoryScreen(
                                        onBack = {},
                                        onVideoClick = { navController.navigate("detail") },
                                        onLogin = {},
                                        vm = vm,
                                    )
                                }
                                composable("detail") { Text("detail-page") }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1, calls)
        composeTestRule.onNodeWithText("BV00").assertIsDisplayed()

        composeTestRule.onNode(hasScrollAction()).performScrollToIndex(15)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("BV15").assertIsDisplayed()

        // 进域外详情：壳隐藏、embedded=false（历史页离场期间切树）
        composeTestRule.onNodeWithText("BV15").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("detail-page").assertIsDisplayed()
        assertEquals(1, calls)

        composeTestRule.runOnIdle { navController.popBackStack() }
        composeTestRule.waitForIdle()
        assertEquals("返回列表不得重新加载", 1, calls)
        composeTestRule.onNodeWithText("BV15").assertIsDisplayed()
        composeTestRule.onNodeWithText("BV00").assertDoesNotExist()
    }
}
