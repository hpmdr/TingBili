package cn.debubu.tingbili.feature.mine

import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto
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
 * L-23 回归：B站历史 VM 的 ensureLoaded 门控——
 * 首次必拉、返回重组合/组合重建不重复请求（避免整表替换打断滚动位置）；
 * 失败也标记已加载防死循环，手动 load() 强制重试；切账号清旧列表。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BiliHistoryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var env: BiliHistoryTestEnv

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        env = BiliHistoryTestEnv(dispatcher)
        env.auth.save(BiliSession(sessdata = "s", biliJct = "j", uid = 42L))
    }

    @After
    fun tearDown() {
        env.playerManager.release()
        Dispatchers.resetMain()
    }

    private fun vm() = BiliHistoryViewModel(env.repo, env.auth, env.playerManager)

    @Test
    fun `ensureLoaded loads once and reentry does not refetch`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onHistory = { _, _, _ ->
            calls += 1
            biliHistoryDto("BV1", "BV2")
        }
        val vm = vm()
        // 新建 VM 的 loading 初始为 true，但尚未发起请求：ensureLoaded 必须真的加载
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

        // 手动 load()（错误重试等）仍强制重新加载
        vm.load()
        assertTrue(vm.loading.value)
        runCurrent()
        assertEquals(2, calls)
        assertFalse(vm.loading.value)
    }

    @Test
    fun `ensureLoaded marks loaded on failure and manual load retries`() = runTest(dispatcher) {
        var calls = 0
        env.fakeApi.onHistory = { _, _, _ ->
            calls += 1
            if (calls == 1) BiliHistoryDto(code = -1, message = "boom")
            else biliHistoryDto("BV7")
        }
        val vm = vm()

        vm.ensureLoaded()
        runCurrent()
        assertEquals(1, calls)
        // 失败也算已加载：返回重组合不反复自动请求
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
        val gate = CompletableDeferred<BiliHistoryDto>()
        env.fakeApi.onHistory = { _, _, _ ->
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

        gate.complete(biliHistoryDto("BV1"))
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
        env.fakeApi.onHistory = { _, _, _ ->
            if (env.auth.sessionNow()?.uid == 1L) biliHistoryDto("BVA")
            else biliHistoryDto("BVB")
        }
        val vm = vm()
        vm.ensureLoaded()
        runCurrent()
        assertEquals(listOf("BVA"), vm.list.value.map { it.bvid })
        assertTrue(vm.loaded.value)

        env.auth.save(sessionB)
        vm.ensureLoaded()
        // 切账号先清旧账号列表，避免短暂展示上一账号历史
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
        env.auth.save(BiliSession(sessdata = "a", biliJct = "a", uid = 1L))
        env.fakeApi.onHistory = { _, _, _ -> biliHistoryDto("BV1", "BV2") }
        val vm = vm()
        vm.ensureLoaded()
        runCurrent()

        // 模拟用户在旧账号列表滚到中段
        vm.gridState.requestScrollToItem(10)
        assertEquals(10, vm.gridState.firstVisibleItemIndex)

        env.auth.save(BiliSession(sessdata = "b", biliJct = "b", uid = 2L))
        vm.ensureLoaded()
        runCurrent()
        assertEquals("切账号后新列表须从顶部开始", 0, vm.gridState.firstVisibleItemIndex)
    }

    @Test
    fun `late loadMore from old account is dropped and cursor is not overwritten`() = runTest(dispatcher) {
        val sessionA = BiliSession(sessdata = "a", biliJct = "a", uid = 1L)
        val sessionB = BiliSession(sessdata = "b", biliJct = "b", uid = 2L)
        env.auth.save(sessionA)
        val pageA = biliHistoryDto(*Array(20) { "BVA%02d".format(it) }, oidStart = 100L)
        val pageB = biliHistoryDto(*Array(20) { "BVB%02d".format(it) }, oidStart = 500L)
        val oldMoreGate = CompletableDeferred<BiliHistoryDto>()
        val requestedCursors = mutableListOf<Pair<Long, Long>>()
        env.fakeApi.onHistory = { _, max, viewAt ->
            requestedCursors += max to viewAt
            when {
                max == 0L && env.auth.sessionNow()?.uid == 1L -> pageA
                max == 0L -> pageB
                max == 119L -> withContext(NonCancellable) { oldMoreGate.await() }
                else -> biliHistoryDto("BVNEXT")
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
        assertEquals(119L, requestedCursors.last().first)

        // 翻页在途切账号：load 取消 loadMore 并清空/重置
        env.auth.save(sessionB)
        vm.ensureLoaded()
        runCurrent()
        assertEquals(20, vm.list.value.size)
        assertEquals("BVB00", vm.list.value.first().bvid)
        assertFalse(vm.loadingMore.value)

        // 旧账号晚到响应（条目 + 游标 oid=999）：不得追加、不得覆盖新账号游标
        oldMoreGate.complete(biliHistoryDto("BVAOLD", oidStart = 999L))
        runCurrent()
        assertEquals(20, vm.list.value.size)
        assertTrue(vm.list.value.none { it.bvid == "BVAOLD" })
        assertFalse(vm.loadingMore.value)

        // 新账号继续翻页：应使用 B 的游标 519（oidStart 500 + 19），而非旧账号 999
        vm.loadMore()
        runCurrent()
        assertEquals(519L, requestedCursors.last().first)
        assertEquals("BVNEXT", vm.list.value.last().bvid)
    }
}
