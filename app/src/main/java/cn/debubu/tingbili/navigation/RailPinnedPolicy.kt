package cn.debubu.tingbili.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass

/**
 * 横屏导航轨恒显判定（纯函数单点，用户裁决 Q1/Q10/Q11）：
 * - 仅 Expanded 档（窗口宽 ≥840dp，L/H/XL）常显，全站所有路由唯一例外为全屏播放页 `PlayerRoute`；
 * - 登录页也常显；字号不门控导航轨（Expanded 2x 仍显）；
 * - M（600–839）与 S（<600）不套用，railPinned 恒假（由既有 inTabs/mineDomainRail 决定）。
 */
internal fun resolveRailPinned(window: AppWindowLayout, route: Any?): Boolean =
    resolveRailPinned(window, isPlayerDestination = route is PlayerRoute)

internal fun resolveRailPinned(window: AppWindowLayout, isPlayerDestination: Boolean): Boolean =
    window.widthClass == WindowWidthClass.Expanded && !isPlayerDestination

/** 当前 destination 是否全屏播放页（唯一不显轨页面）。 */
internal fun isPlayerDestination(destination: NavDestination?): Boolean =
    destination?.hierarchy?.any { it.hasRoute<PlayerRoute>() } == true

/** 轨页签点击行为（纯函数，可单测）。 */
internal enum class RailTabAction { Ignore, SwitchPage, PopToTabs, NavigateTabs }

/**
 * 轨页签点击裁决：
 * - 我的域三区成立时点「我的」自指无反应（沿用 Q8）；
 * - 已在 MainTabs：沿既有切页（首页双击回顶不变）；
 * - 非 tabs（二级/详情页）：先 pop 回 MainTabs 再切页；栈底无 MainTabs（冷启深链）走 navigate 兜底。
 */
internal fun resolveRailTabAction(
    page: Int,
    mineDomainRail: Boolean,
    inTabs: Boolean,
    mainTabsInBackStack: Boolean,
): RailTabAction = when {
    mineDomainRail && page == 3 -> RailTabAction.Ignore
    inTabs -> RailTabAction.SwitchPage
    mainTabsInBackStack -> RailTabAction.PopToTabs
    else -> RailTabAction.NavigateTabs
}

internal fun NavHostController.hasMainTabsInBackStack(): Boolean = try {
    getBackStackEntry(MainTabsRoute)
    true
} catch (_: Exception) {
    false
}

/** 执行轨页签点击的栈操作（切页由调用方在返回后执行）。 */
internal fun NavHostController.prepareMainTabsDestination(action: RailTabAction) {
    when (action) {
        RailTabAction.PopToTabs -> popBackStack(MainTabsRoute, inclusive = false)
        RailTabAction.NavigateTabs -> navigate(MainTabsRoute) { popUpTo(0) }
        RailTabAction.SwitchPage, RailTabAction.Ignore -> Unit
    }
}

/**
 * 轨签点击是否会离开并销毁当前栈顶条目（L-06 剩余绕过门控）：仅 PopToTabs/NavigateTabs
 * 弹出栈顶（含推荐词页）；Ignore（我的域点「我的」自指）不导航、SwitchPage（已在 MainTabs
 * 内切页）不离开当前目的地，二者均不拦截——Ignore 若拦截会为纯 no-op 点击弹丢弃确认。
 */
internal fun shouldInterceptRailTabForHomeKeywords(action: RailTabAction): Boolean =
    action == RailTabAction.PopToTabs || action == RailTabAction.NavigateTabs

/**
 * 轨签切换的无守卫执行体（两步语义单点）：先 [prepareMainTabsDestination] 栈操作
 * （Pop/Navigate/Switch 的 no-op 区分在内层），再切 pager——首页走调用方传入的
 * homeTabClick（双击回顶计时归其实例），其余页走 scrollToPage。确认丢弃后由本函数
 * 完整重演「先 pop 再切页」，不得只 pop 不切页；Ignore 直接返回不触碰栈与 pager。
 */
internal fun executeRailTabDestination(
    navController: NavHostController,
    action: RailTabAction,
    page: Int,
    onHomeTabClick: () -> Unit,
    scrollToPage: (Int) -> Unit,
) {
    if (action == RailTabAction.Ignore) return
    navController.prepareMainTabsDestination(action)
    if (page == 0) onHomeTabClick() else scrollToPage(page)
}
