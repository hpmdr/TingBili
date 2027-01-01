package cn.debubu.tingbili.feature.favorites

import cn.debubu.tingbili.data.bilibili.dto.FavDetailData
import cn.debubu.tingbili.data.bilibili.dto.FavDetailDto
import cn.debubu.tingbili.data.bilibili.dto.FavDetailMedia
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BiliFavDetailViewModel generation/Job 防竞态回归：
 * 快速切夹时旧请求晚到不得覆盖新夹列表/标题/loading，旧 loadMore 也不得拼到新夹列表。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class BiliFavDetailViewModelTest {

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

    private fun dto(bvid: String, hasMore: Boolean = false) = FavDetailDto(
        code = 0,
        data = FavDetailData(
            medias = listOf(
                FavDetailMedia(
                    id = 1L,
                    type = 2,
                    title = "视频 $bvid",
                    bvid = bvid,
                    duration = 60L,
                ),
            ),
            hasMore = hasMore,
        ),
    )

    private fun vm() = BiliFavDetailViewModel(env.repo, env.auth, env.playerManager)

    @Test
    fun `switching folders drops late response from old folder`() = runTest(dispatcher) {
        val gate1 = CompletableDeferred<FavDetailDto>()
        val gate2 = CompletableDeferred<FavDetailDto>()
        env.fakeApi.onFavMedias = { mediaId, _, _ ->
            when (mediaId) {
                1L -> withContext(NonCancellable) { gate1.await() }
                2L -> withContext(NonCancellable) { gate2.await() }
                else -> dto("BV0")
            }
        }
        val vm = vm()

        vm.bind(1L, "夹一")
        runCurrent()
        assertTrue(vm.loading.value)

        vm.bind(2L, "夹二")
        runCurrent()
        assertEquals("夹二", vm.boundTitle.value)

        // 旧夹响应此刻才回来：不得写入列表、不得结束新夹 loading
        gate1.complete(dto("BV1"))
        runCurrent()
        assertTrue("旧夹晚到不得覆盖新夹列表", vm.list.value.isEmpty())
        assertTrue("旧夹完成不得清掉新夹 loading", vm.loading.value)

        gate2.complete(dto("BV2"))
        runCurrent()
        assertEquals(listOf("BV2"), vm.list.value.map { it.bvid })
        assertFalse(vm.loading.value)
        assertEquals("夹二", vm.boundTitle.value)
    }

    @Test
    fun `binding different folder resets list scroll state to top`() = runTest(dispatcher) {
        env.fakeApi.onFavMedias = { mediaId, _, _ -> dto("BV$mediaId") }
        val vm = vm()
        vm.bind(1L, "夹一")
        runCurrent()

        vm.listState.requestScrollToItem(12)
        assertEquals(12, vm.listState.firstVisibleItemIndex)

        vm.bind(2L, "夹二")
        runCurrent()
        assertEquals("换收藏夹后列表须从顶部开始", 0, vm.listState.firstVisibleItemIndex)
    }

    @Test
    fun `switching folders cancels old loadMore so it cannot append to new folder`() = runTest(dispatcher) {
        val oldMoreGate = CompletableDeferred<FavDetailDto>()
        env.fakeApi.onFavMedias = { mediaId, pn, _ ->
            when {
                mediaId == 1L && pn == 1 -> dto("BV1", hasMore = true)
                mediaId == 1L && pn == 2 -> withContext(NonCancellable) { oldMoreGate.await() }
                mediaId == 2L -> dto("BV2")
                else -> dto("BV0")
            }
        }
        val vm = vm()

        vm.bind(1L, "夹一")
        runCurrent()
        assertEquals(listOf("BV1"), vm.list.value.map { it.bvid })
        assertTrue(vm.hasMore.value)

        vm.loadMore()
        runCurrent()
        assertTrue(vm.loadingMore.value)

        vm.bind(2L, "夹二")
        runCurrent()
        assertEquals(listOf("BV2"), vm.list.value.map { it.bvid })
        assertFalse(vm.loadingMore.value)

        oldMoreGate.complete(dto("BV1_OLD"))
        runCurrent()
        assertEquals("旧夹 loadMore 晚到不得追加到新夹", listOf("BV2"), vm.list.value.map { it.bvid })
        assertFalse(vm.loadingMore.value)
    }
}
