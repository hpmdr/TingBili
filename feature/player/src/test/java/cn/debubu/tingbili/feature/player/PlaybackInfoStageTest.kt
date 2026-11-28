package cn.debubu.tingbili.feature.player

import cn.debubu.tingbili.core.media.AudioDecoderInfo
import cn.debubu.tingbili.core.media.PipelineInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 播放信息页的阶段判定。
 *
 * 曾经的口径是 `isPlaying || isLoading`，暂停一下整组技术行就消失——
 * 用户看不到当前这一曲的解码器/格式/码率，但那些值明明还在。门控必须挂在
 * 「参数有没有读到」上，而不是「现在有没有出声」。
 */
class PlaybackInfoStageTest {

    private val playing = PipelineInfo.of(
        decoderName = "c2.qti.aac.hw.decoder",
        offloadSleeping = false,
        offloadActive = false,
        offloadEnabled = true,
        format = androidx.media3.common.Format.Builder()
            .setSampleMimeType("audio/mp4a-latm")
            .setSampleRate(48000)
            .setChannelCount(2)
            .setAverageBitrate(256_000)
            .build(),
        speed = 1f,
    )

    @Test
    fun `paused track keeps full technical rows`() {
        // 暂停只改变播放状态，管线参数不变——阶段必须还是 Ready
        assertEquals(
            PlaybackInfoStage.Ready,
            playbackInfoStage(hasTrack = true, hasParameters = playing.hasParameters),
        )
        assertEquals("已暂停", playbackInfoStatusText(hasTrack = true, isLoading = false, isPlaying = false))
    }

    @Test
    fun `ended playback keeps full technical rows`() {
        // 播完停在队尾：isPlaying=false、isLoading=false，但参数仍属于这一曲
        val status = playbackInfoStatusText(hasTrack = true, isLoading = false, isPlaying = false)
        assertEquals("已暂停", status)
        assertTrue(playing.hasParameters)
    }

    @Test
    fun `playing and loading report their own status`() {
        assertEquals("播放中", playbackInfoStatusText(hasTrack = true, isLoading = false, isPlaying = true))
        assertEquals("正在加载", playbackInfoStatusText(hasTrack = true, isLoading = true, isPlaying = false))
    }

    @Test
    fun `no track hides technical rows`() {
        assertEquals(
            PlaybackInfoStage.NoTrack,
            playbackInfoStage(hasTrack = false, hasParameters = false),
        )
        assertEquals("暂无在播", playbackInfoStatusText(hasTrack = false, isLoading = false, isPlaying = false))
    }

    @Test
    fun `track without parameters yet is preparing`() {
        assertEquals(
            PlaybackInfoStage.Preparing,
            playbackInfoStage(hasTrack = true, hasParameters = PipelineInfo().hasParameters),
        )
        assertFalse(PipelineInfo().hasParameters)
    }

    @Test
    fun `parameters count as ready when only format arrived`() {
        // 起播瞬间常见：格式先到、解码器名后到，此时已经能显示音频组
        val formatOnly = PipelineInfo.of(
            decoderName = null,
            offloadSleeping = false,
            offloadActive = false,
            offloadEnabled = false,
            format = androidx.media3.common.Format.Builder()
                .setSampleMimeType("audio/eac3")
                .setSampleRate(48000)
                .setChannelCount(6)
                .build(),
            speed = 1f,
        )
        assertTrue(formatOnly.hasParameters)
    }

    @Test
    fun `offload alone does not make parameters ready`() {
        // DSP 直解拿不到 MediaCodec 名字，也还没读到格式时，面板不能宣称"参数已就绪"：
        // 那样会让封装/采样率/声道三项没有任何来源，永久停在「读取中…」。
        // offload 只说明"谁在解码"，不携带格式。
        val offloadedNoFormat = PipelineInfo.of(
            decoderName = null,
            offloadSleeping = true,
            offloadActive = true,
            offloadEnabled = true,
            format = null,
            speed = 1f,
        )
        assertFalse(offloadedNoFormat.hasParameters)
        assertEquals(
            PlaybackInfoStage.Preparing,
            playbackInfoStage(hasTrack = true, hasParameters = offloadedNoFormat.hasParameters),
        )
    }

    @Test
    fun `offload track with format counts as ready`() {
        // DSP 接管 + 已读到格式：这才是完整的就绪态
        val offloaded = PipelineInfo.of(
            decoderName = null,
            offloadSleeping = true,
            offloadActive = true,
            offloadEnabled = true,
            format = androidx.media3.common.Format.Builder()
                .setSampleMimeType("audio/mp4a-latm")
                .setSampleRate(48000)
                .setChannelCount(2)
                .build(),
            speed = 1f,
        )
        assertTrue(offloaded.hasParameters)
        assertEquals(
            PlaybackInfoStage.Ready,
            playbackInfoStage(hasTrack = true, hasParameters = offloaded.hasParameters),
        )
    }

    @Test
    fun `paused state does not drop decoder kind when decoders known`() {
        // 暂停态仍按解码器清单给出结论（与「本机对此格式有硬解」同源）
        val decoders = listOf(
            AudioDecoderInfo(
                name = "c2.qti.aac.hw.decoder",
                mimeType = "audio/mp4a-latm",
                hardwareAccelerated = true,
                softwareOnly = false,
                vendor = true,
            ),
        )
        val info = PipelineInfo.of(
            decoderName = "c2.qti.aac.hw.decoder",
            offloadSleeping = false,
            offloadActive = false,
            offloadEnabled = false,
            format = null,
            speed = 1f,
            decoders = decoders,
        )
        assertEquals(PipelineInfo.HARDWARE, info.decoderKind)
    }
}
