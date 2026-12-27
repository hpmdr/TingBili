package cn.debubu.tingbili.core.ui.subtitle

/**
 * 字幕帧循环策略（纯函数，便于单测；供 [SubtitleStage] 与单测共用）：
 * 把“什么时候必须逐帧、什么时候可以 park、什么事件要唤醒”从 Compose 循环里抽出来，
 * 保证均衡模式（无扫光）几何收敛后停帧、完整模式扫光只在当前行活跃窗口内逐帧。
 */

/** 帧循环每一轮后的去向。 */
internal enum class SubtitleLoopAction {
    /**
     * 静态模式：不跑帧循环（省电模式/静态预览）。
     * 生产路径由 [SubtitleStage] 帧循环 effect 开头 `if (config.staticMode) return` 提前退出；
     * 该枚举值保留给纯函数策略表达与单测，不在生产 while 循环内命中。
     */
    STOP,

    /** 无逐帧视觉需求（几何、权重、扫光均静置）：挂起等事件或下一扫光窗口。 */
    PARK,

    /** 仍有跟随滚动/权重变化/扫光动画/拖动/回归动画：继续跑下一帧。 */
    RUN,
}

internal fun subtitleLoopAction(
    staticMode: Boolean,
    settled: Boolean,
    scrollInProgress: Boolean,
    autoReturning: Boolean,
    sweepNeedsFrames: Boolean,
): SubtitleLoopAction = when {
    staticMode -> SubtitleLoopAction.STOP
    settled && !scrollInProgress && !autoReturning && !sweepNeedsFrames -> SubtitleLoopAction.PARK
    else -> SubtitleLoopAction.RUN
}

/**
 * 帧循环 park 时的状态快照（纯数据，便于单测唤醒条件）。
 * [itemsChanged]/[layoutChanged] 是相对 park 时的“是否变化”标记（在 park 后的 now 快照里为 true）。
 */
internal data class SubtitleParkSnapshot(
    val playing: Boolean,
    val speed: Float,
    val currentIndex: Int,
    val navigationGeneration: Int,
    val itemsSize: Int,
    val followSuspended: Boolean,
    val autoReturning: Boolean,
    val scrollInProgress: Boolean,
    val sweepNeedsFrames: Boolean,
    val itemsChanged: Boolean = false,
    val layoutChanged: Boolean = false,
    /** 当前行扫光窗口相对时钟的相位（无扫光/静态/暂停为 [SweepWindowPhase.NONE]）。 */
    val sweepPhase: SweepWindowPhase = SweepWindowPhase.NONE,
    /** 当前行扫光窗口起点（ms）；无有效窗口/无扫光为 null，用于 seek/换行导致窗口变化时唤醒。 */
    val sweepWindowStartMs: Long? = null,
    /** 若为 BEFORE 相位，需等待到窗口起点的定时唤醒延迟（ms）；其他相位为 null。 */
    val sweepWakeDelayMs: Long? = null,
)

internal fun shouldWakeSubtitleLoop(
    parked: SubtitleParkSnapshot,
    now: SubtitleParkSnapshot,
): Boolean = now.playing != parked.playing ||
    now.speed != parked.speed ||
    now.currentIndex != parked.currentIndex ||
    now.navigationGeneration != parked.navigationGeneration ||
    now.itemsSize != parked.itemsSize ||
    now.itemsChanged ||
    now.followSuspended != parked.followSuspended ||
    now.autoReturning != parked.autoReturning ||
    now.scrollInProgress != parked.scrollInProgress ||
    now.layoutChanged ||
    // 静止 park 时通常为 false；扫光窗口到来/seek 回到活跃段时变 true 需唤醒。
    (now.sweepNeedsFrames && !parked.sweepNeedsFrames) ||
    // 同句内 seek/位置上报改变扫光窗口相位或起点：backward seek 到窗口前需重挂定时器，
    // forward seek 越过窗口尾需立即重判取消旧 timeout；窗口内时钟推进致延迟变化也唤醒重算。
    now.sweepPhase != parked.sweepPhase ||
    now.sweepWindowStartMs != parked.sweepWindowStartMs ||
    now.sweepWakeDelayMs != parked.sweepWakeDelayMs

/**
 * 扫光活跃窗口起点（ms）：与 [LyricFocusMath.sweepProgress] 同一映射。
 * - leadMs > 0（提前）：从行首 start 开始，压缩有效时长；
 * - leadMs <= 0（延后/关闭）：整体后移到 start - lead 才开始前进（行首恒 0 不跳变）。
 */
internal fun sweepWindowStartMs(startMs: Long, leadMs: Long): Long =
    if (leadMs <= 0L) startMs - leadMs else startMs

