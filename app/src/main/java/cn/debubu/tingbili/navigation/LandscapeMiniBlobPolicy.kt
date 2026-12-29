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

/** v4 盘面外径换算入参（dp）：政策函数的「坨高」自现行 88dp 改为盘面外径 76dp，吸附/比例逻辑不变。 */
internal const val LANDSCAPE_DISC_DIAMETER_DP = 76f

/** v4 盘面律动小柱枚数（沿环内侧均布，无方向脉动）。 */
internal const val LANDSCAPE_DISC_TICK_COUNT = 24

/** v4 慢转周期（ms/圈）：40s/圈与网易黑胶实测同量级（9°/s）。 */
internal const val LANDSCAPE_DISC_SPIN_PERIOD_MS = 40_000

/** v4 律动小柱脉动周期（ms）。 */
internal const val LANDSCAPE_DISC_PULSE_PERIOD_MS = 1_000

/** 减弱动效时形变降级时长（ms）：≤120ms 纯淡入淡出，关宽高/圆角插值（规格 §12.5 降级口径）。 */
internal const val LANDSCAPE_DISC_REDUCED_MORPH_MS = 120

/**
 * 减弱动效纯判定：系统动画时长倍率恰 0（「移除动画」）视为减弱。
 * 运行中切换由叶子的 ContentObserver 监听回读本函数（不只首帧读一次）。
 */
internal fun isReducedMotionFromScale(animatorDurationScale: Float): Boolean =
    animatorDurationScale == 0f

/**
 * 律动小柱电平（状态门控版）：暂停或减弱动效时固定中位电平 0.5（静态点阵），不冻结在任意相位；
 * 播放中走 [discPulseLevel] 相位脉动。
 */
internal fun discPulseLevelForState(
    isPlaying: Boolean,
    reducedMotion: Boolean,
    phase01: Float,
    index: Int,
): Float = if (!isPlaying || reducedMotion) 0.5f else discPulseLevel(phase01, index)

/**
 * 慢转回正增量（度）：把当前角按最短路径归到最近 upright（360° 整数倍）所需的带符号增量。
 * 纯函数：展开动画以当前角为起点 tween 到「当前角+本增量」，落定后调用方 snap 到 0。
 */
internal fun nearestUprightAngleDelta(angleDeg: Float): Float {
    val normalized = ((angleDeg % 360f) + 360f) % 360f
    return if (normalized <= 180f) -normalized else 360f - normalized
}

/**
 * 律动小柱相位电平（0..1）：正弦叠加 + 每枚黄金角错相（无方向传播，避免被误读为进度推进）。
 * [phase01] 为脉动周期内相位（0..1 循环），[index] 为小柱序号。
 */
internal fun discPulseLevel(phase01: Float, index: Int): Float {
    val golden = 2.399963f // 137.5°，打散方向性
    val wave = kotlin.math.sin(phase01 * 2f * kotlin.math.PI.toFloat() + index * golden)
    // 正弦叠加一阶谐波让起伏更不规则（仍为确定性伪律动，不接真实音频）
    val harmonic = 0.35f * kotlin.math.sin(phase01 * 4f * kotlin.math.PI.toFloat() + index * golden * 2f)
    return (0.5f + 0.5f * (wave + harmonic) / 1.35f).coerceIn(0f, 1f)
}

/**
 * 中央热区判定（px）：触点距盘面中心 ≤ 中央热区半径（48dp 热区的一半）判为中央区。
 * 暂停时中央区=恢复播放、盘面其余=展开；播放时整盘=展开（本判定只在暂停且非加载时生效，调用方门控）。
 */
internal fun isDiscCenterTap(
    xPx: Float,
    yPx: Float,
    discSizePx: Float,
    centerHotspotPx: Float,
): Boolean {
    val dx = xPx - discSizePx / 2f
    val dy = yPx - discSizePx / 2f
    val radius = centerHotspotPx / 2f
    return dx * dx + dy * dy <= radius * radius
}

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
