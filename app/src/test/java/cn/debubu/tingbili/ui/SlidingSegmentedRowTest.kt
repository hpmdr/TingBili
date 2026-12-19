package cn.debubu.tingbili.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sms
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import cn.debubu.tingbili.core.ui.component.TingBiliSegmentOption
import cn.debubu.tingbili.core.ui.component.TingBiliSlidingSegmentedRow
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SlidingSegmentedRowTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `click moves selected semantics and calls back once`() {
        val chosen = mutableListOf<String>()
        composeTestRule.setContent {
            TingBiliTheme {
                var selected by remember { mutableStateOf("a") }
                TingBiliSlidingSegmentedRow(
                    options = listOf(
                        TingBiliSegmentOption("a", "甲"),
                        TingBiliSegmentOption("b", "乙", "小字说明"),
                        TingBiliSegmentOption("c", "丙"),
                    ),
                    selected = selected,
                    onSelect = {
                        selected = it
                        chosen += it
                    },
                )
            }
        }

        composeTestRule.onNodeWithText("甲").assertIsSelected()
        composeTestRule.onNodeWithText("乙").assertIsNotSelected()
        // 两行选项的小字应可见
        composeTestRule.onNodeWithText("小字说明").assertExists()

        composeTestRule.onNodeWithText("乙").performClick()

        composeTestRule.onNodeWithText("乙").assertIsSelected()
        composeTestRule.onNodeWithText("甲").assertIsNotSelected()
        assertEquals(listOf("b"), chosen)
    }

    @Test
    fun `disabled row is not enabled and click does not change selection`() {
        val chosen = mutableListOf<String>()
        composeTestRule.setContent {
            TingBiliTheme {
                var selected by remember { mutableStateOf("a") }
                TingBiliSlidingSegmentedRow(
                    options = listOf(
                        TingBiliSegmentOption("a", "甲"),
                        TingBiliSegmentOption("b", "乙"),
                    ),
                    selected = selected,
                    onSelect = {
                        selected = it
                        chosen += it
                    },
                    enabled = false,
                )
            }
        }

        composeTestRule.onNodeWithText("甲").assertIsNotEnabled()
        composeTestRule.onNodeWithText("乙").assertIsNotEnabled()
        // 禁用节点没有 click 语义动作，performClick 会抛断言错误；吞掉后验选择未变
        runCatching { composeTestRule.onNodeWithText("乙").performClick() }

        composeTestRule.onNodeWithText("甲").assertIsSelected()
        composeTestRule.onNodeWithText("乙").assertIsNotSelected()
        assertEquals(emptyList<String>(), chosen)
    }

    @Test
    fun `icon tab segments at fixed height move selection on click`() {
        val chosen = mutableListOf<String>()
        composeTestRule.setContent {
            TingBiliTheme {
                var selected by remember { mutableStateOf("sms") }
                TingBiliSlidingSegmentedRow(
                    options = listOf(
                        TingBiliSegmentOption("sms", "短信", icon = Icons.Filled.Sms),
                        TingBiliSegmentOption("key", "密码", icon = Icons.Filled.Key),
                    ),
                    selected = selected,
                    onSelect = {
                        selected = it
                        chosen += it
                    },
                    role = Role.Tab,
                    segmentHeight = 48.dp,
                )
            }
        }

        composeTestRule.onNodeWithText("短信").assertIsSelected()
        composeTestRule.onNodeWithText("密码").assertIsNotSelected()

        composeTestRule.onNodeWithText("密码").performClick()

        composeTestRule.onNodeWithText("密码").assertIsSelected()
        composeTestRule.onNodeWithText("短信").assertIsNotSelected()
        assertEquals(listOf("key"), chosen)
    }

    @Test
    fun `enabled row segments are enabled`() {
        composeTestRule.setContent {
            TingBiliTheme {
                TingBiliSlidingSegmentedRow(
                    options = listOf(
                        TingBiliSegmentOption("a", "甲"),
                        TingBiliSegmentOption("b", "乙"),
                    ),
                    selected = "a",
                    onSelect = {},
                )
            }
        }

        composeTestRule.onNodeWithText("甲").assertIsEnabled()
        composeTestRule.onNodeWithText("乙").assertIsEnabled()
    }
}
