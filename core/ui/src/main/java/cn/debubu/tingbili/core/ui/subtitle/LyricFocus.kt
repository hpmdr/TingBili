package cn.debubu.tingbili.core.ui.subtitle

/** 字幕视口形态：全屏走像素距离焦点，小卡走行号距离 + 克制缩放。 */
enum class SubtitleVariant { FULLSCREEN, MINI }

/**
 * 字幕视口配置，全屏与小卡共用一套渲染但参数不同。
 *
 * [radiusPercent] 是全屏焦点半径占视口高度的百分比；小卡忽略它，固定用 2 行。
 * [scaleMaxPercent] 是全屏当前行最大缩放；小卡固定 0.96~1.04。
 */
data class SubtitleFocusConfig(
    val variant: SubtitleVariant,
    val anchorRatioPercent: Int = 33,
    val radiusPercent: Int = 40,
    val scaleMinPercent: Int = 88,
    val scaleMaxPercent: Int = 114,
    val sweep: Boolean = true,
    val edgeFade: Boolean = true,
    val miniGradient: Boolean = true,
    val showAnchorLine: Boolean = false,
) {
    val scaleMin: Float
        get() = if (variant == SubtitleVariant.MINI) 0.96f else scaleMinPercent / 100f

    val scaleMax: Float
        get() = if (variant == SubtitleVariant.MINI) 1.04f else scaleMaxPercent / 100f
}

/**
 * 焦点权重：离锚线越近越接近 1，smoothstep 让边缘平滑归零。
 * 纯函数无 Compose 依赖，便于 JVM 单测穷举边界。
 */
object LyricFocusMath {
    fun weight(distancePx: Float, radiusPx: Float): Float {
        if (radiusPx <= 0f) return 0f
        val t = (1f - distancePx / radiusPx).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /** 行内扫光进度；无 endMs 时用下一行起点或默认 2.5s 兜底。 */
    fun lineProgress(positionMs: Long, startMs: Long, endMs: Long, fallbackEndMs: Long): Float {
        val end = if (endMs > startMs) endMs else fallbackEndMs
        if (end <= startMs) return 0f
        return ((positionMs - startMs).toFloat() / (end - startMs).toFloat()).coerceIn(0f, 1f)
    }
}
