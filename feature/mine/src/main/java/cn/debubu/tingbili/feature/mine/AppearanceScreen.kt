package cn.debubu.tingbili.feature.mine

import android.os.Build
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.DarkMode
import cn.debubu.tingbili.core.data.model.DarkThemeStyle
import cn.debubu.tingbili.core.data.model.ThemeMode
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.component.SettingSectionLabel
import cn.debubu.tingbili.core.ui.component.SettingsGroup
import cn.debubu.tingbili.core.ui.component.TingBiliSegmentOption
import cn.debubu.tingbili.core.ui.component.TingBiliSlidingSegmentedRow
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.LocalDarkTheme
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliMotion
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.brandedColorScheme

/** 二级页：外观设置（深色模式 / 深色风格 / 主题色）。 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AppearanceScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    vm: AppearanceViewModel = hiltViewModel(),
) {
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val darkMode by vm.darkMode.collectAsStateWithLifecycle()
    val darkThemeStyle by vm.darkThemeStyle.collectAsStateWithLifecycle()
    val customThemeColor by vm.customThemeColor.collectAsStateWithLifecycle()
    val showCustomSheet = vm.showCustomSheet

    val context = LocalContext.current
    val darkTheme = LocalDarkTheme.current
    // 动态取色需 API 31+；低版本「跟随系统」卡片置灰不可选，预览色回退品牌色
    val dynamicSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val systemColor = remember(context, darkTheme, dynamicSupported) {
        if (dynamicSupported) {
            val scheme = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            scheme.primary
        } else {
            brandedColorScheme(Color(PreferencesRepository.DEFAULT_THEME_COLOR), darkTheme).primary
        }
    }
    val onDynamicUnavailableClick: () -> Unit = {
        Toast.makeText(context, "跟随系统取色需要 Android 12 及以上系统版本", Toast.LENGTH_SHORT).show()
    }

    // 滚动保态：宽/窄分支共用同一 saveable 状态（分支切换不回顶，§4.4）
    val pageScrollState = rememberScrollState()
    val previewScrollState = rememberScrollState()
    SettingsSubpageScaffold(
        currentSection = SettingsSection.APPEARANCE,
        onBack = onBack,
        onOpenSection = onOpenSection,
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val wide = isWideSettingsContent(maxWidth, allowsSettingsTextSplit())
            val sections: @Composable ColumnScope.() -> Unit = {
                AppearanceDarkModeSection(
                    selected = darkMode,
                    onSelect = vm::setDarkMode,
                )
                // 深色风格常驻显示：浅色生效（含跟随系统且系统为浅色）时整组置灰不可选，页面不跳动
                AppearanceDarkStyleSection(
                    selected = darkThemeStyle,
                    enabled = darkTheme,
                    onSelect = vm::setDarkThemeStyle,
                )
                AppearanceThemeColorSection(
                    themeMode = themeMode,
                    customThemeColor = customThemeColor,
                    systemColor = systemColor,
                    dynamicSupported = dynamicSupported,
                    onThemeModeChange = vm::setThemeMode,
                    onCustomClick = { vm.openCustomColorSheet(customThemeColor) },
                    onDynamicUnavailableClick = onDynamicUnavailableClick,
                )
            }
            if (wide) {
                // 预览 + 控件（容器 ≥720dp）：左 38% 粘性实时主题预览，右 62% 控件列滚动。
                val contentWidth = maxWidth.coerceAtMost(SettingsWideContentMaxWidth)
                val widths = resolvePreviewControlWidths(contentWidth, previewFraction = 0.38f)
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(SettingsWideContentMaxWidth)
                        .padding(
                            horizontal = SettingsContentHorizontalPadding,
                            vertical = 16.dp,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(SettingsTwoColumnGap),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .width(widths.previewWidth)
                            .fillMaxHeight()
                            .verticalScroll(previewScrollState)
                            .padding(bottom = MiniPlayerClearance),
                    ) {
                        ThemePreviewCard(modifier = Modifier.fillMaxWidth())
                    }
                    Column(
                        modifier = Modifier
                            .width(widths.controlsWidth)
                            .fillMaxHeight()
                            .verticalScroll(pageScrollState)
                            .padding(bottom = MiniPlayerClearance),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                        content = sections,
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(TingBiliDimens.readingMaxWidth)
                        .verticalScroll(pageScrollState)
                        .padding(bottom = MiniPlayerClearance)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    content = sections,
                )
            }
        }
    }

    if (showCustomSheet) {
        CustomColorSheet(
            vm = vm,
            onApply = {
                vm.setCustomThemeColor(it)
                vm.closeCustomColorSheet()
            },
            onDismiss = { vm.closeCustomColorSheet() },
        )
    }
}

@Composable
private fun AppearanceDarkModeSection(
    selected: DarkMode,
    onSelect: (DarkMode) -> Unit,
) {
    Column {
        SettingSectionLabel("深色模式")
        SettingsGroup {
            DarkModeSegmentedRow(selected = selected, onSelect = onSelect)
        }
    }
}

@Composable
private fun AppearanceDarkStyleSection(
    selected: DarkThemeStyle,
    enabled: Boolean,
    onSelect: (DarkThemeStyle) -> Unit,
) {
    Column {
        SettingSectionLabel("深色风格")
        DarkStyleCards(selected = selected, onSelect = onSelect, enabled = enabled)
    }
}

@Composable
private fun AppearanceThemeColorSection(
    themeMode: ThemeMode,
    customThemeColor: Int,
    systemColor: Color,
    dynamicSupported: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onCustomClick: () -> Unit,
    onDynamicUnavailableClick: () -> Unit,
) {
    Column {
        SettingSectionLabel("主题色")
        ThemeColorCards(
            themeMode = themeMode,
            customThemeColor = customThemeColor,
            systemColor = systemColor,
            dynamicSupported = dynamicSupported,
            onThemeModeChange = onThemeModeChange,
            onCustomClick = onCustomClick,
            onDynamicUnavailableClick = onDynamicUnavailableClick,
        )
    }
}

/**
 * 深色模式三段胶囊，横排。弹性滑动与配色走全局 TingBiliSlidingSegmentedRow
 * （主色款，与字幕页等设置页分段统一几何：12dp 轨道圆角、无内边距、8dp 段距、14dp 纵向内边距）。
 */
