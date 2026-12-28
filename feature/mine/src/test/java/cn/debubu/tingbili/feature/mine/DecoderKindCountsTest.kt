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
    fun `wide narrow anchor offsets keep decoder row aligned across branches`() {
        // 窄分支首项为 intro+计数（offset 2），宽分支首项即首条解码器（offset 0）
        assertEquals(0, decoderListOffset(wide = true))
        assertEquals(2, decoderListOffset(wide = false))
        // 宽 index 5（第 6 条解码器）→ 窄 index 7；窄 index 7 → 宽 index 5（往返不漂移）
        assertEquals(5, decoderAnchorIndex(firstVisibleIndex = 5, fromWide = true))
        assertEquals(7, decoderTargetIndex(decoderIndex = 5, toWide = false))
        assertEquals(5, decoderAnchorIndex(firstVisibleIndex = 7, fromWide = false))
        assertEquals(5, decoderTargetIndex(decoderIndex = 5, toWide = true))
        // 头部项（intro/计数区）夹取到首条解码器，不越界为负
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 1, fromWide = false))
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 0, fromWide = false))
    }

    @Test
    fun `loading state skips narrow offset and anchors to first row`() {
        // loading 窄分支：intro(0)+loading(1)+「重新读取」(2)，无计数项，偏移 2 不成立
        assertEquals(0, decoderListOffset(wide = false, hasDecoders = false))
        assertEquals(0, decoderListOffset(wide = true, hasDecoders = false))
        // 窄 index=2 是「重新读取」行，不应换算成解码器序号再保持在底行；锚首行、不加 2
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 2, fromWide = false, hasDecoders = false))
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 1, fromWide = false, hasDecoders = false))
        assertEquals(0, decoderTargetIndex(decoderIndex = 2, toWide = false, hasDecoders = false))
        assertEquals(0, decoderTargetIndex(decoderIndex = 0, toWide = false, hasDecoders = false))
        assertEquals(0, decoderTargetIndex(decoderIndex = 0, toWide = true, hasDecoders = false))
    }

    @Test
    fun `empty state skips narrow offset and anchors to first row`() {
        // empty 窄分支：intro(0)+empty(1)+「重新读取」(2)，与 loading 同样无计数项/无解码器行
        assertEquals(0, decoderListOffset(wide = false, hasDecoders = false))
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 2, fromWide = false, hasDecoders = false))
        assertEquals(0, decoderAnchorIndex(firstVisibleIndex = 2, fromWide = true, hasDecoders = false))
        assertEquals(0, decoderTargetIndex(decoderIndex = 2, toWide = false, hasDecoders = false))
        assertEquals(0, decoderTargetIndex(decoderIndex = 2, toWide = true, hasDecoders = false))
    }

    @Test
    fun `empty list yields zero counts`() {
        assertEquals(DecoderKindCounts(hardware = 0, software = 0), countDecoderKinds(emptyList()))
    }
}
