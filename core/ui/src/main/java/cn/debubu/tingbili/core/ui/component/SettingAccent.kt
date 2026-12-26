package cn.debubu.tingbili.core.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.SettingAccentColorFamily
import cn.debubu.tingbili.core.ui.theme.SettingAccentTokens

data class SettingAccentColors(
    val tint: Color,
    val background: Color,
)

/**
 * 设置行图标色板：页面只传语义色，浅色/深色容器在 [SettingAccentTokens] 统一维护。
 * 保持 enum 与 [SettingAccentColors] 的包路径/API 不变。
 */
enum class SettingAccent {
    PINK,
    GREEN,
    AMBER,
    PURPLE,
    INDIGO,
    CYAN,
    BLUE,
    DANGER;

    @Composable
    fun colors(): SettingAccentColors {
        val family = palette()
        if (family == null) {
            // DANGER 继续走主题 error / errorContainer，动态取色/AMOLED 自动跟随
            return SettingAccentColors(
                tint = MaterialTheme.colorScheme.error,
                background = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
            )
        }
        val dark = LocalDarkTheme.current
        return SettingAccentColors(
            tint = family.tint(dark),
            background = family.background(dark),
        )
    }

    private fun palette(): SettingAccentColorFamily? = when (this) {
        PINK -> SettingAccentTokens.pink
        GREEN -> SettingAccentTokens.green
        AMBER -> SettingAccentTokens.amber
        PURPLE -> SettingAccentTokens.purple
        INDIGO -> SettingAccentTokens.indigo
        CYAN -> SettingAccentTokens.cyan
        BLUE -> SettingAccentTokens.blue
        DANGER -> null
    }
}
