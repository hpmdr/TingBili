package cn.debubu.tingbili.core.media

import androidx.media3.common.Format
import androidx.media3.common.MimeTypes

/**
 * 从 ExoPlayer 实际解码的音频格式反查 B 站音质档位。
 *
 * 用途：播放命中音频字节缓存（SimpleCache）时不会解析直链，`AudioBitrateRegistry` 拿不到
 * 实测档；直链缓存 90 分钟过期、记录表也可能还没有这一集。此时解码器报出的 [Format] 是
 * 唯一还活着的**实测**来源——它是系统解码器的真实输入，不是推理也不是用户偏好。
 *
 * 覆盖面诚实说明：
 * - E-AC-3 / AC-3 → 杜比全景声（B 站杜比轨固定用 E-AC-3，2026-11 真机实测 `c2.dolby.eac3`）；
 * - FLAC → Hi-Res 无损（B 站唯一无损档）；
 * - **AAC 无法区分 64K/132K/192K**（三者同为 `audio/mp4a-latm`，只有码率差异且与标称档不一一对应），
 *   故返回 null 让界面显示「未知」——宁可说不知道，也不编一个档位。
 */
object AudioCodeInference {
    /** 与 data:bilibili AudioQuality 的 code 对齐（core:media 不能反向依赖 data 层，故此处用字面量） */
    const val CODE_DOLBY = 30250
    const val CODE_HI_RES = 30251

    fun fromFormat(format: Format?): Int? = fromMimeType(format?.sampleMimeType)

    fun fromMimeType(mime: String?): Int? = when (mime) {
        MimeTypes.AUDIO_E_AC3,
        MimeTypes.AUDIO_E_AC3_JOC,
        MimeTypes.AUDIO_AC3,
        -> CODE_DOLBY
        MimeTypes.AUDIO_FLAC -> CODE_HI_RES
        else -> null
    }
}
