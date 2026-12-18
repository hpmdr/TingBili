package cn.debubu.tingbili.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.ThemeMode

/** 当前生效的深色模式（含用户手动覆盖），供各页面做明暗分支，替代 isSystemInDarkTheme() */
val LocalDarkTheme = staticCompositionLocalOf { false }
/** 深色风格是否为纯黑（false = 深灰）：硬编码深色色值的页面跟随它分支 */
val LocalDarkAmoled = staticCompositionLocalOf { false }

@Composable
fun TingBiliTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: ThemeMode = ThemeMode.DEFAULT,
    customThemeColorArgb: Int = PreferencesRepository.DEFAULT_THEME_COLOR,
    darkAmoled: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    // 十几次 blend/contentColor 全是纯计算：HSV 拖动每帧都重算，remember 按输入缓存
    val scheme = remember(themeMode, darkTheme, customThemeColorArgb, darkAmoled) {
        when {
            // 动态取色是 API 31+ 能力；低版本与备份恢复带过来的 SYSTEM 值回退品牌色
            themeMode == ThemeMode.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                if (darkTheme && darkAmoled) applyAmoledBlack(dynamic) else dynamic
            }
            themeMode == ThemeMode.CUSTOM -> brandedColorScheme(Color(customThemeColorArgb), darkTheme, darkAmoled)
            else -> brandedColorScheme(Color(PreferencesRepository.DEFAULT_THEME_COLOR), darkTheme, darkAmoled)
        }
    }
    CompositionLocalProvider(
        LocalDarkTheme provides darkTheme,
        LocalDarkAmoled provides darkAmoled
    ) {
        MaterialTheme(colorScheme = scheme, typography = Typography, content = content)
    }
}

/** seed 派生整套 tonal：自定义取色器的实时预览与落库共用它，所见即所得。 */
fun brandedColorScheme(seed: Color, dark: Boolean, amoled: Boolean = true): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val primary = if (dark) blend(seed, Color.White, 0.12f) else seed
    val onPrimary = contentColor(primary)
    val primaryContainer = if (dark) {
        blend(seed, Color.Black, 0.58f)
    } else {
        blend(seed, Color.White, 0.72f)
    }
    val secondary = if (dark) blend(seed, Color.White, 0.32f) else blend(seed, Color.Black, 0.18f)
    val secondaryContainer = if (dark) {
        blend(seed, Color.Black, 0.66f)
    } else {
        blend(seed, Color.White, 0.82f)
    }
    val tertiary = blend(primary, Color(0xFF53B8FF), 0.28f)

    val branded = base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = contentColor(primaryContainer),
        secondary = secondary,
        onSecondary = contentColor(secondary),
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = contentColor(secondaryContainer),
        tertiary = tertiary,
        onTertiary = contentColor(tertiary),
        surfaceTint = primary,
        inversePrimary = primary
    )
    // OLED 纯黑：深色 + 纯黑风格下背景/表面全压到黑系，像素不发光，深夜不晃眼；
    // 深灰风格保持 Material 默认深灰
    return if (dark && amoled) applyAmoledBlack(branded) else branded
}

/**
 * AMOLED 纯黑覆盖：只动背景/表面层级，不动 primary/功能色。
 * background/surface 归零为纯黑，容器按层级给 0A/12/1A/24，保证卡片/弹窗仍有层次。
 */
internal fun applyAmoledBlack(scheme: ColorScheme): ColorScheme {
    return scheme.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF1A1A1A),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0A0A0A),
        surfaceContainer = Color(0xFF121212),
        surfaceContainerHigh = Color(0xFF1A1A1A),
        surfaceContainerHighest = Color(0xFF242424),
        surfaceVariant = Color(0xFF121212)
    )
}

/**
 * 亮扫唱过层：主题色同色相派生（浅色向黑加深 / 深色向白提亮），色相不断，
 * 唱过是"更浓/更亮的同款主题色"。换自定义色、动态取色自动跟，不写死黑/白。
 */
fun lyricSweepSung(primary: Color, darkTheme: Boolean): Color =
    if (darkTheme) blend(primary, Color.White, LYRIC_SWEEP_LIGHTEN_FRACTION)
    else blend(primary, Color.Black, LYRIC_SWEEP_DEEPEN_FRACTION)

/** 亮扫浅色加深比例：粉 seed 下 #FF6699 → 深粉，底/扫可辨且同色相。 */
const val LYRIC_SWEEP_DEEPEN_FRACTION = 0.35f
/** 亮扫深色提亮比例：深色 primary 本就偏亮，55% 到近白粉，保持辉光感。 */
const val LYRIC_SWEEP_LIGHTEN_FRACTION = 0.55f

private fun contentColor(background: Color): Color {
    // 按 WCAG 对比度在黑/白中取更高的一个：中间亮度的品牌粉配白字只有 2.76:1（H3）。
    val luminance = background.luminance()
    val contrastWithWhite = 1.05f / (luminance + 0.05f)
    val contrastWithBlack = (luminance + 0.05f) / 0.05f
    return if (contrastWithWhite >= contrastWithBlack) Color.White else Color.Black
}

private fun blend(from: Color, to: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = 1f
    )
}
