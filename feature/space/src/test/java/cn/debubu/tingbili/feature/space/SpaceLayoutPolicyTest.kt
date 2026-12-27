package cn.debubu.tingbili.feature.space

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * UP 主主页版式纯策略回归（ADAPTIVE_REFLOW_PLAN §3 页 25 / §10.25）：
 * 覆盖 S/M/L/H/XL 容器宽、2x 字体回退、左资料栏宽夹取与右栏作品网格列数。
 */
class SpaceLayoutPolicyTest {

    @Test
    fun `non compact layout splits from 840dp container width`() {
        listOf(412.dp, 720.dp, 824.dp, 839.dp).forEach { width ->
            assertEquals(
                "width=$width @1.0",
                SpaceLayoutMode.Single,
                resolveSpaceLayout(width, compactHeight = false, fontScale = 1.0f),
            )
            assertEquals(
                "width=$width @1.3",
                SpaceLayoutMode.Single,
                resolveSpaceLayout(width, compactHeight = false, fontScale = 1.3f),
            )
        }
        listOf(840.dp, 904.dp, 1280.dp, 1600.dp).forEach { width ->
            assertEquals(
                "width=$width @1.0",
                SpaceLayoutMode.Split,
                resolveSpaceLayout(width, compactHeight = false, fontScale = 1.0f),
            )
            assertEquals(
                "width=$width @1.3",
                SpaceLayoutMode.Split,
                resolveSpaceLayout(width, compactHeight = false, fontScale = 1.3f),
            )
        }
    }

    @Test
    fun `compact height splits from 800dp container width`() {
        listOf(412.dp, 720.dp, 799.dp).forEach { width ->
            assertEquals(
                "width=$width @1.0",
                SpaceLayoutMode.Single,
                resolveSpaceLayout(width, compactHeight = true, fontScale = 1.0f),
            )
            assertEquals(
                "width=$width @1.3",
                SpaceLayoutMode.Single,
                resolveSpaceLayout(width, compactHeight = true, fontScale = 1.3f),
            )
        }
        listOf(800.dp, 824.dp, 839.dp, 840.dp, 904.dp, 1280.dp).forEach { width ->
            assertEquals(
                "width=$width @1.0",
                SpaceLayoutMode.CompactSplit,
                resolveSpaceLayout(width, compactHeight = true, fontScale = 1.0f),
            )
            assertEquals(
                "width=$width @1.3",
                SpaceLayoutMode.CompactSplit,
                resolveSpaceLayout(width, compactHeight = true, fontScale = 1.3f),
            )
        }
    }

    @Test
    fun `font scale above 13x always falls back to single`() {
        listOf(412.dp, 720.dp, 824.dp, 840.dp, 904.dp, 1280.dp, 1600.dp).forEach { width ->
            listOf(false, true).forEach { compactHeight ->
                listOf(1.31f, 1.5f, 2.0f).forEach { fontScale ->
                    assertEquals(
                        "width=$width compact=$compactHeight fontScale=$fontScale",
                        SpaceLayoutMode.Single,
                        resolveSpaceLayout(width, compactHeight = compactHeight, fontScale = fontScale),
                    )
                }
            }
        }
    }

    @Test
    fun `profile pane width follows split mode rules`() {
        assertEquals(0f, resolveSpaceProfileWidth(1280.dp, SpaceLayoutMode.Single).value, 0.01f)

        // CompactSplit：30% 夹在 240–260dp（H 824 约 247、904 约 260）
        assertEquals(240f, resolveSpaceProfileWidth(412.dp, SpaceLayoutMode.CompactSplit).value, 0.01f)
        assertEquals(240f, resolveSpaceProfileWidth(800.dp, SpaceLayoutMode.CompactSplit).value, 0.01f)
        assertEquals(247.2f, resolveSpaceProfileWidth(824.dp, SpaceLayoutMode.CompactSplit).value, 0.01f)
        assertEquals(260f, resolveSpaceProfileWidth(904.dp, SpaceLayoutMode.CompactSplit).value, 0.01f)
        assertEquals(260f, resolveSpaceProfileWidth(1280.dp, SpaceLayoutMode.CompactSplit).value, 0.01f)

        // Split：L 340dp，XL（≥1200dp）360dp
        assertEquals(340f, resolveSpaceProfileWidth(840.dp, SpaceLayoutMode.Split).value, 0.01f)
        assertEquals(340f, resolveSpaceProfileWidth(1199.dp, SpaceLayoutMode.Split).value, 0.01f)
        assertEquals(360f, resolveSpaceProfileWidth(1200.dp, SpaceLayoutMode.Split).value, 0.01f)
        assertEquals(360f, resolveSpaceProfileWidth(1600.dp, SpaceLayoutMode.Split).value, 0.01f)
    }

    @Test
    fun `grid columns use 16dp side padding with min 300dp cell and 12dp gap`() {
        assertEquals(1, resolveSpaceGridColumns(0.dp))
        assertEquals(1, resolveSpaceGridColumns((-120).dp))
        assertEquals(1, resolveSpaceGridColumns(20.dp))
        assertEquals(1, resolveSpaceGridColumns(480.dp))
        assertEquals(1, resolveSpaceGridColumns(575.dp))
        assertEquals(1, resolveSpaceGridColumns(640.dp))
        // 644dp 起可容纳两列（(644-32+12)/312=2）
        assertEquals(2, resolveSpaceGridColumns(644.dp))
        assertEquals(2, resolveSpaceGridColumns(859.dp))
        assertEquals(3, resolveSpaceGridColumns(1159.dp))
        assertEquals(3, resolveSpaceGridColumns(1600.dp))
        // maxColumns 封顶生效
        assertEquals(2, resolveSpaceGridColumns(1159.dp, maxColumns = 2))
        assertEquals(1, resolveSpaceGridColumns(1159.dp, maxColumns = 1))
    }

    @Test
    fun `policy constants match blueprint thresholds`() {
        assertEquals(840f, SPACE_SPLIT_MIN_WIDTH.value, 0.01f)
        assertEquals(800f, SPACE_COMPACT_SPLIT_MIN_WIDTH.value, 0.01f)
        assertEquals(300f, SPACE_GRID_MIN_CELL_WIDTH.value, 0.01f)
        assertEquals(1.3f, SPACE_MAX_FONT_SCALE, 0.001f)
    }
}
