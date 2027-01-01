package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * L-04/L-26 在途反馈（Robolectric + Compose）：登录态校验在途时账号头头像区显示小进度，
 * 横屏紧凑头与竖屏渐变头两档一致；不在途时不显示。不改变点击语义本身（本测只验进度节点）。
 */
@RunWith(RobolectricTestRunner::class)
class MeHeaderCheckingIndicatorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val session = BiliSession(sessdata = "SESS", biliJct = "JCT", uid = 42L, userName = "测试用户")

    private fun setHeader(compact: Boolean, checking: Boolean) {
        composeTestRule.setContent {
            TingBiliTheme {
                MeHeader(
                    darkTheme = false,
                    totalListenMs = 0L,
                    session = session,
                    onToggleDark = {},
                    onUserClick = {},
                    userClickEnabled = !checking,
                    checkingLoginValidity = checking,
                    compact = compact,
                    compactStatsAvailableWidth = 272.dp,
                )
            }
        }
    }

    @Test fun `portrait header shows checking indicator while checking`() {
        setHeader(compact = false, checking = true)
        composeTestRule.onNodeWithContentDescription("正在检查登录状态").assertIsDisplayed()
    }

    @Test fun `portrait header hides checking indicator when not checking`() {
        setHeader(compact = false, checking = false)
        composeTestRule.onAllNodesWithContentDescription("正在检查登录状态").assertCountEquals(0)
    }

    @Test fun `compact header shows checking indicator while checking`() {
        setHeader(compact = true, checking = true)
        composeTestRule.onNodeWithContentDescription("正在检查登录状态").assertIsDisplayed()
    }

    @Test fun `compact header hides checking indicator when not checking`() {
        setHeader(compact = true, checking = false)
        composeTestRule.onAllNodesWithContentDescription("正在检查登录状态").assertCountEquals(0)
    }
}
