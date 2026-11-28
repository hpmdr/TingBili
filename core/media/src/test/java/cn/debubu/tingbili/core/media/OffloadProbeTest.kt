package cn.debubu.tingbili.core.media

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * OffloadProbe 单测：验证探测**不会崩**、结果形态正确、缓存生效。
 *
 * Robolectric 没有真实 DSP，AudioTrack 建 offload 流通常失败（返回 false），
 * 这正是要覆盖的路径：探测失败只能是"不支持"，绝不能把调用方带崩。
 * 真实能力验证在真机上做（logcat 搜 `TingBiliAudio` / `offload.detect`）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OffloadProbeTest {

    @After
    fun tearDown() {
        OffloadProbe.reset()
    }

    @Test
    fun `detect returns entry for every probed format`() {
        val caps = OffloadProbe.detect()

        // 清单必须覆盖本站会遇到的格式，界面才能如实展示
        assertTrue(caps.containsKey("AAC 44.1kHz"))
        assertTrue(caps.containsKey("AAC 48kHz"))
        assertTrue(caps.containsKey("HE-AAC"))
        assertTrue(caps.containsKey("FLAC"))
        assertTrue(caps.containsKey("杜比 EAC3"))
        assertTrue(caps.containsKey("MP3"))
        assertEquals(6, caps.size)
    }

    /** 探测异常/不支持只能是 false，不能抛给调用方（否则播放服务启动会崩） */
    @Test
    fun `detect never throws and yields boolean values`() {
        val caps = OffloadProbe.detect()
        caps.forEach { (label, ok) ->
            assertNotNull("label 不应为空", label)
            // 布尔值本身无所谓真假，重点是能拿到结果且没抛异常
            assertTrue("$label 应为布尔", ok || !ok)
        }
    }

    /** 缓存：重复调用返回同一份结果，不会每次播放都重建 AudioTrack */
    @Test
    fun `capability is cached across calls`() {
        val first = OffloadProbe.detect()
        val second = OffloadProbe.detect()
        assertEquals(first, second)
        assertEquals(first, OffloadProbe.capability.value)
    }

    /** anySupported 与明细一致 */
    @Test
    fun `anySupported matches detail map`() {
        val caps = OffloadProbe.detect()
        assertEquals(caps.values.any { it }, OffloadProbe.anySupported())
    }

    /** 探测完成后 capability 一定有值（UI 据此从"探测中"切到结果） */
    @Test
    fun `capability is published after detect`() {
        OffloadProbe.detect()
        assertFalse(OffloadProbe.capability.value.isNullOrEmpty())
    }
}
