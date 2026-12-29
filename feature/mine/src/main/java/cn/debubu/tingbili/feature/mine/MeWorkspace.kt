package cn.debubu.tingbili.feature.mine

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

/** 音频/图片/字幕缓存总占用对上限的比例（0..1），上限非法/空缓存回 0，不产生 NaN。 */
internal fun cacheUsageFraction(cacheBytes: Long, cacheMaxMb: Int): Float {
    if (cacheBytes <= 0L || cacheMaxMb <= 0) return 0f
    val capBytes = cacheMaxMb.toLong() * 1024L * 1024L
    return (cacheBytes.toDouble() / capBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}
