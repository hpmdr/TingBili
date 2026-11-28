package cn.debubu.tingbili.core.media

import cn.debubu.tingbili.core.data.db.AudioQualityRecordDao
import cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 实际选中音频档的登记（解析直链时顺手记录）：播放信息页的「码率」兜底 + 播放页底部
 * 音质短标签显示「实际生效档」都靠它。
 *
 * 为什么需要：
 * - Hi-Res 的 FLAC-in-MP4 容器头不写码率，`Format.bitrate` 是 LENGTH_UNSET；
 * - 底部标签若直接读偏好，用户设了 Hi-Res 但视频只有 192K 时会显示错误的档位。
 *
 * ## 三层来源，按可信度从高到低
 * 1. **目标档**（[setPending]）：用户在播放页点了切换但还没真正加载，标签要立即反馈；
 * 2. **本次进程实测**（[put]）：解析出直链后登记，代表「当前在播的」；
 * 3. **历史实测**（[attachPersistent]/[restore]）：从 [AudioQualityRecordDao] 读回上次这一集
 *    真实用的档。播放命中音频字节缓存时不会走直链解析（[put] 不执行），这一层是唯一依据。
 *
 * 三者都没有时返回 null —— **调用方必须诚实显示「未知」，不得回落偏好值**。
 * 历史上这里回落偏好，导致「偏好 Hi-Res、实际在放杜比」时标签写 Hi-Res（2026-11 实测）。
 *
 * [version] 是变更计数：任一写入后标签必须立即刷新，但 map 本身不是响应式的，
 * 故用版本号驱动下游 Flow 重组（见 PlayerViewModel.audioQualityLabel）。
 */
object AudioBitrateRegistry {
    /**
     * 一集的档位档案。
     * @param audioCode 上次实际选中的档（0=未知）
     * @param availableCodes 服务端给出的全部可用档（空=还没解析过）
     * @param bandwidthKbps 上次选中档的标称码率
     */
    data class Entry(
        val bandwidthKbps: Int,
        val audioCode: Int,
        val availableCodes: List<Int> = emptyList(),
    )

    /** 队列 + 历史量级很小，超过这个数直接清空重建，防止长期运行无限增长。 */
    private const val MAX_ENTRIES = 256

    private val map = ConcurrentHashMap<String, Entry>()

    /** 目标档（bvid:cid → 用户选择但尚未加载的档位）；解析生效后清零。 */
    private val pending = ConcurrentHashMap<String, Int>()

    private val _version = MutableStateFlow(0)
    /** 每次写入递增；下游据此刷新标签（map 非响应式，不能直接收集） */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** 持久记录（由 DI 在启动时注入一次）；为空时退回纯内存行为，不影响单测。 */
    @Volatile
    private var records: AudioQualityRecordDao? = null

    /** 落盘协程只起一次 */
    private val flushStarted = AtomicBoolean(false)

    /** 整表预热只做一次 */
    private val preloadStarted = AtomicBoolean(false)

    private val flushScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 待落盘的档位（bvid:cid → 记录）；写入内存表后由 flush 协程异步消费。 */
    private val dirty = MutableStateFlow<Map<String, AudioQualityRecordEntity>>(emptyMap())

    fun attachPersistent(dao: AudioQualityRecordDao?) {
        records = dao
        if (dao == null) return
        // ① 整表预热进内存：组装 MediaItem 时要用真实档位拼缓存键，而组装是**同步**的，
        //    不能等查询。所以启动时一次性载入，之后 displayCodeOf 走纯内存（零 IO、零网络）。
        //    队列+历史量级很小（上限 500 条），一次全读代价可忽略。
        if (preloadStarted.compareAndSet(false, true)) {
            flushScope.launch {
                runCatching {
                    val all = dao.getAll()
                    for (row in all) {
                        val bvid = row.key.substringBefore(':')
                        val cid = row.key.substringAfter(':').toLongOrNull() ?: continue
                        restore(bvid, cid, row.audioCode, row.bandwidthBps, row.availableCodeList())
                    }
                }
            }
        }
        // ② 落盘协程只起一次：put() 在播放线程上被调用，不能同步等 IO。
        //    协程里每次读 records 字段而不是捕获参数，重新 attach 后自动跟随新 DAO。
        if (flushStarted.compareAndSet(false, true)) {
            flushScope.launch {
                dirty.collect { pending ->
                    if (pending.isEmpty()) return@collect
                    val target = records ?: return@collect
                    val rows = drainDirty()
                    if (rows.isEmpty()) return@collect
                    runCatching {
                        target.putAll(rows)
                        target.pruneOverflow(AudioQualityRecordEntity.MAX_ENTRIES)
                    }
                }
            }
        }
    }

