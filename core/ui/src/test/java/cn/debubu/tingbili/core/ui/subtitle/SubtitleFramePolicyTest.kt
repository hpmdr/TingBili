package cn.debubu.tingbili.core.ui.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleFramePolicyTest {

    private fun snapshot(
        playing: Boolean = true,
        speed: Float = 1f,
        currentIndex: Int = 3,
        navigationGeneration: Int = 0,
        itemsSize: Int = 10,
        followSuspended: Boolean = false,
        autoReturning: Boolean = false,
        scrollInProgress: Boolean = false,
        sweepNeedsFrames: Boolean = false,
        itemsChanged: Boolean = false,
        layoutChanged: Boolean = false,
        sweepPhase: SweepWindowPhase = SweepWindowPhase.NONE,
        sweepWindowStartMs: Long? = null,
        sweepWakeDelayMs: Long? = null,
    ) = SubtitleParkSnapshot(
        playing = playing,
        speed = speed,
        currentIndex = currentIndex,
        navigationGeneration = navigationGeneration,
        itemsSize = itemsSize,
        followSuspended = followSuspended,
        autoReturning = autoReturning,
        scrollInProgress = scrollInProgress,
        sweepNeedsFrames = sweepNeedsFrames,
        itemsChanged = itemsChanged,
        layoutChanged = layoutChanged,
        sweepPhase = sweepPhase,
        sweepWindowStartMs = sweepWindowStartMs,
        sweepWakeDelayMs = sweepWakeDelayMs,
    )

    @Test
    fun `balanced idle parks and does not run every frame`() {
        // 均衡（sweep=false）播放中几何/权重收敛 → PARK，不再常驻 60fps
        assertEquals(
            SubtitleLoopAction.PARK,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = false,
                autoReturning = false,
                sweepNeedsFrames = false,
            ),
        )
        // 等价：未收敛（上一帧还有滚动/权重变化）继续跑
        assertEquals(
            SubtitleLoopAction.RUN,
            subtitleLoopAction(
                staticMode = false,
                settled = false,
                scrollInProgress = false,
                autoReturning = false,
                sweepNeedsFrames = false,
            ),
        )
    }

    @Test
    fun `paused settled plays park`() {
        val pausedSweep = sweepNeedsFrames(
            playing = false,
            sweepEnabled = true,
            staticMode = false,
            positionMs = 2_000L,
            windowStartMs = 1_000L,
            windowEndMs = 2_600L,
        )
        assertFalse(pausedSweep)
        assertEquals(
            SubtitleLoopAction.PARK,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = false,
                autoReturning = false,
                sweepNeedsFrames = pausedSweep,
            ),
        )
    }

    @Test
    fun `static mode never runs frame loop`() {
        assertEquals(
            SubtitleLoopAction.STOP,
            subtitleLoopAction(
                staticMode = true,
                settled = false,
                scrollInProgress = true,
                autoReturning = true,
                sweepNeedsFrames = true,
            ),
        )
        assertFalse(
            sweepNeedsFrames(
                playing = true,
                sweepEnabled = true,
                staticMode = true,
                positionMs = 2_000L,
                windowStartMs = 1_000L,
                windowEndMs = 2_600L,
            ),
        )
    }

    @Test
    fun `drag and auto returning keep loop awake`() {
        assertEquals(
            SubtitleLoopAction.RUN,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = true,
                autoReturning = false,
                sweepNeedsFrames = false,
            ),
        )
        assertEquals(
            SubtitleLoopAction.RUN,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = false,
                autoReturning = true,
                sweepNeedsFrames = false,
            ),
        )
    }

    @Test
    fun `sweep active runs and finished line parks`() {
        val windowStart = sweepWindowStartMs(startMs = 1_000L, leadMs = 400L)
        val windowEnd = sweepWindowEndMs(
            startMs = 1_000L,
            endMs = 3_000L,
            fallbackEndMs = 3_000L,
            leadMs = 400L,
        )
        assertEquals(1_000L, windowStart)
        assertEquals(2_600L, windowEnd) // 有效时长 1600（提前 400）
        // 行中活跃 → 必须逐帧
        assertTrue(
            sweepNeedsFrames(
                playing = true,
                sweepEnabled = true,
                staticMode = false,
                positionMs = 2_000L,
                windowStartMs = windowStart,
                windowEndMs = windowEnd,
            ),
        )
        assertEquals(
            SubtitleLoopAction.RUN,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = false,
                autoReturning = false,
                sweepNeedsFrames = true,
            ),
        )
        // 行结束（进度 1）→ 不需要逐帧，可重新 park
        val activeAfterEnd = sweepNeedsFrames(
            playing = true,
            sweepEnabled = true,
            staticMode = false,
            positionMs = 2_600L,
            windowStartMs = windowStart,
            windowEndMs = windowEnd,
        )
        assertFalse(activeAfterEnd)
        assertEquals(
            SubtitleLoopAction.PARK,
            subtitleLoopAction(
                staticMode = false,
                settled = true,
                scrollInProgress = false,
                autoReturning = false,
                sweepNeedsFrames = activeAfterEnd,
            ),
        )
    }

    @Test
    fun `sweep boundaries follow sweepProgress mapping`() {
        // 提前（lead>0）：[start, start+effective)，行首边界需逐帧继续推进，窗口右边界截止
        assertFalse(sweepNeedsFrames(true, true, false, 999L, 1_000L, 2_600L))
        assertTrue(sweepNeedsFrames(true, true, false, 1_000L, 1_000L, 2_600L))
        assertTrue(sweepNeedsFrames(true, true, false, 2_599L, 1_000L, 2_600L))
        assertFalse(sweepNeedsFrames(true, true, false, 2_600L, 1_000L, 2_600L))
        assertEquals(0f, LyricFocusMath.sweepProgress(1_000L, 1_000L, 3_000L, 3_000L, 400L), 0.0001f)
        assertEquals(1f, LyricFocusMath.sweepProgress(2_600L, 1_000L, 3_000L, 3_000L, 400L), 0.0001f)

        // 延后（lead<0）：窗口整体后移到 start - lead 才开始前进，行首不跳变
        val delayedStart = sweepWindowStartMs(startMs = 1_000L, leadMs = -400L)
        val delayedEnd = sweepWindowEndMs(1_000L, 3_000L, 3_000L, -400L)
        assertEquals(1_400L, delayedStart)
        assertEquals(3_400L, delayedEnd)
        assertFalse(sweepNeedsFrames(true, true, false, 1_399L, delayedStart, delayedEnd))
        assertTrue(sweepNeedsFrames(true, true, false, 1_400L, delayedStart, delayedEnd))
        assertTrue(sweepNeedsFrames(true, true, false, 3_399L, delayedStart, delayedEnd))
        assertFalse(sweepNeedsFrames(true, true, false, 3_400L, delayedStart, delayedEnd))
        assertEquals(0f, LyricFocusMath.sweepProgress(1_400L, 1_000L, 3_000L, 3_000L, -400L), 0.0001f)
        assertEquals(0.5f, LyricFocusMath.sweepProgress(2_400L, 1_000L, 3_000L, 3_000L, -400L), 0.0001f)
        assertEquals(1f, LyricFocusMath.sweepProgress(3_400L, 1_000L, 3_000L, 3_000L, -400L), 0.0001f)

        // 短句大提前：有效时长下限 1/4 行（200~600 行、提前 1000 → 100ms）
        val shortStart = sweepWindowStartMs(200L, 1_000L)
        val shortEnd = sweepWindowEndMs(200L, 600L, 600L, 1_000L)
        assertEquals(200L, shortStart)
        assertEquals(300L, shortEnd)
        assertTrue(sweepNeedsFrames(true, true, false, 250L, shortStart, shortEnd))
        assertFalse(sweepNeedsFrames(true, true, false, 300L, shortStart, shortEnd))

        // 无效行（end/fallback 都不大于 start）：窗口为空，永不逐帧
        val invalidStart = sweepWindowStartMs(1_000L, 0L)
        val invalidEnd = sweepWindowEndMs(1_000L, 0L, 500L, 0L)
        assertEquals(invalidStart, invalidEnd)
        assertEquals(SweepWindowPhase.NONE, sweepWindowPhase(1_000L, invalidStart, invalidEnd))
        assertFalse(sweepNeedsFrames(true, true, false, 1_000L, invalidStart, invalidEnd))
        assertEquals(0f, LyricFocusMath.sweepProgress(1_000L, 1_000L, 0L, 500L, 0L), 0.0001f)

        // 相位边界：BEFORE < start ≤ ACTIVE < end ≤ AFTER
        assertEquals(SweepWindowPhase.BEFORE, sweepWindowPhase(999L, 1_000L, 2_600L))
        assertEquals(SweepWindowPhase.ACTIVE, sweepWindowPhase(1_000L, 1_000L, 2_600L))
        assertEquals(SweepWindowPhase.ACTIVE, sweepWindowPhase(2_599L, 1_000L, 2_600L))
        assertEquals(SweepWindowPhase.AFTER, sweepWindowPhase(2_600L, 1_000L, 2_600L))

        // 扫光关闭 / 非播放：都不逐帧
        assertFalse(sweepNeedsFrames(true, false, false, 2_000L, 1_000L, 2_600L))
        assertFalse(sweepNeedsFrames(false, true, false, 2_000L, 1_000L, 2_600L))
    }

    @Test
    fun `sweep start delay parks until next window`() {
        // 窗口 [1400, 3400)，当前 1000：等 400ms（按倍速折算）
        assertEquals(400L, sweepStartDelayMs(1_000L, 1f, 1_400L, 3_400L))
        assertEquals(200L, sweepStartDelayMs(1_000L, 2f, 1_400L, 3_400L))
        assertEquals(1L, sweepStartDelayMs(1_399L, 1f, 1_400L, 3_400L))
        // 已进入窗口/已结束/无效窗口：无需定时唤醒
        assertEquals(null, sweepStartDelayMs(1_400L, 1f, 1_400L, 3_400L))
        assertEquals(null, sweepStartDelayMs(3_400L, 1f, 1_400L, 3_400L))
        assertEquals(null, sweepStartDelayMs(1_000L, 1f, 1_400L, 1_400L))
        // 速度异常按 1x 兜底，不产生 0/负延迟
        assertEquals(400L, sweepStartDelayMs(1_000L, 0f, 1_400L, 3_400L))
        assertEquals(400L, sweepStartDelayMs(1_000L, Float.NaN, 1_400L, 3_400L))
    }

    @Test
    fun `line change nav items speed playing and layout wake parked loop`() {
        val base = snapshot()
        assertFalse(shouldWakeSubtitleLoop(base, base))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(currentIndex = 4)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(navigationGeneration = 1)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(itemsSize = 12)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(itemsChanged = true)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(playing = false)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(speed = 1.5f)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(layoutChanged = true)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(sweepNeedsFrames = true)))
    }

    @Test
    fun `drag follow suspended and auto returning wake parked loop`() {
        val base = snapshot()
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(scrollInProgress = true)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(followSuspended = true)))
        assertTrue(shouldWakeSubtitleLoop(base, snapshot(autoReturning = true)))
        // 从已暂停 park 恢复播放也要唤醒
        val paused = snapshot(playing = false)
        assertTrue(shouldWakeSubtitleLoop(paused, snapshot(playing = true)))
    }

    @Test
    fun `backward seek before sweep window re-arms timed wake`() {
        // 行扫光结束 park（AFTER，无定时）；同句内 backward seek 到窗口前（BEFORE+delay）必须唤醒重挂定时器
        val parkedAfter = snapshot(
            sweepPhase = SweepWindowPhase.AFTER,
            sweepWindowStartMs = 1_400L,
            sweepWakeDelayMs = null,
        )
        val nowBefore = snapshot(
            sweepPhase = SweepWindowPhase.BEFORE,
            sweepWindowStartMs = 1_400L,
            sweepWakeDelayMs = 400L,
        )
        assertTrue(shouldWakeSubtitleLoop(parkedAfter, nowBefore))
        // 相位相同但新位置离窗口更近（clockBase 上报变化）也唤醒重算 timeout，避免空等旧延迟
        assertTrue(shouldWakeSubtitleLoop(nowBefore, nowBefore.copy(sweepWakeDelayMs = 120L)))
        // 窗口起点变化（换行/改偏移）同样唤醒
        assertTrue(
            shouldWakeSubtitleLoop(
                nowBefore,
                nowBefore.copy(sweepWindowStartMs = 1_800L),
            ),
        )
    }

    @Test
    fun `forward seek past sweep window cancels old delay immediately`() {
        // 窗口前 timer 等待中（BEFORE+delay）；同句内 forward seek 越过窗口尾（AFTER）立即唤醒重判，不空等旧 timeout
        val parkedBefore = snapshot(
            sweepPhase = SweepWindowPhase.BEFORE,
            sweepWindowStartMs = 1_400L,
            sweepWakeDelayMs = 400L,
        )
        val nowAfter = snapshot(
            sweepPhase = SweepWindowPhase.AFTER,
            sweepWindowStartMs = 1_400L,
            sweepWakeDelayMs = null,
        )
        assertTrue(shouldWakeSubtitleLoop(parkedBefore, nowAfter))
        // 已在窗口后静置时，1Hz 时钟推进（AFTER 不变、无定时）不应反复唤醒 park
        assertFalse(shouldWakeSubtitleLoop(nowAfter, nowAfter.copy(sweepWakeDelayMs = null)))
    }

    @Test
    fun `follow weight refresh throttles to about 30fps and forces key frames`() {
        val frame = 16_700_000L // 60fps 一帧
        val t = 1_000_000_000L
        // 首帧（尚未刷新）立即刷新
        assertTrue(followWeightDue(lastRefreshNanos = 0L, nowNanos = 100L))
        // 60fps 下一帧（16.7ms）未到 33ms：跳过权重写回，滚动仍逐帧
        assertFalse(followWeightDue(t, t + frame))
        assertFalse(followWeightDue(t, t + FOLLOW_WEIGHT_MIN_INTERVAL_NANOS - 1L))
        // 满 33ms：约 30fps 刷新一次
        assertTrue(followWeightDue(t, t + FOLLOW_WEIGHT_MIN_INTERVAL_NANOS))
        assertTrue(followWeightDue(t, t + frame * 2))
        // 切行/拖动/回归/收敛帧强制刷新（不等间隔）
        assertTrue(followWeightDue(t, t + 1_000_000L, force = true))
        // 时钟回退（异常）也立即刷新，避免长时间不更新
        assertTrue(followWeightDue(t, t - 1L))
        assertEquals(33_000_000L, FOLLOW_WEIGHT_MIN_INTERVAL_NANOS)
    }
}
