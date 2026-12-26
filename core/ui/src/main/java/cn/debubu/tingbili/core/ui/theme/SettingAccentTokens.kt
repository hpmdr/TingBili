package cn.debubu.tingbili.core.ui.theme

import androidx.compose.ui.graphics.Color

/** 一个设置分类强调色的浅/深两套：tint 用于图标/文字，background 用于 34dp 图标容器。 */
data class SettingAccentColorFamily(
    val lightTint: Color,
    val lightBackground: Color,
    val darkTint: Color,
    val darkBackground: Color,
) {
    fun tint(dark: Boolean): Color = if (dark) darkTint else lightTint
    fun background(dark: Boolean): Color = if (dark) darkBackground else lightBackground
}

/**
 * 白名单例外 Token（UI_DESIGN_SYSTEM §2.4）：设置行图标容器 / 质量徽章等**分类**提示专用。
 *
 * - 仅作分类辅助，不得单独表意（需配文字/图标）；
 * - PINK 不作为主行动色，主行动一律走主题 primary；
 * - DANGER 不在此色板，继续走主题 error / errorContainer（动态取色自动跟随）；
 * - 对比度（tint on background，浅/深两套）由 TingBiliContrastTest 守卫 ≥ 4.5:1。
 * 本文件是白名单例外：禁止在业务代码新增硬编码 Color(0x...)。
 */
object SettingAccentTokens {
    val pink = SettingAccentColorFamily(
        lightTint = Color(0xFFB80C42),
        lightBackground = Color(0xFFFFF0F5),
        darkTint = Color(0xFFFF8EAC),
        darkBackground = Color(0xFF3B1220),
    )
    val green = SettingAccentColorFamily(
        lightTint = Color(0xFF067A55),
        lightBackground = Color(0xFFECFDF5),
        darkTint = Color(0xFF5ED6A6),
        darkBackground = Color(0xFF062B22),
    )
    val amber = SettingAccentColorFamily(
        lightTint = Color(0xFF9A5B00),
        lightBackground = Color(0xFFFFF7E6),
        darkTint = Color(0xFFFFC55A),
        darkBackground = Color(0xFF2E2306),
    )
    val purple = SettingAccentColorFamily(
        lightTint = Color(0xFF6941C6),
        lightBackground = Color(0xFFF3E8FF),
        darkTint = Color(0xFFC2A4FF),
        darkBackground = Color(0xFF231038),
    )
    val indigo = SettingAccentColorFamily(
        lightTint = Color(0xFF3943B7),
        lightBackground = Color(0xFFEEF2FF),
        darkTint = Color(0xFFAEB4FF),
        darkBackground = Color(0xFF1E1B4B),
    )
    val cyan = SettingAccentColorFamily(
        lightTint = Color(0xFF087D96),
        lightBackground = Color(0xFFECFEFF),
        darkTint = Color(0xFF65D8ED),
        darkBackground = Color(0xFF083344),
    )
    val blue = SettingAccentColorFamily(
        lightTint = Color(0xFF0369A1),
        lightBackground = Color(0xFFE8F6FD),
        darkTint = Color(0xFF7DD3FC),
        darkBackground = Color(0xFF0C2A3A),
    )

    /** 全部 7 个分类色（不含 DANGER），供对比度测试等遍历。 */
    val all: List<SettingAccentColorFamily> = listOf(pink, green, amber, purple, indigo, cyan, blue)
}
