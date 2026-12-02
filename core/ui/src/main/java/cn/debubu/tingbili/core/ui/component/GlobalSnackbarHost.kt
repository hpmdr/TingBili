package cn.debubu.tingbili.core.ui.component

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

/**
 * 全局 Snackbar 宿主：整个 App 只挂一次（MainActivity 壳层）。
 *
 * 单持有者 + collectLatest：新消息取消上一条 showSnackbar（连显示带队列一起清），
 * 再配合总线的 CONFLATED Channel，连点只会显示最终状态，不会攒队列逐条播放。
 */
@Composable
fun GlobalSnackbarHost(modifier: Modifier = Modifier) {
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        TingBiliMessageBus.messages.collectLatest { message ->
            hostState.showSnackbar(message)
        }
    }
    TingBiliSnackbarHost(hostState = hostState, modifier = modifier)
}

/**
 * 全局 Snackbar 相对状态栏的下移量：对齐顶栏（M3 TopAppBar 标准高度）下沿，
 * 落在标题栏下方而不是盖住它。播放页顶栏略矮（56dp），差值可忽略。
 */
val GlobalSnackbarTopOffset = 64.dp
