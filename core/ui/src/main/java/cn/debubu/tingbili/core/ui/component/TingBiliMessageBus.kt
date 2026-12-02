package cn.debubu.tingbili.core.ui.component

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * 全局一次性提示总线。
 *
 * 整个 App 只有一个 Snackbar 宿主（[GlobalSnackbarHost]，挂在 MainActivity 壳层顶部），
 * 任何页面发提示都走这里，位置与样式全局统一。
 *
 * 为什么不是每页一个 SnackbarHostState：那样每页各定位置，底部操作栏会被盖住；
 * 且提示的显示时机/顺序逐页各自为政。发消息方只依赖本对象，不关心谁渲染。
 */
object TingBiliMessageBus {
    // CONFLATED 容量 1：高频发送只留最新一条待播，避免连点攒出几十条提示排队播。
    private val requests = Channel<String>(Channel.CONFLATED)

    /** 只给全局宿主订阅（单订阅者，receiveAsFlow 不支持多消费者并发收集）。 */
    val messages: Flow<String> = requests.receiveAsFlow()

    /** 发一条提示；宿主用 collectLatest，新消息会取消并替换当前这条。 */
    fun show(message: String) {
        requests.trySend(message)
    }
}
