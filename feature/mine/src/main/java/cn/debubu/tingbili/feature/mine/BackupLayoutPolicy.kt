package cn.debubu.tingbili.feature.mine

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 备份与恢复版式纯策略（ADAPTIVE_REFLOW_PLAN §3 页 26 / §10.26）：
 * - 窄内容（S/M/2x/窄容）：单列居中 max 720；
 * - 宽内容（L/H 且容器 ≥640dp、fontScale ≤1.3）：整体居中 max 1200 的左右双卡（导出 / 恢复）。
 *
 * 只按容器宽与 L1 字号门控结果（allowsTextSplit）判断，不读方向/设备、不自带字号常量。
 */
internal val BACKUP_TWO_COLUMN_MIN_WIDTH: Dp = 640.dp
internal val BACKUP_SINGLE_MAX_WIDTH: Dp = 720.dp
internal val BACKUP_WIDE_MAX_WIDTH: Dp = 1200.dp
internal val BACKUP_TWO_COLUMN_GAP: Dp = 16.dp

/** 容器宽 ≥640dp 且允许文本分栏时启用左右双卡；否则单列。 */
internal fun resolveBackupWideLayout(containerWidth: Dp, allowsTextSplit: Boolean): Boolean =
    allowsTextSplit && containerWidth >= BACKUP_TWO_COLUMN_MIN_WIDTH
