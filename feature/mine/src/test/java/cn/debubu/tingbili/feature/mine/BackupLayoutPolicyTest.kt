package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份与恢复版式纯策略回归（ADAPTIVE_REFLOW_PLAN §3 页 26 / §10.26）：
 * 640dp 双卡阈值、L/H 启用、2x 字体与窄容器回退单列。
 */
class BackupLayoutPolicyTest {

    @Test
    fun `wide two card layout starts at 640dp container width`() {
        listOf(412.dp, 600.dp, 639.dp).forEach { width ->
            assertFalse("width=$width @1.0", resolveBackupWideLayout(width, 1.0f))
            assertFalse("width=$width @1.3", resolveBackupWideLayout(width, 1.3f))
        }
        listOf(640.dp, 904.dp, 1280.dp).forEach { width ->
            assertTrue("width=$width @1.0", resolveBackupWideLayout(width, 1.0f))
            assertTrue("width=$width @1.3", resolveBackupWideLayout(width, 1.3f))
        }
    }

    @Test
    fun `font scale above 13x falls back to single column even on wide container`() {
        listOf(640.dp, 720.dp, 904.dp, 1280.dp, 1600.dp).forEach { width ->
            listOf(1.31f, 1.5f, 2.0f).forEach { fontScale ->
                assertFalse(
                    "width=$width fontScale=$fontScale",
                    resolveBackupWideLayout(width, fontScale),
                )
            }
        }
        // 1.3x 仍允许双卡（阈值及以上）
        assertTrue(resolveBackupWideLayout(640.dp, 1.3f))
        assertFalse(resolveBackupWideLayout(639.dp, 1.3f))
    }

    @Test
    fun `full container width by font scale matrix matches 640dp threshold`() {
        val widths = listOf(412.dp, 600.dp, 639.dp, 640.dp, 904.dp, 1280.dp)
        val fontScales = listOf(1.0f, 1.3f, 1.31f, 1.5f, 2.0f)
        widths.forEach { width ->
            fontScales.forEach { fontScale ->
                val expected = fontScale <= 1.3f && width >= 640.dp
                assertEquals(
                    "width=$width fontScale=$fontScale",
                    expected,
                    resolveBackupWideLayout(width, fontScale),
                )
            }
        }
    }

    @Test
    fun `policy constants match blueprint`() {
        assertEquals(640f, BACKUP_TWO_COLUMN_MIN_WIDTH.value, 0.01f)
        assertEquals(720f, BACKUP_SINGLE_MAX_WIDTH.value, 0.01f)
        assertEquals(1200f, BACKUP_WIDE_MAX_WIDTH.value, 0.01f)
        assertEquals(16f, BACKUP_TWO_COLUMN_GAP.value, 0.01f)
        assertEquals(1.3f, BACKUP_MAX_FONT_SCALE, 0.001f)
    }
}
