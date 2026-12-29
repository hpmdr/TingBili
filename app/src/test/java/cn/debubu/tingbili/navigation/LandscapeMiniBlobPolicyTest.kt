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
        // v4：坨高入参由 88dp 改为盘面外径 76dp（px 域不变）；H 407 高窗存 0.65，改窗到 L 高 800：顶 = 0.65*(800-76)
        assertFloat(76f, LANDSCAPE_DISC_DIAMETER_DP)
        val fraction = 0.65f
        assertFloat(0.65f * 724f, fractionToTopPx(fraction, 800f, LANDSCAPE_DISC_DIAMETER_DP))
        // 反向：L 落点换算回比例再落到 H 高，结果比例不变
        val back = topPxToFraction(fractionToTopPx(fraction, 800f, LANDSCAPE_DISC_DIAMETER_DP), 800f, LANDSCAPE_DISC_DIAMETER_DP)
        assertFloat(0.65f, back)
        assertFloat(back * 331f, fractionToTopPx(back, 407f, LANDSCAPE_DISC_DIAMETER_DP))
    }

    @Test
    fun `disc spin period is 40s per revolution and ticks are 24`() {
        assertEquals(40_000, LANDSCAPE_DISC_SPIN_PERIOD_MS)
        assertEquals(1_000, LANDSCAPE_DISC_PULSE_PERIOD_MS)
        assertEquals(24, LANDSCAPE_DISC_TICK_COUNT)
    }

    @Test
    fun `nearest upright delta takes shortest path`() {
        assertFloat(0f, nearestUprightAngleDelta(0f))
        assertFloat(0f, nearestUprightAngleDelta(360f))
        assertFloat(-90f, nearestUprightAngleDelta(90f))
        assertFloat(90f, nearestUprightAngleDelta(270f))
        assertFloat(-179f, nearestUprightAngleDelta(179f))
        assertFloat(179f, nearestUprightAngleDelta(181f))
        // 累计角（多圈）同样回正
        assertFloat(-30f, nearestUprightAngleDelta(3f * 360f + 30f))
        assertFloat(120f, nearestUprightAngleDelta(-120f))
    }

    @Test
    fun `disc pulse level is deterministic bounded and phase scattered`() {
        // 同相位同序号结果恒定（确定性伪律动，不依赖真实音频）
        assertFloat(discPulseLevel(0.25f, 3), discPulseLevel(0.25f, 3))
        // 全相位/全序号有界 0..1
        for (index in 0 until LANDSCAPE_DISC_TICK_COUNT) {
            var phase = 0f
            while (phase < 1f) {
                val level = discPulseLevel(phase, index)
                assertTrue(level in 0f..1f)
                phase += 0.05f
            }
        }
        // 黄金角错相：同一相位下各柱电平不全等（无方向脉动的散布，而非整圈同亮）
        val levels = (0 until LANDSCAPE_DISC_TICK_COUNT).map { discPulseLevel(0.3f, it) }
        assertTrue(levels.distinct().size > 12)
        // 周期性：phase 0 与 1 等价
        assertFloat(discPulseLevel(0f, 5), discPulseLevel(1f, 5))
    }

    @Test
    fun `reduced motion scale zero is reduced and nonzero is normal`() {
        assertTrue(isReducedMotionFromScale(0f))
        assertTrue(!isReducedMotionFromScale(1f))
        assertTrue(!isReducedMotionFromScale(0.5f))
        assertTrue(!isReducedMotionFromScale(2f))
        // 倍率运行中切换：同一纯判定随入参翻转（叶子 ContentObserver 回读同一函数刷新组合）
        assertTrue(isReducedMotionFromScale(0f) != isReducedMotionFromScale(1f))
        assertEquals(120, LANDSCAPE_DISC_REDUCED_MORPH_MS)
    }

    @Test
    fun `pulse level fixed mid when paused or reduced`() {
        // 暂停（任意相位）固定 0.5，不冻结任意相位；减弱同
        for (index in 0 until LANDSCAPE_DISC_TICK_COUNT) {
            assertFloat(0.5f, discPulseLevelForState(false, false, 0.13f, index))
            assertFloat(0.5f, discPulseLevelForState(false, false, 0.87f, index))
            assertFloat(0.5f, discPulseLevelForState(true, true, 0.42f, index))
        }
        // 播放且非减弱走相位电平（与 discPulseLevel 同值）
        assertFloat(
            discPulseLevel(0.3f, 7),
            discPulseLevelForState(true, false, 0.3f, 7),
        )
    }

    @Test
    fun `center tap partition uses 48dp hotspot radius`() {
        // 盘面 152px（76dp@2x）、中央热区 96px（48dp@2x）：中心与半径内判中央，半径外判盘面其余
        assertTrue(isDiscCenterTap(76f, 76f, 152f, 96f))
        assertTrue(isDiscCenterTap(76f + 48f, 76f, 152f, 96f))
        assertTrue(!isDiscCenterTap(76f + 49f, 76f, 152f, 96f))
        assertTrue(!isDiscCenterTap(4f, 4f, 152f, 96f))
        assertTrue(!isDiscCenterTap(76f, 76f - 60f, 152f, 96f))
    }

    @Test
    fun `edge inset default is zero and tunable in policy`() {
        assertFloat(0f, LANDSCAPE_BLOB_EDGE_INSET_PX)
        assertTrue(LANDSCAPE_BLOB_EDGE_INSET_PX >= 0f)
    }
}
