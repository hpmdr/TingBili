package cn.debubu.tingbili.core.media

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 解码方式判定回归测试。
 *
 * 背景（真机实测暴露的 bug）：播放信息页同时出现
 * 「解码方式：硬解」与「本机对此格式只有软解（1 个解码器，均非硬解）」——
 * 因为 `PipelineInfo` 按名字猜硬解，而 `AudioDecoderInfo` 按系统标志判，两套口径打架。
 *
 * 实例：`c2.dolby.eac3.decoder.eac3` 系统标 `software-only:0, hw-accelerated:0`，
 * 既不是软解也不是硬解，属于「未标记」。
 */
class PipelineInfoDecoderKindTest {

    private val dolby = AudioDecoderInfo(
        name = "c2.dolby.eac3.decoder.eac3",
        mimeType = "audio/eac3",
        hardwareAccelerated = false,
        softwareOnly = false,
        vendor = true,
    )

    private val qtiHw = AudioDecoderInfo(
        name = "c2.qti.aac.hw.decoder",
        mimeType = "audio/mp4a-latm",
        hardwareAccelerated = true,
        softwareOnly = false,
        vendor = true,
    )

    private val androidSw = AudioDecoderInfo(
        name = "c2.android.aac.decoder",
        mimeType = "audio/mp4a-latm",
        hardwareAccelerated = false,
        softwareOnly = true,
        vendor = false,
    )

    /** 这是 bug 的核心：系统未标记的解码器不能被说成"硬解"或"软解" */
    @Test
    fun `unmarked vendor decoder is unknown not hardware`() {
        assertEquals("未知", PipelineInfo.kindOf(dolby.name, listOf(dolby)))
    }

    @Test
    fun `hardware decoder recognized by system flag`() {
        assertEquals("硬解", PipelineInfo.kindOf(qtiHw.name, listOf(qtiHw)))
    }

    @Test
    fun `software decoder recognized by system flag`() {
        assertEquals("软解", PipelineInfo.kindOf(androidSw.name, listOf(androidSw)))
    }

    /**
     * 一致性：PipelineInfo 的「解码方式」必须与 AudioDecoderInfo.kindLabel 同源，
     * 同一个解码器不可能给出两种结论。
     */
    @Test
    fun `kindOf agrees with AudioDecoderInfo kindLabel for every decoder`() {
        val all = listOf(dolby, qtiHw, androidSw)
        all.forEach { info ->
            assertEquals(
                "解码器 ${info.name} 的两处判定必须一致",
                info.kindLabel,
                PipelineInfo.kindOf(info.name, all),
            )
        }
    }

    /** 清单里查不到就说不认识，不臆测 */
    @Test
    fun `unknown name is not guessed`() {
        assertEquals("未知", PipelineInfo.kindOf("com.example.mystery.decoder", listOf(qtiHw)))
    }

    @Test
    fun `blank name is unknown`() {
        assertEquals("未知", PipelineInfo.kindOf(null, listOf(qtiHw)))
        assertEquals("未知", PipelineInfo.kindOf("", listOf(qtiHw)))
    }

    /** 端到端：PipelineInfo.of 在给了清单时，解码方式来自系统标志 */
    @Test
    fun `of uses decoder list when provided`() {
        val format = Format.Builder()
            .setSampleMimeType(MimeTypes.AUDIO_E_AC3)
            .setSampleRate(48000)
            .setChannelCount(6)
            .build()
        val info = PipelineInfo.of(
            decoderName = dolby.name,
            offloadSleeping = false,
            offloadActive = false,
            offloadEnabled = true,
            format = format,
            speed = 1f,
            decoders = listOf(dolby),
        )
        assertEquals("未知", info.decoderKind)
    }

    /** 无清单时退回按名字猜（offload 接管等拿不到清单的场景） */
    @Test
    fun `of falls back to name heuristic without list`() {
        val info = PipelineInfo.of(
            decoderName = "c2.android.aac.decoder",
            offloadSleeping = false,
            offloadActive = false,
            offloadEnabled = true,
            format = null,
            speed = 1f,
            decoders = emptyList(),
        )
        assertEquals("软解", info.decoderKind)
    }
}
