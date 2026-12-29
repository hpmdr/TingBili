package cn.debubu.tingbili.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cn.debubu.tingbili.core.data.model.DarkMode

/**
 * 明暗快捷切换的目标档位（单点纯函数，两处 VM 共用）：以点击瞬间有效暗否为准，
 * 暗切浅、亮切深（含跟随系统且系统暗时首次点击切浅），幂等不依赖流的滞后值。
 */
fun darkModeAfterToggle(currentEffectiveDark: Boolean): DarkMode =
    if (currentEffectiveDark) DarkMode.LIGHT else DarkMode.DARK

/**
 * 明暗切换钮单点（竖屏「我的」头块与宽屏导航轨底共用同一配方）：
 * 视觉 34dp 圆（`onSurface` 8% 底）、48dp 点击热区、18dp 图标；暗色显太阳、亮色显月亮。
 * 调用方只传当前有效暗否与切换回调（同一偏好数据源），本组件不订阅任何流。
 */
@Composable
fun DarkModeToggleButton(darkTheme: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (darkTheme) Icons.Filled.WbSunny else Icons.Filled.DarkMode,
                contentDescription = if (darkTheme) "切换到浅色模式" else "切换到深色模式",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
