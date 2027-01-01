package cn.debubu.tingbili.core.ui.component

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L-05 回归：SheetOverlayHost 高度预算（纯函数）。
 * - 正常/键盘 docked：面板最大高不超过根 imePadding 后的可用高（保留旧 margin 口径）；
 * - 极矮可用高（键盘占去大半屏）：旧 160dp 下限不再反向撑出视口；
 * - 悬浮键盘未报 IME：输入聚焦 settle 后底部预留半屏，面板与操作区移到键盘上方；
 * - 非输入/未聚焦/已上报有效 IME：预留恒 0，既有弹层外观不变；
 * - 悬浮判定采样序列（L-05 P2#1）：抖动回落后两干净采样重判悬浮、迟报 docked 出现即撤销；
 * - `floatingImeSettled` 漏传默认未 settle（P2#2）：不立刻半屏预留；
 * - 曾持续 docked 门控（L-05 P2#3）：真 docked 收起后不回落判悬浮，瞬时抖动不锁存，失焦重置。
 */
class SheetHeightBudgetTest {

    @Test
    fun `normal viewport keeps legacy margins and min floor`() {
        val centered = resolveSheetHeightBudget(availableHeight = 800.dp, centered = true)
        assertDpEquals(0.dp, centered.bottomReserve)
        assertDpEquals(768.dp, centered.panelMaxHeight)

        val bottom = resolveSheetHeightBudget(availableHeight = 800.dp, centered = false)
        assertDpEquals(0.dp, bottom.bottomReserve)
        assertDpEquals(744.dp, bottom.panelMaxHeight)

        // 可用高足够时保留旧 160dp 下限
        assertDpEquals(160.dp, resolveSheetHeightBudget(180.dp, centered = true).panelMaxHeight)
    }

    @Test
    fun `docked ime shrinks panel to post ime viewport and never exceeds available height`() {
        // 屏高 800 - docked IME 320 = 可用 480
        val docked = resolveSheetHeightBudget(
            availableHeight = 480.dp,
            centered = true,
            reportedImeBottom = 320.dp,
            inputFocused = true,
            floatingImeSettled = true,
        )
        assertDpEquals(0.dp, docked.bottomReserve)
        assertDpEquals(448.dp, docked.panelMaxHeight)
        assertTrue(docked.panelMaxHeight <= 480.dp)

        // 极矮可用高（如手机横屏 docked 键盘仅余 ~107dp）：封顶收敛到可用高，不再被 160dp 撑破
        val tiny = resolveSheetHeightBudget(
            availableHeight = 107.dp,
            centered = true,
            reportedImeBottom = 300.dp,
            inputFocused = true,
        )
        assertDpEquals(107.dp, tiny.panelMaxHeight)
        assertTrue(tiny.panelMaxHeight <= 107.dp)

        // 底部表同样不超过可用高
        val tinyBottom = resolveSheetHeightBudget(availableHeight = 120.dp, centered = false)
        assertDpEquals(120.dp, tinyBottom.panelMaxHeight)
    }

    @Test
    fun `floating keyboard reserves half viewport when focused and ime is unreported`() {
        // 平板横屏 800dp，搜狗悬浮键盘不报 WindowInsets.ime：底部预留 400dp
        val floating = resolveSheetHeightBudget(
            availableHeight = 800.dp,
            centered = true,
            reportedImeBottom = 0.dp,
            inputFocused = true,
            floatingImeSettled = true,
        )
        assertDpEquals(400.dp, floating.bottomReserve)
        assertDpEquals(368.dp, floating.panelMaxHeight)
        // 面板（含底部预留）不超可用高：居中在剩余 400dp 区域内，按钮区落在键盘上方
        assertTrue(floating.bottomReserve + floating.panelMaxHeight <= 800.dp)

        // settle 之前（docked 键盘弹起动画早期）不预留，避免误触发跳变
        val settling = resolveSheetHeightBudget(
            availableHeight = 800.dp,
            centered = true,
            reportedImeBottom = 0.dp,
            inputFocused = true,
            floatingImeSettled = false,
        )
        assertDpEquals(0.dp, settling.bottomReserve)
        assertDpEquals(768.dp, settling.panelMaxHeight)
    }

