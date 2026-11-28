package cn.debubu.tingbili.core.media

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DSP audio offload 能力探测与管理（运行时自适应，不预设任何 SoC 型号）。
 *
 * 完整流程见 `docs/PLAYBACK_STRATEGY.md` §2。
 *
 * ## 判据
 * 按 Media3 的真实做法**用 offload 模式构造 AudioTrack**：
 * - 构造抛 `UnsupportedOperationException` → 本机对该格式不支持 offload；
 * - 构造成功且 `isOffloadedPlayback == true` → 支持。
 *
 * 不用 `AudioManager.isOffloadedPlaybackSupported()` / `getPlaybackOffloadSupport()`：
 * 这两个是"声明层"查询，实测会与真实建流结果不一致，不能作为能力判据。
 *
 * ## 生命周期（持久化 + 后台校验）
 * 1. [loadCached]：启动时读上次结果，**立即**供播放策略使用（省掉冷启动探测）；
 * 2. [detectAndPersist]：后台重探一次，与环境指纹一起存盘；结果变化会推给 [capability]；
 * 3. 指纹（SDK 版本 + 系统音效状态）变化说明能力可能已变，缓存作废重探。
 *
 * 为什么需要重探：能力**并非恒定**——用户开关系统音效（杜比/MiSound）会改变 offload 可用性。
 * 只持久化不校验会导致"用户关了音效却永远用不上 offload"。
 */
object OffloadProbe {

    private const val TAG = "TingBiliAudio"

    /** 本机对各格式的 offload 支持情况（null=尚无结果）。 */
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
     * 启动时调用：先读持久化缓存，让播放策略立刻有结果（不必等探测）。
     * @return 缓存的探测结果；没有缓存返回 null
     */
    suspend fun loadCached(prefs: PreferencesRepository): Map<String, Boolean>? {
        val cached = prefs.audioOffloadCaps() ?: return null
        capabilityState.value = cached
        Log.i(TAG, "offload.loadCached=$cached")
        return cached
    }

    /**
     * 启动时调用（IO 线程）：后台重探 + 持久化。
     *
     * 即使有缓存也重探——系统音效状态可能已变。指纹未变且结果一致时不重复写盘。
     *
     * @param context 用于取系统音效状态算指纹
     */
    suspend fun detectAndPersist(context: Context, prefs: PreferencesRepository) {
        val currentFingerprint = fingerprint(context)
        val cached = capabilityState.value
        val cachedFingerprint = prefs.audioOffloadCapsFingerprint()

        // 指纹一致 → 环境没变，缓存可信，跳过重探（省掉建 6 个 AudioTrack）
        if (cached != null && cachedFingerprint == currentFingerprint) {
            Log.i(TAG, "offload.skip (fingerprint unchanged=$currentFingerprint)")
            return
        }

        val result = runDetect()
        capabilityState.value = result
        prefs.setAudioOffloadCaps(result, currentFingerprint)

        if (cached != null && cached != result) {
            Log.i(TAG, "offload.changed cached=$cached now=$result")
        }
        Log.i(TAG, "offload.detect.done any=${result.values.any { it }} fingerprint=$currentFingerprint")
    }

    /**
     * 环境指纹：影响 offload 可用性的外部因素。
     *
     * 目前包含 SDK 版本与系统音效是否启用。用户开关杜比/MiSound 会改变 HAL 是否允许压缩直通，
     * 这类变化必须让缓存失效。
     */
    internal fun fingerprint(context: Context): String {
        val effectState = runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
            // 音效相关参数（不同 ROM 暴露不同 key，取到就带进指纹）
            listOf("offloadVariableRateSupported", "audioeffect_enabled")
                .joinToString(";") { k -> "$k=${am.getParameters(k).orEmpty()}" }
        }.getOrDefault("effect=?")
        return "sdk=${Build.VERSION.SDK_INT};$effectState"
    }

    /** 同步探测一遍（不写盘）。一般不用直接调，走 [detectAndPersist]。 */
    fun detect(): Map<String, Boolean> {
        capabilityState.value?.let { return it }
        return runDetect().also { capabilityState.value = it }
    }

    private fun runDetect(): Map<String, Boolean> {
        val result = LinkedHashMap<String, Boolean>()
        Log.i(TAG, "offload.detect.start sdk=${Build.VERSION.SDK_INT}")
        cases.forEach { c ->
            val ok = canBuildOffloadTrack(c.encoding, c.rate)
            result[c.label] = ok
            Log.i(TAG, "offload.detect[${c.label}]=$ok")
        }
        return result
    }

    /** 本机是否至少有一种格式能走 offload（用于决定 offload 开关是否有意义）。 */
    fun anySupported(): Boolean = detect().values.any { it }

    /**
     * 取能力结果，必要时短暂等待 Application 的缓存加载。
     *
     * 有界等待（最多 [AWAIT_CACHE_MS]）：读盘通常几毫秒，等不到就返回 null 让调用方按
     * "未探测"处理（ENABLED 尽力而为语义，回落代价小）。绝不无限等，避免拖慢播放服务启动。
     */
    fun awaitCapability(): Map<String, Boolean>? {
        capabilityState.value?.let { return it }
        val deadline = System.currentTimeMillis() + AWAIT_CACHE_MS
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(AWAIT_POLL_MS)
            capabilityState.value?.let { return it }
        }
        return null
    }

    private const val AWAIT_CACHE_MS = 120L
    private const val AWAIT_POLL_MS = 10L

    /**
     * 真建一个 offload 模式的 AudioTrack 看能不能成。
     *
     * 只建流不写入：`isOffloadedPlayback` 已能反映 HAL 是否接受该格式的压缩直通。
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
            // 探测绝不能把播放链路带崩（压缩编码的 getMinBufferSize 可能返回负值）。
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
        return if (min > 0) min else 64 * 1024
    }

    /** 单测用：清空内存缓存 */
    fun reset() {
        capabilityState.value = null
    }

    /** android.media.AudioFormat.ENCODING_FLAC 是 @hide 常量，值固定。 */
    private const val ENCODING_FLAC = 0x08000000
}