    /**
     * 登记一次解析结果：实际选中档 + 服务端给出的全部可用档。
     *
     * 可用档列表是**离线算缓存键**的依据：下次播放这一集（哪怕字节已在缓存、无需解析）
     * 也能用 `pickAudio(availableCodes, 偏好)` 算出同一个 Q，拼出同一个键。
     *
     * @param availableCodes 本次服务端返回的全部档位；传空表示未知（不覆盖已有列表）
     */
    fun put(
        bvid: String,
        cid: Long,
        bandwidthBps: Int,
        audioCode: Int,
        availableCodes: List<Int> = emptyList(),
    ) {
        if (map.size > MAX_ENTRIES) map.clear()
        val key = key(bvid, cid)
        // 档位 0（durl 兜底轨 / 认不出的编码）不覆盖已有档位：它没有信息量，
        // 覆盖只会把「已知的杜比」抹成「未知」。码率同理只在 >0 时更新。
        val prev = map[key]
        val codes = availableCodes.filter { it > 0 }.distinct()
            .ifEmpty { prev?.availableCodes.orEmpty() }
        val mergedCode = if (audioCode > 0) audioCode else prev?.audioCode ?: 0
        map[key] = Entry(
            bandwidthKbps = bandwidthBps.takeIf { it > 0 }?.div(1000) ?: prev?.bandwidthKbps ?: 0,
            audioCode = mergedCode,
            availableCodes = codes,
        )
        pending.remove(key) // 已真正加载，目标档完成使命
        if (mergedCode > 0) {
            dirty.update {
                it + (key to AudioQualityRecordEntity(
                    key = key,
                    audioCode = mergedCode,
                    bandwidthBps = bandwidthBps.takeIf { it > 0 } ?: prev?.bandwidthKbps?.times(1000) ?: 0,
                    availableCodes = AudioQualityRecordEntity.encodeAvailable(codes),
                    updatedAt = System.currentTimeMillis(),
                ))
            }
        }
        _version.value += 1
    }

    /**
     * 缓存键第三段：这一集**实际会用的档位**，纯本地计算、零网络。
     *
     * 优先级：
     * 1. 目标档（用户刚在播放页点了切换，这一档已确定会生效）；
     * 2. 已登记的可用档 + 当前偏好 → 用与播放侧相同的 `pickAudio` 语义算出 Q；
     * 3. 上次实测档（列表缺失时的兜底，如升级前的老记录）；
     * 4. 全都没有 → 返回 null，调用方退回偏好值占位（这一集从没播过，必然要解析）。
     *
     * 返回 nullptr 与返回偏好值的区别很重要：前者是「不知道」，后者是「占位」。
     */
    fun cacheCodeFor(bvid: String, cid: Long, preferCode: Int): Int? {
        val k = key(bvid, cid)
        pending[k]?.let { return it }
        val e = map[k] ?: return null
        if (e.availableCodes.isNotEmpty()) {
            // 与 data:bilibili 的 pickAudio 同语义：取 rank 最高且 ≤ 偏好的那档，
            // 够不着就取最低档。core:media 不能反向依赖 data 层，故此处按同一规则本地实现。
            return pickByRank(e.availableCodes, preferCode) ?: e.audioCode.takeIf { it > 0 }
        }
        return e.audioCode.takeIf { it > 0 }
    }

    /**
     * `AudioQuality.pickAudio` 的等价实现（core:media 不依赖 data:bilibili）。
     * rank 表与 data 层 AudioQuality 保持一致：Hi-Res 60 > 杜比 50 > 192K 40 > 132K 30 > 64K 20。
     */
    private fun pickByRank(codes: List<Int>, preferCode: Int): Int? {
        if (codes.isEmpty()) return null
        val preferRank = rankOf(preferCode)
        var sel: Int? = null
        var selRank = -1
        var low: Int? = null
        var lowRank = Int.MAX_VALUE
        for (c in codes) {
            val r = rankOf(c)
            if (r <= preferRank && r > selRank) {
                sel = c; selRank = r
            }
            if (r < lowRank) {
                low = c; lowRank = r
            }
        }
        return sel ?: low
    }

