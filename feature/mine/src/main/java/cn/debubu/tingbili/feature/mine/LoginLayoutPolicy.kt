package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 登录页版式纯策略（ADAPTIVE_REFLOW_PLAN §3 页 27 / §10.27）：
 * - Single：单列居中 max 520（S/M/2x/窄 H）；
 * - CompactWide：H 紧凑双栏（容器 ≥720dp 且 fontScale ≤1.3）；IME 弹出时由
 *   [shouldHideLoginBrandPane] 只隐藏左品牌侧栏、登录卡保留在同一组合槽位（避免切分支丢焦点导致 IME 抖动）；
 * - Wide：L 双栏（容器 ≥840dp、非矮窗、fontScale ≤1.3）。
 *
 * 只按容器宽 / 窗口高 / 字体缩放判断，不读方向/设备。
 */
enum class LoginLayoutMode { Single, CompactWide, Wide }

internal val LOGIN_WIDE_MIN_WIDTH: Dp = 840.dp
internal val LOGIN_COMPACT_WIDE_MIN_WIDTH: Dp = 720.dp
internal const val LOGIN_MAX_FONT_SCALE = 1.3f
internal val LOGIN_SINGLE_MAX_WIDTH: Dp = 520.dp
internal val LOGIN_CARD_MAX_WIDTH: Dp = 480.dp
internal val LOGIN_WIDE_MAX_WIDTH: Dp = 1280.dp
internal val LOGIN_WIDE_LEFT_MAX: Dp = 420.dp
internal val LOGIN_COMPACT_LEFT_MIN: Dp = 260.dp
internal val LOGIN_COMPACT_LEFT_MAX: Dp = 300.dp
internal const val LOGIN_WIDE_LEFT_FRACTION = 0.42f
internal const val LOGIN_COMPACT_LEFT_FRACTION = 0.31f

/** 按容器宽 / 矮窗 / 字体缩放决定登录页版式（IME 不切换版式，只影响 H 左栏显隐）。 */
internal fun resolveLoginLayout(
    containerWidth: Dp,
    compactHeight: Boolean,
    fontScale: Float,
): LoginLayoutMode {
    if (fontScale > LOGIN_MAX_FONT_SCALE) return LoginLayoutMode.Single
    return if (compactHeight) {
        if (containerWidth < LOGIN_COMPACT_WIDE_MIN_WIDTH) {
            LoginLayoutMode.Single
        } else {
            LoginLayoutMode.CompactWide
        }
    } else {
        if (containerWidth >= LOGIN_WIDE_MIN_WIDTH) LoginLayoutMode.Wide else LoginLayoutMode.Single
    }
}

/**
 * H 紧凑双栏且 IME 弹出时只隐藏左品牌栏，右登录卡占满剩余宽并保持同一组合槽位；
 * L Wide 保持双栏（IME 只影响右侧滚动/整页 imePadding）。
 */
internal fun shouldHideLoginBrandPane(mode: LoginLayoutMode, imeVisible: Boolean): Boolean =
    mode == LoginLayoutMode.CompactWide && imeVisible

/**
 * 双栏左侧品牌栏宽：
 * - Wide：整体内容先封顶 1280dp，再取 42% 且不超过 420dp；
 * - CompactWide：容器 31% 夹在 260–300dp（H 904 约 280）；
 * - Single：0dp。
 */
internal fun resolveLoginLeftPaneWidth(containerWidth: Dp, mode: LoginLayoutMode): Dp = when (mode) {
    LoginLayoutMode.Wide -> {
        val contentWidth = containerWidth.coerceAtMost(LOGIN_WIDE_MAX_WIDTH)
        (contentWidth * LOGIN_WIDE_LEFT_FRACTION).coerceAtMost(LOGIN_WIDE_LEFT_MAX)
    }
    LoginLayoutMode.CompactWide ->
        (containerWidth * LOGIN_COMPACT_LEFT_FRACTION).coerceIn(
            LOGIN_COMPACT_LEFT_MIN,
            LOGIN_COMPACT_LEFT_MAX,
        )
    LoginLayoutMode.Single -> 0.dp
}
