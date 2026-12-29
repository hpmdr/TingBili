package cn.debubu.tingbili.navigation

/**
 * 横屏宽屏（轨形态）贴边坨位置政策：全部纯函数（px 入参），可单测。
 *
 * 位置以「沿可用高的比例」[fractionY] 保存（0=顶、1=底），不存像素：
 * 旋转/改窗高后按比例重算并钳制（见 [fractionToTopPx]）。
 * 吸附档位每 1/8 一档，松手就近吸附；档位中点并列时向上取（见 [snapFraction]）。
 * 展开条按坨中心对齐再双向钳制（见 [expandedTopPx]）。
 */
internal const val LANDSCAPE_BLOB_DEFAULT_FRACTION_Y = 0.65f

/** 吸附/步进档距：可用高的 1/8（无障碍「上移/下移一档」同距）。 */
internal const val LANDSCAPE_BLOB_SNAP_STEP_FRACTION = 0.125f

/**
 * 右缘系统侧边返回手势预留内缩（px，默认 0 不内缩）。
 * 与系统返回手势争指为已知未验证风险；真机证实争指后再在此调 4–8dp 等值（px 随密度在调用方换算）。
 */
internal const val LANDSCAPE_BLOB_EDGE_INSET_PX = 0f

/** 比例钳制到 0..1；NaN（存档损坏兜底）回默认位。 */
internal fun clampBlobFraction(fraction: Float): Float =
    if (fraction.isNaN()) LANDSCAPE_BLOB_DEFAULT_FRACTION_Y else fraction.coerceIn(0f, 1f)

/** 可用高不足以放下坨：退化为贴顶（返回 0），比例不变（窗高恢复后自动复位）。 */
internal fun blobMaxTopPx(availHeightPx: Float, blobHeightPx: Float): Float =
    (availHeightPx - blobHeightPx).coerceAtLeast(0f)

/** 比例 → 坨顶 px（相对内容区可用高顶部）；矮窗退化时恒 0。 */
internal fun fractionToTopPx(fraction: Float, availHeightPx: Float, blobHeightPx: Float): Float =
    clampBlobFraction(fraction) * blobMaxTopPx(availHeightPx, blobHeightPx)

/** 坨顶 px → 比例（松手落点换算）；退化窗高 → 0。 */
internal fun topPxToFraction(topPx: Float, availHeightPx: Float, blobHeightPx: Float): Float {
    val maxTop = blobMaxTopPx(availHeightPx, blobHeightPx)
    return if (maxTop <= 0f) 0f else (topPx / maxTop).coerceIn(0f, 1f)
}

/**
 * 就近吸附到 1/8 档位；恰在两档中点时向上（floor(x+0.5)，避免 roundToInt 的平局实现差异）。
 */
internal fun snapBlobFraction(fraction: Float): Float {
    val scaled = clampBlobFraction(fraction) / LANDSCAPE_BLOB_SNAP_STEP_FRACTION
    val snappedIndex = kotlin.math.floor(scaled + 0.5f).toInt()
    return (snappedIndex * LANDSCAPE_BLOB_SNAP_STEP_FRACTION).coerceIn(0f, 1f)
}

/** 无障碍/键盘步进：先吸附到当前最近档，再沿方向走一档（[direction] -1=上移、+1=下移）。 */
internal fun stepBlobFraction(fraction: Float, direction: Int): Float =
    (snapBlobFraction(fraction) + direction * LANDSCAPE_BLOB_SNAP_STEP_FRACTION).coerceIn(0f, 1f)

/**
 * 展开条顶 px：与坨中心对齐后双向钳制在可用高内；
 * 展开条比可用高还高时贴顶（内容自身滚动/长高由 MiniPlayerBar 的 Intrinsic 高兜底）。
 */
internal fun expandedTopPx(
    fraction: Float,
    availHeightPx: Float,
    blobHeightPx: Float,
    expandedHeightPx: Float,
): Float {
    val blobCenterPx = fractionToTopPx(fraction, availHeightPx, blobHeightPx) + blobHeightPx / 2f
    val desired = blobCenterPx - expandedHeightPx / 2f
    return desired.coerceIn(0f, blobMaxTopPx(availHeightPx, expandedHeightPx))
}
