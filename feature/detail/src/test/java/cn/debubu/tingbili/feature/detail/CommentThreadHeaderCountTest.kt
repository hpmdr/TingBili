package cn.debubu.tingbili.feature.detail

import cn.debubu.tingbili.data.bilibili.model.BiliComment
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * L-19 回归：楼中楼头部计数须与主列表预览盒「共 X 条回复」同口径（根评论 replyCount），
 * 不能直接用回复接口 page.count——两者口径不同（真机同批：预览 54 vs 右栏 44、30 vs 26、4 vs 3）。
 * 取大值兜底：根计数较大时取根计数（与预览一致）；page.total 较大时（详情 root 陈旧/偏小）
 * 取 page.total，保证头部不小于实际可加载条数；根计数为 0/缺失时取 page.total，两者皆无则 0。
 *
 * 分页不回退的保证方式（不另设用例）：resolveThreadHeaderCount 为纯函数，只读入参、
 * 返回新 Int，不写回 root/pageTotal 任何字段；VM 侧 total/isEnd/replies 的赋值本次未改动（见 diff），
 * 故分页到底判定仍由接口 page 数据驱动。
 */
class CommentThreadHeaderCountTest {

    private fun comment(rpid: Long, replyCount: Int) = BiliComment(
        rpid = rpid,
        mid = 42L,
        uname = "用户$rpid",
        avatar = "",
        level = 4,
        message = "评论$rpid",
        like = 1,
        replyCount = replyCount,
        ctimeSec = 1_700_000_000L,
    )

    @Test
    fun `header count uses root replyCount when it is larger than page total`() {
        // 真机取证同批数值：预览/根计数大于 page.total 时，头部取根计数与预览一致
        assertEquals(54, resolveThreadHeaderCount(comment(rpid = 100L, replyCount = 54), pageTotal = 44))
        assertEquals(30, resolveThreadHeaderCount(comment(rpid = 101L, replyCount = 30), pageTotal = 26))
        assertEquals(4, resolveThreadHeaderCount(comment(rpid = 102L, replyCount = 4), pageTotal = 3))
        // 两口径恰好相等时不变
        assertEquals(7, resolveThreadHeaderCount(comment(rpid = 103L, replyCount = 7), pageTotal = 7))
    }

    @Test
    fun `header count uses page total when it is larger than root replyCount`() {
        // 反向边界：详情 root 陈旧/偏小而 page.total 更大时，头部不能小于实际可加载条数
        assertEquals(44, resolveThreadHeaderCount(comment(rpid = 100L, replyCount = 30), pageTotal = 44))
        assertEquals(26, resolveThreadHeaderCount(comment(rpid = 101L, replyCount = 3), pageTotal = 26))
        assertEquals(7, resolveThreadHeaderCount(comment(rpid = 102L, replyCount = 1), pageTotal = 7))
    }

    @Test
    fun `header count falls back to page total when root count is zero or missing`() {
        assertEquals(26, resolveThreadHeaderCount(comment(rpid = 100L, replyCount = 0), pageTotal = 26))
        assertEquals(11, resolveThreadHeaderCount(root = null, pageTotal = 11))
        assertEquals(0, resolveThreadHeaderCount(comment(rpid = 100L, replyCount = 0), pageTotal = 0))
        assertEquals(0, resolveThreadHeaderCount(root = null, pageTotal = 0))
    }
}
