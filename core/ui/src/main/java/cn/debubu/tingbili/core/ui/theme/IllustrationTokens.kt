package cn.debubu.tingbili.core.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 一组图片格式示意插画配色（天空顶 / 天空底 / 地面 / 太阳）。
 * 插画属内容装饰、不承载可读文字，也不随动态取色或自定义 seed 变化。
 */
data class FormatIllustrationColors(
    val skyTop: Color,
    val skyBottom: Color,
    val ground: Color,
    val sun: Color,
)

/** 单一格式插画的固定明暗两套（UI_DESIGN_SYSTEM §2.4：需有明暗两套）。 */
data class FormatIllustrationPalette(
    val light: FormatIllustrationColors,
    val dark: FormatIllustrationColors,
) {
    fun colors(isDark: Boolean): FormatIllustrationColors = if (isDark) dark else light
}

/**
 * 白名单例外 Token（UI_DESIGN_SYSTEM §2.4「图片格式插画 FormatIllustration*」）：
 * - 仅用于 `ImageFormatScreen` 的 AVIF / WebP / JPEG 示意插画与插画上的体积角标；
 * - 固定明暗两套，仅装饰（不承载可读/语义文字），不参与主题派生；
 * - 除本文件外，业务页面不得再写插画 `Color(0x...)` / `Color.White` / `Color.Black.copy(...)`。
 */
object FormatIllustrationTokens {
    /** AVIF：夜色 + 品牌粉太阳。 */
    val avif = FormatIllustrationPalette(
        light = FormatIllustrationColors(
            skyTop = Color(0xFF33427A),
            skyBottom = Color(0xFFAFC0FF),
            ground = Color(0xFF26325E),
            sun = Color(0xFFFF7A9E),
        ),
        dark = FormatIllustrationColors(
            skyTop = Color(0xFF14141E),
            skyBottom = Color(0xFF4A4A6E),
            ground = Color(0xFF0B0B13),
            sun = Color(0xFFFB7299),
        ),
    )

    /** WebP：晴空蓝 + 暖黄太阳。 */
    val webp = FormatIllustrationPalette(
        light = FormatIllustrationColors(
            skyTop = Color(0xFF4F86C6),
            skyBottom = Color(0xFFCBE4FA),
            ground = Color(0xFF3D6DA5),
            sun = Color(0xFFFFD965),
        ),
        dark = FormatIllustrationColors(
            skyTop = Color(0xFF1E3A5F),
            skyBottom = Color(0xFF7FB2E5),
            ground = Color(0xFF1C2F4A),
            sun = Color(0xFFFFE08A),
        ),
    )

    /** JPEG：灰度山景 + 米白太阳。 */
    val jpeg = FormatIllustrationPalette(
        light = FormatIllustrationColors(
            skyTop = Color(0xFF8A8A96),
            skyBottom = Color(0xFFECECF1),
            ground = Color(0xFF74747E),
            sun = Color(0xFFFFF0B8),
        ),
        dark = FormatIllustrationColors(
            skyTop = Color(0xFF55555E),
            skyBottom = Color(0xFFCFCFD6),
            ground = Color(0xFF62626B),
            sun = Color(0xFFFFF3C4),
        ),
    )

    /** 插画上体积角标遮罩：复用媒体角标配方 MediaScrimMedium（60% 黑）。 */
    val badgeScrim: Color = MediaScrimMedium

    /** 插画上体积角标文字：仅覆盖在暗遮罩上，白字保证可读。 */
    val badgeText: Color = Color(0xFFFFFFFF)
}
