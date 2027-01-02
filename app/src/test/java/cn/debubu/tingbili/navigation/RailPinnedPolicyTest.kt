package cn.debubu.tingbili.navigation

import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.resolvePanePolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏导航轨恒显政策回归（用户裁决 Q1/Q10/Q11）：
 * - Expanded（≥840dp，L/H/XL）全站常显，仅 PlayerRoute 例外；登录页也常显；字号不门控轨；
 * - M（600–839）/ Compact（<600）不套用，railPinned 恒假；
 * - 页签点击行为：我的域「我的」自指忽略；非 tabs 先 pop 回 MainTabs，栈底无 MainTabs 时 navigate 兜底。
 */
class RailPinnedPolicyTest {

    private fun window(width: Int, height: Int, fontScale: Float = 1f): AppWindowLayout {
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
            panePolicy = resolvePanePolicy(
                widthDp = width.dp,
                heightDp = height.dp,
                fontScale = fontScale,
            ),
        )
    }

    @Test
    fun `expanded windows pin rail on all non player routes`() {
        val routes = listOf(
            MainTabsRoute,
            FavoriteFolderRoute(1L),
            VideoDetailRoute("BV1"),
            VideoCommentsRoute("BV1", aid = 1L),
            VideoCommentRepliesRoute(aid = 1L, root = 2L),
            UpSpaceRoute(3L),
            LoginRoute,
            SettingsRoute,
            AppearanceRoute,
            BiliFavoritesRoute,
            BiliHistoryRoute,
            BiliToviewRoute,
            BiliFavDetailRoute(1L, "t"),
            null,
        )
        for (window in listOf(window(904, 407), window(1280, 800), window(1600, 1000))) {
            routes.forEach { route ->
                assertTrue("$route on ${window.widthDp}x${window.heightDp}", resolveRailPinned(window, route))
            }
        }
    }

    @Test
    fun `player route is the only expanded exception`() {
        for (window in listOf(window(904, 407), window(1280, 800), window(1600, 1000))) {
            assertFalse(resolveRailPinned(window, PlayerRoute))
        }
    }

    @Test
    fun `medium and compact windows never pin rail`() {
        val routes = listOf(
            MainTabsRoute,
            FavoriteFolderRoute(1L),
            VideoDetailRoute("BV1"),
            LoginRoute,
            SettingsRoute,
        )
        for (window in listOf(window(720, 1280), window(412, 904))) {
            routes.forEach { route ->
                assertFalse("$route on ${window.widthDp}x${window.heightDp}", resolveRailPinned(window, route))
            }
        }
    }

    @Test
    fun `expanded 2x still pins rail because font scale does not gate navigation rail`() {
        val x2 = window(904, 407, fontScale = 2.0f)
        assertTrue(resolveRailPinned(x2, FavoriteFolderRoute(1L)))
        assertFalse(resolveRailPinned(x2, PlayerRoute))
    }

    @Test
    fun `rail tab action pops or navigates for non tabs and ignores mine self click`() {
        assertEquals(RailTabAction.Ignore, resolveRailTabAction(3, mineDomainRail = true, inTabs = false, mainTabsInBackStack = true))
        assertEquals(RailTabAction.SwitchPage, resolveRailTabAction(0, mineDomainRail = false, inTabs = true, mainTabsInBackStack = true))
        assertEquals(RailTabAction.PopToTabs, resolveRailTabAction(1, mineDomainRail = false, inTabs = false, mainTabsInBackStack = true))
        assertEquals(RailTabAction.PopToTabs, resolveRailTabAction(2, mineDomainRail = true, inTabs = false, mainTabsInBackStack = true))
        assertEquals(RailTabAction.NavigateTabs, resolveRailTabAction(1, mineDomainRail = false, inTabs = false, mainTabsInBackStack = false))
    }

    @Test
    fun `home keywords intercept gate covers only destination leaving rail actions`() {
        // L-06 剩余绕过：只有 Pop/Navigate 会 pop 掉推荐词条目，须先经丢弃确认；
        // Ignore（我的域点「我的」自指 no-op）与 SwitchPage（MainTabs 内切页）不离开、不拦截。
        assertTrue(shouldInterceptRailTabForHomeKeywords(RailTabAction.PopToTabs))
        assertTrue(shouldInterceptRailTabForHomeKeywords(RailTabAction.NavigateTabs))
        assertFalse(shouldInterceptRailTabForHomeKeywords(RailTabAction.Ignore))
        assertFalse(shouldInterceptRailTabForHomeKeywords(RailTabAction.SwitchPage))
        // 与动作裁决组合：我的域轨点其他页签为 Pop（拦截），点「我的」为 Ignore（放行 no-op）
        assertTrue(
            shouldInterceptRailTabForHomeKeywords(
                resolveRailTabAction(1, mineDomainRail = true, inTabs = false, mainTabsInBackStack = true),
            ),
        )
        assertFalse(
            shouldInterceptRailTabForHomeKeywords(
                resolveRailTabAction(3, mineDomainRail = true, inTabs = false, mainTabsInBackStack = true),
            ),
        )
    }
}
