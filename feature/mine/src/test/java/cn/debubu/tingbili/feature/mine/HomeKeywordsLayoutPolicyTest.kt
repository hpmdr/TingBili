package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** 首页推荐词布局纯策略（签名 allowsTextSplit:Boolean，L1 门控；常规门槛 720dp、H 矮窗门槛 760dp）。 */
class HomeKeywordsLayoutPolicyTest {

    @Test
    fun `regular heights split from 720dp`() {
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(412.dp, true))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(640.dp, true))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(719.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(720.dp, true))
        // 平板复算场景：1280 窗 − 80 Rail − 360 左栏 − 1 分隔 = 839 容器 → 双卡
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(839.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(840.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(904.dp, true))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(1280.dp, true))
    }

    @Test
    fun `text split gate false always falls back to single column`() {
        for (width in listOf(412.dp, 719.dp, 720.dp, 760.dp, 824.dp, 839.dp, 840.dp, 1280.dp)) {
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