@Composable
private fun DarkModeSegmentedRow(
    selected: DarkMode,
    onSelect: (DarkMode) -> Unit,
) {
    TingBiliSlidingSegmentedRow(
        options = listOf(
            TingBiliSegmentOption(DarkMode.FOLLOW_SYSTEM, "跟随系统", "自动切换"),
            TingBiliSegmentOption(DarkMode.LIGHT, "浅色", "始终日间"),
            TingBiliSegmentOption(DarkMode.DARK, "深色", "始终夜间"),
        ),
        selected = selected,
        onSelect = onSelect,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        trackRadius = 12.dp,
        internalPadding = 0.dp,
        gap = 8.dp,
        segmentVerticalPadding = 14.dp,
    )
}

/** 深色风格双卡，带 mini 界面示意，横排。浅色生效时 enabled=false 整组淡出不可选。 */
@Composable
private fun DarkStyleCards(
    selected: DarkThemeStyle,
    onSelect: (DarkThemeStyle) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        DarkStyleMini(
            title = "深灰",
            isBlack = false,
            isSelected = selected == DarkThemeStyle.DARK_GRAY,
            onClick = { onSelect(DarkThemeStyle.DARK_GRAY) },
            modifier = Modifier.weight(1f),
            enabled = enabled,
        )
        DarkStyleMini(
            title = "纯黑",
            isBlack = true,
            isSelected = selected == DarkThemeStyle.PURE_BLACK,
            onClick = { onSelect(DarkThemeStyle.PURE_BLACK) },
            modifier = Modifier.weight(1f),
            enabled = enabled,
        )
    }
}

