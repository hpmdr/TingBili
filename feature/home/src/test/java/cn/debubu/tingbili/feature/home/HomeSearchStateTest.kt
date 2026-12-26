package cn.debubu.tingbili.feature.home

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 回归：首页搜索框曾因「外部 input + TextFieldState 双向同步」竞态，
 * 在切 Tab 返回/转屏恢复后把输入框覆盖成空串（列表关键词还在，占位符显示“当前搜索：xxx”）。
 * 现在 TextFieldState 是唯一状态源，非编辑态只允许 keyword 单向兜底对齐。
 */
@RunWith(RobolectricTestRunner::class)
class HomeSearchStateTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `unfocused field follows keyword after initial load`() {
        var keyword by mutableStateOf("")
        lateinit var fieldState: TextFieldState
        composeTestRule.setContent {
            TingBiliTheme {
                val state = rememberHomeSearchState(keyword = keyword, inputFocused = false)
                SideEffect { fieldState = state }
                BasicTextField(state = state, modifier = Modifier)
            }
        }
        composeTestRule.runOnIdle { keyword = "8090神仙打架第三季" }
        composeTestRule.waitForIdle()
        assertEquals("8090神仙打架第三季", fieldState.text.toString())
    }

    @Test
    fun `field keeps keyword after state restoration`() {
        val restorationTester = StateRestorationTester(composeTestRule)
        lateinit var fieldState: TextFieldState
        restorationTester.setContent {
            TingBiliTheme {
                val state = rememberHomeSearchState(keyword = "8090神仙打架第三季", inputFocused = false)
                SideEffect { fieldState = state }
                BasicTextField(state = state, modifier = Modifier)
            }
        }
        composeTestRule.waitForIdle()
        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
        assertEquals("8090神仙打架第三季", fieldState.text.toString())
    }

    @Test
    fun `focused field keeps draft when keyword changes`() {
        var keyword by mutableStateOf("原关键词")
        lateinit var fieldState: TextFieldState
        composeTestRule.setContent {
            TingBiliTheme {
                val state = rememberHomeSearchState(keyword = keyword, inputFocused = true)
                SideEffect { fieldState = state }
                BasicTextField(state = state, modifier = Modifier)
            }
        }
        composeTestRule.runOnIdle {
            fieldState.setTextAndPlaceCursorAtEnd("编辑中的草稿")
            keyword = "新的提交词"
        }
        composeTestRule.waitForIdle()
        assertEquals("编辑中的草稿", fieldState.text.toString())
    }
}
