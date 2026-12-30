package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBorder
import cn.debubu.tingbili.core.ui.theme.tingBiliSelectionBrush
import sh.calvin.reorderable.ReorderableCollectionItemScope

/**
 * 宽窗目录行容器（B 站收藏目录共用）：
 * - 选中：`tingBiliSelectionBrush` 底 + 1dp `tingBiliSelectionBorder` + 左侧 3dp primary 指示；
 * - 行高 ≥56dp（L）/ ≥48dp（H 紧凑），圆角 `medium`(12dp) 内缩 8dp，不拉满窗格边；
 * - 整行可点/可选中/可长按，兼容排序模式自定义无障碍动作。
 */
@Composable
internal fun DirectorySelectionRow(
    selected: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String = "取消收藏",
    selectableRole: Role? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = TingBiliShapes.medium
    val selectionBrush = if (selected) tingBiliSelectionBrush() else null
    val selectionBorder = if (selected) tingBiliSelectionBorder() else null
    val indicatorColor = MaterialTheme.colorScheme.primary
    val interactionModifier: Modifier = when {
        selectableRole != null && onClick != null -> Modifier.selectable(
            selected = selected,
            role = selectableRole,
            onClick = onClick,
        )
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            onClick = onClick,
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
        )
        onClick != null -> Modifier.clickable(onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .heightIn(min = if (compact) 48.dp else 56.dp)
            .clip(shape)
            .then(if (selectionBrush != null) Modifier.background(selectionBrush) else Modifier)
            .then(if (selectionBorder != null) Modifier.border(selectionBorder, shape) else Modifier)
            .then(
                if (selected) {
                    Modifier.drawBehind {
                        drawRect(color = indicatorColor, size = Size(3.dp.toPx(), size.height))
                    }
                } else {
                    Modifier
                }
            )
            .then(interactionModifier)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** 拖拽手柄：modifier 必须在 ReorderableItem 作用域内生成（库官方写法）；默认 48dp 热区。 */
@Composable
internal fun FavoriteDragHandle(
    scope: ReorderableCollectionItemScope,
    onDragStopped: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    IconButton(
        modifier = with(scope) {
            Modifier.draggableHandle(
                onDragStarted = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                },
                onDragStopped = {
                    haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                    onDragStopped()
                },
            )
                // 拖拽对手柄无无障碍语义可言，排序改走条目的“上移/下移”自定义动作
                .clearAndSetSemantics { }
        },
        onClick = {},
    ) {
        Icon(Icons.Default.DragHandle, contentDescription = "拖拽排序")
    }
}

/**
 * 整卡长按起拖（网格排序模式）：与把手同一 `ReorderableItem` 作用域；
 * 长按整卡或按住把手均可起拖，触感与把手同源。
 */
@Composable
internal fun favoriteLongPressDragModifier(
    scope: ReorderableCollectionItemScope,
    onDragStopped: () -> Unit,
): Modifier {
    val haptic = LocalHapticFeedback.current
    return with(scope) {
        Modifier.longPressDraggableHandle(
            onDragStarted = {
                haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
            },
            onDragStopped = {
                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                onDragStopped()
            },
        )
    }
}
