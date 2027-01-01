package cn.debubu.tingbili.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.view.KeyEvent
import android.view.View
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 横屏检查台账 L-13 回归（Robolectric + Compose）：
 * 横屏侧栏（L Supporting / H CompactLandscape）「定时 → 自定义」弹键盘后，面板必须避让 IME，
 * 输入框与「开始定时」按钮可滚可达；H 的底部辅助栏随右栏停在键盘上方；
 * L 只动右栏、底层左栏不缩放；H 右栏整列与侧栏容器嵌套时 IME 只消费一次、不二次叠加。
 *
 * Robolectric 没有真实输入法，故向 [playerSidePaneImePadding] / [PlayerSidePaneContainer]
 * 注入假的 IME inset（px）；生产默认取 `WindowInsets.ime`。
 */
@RunWith(RobolectricTestRunner::class)
class PlayerSidePaneImeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `compact landscape right column lifts side pane and aux bar above ime once`() {
        composeTestRule.setContent {
            MaterialTheme {
                val imePx = with(LocalDensity.current) { IME_DP.roundToPx() }
                // 模拟 H 右栏整列（侧栏 + 底部辅助栏）：列自身消费 IME，内层侧栏容器不二次叠加
                Column(
                    modifier = Modifier
                        .size(width = 320.dp, height = 260.dp)
                        .playerSidePaneImePadding(WindowInsets(0, 0, 0, imePx)),
                ) {
                    PlayerSidePaneContainer(
                        compact = true,
                        onCollapse = {},
                        imeInsets = WindowInsets(0, 0, 0, imePx),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().testTag("sidePaneContent"))
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AUX_BAR_DP)
                            .testTag("auxBar"),
                    )
                }
            }
        }
        // IME 120dp 由整列消费一次：内容区 = 260 - 120 - 48 = 92dp
        composeTestRule.onNodeWithTag("sidePaneContent").assertHeightIsEqualTo(92.dp)
        // 底部辅助栏保持自身高度，底边停在键盘上沿（260 - 120 = 140dp），不被遮挡/顶出
        composeTestRule.onNodeWithTag("auxBar").assertHeightIsEqualTo(AUX_BAR_DP)
        assertDpEquals(
            expected = 140.dp,
            actual = composeTestRule.onNodeWithTag("auxBar").getUnclippedBoundsInRoot().bottom,
        )
    }

    @Test
    fun `supporting pane only right pane avoids ime and left pane keeps full height`() {
        composeTestRule.setContent {
            MaterialTheme {
                val imePx = with(LocalDensity.current) { IME_DP.roundToPx() }
                Row(modifier = Modifier.size(width = 640.dp, height = 300.dp)) {
                    // 左主窗格（含辅助栏）不消费 IME、不被缩放（设计意图：键盘弹起只动右栏）
                    Box(
                        modifier = Modifier
                            .width(360.dp)
                            .fillMaxHeight()
                            .testTag("leftPane"),
                    )
                    PlayerSidePaneContainer(
                        compact = false,
                        onCollapse = {},
                        imeInsets = WindowInsets(0, 0, 0, imePx),
                        modifier = Modifier.width(280.dp).fillMaxHeight(),
                    ) {
                        Box(modifier = Modifier.fillMaxSize().testTag("rightContent"))
                    }
                }
            }
        }
        composeTestRule.onNodeWithTag("leftPane").assertHeightIsEqualTo(300.dp)
        // 右栏消费 IME 120dp + L 顶部收起键行 48dp：内容区 = 300 - 120 - 48 = 132dp
        composeTestRule.onNodeWithTag("rightContent").assertHeightIsEqualTo(132.dp)
    }

    @Test
    fun `timer confirm button is reachable by scrolling when keyboard shrinks side pane`() {
        var clicked = false
        composeTestRule.setContent {
            MaterialTheme {
                val imePx = with(LocalDensity.current) { IME_DP.roundToPx() }
                PlayerSidePaneContainer(
                    compact = true,
                    onCollapse = {},
                    imeInsets = WindowInsets(0, 0, 0, imePx),
                    modifier = Modifier.size(width = 320.dp, height = 300.dp),
                ) {
                    // 精简版定时页：与 PlayerSidePaneTimer 同结构（可滚容器 + 高内容 + 底部主按钮）
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("timerScroll")
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("睡眠定时")
                        Box(modifier = Modifier.fillMaxWidth().height(240.dp))
                        Button(
                            onClick = { clicked = true },
                            modifier = Modifier.fillMaxWidth().testTag("confirm"),
                        ) {
                            Text("开始定时（60 分钟）")
                        }
                    }
                }
            }
        }
        // 视口 = 300 - 120 = 180dp，内容约 330dp：滚入后「开始定时」可见可点
        composeTestRule.onNodeWithTag("confirm").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.runOnIdle { assertTrue("「开始定时」按钮点击未生效", clicked) }
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `floating ime with zero insets keeps timer confirm reachable after focusing custom input`() {
        var selectedMinutes = -1
        var dismissed = false
        composeTestRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(width = 480.dp, height = 600.dp)) {
                    PlayerSidePaneContainer(
                        compact = false,
                        onCollapse = {},
                        // 悬浮键盘（如平板搜狗悬浮键盘）不报 WindowInsets.ime：inset 恒为 0，
                        // 靠聚焦自定义输入时在内容底部追加 sleepTimerImeReserveHeight 兜底
                        imeInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val reserve = sleepTimerImeReserveHeight(maxHeight)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("timerScroll")
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                SleepTimerSheet(
                                    remainSec = null,
                                    totalMin = null,
                                    finishChapter = false,
                                    finishDefault = false,
                                    lastMin = 120,
                                    endOfChapter = false,
                                    onSelectMinutes = { min, _ -> selectedMinutes = min },
                                    onToggleFinish = {},
                                    onCancel = {},
                                    onDismiss = { dismissed = true },
                                    inline = true,
                                    inlineImeReserve = reserve,
                                )
                            }
                        }
                    }
                    // 模拟悬浮键盘覆盖窗口下半（上沿 300dp）：不进入 WindowInsets，仅几何遮挡
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(FLOATING_IME_DP)
                            .testTag("floatingIme"),
                    )
                }
            }
        }
        val confirm120 = "开始定时（120 分钟）"
        val initialBottom = composeTestRule.onNodeWithText(confirm120)
            .getUnclippedBoundsInRoot().bottom
        assertTrue(
            "前提：未滚动时主按钮落在悬浮键盘（上沿 ${FLOATING_IME_DP.value}dp）覆盖区内，实际 bottom=$initialBottom",
            initialBottom > FLOATING_IME_DP,
        )
        // 点「自定义」→ 输入框聚焦（悬浮键盘弹出但不报 inset）→ 内容底部追加滚动余量，内容可滚
        composeTestRule.onNodeWithText("自定义").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        val scrolledBottom = composeTestRule.onNodeWithText(confirm120)
            .getUnclippedBoundsInRoot().bottom
        assertTrue(
            "滚动后「开始定时」应回到悬浮键盘（上沿 ${FLOATING_IME_DP.value}dp）上方，实际 bottom=$scrolledBottom",
            scrolledBottom <= FLOATING_IME_DP,
        )
        composeTestRule.onNodeWithText(confirm120).assertIsDisplayed().performClick()
        composeTestRule.runOnIdle {
            assertEquals(120, selectedMinutes)
            assertTrue("「开始定时」点击后应关闭定时页", dismissed)
        }
        // 滚回顶部后切回预设（关闭自定义、输入失焦）：余量归零，内容装得下、不再能滚出长期空白
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -10_000f) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("60 分钟").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        val resetBottom = composeTestRule.onNodeWithText("开始定时（60 分钟）")
            .getUnclippedBoundsInRoot().bottom
        assertDpEquals(expected = initialBottom, actual = resetBottom)
        assertTrue(
            "关闭自定义后不再有底部滚动余量（主按钮回到原位），实际 bottom=$resetBottom",
            resetBottom > FLOATING_IME_DP,
        )
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `back dismisses reserve while focus stays and re tapping input restores it`() {
        val containerHeight = 680.dp
        // 悬浮键盘覆盖容器下半：键盘上沿（再次点击后悬浮键盘恢复时的位置）
        val keyboardTop = containerHeight - FLOATING_IME_DP
        lateinit var composeView: View
        composeTestRule.setContent {
            composeView = LocalView.current
            MaterialTheme {
                Box(modifier = Modifier.size(width = 480.dp, height = containerHeight)) {
                    PlayerSidePaneContainer(
                        compact = false,
                        onCollapse = {},
                        imeInsets = WindowInsets(0, 0, 0, 0),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val reserve = sleepTimerImeReserveHeight(maxHeight)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("timerScroll")
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                SleepTimerSheet(
                                    remainSec = null,
                                    totalMin = null,
                                    finishChapter = false,
                                    finishDefault = false,
                                    lastMin = 120,
                                    endOfChapter = false,
                                    onSelectMinutes = { _, _ -> },
                                    onToggleFinish = {},
                                    onCancel = {},
                                    onDismiss = {},
                                    inline = true,
                                    inlineImeReserve = reserve,
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(FLOATING_IME_DP),
                    )
                }
            }
        }
        val confirm120 = "开始定时（120 分钟）"
        // 悬浮键盘聚焦（不依赖任何系统 IME inset 信号）→ 必须有可滚余量
        composeTestRule.onNodeWithText("自定义").performClick()
        composeTestRule.waitForIdle()
        assertTrue("悬浮键盘聚焦时必须有可滚余量", scrollMax("timerScroll") > 0f)
        // 按系统返回收起键盘（ViewRootImpl/IME 前的 pre-IME 阶段送到 Back，观察者置收起标记）：
        // 焦点仍在输入框 → 余量必须归零、无残留滚动/空白
        composeTestRule.runOnIdle {
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)
            composeView.dispatchKeyEventPreIme(down)
            composeView.dispatchKeyEventPreIme(up)
        }
        composeTestRule.waitForIdle()
        assertEquals(0f, scrollMax("timerScroll"), 0.5f)
        composeTestRule.onNodeWithText(confirm120).assertIsDisplayed()
        composeTestRule.onNodeWithText("30 分钟").assertIsDisplayed()
        // 再次点击输入框（收起标记清除）→ 悬浮键盘重新弹起时兜底余量恢复：可滚到键盘上方
        composeTestRule.onNode(hasSetTextAction()).performClick()
        composeTestRule.waitForIdle()
        assertTrue("再次点击输入框后应恢复悬浮键盘兜底余量", scrollMax("timerScroll") > 0f)
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        val coveredBottom = composeTestRule.onNodeWithText(confirm120)
            .getUnclippedBoundsInRoot().bottom
        assertTrue(
            "恢复兜底后应能滚到键盘（上沿 ${keyboardTop.value}dp）上方，实际 bottom=$coveredBottom",
            coveredBottom <= keyboardTop,
        )
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun `docked viewport shrink then expand dismisses reserve and resets scroll`() {
        // docked 键盘通过容器 imePadding 压缩/恢复视口：弹起（视口变小）不收起；收起（视口回升）置收起标记并回调滚回顶部
        var imeHeight by mutableStateOf(0.dp)
        var dockedHideEvents = 0
        val containerHeight = 680.dp
        composeTestRule.setContent {
            MaterialTheme {
                val imePx = with(LocalDensity.current) { imeHeight.roundToPx() }
                Box(modifier = Modifier.size(width = 480.dp, height = containerHeight)) {
                    PlayerSidePaneContainer(
                        compact = false,
                        onCollapse = {},
                        imeInsets = WindowInsets(0, 0, 0, imePx),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val scrollState = rememberScrollState()
                            val scope = rememberCoroutineScope()
                            val viewportHeight = maxHeight
                            val reserve = sleepTimerImeReserveHeight(viewportHeight)
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("timerScroll")
                                    .verticalScroll(scrollState),
                            ) {
                                SleepTimerSheet(
                                    remainSec = null,
                                    totalMin = null,
                                    finishChapter = false,
                                    finishDefault = false,
                                    lastMin = 120,
                                    endOfChapter = false,
                                    onSelectMinutes = { _, _ -> },
                                    onToggleFinish = {},
                                    onCancel = {},
                                    onDismiss = {},
                                    inline = true,
                                    inlineImeReserve = reserve,
                                    viewportHeight = viewportHeight,
                                    onDockedKeyboardHide = {
                                        dockedHideEvents++
                                        scope.launch { scrollState.scrollTo(0) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("自定义").performClick()
        composeTestRule.waitForIdle()
        assertTrue("聚焦后应有可滚余量", scrollMax("timerScroll") > 0f)
        assertEquals("首次组合不应误触发 docked 收起", 0, dockedHideEvents)
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        // docked 键盘弹起：视口由 632dp 压到 412dp → 不置收起标记，余量仍在（仍可滚）
        composeTestRule.runOnIdle { imeHeight = 220.dp }
        composeTestRule.waitForIdle()
        assertEquals("视口变小（键盘弹起）不应误判收起", 0, dockedHideEvents)
        assertTrue("视口变小后余量应保持", scrollMax("timerScroll") > 0f)
        composeTestRule.onNodeWithTag("timerScroll")
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 10_000f) }
        composeTestRule.waitForIdle()
        // docked 键盘收起：视口回升 → 置收起标记、余量归零、回调滚回顶部
        composeTestRule.runOnIdle { imeHeight = 0.dp }
        composeTestRule.waitForIdle()
        assertEquals(1, dockedHideEvents)
        assertEquals(0f, scrollMax("timerScroll"), 0.5f)
        composeTestRule.onNodeWithText("30 分钟").assertIsDisplayed()
        composeTestRule.onNodeWithText("开始定时（120 分钟）").assertIsDisplayed()
    }

    private fun scrollMax(tag: String): Float =
        composeTestRule.onNodeWithTag(tag).fetchSemanticsNode()
            .config[SemanticsProperties.VerticalScrollAxisRange].maxValue()

    private fun assertDpEquals(expected: Dp, actual: Dp) {
        assertEquals(expected.value, actual.value, 0.5f)
    }

    private companion object {
        val IME_DP = 120.dp
        val AUX_BAR_DP = 48.dp
        val FLOATING_IME_DP = 300.dp
    }
}
