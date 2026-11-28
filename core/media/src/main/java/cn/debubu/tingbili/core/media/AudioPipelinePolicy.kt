package cn.debubu.tingbili.core.media

import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 音频管线策略：硬解/Offload 开关镜像 + 倍速能力判定，不碰 _state（经 Listener 同步）。
 * 完整流程见 `docs/PLAYBACK_STRATEGY.md`。
 *
 * 倍速与 DSP offload 的关系：
 * - 框架层通路是通的：AudioTrack.setPlaybackRate 在 offload 下转发给 AudioFlinger→HAL，
 *   Media3 在 offload 下强制 usePlaybackParameters=true 走这条快路径。
 * - 但 HAL 可能静默丢弃变速请求（只 Log.w），表现为"UI 变快、声音没变"。
 * - 所以分档处理：已知不支持直接拒绝；已知支持直接放行；未知才真发一次并回读验证。
 *
 * **铁律：本类绝不写 `prefs.speed`。** 倍速是用户的全局偏好，某首歌不支持不代表偏好该变；
 * 写盘会导致用户"设置莫名丢失且永不恢复"。
 */
class AudioPipelinePolicy(
    private val prefs: PreferencesRepository,
    private val transport: PlayerHandle,
    /**
     * 判定"这一轨是否真的被 DSP 接管"。
     *
     * 必须两者同时成立，缺一不可：
     * 1. 用户开关为开（意愿）；
     * 2. 运行时回调表明本轨被接管（[AudioPipelineMonitor.offloadEverActive] 粘性标记）。
     *
     * 粘性标记用于抵消"sleeping 只在缓冲满时短暂为真"的机型差异；但该信号本身不能证明
     * HAL 真在做压缩直通，所以只用于"要不要走倍速验证流程"的判断，不作为能力结论。
     */
    private val isOffloadActive: () -> Boolean = {
        AudioPipelineMonitor.offloadEverActive.value || AudioPipelineMonitor.offloadSleeping.value
    },
    /** 回读轮询间隔：跨进程回读有延迟，单次采样会读到旧值。 */
    private val verifyPollIntervalMs: Long = 40L,
) {
    interface Listener {
        fun currentSpeed(): Float
        fun onSpeedResetTo1x()
    }

    sealed interface SpeedResult {
        data class Applied(val speed: Float) : SpeedResult
        /** 本机 DSP 不接受变速；[actualSpeed] 是回读到的真实速度（调用方据此同步内存态），已装盘偏好未改。 */
        data class UnsupportedByOffload(val actualSpeed: Float) : SpeedResult
    }

    /** offload 开关镜像（Service 侧做实时下发，这里只管倍速判定；默认开，随 prefs 缺省 true）。 */
    @Volatile
    var offloadEnabled = false
        private set

    /**
     * 本机 DSP 能否在 offload 下变速：null=未知，true/false=已实测确定。
     * 只探测一次并缓存——设备能力不随歌曲变化；反复验证会在切歌/缓冲过渡期读到旧值而误判。
     */
    @Volatile
    private var offloadSpeedCapability: Boolean? = null

    private var listener: Listener? = null
    private val jobs = mutableListOf<Job>()

    fun attach(scope: CoroutineScope, listener: Listener) {
        release()
        this.listener = listener
        // 硬解开关实时镜像：解码器每次建实例都查最新值，切换后下一首生效，无需重建播放器
        jobs += scope.launch {
            prefs.audioHwDecode.collect { PreferHardwareAudioDecoderSelector.preferHardware = it }
        }
        // offload 开关镜像：开关打开且本轨已被接管时，若正处变速需确认本机吃不吃得下
        jobs += scope.launch {
            prefs.audioOffload.collect { applyAudioOffload(it) }
        }
    }

    fun release() {
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    /**
     * 倍速请求：钳 0.5x~3.0x。决策见 `docs/PLAYBACK_STRATEGY.md` §4.1：
     *
     * 1. offload 未生效 → 直接应用；
     * 2. 已知不支持 → 拒绝，内存态回 1.0x（**不写盘**）；
     * 3. 已知支持   → 直接应用；
     * 4. 能力未知   → 真发一次 + 轮询回读，据结果缓存能力。
     *
     * 注意：本方法只返回结果，**不写 `prefs.speed`**（唯一例外是调用方显式要求持久化时，
     * 由 [PlayerManager] 决定——见该类 setSpeed 的说明）。
     */
    suspend fun requestSpeed(speed: Float): SpeedResult {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        val offloadActive = offloadEnabled && isOffloadActive()

        // 未接管 DSP：常规路径，不做回读
        if (!offloadActive || clamped == 1f) {
            applyToTransport(clamped)
            return SpeedResult.Applied(clamped)
        }

        // 已确认不吃变速：直接拒绝，不再每次点击都去试
        if (offloadSpeedCapability == false) {
            resetTransportTo1x()
            return SpeedResult.UnsupportedByOffload(1f)
        }

        applyToTransport(clamped)

        // 已确认支持：不再回读（切歌/缓冲过渡期回读会读到旧值，反复验证反而误判）
        if (offloadSpeedCapability == true) return SpeedResult.Applied(clamped)

        // 能力未知：探测一次并缓存
        val settled = awaitSettledSpeed(clamped)
        if (settled != null) {
            offloadSpeedCapability = true
            AudioPipelineMonitor.onOffloadSpeedChangeSupported(true)
            return SpeedResult.Applied(clamped)
        }
        offloadSpeedCapability = false
        AudioPipelineMonitor.onOffloadSpeedChangeSupported(false)
        // HAL 丢弃请求时 transport 内部仍停在请求值，按回读的真实速度对齐（不写盘）
        val actual = transport.currentPlaybackSpeed
        applyToTransport(actual)
        listener?.onSpeedResetTo1x()
        return SpeedResult.UnsupportedByOffload(actual)
    }

    /**
     * 轮询等回读收敛到目标速度，返回 null 表示超时仍未生效。
     *
     * 必须轮询：MediaController 是跨进程调用，单次采样常读到**变更前的旧值**——
     * 1.25x→1.5x 时读到 1.25 会被误判成"HAL 丢弃"，进而错误重置。
     */
    private suspend fun awaitSettledSpeed(target: Float): Float? {
        repeat(VERIFY_POLLS) {
            delay(verifyPollIntervalMs)
            val actual = transport.currentPlaybackSpeed
            if (kotlin.math.abs(actual - target) <= SPEED_TOLERANCE) return actual
        }
        return null
    }

    private suspend fun applyAudioOffload(enabled: Boolean) {
        offloadEnabled = enabled
        val speed = listener?.currentSpeed() ?: 1f
        if (!enabled || speed == 1f || !isOffloadActive()) return
        // DSP 刚接管：已知支持直接保留；已知不支持回 1.0x；未知则实测一次
        when (offloadSpeedCapability) {
            true -> Unit
            false -> resetTransportTo1x()
            null -> {
                if (awaitSettledSpeed(speed) == null) {
                    offloadSpeedCapability = false
                    AudioPipelineMonitor.onOffloadSpeedChangeSupported(false)
                    resetTransportTo1x()
                } else {
                    offloadSpeedCapability = true
                    AudioPipelineMonitor.onOffloadSpeedChangeSupported(true)
                }
            }
        }
    }

    /** 只动播放器与内存态，不碰 prefs。 */
    private suspend fun resetTransportTo1x() {
        applyToTransport(1f)
        listener?.onSpeedResetTo1x()
    }

    private fun applyToTransport(speed: Float) {
        try {
            transport.setPlaybackSpeed(speed)
        } catch (_: Exception) {
        }
    }

    private companion object {
        const val SPEED_TOLERANCE = 0.02f
        const val VERIFY_POLLS = 8
    }
}