    private fun rankOf(code: Int): Int = when (code) {
        30251 -> 60 // Hi-Res 无损
        30250, 30255 -> 50 // 杜比全景声
        30280 -> 40 // 192K
        30232 -> 30 // 132K
        30216 -> 20 // 64K
        else -> 0
    }

    /** 记下用户选择但尚未加载的目标档（暂停态切换时标签要立即反馈）。 */
    fun setPending(bvid: String, cid: Long, audioCode: Int) {
        pending[key(bvid, cid)] = audioCode
        _version.value += 1
    }

    /**
     * 只更新「这一集有哪几档」，**不动**已登记的实测档。
     *
     * 预取（[PlayerManager.prefetchAvailableCodes]）走这条路径：它拿不到「实际选了哪档」
     * （那要真解析并下载才知道），只能补可用列表。档位本身以解析结果为准。
     */
    fun putAvailableCodes(bvid: String, cid: Long, codes: List<Int>) {
        val valid = codes.filter { it > 0 }.distinct()
        if (valid.isEmpty()) return
        val k = key(bvid, cid)
        val prev = map[k]
        map[k] = Entry(
            bandwidthKbps = prev?.bandwidthKbps ?: 0,
            audioCode = prev?.audioCode ?: 0,
            availableCodes = valid,
        )
        dirty.update {
            it + (k to AudioQualityRecordEntity(
                key = k,
                audioCode = prev?.audioCode ?: 0,
                bandwidthBps = prev?.bandwidthKbps?.times(1000) ?: 0,
                availableCodes = AudioQualityRecordEntity.encodeAvailable(valid),
                updatedAt = System.currentTimeMillis(),
            ))
        }
        _version.value += 1
    }

    /**
     * 冷启动/缓存直放时用历史档案填充内存表（**不覆盖**已有值：内存是本轮最新结果）。
     */
    fun restore(
        bvid: String,
        cid: Long,
        audioCode: Int,
        bandwidthBps: Int = 0,
        availableCodes: List<Int> = emptyList(),
    ) {
        if (audioCode <= 0 && availableCodes.isEmpty()) return
        val k = key(bvid, cid)
        if (map.containsKey(k)) return
        map[k] = Entry(
            bandwidthKbps = bandwidthBps.takeIf { it > 0 }?.div(1000) ?: 0,
            audioCode = audioCode.takeIf { it > 0 } ?: 0,
            availableCodes = availableCodes.filter { it > 0 }.distinct(),
        )
        _version.value += 1
    }

    /** flushWorker 取待落盘项（并原子清空）。 */
    internal fun drainDirty(): List<AudioQualityRecordEntity> {
        val cur = dirty.value
        if (cur.isEmpty()) return emptyList()
        dirty.compareAndSet(cur, emptyMap())
        return cur.values.toList()
    }

    /**
     * 同步落盘一次（单测用；生产走 [attachPersistent] 里起的后台协程）。
     * 返回是否真的写了东西。
     */
    internal suspend fun flushNow(): Boolean {
        val target = records ?: return false
        val rows = drainDirty()
        if (rows.isEmpty()) return false
        target.putAll(rows)
        target.pruneOverflow(AudioQualityRecordEntity.MAX_ENTRIES)
        return true
    }

    /**
     * 标签用的生效档：目标档优先（用户刚切完、还没加载），否则实际生效档。
     * 两者都空返回 null —— 调用方据此显示「未知」，**不得回落偏好**。
     */
    fun displayCodeOf(bvid: String, cid: Long): Int? =
        pending[key(bvid, cid)] ?: codeOf(bvid, cid)

    fun entryOf(bvid: String, cid: Long): Entry? = map[key(bvid, cid)]

    fun codeOf(bvid: String, cid: Long): Int? = entryOf(bvid, cid)?.audioCode?.takeIf { it > 0 }

    /** 单测用：清空登记表（含待落盘队列，避免测试间串味） */
    fun clear() {
        map.clear()
        pending.clear()
        dirty.value = emptyMap()
    }

    private fun key(bvid: String, cid: Long) = "$bvid:$cid"
}