/**
 * 扫光活跃窗口终点（ms，开区间）：与 [sweepWindowStartMs] 配套。
 * 有效时长下限为整行 1/4（与 sweepProgress 一致）；无效/退化行返回与起点相同（窗口为空）。
 */
internal fun sweepWindowEndMs(
    startMs: Long,
    endMs: Long,
    fallbackEndMs: Long,
    leadMs: Long,
): Long {
    val end = if (endMs > startMs) endMs else fallbackEndMs
    val windowStart = sweepWindowStartMs(startMs, leadMs)
    if (end <= startMs) return windowStart
    val total = end - startMs
    val duration = if (leadMs <= 0L) total else (total - leadMs).coerceAtLeast(total / 4)
    return windowStart + duration
}

/** 扫光窗口相对当前时钟的相位：无效窗口 NONE；[start,end) 内 ACTIVE；之前 BEFORE；之后 AFTER。 */
internal enum class SweepWindowPhase {
    NONE,
    BEFORE,
    ACTIVE,
    AFTER,
}

internal fun sweepWindowPhase(
    positionMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
): SweepWindowPhase = when {
    windowEndMs <= windowStartMs -> SweepWindowPhase.NONE
    positionMs < windowStartMs -> SweepWindowPhase.BEFORE
    positionMs < windowEndMs -> SweepWindowPhase.ACTIVE
    else -> SweepWindowPhase.AFTER
}

/** positionMs 是否落在扫光活跃窗口 [start, end) 内：落内才需要逐帧刷新。 */
internal fun isSweepActiveAt(
    positionMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
): Boolean = sweepWindowPhase(positionMs, windowStartMs, windowEndMs) == SweepWindowPhase.ACTIVE

/**
 * 当前是否需要为扫光驱动逐帧：仅非静态 + 开了扫光 + 正在播放 + 时钟处于活跃窗口内。
 * 行结束（进度 1）/未开始/暂停/静态都不需要逐帧。
 */
internal fun sweepNeedsFrames(
    playing: Boolean,
    sweepEnabled: Boolean,
    staticMode: Boolean,
    positionMs: Long,
    windowStartMs: Long,
    windowEndMs: Long,
): Boolean = playing &&
    sweepEnabled &&
    !staticMode &&
    isSweepActiveAt(positionMs, windowStartMs, windowEndMs)

/**
 * 跟随滚动期间焦点权重的最小刷新间隔（ns）：60fps 滚动每帧跟手，但权重写回（触发
 * 可见行缩放/透明度/颜色重组与文字重排）节流到约 30fps，削减切行尖峰。
 * 切行/拖动/回归/收敛帧由调用方传 force 立即刷新，保证最终精确落位。
 */
internal const val FOLLOW_WEIGHT_MIN_INTERVAL_NANOS = 33_000_000L

/**
 * 跟随动画期间本帧是否需要刷新焦点权重（纯函数，便于单测）。
 * - [force] 为 true（切行/拖动/回归/收敛/SNAP 帧）：立即刷新；
 * - 首帧（[lastRefreshNanos] <= 0）或时钟回退也刷新；
 * - 其余需距上次刷新 ≥ [intervalNanos]（默认 33ms ≈ 30fps）。
 */
internal fun followWeightDue(
    lastRefreshNanos: Long,
    nowNanos: Long,
    intervalNanos: Long = FOLLOW_WEIGHT_MIN_INTERVAL_NANOS,
    force: Boolean = false,
): Boolean {
    if (force) return true
    if (lastRefreshNanos <= 0L) return true
    if (nowNanos < lastRefreshNanos) return true
    return nowNanos - lastRefreshNanos >= intervalNanos
}

/**
 * 非活跃但窗口尚未开始（[SweepWindowPhase.BEFORE]）时的定时唤醒延迟（ms）；
 * 窗口无效、已在窗口内（ACTIVE）或已越过窗口尾（AFTER）返回 null。
 * 本函数不接收 playing：是否暂停/是否需要定时由调用方 gate；播放时按 speed 折算。
 */
internal fun sweepStartDelayMs(
    positionMs: Long,
    speed: Float,
    windowStartMs: Long,
    windowEndMs: Long,
): Long? {
    if (windowEndMs <= windowStartMs) return null
    if (positionMs >= windowStartMs) return null
    val safeSpeed = if (speed.isFinite() && speed > 0f) speed else 1f
    val remainingMs = windowStartMs - positionMs
    return kotlin.math.ceil(remainingMs / safeSpeed.toDouble()).toLong().coerceAtLeast(1L)
}
