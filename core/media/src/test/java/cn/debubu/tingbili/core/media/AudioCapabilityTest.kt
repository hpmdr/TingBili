package cn.debubu.tingbili.core.media

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AudioCapability 快照语义测试。
 *
 * 这里只测纯逻辑（快照的派生属性），不做真实探测——
 * 真实能力验证走真机 logcat（`capability.ready` 前缀）。
 */
class AudioCapabilityTest {

    @After
    fun tearDown() {
        AudioCapability.reset()
    }

    private fun snap(
        offload: Map<String, Boolean> = emptyMap(),
        decoders: List<AudioDecoderInfo> = emptyList(),
    ) = AudioCapability.Snapshot(offload, decoders)

    private fun hw(name: String, mime: String) =
        AudioDecoderInfo(name, mime, hardwareAccelerated = true, softwareOnly = false, vendor = true)

    private fun sw(name: String, mime: String) =
        AudioDecoderInfo(name, mime, hardwareAccelerated = false, softwareOnly = true, vendor = false)

    @Test
    fun `offloadAvailable reflects any supported format`() {
        assertFalse(snap(mapOf("AAC" to false, "FLAC" to false)).offloadAvailable)
        assertTrue(snap(mapOf("AAC" to true, "FLAC" to false)).offloadAvailable)
    }

    @Test
    fun `hasHardwareDecoder ignores software-only entries`() {
        assertFalse(snap(decoders = listOf(sw("c2.android.aac.decoder", "audio/mp4a-latm"))).hasHardwareDecoder)
        assertTrue(snap(decoders = listOf(hw("c2.qti.aac.hw.decoder", "audio/mp4a-latm"))).hasHardwareDecoder)
    }

    /** 某格式只有软解 → onlySoftwareFor 为 true（用于解释这台机器为何费电） */
    @Test
    fun `onlySoftwareFor detects format without hardware decoder`() {
        val s = snap(
            decoders = listOf(
                sw("c2.android.aac.decoder", "audio/mp4a-latm"),
                hw("c2.qti.mp3.decoder", "audio/mpeg"),
            ),
        )
        assertTrue(s.onlySoftwareFor("audio/mp4a-latm"))
        assertFalse(s.onlySoftwareFor("audio/mpeg"))
    }

    /** 完全没有该格式的解码器时，不能误报"只有软解" */
    @Test
    fun `onlySoftwareFor is false when format has no decoder at all`() {
        val s = snap(decoders = listOf(sw("c2.android.aac.decoder", "audio/mp4a-latm")))
        assertFalse(s.onlySoftwareFor("audio/nonexistent"))
    }

    @Test
    fun `state is null before refresh`() {
        assertNull(AudioCapability.state.value)
    }
}
