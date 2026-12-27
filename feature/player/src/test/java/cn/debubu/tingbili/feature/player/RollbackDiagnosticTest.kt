package cn.debubu.tingbili.feature.player

import cn.debubu.tingbili.core.media.PositionRollback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RollbackDiagnosticTest {

    @Test
    fun `rollback diagnostic snackbar only enabled for debuggable builds`() {
        // debug 包（FLAG_DEBUGGABLE=true）显示诊断；正式包/perfDebug（false）不弹
        assertTrue(shouldShowRollbackDiagnostic(debuggable = true))
        assertFalse(shouldShowRollbackDiagnostic(debuggable = false))
    }

    @Test
    fun `rollback diagnostic message keeps gap and count`() {
        val rollback = PositionRollback(fromMs = 10_000L, toMs = 9_700L, gapMs = 300L, count = 3L)
        assertEquals("音频时钟回拨 300ms（第3次）", rollbackDiagnosticMessage(rollback))
    }
}
