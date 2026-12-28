package cn.debubu.tingbili.core.ui.theme

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

/**
 * 设计 Token 唯一入口（docs/design/UI_DESIGN_SYSTEM.md §2.3/§2.4/§3/§4）。
 *
 * 业务页面只消费这里的语义 Token 与 MaterialTheme 色彩角色；
 * 禁止在 feature 与 app 业务代码自行写死 `Color(0x...)` / 圆角 / 字号。
 * 本文件与 SettingAccentTokens.kt 是仅有的白名单例外文件。
 */

/** 8dp 网格间距 + 4dp 半档，以及设计系统明确列出的尺寸常量。 */
object TingBiliDimens {
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp
    val space12 = 48.dp

    /** 可达性最小触摸目标。 */
    val minTouchTarget = 48.dp
    /** 矮窗紧凑顶栏/紧凑页级条视觉高度。 */
    val compactTopBarHeight = 40.dp
    /** 常规顶栏展开高度。 */
    val topBarHeight = 64.dp
    /** 设置行最小高度。 */
    val settingsRowMinHeight = 56.dp
    /** 列表行最小高度。 */
    val listRowMinHeight = 72.dp
    /** 单列内容最大宽度（列表/设置）。 */
    val contentMaxWidth = 840.dp
    /** 长文/正文阅读最大宽度。 */
    val readingMaxWidth = 720.dp
    /** 表单最大宽度。 */
    val formMaxWidth = 640.dp
    /** 双栏 pane 最小宽度（文本类）。 */
    val paneMinWidth = 320.dp
    /** 双栏分隔线厚度。 */
    val paneDividerThickness = 1.dp
    /** 双栏分隔线透明度（outlineVariant 弱化，设置常驻壳与共享分栏骨架同值）。 */
    const val paneDividerAlpha = 0.55f
    /** 卡片网格最小列宽与最大列数。 */
    val gridMinCellWidth = 340.dp
    const val gridMaxColumns = 3
    /** 选中卡片边框。 */
    val selectionBorderWidth = 1.dp
}

/** Shape Scale（UI_DESIGN_SYSTEM §4.2）：禁止新增未列出的圆角值。 */
object TingBiliShapes {
    val extraSmall = RoundedCornerShape(4.dp)
    val small = RoundedCornerShape(8.dp)
    val medium = RoundedCornerShape(12.dp)
    val large = RoundedCornerShape(16.dp)
    val xLarge = RoundedCornerShape(20.dp)
    val xxLarge = RoundedCornerShape(28.dp)
    val full = RoundedCornerShape(percent = 50)
}

/** 低海拔优先：默认无阴影，卡片 1dp，悬浮元素 6dp（UI_DESIGN_SYSTEM §4.3）。 */
object TingBiliElevation {
    val flat = 0.dp
    val card = 1.dp
    val raised = 2.dp
    val floating = 6.dp
}

/** 动效时长与缓动（UI_DESIGN_SYSTEM §4.6）：状态 150–200ms，窗格 220–250ms。 */
object TingBiliMotion {
    const val STATE_CHANGE_MS = 180
    const val PANE_TRANSITION_MS = 240
    const val SHEET_ENTER_MS = 250
    val Easing: Easing = FastOutSlowInEasing
}

// ---- 白名单例外 Token：媒体遮罩（UI_DESIGN_SYSTEM §2.4）----
// 仅用于图片/封面/封面色块之上的角标底与进度轨道衬底：
// 时长角标 MediaScrimMedium；播放中角标 MediaScrimStrong；封面进度轨道衬底 MediaScrimSoft。
// 覆盖文字统一用 MediaOnScrim（白）；不得用于普通表面/正文。
/** ≈70% 黑：播放中角标。 */
val MediaScrimStrong = Color(0xB3000000)
/** 60% 黑：时长角标。 */
val MediaScrimMedium = Color(0x99000000)
/** ≈35% 黑：封面进度轨道衬底。 */
val MediaScrimSoft = Color(0x59000000)
/** 媒体遮罩之上的覆盖文字（白），仅用于 MediaScrim* 角标/封面进度文字。 */
val MediaOnScrim = Color.White

// ---- 白名单例外 Token：登录二维码白卡（UI_DESIGN_SYSTEM §2.4）----
// 仅用于登录二维码卡：二维码必须黑码白底才能被相机识别，不随深色反转。
// 白底固定，因此卡内状态色也必须用固定深色（不能跟随深色主题的浅 tone，否则白底对比度不足）。
/** 二维码白卡底（纯白）。 */
val QrCodeSurface = Color.White
/** 二维码白卡 1dp 边框（浅灰，仅作白卡与周围表面的分隔）。 */
val QrCodeBorder = Color(0xFFEAEAEA)
/** 白卡上的主文字/图标（近黑，对比度 ≥4.5:1）。 */
val QrCodeOnSurface = Color(0xFF1F1F1F)
/** 白卡上的次要文字/加载状态（深灰，对比度 ≥4.5:1）。 */
val QrCodeOnSurfaceVariant = Color(0xFF5F6368)
/** 白卡上的失败/错误状态。 */
val QrCodeError = Color(0xFFB3261E)
/** 白卡上的成功状态。 */
val QrCodeSuccess = Color(0xFF146C43)