@Composable
private fun DarkStyleMini(
    title: String,
    isBlack: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.xLarge
    val borderColor = if (isSelected) scheme.primary else scheme.outlineVariant
    val alpha by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.38f,
        animationSpec = tween(TingBiliMotion.STATE_CHANGE_MS, easing = TingBiliMotion.Easing),
        label = "styleAlpha",
    )
    Column(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(shape)
            .border(TingBiliDimens.selectionBorderWidth, borderColor, shape)
            .background(scheme.surfaceContainerLow)
            .selectable(
                selected = isSelected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        // 深色风格小样统一走主题表面角色：纯黑 = surfaceContainerLowest（AMOLED 为纯黑），
        // 深灰 = surfaceContainerHigh（相对更亮一档），随主题/AMOLED 自动变化，不写死 hex。
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .background(if (isBlack) scheme.surfaceContainerLowest else scheme.surfaceContainerHigh)
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    Modifier.fillMaxWidth(0.55f).height(9.dp)
                        .clip(TingBiliShapes.full)
                        .background(scheme.onSurface.copy(alpha = 0.9f)),
                )
                Box(
                    Modifier.fillMaxWidth(0.8f).height(7.dp)
                        .clip(TingBiliShapes.full)
                        .background(scheme.onSurface.copy(alpha = 0.28f)),
                )
                Box(
                    Modifier.fillMaxWidth(0.65f).height(7.dp)
                        .clip(TingBiliShapes.full)
                        .background(scheme.onSurface.copy(alpha = 0.28f)),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Spacer(Modifier.weight(1f))
            if (isSelected) {
                Box(
                    modifier = Modifier.size(18.dp).clip(TingBiliShapes.full)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

/** 主题色三药丸卡，横排。点自定义走原 BottomSheet 重选。 */
@Composable
private fun ThemeColorCards(
    themeMode: ThemeMode,
    customThemeColor: Int,
    systemColor: Color,
    dynamicSupported: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onCustomClick: () -> Unit,
    onDynamicUnavailableClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
    ) {
        ThemeColorDot(
            title = "默认",
            hex = Color(PreferencesRepository.DEFAULT_THEME_COLOR).toHex(),
            color = Color(PreferencesRepository.DEFAULT_THEME_COLOR),
            isSelected = themeMode == ThemeMode.DEFAULT,
            onClick = { onThemeModeChange(ThemeMode.DEFAULT) },
            modifier = Modifier.weight(1f),
        )
        ThemeColorDot(
            title = "跟随系统",
            hex = if (dynamicSupported) "DYNAMIC" else "Android 12+",
            color = systemColor,
            isSelected = themeMode == ThemeMode.SYSTEM,
            enabled = dynamicSupported,
            onClick = {
                if (dynamicSupported) onThemeModeChange(ThemeMode.SYSTEM) else onDynamicUnavailableClick()
            },
            modifier = Modifier.weight(1f),
        )
        ThemeColorDot(
            title = "自定义",
            hex = Color(customThemeColor).toHex(),
            color = Color(customThemeColor),
            isSelected = themeMode == ThemeMode.CUSTOM,
            onClick = { onCustomClick() },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThemeColorDot(
    title: String,
    hex: String,
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = TingBiliShapes.xLarge
    val borderColor = if (isSelected) scheme.primary else scheme.outlineVariant
    Column(
        modifier = modifier
            .clip(shape)
            .border(TingBiliDimens.selectionBorderWidth, borderColor, shape)
            .background(
                if (isSelected) scheme.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent,
            )
            // 低版本仍可点出 Toast 提示（见 onClick），但不进入选中态；不用 disabled() 以免无障碍语义与可点行为矛盾
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 选中外环 2dp primary + 5dp 间隔（内圆 34dp 位置不随选中跳动）
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (isSelected) Modifier.border(2.dp, scheme.primary, TingBiliShapes.full)
                    else Modifier
                )
                .padding(5.dp)
                .clip(TingBiliShapes.full)
                .background(if (enabled) color else color.copy(alpha = 0.38f))
                .border(1.dp, scheme.outlineVariant, TingBiliShapes.full),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            hex,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.6f),
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
