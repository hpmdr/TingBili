package cn.debubu.tingbili.feature.mine

import cn.debubu.tingbili.core.media.AudioDecoderInfo
import org.junit.Assert.assertEquals
import org.junit.Test

/** 解码器摘要面板硬解/软解统计纯函数回归（R2b2）。 */
class DecoderKindCountsTest {

    @Test
    fun `counts hardware and software decoders with the same rule as kindLabel`() {
        val decoders = listOf(
            AudioDecoderInfo(
                name = "c2.android.aac.decoder",
                mimeType = "audio/mp4a-latm",
                hardwareAccelerated = false,
                softwareOnly = true,
                vendor = false,
            ),
            AudioDecoderInfo(
                name = "vendor.qti.hardware.aac.decoder",
                mimeType = "audio/mp4a-latm",
                hardwareAccelerated = true,
                softwareOnly = false,
                vendor = true,
            ),
            AudioDecoderInfo(
                name = "unknown.decoder",
                mimeType = "audio/opus",
                hardwareAccelerated = false,
                softwareOnly = false,
                vendor = false,
            ),
            AudioDecoderInfo(
                name = "conflicting.flags",
                mimeType = "audio/opus",
                hardwareAccelerated = true,
                softwareOnly = true,
                vendor = false,
            ),
        )

        val counts = countDecoderKinds(decoders)
        assertEquals(1, counts.hardware)
        assertEquals(2, counts.software)
    }

    @Test
    fun `empty list yields zero counts`() {
        assertEquals(DecoderKindCounts(hardware = 0, software = 0), countDecoderKinds(emptyList()))
    }
}
