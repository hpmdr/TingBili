package cn.debubu.tingbili.core.ui.subtitle

import androidx.compose.ui.graphics.Color
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.ui.theme.lyricSweepSung

/**
 * 扫光双层配色：经典=暗底+主题色揭示；亮扫=整行先上主题色，同色相派生层盖过去
 *（浅色加深 / 深色提亮，见主题 [lyricSweepSung]）。纯函数，可单测。
 */
fun sweepPalette(
    style: SweepStyle,
    darkTheme: Boolean,
    primary: Color,
    dimUnsung: Color,
): Pair<Color, Color> = when (style) {
    SweepStyle.CLASSIC -> dimUnsung to primary
    SweepStyle.BRIGHT -> primary to lyricSweepSung(primary, darkTheme)
}

/** 字幕视口形态：全屏与小卡共用按视口比例的距离焦点，小卡使用固定锚点与克制缩放。 */
enum class SubtitleVariant { FULLSCREEN, MINI }

/**
 * 字幕视口配置，全屏与小卡共用一套渲染但参数不同。
 *
 * [radiusPercent] 是焦点半径占视口高度的百分比，全屏与小卡共用。
 * [scaleMaxPercent] 是全屏当前行最大缩放；小卡固定 0.96~1.04。
 */
data class SubtitleFocusConfig(
    val variant: SubtitleVariant,
    val anchorRatioPercent: Int = 33,
    val radiusPercent: Int = 60,
    val scaleMinPercent: Int = 88,
    val scaleMaxPercent: Int = 115,
    val sweep: Boolean = true,
    /** 行内扫光样式（默认经典） */
    val sweepStyle: SweepStyle = SweepStyle.CLASSIC,
    val edgeFade: Boolean = true,
    val miniGradient: Boolean = true,
    /** 静态歌词：无滚动/扫光动画，行切换直接闪现（默认关） */
    val staticMode: Boolean = false,
    val showAnchorLine: Boolean = false,
) {
    val scaleMin: Float
        get() = if (variant == SubtitleVariant.MINI) 0.96f else scaleMinPercent / 100f

    val scaleMax: Float
        get() = if (variant == SubtitleVariant.MINI) 1.04f else scaleMaxPercent / 100f
}

/**
 * 焦点权重：离锚线越近越接近 1，smoothstep 让边缘平滑归零。
 * 与 temp/lyric-scroll-demo.html 组合模式（⑤）同一公式：
 * t = clamp(1 - d / R)，e = t²(3 - 2t)。
 * d 取行中心到锚线的像素距离，R 取视口高度的百分比。
 * 纯函数无 Compose 依赖，便于 JVM 单测穷举边界。
 */
object LyricFocusMath {
    /**
     * 焦点权重更新阈值（S3-1(2)）：抖动小于此值不写 State，挡掉无意义重组。
     * 0.005 对应 scale ~0.001、alpha ~0.004，低于视觉阈值；经 followFactor 放大后
     * 约 4px 锚点残留（与 scroll 死区 0.5px 同量级，可接受）。
     */
    const val FOCUS_EPSILON = 0.005f

    /**
     * 扫光亮字层辉光模糊半径（px）。Skia 对整行文字做模糊，每帧烧 RenderThread；
     * 8→4 降一半（真机 jiffies A/B 待补），视觉保留一圈光晕。0 为完全关闭。
     */
    const val SWEEP_GLOW_BLUR_PX = 4f

    /**
     * 非锚定行权重上限：行顶未贴锚线时焦点封顶于此（见 [anchoredFocus]）。
     * 扫光未唱底色与它同源（= 邻行封顶色），扫过/未扫过才连贯。
     */
    const val NON_CURRENT_WEIGHT_MAX = 0.5f

    /** 权重变化是否值得写回（触发重组）；相等/微抖返回 false */
    fun focusChanged(old: Float, new: Float, eps: Float = FOCUS_EPSILON): Boolean =
        kotlin.math.abs(new - old) > eps

