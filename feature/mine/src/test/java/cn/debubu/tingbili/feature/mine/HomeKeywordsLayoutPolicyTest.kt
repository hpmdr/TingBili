package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** 首页推荐词布局纯策略（签名 allowsTextSplit:Boolean，L1 门控；阈值 840/760 不变）。 */
class HomeKeywordsLayoutPolicyTest {

    @Test
    fun `regular heights split only at expanded width`() {
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(412.dp, true))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(640.dp, true))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(720.dp, true))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(839.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(840.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(904.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(1280.dp, true))
    }

    @Test
    fun `text split gate false always falls back to single column`() {
        for (width in listOf(412.dp, 760.dp, 824.dp, 840.dp, 1280.dp)) {
            assertEquals(
                HomeKeywordsLayout.Single,
                resolveHomeKeywordsLayout(width, allowsTextSplit = false),
            )
            assertEquals(
                HomeKeywordsLayout.Single,
                resolveHomeKeywordsLayout(width, allowsTextSplit = false, compactHeight = true),
            )
        }
    }

    @Test
    fun `compact height keeps two cards from 760dp when gate passes`() {
        assertEquals(
            HomeKeywordsLayout.TwoColumn,
            resolveHomeKeywordsLayout(824.dp, allowsTextSplit = true, compactHeight = true),
        )
        assertEquals(
            HomeKeywordsLayout.Single,
            resolveHomeKeywordsLayout(759.dp, allowsTextSplit = true, compactHeight = true),
        )
        assertEquals(
            HomeKeywordsLayout.TwoColumn,
            resolveHomeKeywordsLayout(760.dp, allowsTextSplit = true, compactHeight = true),
        )
        assertEquals(
            HomeKeywordsLayout.Single,
            resolveHomeKeywordsLayout(412.dp, allowsTextSplit = true, compactHeight = true),
        )
    }

    @Test
    fun `left fraction is 55 percent for compact height and 56 percent otherwise`() {
        assertEquals(0.55f, resolveHomeKeywordsLeftFraction(compactHeight = true), 0f)
        assertEquals(0.56f, resolveHomeKeywordsLeftFraction(compactHeight = false), 0f)
    }
}