// ---- 白名单例外 Token：HSV 取色器覆盖层与选环（UI_DESIGN_SYSTEM §2.4）----
// 仅用于外观页自定义取色浮层的饱和度/明度白黑覆盖层、色相条与选环描边，
// 以及明暗示意；属取色工具专属色，不随主题/动态取色变化，集中在此管理，不得外溢到普通界面。
/** 取色器白色覆盖层 / 选环白色描边。 */
val PickerOverlayWhite = Color(0xFFFFFFFF)
/** 取色器黑色阴影覆盖层。 */
val PickerOverlayBlack = Color(0xFF000000)
/** 取色器选环深色反差描边（白环外再套一圈，保证浅色底上可见）。 */
val PickerOverlayRing = Color(0xFF333333)

private const val SELECTION_BRUSH_START_ALPHA = 0.16f
private const val SELECTION_BRUSH_END_ALPHA = 0.05f
private const val SELECTION_BORDER_ALPHA = 0.30f
private const val ACCENT_CONTAINER_DARK_ALPHA = 0.22f
private const val ACCENT_CONTAINER_LIGHT_ALPHA = 0.08f

/**
 * 选中行高亮配方（UI_DESIGN_SYSTEM §2.3）：
 * 水平渐变 primary 0.16 → 0.05，自动跟随动态取色/自定义 seed。
 * 只用于「当前播放/当前选中项」这一个语义。
 */
/**
 * 设置常驻分栏壳左/右 pane 底色角色（Q5 分工收口）：左 `surface` / 右 `surfaceContainerLowest`，
 * 浅/深/AMOLED 均由 M3 色彩角色保持一档层差，禁止业务层另写死颜色。
 */
@Composable
@ReadOnlyComposable
fun settingsLeftPaneColor(): Color = MaterialTheme.colorScheme.surface

@Composable
@ReadOnlyComposable
fun settingsRightPaneColor(): Color = MaterialTheme.colorScheme.surfaceContainerLowest

@Composable
fun tingBiliSelectionBrush(): Brush {
    val primary = MaterialTheme.colorScheme.primary
    return remember(primary) {
        Brush.horizontalGradient(
            colors = listOf(
                primary.copy(alpha = SELECTION_BRUSH_START_ALPHA),
                primary.copy(alpha = SELECTION_BRUSH_END_ALPHA),
            )
        )
    }
}

/** 选中卡片/行 1dp 主色弱边框（primary 0.30）。 */
@Composable
fun tingBiliSelectionBorder(): BorderStroke =
    BorderStroke(
        width = TingBiliDimens.selectionBorderWidth,
        color = MaterialTheme.colorScheme.primary.copy(alpha = SELECTION_BORDER_ALPHA),
    )

/**
 * 图标底/分类块强调容器：浅色 primary 0.08、深色 primary 0.22。
 * 走主题色 + LocalDarkTheme，不写死品牌色，动态取色可跟随。
 */
@Composable
fun tingBiliAccentContainer(): Color {
    val primary = MaterialTheme.colorScheme.primary
    val alpha = if (LocalDarkTheme.current) ACCENT_CONTAINER_DARK_ALPHA else ACCENT_CONTAINER_LIGHT_ALPHA
    return remember(primary, alpha) { primary.copy(alpha = alpha) }
}

/** 数字/计时样式 Token（UI_DESIGN_SYSTEM §3）：禁止页面内写 fontFeatureSettings/大字号硬编码。 */
object TingBiliType {
    /** 等宽数字（tabular）：时间、进度、百分比等，避免数字跳动。 */
    val numeric: TextStyle
        @Composable
        get() = numericOf(MaterialTheme.typography.bodyMedium)

    /** 播放计时倒计时：displayMedium（45sp） + tabular，随字体缩放；不写死 76sp。 */
    val PlayerCountdown: TextStyle
        @Composable
        get() = playerCountdown(large = false)

    /** 任意基准样式叠加 tabular 数字。 */
    fun numericOf(base: TextStyle): TextStyle = base.copy(fontFeatureSettings = "tnum")

    /** 大屏可选 displayLarge（57sp） + tabular。 */
    @Composable
    fun playerCountdown(large: Boolean = false): TextStyle = numericOf(
        if (large) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displayMedium
    )
}