    @Test
    fun `non input or reported ime never reserves floating space`() {
        assertDpEquals(
            0.dp,
            resolveFloatingImeReserve(availableHeight = 800.dp, reportedImeBottom = 0.dp, inputFocused = false),
        )
        assertDpEquals(
            0.dp,
            resolveFloatingImeReserve(
                availableHeight = 800.dp,
                reportedImeBottom = FLOATING_IME_REPORTED_MIN,
                inputFocused = true,
            ),
        )
        assertDpEquals(
            0.dp,
            resolveFloatingImeReserve(availableHeight = 800.dp, reportedImeBottom = 300.dp, inputFocused = true),
        )
        // 低于阈值视为悬浮键盘未上报：预留半屏
        assertDpEquals(
            400.dp,
            resolveFloatingImeReserve(
                availableHeight = 800.dp,
                reportedImeBottom = FLOATING_IME_REPORTED_MIN - 1.dp,
                inputFocused = true,
            ),
        )
    }

    @Test
    fun `degenerate heights clamp safely`() {
        assertDpEquals(0.dp, resolveFloatingImeReserve(0.dp, 0.dp, inputFocused = true))
        assertDpEquals(0.dp, resolveFloatingImeReserve((-10).dp, 0.dp, inputFocused = true))

        val zero = resolveSheetHeightBudget(availableHeight = 0.dp, centered = true, inputFocused = true)
        assertDpEquals(0.dp, zero.bottomReserve)
        assertDpEquals(0.dp, zero.panelMaxHeight)

        val negative = resolveSheetHeightBudget(availableHeight = (-20).dp, centered = false)
        assertDpEquals(0.dp, negative.panelMaxHeight)
    }

    @Test
    fun `floating settled requires two consecutive clean samples`() {
        // 稳定悬浮：两个采样都未报有效 IME 才判悬浮
        assertTrue(resolveFloatingImeSettled(listOf(0.dp, 0.dp)))
        assertTrue(resolveFloatingImeSettled(listOf(0.dp, 0.dp, 0.dp)))
        assertTrue(
            resolveFloatingImeSettled(
                listOf(FLOATING_IME_REPORTED_MIN - 1.dp, FLOATING_IME_REPORTED_MIN - 1.dp),
            ),
        )
        // 采样不足两个不能确认（首采样阶段不立刻预留）
        assertFalse(resolveFloatingImeSettled(emptyList()))
        assertFalse(resolveFloatingImeSettled(listOf(0.dp)))
    }

    @Test
    fun `floating jitter falling back recovers settled after two clean samples`() {
        // 瞬时抖动恰被采样、随后回落：仅一个干净采样时尚未重新确认，不永久锁存为 docked
        assertFalse(resolveFloatingImeSettled(listOf(80.dp, 0.dp)))
        assertFalse(resolveFloatingImeSettled(listOf(0.dp, 80.dp, 0.dp)))
        // 抖动后的两个干净采样重新判悬浮（动态重判路径，抖动在序列任意靠前位置均可）
        assertTrue(resolveFloatingImeSettled(listOf(80.dp, 0.dp, 0.dp)))
        assertTrue(resolveFloatingImeSettled(listOf(0.dp, 80.dp, 0.dp, 0.dp)))
    }

    @Test
    fun `docked late report revokes floating settled`() {
        // 先判悬浮，迟报 docked 出现后任一最近采样达阈值即撤销
        assertTrue(resolveFloatingImeSettled(listOf(0.dp, 0.dp)))
        assertFalse(resolveFloatingImeSettled(listOf(0.dp, 0.dp, 300.dp)))
        assertFalse(resolveFloatingImeSettled(listOf(0.dp, 0.dp, 300.dp, 320.dp)))
        assertFalse(
            resolveFloatingImeSettled(listOf(0.dp, FLOATING_IME_REPORTED_MIN)),
        )
    }

    @Test
    fun `stable docked never settles floating`() {
        assertFalse(resolveFloatingImeSettled(listOf(300.dp)))
        assertFalse(resolveFloatingImeSettled(listOf(300.dp, 320.dp)))
        assertFalse(
            resolveFloatingImeSettled(
                listOf(FLOATING_IME_REPORTED_MIN, FLOATING_IME_REPORTED_MIN),
            ),
        )
    }

    @Test
    fun `sustained docked then hidden does not fall back to floating`() {
        // 持续 docked 段（首尾 ≥300ms）后上报回落（IME 自带按键收起）：门控置位，本轮不再判悬浮
        val samples = listOf(
            0L to 0.dp,
            100L to 300.dp,
            400L to 320.dp,
            2_000L to 0.dp,
            2_100L to 0.dp,
        )
        assertTrue(hasSustainedDocked(samples))
        assertFalse(
            resolveFloatingImeSettled(
                samples = listOf(0.dp, 0.dp),
                sustainedDockedLatched = hasSustainedDocked(samples),
            ),
        )
        // 恰达阈值即记为持续 docked（门槛含等号边界）
        assertTrue(hasSustainedDocked(listOf(0L to 300.dp, FLOATING_IME_SUSTAINED_DOCKED_MS to 300.dp)))
    }

