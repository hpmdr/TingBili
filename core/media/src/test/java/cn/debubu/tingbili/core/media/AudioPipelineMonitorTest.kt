package cn.debubu.tingbili.core.media

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        // 同时要标记成「这一轨还没确认」：兜底来源（选中音轨）据此才肯补，
        // 否则切轨瞬间会把上一轨的轨道状态当成新曲的写回去
        assertEquals(false, AudioPipelineMonitor.formatConfirmed.value)
    }

    @Test
    fun `format confirmed after any format arrives`() {
        AudioPipelineMonitor.onNewTrack()
        AudioPipelineMonitor.onAudioFormatChanged(
            androidx.media3.common.Format.Builder()
                .setSampleMimeType("audio/mp4a-latm")
                .setSampleRate(48000)
                .setChannelCount(2)
                .build(),
        )

        assertEquals(true, AudioPipelineMonitor.formatConfirmed.value)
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
