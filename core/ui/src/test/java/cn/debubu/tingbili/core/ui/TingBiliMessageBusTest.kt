package cn.debubu.tingbili.core.ui

import cn.debubu.tingbili.core.ui.component.TingBiliMessageBus
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 防刷屏回归：高频发送只保留最新一条待播，不会攒出长队列逐条播。 */
class TingBiliMessageBusTest {
    @Test
    fun `rapid messages collapse to latest`() = runBlocking {
        val received = mutableListOf<String>()
        val collector = launch {
            TingBiliMessageBus.messages.collect { received += it }
        }
        yield() // 等订阅者挂起在 receive 上
        repeat(10) { TingBiliMessageBus.show("m$it") }
        yield()
        collector.cancel()
        // CONFLATED：首条可能直接送到挂起的接收者，其余合并为最后一条；
        // 宿主侧 collectLatest 会立刻取消首条，所以用户最终只看到最新一条。
        assertTrue("待播条数应 <= 2，实际 $received", received.size <= 2)
        assertEquals("m9", received.lastOrNull())
    }
}
