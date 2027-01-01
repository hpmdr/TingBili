package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.test.core.app.ApplicationProvider
import androidx.lifecycle.ViewModelStore
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * L-04/L-26 账号头点按登录态校验三态：有效仅提示停留、明确失效提示并触发一次登录跳转、
 * 网络不确定仅提示不跳；校验在途单飞；未登录直达登录入口且不发校验请求。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MeViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var prefs: PreferencesRepository
    private lateinit var audioCache: SimpleCache

    private class FakeHistoryRepository : HistoryRepository {
        override fun observeAll(): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeByBvid(bvid: String): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeByBvids(bvids: List<String>): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeTotalListenMs(): Flow<Long> = flowOf(0L)
        override fun observeTodayCount(todayStart: Long): Flow<Int> = flowOf(0)
        override suspend fun clearAll() = Unit
        override suspend fun deleteSource(sourceType: Int, sourceId: String) = Unit
    }

    private class FakeAuthStore : AuthStore {
        override fun load(): BiliSession? = null
        override fun save(session: BiliSession?) = Unit
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_me_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file }
        )
        prefs = PreferencesRepository(dataStore)
        audioCache = SimpleCache(
            File(context.cacheDir, "me_cache_${System.nanoTime()}"),
            NoOpCacheEvictor(),
            StandaloneDatabaseProvider(context)
        )
    }

    @After
    fun tearDown() {
        audioCache.release()
        Dispatchers.resetMain()
    }

    private fun meViewModel(): MeViewModel = MeViewModel(
        historyRepository = FakeHistoryRepository(),
        prefs = prefs,
        audioCache = audioCache,
        auth = AuthRepository(Json { ignoreUnknownKeys = true }, FakeAuthStore())
    )

    @Test fun `logged in and valid only shows normal message without navigation`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; Result.success(true) }
        var openLoginCalls = 0

        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = { openLoginCalls++ })
        advanceUntilIdle()

        assertEquals(1, checkCalls)
        assertEquals("登录状态正常", vm.message.value)
        assertEquals(0, openLoginCalls)
        assertFalse(vm.checkingLoginValidity.value)
        vm.consumeMessage()
        assertNull(vm.message.value)
    }

    @Test fun `logged in and invalid sets message before opening login after short delay`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; Result.success(false) }
        val events = mutableListOf<String>()
        var openLoginCalls = 0

        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = { openLoginCalls++; events += "navigate" })
        // 只跑到当前虚拟时刻：失效分支应先置位提示、进入短延迟，在途标记仍为 true（单飞不变）、尚未跳转
        runCurrent()

        assertEquals(1, checkCalls)
        assertEquals("登录已失效，请重新登录", vm.message.value)
        assertEquals(0, openLoginCalls)
        assertTrue(vm.checkingLoginValidity.value)
        events += "message-set"

        // 推进 300ms 虚拟时间（延迟 150ms）后才跳转一次，且顺序为先提示后跳转
        advanceTimeBy(300)

        assertEquals(listOf("message-set", "navigate"), events)
        assertEquals(1, openLoginCalls)
        assertFalse(vm.checkingLoginValidity.value)
    }

    @Test fun `invalid navigation is not triggered when cleared during delay`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; Result.success(false) }
        var openLoginCalls = 0

        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = { openLoginCalls++ })
        // 只跑到当前虚拟时刻：已进入失效 delay、工作区校验中、尚未跳转
        runCurrent()

        assertEquals(1, checkCalls)
        assertEquals("登录已失效，请重新登录", vm.message.value)
        assertEquals(0, openLoginCalls)
        assertTrue(vm.checkingLoginValidity.value)

        // VM 清理：经 ViewModelStore.clear() 触发内部清理取消 viewModelScope（仅调 protected onCleared 不取消 scope）
        val store = ViewModelStore()
        store.put("me-view-model", vm)
        store.clear()
        advanceUntilIdle()

        // delay 被取消：不跳登录页，在途标记经 finally 复位
        assertEquals(0, openLoginCalls)
        assertFalse(vm.checkingLoginValidity.value)
    }

    @Test fun `logged in and uncertain only shows failure message without navigation`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; Result.failure(IllegalStateException("network")) }
        var openLoginCalls = 0

        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = { openLoginCalls++ })
        advanceUntilIdle()

        assertEquals(1, checkCalls)
        assertEquals("登录状态校验失败，请检查网络", vm.message.value)
        assertEquals(0, openLoginCalls)
        assertFalse(vm.checkingLoginValidity.value)
    }

    @Test fun `repeated clicks while checking send only one request`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; delay(1_000); Result.success(true) }
        var openLoginCalls = 0
        val onOpenLogin: () -> Unit = { openLoginCalls++ }

        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = onOpenLogin)
        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = onOpenLogin)
        vm.onAccountHeaderClick(isLoggedIn = true, onOpenLogin = onOpenLogin)
        advanceTimeBy(500)

        assertEquals(1, checkCalls)
        assertTrue(vm.checkingLoginValidity.value)
        assertEquals(0, openLoginCalls)

        advanceUntilIdle()

        assertEquals(1, checkCalls)
        assertEquals("登录状态正常", vm.message.value)
        assertEquals(0, openLoginCalls)
        assertFalse(vm.checkingLoginValidity.value)
    }

    @Test fun `logged out click opens login directly without validity check`() = runTest(dispatcher) {
        val vm = meViewModel()
        var checkCalls = 0
        vm.loginValidityChecker = { checkCalls++; Result.success(true) }
        var openLoginCalls = 0

        vm.onAccountHeaderClick(isLoggedIn = false, onOpenLogin = { openLoginCalls++ })
        advanceUntilIdle()

        assertEquals(1, openLoginCalls)
        assertEquals(0, checkCalls)
        assertNull(vm.message.value)
        assertFalse(vm.checkingLoginValidity.value)
    }
}
