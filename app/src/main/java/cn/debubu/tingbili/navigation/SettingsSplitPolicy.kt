package cn.debubu.tingbili.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import cn.debubu.tingbili.feature.mine.SettingsSection

/**
 * 设置域常驻分栏壳（A 档）的纯判定单点：路由对象 → 壳选中态。
 *
 * - 设置域 = 13 条设置 sibling 路由 + [MainTabsRoute] 且 pager 在「我的」页（概览占位）；
 * - 二级/三级页选中归其父分类（Quality 等归 SETTINGS，ImageFormat/HomeKeywords/Backup 归 GENERAL）；
 * - 概览（MainTabs + Me 页）选中态为 [SettingsShellSelection.Overview]，其余为 Hidden（NavHost 全幅）。
 * 全部纯函数（只吃路由对象），单测直接喂路由对象断言，不依赖组合期状态。
 */
internal sealed interface SettingsShellSelection {
    /** 右 pane 为「我的」概览占位详情（MainTabsRoute 且 pager 在 Me 页）。 */
    data object Overview : SettingsShellSelection

    /** 右 pane 为某一级分类页（二级/三级页归父分类高亮）。 */
    data class Section(val section: SettingsSection) : SettingsShellSelection

    /** 非设置域：NavHost 全幅渲染，无壳。 */
    data object Hidden : SettingsShellSelection
}

/** 13 条设置路由 → 父一级分类；非设置路由返回 null。MainTabsRoute 不归类（概览单独判定）。 */
internal fun settingsSectionForRoute(route: Any?): SettingsSection? = when (route) {
    AppearanceRoute -> SettingsSection.APPEARANCE
    SettingsRoute, QualityRoute, CoverSettingsRoute, SubtitleSettingsRoute,
    ShuffleRepeatSettingsRoute, AudioDecodersRoute -> SettingsSection.SETTINGS
    StorageRoute -> SettingsSection.STORAGE
    GeneralRoute, ImageFormatRoute, HomeKeywordsRoute, BackupRoute -> SettingsSection.GENERAL
    AboutRoute -> SettingsSection.ABOUT
    else -> null
}

/** 是否为 13 条设置 sibling 路由之一（不含 MainTabsRoute）。 */
internal fun isSettingsRouteObject(route: Any?): Boolean = settingsSectionForRoute(route) != null

/**
 * 路由对象 + pager 是否在 Me 页 → 壳选中态（纯函数）：
 * 设置路由 → Section（归父分类）；MainTabsRoute 且 Me 页 → Overview；其余（含 MainTabs 非 Me 页）→ Hidden。
 */
internal fun resolveSettingsShellSelection(
    route: Any?,
    pagerIsMePage: Boolean,
): SettingsShellSelection {
    settingsSectionForRoute(route)?.let { return SettingsShellSelection.Section(it) }
    return if (route == MainTabsRoute && pagerIsMePage) {
        SettingsShellSelection.Overview
    } else {
        SettingsShellSelection.Hidden
    }
}

/** 当前目的地 → 其路由对象（设置域成员 + MainTabsRoute）；壳外目的地返回 null。 */
internal fun settingsRouteObjectOf(destination: NavDestination): Any? = when {
    destination.hasRoute<MainTabsRoute>() -> MainTabsRoute
    destination.hasRoute<AppearanceRoute>() -> AppearanceRoute
    destination.hasRoute<SettingsRoute>() -> SettingsRoute
    destination.hasRoute<QualityRoute>() -> QualityRoute
    destination.hasRoute<CoverSettingsRoute>() -> CoverSettingsRoute
    destination.hasRoute<SubtitleSettingsRoute>() -> SubtitleSettingsRoute
    destination.hasRoute<ShuffleRepeatSettingsRoute>() -> ShuffleRepeatSettingsRoute
    destination.hasRoute<StorageRoute>() -> StorageRoute
    destination.hasRoute<GeneralRoute>() -> GeneralRoute
    destination.hasRoute<ImageFormatRoute>() -> ImageFormatRoute
    destination.hasRoute<HomeKeywordsRoute>() -> HomeKeywordsRoute
    destination.hasRoute<AboutRoute>() -> AboutRoute
    destination.hasRoute<BackupRoute>() -> BackupRoute
    destination.hasRoute<AudioDecodersRoute>() -> AudioDecodersRoute
    else -> null
}