    fun weight(distancePx: Float, radiusPx: Float): Float {
        if (radiusPx <= 0f) return 0f
        val t = (1f - distancePx / radiusPx).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    /**
     * 连续跟随时间常数（1/s）：demo ⑤ 原为 8（切行约 0.66s 收敛到 0.5px，期间每帧
     * 滚动+权重写回形成 1–2s 的 main/RenderThread 尖峰）。提到 16 后约 0.33s 收敛
     * （100px 偏差 60fps 约 20 帧），单帧步进 ~23% 仍平滑无跳变，尖峰帧数减半。
     */
    const val FOLLOW_TIME_CONSTANT = 16f

    /**
     * 连续跟随系数：指数逼近 k = 1 - exp(-dt * [timeConstant])。
     * 滚动位移与焦点权重都从同一几何推导，保持同相。
     */
    fun followFactor(
        dtSeconds: Float,
        timeConstant: Float = FOLLOW_TIME_CONSTANT,
    ): Float {
        if (dtSeconds <= 0f) return 0f
        val rate = if (timeConstant > 0f) timeConstant else FOLLOW_TIME_CONSTANT
        return (1f - kotlin.math.exp(-dtSeconds * rate)).coerceIn(0f, 1f)
    }

    /**
     * 锚定增益焦点：以 [base]（行中心距离权重）封顶 [NON_CURRENT_WEIGHT_MAX] 为底，
     * 再按行顶到锚线的距离 [topDistancePx] 在一个行高（[rowExtentPx]）内连续增益到 1。
     * 滚动跟随把当前行**行顶**对齐锚线，所以增益纯由几何决定：停稳时只有当前行
     * 增益满格、邻行增益归零（与旧的「当前锁 1、其余封顶 0.5」定版值逐行一致），
     * 滚动途中进出行全程连续（无 idx 条件跳变）；硬定位跳转时几何瞬移、增益同帧到位。
     * [rowExtentPx] ≤ 0（尚未量测）只给封顶值。
     */
    fun anchoredFocus(base: Float, topDistancePx: Float, rowExtentPx: Float): Float {
        val capped = base.coerceAtMost(NON_CURRENT_WEIGHT_MAX)
        if (rowExtentPx <= 0f) return capped
        val boost = weight(kotlin.math.abs(topDistancePx), rowExtentPx)
        return capped + (1f - capped) * boost
    }

    /** 行内扫光进度；无 endMs 时用下一行起点或默认 2.5s 兜底。 */
    fun lineProgress(positionMs: Long, startMs: Long, endMs: Long, fallbackEndMs: Long): Float {
        val end = if (endMs > startMs) endMs else fallbackEndMs
        if (end <= startMs) return 0f
        return ((positionMs - startMs).toFloat() / (end - startMs).toFloat()).coerceIn(0f, 1f)
    }

    /**
     * 带偏移的扫光进度：解决“整体平移时间轴会导致行首跳变（前几个字直接点亮）”。
     *
     * - leadMs > 0（提前）：压缩分母，扫光提前 lead 完成、行首恒为 0。
     *   起点不跳变，中段跑得稍快，行尾提前亮满等下一句（SPlayer 同款 BUFFER_RATIO 思路）。
     * - leadMs <= 0（延后/关闭）：整体后移，行首自然钳在 0，无跳变。
     *
     * 有效时长下限为整行的 1/4：短句配大提前量时最多 4 倍速扫完，不会一进 cutting 瞬满。
     */
    fun sweepProgress(
        positionMs: Long,
        startMs: Long,
        endMs: Long,
        fallbackEndMs: Long,
        leadMs: Long,
    ): Float {
        val windowStart = sweepWindowStartMs(startMs, leadMs)
        val windowEnd = sweepWindowEndMs(startMs, endMs, fallbackEndMs, leadMs)
        val duration = windowEnd - windowStart
        if (duration <= 0L) return 0f
        return ((positionMs - windowStart).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
}
