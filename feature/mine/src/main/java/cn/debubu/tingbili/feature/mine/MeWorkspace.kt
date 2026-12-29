package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/**
 * 「我的」宽屏工作区纯函数集（旧右栏概览仪表盘已随三区重设计删除，见 MINE_LANDSCAPE_SWITCH_REDESIGN T3）：
 * 左面板账号头紧凑档的收听时长分行展示与缓存占比，均为无副作用纯函数。
 */

/** 宽窗左面板紧凑资料头收听时长展示：标签与数值分开，避免窄左栏单行省略把数值截掉。 */
internal data class CompactListenDisplay(
    val label: String,
    val value: String?,
)

internal fun compactListenDisplay(totalListenMs: Long): CompactListenDisplay {
    if (totalListenMs <= 0L) {
        return CompactListenDisplay(label = "开始收听，积累你的收听时长", value = null)
    }
    val hours = totalListenMs / 3600000.0
    val number = if (hours >= 1.0) "%.1f".format(Locale.ROOT, hours) else (totalListenMs / 60000).toString()
    val unit = if (hours >= 1.0) "小时" else "分钟"
    return CompactListenDisplay(label = "已累计听视频", value = "$number $unit")
}

/**
 * 横屏「我的」头块变体 C（卡片紧凑，用户决议）收听时长单行门控（以卡内统计行可用宽计，已扣卡边距 12×2）：
 * ≥240dp（L 左栏可用约 272dp、XL 约 312dp）统计标签+数值同行；<240dp（H 232dp 左栏可用约 192dp）
 * 退标签/数值分行，沿 [compactListenDisplay] 防截断口径——窄宽下单行必先截数值尾字。
 * 未登录时统计行尾还有 20dp chevron 占位，比较前先扣除（已登录无尾标不扣）。
 */
internal val MINE_HEADER_STATS_SINGLE_LINE_MIN_WIDTH = 240.dp

/** 变体 C 统计行尾 chevron 宽（未登录态，见 MeCompactHeader 统计行尾标）。 */
internal val MINE_HEADER_CHEVRON_WIDTH = 20.dp

/**
 * 变体 C 统计行是否单行（纯函数，容器约束判定，不看方向/设备）：
 * [statsAvailableWidth] 为卡内可用宽；未登录（[isLoggedIn]=false）时再扣 chevron 20dp 后与门控比较。
 */
internal fun mineHeaderStatsSingleLine(statsAvailableWidth: Dp, isLoggedIn: Boolean): Boolean {
    val effectiveWidth = if (isLoggedIn) statsAvailableWidth else statsAvailableWidth - MINE_HEADER_CHEVRON_WIDTH
    return effectiveWidth >= MINE_HEADER_STATS_SINGLE_LINE_MIN_WIDTH
}

/** 音频/图片/字幕缓存总占用对上限的比例（0..1），上限非法/空缓存回 0，不产生 NaN。 */
internal fun cacheUsageFraction(cacheBytes: Long, cacheMaxMb: Int): Float {
    if (cacheBytes <= 0L || cacheMaxMb <= 0) return 0f
    val capBytes = cacheMaxMb.toLong() * 1024L * 1024L
    return (cacheBytes.toDouble() / capBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}
