package cn.debubu.tingbili.core.media

import android.content.Context
import android.util.Log
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 本机音频能力门面：把两件**互相独立**的事实汇总到一处，供界面与策略查询。
 * 完整设计见 `docs/PLAYBACK_STRATEGY.md`。
 *
 * ## 为什么是一个门面而不是一个大探测器
 *
 * 「能不能 offload」和「有哪些解码器」是两条独立路径，判据完全不同：
 *
 * | 路径 | 判据 | 负责者 |
 * |---|---|---|
 * | DSP offload | 真建 offload AudioTrack 看是否被接受 | [OffloadProbe] |
 * | 解码器选型 | MediaCodecList 的 hw/software/vendor 标志 | [AudioDecoderInspector] |
 *
 * 二者**不能合并**：offload 走 AudioTrack 直通，根本不经过 MediaCodec；
 * 只有不走 offload 时才轮到选解码器。硬把 offload 结论塞进解码器选择只会制造假耦合。
 * 门面只负责"汇总展示 + 提供查询"，不改变两条路径各自的判断逻辑。
 *
 * ## 生命周期
 * [refresh] 在 Application 启动时跑一次（IO 线程），把两边的结果汇总发布到 [state]。
 * offload 部分自带持久化与指纹校验（见 OffloadProbe）；解码器清单枚举很快且随系统更新变化，
 * 每次进程启动重读，不做持久化。
 */
object AudioCapability {

    private const val TAG = "TingBiliAudio"

    /** 汇总快照。null 表示尚未就绪（界面显示"探测中"）。 */
    data class Snapshot(
        /** 各音频格式能否走 DSP offload */
        val offload: Map<String, Boolean>,
        /** 本机 audio/ 解码器清单（硬解优先排序） */
        val decoders: List<AudioDecoderInfo>,
    ) {
        /** 本机是否至少有一种格式能走 offload */
        val offloadAvailable: Boolean get() = offload.values.any { it }

        /** 本机是否有可用的音频硬解（任一格式） */
        val hasHardwareDecoder: Boolean
            get() = decoders.any { it.hardwareAccelerated && !it.softwareOnly }

        /** 某 mimeType 是否只有软解可选（用于解释"为什么这台机器费电"） */
        fun onlySoftwareFor(mimePrefix: String): Boolean {
            val list = decoders.filter { it.mimeType.startsWith(mimePrefix) }
            return list.isNotEmpty() && list.none { it.hardwareAccelerated && !it.softwareOnly }
        }
    }

    private val stateFlow = MutableStateFlow<Snapshot?>(null)
    val state: StateFlow<Snapshot?> = stateFlow.asStateFlow()

    /**
     * 启动时调用（IO 线程）：读 offload 缓存 + 按指纹校验 + 枚举解码器，汇总发布。
     *
     * 幂等：重复调用只会重算并覆盖，不会重复建 AudioTrack（offload 侧有指纹跳过）。
     */
    suspend fun refresh(context: Context, prefs: PreferencesRepository) = withContext(Dispatchers.IO) {
        // ① offload：先读缓存让策略立即可用，再按指纹决定是否重探
        OffloadProbe.loadCached(prefs)
        OffloadProbe.detectAndPersist(context, prefs)

        // ② 解码器清单：枚举很快，每次启动重读（系统更新可能增删组件）
        val decoders = runCatching { AudioDecoderInspector.queryAudioDecoders() }.getOrDefault(emptyList())

        val offload = OffloadProbe.capability.value.orEmpty()
        stateFlow.value = Snapshot(offload = offload, decoders = decoders)
        Log.i(
            TAG,
            "capability.ready offload=${offload.count { it.value }}/${offload.size} " +
                "hwDecoders=${decoders.count { it.hardwareAccelerated && !it.softwareOnly }} " +
                "totalDecoders=${decoders.size}",
        )
    }

    /** 单测用：清空快照 */
    fun reset() {
        stateFlow.value = null
    }
}