    @Test
    fun `transient floating jitter does not latch sustained docked`() {
        // 瞬时抖动：孤立单采样、或短时多采样但持续 <300ms、或被干净采样打断，均不锁存
        assertFalse(hasSustainedDocked(listOf(0L to 0.dp, 50L to 80.dp, 120L to 0.dp)))
        assertFalse(hasSustainedDocked(listOf(0L to 80.dp, 200L to 80.dp, 250L to 0.dp)))
        assertFalse(
            hasSustainedDocked(
                listOf(0L to 300.dp, 100L to 300.dp, 150L to 0.dp, 200L to 300.dp, 400L to 300.dp),
            ),
        )
        assertFalse(
            hasSustainedDocked(listOf(0L to 300.dp, (FLOATING_IME_SUSTAINED_DOCKED_MS - 1) to 300.dp)),
        )
        // 未锁存且抖动后两采样干净 → 恢复悬浮预留判定
        val jittered = listOf(0L to 0.dp, 50L to 80.dp, 120L to 0.dp, 320L to 0.dp, 420L to 0.dp)
        assertFalse(hasSustainedDocked(jittered))
        assertTrue(
            resolveFloatingImeSettled(
                samples = listOf(0.dp, 0.dp),
                sustainedDockedLatched = hasSustainedDocked(jittered),
            ),
        )
    }

    @Test
    fun `sustained docked gate stable floating and stable docked`() {
        // 稳定悬浮：全程干净采样无持续段，门控不置位且判悬浮
        val floating = listOf(0L to 0.dp, 200L to 0.dp, 300L to 0.dp)
        assertFalse(hasSustainedDocked(floating))
        assertTrue(
            resolveFloatingImeSettled(
                samples = listOf(0.dp, 0.dp),
                sustainedDockedLatched = hasSustainedDocked(floating),
            ),
        )

        // 稳定 docked：持续段置位，当前采样本身亦非干净，双重 false（全程不预留）
        val docked = listOf(0L to 300.dp, 300L to 320.dp)
        assertTrue(hasSustainedDocked(docked))
        assertFalse(
            resolveFloatingImeSettled(
                samples = listOf(300.dp, 320.dp),
                sustainedDockedLatched = hasSustainedDocked(docked),
            ),
        )
    }

    @Test
    fun `sustained docked gate resets when focus session samples are cleared`() {
        // 失焦重置 = 调用方清空本轮样本（生产 !inputFocused 时 imeSamples=emptyList()）：
        // 旧轮持续段不带入新轮，新轮稳定悬浮可重新判悬浮
        val previousSession = listOf(0L to 300.dp, 300L to 300.dp, 1_000L to 0.dp)
        assertTrue(hasSustainedDocked(previousSession))

        val resetSamples = emptyList<Pair<Long, Dp>>()
        assertFalse(hasSustainedDocked(resetSamples))
        val newSession = listOf(5_000L to 0.dp, 5_200L to 0.dp, 5_300L to 0.dp)
        assertFalse(hasSustainedDocked(newSession))
        assertTrue(
            resolveFloatingImeSettled(
                samples = listOf(0.dp, 0.dp),
                sustainedDockedLatched = hasSustainedDocked(newSession),
            ),
        )
    }

    @Test
    fun `omitting floatingImeSettled defaults to unsettled and does not reserve`() {
        // 漏传 floatingImeSettled（默认 false，与生产初值一致）：聚焦未上报也不立刻半屏预留
        val omitted = resolveSheetHeightBudget(
            availableHeight = 800.dp,
            centered = true,
            reportedImeBottom = 0.dp,
            inputFocused = true,
        )
        assertDpEquals(0.dp, omitted.bottomReserve)
        assertDpEquals(768.dp, omitted.panelMaxHeight)

        // 显式 settle 确认悬浮后才预留（对照组与既有悬浮用例同口径）
        val settled = resolveSheetHeightBudget(
            availableHeight = 800.dp,
            centered = true,
            reportedImeBottom = 0.dp,
            inputFocused = true,
            floatingImeSettled = true,
        )
        assertDpEquals(400.dp, settled.bottomReserve)
    }

    private fun assertDpEquals(expected: Dp, actual: Dp) {
        assertEquals(expected.value, actual.value, 0.001f)
    }

    private fun assertTrue(condition: Boolean) {
        org.junit.Assert.assertTrue(condition)
    }

    private fun assertFalse(condition: Boolean) {
        org.junit.Assert.assertFalse(condition)
    }
}
