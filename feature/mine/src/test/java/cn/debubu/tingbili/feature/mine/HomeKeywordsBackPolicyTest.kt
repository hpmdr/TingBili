package cn.debubu.tingbili.feature.mine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页推荐词未保存判定与离开决策（L-06 纯函数）：
 * 草稿≠已保存、或输入框有未添加词即 dirty；dirty 时先确认丢弃，无改动直接退出。
 */
class HomeKeywordsBackPolicyTest {

    private val saved = listOf("有声小说", "音乐合辑", "恐怖有声")

    @Test
    fun `no changes is not dirty`() {
        assertFalse(isHomeKeywordsDirty(draft = saved, saved = saved, keywordInput = ""))
        assertFalse(isHomeKeywordsDirty(draft = saved, saved = saved, keywordInput = "   "))
    }

    @Test
    fun `draft different from saved is dirty`() {
        assertTrue(
            isHomeKeywordsDirty(
                draft = listOf("有声小说", "音乐合辑"),
                saved = saved,
                keywordInput = "",
            )
        )
        assertTrue(
            isHomeKeywordsDirty(
                draft = saved + "新词",
                saved = saved,
                keywordInput = "",
            )
        )
    }

    @Test
    fun `draft back to saved is not dirty when input empty`() {
        // 加词又删回与已保存完全一致：没有可丢失的改动，不应弹确认。
        assertFalse(isHomeKeywordsDirty(draft = saved, saved = saved, keywordInput = ""))
    }

    @Test
    fun `unadded input alone is dirty`() {
        assertTrue(isHomeKeywordsDirty(draft = saved, saved = saved, keywordInput = "新词"))
        assertTrue(isHomeKeywordsDirty(draft = saved, saved = saved, keywordInput = "  新词  "))
    }

    @Test
    fun `exit decision follows dirty`() {
        assertEquals(HomeKeywordsExitDecision.ExitNow, resolveHomeKeywordsExitDecision(dirty = false))
        assertEquals(
            HomeKeywordsExitDecision.ConfirmDiscard,
            resolveHomeKeywordsExitDecision(dirty = true),
        )
    }
}
