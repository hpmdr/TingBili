package cn.debubu.tingbili.navigation

import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.WindowWidthClass
import cn.debubu.tingbili.core.ui.adaptive.rememberAppWindowLayout

/**
 * 主导航的单一尺寸决策点：按窗口宽度尺寸类映射导航形态（官方 Window Size Class 断点）。
 *
 * - Compact（<600dp，手机竖屏/折叠外屏/小分屏窗）：底部导航栏
 * - Medium 以上（≥600dp，平板竖/横屏、折叠内屏、手机横屏）：收起式导航轨（80dp，图标上文字下）
 *
 * 不用展开宽轨（220dp）：Expanded 段里只有 4 个一级目的地、标签短，220dp 在手机横屏（904dp 窗宽）
 * 会占约 1/4 宽度。目的地变多再按 Large 段重新评估。
 *
 * 只在壳根部调用一次（现在委托 [rememberAppWindowLayout] 统一读取窗口尺寸），
 * 结果显式下发 MainActivity / MainTabsScaffold，禁止各页面再自行读尺寸类做布局决策
 * （叶子组件用自身约束，见 core.ui.centeredContentWidth）。
 */
fun AppWindowLayout.navigationSuiteType(): NavigationSuiteType = when (widthClass) {
    WindowWidthClass.Compact -> NavigationSuiteType.NavigationBar
    WindowWidthClass.Medium, WindowWidthClass.Expanded -> NavigationSuiteType.NavigationRail
}

/**
 * 高度档单点决策（与宽度决策并列，见 ADAPTIVE_PLAN 二期 C）：
 * Compact 高（<480dp）= 手机横屏（16:9~21:9 高均 320~430dp）与竖屏分屏矮窗；
 * 平板横屏高 600~840dp 属 Medium，不触发。矮窗时顶栏滚动收起、subtitle 单行化；
 * ≥480dp 行为与改前一致。官方示例即以此分界决定是否显示 TopAppBar。
 */
@Composable
fun rememberIsCompactHeight(): Boolean = rememberAppWindowLayout().heightCompact

@Composable
fun rememberMainNavigationSuiteType(): NavigationSuiteType =
    rememberAppWindowLayout().navigationSuiteType()
