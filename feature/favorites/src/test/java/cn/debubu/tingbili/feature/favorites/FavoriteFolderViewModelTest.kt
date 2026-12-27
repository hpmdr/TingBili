package cn.debubu.tingbili.feature.favorites

import androidx.lifecycle.SavedStateHandle
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FavoriteFolderViewModel 切夹竞态回归：
 * openFolder 取消旧夹取轨/起播任务并复位准备中状态，旧任务晚到不得起播旧夹、也不得清掉新夹状态。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class FavoriteFolderViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var env: FavoritesTestEnv

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        env = FavoritesTestEnv(dispatcher)
    }

    @After
    fun tearDown() {
        env.playerManager.release()
        Dispatchers.resetMain()
    }

    private fun track(folderId: Long, bvid: String, cid: Long) = FavoriteTrackEntity(
        folderId = folderId,
        bvid = bvid,
        cid = cid,
        title = "$bvid P1",
        durationMs = 60_000,
        videoTitle = "$bvid 视频",
        pageIndex = 1,
    )

    @Test
    fun `openFolder cancels old playAll and stale task cannot clobber new state`() = runTest(dispatcher) {
        try {
            runOldPlayAllCancellationScenario()
        } finally {
            env.playerManager.release()
        }
    }

    private suspend fun TestScope.runOldPlayAllCancellationScenario() {
        val repo = env.fakeFavorites
        repo.folders[1L] = FavoriteFolderEntity(id = 1L, name = "夹一")
        repo.folders[2L] = FavoriteFolderEntity(id = 2L, name = "夹二")
        repo.tracks[1L] = listOf(track(1L, "BV1", 1L))
        repo.tracks[2L] = listOf(track(2L, "BV2", 1L))

        val gate1 = CompletableDeferred<Unit>()
        val gate2 = CompletableDeferred<Unit>()
        repo.getTracksGate = { folderId ->
            // NonCancellable 模拟真实慢请求晚到：即使任务已被 cancel，gate 完成后仍会返回
            when (folderId) {
                1L -> withContext(NonCancellable) { gate1.await() }
                2L -> withContext(NonCancellable) { gate2.await() }
                else -> Unit
            }
        }

        val vm = FavoriteFolderViewModel(
            SavedStateHandle(),
            repo,
            env.fakeHistory,
            env.playerManager,
        )
        vm.openFolder(1L)
        vm.playAll(0)
        runCurrent()
        assertEquals(0, vm.pendingIndex.value)
        assertTrue(env.fakePlayer.mediaItems.isEmpty())

        // 旧夹还没返回就切到新夹：旧任务被取消，准备中状态立即复位，不被旧夹占住
        vm.openFolder(2L)
        runCurrent()
        assertNull(vm.pendingIndex.value)

        // 新夹起播开始（仍挂起在取轨）
        vm.playAll(0)
        runCurrent()
        assertEquals(0, vm.pendingIndex.value)

        // 旧夹请求此刻才返回：不得起播旧夹，也不得清掉新夹的 pendingIndex/startingPlay
        gate1.complete(Unit)
        runCurrent()
        assertTrue("旧夹晚到不得起播", env.fakePlayer.mediaItems.isEmpty())
        assertEquals("旧任务 finally 不得清掉新任务状态", 0, vm.pendingIndex.value)

        // 新夹取轨返回后正常起播
        gate2.complete(Unit)
        runCurrent()
        assertEquals(1, env.fakePlayer.mediaItems.size)
        assertEquals(2L, env.playerManager.state.value.sourceFolderId)
        assertNull(vm.pendingIndex.value)
    }

    @Test
    fun `same folder open is no-op and does not cancel pending play`() = runTest(dispatcher) {
        try {
            val repo = env.fakeFavorites
            repo.folders[1L] = FavoriteFolderEntity(id = 1L, name = "夹一")
            repo.tracks[1L] = listOf(track(1L, "BV1", 1L))
            val gate = CompletableDeferred<Unit>()
            repo.getTracksGate = { _ -> withContext(NonCancellable) { gate.await() } }

            val vm = FavoriteFolderViewModel(
                SavedStateHandle(),
                repo,
                env.fakeHistory,
                env.playerManager,
            )
            vm.openFolder(1L)
            vm.playAll(0)
            runCurrent()
            assertEquals(0, vm.pendingIndex.value)

            vm.openFolder(1L)
            runCurrent()
            assertEquals(0, vm.pendingIndex.value)

            gate.complete(Unit)
            runCurrent()
            assertEquals(1, env.fakePlayer.mediaItems.size)
            assertEquals(1L, env.playerManager.state.value.sourceFolderId)
        } finally {
            env.playerManager.release()
        }
    }
}
