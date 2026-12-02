package cn.debubu.tingbili.feature.mine

import org.junit.Assert.assertEquals
import org.junit.Test

/** 用量条口径回归：分母是音频 + 图片两处上限之和，字幕不占配额，越界夹到 1。 */
class CacheUsageRatioTest {
    private val mb = 1024L * 1024L

    @Test
    fun `usage against combined cap`() {
        // 真机口径：音频 261.2MB + 图片 1.3MB + 字幕 431KB ≈ 262.9MB，上限 1GB + 256MB
        val audio = (261.2 * mb).toLong()
        val image = (1.3 * mb).toLong()
        val subtitle = 431L * 1024L
        assertEquals(262.9f / 1280f, cacheUsageRatio(audio, image, subtitle, 1024), 0.001f)
    }

    @Test
    fun `empty caches give zero`() {
        assertEquals(0f, cacheUsageRatio(0L, 0L, 0L, 1024), 0f)
    }

    @Test
    fun `over cap is clamped`() {
        assertEquals(1f, cacheUsageRatio(4096L * mb, 0L, 0L, 1024), 0f)
    }

    @Test
    fun `raising cap lowers ratio`() {
        val used = 512L * mb
        assertEquals(512f / 1280f, cacheUsageRatio(used, 0L, 0L, 1024), 0.001f)
        assertEquals(512f / 2560f, cacheUsageRatio(used, 0L, 0L, 2048), 0.001f)
    }
}
