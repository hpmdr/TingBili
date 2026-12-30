package cn.debubu.tingbili.navigation

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import cn.debubu.tingbili.feature.mine.MineLeftSelection
import cn.debubu.tingbili.feature.mine.MineQuickGridItem
import cn.debubu.tingbili.feature.mine.SettingsSection

/**
 * 宽屏「我的」三区壳判定纯函数单点：路由对象 → 壳域成员与左面板选中项。
 *
 * - 壳只服务我的域子路由 = 13 条设置 sibling 路由 + [LoginRoute] + B站收藏/历史/稍后再看/收藏夹详情；
 * - 二级/三级设置页归父分类高亮；Login 归账号头；B站三列表归对应四宫格，收藏夹详情归收藏格；
 * - [MainTabsRoute] 恒为 Hidden（2026-12-30 结构修复裁决，见 `MINE_LANDSCAPE_SWITCH_REDESIGN.md` §14）：
 *   四 Tab pager 全程全幅等宽，Expanded 下「我的」三区由 pager 第 3 页自身渲染（`MeScreen`），
 *   不得由 `pager.currentPage` 拖动中间值触发壳切换/换父；
 * - 其余（含域外页）为 Hidden（NavHost 全幅，无壳）。
 * 全部纯函数（只吃路由对象），单测直接喂路由对象断言，不依赖组合期状态。
 */
internal sealed interface SettingsShellSelection {
    /** 右面板为某一级分类页（二级/三级页归父分类高亮）。 */
    data class Section(val section: SettingsSection) : SettingsShellSelection

    /** 右面板为登录页（D1），左面板账号头块高亮。 */
    data object Login : SettingsShellSelection

    /** 右面板为 B站收藏列表（D1），左面板 B站收藏格高亮。 */
    data object BiliFavorites : SettingsShellSelection

    /** 右面板为 B站历史列表（D1），左面板 B站历史格高亮。 */
    data object BiliHistory : SettingsShellSelection

    /** 右面板为稍后再看列表（D1），左面板稍后再看格高亮。 */
    data object BiliToview : SettingsShellSelection

    /** 右面板为收藏夹详情（D2），左面板 B站收藏格保持高亮。 */
    data object BiliFavDetail : SettingsShellSelection

    /** 非我的域：NavHost 全幅渲染，无壳。 */
    data object Hidden : SettingsShellSelection
}

/**
 * 收藏夹详情路由在 [settingsRouteObjectOf] 中的标记（带参路由无单例对象，用标记区分「域内」与具体参数；
 * 路由对象直喂本文件纯函数时也可直接传 [BiliFavDetailRoute] 实例，两者等价）。
 */
internal object BiliFavDetailRouteMarker

/** 13 条设置路由 → 父一级分类；非设置路由返回 null。MainTabsRoute 不归类（不进壳）。 */
internal fun settingsSectionForRoute(route: Any?): SettingsSection? = when (route) {
    AppearanceRoute -> SettingsSection.APPEARANCE
    SettingsRoute, QualityRoute, CoverSettingsRoute, SubtitleSettingsRoute,
    ShuffleRepeatSettingsRoute, AudioDecodersRoute -> SettingsSection.SETTINGS
    StorageRoute -> SettingsSection.STORAGE
    GeneralRoute, ImageFormatRoute, HomeKeywordsRoute, BackupRoute -> SettingsSection.GENERAL
    AboutRoute -> SettingsSection.ABOUT
    else -> null
}

/** 是否为 13 条设置 sibling 路由之一（不含 MainTabsRoute/Login/B站路由）。 */
internal fun isSettingsRouteObject(route: Any?): Boolean = settingsSectionForRoute(route) != null

/**
 * 是否属宽屏「我的」域子路由集（设置 13 路由 + Login + B站三列表 + 收藏夹详情）。
 * [MainTabsRoute] 恒 false：页 3 三区由 `MeScreen` 自渲染、不进壳（与 [resolveSettingsShellSelection] 同口径）。
 */
internal fun isMineDomainRouteObject(route: Any?): Boolean = when (route) {
    LoginRoute, BiliFavoritesRoute, BiliHistoryRoute, BiliToviewRoute,
    BiliFavDetailRouteMarker -> true
    is BiliFavDetailRoute -> true
    else -> isSettingsRouteObject(route)
}

/**
 * 路由对象 → 左面板选中项（纯函数唯一映射点）：
 * 设置路由归父分类、Login→账号、B站三列表/详情→对应四宫格、MainTabs→无（页 3 自身三区无高亮）。
 * 非我的域路由返回 null（调用方应先以 [resolveSettingsShellSelection] 判 Hidden）。
 */
internal fun mineLeftSelectionForRoute(route: Any?): MineLeftSelection? = when (route) {
    LoginRoute -> MineLeftSelection.Account
    BiliFavoritesRoute, BiliFavDetailRouteMarker -> MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_FAVORITES)
    is BiliFavDetailRoute -> MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_FAVORITES)
    BiliHistoryRoute -> MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_HISTORY)
    BiliToviewRoute -> MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_TOVIEW)
    MainTabsRoute -> MineLeftSelection.None
    else -> settingsSectionForRoute(route)?.let { MineLeftSelection.Section(it) }
}

/**
 * 路由对象 → 壳选中态（纯函数）：
 * 设置路由→Section、Login→Login、B站列表/详情→对应变体；
 * [MainTabsRoute] 恒 Hidden（页 3 三区由 MeScreen 自渲染，壳不随 pager 页号切换）；其余→Hidden。
 */
internal fun resolveSettingsShellSelection(route: Any?): SettingsShellSelection {
    settingsSectionForRoute(route)?.let { return SettingsShellSelection.Section(it) }
    return when (route) {
        LoginRoute -> SettingsShellSelection.Login
        BiliFavoritesRoute -> SettingsShellSelection.BiliFavorites
        BiliHistoryRoute -> SettingsShellSelection.BiliHistory
        BiliToviewRoute -> SettingsShellSelection.BiliToview
        BiliFavDetailRouteMarker -> SettingsShellSelection.BiliFavDetail
        is BiliFavDetailRoute -> SettingsShellSelection.BiliFavDetail
        MainTabsRoute -> SettingsShellSelection.Hidden
        else -> SettingsShellSelection.Hidden
    }
}

/** 当前目的地 → 其路由对象（我的域成员 + MainTabsRoute）；壳外目的地返回 null。 */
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
    destination.hasRoute<LoginRoute>() -> LoginRoute
    destination.hasRoute<BiliFavoritesRoute>() -> BiliFavoritesRoute
    destination.hasRoute<BiliFavDetailRoute>() -> BiliFavDetailRouteMarker
    destination.hasRoute<BiliHistoryRoute>() -> BiliHistoryRoute
    destination.hasRoute<BiliToviewRoute>() -> BiliToviewRoute
    else -> null
}
