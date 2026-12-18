package cn.debubu.tingbili.core.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFormatTest {

    @Test
    fun `default format follows platform avif support`() {
        assertEquals(ImageFormat.WEBP, ImageFormat.defaultForSdk(29))
        assertEquals(ImageFormat.WEBP, ImageFormat.defaultForSdk(30))
        assertEquals(ImageFormat.AVIF, ImageFormat.defaultForSdk(31))
        assertEquals(ImageFormat.AVIF, ImageFormat.defaultForSdk(35))
    }

    @Test
    fun `missing or unknown key falls back to sdk default`() {
        assertEquals(ImageFormat.default(), ImageFormat.fromKey(null))
        assertEquals(ImageFormat.default(), ImageFormat.fromKey("nope"))
    }

    @Test
    fun `explicit persisted value is kept regardless of sdk`() {
        assertEquals(ImageFormat.AVIF, ImageFormat.fromKey("AVIF"))
        assertEquals(ImageFormat.WEBP, ImageFormat.fromKey("WEBP"))
        assertEquals(ImageFormat.JPEG, ImageFormat.fromKey("JPEG"))
    }
}
