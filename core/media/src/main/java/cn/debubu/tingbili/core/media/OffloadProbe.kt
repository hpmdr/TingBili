package cn.debubu.tingbili.core.media

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DSP audio offload 能力探测（运行时自适应，不预设任何 SoC 型号）。
 *
 * 判据：按 Media3 的真实做法**用 offload 模式构造 AudioTrack**。
 * - 构造抛 `UnsupportedOperationException` → 本机对该格式不支持 offload；
 * - 构造成功且 `isOffloadedPlayback == true` → 支持。
 *
 * 为什么不用 `AudioManager.isOffloadedPlaybackSupported()` / `getPlaybackOffloadSupport()`：
 * 这两个是"声明层"查询，实测会与本机真实建流结果不一致（见过声明 false 但建流成功、
 * 也见过声明 true 但建流失败），不能作为能力判据。
 *
 * 结果缓存在 [capability]：设备能力恒定，探测一次即可。
 */
object OffloadProbe {

    private const val TAG = "TingBiliAudio"

    /** 本机对各格式的 offload 支持情况（null=尚未探测）。 */
    private val capabilityState = MutableStateFlow<Map<String, Boolean>?>(null)
    val capability: StateFlow<Map<String, Boolean>?> = capabilityState.asStateFlow()

    private val attrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    /** 本应用实际会遇到的音频格式（B 站侧：AAC 各档、杜比 EAC3、Hi-Res FLAC）。 */
    private val cases: List<Case> = listOf(
        Case("AAC 44.1kHz", AudioFormat.ENCODING_AAC_LC, 44100),
        Case("AAC 48kHz", AudioFormat.ENCODING_AAC_LC, 48000),
        Case("HE-AAC", AudioFormat.ENCODING_AAC_HE_V1, 44100),
        Case("FLAC", ENCODING_FLAC, 48000),
        Case("杜比 EAC3", AudioFormat.ENCODING_E_AC3, 48000),
        Case("MP3", AudioFormat.ENCODING_MP3, 44100),
    )

    private data class Case(val label: String, val encoding: Int, val rate: Int)

    /**
     * 探测本机能力并缓存。幂等：已探测过直接返回缓存。
     * @return 各格式 → 是否支持 offload
     */
    fun detect(): Map<String, Boolean> {
        capabilityState.value?.let { return it }
        val result = LinkedHashMap<String, Boolean>()
        Log.i(TAG, "offload.detect.start sdk=${Build.VERSION.SDK_INT}")
        cases.forEach { c ->
            val ok = canBuildOffloadTrack(c.encoding, c.rate)
            result[c.label] = ok
            Log.i(TAG, "offload.detect[${c.label}]=$ok")
        }
        capabilityState.value = result
        Log.i(TAG, "offload.detect.done any=${result.values.any { it }} all=${result.values.all { it }}")
        return result
    }

    /** 本机是否至少有一种格式能走 offload（用于决定 offload 开关是否有意义）。 */
    fun anySupported(): Boolean = detect().values.any { it }

    /**
     * 真建一个 offload 模式的 AudioTrack 看能不能成。
     *
     * 注意：只建流不写入，`isOffloadedPlayback` 已能反映 HAL 是否接受该格式的压缩直通；
     * 写入 0 字节不必要（写无意义码流反而可能触发解码错误）。
     */
    private fun canBuildOffloadTrack(encoding: Int, sampleRate: Int): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        var track: AudioTrack? = null
        return try {
            val format = AudioFormat.Builder()
                .setEncoding(encoding)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .build()
            track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufferSizeFor(format))
                .setOffloadedPlayback(true)
                .build()
            track.isOffloadedPlayback
        } catch (e: UnsupportedOperationException) {
            // 系统明确拒绝：该格式在此不能走 offload
            false
        } catch (e: Throwable) {
            // 含 IllegalArgumentException / NoClassDefFoundError 等：一律视为不支持，
            // 探测绝不能把播放链路带崩（Flac/杜比等格式的 getMinBufferSize 可能返回负值）。
            Log.w(TAG, "offload.build[$encoding/$sampleRate] ${e.javaClass.simpleName}: ${e.message}")
            false
        } finally {
            runCatching { track?.release() }
        }
    }

    private fun bufferSizeFor(format: AudioFormat): Int {
        val min = runCatching {
            AudioTrack.getMinBufferSize(format.sampleRate, format.channelMask, format.encoding)
        }.getOrDefault(0)
        // 某些格式（压缩编码）getMinBufferSize 返回负值/0，给一个够用的固定值
        return if (min > 0) min else 64 * 1024
    }

    /** 单测用：清空缓存 */
    fun reset() {
        capabilityState.value = null
    }

    /** android.media.AudioFormat.ENCODING_FLAC 是 @hide 常量，值固定。 */
    private const val ENCODING_FLAC = 0x08000000
}
