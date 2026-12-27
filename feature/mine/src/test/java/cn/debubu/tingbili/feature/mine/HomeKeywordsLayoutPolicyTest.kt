package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 首页推荐词布局纯策略（ADAPTIVE_REFLOW_PLAN §3 页 24 / §10.24）：
 * L/XL 与 1.3x 及以下的 H 双卡；S/M 与 2x 单列；H 左栏权重 0.55、L 0.56。
 */
class HomeKeywordsLayoutPolicyTest {

    @Test
    fun `regular heights split only at expanded width`() {
        // S / M：单列
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(412.dp, 1f))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(640.dp, 1f))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(720.dp, 1f))
        assertEquals(HomeKeywordsLayout.Single, resolveHomeKeywordsLayout(839.dp, 1f))
        // L / XL：双卡
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(840.dp, 1f))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(904.dp, 1f))
        assertEquals(HomeKeywordsLayout.TwoColumn, resolveHomeKeywordsLayout(1280.dp, 1f))
    }

    @Test
    fun `font scale above 13x always falls back to single column`() {
        // 1.0 / 1.3 允许双卡
        for (fontScale in listOf(1.0f, 1.3f)) {
            assertEquals(
                HomeKeywordsLayout.TwoColumn,
                resolveHomeKeywordsLayout(840.dp, fontScale),
            )
            assertEquals(
                HomeKeywordsLayout.TwoColumn,
                resolveHomeKeywordsLayout(1280.dp, fontScale),
            )
        }
        // 2x（1.5 / 2.0）即使很宽也回退单列
        for (fontScale in listOf(1.5f, 2.0f)) {
            assertEquals(
                HomeKeywordsLayout.Single,
                resolveHomeKeywordsLayout(840.dp, fontScale),
            )
            assertEquals(
                HomeKeywordsLayout.Single,
                resolveHomeKeywordsLayout(1280.dp, fontScale),
            )
            assertEquals(
                HomeKeywordsLayout.Single,
                resolveHomeKeywordsLayout(1280.dp, fontScale, compactHeight = true),
            )
        }
    }

    @Test
    fun `compact height keeps two cards from 760dp and still honors 2x fallback`() {
        // H 904×407 扣 80dp Rail 后内容约 824dp → 双卡（1x / 1.3x）
        assertEquals(
            HomeKeywordsLayout.TwoColumn,
            resolveHomeKeywordsLayout(824.dp, 1f, compactHeight = true),
        )
        assertEquals(
            HomeKeywordsLayout.TwoColumn,
            resolveHomeKeywordsLayout(824.dp, 1.3f, compactHeight = true),
        )
        // 边界：759 单列、760 双卡
        assertEquals(
            HomeKeywordsLayout.Single,
            resolveHomeKeywordsLayout(759.dp, 1f, compactHeight = true),
        )
        assertEquals(
            HomeKeywordsLayout.TwoColumn,
            resolveHomeKeywordsLayout(760.dp, 1f, compactHeight = true),
        )
        // 极窄 H（分屏矮窗）不强行双卡
        assertEquals(
            HomeKeywordsLayout.Single,
            resolveHomeKeywordsLayout(412.dp, 1f, compactHeight = true),
        )
        // H + 2x 回退单列
        assertEquals(
            HomeKeywordsLayout.Single,
            resolveHomeKeywordsLayout(824.dp, 2f, compactHeight = true),
        )
    }

    @Test
    fun `left fraction is 55 percent for compact height and 56 percent otherwise`() {
        assertEquals(0.55f, resolveHomeKeywordsLeftFraction(compactHeight = true), 0f)
        assertEquals(0.56f, resolveHomeKeywordsLeftFraction(compactHeight = false), 0f)
    }
}
