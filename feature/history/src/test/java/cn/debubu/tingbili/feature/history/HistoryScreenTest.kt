package cn.debubu.tingbili.feature.history

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.core.ui.theme.TingBiliTheme
import cn.debubu.tingbili.data.bilibili.BiliMediaResolvers
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.dto.ViewDto
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 历史页单条删除二次确认（L-02，Robolectric + Compose）：
 * 点删除只置待删目标并弹统一确认框，不直接调 VM；取消不删；确认后调 VM 恰好一次；
 * 转屏/保存态恢复（rememberSaveable 待删键）后确认框仍在、不误删。
 */
@RunWith(RobolectricTestRunner::class)
class HistoryScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var fakeDao: HistoryViewModelTest.FakeHistoryDao
    private lateinit var playerManager: PlayerManager
    private lateinit var vm: HistoryViewModel
    private lateinit var prefsFile: File

    @Before
    fun setUp() {
        fakeDao = HistoryViewModelTest.FakeHistoryDao()
        val fakeApi = HistoryViewModelTest.FakeBiliApi().apply {
            // 不让 prefetch 拿到封面/标题：避免 AsyncImage 发起网络请求，标题回落 sourceTitle
            viewResult = ViewDto(code = -1, message = "skip", data = null)
        }
        val fakeFavorites = HistoryViewModelTest.FakeFavoritesRepository()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = BiliRepository(fakeApi)
        prefsFile = File(context.cacheDir, "test_history_screen_prefs_${System.nanoTime()}.preferences_pb")
        if (prefsFile.exists()) prefsFile.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
            produceFile = { prefsFile },
        )
        val prefs = PreferencesRepository(dataStore)
        val resolvers = BiliMediaResolvers(repo, prefs)
        playerManager = PlayerManager(
            HistoryViewModelTest.FakePlayerHandle(),
            fakeDao,
            prefs,
            resolvers,
            resolvers,
            resolvers,
            HistoryViewModelTest.FakePlayUrlCacheDao(),
            HistoryViewModelTest.FakeAudioQualityRecordDao(),
            HistoryViewModelTest.FakePlayQueueDao(),
            context,
        )
        vm = HistoryViewModel(fakeDao, playerManager, repo, fakeFavorites)
    }

    @After
    fun tearDown() {
        playerManager.release()
        prefsFile.delete()
    }

    private fun seedTwo() {
        runBlocking {
            fakeDao.save(
                HistoryEntity(
                    bvid = "BV1",
                    cid = 1L,
                    positionMs = 0L,
                    updatedAt = 2_000L,
                    sourceTitle = "视频A",
                )
            )
            fakeDao.save(
                HistoryEntity(
                    bvid = "BV2",
                    cid = 2L,
                    positionMs = 0L,
                    updatedAt = 1_000L,
                    sourceTitle = "视频B",
                )
            )
        }
    }

    private fun setHistoryContent() {
        composeTestRule.setContent {
            TingBiliTheme {
                HistoryScreen(vm = vm)
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun clickFirstDelete() {
        // 列表按 updatedAt 倒序：第一张卡是 BV1（视频A）
        composeTestRule.onAllNodesWithContentDescription("删除记录").onFirst().performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `requesting delete only opens confirm and cancel does not delete`() {
        seedTwo()
        setHistoryContent()

        clickFirstDelete()
        composeTestRule.onNodeWithText("删除这条记录？").assertIsDisplayed()
        composeTestRule.onNodeWithText("将删除这条本地播放记录，收藏夹内容不受影响。").assertIsDisplayed()
        // 只置待删目标：还没调用 VM / 仓库删除
        assertEquals(0, fakeDao.deleteCalls)
        assertEquals(2, runBlocking { fakeDao.getAll() }.size)

        composeTestRule.onNodeWithText("取消").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("删除这条记录？").assertDoesNotExist()
        assertEquals(0, fakeDao.deleteCalls)
        assertEquals(2, runBlocking { fakeDao.getAll() }.size)
    }

    @Test
    fun `confirming delete calls vm once and only removes the requested record`() {
        seedTwo()
        setHistoryContent()

        clickFirstDelete()
        composeTestRule.onNodeWithText("删除").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, fakeDao.deleteCalls)
        assertEquals(listOf("0:BV1"), fakeDao.deletedKeys)
        assertEquals(listOf("BV2"), runBlocking { fakeDao.getAll() }.map { it.bvid })
        composeTestRule.onNodeWithText("删除这条记录？").assertDoesNotExist()
    }

    @Test
    fun `pending delete survives saved state restore`() {
        seedTwo()
        val restorationTester = StateRestorationTester(composeTestRule)
        restorationTester.setContent {
            TingBiliTheme {
                HistoryScreen(vm = vm)
            }
        }
        composeTestRule.waitForIdle()

        clickFirstDelete()
        composeTestRule.onNodeWithText("删除这条记录？").assertIsDisplayed()
        assertEquals(0, fakeDao.deleteCalls)

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()

        // 恢复后仍停在确认框，未误删，确认后照常删除一次
        composeTestRule.onNodeWithText("删除这条记录？").assertIsDisplayed()
        assertEquals(0, fakeDao.deleteCalls)
        composeTestRule.onNodeWithText("删除").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, fakeDao.deleteCalls)
    }
}
