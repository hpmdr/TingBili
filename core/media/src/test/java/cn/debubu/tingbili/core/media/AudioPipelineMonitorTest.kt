package cn.debubu.tingbili.core.media

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 切歌/复位语义：decoderName 复用时不清（e210946），offload 粘性标记切歌即清。 */
class AudioPipelineMonitorTest {

    @After
    fun tearDown() {
        AudioPipelineMonitor.resetTrackState()
    }

    @Test
    fun `new track clears offload flags but keeps decoder name`() {
        AudioPipelineMonitor.onDecoderInitialized("OMX.qcom.audio.decoder.aac")
        AudioPipelineMonitor.onOffloadedPlaybackChanged(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)

        AudioPipelineMonitor.onNewTrack()

        // 解码器复用时名字不变，必须保留，否则信息页永远补不回来
        assertEquals("OMX.qcom.audio.decoder.aac", AudioPipelineMonitor.decoderName.value)
        assertEquals(false, AudioPipelineMonitor.offloadEverActive.value)
        assertEquals(false, AudioPipelineMonitor.offloadedPlayback.value)
        assertEquals(false, AudioPipelineMonitor.offloadSleeping.value)
    }

    @Test
    fun `new track clears previous track format`() {
        AudioPipelineMonitor.onAudioFormatChanged(
            androidx.media3.common.Format.Builder()
                .setSampleMimeType("audio/flac")
                .setSampleRate(96000)
                .setChannelCount(2)
                .build(),
        )
        AudioPipelineMonitor.onNewTrack()

        // 格式是单曲属性：留着会让暂停态信息页把上一曲的码率/声道挂到新曲上
        assertNull(AudioPipelineMonitor.audioFormat.value)
    }

    /** 只有展示字段参与比较：元数据不同不算换了格式，否则会无意义地反复写状态 */
    @Test
    fun `same format ignores metadata differences`() {
        // 两个独立构造（buildUpon 会碰 TextUtils，纯 JVM 单测里没实现）
        val a = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(48000)
            .setChannelCount(2)
            .setAverageBitrate(192_000)
            .build()
        val b = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(48000)
            .setChannelCount(2)
            .setAverageBitrate(192_000)
            .setId("other")
            .build()

        assertTrue(AudioPipelineMonitor.sameFormat(a, b))
    }

    /** 采样率变了必须判不同：同一集内换编码区间时面板要跟着变 */
    @Test
    fun `format with different sample rate is not the same`() {
        val a = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(44100)
            .setChannelCount(2)
            .build()
        val b = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(48000)
            .setChannelCount(2)
            .build()

        assertFalse(AudioPipelineMonitor.sameFormat(a, b))
    }

    @Test
    fun `null format is only same as null`() {
        val a = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(48000)
            .setChannelCount(2)
            .build()

        assertTrue(AudioPipelineMonitor.sameFormat(null, null))
        assertFalse(AudioPipelineMonitor.sameFormat(null, a))
        assertFalse(AudioPipelineMonitor.sameFormat(a, null))
    }

    @Test
    fun `reset clears decoder and offload flags`() {
        AudioPipelineMonitor.onDecoderInitialized("c2.android.aac.decoder")
        AudioPipelineMonitor.onOffloadSleepingChanged(true)

        AudioPipelineMonitor.resetTrackState()

        assertNull(AudioPipelineMonitor.decoderName.value)
        assertEquals(false, AudioPipelineMonitor.offloadEverActive.value)
        assertEquals(false, AudioPipelineMonitor.offloadedPlayback.value)
        assertEquals(false, AudioPipelineMonitor.offloadSleeping.value)
    }
}
