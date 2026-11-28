package cn.debubu.tingbili.core.media

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 解码格式 → 音质档位的反查。
 *
 * 只在「缓存直放、没人解析直链」时才用得上，所以覆盖面必须诚实：
 * 能确定的（杜比/FLAC）就确定，AAC 各档区分不了就必须返回 null。
 */
class AudioCodeInferenceTest {

    private fun format(mime: String?) = Format.Builder().setSampleMimeType(mime).build()

    @Test
    fun `eac3 maps to dolby`() {
        assertEquals(AudioCodeInference.CODE_DOLBY, AudioCodeInference.fromMimeType(MimeTypes.AUDIO_E_AC3))
        assertEquals(AudioCodeInference.CODE_DOLBY, AudioCodeInference.fromMimeType(MimeTypes.AUDIO_E_AC3_JOC))
        assertEquals(AudioCodeInference.CODE_DOLBY, AudioCodeInference.fromMimeType(MimeTypes.AUDIO_AC3))
    }

    @Test
    fun `flac maps to hi res`() {
        assertEquals(AudioCodeInference.CODE_HI_RES, AudioCodeInference.fromMimeType(MimeTypes.AUDIO_FLAC))
    }

    /** AAC 的 64K/132K/192K 三档是同一个 mime，不能靠它区分，必须诚实返回未知 */
    @Test
    fun `aac is undecidable and yields null`() {
        assertNull(AudioCodeInference.fromMimeType(MimeTypes.AUDIO_AAC))
    }

    @Test
    fun `null and unknown mime yield null`() {
        assertNull(AudioCodeInference.fromMimeType(null))
        assertNull(AudioCodeInference.fromMimeType("audio/unknown-codec"))
        assertNull(AudioCodeInference.fromFormat(null))
    }

    @Test
    fun `fromFormat reads sampleMimeType`() {
        assertEquals(AudioCodeInference.CODE_DOLBY, AudioCodeInference.fromFormat(format(MimeTypes.AUDIO_E_AC3)))
        assertEquals(AudioCodeInference.CODE_HI_RES, AudioCodeInference.fromFormat(format(MimeTypes.AUDIO_FLAC)))
        assertNull(AudioCodeInference.fromFormat(format(MimeTypes.AUDIO_AAC)))
    }
}
