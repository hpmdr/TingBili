package cn.debubu.tingbili.core.media

import androidx.media3.common.C
import androidx.media3.common.Format

/**
 * 播放信息快照: 播放页右上播放信息入口读取展示.
 * 解码方式判定规则
 * (c2.android./OMX.google. 为软解, 其余具名解码器视为硬解, 未知返回未知).
 */
data class PipelineInfo(
    val decoderName: String? = null,
    val decoderKind: String = "未知",
    /** 用户开关（意愿） */
    val offloadEnabled: Boolean = false,
    /** DSP 当前处于休眠（章节间隙/缓冲耗尽，短暂出现） */
    val offloadSleeping: Boolean = false,
    /** 本次播放实际由 DSP 接管（判断「是否生效」看这个，不是 sleeping） */
    val offloadActive: Boolean = false,
    val mimeType: String? = null,
    val codecs: String? = null,
    val bitrateKbps: Int? = null,
    /** 码率是否来自接口的档位标称值（容器没写码率时的兜底，展示时要标注） */
    val bitrateNominal: Boolean = false,
    val sampleRateHz: Int = 0,
    val channelCount: Int = 0,
    val speed: Float = 1f,
    /**
     * 本机 DSP 在 offload 下能否变速：null=尚未测到（还没点过倍速或没接管过 DSP）。
     * 实测得出（[AudioPipelinePolicy]），决定播放信息页怎么描述两者关系。
     */
    val offloadSpeedChangeSupported: Boolean? = null,
    /**
     * 本机各音频格式能否走 DSP offload（运行时探测，不预设机型）。
     * 空 = 尚未探测。供界面按本机实际情况给建议，而不是写死某个 SoC 的结论。
     */
    val offloadCapability: Map<String, Boolean> = emptyMap(),
) {
    companion object {
        fun kindOfDecoder(name: String?): String {
            if (name.isNullOrBlank()) return "未知"
            if (name.startsWith("c2.android.") || name.startsWith("OMX.google.")) return "软解"
            return "硬解"
        }

        fun of(
            decoderName: String?,
            offloadSleeping: Boolean,
            offloadActive: Boolean,
            offloadEnabled: Boolean,
            format: Format?,
            speed: Float,
            /** 容器没写码率时的兜底（接口档位标称，kbps）；见 [AudioBitrateRegistry] */
            fallbackBitrateKbps: Int? = null,
            offloadSpeedChangeSupported: Boolean? = null,
            offloadCapability: Map<String, Boolean> = emptyMap(),
        ): PipelineInfo {
            val realBitrate = format?.bitrate
                ?.takeIf { it != C.LENGTH_UNSET && it > 0 }
                ?.div(1000)
            return PipelineInfo(
                decoderName = decoderName,
                decoderKind = kindOfDecoder(decoderName),
                offloadEnabled = offloadEnabled,
                offloadSleeping = offloadSleeping,
                offloadActive = offloadActive,
                mimeType = format?.sampleMimeType,
                codecs = format?.codecs,
                bitrateKbps = realBitrate ?: fallbackBitrateKbps,
                bitrateNominal = realBitrate == null && fallbackBitrateKbps != null,
                sampleRateHz = format?.sampleRate ?: 0,
                channelCount = format?.channelCount ?: 0,
                speed = speed,
                offloadSpeedChangeSupported = offloadSpeedChangeSupported,
                offloadCapability = offloadCapability,
            )
        }
    }
}
