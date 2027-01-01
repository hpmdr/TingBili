package cn.debubu.tingbili.feature.detail

import androidx.lifecycle.SavedStateHandle
import cn.debubu.tingbili.data.bilibili.BiliApi
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto
import cn.debubu.tingbili.data.bilibili.dto.FavDetailDto
import cn.debubu.tingbili.data.bilibili.dto.FavFolderDto
import cn.debubu.tingbili.data.bilibili.dto.PlayUrlDto
import cn.debubu.tingbili.data.bilibili.dto.RelatedDto
import cn.debubu.tingbili.data.bilibili.dto.SearchDto
import cn.debubu.tingbili.data.bilibili.dto.SubtitleDto
import cn.debubu.tingbili.data.bilibili.dto.ToviewDto
import cn.debubu.tingbili.data.bilibili.dto.ViewData
import cn.debubu.tingbili.data.bilibili.dto.ViewDto
import cn.debubu.tingbili.data.bilibili.model.BiliComment
import cn.debubu.tingbili.data.bilibili.model.CommentSort
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
 * L-20 回归：宽窗 List-Detail 切换评论排序时，右栏旧线程不应残留在新列表之外；
 * 相同排序保持 no-op，旧线程在途请求取消后不得回写。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@OptIn(ExperimentalCoroutinesApi::class)
class CommentViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeBiliApi : BiliApi {
        var viewGate: CompletableDeferred<Unit>? = null

        override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto =
            SearchDto()

        override suspend fun view(bvid: String): ViewDto {
            viewGate?.await()
            // aid=0：评论/楼中楼不会走 HTTP，走纯状态分支；仍覆盖排序清线程与取消语义
            return ViewDto(code = 0, data = ViewData(bvid = bvid, aid = 0L))
        }

        override suspend fun related(bvid: String): RelatedDto = RelatedDto()

        override suspend fun playUrl(
            bvid: String,
            cid: Long,
            fnval: Int,
            qn: Int?,
            guest: Boolean,
        ): PlayUrlDto = PlayUrlDto()

        override suspend fun favFoldersAll(upMid: Long): FavFolderDto = FavFolderDto()

        override suspend fun favMedias(
            mediaId: Long,
            pn: Int,
            ps: Int,
            keyword: String,
            order: String,
            type: Int,
            tid: Int,
            platform: String,
        ): FavDetailDto = FavDetailDto()

        override suspend fun toview(pn: Int, ps: Int): ToviewDto = ToviewDto()

        override suspend fun historyCursor(
            type: String,
            ps: Int,
            max: Long,
            viewAt: Long,
        ): BiliHistoryDto = BiliHistoryDto()

        override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto = SubtitleDto()
    }

    private lateinit var api: FakeBiliApi

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        api = FakeBiliApi()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun vm(): CommentViewModel = CommentViewModel(
        // bvid 留空避免 BiliRepository 5 分钟详情 memo 命中，确保每次 resolveAid 都走 fake api.view
        SavedStateHandle(mapOf("aid" to 0L)),
        BiliRepository(api),
    )

    private fun comment(rpid: Long) = BiliComment(
        rpid = rpid,
        mid = 42L,
        uname = "用户$rpid",
        avatar = "",
        level = 4,
        message = "评论$rpid",
        like = 1,
        replyCount = 0,
        ctimeSec = 1_700_000_000L,
    )

    @Test
    fun `setSort closes right thread and reopening new comment works`() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()

        // 宽窗选中评论打开右栏线程
        vm.openThread(comment(1001L))
        advanceUntilIdle()
        assertEquals(1001L, vm.selectedRoot.value?.rpid)
        assertEquals(1001L, vm.threadUi.value.root?.rpid)

        // 切排序 → 左列表重排/重拉，右栏旧线程必须关闭并回到初始态
        vm.setSort(CommentSort.LATEST)
        assertEquals(CommentSort.LATEST, vm.ui.value.sort)
        assertNull(vm.selectedRoot.value)
        assertEquals(CommentThreadUiState(), vm.threadUi.value)

        // 主列表重拉完成后右栏仍保持关闭（不被旧线程回写）
        advanceUntilIdle()
        assertNull(vm.selectedRoot.value)
        assertEquals(CommentThreadUiState(), vm.threadUi.value)

        // 切排序后再选新评论（仍在宽窗）→ 右栏正常绑定新 root
        vm.openThread(comment(2002L))
        assertEquals(2002L, vm.selectedRoot.value?.rpid)
        assertEquals(2002L, vm.threadUi.value.root?.rpid)
        assertTrue(vm.threadUi.value.loading)
        advanceUntilIdle()
        assertEquals(2002L, vm.selectedRoot.value?.rpid)
        assertEquals(2002L, vm.threadUi.value.root?.rpid)
    }

    @Test
    fun `setSort with same sort is noop and keeps selected thread`() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()

        vm.openThread(comment(1001L))
        advanceUntilIdle()
        val threadBefore = vm.threadUi.value

        vm.setSort(CommentSort.HOT) // 初始即 HOT，应 early-return
        assertEquals(CommentSort.HOT, vm.ui.value.sort)
        assertEquals(1001L, vm.selectedRoot.value?.rpid)
        assertEquals(threadBefore, vm.threadUi.value)
    }

    @Test
    fun `in flight thread request does not write back after setSort cancels it`() = runTest(dispatcher) {
        val vm = vm()
        advanceUntilIdle()

        // 让右栏首屏请求卡在 resolveAid 中，模拟在途线程加载
        api.viewGate = CompletableDeferred()
        vm.openThread(comment(3003L))
        runCurrent()
        assertEquals(3003L, vm.selectedRoot.value?.rpid)
        assertTrue(vm.threadUi.value.loading)

        // 切排序：closeThread 取消在途 threadJob 并推进 generation
        vm.setSort(CommentSort.LATEST)
        assertNull(vm.selectedRoot.value)
        assertEquals(CommentThreadUiState(), vm.threadUi.value)

        // 放行旧请求：即便恢复执行也不得回写右栏或复活选中态
        api.viewGate?.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.selectedRoot.value)
        assertEquals(CommentThreadUiState(), vm.threadUi.value)
    }
}
