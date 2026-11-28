package cn.debubu.tingbili.core.media

import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 音频管线策略：硬解/Offload 开关镜像 + 倍速能力运行时判定，不碰 _state（经 Listener 同步）。
 *
 * 倍速与 DSP offload 的关系（2026-11 调研修正）：
 * - 框架层通路是通的：AudioTrack.setPlaybackRate 在 offload 下转发给 AudioFlinger→HAL，
 *   Media3 在 offload 下强制 usePlaybackParameters=true 走这条快路径。
 * - 但 HAL 可以返回 EX_UNSUPPORTED_OPERATION，Media3 只 Log.w 吞掉 → 表现为"UI 变快、声音没变"。
 * - 所以**不预先禁止**：先发一次请求，再回读播放器的实际生效速度来验证（[awaitSettledSpeed]）。
 *   真接受了就放行（省电与变速兼得）；没接受就回 1.0x 并报 [SpeedResult.UnsupportedByOffload]。
 */
class AudioPipelinePolicy(
    private val prefs: PreferencesRepository,
    private val transport: PlayerHandle,
    /**
     * 判定"DSP 是否正接管这一轨"。必须用**粘性**标记 [AudioPipelineMonitor.offloadEverActive]，
     * 不能只看 [AudioPipelineMonitor.offloadSleeping] 瞬时值：
     * 不少机型（高通尤其明显）只在缓冲满的瞬间回调 sleeping=true，之后立刻回落 false，
     * 但音频仍在 DSP 里播。真正回落 CPU 时 onDecoderInitialized 会清掉粘性标记。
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
        /** 本机 DSP 不接受变速；[actualSpeed] 是回读到的真实速度（已据此同步 UI），调用方提示用户。 */
        data class UnsupportedByOffload(val actualSpeed: Float) : SpeedResult
    }

    /** offload 开关镜像（Service 侧做实时下发，这里只管倍速判定；默认开，随 prefs 缺省 true）。 */
    @Volatile
    var offloadEnabled = false
        private set

    /**
     * 本机 DSP 能否在 offload 下变速：null=未探测，true/false=已确定。
     * 只探测一次并缓存——设备能力不随歌曲变化，而切歌/缓冲过渡期回读会读到旧值，
     * 反复验证反而会把正确速度误判成"不支持"并重置。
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
        // offload 开关实时镜像：生效中（DSP 已接管）若倍速非 1.0x 则回 1.0x（该机型 DSP 不接受变速时）
        jobs += scope.launch {
            prefs.audioOffload.collect { applyAudioOffload(it) }
        }
    }

    fun release() {
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    /**
     * 倍速请求：钳 0.5x~3.0x。
     *
     * DSP 接管中不预先拒绝——首次真发一次并回读实际速度，据此判定本机能力：
     * - 回读收敛到目标 → [SpeedResult.Applied]（本机 HAL 支持 offload 变速，省电与变速兼得）；
     * - 对不上 → 回真实速度并报 [SpeedResult.UnsupportedByOffload]（该机 DSP 不支持，UI 提示）。
     *
     * 判定结果会缓存（[offloadSpeedCapability]）：设备能力恒定，后续点击直接放行/拒绝，
     * 避免切歌过渡期回读读到旧值而误判。
     *
     * 未接管 DSP（软解）时直接走常规路径，不做回读。
     */
    suspend fun requestSpeed(speed: Float): SpeedResult {
        val clamped = speed.coerceIn(0.5f, 3.0f)
        val offloadActive = offloadEnabled && isOffloadActive()

        // 已确认本机 DSP 不吃变速：直接拒绝，不再每次点击都去试（既慢又必失败）
        if (offloadActive && offloadSpeedCapability == false && clamped != 1f) {
            resetTo1x()
            return SpeedResult.UnsupportedByOffload(1f)
        }

        prefs.setSpeed(clamped)
        try {
            transport.setPlaybackSpeed(clamped)
        } catch (_: Exception) {
        }
        if (!offloadActive || clamped == 1f) return SpeedResult.Applied(clamped)

        // 已确认支持：直接放行。不再回读——切歌/缓冲过渡期回读会读到旧值，反复验证反而误判
        if (offloadSpeedCapability == true) return SpeedResult.Applied(clamped)

        // 能力未知：探测一次并缓存（设备能力不随歌变化，只需成功/失败判一次）
        val settled = awaitSettledSpeed(clamped)
        if (settled != null) {
            offloadSpeedCapability = true
            AudioPipelineMonitor.onOffloadSpeedChangeSupported(true)
            return SpeedResult.Applied(clamped)
        }
        offloadSpeedCapability = false
        AudioPipelineMonitor.onOffloadSpeedChangeSupported(false)
        // 播放器被 HAL 拉回原速时 transport 内部仍停在请求值，按回读的真实速度对齐
        val actual = transport.currentPlaybackSpeed
        prefs.setSpeed(actual)
        try {
            transport.setPlaybackSpeed(actual)
        } catch (_: Exception) {
        }
        listener?.onSpeedResetTo1x()
        return SpeedResult.UnsupportedByOffload(actual)
    }

    /**
     * 轮询等回读收敛到目标速度，返回 null 表示超时仍未生效。
     *
     * 必须轮询：MediaController 是跨进程调用，单次采样常读到**变更前的旧值**——
     * 1.25x→1.5x 时读到 1.25 会被误判成"HAL 丢弃"，进而错误重置。
     * offload 变速要过 binder→AudioFlinger→HAL，正常耗时几十毫秒。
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
        if (enabled && isOffloadActive() && speed != 1f) {
            // DSP 刚接管：已确认支持的机型直接保留；未知则探测一次；已知不支持才回 1.0x
            when (offloadSpeedCapability) {
                true -> Unit
                false -> resetTo1x()
                null -> {
                    if (awaitSettledSpeed(speed) == null) {
                        offloadSpeedCapability = false
                        AudioPipelineMonitor.onOffloadSpeedChangeSupported(false)
                        resetTo1x()
                    } else {
                        offloadSpeedCapability = true
                        AudioPipelineMonitor.onOffloadSpeedChangeSupported(true)
                    }
                }
            }
        }
    }

    private suspend fun resetTo1x() {
        prefs.setSpeed(1f)
        try {
            transport.setPlaybackSpeed(1f)
        } catch (_: Exception) {
        }
        listener?.onSpeedResetTo1x()
    }

    private companion object {
        const val SPEED_TOLERANCE = 0.02f
        const val VERIFY_POLLS = 8
    }
}
