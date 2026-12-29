package cn.debubu.tingbili.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横屏贴边坨位置政策（E1）：比例↔px 钳制、矮窗退化、1/8 吸附（含中点向上）、
 * 步进、展开条双向钳制、旋转比例恢复、默认 0.65、右缘内缩量为 0。
 */
class LandscapeMiniBlobPolicyTest {

    private fun assertFloat(expected: Float, actual: Float) =
        assertEquals(expected, actual, 0.0001f)

    @Test
    fun `default fraction is 0_65`() {
        assertFloat(0.65f, LANDSCAPE_BLOB_DEFAULT_FRACTION_Y)
        assertFloat(0.65f, clampBlobFraction(0.65f))
    }

    @Test
    fun `clamp fraction lower and upper bounds`() {
        assertFloat(0f, clampBlobFraction(-0.5f))
        assertFloat(1f, clampBlobFraction(1.5f))
        assertFloat(0f, clampBlobFraction(0f))
        assertFloat(1f, clampBlobFraction(1f))
        assertFloat(0.3f, clampBlobFraction(0.3f))
    }

    @Test
    fun `clamp fraction NaN falls back to default`() {
        assertFloat(LANDSCAPE_BLOB_DEFAULT_FRACTION_Y, clampBlobFraction(Float.NaN))
    }

    @Test
    fun `fraction to top px maps proportionally`() {
        // avail 1000、坨高 200：maxTop 800；0.65 → 520
        assertFloat(520f, fractionToTopPx(0.65f, 1000f, 200f))
        assertFloat(0f, fractionToTopPx(0f, 1000f, 200f))
        assertFloat(800f, fractionToTopPx(1f, 1000f, 200f))
    }

    @Test
    fun `top px to fraction inverts and clamps`() {
        assertFloat(0.65f, topPxToFraction(520f, 1000f, 200f))
        assertFloat(0f, topPxToFraction(-50f, 1000f, 200f))
        assertFloat(1f, topPxToFraction(9999f, 1000f, 200f))
    }

    @Test
    fun `degenerate avail shorter than blob pins top to zero and keeps fraction`() {
        assertFloat(0f, fractionToTopPx(0.65f, 150f, 200f))
        assertFloat(0f, topPxToFraction(80f, 150f, 200f))
        assertFloat(0f, blobMaxTopPx(150f, 200f))
        // 比例本身不被改写：窗高恢复后仍可按原比例落位（由壳根状态持有）
        assertFloat(0.65f, clampBlobFraction(0.65f))
    }

    @Test
    fun `degenerate avail equals blob height`() {
        assertFloat(0f, fractionToTopPx(1f, 200f, 200f))
        assertFloat(0f, topPxToFraction(0f, 200f, 200f))
    }

    @Test
    fun `degenerate tiny and zero avail heights`() {
        assertFloat(0f, fractionToTopPx(0.5f, 10f, 200f))
        assertFloat(0f, fractionToTopPx(0.5f, 0f, 200f))
        assertFloat(0f, topPxToFraction(5f, 0f, 200f))
    }

    @Test
    fun `snap picks nearest eighth tier`() {
        assertFloat(0.5f, snapBlobFraction(0.51f))
        assertFloat(0.625f, snapBlobFraction(0.60f))
        assertFloat(0.625f, snapBlobFraction(0.65f))
        assertFloat(0.75f, snapBlobFraction(0.70f))
        assertFloat(0f, snapBlobFraction(0.02f))
        assertFloat(1f, snapBlobFraction(0.98f))
    }

    @Test
    fun `snap midpoint ties upward`() {
        // 0 与 0.125 的中点 0.0625 → 向上取 0.125；0.5625（0.5 与 0.625 中点）→ 0.625
        assertFloat(0.125f, snapBlobFraction(0.0625f))
        assertFloat(0.625f, snapBlobFraction(0.5625f))
        // 中点稍下则取下档
        assertFloat(0f, snapBlobFraction(0.0624f))
        assertFloat(0.5f, snapBlobFraction(0.5624f))
    }

    @Test
    fun `snap clamps out of range fractions`() {
        assertFloat(0f, snapBlobFraction(-1f))
        assertFloat(1f, snapBlobFraction(2f))
    }

    @Test
    fun `step moves one tier from snapped position`() {
        // 0.65 先吸附 0.625，下移一档 → 0.75，上移一档 → 0.5
        assertFloat(0.75f, stepBlobFraction(0.65f, +1))
        assertFloat(0.5f, stepBlobFraction(0.65f, -1))
        assertFloat(0.125f, stepBlobFraction(0f, +1))
        assertFloat(0.875f, stepBlobFraction(1f, -1))
    }

    @Test
    fun `step clamps at bounds`() {
        assertFloat(0f, stepBlobFraction(0f, -1))
        assertFloat(1f, stepBlobFraction(1f, +1))
    }

    @Test
    fun `expanded top centers on blob and clamps at top`() {
        // avail 1000、坨 200、展开 100：fraction 0 → 坨中心 100 → 展开顶 50
        assertFloat(50f, expandedTopPx(0f, 1000f, 200f, 100f))
        // 展开更高（400）时中心对齐会为负 → 钳到 0
        assertFloat(0f, expandedTopPx(0f, 1000f, 200f, 400f))
    }

    @Test
    fun `expanded top clamps at bottom`() {
        // fraction 1：坨中心 900 → 期望顶 850；maxTop(展开100)=900，不钳
        assertFloat(850f, expandedTopPx(1f, 1000f, 200f, 100f))
        // 展开条 300：中心对齐顶 750；maxTop=700 → 钳到 700
        assertFloat(700f, expandedTopPx(1f, 1000f, 200f, 300f))
    }

    @Test
    fun `expanded taller than avail pins to top`() {
        assertFloat(0f, expandedTopPx(0.65f, 300f, 200f, 500f))
        assertFloat(0f, expandedTopPx(0.65f, 0f, 200f, 100f))
    }

    @Test
    fun `rotation keeps fraction and remaps to new avail height`() {
        // H 407dp 高窗存 0.65，旋转/改窗到 L 高 800：顶 = 0.65*(800-88)
        val fraction = 0.65f
        assertFloat(0.65f * 712f, fractionToTopPx(fraction, 800f, 88f))
        // 反向：L 落点换算回比例再落到 H 高，结果比例不变
        val back = topPxToFraction(fractionToTopPx(fraction, 800f, 88f), 800f, 88f)
        assertFloat(0.65f, back)
        assertFloat(back * 319f, fractionToTopPx(back, 407f, 88f))
    }

    @Test
    fun `edge inset default is zero and tunable in policy`() {
        assertFloat(0f, LANDSCAPE_BLOB_EDGE_INSET_PX)
        assertTrue(LANDSCAPE_BLOB_EDGE_INSET_PX >= 0f)
    }
}
