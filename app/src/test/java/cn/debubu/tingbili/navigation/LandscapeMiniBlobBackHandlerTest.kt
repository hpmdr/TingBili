package cn.debubu.tingbili.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.ui.component.LocalSheetOverlayCount
import cn.debubu.tingbili.core.ui.component.SheetOverlayHost
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏贴边坨展开态系统返回拦截回归（L-01，走 [LandscapeMiniBlobContent] 真实组合）：
 * - 展开态返回 → 调 onExpandedChange(false) 收坨，不退出宿主 Activity（留在当前页）；
 * - 收起态 → 不注册启用回调，返回照旧落到宿主（Activity finish）或页面内 BackHandler；
 * - 模态浮层（SheetOverlayHost，真实组件）在场 → 返回先关浮层、坨保持展开，浮层关闭后返回才收坨；
 * - 展开态坨叶子后于 NavHost/页面注册 → 先于 NavHost 根返回（退页）被消费；
 * - 收起态下页面内已有 BackHandler（如收藏排序模式）仍优先消费，不受坨影响；
 * - 无曲目（track=null）时坨不组合、不注册返回回调，即便展开态残留也不吞返回；
 * - 坨先展开、后打开模态（逆向组合顺序）时坨回调同样被 effectiveExpanded 禁用，返回仍先关模态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LandscapeMiniBlobBackHandlerTest {

    @get:Rule
    @Suppress("DEPRECATION") // 需直接取 ComponentActivity 驱动 OnBackPressedDispatcher；v1 Rule 与既有测试口径一致
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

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
        pageIndex = 1,
    )

    @Test
    fun `expanded back collapses blob and stays on page`() {
        var expanded by mutableStateOf(true)
        var collapseCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                Box(Modifier.fillMaxSize()) {
                    LandscapeMiniBlobContent(
                        track = demoTrack(),
                        isPlaying = false,
                        isLoading = false,
                        positionMs = 0L,
                        durationMs = 60_000L,
                        onToggle = {},
                        onOpen = {},
                        fractionY = 0.65f,
                        onFractionYChange = {},
                        expanded = expanded,
                        onExpandedChange = {
                            collapseCount++
                            expanded = it
                        },
                    )
                }
            }
        }
        composeTestRule.runOnIdle {
            val dispatcher = composeTestRule.activity.onBackPressedDispatcher
            assertTrue(dispatcher.hasEnabledCallbacks())
            dispatcher.onBackPressed()
        }
        assertEquals(1, collapseCount)
        assertFalse(expanded)
        composeTestRule.waitForIdle()
        composeTestRule.runOnIdle {
            assertFalse(composeTestRule.activity.onBackPressedDispatcher.hasEnabledCallbacks())
            assertFalse(composeTestRule.activity.isFinishing)
        }
    }

    @Test
    fun `collapsed back is not intercepted`() {
        var expandChangeCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                Box(Modifier.fillMaxSize()) {
                    LandscapeMiniBlobContent(
                        track = demoTrack(),
                        isPlaying = false,
                        isLoading = false,
                        positionMs = 0L,
                        durationMs = 60_000L,
                        onToggle = {},
                        onOpen = {},
                        fractionY = 0.65f,
                        onFractionYChange = {},
                        expanded = false,
                        onExpandedChange = { expandChangeCount++ },
                    )
                }
            }
        }
        composeTestRule.runOnIdle {
            val dispatcher = composeTestRule.activity.onBackPressedDispatcher
            assertFalse(dispatcher.hasEnabledCallbacks())
            dispatcher.onBackPressed()
            assertTrue(composeTestRule.activity.isFinishing)
        }
        assertEquals(0, expandChangeCount)
    }

    @Test
    fun `modal sheet consumes back first and blob collapses after sheet closes`() {
        val counter = mutableIntStateOf(0)
        var modalOpen by mutableStateOf(true)
        var expanded by mutableStateOf(true)
        var expandChangeCount = 0
        var dismissCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                CompositionLocalProvider(LocalSheetOverlayCount provides counter) {
                    Box(Modifier.fillMaxSize()) {
                        // 模拟真实组合顺序：模态浮层在 NavHost 内先组合，壳层坨叶子后组合
                        if (modalOpen) {
                            SheetOverlayHost(
                                onDismiss = {
                                    dismissCount++
                                    modalOpen = false
                                },
                            ) {
                                Text("模态内容")
                            }
                        }
                        LandscapeMiniBlobContent(
                            track = demoTrack(),
                            isPlaying = false,
                            isLoading = false,
                            positionMs = 0L,
                            durationMs = 60_000L,
                            onToggle = {},
                            onOpen = {},
                            fractionY = 0.65f,
                            onFractionYChange = {},
                            expanded = expanded,
                            onExpandedChange = {
                                expandChangeCount++
                                expanded = it
                            },
                            modalSheetCount = counter.intValue,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1, counter.intValue)
        composeTestRule.runOnIdle {
            val dispatcher = composeTestRule.activity.onBackPressedDispatcher
            assertTrue(dispatcher.hasEnabledCallbacks())
            dispatcher.onBackPressed()
        }
        // 模态在场：返回先关模态，坨不改写展开态
        assertEquals(1, dismissCount)
        assertEquals(0, expandChangeCount)
        assertTrue(expanded)
        assertFalse(modalOpen)
        assertFalse(composeTestRule.activity.isFinishing)
        // 模态关闭后计数回落，返回才轮到坨收坨
        composeTestRule.waitForIdle()
        assertEquals(0, counter.intValue)
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        assertEquals(1, expandChangeCount)
        assertFalse(expanded)
        assertFalse(composeTestRule.activity.isFinishing)
    }

    @Test
    fun `collapsed blob does not affect page inner back handler`() {
        var pageBackCount = 0
        var expandChangeCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                Box(Modifier.fillMaxSize()) {
                    // 模拟 NavHost 内页面 BackHandler（如收藏排序模式），先于壳层坨兄弟组合
                    BackHandler(enabled = true) { pageBackCount++ }
                    LandscapeMiniBlobContent(
                        track = demoTrack(),
                        isPlaying = false,
                        isLoading = false,
                        positionMs = 0L,
                        durationMs = 60_000L,
                        onToggle = {},
                        onOpen = {},
                        fractionY = 0.65f,
                        onFractionYChange = {},
                        expanded = false,
                        onExpandedChange = { expandChangeCount++ },
                    )
                }
            }
        }
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        assertEquals(1, pageBackCount)
        assertEquals(0, expandChangeCount)
        assertFalse(composeTestRule.activity.isFinishing)
    }

    @Test
    fun `expanded blob consumes back before earlier registered nav back handler`() {
        var navBackCount = 0
        var expanded by mutableStateOf(true)
        var collapseCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                Box(Modifier.fillMaxSize()) {
                    // 模拟 NavHost 根返回（次级页退页），先于壳层坨兄弟组合
                    BackHandler(enabled = true) { navBackCount++ }
                    LandscapeMiniBlobContent(
                        track = demoTrack(),
                        isPlaying = false,
                        isLoading = false,
                        positionMs = 0L,
                        durationMs = 60_000L,
                        onToggle = {},
                        onOpen = {},
                        fractionY = 0.65f,
                        onFractionYChange = {},
                        expanded = expanded,
                        onExpandedChange = {
                            collapseCount++
                            expanded = it
                        },
                    )
                }
            }
        }
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        assertEquals(1, collapseCount)
        assertEquals(0, navBackCount)
        assertFalse(expanded)
        assertFalse(composeTestRule.activity.isFinishing)
    }

    @Test
    fun `null track with expanded does not register enabled back callback`() {
        var expandChangeCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                Box(Modifier.fillMaxSize()) {
                    LandscapeMiniBlobContent(
                        track = null,
                        isPlaying = false,
                        isLoading = false,
                        positionMs = 0L,
                        durationMs = 0L,
                        onToggle = {},
                        onOpen = {},
                        fractionY = 0.65f,
                        onFractionYChange = {},
                        expanded = true,
                        onExpandedChange = { expandChangeCount++ },
                    )
                }
            }
        }
        composeTestRule.runOnIdle {
            val dispatcher = composeTestRule.activity.onBackPressedDispatcher
            assertFalse(dispatcher.hasEnabledCallbacks())
            dispatcher.onBackPressed()
            assertTrue(composeTestRule.activity.isFinishing)
        }
        assertEquals(0, expandChangeCount)
    }

    @Test
    fun `blob composed before modal still yields back to modal sheet`() {
        val counter = mutableIntStateOf(0)
        var modalOpen by mutableStateOf(true)
        var expanded by mutableStateOf(true)
        var expandChangeCount = 0
        var dismissCount = 0
        composeTestRule.setContent {
            TingBiliTheme {
                CompositionLocalProvider(LocalSheetOverlayCount provides counter) {
                    Box(Modifier.fillMaxSize()) {
                        // 逆向组合顺序（真实 App 常见）：坨先存在，之后才打开模态浮层
                        LandscapeMiniBlobContent(
                            track = demoTrack(),
                            isPlaying = false,
                            isLoading = false,
                            positionMs = 0L,
                            durationMs = 60_000L,
                            onToggle = {},
                            onOpen = {},
                            fractionY = 0.65f,
                            onFractionYChange = {},
                            expanded = expanded,
                            onExpandedChange = {
                                expandChangeCount++
                                expanded = it
                            },
                            modalSheetCount = counter.intValue,
                        )
                        if (modalOpen) {
                            SheetOverlayHost(
                                onDismiss = {
                                    dismissCount++
                                    modalOpen = false
                                },
                            ) {
                                Text("模态内容")
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(1, counter.intValue)
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        // 模态在场：坨回调被 effectiveExpanded 禁用，返回仍先关模态，坨保持展开
        assertEquals(1, dismissCount)
        assertEquals(0, expandChangeCount)
        assertTrue(expanded)
        assertFalse(modalOpen)
        assertFalse(composeTestRule.activity.isFinishing)
        // 模态关闭后计数回落，返回才轮到坨收坨
        composeTestRule.waitForIdle()
        assertEquals(0, counter.intValue)
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        assertEquals(1, expandChangeCount)
        assertFalse(expanded)
        assertFalse(composeTestRule.activity.isFinishing)
    }
}
