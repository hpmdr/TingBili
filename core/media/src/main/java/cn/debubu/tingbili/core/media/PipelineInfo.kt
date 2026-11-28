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
    /**
     * 音频**实际**码率（kbps），来自容器/解码格式；拿不到就是 null，界面显示「读取中…」。
     * 绝不用接口的档位标称值（192K/132K/64K）充数——那是"这一档标多少"，
     * 不是"这段字节实际多少"，两者会差（真机实测同一 AAC 档 131~133 kbps 都出现过）。
     */
    val bitrateKbps: Int? = null,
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
    /**
     * 管线参数是否已就绪（起播时由系统回调填进来）。
     * 暂停/播完都不会清——信息页据此决定显示技术行还是引导语。
     * 不能用「是否正在播放」代替：暂停时参数依然有效，隐藏它是错的。
     *
     * 判据必须是**真的能显示出来的参数**：格式（mime）或解码器名。
     * 曾经把 `offloadActive` 也算作就绪，结果是 DSP 接管、格式却没读到的时候，
     * 信息页照样展示技术行，而封装/采样率/声道三项没有任何来源，永久停在「读取中…」。
     * offload 只是"谁在解码"，不携带格式，不能单独作为就绪依据。
     */
    val hasParameters: Boolean
        get() = mimeType != null || decoderName != null

    companion object {
        /**
         * 解码方式判定——**只认系统标志，不猜名字**。
         *
         * 曾经按名字猜（非 c2.android./OMX.google. 就算硬解），会与
         * [AudioDecoderInspector] 按 `isHardwareAccelerated/isSoftwareOnly` 的判断得出相反结论
         * （实例：`c2.dolby.eac3.decoder.eac3` 系统标 `hw-accelerated:0, software-only:0`，
         * 按名字猜成"硬解"、按标志是"未知"，同一面板出现两种说法）。
         *
         * 现在统一以本机解码器清单里的标志为准；清单里查不到该名字时返回 [UNKNOWN]，
         * 不再臆测。
         */
        const val HARDWARE = "硬解"
        const val SOFTWARE = "软解"
        const val UNKNOWN = "未知"

        fun kindOf(decoderName: String?, decoders: List<AudioDecoderInfo>): String {
            if (decoderName.isNullOrBlank()) return UNKNOWN
            val info = decoders.firstOrNull { it.name == decoderName } ?: return UNKNOWN
            return info.kindLabel
        }

        /**
         * 按名字判定的旧逻辑，**仅供无解码器清单时的兜底**。
         * 新代码请用 [kindOf]（按系统标志）；此方法保留是因为 offload 接管时
         * 拿不到 MediaCodec 名字、清单也可能尚未就绪。
         */
        @Deprecated("按名字猜会与系统标志冲突，优先用 kindOf(decoderName, decoders)")
        fun kindOfDecoder(name: String?): String {
            if (name.isNullOrBlank()) return UNKNOWN
            if (name.startsWith("c2.android.") || name.startsWith("OMX.google.")) return SOFTWARE
            return HARDWARE
        }

        fun of(
            decoderName: String?,
            offloadSleeping: Boolean,
            offloadActive: Boolean,
            offloadEnabled: Boolean,
            format: Format?,
            speed: Float,
            offloadSpeedChangeSupported: Boolean? = null,
            offloadCapability: Map<String, Boolean> = emptyMap(),
            /** 本机解码器清单（AudioCapability 提供）：用于按系统标志判定解码方式 */
            decoders: List<AudioDecoderInfo> = emptyList(),
        ): PipelineInfo {
            val realBitrate = format?.bitrate
                ?.takeIf { it != C.LENGTH_UNSET && it > 0 }
                ?.div(1000)
            return PipelineInfo(
                decoderName = decoderName,
                // 有清单就按系统标志判（与「本机对此格式有硬解/只有软解」同源，不会自相矛盾）；
                // 清单未就绪时才退回按名字猜
                decoderKind = if (decoders.isEmpty()) {
                    @Suppress("DEPRECATION")
                    kindOfDecoder(decoderName)
                } else {
                    kindOf(decoderName, decoders)
                },
                offloadEnabled = offloadEnabled,
                offloadSleeping = offloadSleeping,
                offloadActive = offloadActive,
                mimeType = format?.sampleMimeType,
                codecs = format?.codecs,
                bitrateKbps = realBitrate,
                sampleRateHz = format?.sampleRate ?: 0,
                channelCount = format?.channelCount ?: 0,
                speed = speed,
                offloadSpeedChangeSupported = offloadSpeedChangeSupported,
                offloadCapability = offloadCapability,
            )
        }
    }
}
