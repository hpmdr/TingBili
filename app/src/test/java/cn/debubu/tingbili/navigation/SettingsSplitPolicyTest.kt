package cn.debubu.tingbili.navigation

import cn.debubu.tingbili.feature.mine.MineLeftSelection
import cn.debubu.tingbili.feature.mine.MineQuickGridItem
import cn.debubu.tingbili.feature.mine.SettingsSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设置域常驻分栏壳判定纯函数回归（路由对象 → 选中态）：
 * 13 条设置路由归父分类、概览仅 MainTabs+Me 页、域外 Hidden。
 */
class SettingsSplitPolicyTest {

    @Test
    fun `settings routes map to parent sections`() {
        assertEquals(SettingsSection.APPEARANCE, settingsSectionForRoute(AppearanceRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(SettingsRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(QualityRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(CoverSettingsRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(SubtitleSettingsRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(ShuffleRepeatSettingsRoute))
        assertEquals(SettingsSection.SETTINGS, settingsSectionForRoute(AudioDecodersRoute))
        assertEquals(SettingsSection.STORAGE, settingsSectionForRoute(StorageRoute))
        assertEquals(SettingsSection.GENERAL, settingsSectionForRoute(GeneralRoute))
        assertEquals(SettingsSection.GENERAL, settingsSectionForRoute(ImageFormatRoute))
        assertEquals(SettingsSection.GENERAL, settingsSectionForRoute(HomeKeywordsRoute))
        assertEquals(SettingsSection.GENERAL, settingsSectionForRoute(BackupRoute))
        assertEquals(SettingsSection.ABOUT, settingsSectionForRoute(AboutRoute))
    }

    @Test
    fun `non settings routes have no section`() {
        assertNull(settingsSectionForRoute(MainTabsRoute))
        assertNull(settingsSectionForRoute(PlayerRoute))
        assertNull(settingsSectionForRoute(LoginRoute))
        assertNull(settingsSectionForRoute(VideoDetailRoute("BV1")))
        assertNull(settingsSectionForRoute(null))
        assertFalse(isSettingsRouteObject(MainTabsRoute))
        assertFalse(isSettingsRouteObject(PlayerRoute))
        assertFalse(isSettingsRouteObject(LoginRoute))
        assertTrue(isSettingsRouteObject(QualityRoute))
        assertTrue(isSettingsRouteObject(BackupRoute))
    }

    @Test
    fun `mine domain includes settings login and bili routes`() {
        // T4 壳域扩张：Login/B站三列表/收藏夹详情同属宽屏「我的」域（单栏仍全幅压栈，判定只看路由成员）。
        assertTrue(isMineDomainRouteObject(MainTabsRoute))
        assertTrue(isMineDomainRouteObject(LoginRoute))
        assertTrue(isMineDomainRouteObject(BiliFavoritesRoute))
        assertTrue(isMineDomainRouteObject(BiliHistoryRoute))
        assertTrue(isMineDomainRouteObject(BiliToviewRoute))
        assertTrue(isMineDomainRouteObject(BiliFavDetailRoute(123L, "t")))
        assertTrue(isMineDomainRouteObject(BiliFavDetailRouteMarker))
        assertTrue(isMineDomainRouteObject(QualityRoute))
        assertFalse(isMineDomainRouteObject(PlayerRoute))
        assertFalse(isMineDomainRouteObject(VideoDetailRoute("BV1")))
        assertFalse(isMineDomainRouteObject(null))
    }

    @Test
    fun `left selection derives from route exactly once`() {
        // 设置路由归父分类
        assertEquals(
            MineLeftSelection.Section(SettingsSection.APPEARANCE),
            mineLeftSelectionForRoute(AppearanceRoute),
        )
        assertEquals(
            MineLeftSelection.Section(SettingsSection.SETTINGS),
            mineLeftSelectionForRoute(SubtitleSettingsRoute),
        )
        assertEquals(
            MineLeftSelection.Section(SettingsSection.GENERAL),
            mineLeftSelectionForRoute(HomeKeywordsRoute),
        )
        // Login→账号头；B站三列表→对应四宫格；收藏夹详情（D2）归收藏格
        assertEquals(MineLeftSelection.Account, mineLeftSelectionForRoute(LoginRoute))
        assertEquals(
            MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_FAVORITES),
            mineLeftSelectionForRoute(BiliFavoritesRoute),
        )
        assertEquals(
            MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_FAVORITES),
            mineLeftSelectionForRoute(BiliFavDetailRoute(9L, "t")),
        )
        assertEquals(
            MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_HISTORY),
            mineLeftSelectionForRoute(BiliHistoryRoute),
        )
        assertEquals(
            MineLeftSelection.QuickGrid(MineQuickGridItem.BILI_TOVIEW),
            mineLeftSelectionForRoute(BiliToviewRoute),
        )
        // D0 无选中；域外无派生
        assertEquals(MineLeftSelection.None, mineLeftSelectionForRoute(MainTabsRoute))
        assertNull(mineLeftSelectionForRoute(PlayerRoute))
        assertNull(mineLeftSelectionForRoute(null))
    }

    @Test
    fun `shell selection derives section overview and hidden`() {
        // 一级分类页本身
        assertEquals(
            SettingsShellSelection.Section(SettingsSection.APPEARANCE),
            resolveSettingsShellSelection(AppearanceRoute, pagerIsMePage = false),
        )
        // 二级/三级页归父分类高亮（pagerIsMePage 不影响设置路由判定）
        assertEquals(
            SettingsShellSelection.Section(SettingsSection.SETTINGS),
            resolveSettingsShellSelection(SubtitleSettingsRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Section(SettingsSection.GENERAL),
            resolveSettingsShellSelection(HomeKeywordsRoute, pagerIsMePage = false),
        )
        // 概览：仅 MainTabsRoute 且 pager 在 Me 页
        assertEquals(
            SettingsShellSelection.Overview,
            resolveSettingsShellSelection(MainTabsRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(MainTabsRoute, pagerIsMePage = false),
        )
        // 域扩张成员（T4）：Login/B站列表/收藏夹详情入壳（D1/D2），不再 Hidden
        assertEquals(
            SettingsShellSelection.Login,
            resolveSettingsShellSelection(LoginRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.BiliFavorites,
            resolveSettingsShellSelection(BiliFavoritesRoute, pagerIsMePage = false),
        )
        assertEquals(
            SettingsShellSelection.BiliHistory,
            resolveSettingsShellSelection(BiliHistoryRoute, pagerIsMePage = false),
        )
        assertEquals(
            SettingsShellSelection.BiliToview,
            resolveSettingsShellSelection(BiliToviewRoute, pagerIsMePage = false),
        )
        assertEquals(
            SettingsShellSelection.BiliFavDetail,
            resolveSettingsShellSelection(BiliFavDetailRoute(1L, "t"), pagerIsMePage = false),
        )
        assertEquals(
            SettingsShellSelection.BiliFavDetail,
            resolveSettingsShellSelection(BiliFavDetailRouteMarker, pagerIsMePage = false),
        )
        // 域外一律 Hidden
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(PlayerRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(VideoDetailRoute("BV1"), pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(null, pagerIsMePage = true),
        )
    }
}
