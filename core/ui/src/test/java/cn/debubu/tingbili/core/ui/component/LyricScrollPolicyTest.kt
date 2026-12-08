package cn.debubu.tingbili.core.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class LyricScrollPolicyTest {

    private fun decide(
        index: Int = 3,
        count: Int = 10,
        generation: Int = 0,
        mode: LyricScrollMode = LyricScrollMode.SMOOTH,
        suspended: Boolean = false,
        lastIndex: Int = 2,
        lastGeneration: Int = 0,
    ) = LyricScrollPolicy.decide(index, count, generation, mode, suspended, lastIndex, lastGeneration)

    @Test
    fun `line advance uses configured strategy`() {
        assertEquals(LyricScrollCommand.SMOOTH, decide())
        assertEquals(LyricScrollCommand.SNAP, decide(mode = LyricScrollMode.SNAP))
    }

    @Test
    fun `same line or invalid index does nothing`() {
        assertEquals(LyricScrollCommand.NONE, decide(lastIndex = 3))
        assertEquals(LyricScrollCommand.NONE, decide(index = -1))
        assertEquals(LyricScrollCommand.NONE, decide(index = 10))
    }

    @Test
    fun `navigation always snaps even in smooth mode`() {
        assertEquals(LyricScrollCommand.SNAP, decide(generation = 1, lastGeneration = 0))
        assertEquals(LyricScrollCommand.SNAP, decide(generation = 1, mode = LyricScrollMode.SNAP, lastGeneration = 0))
    }

    @Test
    fun `drag takeover suspends follow`() {
        assertEquals(LyricScrollCommand.NONE, decide(suspended = true))
    }

    @Test
    fun `switching mode alone does not scroll`() {
        // 调用方看到的 lastAppliedIndex 未变时，策略变化本身不产生滚动命令
        assertEquals(LyricScrollCommand.NONE, decide(lastIndex = 3, mode = LyricScrollMode.SNAP))
        assertEquals(LyricScrollCommand.NONE, decide(lastIndex = 3, mode = LyricScrollMode.SMOOTH))
    }
}