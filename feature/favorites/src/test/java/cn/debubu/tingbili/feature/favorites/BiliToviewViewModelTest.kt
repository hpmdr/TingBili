package cn.debubu.tingbili.feature.favorites

import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.ToviewData
import cn.debubu.tingbili.data.bilibili.dto.ToviewDto
import cn.debubu.tingbili.data.bilibili.dto.ToviewItem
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
 * L-23 回归：稍后再看 VM 的 ensureLoaded 门控——
 * 首次必拉、返回重组合/组合重建不重复请求（避免整表替换打断滚动位置）；
 * 失败也标记已加载防死循环，手动 load() 强制重试；切账号清旧列表。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BiliToviewViewModelTest {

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

    private fun toviewDto(vararg bvids: String) = ToviewDto(
        code = 0,
        data = ToviewData(
            count = bvids.size,
            list = bvids.map { ToviewItem(bvid = it, title = it, duration = 60L) },
        ),
    )

    private fun vm() = BiliToviewViewModel(env.repo, env.auth, env.playerManager)

    @Test
    fun `ensureLoaded loads once and reentry does not refetch`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onToview = { _, _ ->
            calls += 1
            toviewDto("BV1", "BV2")
        }
        val vm = vm()
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals(listOf("BV1", "BV2"), vm.list.value.map { it.bvid })

        // 从详情返回重组合再次 ensureLoaded：不重拉、不置 loading、列表实例不变
        val before = vm.list.value
        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertFalse(vm.loading.value)
        assertTrue(before === vm.list.value)

        // 手动 load() 仍强制重新加载
        vm.load()
        assertTrue(vm.loading.value)
        runCurrent()
        assertEquals(2, calls)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `ensureLoaded marks loaded on failure and manual load retries`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onToview = { _, _ ->
            calls += 1
            if (calls == 1) ToviewDto(code = -1, message = "boom")
            else toviewDto("BV7")
        }
        val vm = vm()

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals("boom", vm.error.value)

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)

        vm.load()
        runCurrent()
        assertEquals(2, calls)
        assertNull(vm.error.value)
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals(listOf("BV7"), vm.list.value.map { it.bvid })
    }

    @Test
    fun `ensureLoaded dedupes in-flight request`() = runTest(dispatcher) {
        var calls = 0
        val gate = CompletableDeferred<ToviewDto>()
        env.fakeApi.onToview = { _, _ ->
            calls += 1
            gate.await()
        }
        val vm = vm()

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)

        gate.complete(toviewDto("BV1"))
        runCurrent()
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
        assertEquals(listOf("BV1"), vm.list.value.map { it.bvid })
    }

    @Test
    fun `switching account clears old list and loads new account`() = runTest(dispatcher) {
        val sessionA = BiliSession(sessdata = "a", biliJct = "a", uid = 1L)
        val sessionB = BiliSession(sessdata = "b", biliJct = "b", uid = 2L)
        env.auth.save(sessionA)
        env.fakeApi.onToview = { _, _ ->
            if (env.auth.sessionFlow.value?.uid == 1L) toviewDto("BVA")
            else toviewDto("BVB")
        }
        val vm = vm()
        vm.ensureLoaded()
        runCurrent()
        assertEquals(listOf("BVA"), vm.list.value.map { it.bvid })
        assertTrue(vm.loaded.value)

        env.auth.save(sessionB)
        vm.ensureLoaded()
        assertTrue(vm.list.value.isEmpty())
        assertTrue(vm.loading.value)
        assertFalse(vm.loaded.value)

        runCurrent()
        assertEquals(listOf("BVB"), vm.list.value.map { it.bvid })
        assertTrue(vm.loaded.value)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `switching account resets grid scroll state to top`() = runTest(dispatcher) {
        env.fakeApi.onToview = { _, _ -> toviewDto("BV1", "BV2") }
        val vm = vm()
        vm.ensureLoaded()
        runCurrent()

        vm.gridState.requestScrollToItem(10)
        assertEquals(10, vm.gridState.firstVisibleItemIndex)

        env.auth.save(BiliSession(sessdata = "b", biliJct = "b", uid = 2L))
        vm.ensureLoaded()
        runCurrent()
        assertEquals("切账号后新列表须从顶部开始", 0, vm.gridState.firstVisibleItemIndex)
    }

    @Test
    fun `late loadMore from old account is dropped and paging cursor is not overwritten`() = runTest(dispatcher) {
        val sessionA = BiliSession(sessdata = "a", biliJct = "a", uid = 1L)
        env.auth.save(sessionA)
        val pageA = toviewDto(*Array(20) { "A%02d".format(it) })
        val pageB = toviewDto(*Array(20) { "B%02d".format(it) })
        val oldMoreGate = CompletableDeferred<ToviewDto>()
        val requestedPages = mutableListOf<Int>()
        env.fakeApi.onToview = { pn, _ ->
            requestedPages += pn
            when {
                pn == 1 && env.auth.sessionFlow.value?.uid == 1L -> pageA
                pn == 1 -> pageB
                pn == 2 && env.auth.sessionFlow.value?.uid == 1L ->
                    withContext(NonCancellable) { oldMoreGate.await() }
                else -> toviewDto("B_NEXT")
            }
        }
        val vm = vm()
        vm.ensureLoaded()
        runCurrent()
        assertEquals(20, vm.list.value.size)
        assertTrue(vm.hasMore.value)

        vm.loadMore()
        runCurrent()
        assertTrue(vm.loadingMore.value)

        // 翻页在途切账号
        env.auth.save(BiliSession(sessdata = "b", biliJct = "b", uid = 2L))
        vm.ensureLoaded()
        runCurrent()
        assertEquals(20, vm.list.value.size)
        assertEquals("B00", vm.list.value.first().bvid)
        assertFalse(vm.loadingMore.value)

        // 旧账号晚到响应：不得追加、不得推进新账号页码
        oldMoreGate.complete(toviewDto("A_OLD"))
        runCurrent()
        assertEquals(20, vm.list.value.size)
        assertTrue(vm.list.value.none { it.bvid == "A_OLD" })
        assertFalse(vm.loadingMore.value)

        vm.loadMore()
        runCurrent()
        assertEquals("新账号翻页仍从第 2 页开始", 2, requestedPages.last())
        assertEquals("B_NEXT", vm.list.value.last().bvid)
    }
}
