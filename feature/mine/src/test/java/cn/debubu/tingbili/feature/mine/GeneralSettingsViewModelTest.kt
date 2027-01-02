package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.ImageFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GeneralSettingsViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var prefs: PreferencesRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_general_settings_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file }
        )
        prefs = PreferencesRepository(dataStore)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test fun `image format persists`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.setImageFormat(ImageFormat.JPEG)
        advanceUntilIdle()
        assertEquals(ImageFormat.JPEG, prefs.imageFormat.first())
    }

    @Test fun `add and remove keyword`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.addHomeKeyword("白夜行")
        advanceUntilIdle()
        assertTrue(prefs.homeKeywords.first().contains("白夜行"))
        vm.removeHomeKeyword("白夜行")
        advanceUntilIdle()
        assertTrue(!prefs.homeKeywords.first().contains("白夜行"))
    }

    @Test fun `remove keeps at least one`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        advanceUntilIdle()
        val cur = prefs.homeKeywords.first()
        assertTrue(cur.isNotEmpty())
        cur.forEach { vm.removeHomeKeyword(it) }
        advanceUntilIdle()
        assertTrue(prefs.homeKeywords.first().isNotEmpty())
    }

    @Test fun `bulk keywords are trimmed and deduplicated`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.setHomeKeywords(listOf("  悬疑  ", "", "悬疑", "有声书"))
        advanceUntilIdle()
        assertEquals(listOf("悬疑", "有声书"), prefs.homeKeywords.first())
    }

    @Test fun `bulk keywords keep one when all blank`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.setHomeKeywords(listOf(" ", ""))
        advanceUntilIdle()
        assertEquals(1, prefs.homeKeywords.first().size)
    }

    @Test fun `keyword draft stays in memory until commit`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书", "悬疑"))
        vm.removeKeywordFromDraft("悬疑")
        vm.updateKeywordInput("  新词  ")
        vm.addKeywordToDraft()
        assertEquals(listOf("有声书", "新词"), vm.keywordDraft)
        assertEquals("", vm.keywordInput)
        // 未点保存前不落盘
        assertEquals(PreferencesRepository.DEFAULT_HOME_KEYWORDS, prefs.homeKeywords.first())

        vm.commitHomeKeywordDraft()
        advanceUntilIdle()
        assertEquals(listOf("有声书", "新词"), prefs.homeKeywords.first())
        assertEquals(null, vm.keywordDraft)
        assertEquals("", vm.keywordInput)
    }

    @Test fun `keyword draft ignores duplicate and keeps at least one`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("悬疑"))
        vm.updateKeywordInput("悬疑")
        vm.addKeywordToDraft()
        assertEquals(listOf("悬疑"), vm.keywordDraft)
        vm.removeKeywordFromDraft("悬疑")
        assertEquals(listOf("悬疑"), vm.keywordDraft)
    }

    @Test fun `discard confirm cancel keeps draft and input untouched`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书", "悬疑"))
        vm.removeKeywordFromDraft("悬疑")
        vm.updateKeywordInput("未添加")
        assertTrue(!vm.showDiscardKeywordsConfirm)

        val generalTarget = HomeKeywordsDiscardTarget.LeftDestination(
            MineLeftDestination.Section(SettingsSection.GENERAL),
        )
        vm.requestDiscardKeywordsConfirm(generalTarget)
        assertTrue(vm.showDiscardKeywordsConfirm)
        assertEquals(generalTarget, vm.pendingDiscardTarget)

        // 确认框打开期间再次请求（如系统返回连按/左栏连点）不覆盖首次待执行目标
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
        )
        assertEquals(generalTarget, vm.pendingDiscardTarget)

        // 取消：仅关弹层并清目标，草稿与输入不变
        vm.clearDiscardKeywordsConfirm()
        assertTrue(!vm.showDiscardKeywordsConfirm)
        assertEquals(null, vm.pendingDiscardTarget)
        assertEquals(listOf("有声书"), vm.keywordDraft)
        assertEquals("未添加", vm.keywordInput)
    }

    @Test fun `discard confirm plain back requests Back target`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书"))
        vm.updateKeywordInput("未添加")
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Back)
        assertTrue(vm.showDiscardKeywordsConfirm)
        assertEquals(HomeKeywordsDiscardTarget.Back, vm.pendingDiscardTarget)
    }

    @Test fun `discard confirm rail tab requests Tab target and discard resets`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书", "悬疑"))
        vm.removeKeywordFromDraft("悬疑")
        vm.updateKeywordInput("未添加")

        // 轨签守卫置 Tab(page) 待确认目标：与 Back/LeftDestination 同一确认框、同序执行
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Tab(1))
        assertTrue(vm.showDiscardKeywordsConfirm)
        assertEquals(HomeKeywordsDiscardTarget.Tab(1), vm.pendingDiscardTarget)

        // 确认框打开期间左栏/返回连按不覆盖首次 Tab 目标
        vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Back)
        assertEquals(HomeKeywordsDiscardTarget.Tab(1), vm.pendingDiscardTarget)

        // 确认丢弃（页内顺序：先 discard 再分发 Tab 执行体）：草稿显式重置、确认态清空
        vm.discardHomeKeywordDraft()
        assertEquals(null, vm.pendingDiscardTarget)
        assertTrue(!vm.showDiscardKeywordsConfirm)
        assertEquals(null, vm.keywordDraft)
        assertEquals("", vm.keywordInput)
        assertTrue(!vm.hasUnsavedHomeKeywordChanges())
    }

    @Test fun `discard resets draft and input and clears confirm without persisting`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书", "悬疑"))
        vm.removeKeywordFromDraft("悬疑")
        vm.updateKeywordInput("未添加")
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Login),
        )
        assertTrue(vm.hasUnsavedHomeKeywordChanges())

        // 确认丢弃：显式重置草稿/输入并清确认态，后续拦截读数即 clean，不依赖 VM 被销毁
        vm.discardHomeKeywordDraft()
        advanceUntilIdle()
        assertEquals(null, vm.keywordDraft)
        assertEquals("", vm.keywordInput)
        assertTrue(!vm.showDiscardKeywordsConfirm)
        assertEquals(null, vm.pendingDiscardTarget)
        assertTrue(!vm.hasUnsavedHomeKeywordChanges())
        // 未落盘：偏好仍为默认词
        assertEquals(PreferencesRepository.DEFAULT_HOME_KEYWORDS, prefs.homeKeywords.first())
    }

    @Test fun `unsaved changes follow draft and input against saved flow`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        // 草稿同步为当前保存值且输入空白：clean
        vm.syncHomeKeywordDraft(PreferencesRepository.DEFAULT_HOME_KEYWORDS)
        assertTrue(!vm.hasUnsavedHomeKeywordChanges())
        // 仅输入框未添加词：dirty
        vm.updateKeywordInput("未添加")
        assertTrue(vm.hasUnsavedHomeKeywordChanges())
        vm.updateKeywordInput("")
        assertTrue(!vm.hasUnsavedHomeKeywordChanges())
        // 草稿变更：dirty；提交后草稿清空、随保存值回退即 clean
        vm.removeKeywordFromDraft(PreferencesRepository.DEFAULT_HOME_KEYWORDS.last())
        assertTrue(vm.hasUnsavedHomeKeywordChanges())
        vm.commitHomeKeywordDraft()
        advanceUntilIdle()
        assertTrue(!vm.hasUnsavedHomeKeywordChanges())
    }

    @Test fun `commit clears discard confirm state`() = runTest(dispatcher) {
        val vm = GeneralSettingsViewModel(prefs)
        vm.syncHomeKeywordDraft(listOf("有声书", "悬疑"))
        vm.removeKeywordFromDraft("悬疑")
        vm.requestDiscardKeywordsConfirm(
            HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Section(SettingsSection.GENERAL)),
        )
        assertTrue(vm.showDiscardKeywordsConfirm)

        vm.commitHomeKeywordDraft()
        advanceUntilIdle()
        assertTrue(!vm.showDiscardKeywordsConfirm)
        assertEquals(null, vm.pendingDiscardTarget)
        assertEquals(listOf("有声书"), prefs.homeKeywords.first())
    }
}
