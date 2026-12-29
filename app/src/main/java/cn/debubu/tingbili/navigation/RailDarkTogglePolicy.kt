package cn.debubu.tingbili.navigation

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 导航轨底明暗钮矮窗门控（审查 P1-1）：轨底钮以覆盖层置于轨列底部，与四签居中组同列；
 * 窗口矮到居中组下沿侵入钮区（底部 56dp）时会遮挡「我的」签，故以纯函数门控隐藏。
 *
 * 项高推导（锁定版 `NavigationSuiteScaffold 1.5.0` → `NavigationRailItem`）：
 * 项内容高 = 图标 24dp + 图标/标签间距与内边距（固定）+ 标签文本行高；
 * 标签 `labelMedium` 行高 16dp 随 fontScale 线性缩放，图标与间距不缩放。
 * 以 fontScale=1.0 真机实测 60dp/项反推固定部分 44dp，故单项高 ≈ 44 + 16×fontScale（下限 56dp 由 minHeight 兜底，
 * fontScale<1 时按 1.0 计）。四签居中组高 G = 4×单项高。
 *
 * 门控条件（要求组下沿距钮区顶 ≥16dp 安全余量，钮区 = 底部内边距 8 + 热区 48 = 56dp）：
 *   (H + G)/2 ≤ H − 56 − 16   ⇔   H ≥ G + 144   （H 为窗口高，G=176+64×scale）
 * 即 H ≥ 320 + 64×max(1, fontScale)（dp）：fontScale 1.0 时 ≥384dp（407dp 横屏手机显示，组下沿距钮区顶约 27.5dp），
 * 1.3 时 ≥403.2dp、1.5 时 ≥416dp（矮窗在 407dp 下隐藏）、2.0 时 ≥448dp。
 * 不满足时钮不组合（零占位、不挤压四签）；矮窗下竖屏头钮仍可切换，属已接受的随轨存废口径（Q-H9）。
 */
internal fun shouldShowRailDarkToggle(windowHeightDp: Dp, fontScale: Float): Boolean {
    val scale = maxOf(1f, fontScale)
    val minHeight = 320.dp + 64.dp * scale
    return windowHeightDp >= minHeight
}
