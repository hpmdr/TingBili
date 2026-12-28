package cn.debubu.tingbili.navigation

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
        assertTrue(isSettingsRouteObject(QualityRoute))
        assertTrue(isSettingsRouteObject(BackupRoute))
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
        // 域外一律 Hidden
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(PlayerRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(LoginRoute, pagerIsMePage = true),
        )
        assertEquals(
            SettingsShellSelection.Hidden,
            resolveSettingsShellSelection(null, pagerIsMePage = true),
        )
    }
}
