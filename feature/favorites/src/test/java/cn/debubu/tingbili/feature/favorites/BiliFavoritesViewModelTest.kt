package cn.debubu.tingbili.feature.favorites

import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.FavFolderData
import cn.debubu.tingbili.data.bilibili.dto.FavFolderDto
import cn.debubu.tingbili.data.bilibili.dto.FavFolderItem
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BiliFavoritesViewModel 目录加载生命周期回归：
 * - ensureLoaded 首次加载（不被初始 loading=true 跳过）、重建再次调用不重复请求/不重置 loading；
 * - 失败也标记已加载避免自动死循环，手动 load() 强制重试；
 * - 在途去重；重建后 retained loaded/folders/选中仍能解析折叠自动进详情目标。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BiliFavoritesViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var env: FavoritesTestEnv

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        env = FavoritesTestEnv(dispatcher)
        env.auth.save(BiliSession(sessdata = "s", biliJct = "j", uid = 42L))
    }

    @After
    fun tearDown() {
        env.playerManager.release()
        Dispatchers.resetMain()
    }

    private fun foldersDto(vararg ids: Long) = FavFolderDto(
        code = 0,
        data = FavFolderData(
            count = ids.size,
            list = ids.mapIndexed { index, id ->
                FavFolderItem(
                    id = id,
                    title = if (index == 0) "默认收藏夹" else "夹$id",
                    mediaCount = 1,
                    // attr & 2 == 0 表示默认收藏夹
                    attr = if (index == 0) 0 else 1,
                )
            },
        ),
    )

    private fun vm() = BiliFavoritesViewModel(env.repo, env.auth)

    @Test
    fun `ensureLoaded loads once on fresh vm and forced load refreshes`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onFavFoldersAll = {
            calls += 1
            foldersDto(10L, 20L)
        }
        val vm = vm()
        // 新建 VM 的 _loading 初始为 true，但尚未发起请求：ensureLoaded 必须真的加载
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals(listOf(10L, 20L), vm.folders.value.map { it.id })

        // 转屏/组合重建后再次 ensureLoaded：不重复请求，也不把 loading 重置回 true
        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)

        // 顶栏刷新/错误重试直接 load()：强制重新加载并置 loading
        vm.load()
        assertTrue(vm.loading.value)
        runCurrent()
        assertEquals(2, calls)
        assertFalse(vm.loading.value)
        assertTrue(vm.loaded.value)
    }

    @Test
    fun `ensureLoaded marks loaded on failure and stops auto retry while load retries`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onFavFoldersAll = {
            calls += 1
            if (calls == 1) {
                FavFolderDto(code = -1, message = "boom")
            } else {
                foldersDto(7L)
            }
        }
        val vm = vm()

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        // 失败也算已加载：避免重建/重组反复自动请求死循环
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals("boom", vm.error.value)
        assertTrue(vm.folders.value.isEmpty())

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertFalse(vm.loading.value)

        // 手动重试 load() 强制重新加载，成功后清错误并更新目录
        vm.load()
        runCurrent()
        assertEquals(2, calls)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertNull(vm.error.value)
        assertEquals(listOf(7L), vm.folders.value.map { it.id })
    }

    @Test
    fun `late response from superseded forced load does not clobber newer state`() = runTest(dispatcher) {
        val gate1 = CompletableDeferred<FavFolderDto>()
        val gate2 = CompletableDeferred<FavFolderDto>()
        var calls = 0
        env.fakeApi.onFavFoldersAll = {
            calls += 1
            when (calls) {
                1 -> withContext(NonCancellable) { gate1.await() }
                else -> withContext(NonCancellable) { gate2.await() }
            }
        }
        val vm = vm()

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        // 二次强制刷新：取消旧请求并递增 generation
        vm.load()
        runCurrent()
        assertEquals(2, calls)
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        // 旧请求晚到：不得覆盖 folders / loaded / loading
        gate1.complete(foldersDto(999L))
        runCurrent()
        assertTrue(vm.folders.value.isEmpty())
        assertFalse(vm.loaded.value)
        assertTrue(vm.loading.value)

        // 新请求完成才写入新目录并结束 loading
        gate2.complete(foldersDto(11L, 22L))
        runCurrent()
        assertEquals(listOf(11L, 22L), vm.folders.value.map { it.id })
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `uid switch clears previous account state and ignores stale in-flight response`() =
        runTest(dispatcher) {
            val sessionA = BiliSession(sessdata = "a", biliJct = "a", uid = 1L)
            val sessionB = BiliSession(sessdata = "b", biliJct = "b", uid = 2L)
            var callsA = 0
            var callsB = 0
            val gateB = CompletableDeferred<FavFolderDto>()
            env.fakeApi.onFavFoldersAll = { uid ->
                when (uid) {
                    1L -> {
                        callsA += 1
                        foldersDto(11L, 12L)
                    }
                    2L -> {
                        callsB += 1
                        withContext(NonCancellable) { gateB.await() }
                    }
                    else -> foldersDto()
                }
            }

            env.auth.save(sessionA)
            val vm = vm()
            vm.ensureLoaded()
            runCurrent()
            assertEquals(1, callsA)
            assertEquals(listOf(11L, 12L), vm.folders.value.map { it.id })
            vm.selectFolder(12L)
            assertEquals(12L, vm.selectedFolderId)

            // A → B：B 加载起始即清空 A 的目录/错误/loaded/选中，加载期间不展示旧账号目录
            env.auth.save(sessionB)
            vm.ensureLoaded()
            assertTrue(vm.folders.value.isEmpty())
            assertNull(vm.error.value)
            assertNull(vm.selectedFolderId)
            assertFalse(vm.loaded.value)
            assertTrue(vm.loading.value)
            runCurrent()
            assertEquals(1, callsB)
            assertFalse(vm.loaded.value)
            assertTrue(vm.loading.value)

            // B 在途未返回时切回 A：取消 B 请求并重新加载 A，不能因 A 曾 loaded 而直接返回
            env.auth.save(sessionA)
            vm.ensureLoaded()
            runCurrent()
            assertEquals(2, callsA)
            assertTrue(vm.loaded.value)
            assertFalse(vm.loading.value)
            assertEquals(listOf(11L, 12L), vm.folders.value.map { it.id })

            // B 旧请求晚到：不得把 B 目录/loaded 写入当前 A 状态
            gateB.complete(foldersDto(99L))
            runCurrent()
            assertEquals(listOf(11L, 12L), vm.folders.value.map { it.id })
            assertTrue(vm.loaded.value)
            assertFalse(vm.loading.value)
        }

    @Test
    fun `ensureLoaded deduplicates in-flight request and retained state resolves collapse target`() =
        runTest(dispatcher) {
            var calls = 0
            val gate = CompletableDeferred<FavFolderDto>()
            env.fakeApi.onFavFoldersAll = {
                calls += 1
                withContext(NonCancellable) { gate.await() }
            }
            val vm = vm()

            vm.ensureLoaded()
            runCurrent()
            assertEquals(1, calls)
            assertTrue(vm.loading.value)
            assertFalse(vm.loaded.value)

            // 同一会话在途请求期间再次 ensureLoaded：不重复发起
            vm.ensureLoaded()
            runCurrent()
            assertEquals(1, calls)

            gate.complete(foldersDto(10L, 20L))
            runCurrent()
            assertTrue(vm.loaded.value)
            assertFalse(vm.loading.value)

            // 转屏重建后 VM 存活：选中收藏夹仍有效，折叠自动进详情目标可解析（loading=false）
            vm.selectFolder(20L)
            val selected = resolveBiliSelectedFolderId(vm.selectedFolderId, vm.folders.value)
            assertEquals(20L, selected)
            assertEquals(
                20L,
                biliAutoOpenTarget(
                    split = false,
                    loggedIn = true,
                    loading = vm.loading.value,
                    selectedId = selected,
                    folders = vm.folders.value,
                ),
            )
        }
}
