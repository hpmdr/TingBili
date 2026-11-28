package cn.debubu.tingbili.core.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.media3.common.Format

/**
 * 音频管线实时状态（同进程单例）：Service 侧 ExoPlayer 回调写入，播放页读取展示。
 * 进程重建即清零，展示"本次会话"状态，不做持久化。
 */
object AudioPipelineMonitor {
    private val decoderNameState = MutableStateFlow<String?>(null)
    val decoderName: StateFlow<String?> = decoderNameState.asStateFlow()

    private val offloadSleepingState = MutableStateFlow(false)
    val offloadSleeping: StateFlow<Boolean> = offloadSleepingState.asStateFlow()

    private val offloadedPlaybackState = MutableStateFlow(false)
    /** 本次会话音频是否真的走 DSP offload（冻结后位置校准只在 offload 下需要） */
    val offloadedPlayback: StateFlow<Boolean> = offloadedPlaybackState.asStateFlow()

    private val offloadEverActiveState = MutableStateFlow(false)
    /**
     * 当前这一轨是否被 DSP 接管（粘性）。
     * 不少机型只回调 sleepingForOffload、不回调 onOffloadedPlayback，
     * 且 sleeping 只在缓冲满时短暂为真；用瞬时值判定会把"正在 DSP 解码"误报成"已回落 CPU"。
     */
    val offloadEverActive: StateFlow<Boolean> = offloadEverActiveState.asStateFlow()

    fun onDecoderInitialized(name: String) {
        decoderNameState.value = name
        // 出现 CPU 解码器 = 这一轨没走 offload，撤销粘性标记与瞬时标记
        // （瞬时值也必须一起清：否则"先 sleeping 后回落 CPU"的组合会让倍速被永久锁死）
        offloadEverActiveState.value = false
        offloadSleepingState.value = false
    }

    fun onOffloadSleepingChanged(sleeping: Boolean) {
        offloadSleepingState.value = sleeping
        if (sleeping) offloadEverActiveState.value = true
    }

    fun onOffloadedPlaybackChanged(offloaded: Boolean) {
        offloadedPlaybackState.value = offloaded
        if (offloaded) offloadEverActiveState.value = true
    }

    /**
     * 本机 DSP 是否真的接受变速（null=未测到，true/false=已实测确定）。
     * 由 AudioPipelinePolicy 回读实际生效速度得出：HAL 会静默丢弃变速请求，只有回读才能定论。
     * 换轨后不清空——这是设备能力，不是单曲状态。
     */
    private val offloadSpeedSupportedState = MutableStateFlow<Boolean?>(null)
    val offloadSpeedSupported: StateFlow<Boolean?> = offloadSpeedSupportedState.asStateFlow()

    fun onOffloadSpeedChangeSupported(supported: Boolean) {
        offloadSpeedSupportedState.value = supported
    }

    private val audioUnderrunsState = MutableStateFlow(0L)
    /**
     * 本次会话累计 underrun 次数（API 29+ 才回调）。
     * offload 下缓冲被 HAL 抽空才会记 it；冻结/断流后通常增长，是「真的断过」的硬证据。
     */
    val audioUnderruns: StateFlow<Long> = audioUnderrunsState.asStateFlow()

    fun onAudioUnderrun() {
        audioUnderrunsState.value += 1
    }

    /**
     * 两个格式在**展示意义上**是否相同：只比播放信息页真正显示的那几项。
     * 不用 Format.equals——它把 id/language/元数据也算进去，会出现"值没变却判不等"
     * 导致无意义地反复写状态。
     */
    fun sameFormat(a: Format?, b: Format?): Boolean = when {
        a === b -> true
        a == null || b == null -> false
        else -> a.sampleMimeType == b.sampleMimeType &&
            a.codecs == b.codecs &&
            a.sampleRate == b.sampleRate &&
            a.channelCount == b.channelCount &&
            a.bitrate == b.bitrate
    }

    private val audioFormatState = MutableStateFlow<Format?>(null)
    /**
     * 当前音频轨格式(采样率/声道/码率/mime), 播放信息页读取. null=尚未读到.
     *
     * 两个来源：解码格式回调（onAudioInputFormatChanged，事件）和播放器选中音轨
     * （onTracksChanged，状态）。事件可能缺席，状态随时可查，所以补值不能只靠前者。
     * 切轨时清空——格式是单曲属性，留着会让信息页把上一曲的参数挂到新曲上。
     */
    val audioFormat: StateFlow<Format?> = audioFormatState.asStateFlow()

    private val shuffleEnabledState = MutableStateFlow(false)
    /**
     * 当前队列的「随机」开关是否打开（[PlayerManager.setShuffleEnabled] 写入）。
     *
     * 纯随机 + 这个开关成立时，实际下发的循环模式会被强制成列表循环
     * （见 PlayerManager.applyShuffleToTransport），循环方式因此被动失效。
     * 设置页要说明这件事，但它只依赖 core:data 的偏好、拿不到 PlayerManager 实例，
     * 所以把这一位放在本单例里供只读消费。
     */
    val shuffleEnabled: StateFlow<Boolean> = shuffleEnabledState.asStateFlow()

    fun onShuffleEnabledChanged(enabled: Boolean) {
        shuffleEnabledState.value = enabled
    }

    fun onAudioFormatChanged(format: Format) {
        audioFormatState.value = format
        // 注意：这里不能清 decoderName / offload 标记。
        // 解码器通常复用，切集时只会回调 formatChanged、不会重新回调 onAudioDecoderInitialized，
        // 一清就永远补不回来（表现为播放信息页一直「读取中」）。
        // offload 状态由 onOffloadSleepingChanged / onOffloadedPlayback / onAudioDecoderInitialized 自行维护。
    }

    /**
     * 切到新的一轨（Service 侧 onMediaItemTransition 调用）。
     * 清 offload 三件套 + 上一轨的格式：格式是**单曲**属性，留着就会让信息页把上一曲的
     * 码率/声道/采样率当成新曲的（暂停态展示后这条尤其明显）。
     *
     * 清掉之后必须能补回来。补的来源有两个，缺一不可：
     * 1. 解码格式回调（onAudioInputFormatChanged）——通常有新轨就会回调；
     * 2. 播放器「当前选中音轨」（onTracksChanged）——回调缺席时的兜底。
     * 只有第 1 条时，某次回调缺席就会永久停在空格式上：offload 重新接管后
     * 信息页判定"参数已就绪"，而封装/采样率/声道三项再也没人填，一直显示「读取中」。
     *
     * decoderName 仍保留：解码器复用时不会再回调 onAudioDecoderInitialized，清掉就补不回来。
     */
    fun onNewTrack() {
        offloadSleepingState.value = false
        offloadedPlaybackState.value = false
        offloadEverActiveState.value = false
        audioFormatState.value = null
    }

    /** 清空"本轨"相关的判定（停止播放、单测复位）；underrun 累计不清零（各处用 delta 消费）。 */
    fun resetTrackState() {
        decoderNameState.value = null
        offloadSleepingState.value = false
        offloadedPlaybackState.value = false
        offloadEverActiveState.value = false
        audioFormatState.value = null
    }
}
