package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.cache.CacheManager
import cn.debubu.tingbili.core.data.cache.CacheStats
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import cn.debubu.tingbili.data.bilibili.BiliMediaResolvers
import cn.debubu.tingbili.data.bilibili.BiliRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 存储与缓存页单项清理二次确认（L-03，Robolectric + Compose）：
 * 点单项「清理」只弹统一确认框、不直接调 VM；取消无副作用；确认后只调对应类型一次；
 * 音频/图片/字幕三种类型均覆盖；宽/窄两分支同一逻辑；保存态恢复后确认框仍在。
 */
@RunWith(RobolectricTestRunner::class)
class StorageSettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private class RecordingCacheManager : CacheManager {
        var stats = CacheStats(
            audioBytes = 5L * 1024L * 1024L,
            imageBytes = 2L * 1024L * 1024L,
            subtitleBytes = 512L * 1024L,
            subtitleCount = 4,
        )
        var audioCalls = 0
        var imageCalls = 0
        var subtitleCalls = 0
        var allCalls = 0

        override suspend fun stats(): CacheStats = stats
        override suspend fun clearAudio(excludeKey: String?): Long {
            audioCalls++
            return 11L
        }
        override suspend fun clearImages(): Long {
            imageCalls++
            return 22L
        }
        override suspend fun clearSubtitles(): Int {
            subtitleCalls++
            return 3
        }
        override suspend fun clearAll(excludeAudioKey: String?): CacheStats {
            allCalls++
            return CacheStats()
        }
    }

    private lateinit var cache: RecordingCacheManager
    private lateinit var player: PlayerManager
    private lateinit var vm: StorageSettingsViewModel
    private lateinit var prefsFile: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefsFile = context.preferencesDataStoreFile("test_storage_screen_${System.nanoTime()}")
        if (prefsFile.exists()) prefsFile.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { prefsFile },
        )
        val prefs = PreferencesRepository(dataStore)
        val repo = BiliRepository(StorageSettingsViewModelTest.FakeBiliApi())
        val resolvers = BiliMediaResolvers(repo, prefs)
        player = PlayerManager(
            StorageSettingsViewModelTest.FakePlayerHandle(),
            StorageSettingsViewModelTest.FakeHistoryDao(),
            prefs,
            resolvers,
            resolvers,
            resolvers,
            StorageSettingsViewModelTest.FakePlayUrlCacheDao(),
            StorageSettingsViewModelTest.FakeAudioQualityRecordDao(),
            StorageSettingsViewModelTest.FakePlayQueueDao(),
            context,
        )
        cache = RecordingCacheManager()
        vm = StorageSettingsViewModel(prefs, cache, player)
    }

    @After
    fun tearDown() {
        player.release()
        prefsFile.delete()
    }

    private fun setScreen() {
        composeTestRule.setContent {
            TingBiliTheme {
                StorageSettingsScreen(onBack = {}, vm = vm)
            }
        }
        composeTestRule.waitForIdle()
    }

    /** 行内「清理」按钮按区块顺序：0=音频，1=图片，2=字幕（与弹层确认钮「确认清理」文案区分）。 */
    private fun clickRowClear(index: Int) {
        composeTestRule.onAllNodesWithText("清理")[index].performScrollTo().performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `requesting audio clear only opens confirm and cancel has no side effect`() {
        setScreen()
        // 默认窄分支存在「用量」分组标题
        composeTestRule.onNodeWithText("用量").assertIsDisplayed()
        assertEquals(0, cache.audioCalls + cache.imageCalls + cache.subtitleCalls)

        clickRowClear(0)
        composeTestRule.onNodeWithText("清理音频缓存？").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "将删除约 5.0MB 本地音频缓存，不影响账号与收藏；下次播放会重新缓存。"
        ).assertIsDisplayed()
        assertEquals(0, cache.audioCalls + cache.imageCalls + cache.subtitleCalls)

        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("清理音频缓存？").assertDoesNotExist()
        assertEquals(0, cache.audioCalls + cache.imageCalls + cache.subtitleCalls)
    }

    @Test
    fun `confirming audio clear calls only audio clear once`() {
        setScreen()
        clickRowClear(0)
        composeTestRule.onNodeWithText("确认清理").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, cache.audioCalls)
        assertEquals(0, cache.imageCalls)
        assertEquals(0, cache.subtitleCalls)
        assertEquals(0, cache.allCalls)
        composeTestRule.onNodeWithText("清理音频缓存？").assertDoesNotExist()
    }

    @Test
    fun `image and subtitle clears each confirm then call only their own cache`() {
        setScreen()

        clickRowClear(1)
        composeTestRule.onNodeWithText("清理图片缓存？").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "将删除约 2.0MB 本地图片缓存，不影响账号与收藏；下次查看会重新缓存。"
        ).assertIsDisplayed()
        assertEquals(0, cache.imageCalls)
        composeTestRule.onNodeWithText("确认清理").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, cache.imageCalls)
        assertEquals(0, cache.audioCalls)
        assertEquals(0, cache.subtitleCalls)

        clickRowClear(2)
        composeTestRule.onNodeWithText("清理字幕缓存？").assertIsDisplayed()
        composeTestRule.onNodeWithText(
            "将删除约 512KB 本地字幕缓存（约 4 集），不影响账号与收藏；下次查看会重新缓存。"
        ).assertIsDisplayed()
        assertEquals(0, cache.subtitleCalls)
        composeTestRule.onNodeWithText("确认清理").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, cache.subtitleCalls)
        assertEquals(1, cache.imageCalls)
        assertEquals(0, cache.audioCalls)
    }

    @Test
    fun `pending clear survives saved state restore and confirms once`() {
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            TingBiliTheme {
                StorageSettingsScreen(onBack = {}, vm = vm)
            }
        }
        composeTestRule.waitForIdle()

        clickRowClear(1)
        composeTestRule.onNodeWithText("清理图片缓存？").assertIsDisplayed()
        assertEquals(0, cache.imageCalls)

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("清理图片缓存？").assertIsDisplayed()
        assertEquals(0, cache.imageCalls)
        composeTestRule.onNodeWithText("确认清理").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, cache.imageCalls)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h800dp")
    fun `wide layout uses same single clear confirmation flow`() {
        setScreen()
        // 宽分支（容器 ≥720dp）无窄分支的「用量」分组标题，确认进入宽版布局
        composeTestRule.onAllNodesWithText("用量").assertCountEquals(0)
        composeTestRule.onNodeWithText("分别清理").assertIsDisplayed()

        clickRowClear(0)
        composeTestRule.onNodeWithText("清理音频缓存？").assertIsDisplayed()
        assertEquals(0, cache.audioCalls)
        composeTestRule.onNodeWithText("确认清理").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, cache.audioCalls)
        assertEquals(0, cache.imageCalls + cache.subtitleCalls)
    }
}
