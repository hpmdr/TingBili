package cn.debubu.tingbili.core.ui

import androidx.compose.ui.graphics.Color
import cn.debubu.tingbili.core.ui.theme.QrCodeError
import cn.debubu.tingbili.core.ui.theme.QrCodeOnSurface
import cn.debubu.tingbili.core.ui.theme.QrCodeOnSurfaceVariant
import cn.debubu.tingbili.core.ui.theme.QrCodeSuccess
import cn.debubu.tingbili.core.ui.theme.QrCodeSurface
import cn.debubu.tingbili.core.ui.theme.SettingAccentColorFamily
import cn.debubu.tingbili.core.ui.theme.SettingAccentTokens
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 设置分类色板对比度守卫（UI_DESIGN_SYSTEM §2.4 / §7）：
 * 7 个 accent 的浅/深 tint 对各自 background 均需 ≥ 4.5:1（小字/图标共用门槛）。
 */
class TingBiliContrastTest {

    @Test
    fun `setting accent tints meet 4_5 contrast on their backgrounds`() {
        val palette = listOf(
            "PINK" to SettingAccentTokens.pink,
            "GREEN" to SettingAccentTokens.green,
            "AMBER" to SettingAccentTokens.amber,
            "PURPLE" to SettingAccentTokens.purple,
            "INDIGO" to SettingAccentTokens.indigo,
            "CYAN" to SettingAccentTokens.cyan,
            "BLUE" to SettingAccentTokens.blue,
        )
        assertEquals7(palette)
        for ((name, family) in palette) {
            assertAccentContrast("$name light", family.lightTint, family.lightBackground)
            assertAccentContrast("$name dark", family.darkTint, family.darkBackground)
        }
    }

    @Test
    fun `qr code card fixed dark tokens meet 4_5 contrast on white surface`() {
        val tokens = listOf(
            "QrCodeOnSurface" to QrCodeOnSurface,
            "QrCodeOnSurfaceVariant" to QrCodeOnSurfaceVariant,
            "QrCodeError" to QrCodeError,
            "QrCodeSuccess" to QrCodeSuccess,
        )
        for ((name, color) in tokens) {
            assertAccentContrast(name, color, QrCodeSurface)
        }
    }

    private fun assertEquals7(palette: List<Pair<String, SettingAccentColorFamily>>) {
        assertTrue("expected 7 setting accents", palette.size == SettingAccentTokens.all.size)
    }

    private fun assertAccentContrast(label: String, tint: Color, background: Color) {
        val ratio = contrastRatio(tint, background)
        assertTrue(
            "$label contrast $ratio is below 4.5:1 (tint=$tint background=$background)",
            ratio >= 4.5,
        )
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        val lighter = maxOf(la, lb)
        val darker = minOf(la, lb)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearize(color.red) + 0.7152 * linearize(color.green) + 0.0722 * linearize(color.blue)

    private fun linearize(channel: Float): Double {
        val c = channel.toDouble()
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
}
