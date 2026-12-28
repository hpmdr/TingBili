package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 备份与恢复版式纯策略（签名 allowsTextSplit:Boolean，640dp 阈值不变）。 */
class BackupLayoutPolicyTest {

    @Test
    fun `wide two card layout starts at 640dp container width`() {
        listOf(412.dp, 600.dp, 639.dp).forEach { width ->
            assertFalse("width=$width gate=true", resolveBackupWideLayout(width, allowsTextSplit = true))
            assertFalse("width=$width gate=false", resolveBackupWideLayout(width, allowsTextSplit = false))
        }
        listOf(640.dp, 904.dp, 1280.dp).forEach { width ->
            assertTrue("width=$width gate=true", resolveBackupWideLayout(width, allowsTextSplit = true))
            assertFalse("width=$width gate=false", resolveBackupWideLayout(width, allowsTextSplit = false))
        }
    }

    @Test
    fun `policy constants match blueprint`() {
        assertEquals(640f, BACKUP_TWO_COLUMN_MIN_WIDTH.value, 0.01f)
        assertEquals(720f, BACKUP_SINGLE_MAX_WIDTH.value, 0.01f)
        assertEquals(1200f, BACKUP_WIDE_MAX_WIDTH.value, 0.01f)
        assertEquals(16f, BACKUP_TWO_COLUMN_GAP.value, 0.01f)
    }
}
