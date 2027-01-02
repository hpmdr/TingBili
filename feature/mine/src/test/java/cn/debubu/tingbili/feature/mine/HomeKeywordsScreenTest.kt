package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 首页推荐词页未保存丢弃确认（L-06，Robolectric + Compose）：
 * 无改动返回直接退；仅输入未添加/草稿变更时顶栏返回与系统返回先弹确认，
 * 取消保留草稿与输入、确认才退出；嵌入双栏 PaneHeader 箭头同路（onOpenSection 方向）；
 * 保存成功直接退出不弹确认。审查 P1：常驻壳左栏目的地经同一 VM 置待确认目标后
 * 复用页内同一确认框（此处直接置 VM 状态模拟壳层点击），确认按目标分发至
 * onOpenLeftDestination 并显式重置草稿；P2：clean 时系统返回不拦截、交回 fallback。
 * L-06 剩余绕过：轨签 Tab 目标同理经页内确认框分发至 onOpenTab 并先重置草稿。
 */
@RunWith(RobolectricTestRunner::class)
class HomeKeywordsScreenTest {

    @get:Rule
    @Suppress("DEPRECATION") // 需直接取 ComponentActivity 驱动 OnBackPressedDispatcher（与 L-01 测试同一口径）
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var vm: GeneralSettingsViewModel
    private lateinit var prefsFile: File
    private var backCalls = 0
    private val openedSections = mutableListOf<SettingsSection>()
    private val openedLeftDestinations = mutableListOf<MineLeftDestination>()
    private val openedTabs = mutableListOf<Int>()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefsFile = context.preferencesDataStoreFile("test_home_keywords_${System.nanoTime()}")
        if (prefsFile.exists()) prefsFile.delete()
        val dataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { prefsFile },
        )
        vm = GeneralSettingsViewModel(PreferencesRepository(dataStore))
        backCalls = 0
        openedSections.clear()
        openedLeftDestinations.clear()
        openedTabs.clear()
    }

    @After
    fun tearDown() {
        prefsFile.delete()
    }

    private fun setScreen(embedded: Boolean = false) {
        composeTestRule.setContent {
            TingBiliTheme {
                val screen: @Composable () -> Unit = {
                    HomeKeywordsScreen(
                        onBack = { backCalls++ },
                        onOpenSection = { openedSections += it },
                        onOpenLeftDestination = { openedLeftDestinations += it },
                        onOpenTab = { openedTabs += it },
                        vm = vm,
                    )
                }
                if (embedded) {
                    CompositionLocalProvider(LocalSettingsEmbedded provides true) { screen() }
                } else {
                    screen()
                }
            }
        }
        composeTestRule.waitForIdle()
        // 等草稿同步（saved 默认词出现在当前推荐词卡）
        composeTestRule.onNodeWithText("恐怖有声").assertIsDisplayed()
    }

    private fun clickBack() {
        composeTestRule.onNodeWithContentDescription("返回").performClick()
        composeTestRule.waitForIdle()
    }

    private fun pressSystemBack() {
        composeTestRule.runOnIdle {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }

    @Test
    fun `clean back exits without confirm`() {
        setScreen()
        composeTestRule.onNodeWithText("保存").assertIsNotEnabled()

        clickBack()

        assertEquals(1, backCalls)
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
    }

    @Test
    fun `unadded input back confirms cancel keeps input confirm exits`() {
        setScreen()
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()

        clickBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        composeTestRule.onNodeWithText("返回将丢弃未保存的推荐词修改（不会落盘）；已保存的推荐词不受影响。")
            .assertIsDisplayed()
        assertEquals(0, backCalls)

        // 取消：留在页面，输入保留
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals(0, backCalls)
        assertEquals("未添加的词", vm.keywordInput)

        // 再次返回并确认：才退出；确认路径显式重置草稿与输入（P2#3，不依赖 VM 销毁）
        clickBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backCalls)
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals("", vm.keywordInput)
        assertEquals(null, vm.keywordDraft)
        assertFalse(vm.hasUnsavedHomeKeywordChanges())
    }

    @Test
    fun `draft removal back confirms and save stays enabled`() {
        setScreen()

        // 点词条从草稿删除（界面真实路径），保存按钮随 canSave 启用
        composeTestRule.onNodeWithText("恐怖有声").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("恐怖有声").assertDoesNotExist()
        composeTestRule.onNodeWithText("保存").assertIsEnabled()

        clickBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(0, backCalls)

        // 取消：草稿删除保留（未被还原）、仍未退出
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, backCalls)
        composeTestRule.onNodeWithText("恐怖有声").assertDoesNotExist()
        assertEquals(listOf("有声小说", "音乐合辑"), vm.keywordDraft)

        clickBack()
        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, backCalls)
        // 确认已显式丢弃草稿：回到已保存列表（不再保留删除态草稿）
        assertEquals(null, vm.keywordDraft)
        assertFalse(vm.hasUnsavedHomeKeywordChanges())
    }

    @Test
    fun `save exits directly without confirm`() {
        setScreen()
        vm.updateKeywordInput("新词")
        vm.addKeywordToDraft()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("保存").assertIsEnabled()

        composeTestRule.onNodeWithText("保存").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, backCalls)
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
    }

    @Test
    fun `system back intercepts when dirty and dismisses dialog as cancel`() {
        setScreen()
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()

        pressSystemBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)

        // 弹层打开时再按系统返回 = 取消确认（SheetOverlayHost 自身拦截），留页且草稿保留
        pressSystemBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals(0, backCalls)
        assertEquals("未添加的词", vm.keywordInput)
    }

    @Test
    fun `embedded pane header back confirms then opens parent section`() {
        setScreen(embedded = true)
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()

        clickBack()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)

        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, backCalls)
        assertEquals(listOf(SettingsSection.GENERAL), openedSections)
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
    }

    @Test
    fun `clean system back is not intercepted and reaches fallback callback`() {
        // fallback 须在页面 BackHandler 注册之前登记：dispatcher LIFO 下页面回调先被尝试，
        // 页面禁用拦截（clean）时穿透到 fallback，页面回调被启用（dirty）时先行拦截——
        // 由此同时区分两种口径，而非只断言结果计数。
        var fallbackCalls = 0
        val fallback = object : OnBackPressedCallback(enabled = true) {
            override fun handleOnBackPressed() {
                fallbackCalls++
            }
        }
        composeTestRule.activity.onBackPressedDispatcher.addCallback(fallback)

        setScreen()
        // clean：保存不可用且无输入/草稿改动
        composeTestRule.onNodeWithText("保存").assertIsNotEnabled()

        pressSystemBack()

        assertEquals(1, fallbackCalls)
        assertEquals(0, backCalls)
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
    }

    @Test
    fun `shell left destination target confirms then opens destination and resets draft`() {
        // 宽屏常驻左栏点击不经页内回调：壳层读同一 VM dirty 后置 LeftDestination 待确认目标
        // （此处直接置 VM 状态模拟壳层点击），页内同一确认框据此弹出。
        setScreen(embedded = true)
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)

        // 取消：留页、目标不执行、输入保留
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)
        assertEquals("未添加的词", vm.keywordInput)

        // 再次由壳层置目标并确认：分发至 onOpenLeftDestination(Login) 且草稿显式重置
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)
        assertEquals(listOf(MineLeftDestination.Login), openedLeftDestinations)
        assertEquals("", vm.keywordInput)
        assertEquals(null, vm.keywordDraft)
        assertFalse(vm.hasUnsavedHomeKeywordChanges())
    }

    @Test
    fun `shell section destination target confirms then opens section`() {
        // 左栏分类目标亦包在 LeftDestination(Section) 内：确认后回 onOpenSection 分发，
        // 与双栏 PaneHeader 箭头路径同口径（壳层拦截置目标、页内确认执行）。
        setScreen(embedded = true)
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(
                MineLeftDestination.Section(SettingsSection.APPEARANCE),
            ),
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(emptyList<SettingsSection>(), openedSections)

        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(SettingsSection.APPEARANCE), openedSections)
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)
        assertEquals("", vm.keywordInput)
    }

    @Test
    fun `shell rail tab target confirms then opens tab and resets draft`() {
        // 宽屏轨签点击不经页内回调：MainTabsScaffold 守卫读同一 VM dirty 后置 Tab(page)
        // 待确认目标（此处直接置 VM 状态模拟轨签点击），页内同一确认框据此弹出。
        setScreen(embedded = true)
        vm.updateKeywordInput("未添加的词")
        composeTestRule.waitForIdle()
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Tab(1))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)
        assertEquals(emptyList<Int>(), openedTabs)

        // 取消：留页、不切页、不 pop，输入保留
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals(emptyList<Int>(), openedTabs)
        assertEquals("未添加的词", vm.keywordInput)

        // 再次由轨签守卫置目标并确认：分发至 onOpenTab(1) 且草稿先行显式重置
        // （真实执行体在 app 壳重演 PopToTabs+切页两步，本页只断言分发与重置顺序的结果）
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Tab(1))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, backCalls)
        assertEquals(emptyList<SettingsSection>(), openedSections)
        assertEquals(emptyList<MineLeftDestination>(), openedLeftDestinations)
        assertEquals(listOf(1), openedTabs)
        assertEquals("", vm.keywordInput)
        assertEquals(null, vm.keywordDraft)
        assertFalse(vm.hasUnsavedHomeKeywordChanges())
    }

    @Test
    fun `confirm dialog shown while text field focused stays operable and cancel keeps input text`() {
        // L-06 复验 P1 组件侧：真实聚焦底层输入框并输入（模拟 IME 弹起态）后经壳层置
        // Tab 目标弹确认框——居中确认底座应先收 IME 并清焦点（此处可断言焦点被清、
        // 按钮可点），取消后输入文本仍保留不丢。悬浮键盘窗口本身 Robolectric 不可复现，
        // 真机悬浮键盘下按钮直接可点为最终验点（见 TingBiliCenteredDialog 门控单测）。
        setScreen(embedded = true)
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("悬浮词")
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasSetTextAction()).assertIsFocused()
        assertEquals("悬浮词", vm.keywordInput)

        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Tab(1))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction()).assertIsNotFocused()
        composeTestRule.onNodeWithText("取消").assertIsDisplayed()
        composeTestRule.onNodeWithText("放弃修改").assertIsDisplayed()
        assertEquals(emptyList<Int>(), openedTabs)

        // 取消：留页、输入文本保留（清焦点不丢 VM 文本）、无目标执行
        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃未保存的修改？").assertDoesNotExist()
        assertEquals(emptyList<Int>(), openedTabs)
        assertEquals("悬浮词", vm.keywordInput)
        composeTestRule.onNodeWithText("悬浮词").assertIsDisplayed()

        // 再弹一次并确认：按钮可点、确认只执行一次 Tab 目标且草稿/输入重置
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Tab(1))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("放弃修改").performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf(1), openedTabs)
        assertEquals("", vm.keywordInput)
        assertEquals(null, vm.keywordDraft)
        assertFalse(vm.hasUnsavedHomeKeywordChanges())
    }
}
