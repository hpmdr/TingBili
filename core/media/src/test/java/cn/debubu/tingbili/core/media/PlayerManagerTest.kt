package cn.debubu.tingbili.core.media

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.network.CONNECTIVITY_MARK
import cn.debubu.tingbili.core.data.network.NetworkMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import android.os.Looper
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerManagerTest {

    class FakePlayerHandle : PlayerHandle {
        var mediaItems: List<MediaItem> = emptyList()
        var startIndex: Int = -1
        var setMediaItemsCalls: Int = 0
        var seekToPos: Long? = null
        var seekDelta: Long = 0L
        var capturedSpeed: Float = 1f
        var storedListener: Player.Listener? = null
        private var _duration: Long = 100_000L
        override var repeatMode: Int = Player.REPEAT_MODE_OFF
        override var shuffleModeEnabled: Boolean = false
        private var _currentIdx: Int = 0
        override val currentMediaItemIndex: Int get() = _currentIdx
        private var _pos: Long = 0L
        override val currentPosition: Long get() = _pos
        override val duration: Long get() = _duration
        override val isPlaying: Boolean get() = _isPlaying
        private var _isPlaying: Boolean = false
        fun setCurrentPosition(pos: Long) { _pos = pos }
        fun moveTo(index: Int) { _currentIdx = index.coerceIn(0, mediaItems.size - 1) }
        fun setDuration(v: Long) { _duration = v }
        var failErrorMessage = "setMediaItems failed"
        override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
            if (failSetMediaItems) throw IllegalStateException(failErrorMessage)
            mediaItems = items; this.startIndex = startIndex; _currentIdx = startIndex; _pos = startPositionMs
            setMediaItemsCalls++
            onSetMediaItems?.invoke()
        }
        var failSetMediaItems = false
        /** 测试钩子：模拟 setMediaItems 后 transition 事件先把历史行位置刷成 0 的竞态时序。 */
        var onSetMediaItems: (() -> Unit)? = null
        var replaceCalls = 0
        override fun replaceMediaItem(index: Int, item: MediaItem) {
            replaceCalls++
            mediaItems = mediaItems.toMutableList().also { if (index in it.indices) it[index] = item }
        }

        override val mediaItemCount: Int get() = mediaItems.size
        override fun getMediaItemAt(index: Int): MediaItem? = mediaItems.getOrNull(index)
        override fun addMediaItem(index: Int, item: MediaItem) {
            mediaItems = mediaItems.toMutableList().also { it.add(index.coerceIn(0, it.size), item) }
        }
        override fun removeMediaItem(index: Int) {
            mediaItems = mediaItems.toMutableList().also { if (index in it.indices) it.removeAt(index) }
        }
        override fun prepare() {}
        var playCalls = 0
        override fun play() { _isPlaying = true; playCalls++ }
        override fun pause() { _isPlaying = false }
        override fun seekTo(positionMs: Long) {
            seekDelta = positionMs - _pos
            seekToPos = positionMs
            _pos = positionMs
        }
        override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
            if (mediaItems.isEmpty()) return
            _currentIdx = mediaItemIndex.coerceIn(0, mediaItems.lastIndex)
            seekToPos = positionMs
            _pos = positionMs
            storedListener?.onMediaItemTransition(
                mediaItems[_currentIdx],
                Player.MEDIA_ITEM_TRANSITION_REASON_SEEK,
            )
        }
        override fun seekToNextMediaItem() {
            if (_currentIdx >= mediaItems.lastIndex) return
            seekTo(_currentIdx + 1, 0L)
        }
        override fun seekToPreviousMediaItem() {
            if (_currentIdx <= 0) return
            seekTo(_currentIdx - 1, 0L)
        }
        var reshuffleCalls = 0
        override val hasNextMediaItem: Boolean
            get() = _currentIdx < mediaItems.lastIndex || repeatMode == Player.REPEAT_MODE_ALL
        override fun setPlaybackSpeed(speed: Float) { capturedSpeed = speed }
        /** 模拟 HAL：true=接受变速请求（回读=capturedSpeed）；false=静默丢弃（回读恒 1.0x）。 */
        var halAcceptsSpeedChange = false
        override val currentPlaybackSpeed: Float
            get() = if (halAcceptsSpeedChange) capturedSpeed else 1f
        override fun addListener(listener: Player.Listener) { storedListener = listener }
        override fun release() {}
        // shadow duration field duplication fix — delegate
    }

    class FakePlayUrlCacheDao : cn.debubu.tingbili.core.data.db.PlayUrlCacheDao {
        val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>()
        override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity> = map.values.toList()
        override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity? = map[key]
        override suspend fun putAll(rows: List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>) {
            rows.forEach { map[it.key] = it }
        }
        override suspend fun pruneExpired(cutoffMs: Long) {
            map.entries.removeIf { it.value.fetchedAtMs < cutoffMs }
        }
        override suspend fun pruneOverflow(keep: Int) {
            map.values.sortedByDescending { it.fetchedAtMs }.drop(keep).map { it.key }.forEach { map.remove(it) }
        }
        override suspend fun delete(key: String) {
            map.remove(key)
        }
    }


    class FakeQualityRecordDao : cn.debubu.tingbili.core.data.db.AudioQualityRecordDao {
        val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>()
        override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity? = map[key]
        override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity> = map.values.toList()
        override suspend fun putAll(rows: List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>) {
            rows.forEach { map[it.key] = it }
        }
        override suspend fun pruneOverflow(keep: Int) {
            map.values.sortedByDescending { it.updatedAt }.drop(keep).map { it.key }.forEach { map.remove(it) }
        }
        override suspend fun clear() {
            map.clear()
        }
    }

    class FakePlayQueueDao : cn.debubu.tingbili.core.data.db.PlayQueueDao {
        var snapshot: cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity? = null
        override suspend fun get(): cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity? = snapshot
        override suspend fun save(s: cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity) {
            snapshot = s
        }
        override suspend fun clear() {
            snapshot = null
        }
    }

    class FakeHistoryDao : HistoryDao {
        val saved = mutableListOf<HistoryEntity>()
        private val map = mutableMapOf<String, HistoryEntity>()
        private fun key(e: HistoryEntity) = "${e.sourceType}:${e.sourceId}"
        override suspend fun insertAll(rows: List<HistoryEntity>) {}
        override suspend fun save(e: HistoryEntity) { put(e) }
        fun put(e: HistoryEntity) { saved.add(e); map[key(e)] = e }
        override suspend fun getSource(sourceType: Int, sourceId: String): HistoryEntity? =
            map["$sourceType:$sourceId"]
        override suspend fun getLatestForTrack(bvid: String, cid: Long): HistoryEntity? =
            map.values.filter { it.bvid == bvid && it.cid == cid }.maxByOrNull { it.updatedAt }
        override suspend fun getAll(): List<HistoryEntity> = map.values.toList()
        override fun observeAll(): Flow<List<HistoryEntity>> = flowOf(map.values.toList())
        override fun observeTotalListenMs(): Flow<Long> = flowOf(map.values.sumOf { it.listenDurationMs })
        override fun observeByBvid(bvid: String): Flow<List<HistoryEntity>> = flowOf(map.values.filter { it.bvid == bvid })
        override fun observeByBvids(bvids: List<String>): Flow<List<HistoryEntity>> = flowOf(map.values.filter { it.bvid in bvids })
        override fun observeTodayCount(todayStart: Long): Flow<Int> = flowOf(map.values.count { it.updatedAt >= todayStart })
        override suspend fun deleteSource(sourceType: Int, sourceId: String) {
            map.remove("$sourceType:$sourceId")
        }
        override suspend fun clearAll() { map.clear(); saved.clear() }
    }

    class FakeMediaResolvers : PlayUrlResolver, CatalogResolver, ArtworkResolver {
        var nextUrl: String? = "http://example.com/audio.mp3"
        var urlSequence: List<String?>? = null
        var resolveCalls = 0
        override suspend fun resolve(bvid: String, cid: Long): ResolvedAudio? {
            resolveCalls++
            val seq = urlSequence
            val url = if (seq != null) seq.getOrElse(resolveCalls - 1) { seq.last() } else nextUrl
            return url?.let { ResolvedAudio(it) }
        }
        override suspend fun tracksOf(bvid: String): List<Track> = emptyList()
        val artworkInputs = mutableListOf<String>()
        override fun artwork(cover: String, format: ImageFormat): android.net.Uri? {
            artworkInputs += cover
            return null
        }
    }

    class FakeNetworkMonitor(initial: Boolean = true) : NetworkMonitor {
        private val _online = kotlinx.coroutines.flow.MutableStateFlow(initial)
        override val isOnline: kotlinx.coroutines.flow.StateFlow<Boolean> = _online
        fun setOnline(v: Boolean) { _online.value = v }
    }

    private lateinit var fakeNetwork: FakeNetworkMonitor
    private lateinit var fakePlayer: FakePlayerHandle
    private lateinit var fakeHistory: FakeHistoryDao
    private lateinit var fakePlayQueue: FakePlayQueueDao
    private lateinit var prefs: PreferencesRepository
    private lateinit var fakeResolvers: FakeMediaResolvers
    private lateinit var fakeCache: FakePlayUrlCacheDao
    private lateinit var fakeQualityRecords: FakeQualityRecordDao
    private lateinit var playerManager: PlayerManager

    @Before
    fun setUp() {
        fakePlayer = FakePlayerHandle()
        fakeHistory = FakeHistoryDao()
        fakePlayQueue = FakePlayQueueDao()
        val context = ApplicationProvider.getApplicationContext<Context>()
        // Ensure clean prefs file per test suite
        val file = context.preferencesDataStoreFile("test_media_prefs_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file }
        )
        prefs = PreferencesRepository(dataStore)
        fakeResolvers = FakeMediaResolvers()
        fakeNetwork = FakeNetworkMonitor()
        fakeCache = FakePlayUrlCacheDao()
        fakeQualityRecords = FakeQualityRecordDao()
        playerManager = PlayerManager(fakePlayer, fakeHistory, prefs, fakeResolvers, fakeResolvers, fakeResolvers, fakeCache, fakeQualityRecords, fakePlayQueue, context, fakeNetwork)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
    }

    @Test
    fun `play sets queue and starts`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakePlayer.setCurrentPosition(0L)
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        assertEquals("BV1", playerManager.state.value.currentTrack?.bvid)
        assertEquals(1, fakePlayer.mediaItems.size)
        assertEquals(0, fakePlayer.startIndex)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `cover preference persists without rebuilding media before listener dispatch`() = runTest {
        playerManager.testScope = this
        val track = Track(
            "BV1", 1, "t", "a", "bv", durationMs = 10_000, subtitleUrl = null,
            firstFrame = "first",
            pageCount = 1,
        )
        playerManager.play(listOf(track), 0)
        val before = fakePlayer.mediaItems.single()
        fakeResolvers.artworkInputs.clear()
        val replaceCallsBefore = fakePlayer.replaceCalls

        prefs.setCoverDisplayMode(CoverDisplayMode.FIRST_FRAME)
        runCurrent()
        shadowOf(Looper.getMainLooper()).idle()
        runCurrent()
        delay(1000)
        runCurrent()
        val after = fakePlayer.mediaItems.single()

        assertEquals(CoverDisplayMode.FIRST_FRAME, prefs.coverDisplayMode.first())
        assertEquals("bv", fakeResolvers.artworkInputs.last())
        assertEquals(replaceCallsBefore, fakePlayer.replaceCalls)
        assertEquals(before.mediaId, after.mediaId)
        assertEquals(before.localConfiguration?.uri, after.localConfiguration?.uri)
        assertEquals(before.localConfiguration?.customCacheKey, after.localConfiguration?.customCacheKey)
        assertEquals(before.mediaMetadata.title, after.mediaMetadata.title)
        playerManager.release()
    }

    /** 换档必须换缓存键：FLAC 与 AAC 共用 bvid:cid 会把旧档字节按新格式解析（EOF 播放失败） */
    @Test
    fun `quality switch rebuilds item with new cache key`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        assertEquals("BV1:1:30232", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)

        prefs.setAudioQuality(30251)
        assertTrue(playerManager.refreshCurrentUrl())

        assertEquals("BV1:1:30251", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)
        playerManager.release()
    }

    /**
     * 缓存键必须用**实测档**，不能用偏好：
     * 偏好 Hi-Res(30251) 但该集实际只有杜比(30250) 时，键要写 30250，
     * 否则偏好相同的不同真实档会撞在一个键上，换档时复用错字节直接 EOF。
     */
    @Test
    fun `cache key uses actual quality not preference`() = runTest {
        AudioBitrateRegistry.clear()
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        prefs.setAudioQuality(30251) // 偏好 Hi-Res
        AudioBitrateRegistry.put("BV1", 1, 448_000, 30250) // 实测是杜比

        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0)

        assertEquals("BV1:1:30250", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)
        AudioBitrateRegistry.clear()
        playerManager.release()
    }

    /** 从没播过这一集（无实测档）：退回偏好占位，它本就没有缓存字节，必然要解析 */
    @Test
    fun `cache key falls back to preference for never played track`() = runTest {
        AudioBitrateRegistry.clear()
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        prefs.setAudioQuality(30232)

        val tracks = listOf(Track("BV9", 9, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0)

        assertEquals("BV9:9:30232", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)
        playerManager.release()
    }

    /** B 回归：杀进程重启后内存登记表是空的，磁盘直链缓存必须预热回来，否则底部标签回落到偏好（Hi-Res）撒谎 */
    @Test
    fun `prewarm restores actual quality from disk cache`() = runTest {
        AudioBitrateRegistry.clear()
        val now = System.currentTimeMillis()
        fakeCache.putAll(
            listOf(
                cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity(
                    "BV1:1", "http://example.com/a192.m4s", now, 85000, 30280
                )
            )
        )
        playerManager.prewarmAudioCode(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        assertEquals(30280, AudioBitrateRegistry.codeOf("BV1", 1))
        AudioBitrateRegistry.clear()
        playerManager.release()
    }

    /** 内存已有本轮解析结果时，磁盘旧行不得覆盖 */
    @Test
    fun `prewarm does not overwrite fresh memory entry`() = runTest {
        AudioBitrateRegistry.clear()
        AudioBitrateRegistry.put("BV1", 1, 90000, 30280)
        val now = System.currentTimeMillis()
        fakeCache.putAll(
            listOf(
                cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity(
                    "BV1:1", "http://example.com/old.m4s", now, 64000, 30216
                )
            )
        )
        playerManager.prewarmAudioCode(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        assertEquals(30280, AudioBitrateRegistry.codeOf("BV1", 1))
        AudioBitrateRegistry.clear()
        playerManager.release()
    }

    /**
     * 长期记录优先于直链缓存：直链缓存 90 分钟就过期，档位不该跟着丢。
     * 场景＝缓存直放（不走直链解析），此时只有记录表能给出真实档位。
     */
    @Test
    fun `prewarm prefers long lived quality record over url cache`() = runTest {
        AudioBitrateRegistry.clear()
        fakeQualityRecords.putAll(
            listOf(
                cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity(
                    "BV1:1", audioCode = 30250, bandwidthBps = 448000, updatedAt = System.currentTimeMillis()
                )
            )
        )
        // 直链缓存里是一条更旧的、不同档的记录，不得覆盖记录表
        fakeCache.putAll(
            listOf(
                cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity(
                    "BV1:1", "http://example.com/old.m4s", System.currentTimeMillis(), 64000, 30216
                )
            )
        )
        playerManager.prewarmAudioCode(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        assertEquals(30250, AudioBitrateRegistry.codeOf("BV1", 1))
        AudioBitrateRegistry.clear()
        playerManager.release()
    }

    /** 升级前只有直链缓存数据：预热时顺手迁进长期记录，下次不再依赖 90 分钟 TTL。 */
    @Test
    fun `prewarm migrates legacy url cache row into quality record`() = runTest {
        AudioBitrateRegistry.clear()
        fakeCache.putAll(
            listOf(
                cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity(
                    "BV1:1", "http://example.com/a192.m4s", System.currentTimeMillis(), 85000, 30280
                )
            )
        )
        playerManager.prewarmAudioCode(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        assertEquals(30280, AudioBitrateRegistry.codeOf("BV1", 1))
        assertEquals(30280, fakeQualityRecords.map["BV1:1"]?.audioCode)
        AudioBitrateRegistry.clear()
        playerManager.release()
    }

    @Test
    fun `play order reverse keeps current track and position`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 4, "p4", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1, "收藏夹", sourceFolderId = 7L)
        playerManager.seekTo(1234L)
        val rebuilds = fakePlayer.setMediaItemsCalls

        playerManager.setPlayOrder(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)

        // 队列整体反转，在播的 p2 从下标 1 挪到 2；声音和进度不变
        assertEquals(listOf(4L, 3L, 2L, 1L), playerManager.state.value.queue.map { it.cid })
        assertEquals(2, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertEquals(1234L, playerManager.state.value.positionMs)
        // 关键回归：切顺序不能重建 transport（重建会重新打开音源、造成短暂中断）
        assertEquals(rebuilds, fakePlayer.setMediaItemsCalls)
        assertEquals(1, fakePlayer.startIndex)
        assertEquals(listOf(1L, 2L, 3L, 4L), fakePlayer.mediaItems.map { it.mediaId?.substringAfter(':')?.toLong() })

        playerManager.setPlayOrder(cn.debubu.tingbili.core.media.PlayOrder.FORWARD)
        assertEquals(rebuilds, fakePlayer.setMediaItemsCalls)
        assertEquals(listOf(1L, 2L, 3L, 4L), playerManager.state.value.queue.map { it.cid })
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }

    @Test
    fun `reverse order next and previous follow displayed direction without rebuild`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 4, "p4", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1)
        val rebuilds = fakePlayer.setMediaItemsCalls
        playerManager.setPlayOrder(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)

        // 展示 [p4,p3,p2,p1]，当前 p2（逻辑 2 / transport 1）；下一首应是 p1（transport 0）
        playerManager.next()
        assertEquals(3, playerManager.state.value.currentIndex)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        assertEquals(0, fakePlayer.currentMediaItemIndex)
        // 上一首回到 p2（transport 1），不重建播放源
        playerManager.previous()
        assertEquals(2, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertEquals(1, fakePlayer.currentMediaItemIndex)
        assertEquals(rebuilds, fakePlayer.setMediaItemsCalls)
        assertEquals(listOf(1L, 2L, 3L, 4L), fakePlayer.mediaItems.map { it.mediaId?.substringAfter(':')?.toLong() })
        playerManager.release()
    }

    @Test
    fun `reverse auto advance follows displayed direction`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 4, "p4", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1)
        val rebuilds = fakePlayer.setMediaItemsCalls
        playerManager.setPlayOrder(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)

        // transport 自动从 p2 前进到 p3（来源顺序），倒序里那是「上一首」，应改跳到 p1
        fakePlayer.moveTo(2)
        fakePlayer.storedListener?.onMediaItemTransition(
            fakePlayer.mediaItems[2],
            Player.MEDIA_ITEM_TRANSITION_REASON_AUTO,
        )
        runCurrent()
        assertEquals(3, playerManager.state.value.currentIndex)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        assertEquals(0, fakePlayer.currentMediaItemIndex)
        assertEquals(rebuilds, fakePlayer.setMediaItemsCalls)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `shuffle switch follows random mode`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.PURE_RANDOM)

        playerManager.setShuffleEnabled(true)
        assertEquals(true, playerManager.state.value.shuffleEnabled)
        assertEquals(false, fakePlayer.shuffleModeEnabled)
        assertEquals(Player.REPEAT_MODE_ALL, fakePlayer.repeatMode)

        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(false)
        assertEquals(false, playerManager.state.value.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_OFF, fakePlayer.repeatMode)

        playerManager.setShuffleEnabled(true)
        // 顺序 App 自持并落盘，transport 恒为逻辑顺序：Exo 洗牌不再打开
        assertEquals(false, fakePlayer.shuffleModeEnabled)
        playerManager.release()
    }

    @Test
    fun `enabling shuffle builds current first order`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(true)
        runCurrent()

        // 当前项恒为第一位，剩下两位是 0/2 的排列；快照里同一套
        val order = fakePlayQueue.snapshot!!.shuffleOrderJson.let {
            cn.debubu.tingbili.core.data.db.PlayQueueJson.decodeOrder(it)
        }
        assertEquals(1, order.first())
        assertEquals(setOf(0, 1, 2), order.toSet())
        playerManager.release()
    }

    @Test
    fun `pure random next jumps to another item`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.PURE_RANDOM)
        playerManager.setShuffleEnabled(true)

        playerManager.next()
        // 两首列表里排除当前项后只剩 p2，必跳它
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }

    @Test
    fun `shuffle next follows held order then starts new round`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(true)
        // 2 首时牌序恒为 [0,1]：先沿本轮走到 p2（直接 seek，不重建 transport）
        playerManager.next()
        runCurrent()

        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertEquals(0, fakePlayer.startIndex)
        assertTrue(playerManager.state.value.isPlaying)

        // 轮末再下一首：开新一轮（2 首必回到另一首），重建 transport
        playerManager.next()
        runCurrent()

        assertEquals(0, fakePlayer.startIndex)
        assertEquals(0, playerManager.state.value.currentIndex)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `shuffle round natural end starts new round and keeps playing`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(true)
        playerManager.next()
        runCurrent()
        assertEquals(1, playerManager.state.value.currentIndex)

        fakePlayer.storedListener?.onPlaybackStateChanged(Player.STATE_ENDED)
        runCurrent()

        // 整轮自然播完：重洗一轮接着播，不进「播完即停」
        assertEquals(0, fakePlayer.startIndex)
        assertEquals(0, playerManager.state.value.currentIndex)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `shuffle natural end mid round continues round`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        // 牌序写死 [0,2,1]：当前停在逻辑末位 p3，本轮还没走完
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(
            tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(tracks),
            currentIndex = 2,
            shuffleEnabled = true,
            shuffleOrderJson = "[0,2,1]",
        )
        playerManager.restoreLastPlayback()
        runCurrent()
        playerManager.resume()
        runCurrent()
        assertEquals(2, playerManager.state.value.currentIndex)

        // 逻辑队尾播完 ≠ 整轮播完：沿本轮走到 order[2]=1，不开新轮
        fakePlayer.storedListener?.onPlaybackStateChanged(Player.STATE_ENDED)
        runCurrent()

        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `shuffle auto advance redirects to held order`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        // 牌序写死 [0,2,1]：Exo 自动连到逻辑下一首 p2 时，本轮下一位是 p3，改跳过去
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(
            tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(tracks),
            currentIndex = 0,
            shuffleEnabled = true,
            shuffleOrderJson = "[0,2,1]",
        )
        playerManager.restoreLastPlayback()
        runCurrent()
        playerManager.resume()
        runCurrent()
        assertEquals(0, playerManager.state.value.currentIndex)

        fakePlayer.moveTo(1)
        fakePlayer.storedListener?.onMediaItemTransition(
            fakePlayer.mediaItems[1], Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
        )
        runCurrent()

        assertEquals(2, playerManager.state.value.currentIndex)
        assertEquals(3L, playerManager.state.value.currentTrack?.cid)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `restore resumes held shuffle order mid round`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 3, "p3", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(
            tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(tracks),
            currentIndex = 0,
            shuffleEnabled = true,
            shuffleOrderJson = "[0,2,1]",
        )
        playerManager.restoreLastPlayback()
        runCurrent()
        assertEquals(true, playerManager.state.value.shuffleEnabled)

        // 杀进程恢复后沿同一套顺序走：下一首是 order[1]=p3，不是逻辑 p2
        playerManager.next()
        runCurrent()

        assertEquals(2, playerManager.state.value.currentIndex)
        assertEquals(3L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }

    @Test
    fun `shuffle manual pick from playlist reshuffles and lands on picked track`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        runCurrent()
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(true)
        assertEquals(0, fakePlayer.startIndex)

        playerManager.playAt(1)
        runCurrent()

        // 点另一集：以所点为新起点重洗并重建 transport，落到所点曲目
        assertEquals(1, fakePlayer.startIndex)
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertTrue(playerManager.state.value.isPlaying)
        assertEquals(
            listOf(1, 0),
            cn.debubu.tingbili.core.data.db.PlayQueueJson.decodeOrder(
                fakePlayQueue.snapshot!!.shuffleOrderJson
            )
        )
        playerManager.release()
    }

    @Test
    fun `shuffle replay current via playAt does not reshuffle`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        runCurrent()
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.SHUFFLE)
        playerManager.setShuffleEnabled(true)

        // 重播当前集（重播按钮）：走 seekTo，不重建，牌序不变
        playerManager.playAt(0)
        runCurrent()

        assertEquals(0, fakePlayer.startIndex)
        assertEquals(0, playerManager.state.value.currentIndex)
        assertEquals(
            listOf(0, 1),
            cn.debubu.tingbili.core.data.db.PlayQueueJson.decodeOrder(
                fakePlayQueue.snapshot!!.shuffleOrderJson
            )
        )
        playerManager.release()
    }

    @Test
    fun `play resumes source specific history when available`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakeHistory.save(
            HistoryEntity(
                bvid = "BV1",
                cid = 1,
                positionMs = 6_000,
                sourceType = HistoryEntity.SOURCE_FOLDER,
                sourceId = "7",
                sourceTitle = "胖宝宝",
            )
        )
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0, "胖宝宝", sourceFolderId = 7L)
        assertEquals(6_000L, fakePlayer.currentPosition)
        playerManager.release()
    }

    @Test
    fun `play falls back to latest track history across sources`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakeHistory.save(
            HistoryEntity(
                bvid = "BV1",
                cid = 1,
                positionMs = 4_000,
                sourceType = HistoryEntity.SOURCE_BV,
                sourceId = "BV1",
                sourceTitle = "T",
            )
        )
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        // 从收藏夹 7 起播，但夹记录不存在 → 回退该分 P 最近一条
        playerManager.play(tracks, 0, "胖宝宝", sourceFolderId = 7L)
        assertEquals(4_000L, fakePlayer.currentPosition)
        playerManager.release()
    }

    @Test
    fun `play captures history position before setMediaItems race overwrites row`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val row = HistoryEntity(
            bvid = "BV1", cid = 1, positionMs = 6_000,
            sourceType = HistoryEntity.SOURCE_BV, sourceId = "BV1",
        )
        fakeHistory.save(row)
        // 模拟 transition 事件在起播后先把历史行位置刷成 0：修复后位置在 setMediaItems 前捕获、
        // 并作为初始位置传入，行被改也不影响本次续播落点。
        fakePlayer.onSetMediaItems = { fakeHistory.put(row.copy(positionMs = 0L)) }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        runCurrent()
        assertEquals(6_000L, fakePlayer.currentPosition)
        assertEquals(6_000L, playerManager.state.value.positionMs)
        playerManager.release()
    }

    @Test
    fun `play restores repeat one from BV source history`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakeHistory.save(
            HistoryEntity(
                bvid = "BV1",
                cid = 2,
                positionMs = 3_000,
                sourceType = HistoryEntity.SOURCE_BV,
                sourceId = "BV1",
                playbackMode = PlaybackMode.REPEAT_ONE.code,
            )
        )
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1)
        assertEquals(PlaybackMode.REPEAT_ONE, playerManager.state.value.playbackMode)
        assertEquals(Player.REPEAT_MODE_ONE, fakePlayer.repeatMode)
        assertEquals(3_000L, fakePlayer.currentPosition)
        playerManager.release()
    }

    @Test
    fun `play restores shuffle from folder source history`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakeHistory.save(
            HistoryEntity(
                bvid = "BV9",
                cid = 1,
                positionMs = 0,
                sourceType = HistoryEntity.SOURCE_FOLDER,
                sourceId = "7",
                playbackMode = PlaybackMode.SHUFFLE.code,
            )
        )
        val tracks = listOf(
            Track("BV9", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 1, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0, "我的最爱", sourceFolderId = 7L)
        runCurrent()
        assertEquals(PlaybackMode.SHUFFLE, playerManager.state.value.playbackMode)
        assertEquals(true, playerManager.state.value.shuffleEnabled)
        assertEquals(PlaybackMode.SHUFFLE.code, fakePlayQueue.snapshot?.playbackMode)
        playerManager.release()
    }

    @Test
    fun `play mode stays isolated per playlist`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        // BV 列表的历史是单曲循环，但这次从收藏夹 7 起播（夹内无历史行）：模式不借 BV 行的
        fakeHistory.save(
            HistoryEntity(
                bvid = "BV1",
                cid = 1,
                positionMs = 4_000,
                sourceType = HistoryEntity.SOURCE_BV,
                sourceId = "BV1",
                playbackMode = PlaybackMode.REPEAT_ONE.code,
            )
        )
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0, "收藏夹", sourceFolderId = 7L)
        assertEquals(PlaybackMode.SEQUENTIAL, playerManager.state.value.playbackMode)
        // 位置仍按单集最近一条续播（单集层记忆不按队列隔离）
        assertEquals(4_000L, fakePlayer.currentPosition)
        playerManager.release()
    }

    @Test
    fun `play uses explicit mode when source has no history`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0, playbackMode = PlaybackMode.REPEAT_ONE)
        assertEquals(PlaybackMode.REPEAT_ONE, playerManager.state.value.playbackMode)
        playerManager.release()
    }

    @Test
    fun `setPlaybackMode flushes history with new mode`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10_000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        fakeHistory.saved.clear()
        playerManager.setPlaybackMode(PlaybackMode.REPEAT_ONE)
        runCurrent()
        assertEquals(PlaybackMode.REPEAT_ONE.code, fakeHistory.saved.last().playbackMode)
        assertEquals(HistoryEntity.SOURCE_BV, fakeHistory.saved.last().sourceType)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue appends new P without touching the playing item`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1), 0, "收藏夹", sourceFolderId = 7L)
        assertEquals(7L, playerManager.state.value.sourceFolderId)

        assertTrue(playerManager.syncFolderQueue(7L, listOf(p1, p2), "收藏夹"))
        assertEquals(listOf(1L, 2L), playerManager.state.value.queue.map { it.cid })
        assertEquals(0, playerManager.state.value.currentIndex)
        assertEquals(2, fakePlayer.mediaItems.size)
        assertEquals(0, fakePlayer.startIndex)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue ignores folders other than the queue source`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1), 0, "收藏夹", sourceFolderId = 7L)

        assertFalse(playerManager.syncFolderQueue(8L, listOf(p1, p2), "别的夹"))
        assertEquals(1, playerManager.state.value.queue.size)
        assertEquals(7L, playerManager.state.value.sourceFolderId)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue reorder rebuilds transport and keeps playing item`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1, p2), 0, "收藏夹", sourceFolderId = 7L)

        assertTrue(playerManager.syncFolderQueue(7L, listOf(p2, p1), "收藏夹"))
        // 在播项仍是 p1，只是跟随夹内新顺序挪到第 2 位
        assertEquals(listOf(2L, 1L), playerManager.state.value.queue.map { it.cid })
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        assertEquals(1, fakePlayer.startIndex)
        assertTrue(fakePlayer.isPlaying)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue stops and clears queue when folder is emptied`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1, p2), 0, "收藏夹", sourceFolderId = 7L)

        assertTrue(playerManager.syncFolderQueue(7L, emptyList(), "收藏夹"))
        // 夹被清空：按 Media3「无后继 → ended」停播并清空队列
        assertTrue(playerManager.state.value.queue.isEmpty())
        assertEquals(null, playerManager.state.value.currentTrack)
        assertEquals(-1, playerManager.state.value.currentIndex)
        assertEquals(null, playerManager.state.value.sourceFolderId)
        assertEquals(false, playerManager.state.value.isPlaying)
        assertEquals(0, fakePlayer.mediaItems.size)
        assertEquals(false, fakePlayer.isPlaying)
        runCurrent()
        assertEquals(null, fakePlayQueue.snapshot)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue keeps reverse order when folder changes`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        val p3 = Track("BV1", 3, "p3", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1, p2), 0, "收藏夹", sourceFolderId = 7L)
        playerManager.setPlayOrder(cn.debubu.tingbili.core.media.PlayOrder.REVERSE)

        assertTrue(playerManager.syncFolderQueue(7L, listOf(p1, p2, p3), "收藏夹"))
        // 收藏夹从 [p1,p2] 变成 [p1,p2,p3]；倒序播放时应是 [p3,p2,p1]
        assertEquals(listOf(3L, 2L, 1L), playerManager.state.value.queue.map { it.cid })
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        assertEquals(2, playerManager.state.value.currentIndex)
        // transport 仍按来源顺序增量插入；当前 p1（逻辑 2）镜像到 transport 下标 0
        assertEquals(listOf(1L, 2L, 3L), fakePlayer.mediaItems.map { it.mediaId?.substringAfter(':')?.toLong() })
        assertEquals(0, fakePlayer.currentMediaItemIndex)
        playerManager.release()
    }

    @Test
    fun `syncFolderQueue keeps playing item when removed from folder`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val p1 = Track("BV1", 1, "p1", "a", "", durationMs = 1000, subtitleUrl = null)
        val p2 = Track("BV1", 2, "p2", "a", "", durationMs = 1000, subtitleUrl = null)
        playerManager.play(listOf(p1, p2), 1, "收藏夹", sourceFolderId = 7L)

        assertTrue(playerManager.syncFolderQueue(7L, listOf(p1), "收藏夹"))
        assertEquals(listOf(1L, 2L), playerManager.state.value.queue.map { it.cid })
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertEquals(1, playerManager.state.value.currentIndex)
        playerManager.release()
    }

    @Test
    fun `sleep timer pauses at zero and clears`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        playerManager.startSleepTimer(60)
        assertEquals(60, playerManager.state.value.sleepRemainSec)
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(false, playerManager.state.value.isPlaying)
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        assertEquals(false, playerManager.state.value.sleepEndOfChapter)
        playerManager.release()
    }

    @Test
    fun `sleep timer cancel clears state`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        playerManager.startSleepTimer(60)
        playerManager.cancelSleepTimer()
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        advanceTimeBy(120_000)
        runCurrent()
        // 取消后不再触发暂停
        assertEquals(true, playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `sleep timer with finishChapter enters chapter tail then stops`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 3_600_000, subtitleUrl = null),
            Track("BV2", 2, "t2", "a", "", durationMs = 3_600_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        playerManager.startSleepTimer(60, finishChapter = true)
        assertEquals(60, playerManager.state.value.sleepRemainSec)
        assertEquals(true, playerManager.state.value.sleepFinishChapter)
        advanceTimeBy(61_000)
        runCurrent()
        // 到点后不暂停，转入播完即停阶段
        assertEquals(true, playerManager.state.value.isPlaying)
        assertEquals(true, playerManager.state.value.sleepEndOfChapter)
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        playerManager.next()
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(false, playerManager.state.value.isPlaying)
        assertEquals(false, playerManager.state.value.sleepEndOfChapter)
        playerManager.release()
    }

    @Test
    fun `sleep timer persists deadline and clears on fire`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        playerManager.startSleepTimer(60)
        runCurrent()
        assertEquals(60, prefs.sleepTotalSec.first())
        assertTrue(prefs.sleepDeadlineMs.first() > 0L)
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        assertEquals(0L, prefs.sleepDeadlineMs.first())
        playerManager.release()
    }

    @Test
    fun `restore resumes future deadline`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        prefs.saveSleepTimerState(testScheduler.currentTime + 50_000, 60, false)
        playerManager.restoreSleepTimer()
        runCurrent()
        assertEquals(50, playerManager.state.value.sleepRemainSec)
        assertEquals(60, playerManager.state.value.sleepTotalSec)
        playerManager.release()
    }

    @Test
    fun `restore with expired deadline pauses immediately`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        assertTrue(playerManager.state.value.isPlaying)
        advanceTimeBy(10_000)
        runCurrent()
        prefs.saveSleepTimerState(testScheduler.currentTime - 1_000, 60, false)
        playerManager.restoreSleepTimer()
        runCurrent()
        assertEquals(false, playerManager.state.value.isPlaying)
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        assertEquals(0L, prefs.sleepDeadlineMs.first())
        playerManager.release()
    }

    @Test
    fun `restore tail resumes chapter-end stop`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 3_600_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 3_600_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setSleepFinishChapter(true)
        prefs.saveSleepTailState()
        playerManager.restoreSleepTimer()
        runCurrent()
        assertEquals(true, playerManager.state.value.sleepEndOfChapter)
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        playerManager.next()
        advanceTimeBy(2000)
        runCurrent()
        assertEquals(false, playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `sleep timer setFinishChapter off mid-countdown stops at time`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        playerManager.startSleepTimer(60, finishChapter = true)
        playerManager.setSleepFinishChapter(false)
        assertEquals(false, playerManager.state.value.sleepFinishChapter)
        advanceTimeBy(61_000)
        runCurrent()
        assertEquals(false, playerManager.state.value.isPlaying)
        assertEquals(null, playerManager.state.value.sleepRemainSec)
        playerManager.release()
    }

    @Test
    fun `refreshQueue appends new episodes without interrupting`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val old = listOf(
            Track("BV1", 1, "P1", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 2, "P2", "a", "", durationMs = 1000, subtitleUrl = null),
        )
        playerManager.play(old, 0)
        runCurrent()
        val res = playerManager.refreshQueue(old + Track("BV1", 3, "P3", "a", "", durationMs = 1000, subtitleUrl = null), "书")
        assertEquals(1, res.added)
        assertEquals(0, res.removed)
        assertEquals(3, fakePlayer.mediaItems.size)
        assertEquals("BV1:3", fakePlayer.mediaItems[2].mediaId)
        assertEquals(0, playerManager.state.value.currentIndex)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `refreshQueue removes stale renames kept and holds position`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val old = listOf(
            Track("BV1", 1, "P1", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 2, "P2", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 3, "P3", "a", "", durationMs = 1000, subtitleUrl = null),
        )
        playerManager.play(old, 1)
        runCurrent()
        val new = listOf(
            Track("BV1", 1, "P1-new", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 2, "P2", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 4, "P4", "a", "", durationMs = 1000, subtitleUrl = null),
        )
        val res = playerManager.refreshQueue(new, "书")
        assertEquals(1, res.added)
        assertEquals(1, res.removed) // P3 没了（非在播，直接删）
        assertEquals(1, res.updated) // P1 改名
        assertEquals(listOf("BV1:1", "BV1:2", "BV1:4"), fakePlayer.mediaItems.map { it.mediaId })
        assertEquals(1, playerManager.state.value.currentIndex) // 还在 P2 上
        assertEquals("01 · P1-new", fakePlayer.mediaItems[0].mediaMetadata.title)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `refreshQueue keeps deleted playing episode in place`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val old = listOf(
            Track("BV1", 1, "P1", "a", "", durationMs = 1000, subtitleUrl = null),
            Track("BV1", 2, "P2", "a", "", durationMs = 1000, subtitleUrl = null),
        )
        playerManager.play(old, 0)
        runCurrent()
        // 在播的 P1 被删：保留原位（拍板语义），不计 removed
        val res = playerManager.refreshQueue(listOf(old[1]), "书")
        assertEquals(0, res.removed)
        assertEquals(listOf("BV1:1", "BV1:2"), fakePlayer.mediaItems.map { it.mediaId })
        assertEquals(0, playerManager.state.value.currentIndex)
        assertEquals("BV1", playerManager.state.value.currentTrack?.bvid)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `play does not start foreground service manually`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        // 前台服务由 Media3 在真正开始播放时拉起并 startForeground；手动提前起服务会让
        // 「起了服务但 5s 内没 startForeground」成为系统杀进程的理由（REVIEW_REPORT G-12）。
        // 这里锁住新契约：play() 不再手动 startForegroundService。
        val started = org.robolectric.Shadows.shadowOf(appContext as android.app.Application)
            .peekNextStartedService()
        assertEquals(null, started)
        playerManager.release()
    }

    @Test
    fun `step seek respects config`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        // set step to 15s via prefs
        prefs.setStep(15)
        // prepare player at position 5000
        fakePlayer.setCurrentPosition(5000L)
        fakePlayer.setDuration(100000L)
        // need queue for state
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null)), 0)
        fakePlayer.setCurrentPosition(5000L)
        playerManager.seekStep(+1)
        // 5000 + 15000 = 20000
        assertEquals(20000L, fakePlayer.seekToPos)
        playerManager.release()
    }

    @Test
    fun `sleeping callback alone marks offload active`() {
        // 不少机型只回调 sleepingForOffload、不回调 onOffloadedPlayback；
        // 且 sleeping 是瞬时的（缓冲满才为真），判定必须是粘性的，否则会误报"已回落 CPU"
        AudioPipelineMonitor.resetTrackState()
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        assertTrue(AudioPipelineMonitor.offloadEverActive.value)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        assertTrue(AudioPipelineMonitor.offloadEverActive.value)
        // 出现 CPU 解码器才撤销
        AudioPipelineMonitor.onDecoderInitialized("c2.android.aac.decoder")
        assertEquals(false, AudioPipelineMonitor.offloadEverActive.value)
        AudioPipelineMonitor.resetTrackState()
    }

    @Test
    fun `stall realigns when offload is in use`() = runTest {
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        AudioPipelineMonitor.onOffloadedPlaybackChanged(true)
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.play()
        // play() 内部 setMediaItems 会把位置重置为起点，这里再摆到 5s 作为基线
        fakePlayer.setCurrentPosition(5_000L)
        // 先跑一个 tick 建立位置基线
        now = 1_000L
        advanceTimeBy(1_000L)
        runCurrent()
        fakePlayer.seekToPos = null
        // 冻结：墙钟跳 60s，位置原地不动（tick 只跑一次，模拟冻结期间循环停摆）
        now += 60_000L
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(5_000L, fakePlayer.seekToPos)
        playerManager.release()
        AudioPipelineMonitor.resetTrackState()
    }

    @Test
    fun `stall does not realign without offload`() = runTest {
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        AudioPipelineMonitor.resetTrackState()
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.play()
        fakePlayer.setCurrentPosition(5_000L)
        now = 1_000L
        advanceTimeBy(1_000L)
        runCurrent()
        fakePlayer.seekToPos = null
        now += 60_000L
        advanceTimeBy(500L)
        runCurrent()
        // 普通模式下冻结会直接停音，不需要 seek（否则每次卡顿都白跳）
        assertEquals(null, fakePlayer.seekToPos)
        playerManager.release()
    }

    @Test
    fun `pause re-anchors position when player reports not playing`() = runTest {
        // 缓冲/offload 出声时 isPlaying 可能为假，但暂停落点必须按播放器位置落盘/显字
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.setCurrentPosition(30_000L)
        fakePlayer.pause()
        playerManager.pause()
        assertEquals(30_000L, playerManager.state.value.positionMs)
        playerManager.release()
    }

    @Test
    fun `ui visible re-anchors paused position without seeking`() = runTest {
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        var deep = 0L
        playerManager.deepSleepClock = { deep }
        AudioPipelineMonitor.resetTrackState()
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.pause()
        now = 2_000L
        playerManager.onUiVisible() // 首次只建深睡基线
        // 睡了一晚，期间停在 42s；解锁后 UI 必须按播放器位置显字
        deep += 4 * 60 * 60 * 1000L
        fakePlayer.setCurrentPosition(42_000L)
        playerManager.onUiVisible()
        assertEquals(42_000L, playerManager.state.value.positionMs)
        // 暂停态不 seek：起播本来就从播放器位置续，seek 只会制造倒带
        assertEquals(null, fakePlayer.seekToPos)
        playerManager.release()
    }

    @Test
    fun `ui visible realigns after long deep sleep while playing`() = runTest {
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        var deep = 0L
        playerManager.deepSleepClock = { deep }
        AudioPipelineMonitor.onOffloadedPlaybackChanged(true)
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.play()
        fakePlayer.setCurrentPosition(5_000L)
        now = 2_000L
        playerManager.onUiVisible() // 基线
        deep += 3 * 60 * 60 * 1000L
        AudioPipelineMonitor.onAudioUnderrun() // 断流证据：位置源可能落后于实际出声
        fakePlayer.seekToPos = null
        playerManager.onUiVisible()
        assertEquals(5_000L, fakePlayer.seekToPos)
        playerManager.release()
        AudioPipelineMonitor.resetTrackState()
    }

    @Test
    fun `ui visible reconciles chapter index changed while frozen`() = runTest {
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        playerManager.deepSleepClock = { 0L }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 600_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 600_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        // 夜间自动切到第 2 集，UI 的 transition 事件被冻结漏掉
        fakePlayer.moveTo(1)
        fakePlayer.setCurrentPosition(3_000L)
        now = 2_000L
        playerManager.onUiVisible()
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertEquals(3_000L, playerManager.state.value.positionMs)
        playerManager.release()
    }

    @Test
    fun `setSpeed updates player and prefs`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        // 默认开 offload 会钳住倍速: 先关, 再放行主 looper 让镜像同步
        prefs.setAudioOffload(false)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(playerManager.setSpeed(1.5f))
        assertEquals(1.5f, fakePlayer.capturedSpeed, 0.001f)
        assertEquals(1.5f, prefs.speed.first(), 0.001f)
        playerManager.release()
    }

    /** DSP 接管中且本机 HAL 接受变速：放行（这就是本次修正的核心，不再一刀切拒绝）。 */
    @Test
    fun `setSpeed allowed when offload engaged and hal accepts speed change`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakePlayer.halAcceptsSpeedChange = true
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(playerManager.setSpeed(1.5f))
        assertEquals(1.5f, fakePlayer.capturedSpeed, 0.001f)
        assertEquals(1.5f, playerManager.state.value.speed, 0.001f)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        AudioPipelineMonitor.resetTrackState()
        playerManager.release()
    }

    /**
     * DSP 接管中且本机 HAL 静默丢弃变速：播放器与内存态回 1.0x，调用方 Toast 提示。
     *
     * **关键**：用户偏好必须原样保留（这里预置 1.5x）。以前的实现在这里会写盘改成 1.0x，
     * 导致用户"设过的倍速莫名丢失且永不恢复"。
     */
    @Test
    fun `setSpeed blocked when offload engaged and hal drops speed change`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        fakePlayer.halAcceptsSpeedChange = false
        prefs.setSpeed(1.5f) // 用户此前的偏好
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, playerManager.setSpeed(2f))
        assertEquals(1f, fakePlayer.capturedSpeed, 0.001f)
        assertEquals(1f, playerManager.state.value.speed, 0.001f)
        assertEquals(null, playerManager.state.value.errorMessage)
        // 偏好未被改写：播到支持变速的格式时还能回到 1.5x
        assertEquals(1.5f, prefs.speed.first(), 0.001f)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
        AudioPipelineMonitor.resetTrackState()
        playerManager.release()
    }


    @Test
    fun `repeat one mode wins over loop preference`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        prefs.setLoopAfterListEnd(false)
        playerManager.setPlaybackMode(PlaybackMode.REPEAT_ONE)
        assertEquals(Player.REPEAT_MODE_ONE, fakePlayer.repeatMode)
        assertEquals(PlaybackMode.REPEAT_ONE, playerManager.state.value.playbackMode)
        assertEquals(Player.REPEAT_MODE_ONE, playerManager.state.value.repeatMode)
        playerManager.release()
    }

    /** 设置页只写偏好，必须经 PlayerManager 订阅后下发，否则「播完停止」却还在循环。 */
    @Test
    fun `loop preference change reaches transport in sequential mode`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        listOf(false to Player.REPEAT_MODE_OFF, true to Player.REPEAT_MODE_ALL).forEach { (loop, transportMode) ->
            prefs.setLoopAfterListEnd(loop)
            runCurrent()
            assertEquals(transportMode, fakePlayer.repeatMode)
            assertEquals(transportMode, playerManager.state.value.repeatMode)
        }
        playerManager.release()
    }

    /** 单曲循环与随机互斥：切过去时随机必须关掉，状态与进程级单例同步。 */
    @Test
    fun `repeat one mode disables shuffle`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.setPlaybackMode(PlaybackMode.SHUFFLE)
        runCurrent()
        assertEquals(true, playerManager.state.value.shuffleEnabled)
        playerManager.setPlaybackMode(PlaybackMode.REPEAT_ONE)
        runCurrent()
        assertFalse(playerManager.state.value.shuffleEnabled)
        assertFalse(AudioPipelineMonitor.shuffleEnabled.value)
        playerManager.release()
    }

    /**
     * 纯随机需要「永远有下一首」，优先级高于全局循环开关：即使关掉循环，transport 仍是 ALL。
     * 设置页脚注明示「纯随机下该开关不生效」，不再置灰。
     */
    @Test
    fun `pure random ignores loop preference`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "p1", "a", "", durationMs = 10_000, subtitleUrl = null),
            Track("BV1", 2, "p2", "a", "", durationMs = 10_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        prefs.setLoopAfterListEnd(false)
        prefs.setRandomPlayMode(cn.debubu.tingbili.core.data.model.RandomPlayMode.PURE_RANDOM)
        playerManager.setPlaybackMode(PlaybackMode.SHUFFLE)
        runCurrent()
        assertEquals(Player.REPEAT_MODE_ALL, fakePlayer.repeatMode)
        assertEquals(true, AudioPipelineMonitor.shuffleEnabled.value)
        playerManager.release()
    }

    @Test
    fun `history throttle saves after 10s`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }

        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10000, subtitleUrl = null))
        fakePlayer.setCurrentPosition(12345L)
        playerManager.play(tracks, 0)
        // fakePlayer.isPlaying true after play
        fakePlayer.setCurrentPosition(12345L)
        // 节流 10s：推进 9s 不写，满 10s 写一次（全 App 1Hz 根因治理）
        advanceTimeBy(9_000L)
        assertTrue(fakeHistory.saved.isEmpty())
        advanceTimeBy(1_100L)
        assertTrue(fakeHistory.saved.isNotEmpty())
        assertEquals("BV1", fakeHistory.saved.first().bvid)
        assertEquals(12345L, fakeHistory.saved.first().positionMs)
        playerManager.release()
    }

    @Test
    fun `pause flushes history immediately`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }

        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10000, subtitleUrl = null))
        fakePlayer.setCurrentPosition(5000L)
        playerManager.play(tracks, 0)
        runCurrent()
        fakeHistory.saved.clear()
        fakePlayer.setCurrentPosition(5000L)
        playerManager.pause()
        runCurrent()
        // 暂停即时刷：不等 10s 节流，直接落盘
        assertTrue(fakeHistory.saved.isNotEmpty())
        assertEquals(5000L, fakeHistory.saved.first().positionMs)
        playerManager.release()
    }

    @Test
    fun `track transition flushes history immediately`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 10000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 10000, subtitleUrl = null),
        )
        fakePlayer.setCurrentPosition(1000L)
        playerManager.play(tracks, 0)
        runCurrent()
        fakeHistory.saved.clear()
        // 切到第 2 集：不等 10s 节流，transition 当场落盘
        fakePlayer.setCurrentPosition(2000L)
        fakePlayer.moveTo(1)
        fakePlayer.storedListener?.onMediaItemTransition(null, Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
        runCurrent()
        val saved = fakeHistory.saved
        assertTrue(saved.isNotEmpty())
        assertEquals(2L, saved.last().cid)
        assertEquals(2000L, saved.last().positionMs)
        // 同一 BV 换分 P 只更新同一条历史，不再新增行
        assertEquals(1, fakeHistory.getAll().size)
        playerManager.release()
    }

    @Test
    fun `restore restores queue and position from prefs`() = runTest {
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "cover1", durationMs = 10000, subtitleUrl = null),
            Track("BV2", 2, "t2", "a", "cover2", durationMs = 20000, subtitleUrl = null)
        )
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(
            tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(tracks),
            currentIndex = 1,
        )
        prefs.setLastPosition(5500L)
        playerManager.restoreLastPlayback()
        assertEquals(2, playerManager.state.value.queue.size)
        assertEquals(1, playerManager.state.value.currentIndex)
        assertEquals("BV2", playerManager.state.value.currentTrack?.bvid)
        assertEquals(5500L, playerManager.state.value.positionMs)
        assertEquals("cover2", playerManager.state.value.currentTrack?.cover)
        assertEquals(false, playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `restore with empty queue keeps empty state`() = runTest {
        // no set, prefs empty
        playerManager.restoreLastPlayback()
        assertTrue(playerManager.state.value.queue.isEmpty())
        assertEquals(-1, playerManager.state.value.currentIndex)
        assertEquals(null, playerManager.state.value.currentTrack)
        playerManager.release()
    }

    @Test
    fun `play persists queue for restore`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 1000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        runCurrent()
        // Room snapshot should contain queue
        val snap = fakePlayQueue.snapshot
        val decoded = cn.debubu.tingbili.core.data.db.PlayQueueJson.decode(snap!!.tracksJson)
        assertEquals(1, decoded.size)
        assertEquals("BV1", decoded.first().bvid)
        assertEquals(0, snap.currentIndex)
        playerManager.release()
    }

    @Test
    fun `seek persists position`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        runCurrent()
        playerManager.seekTo(4200L)
        runCurrent()
        assertEquals(4200L, prefs.lastPositionMs.first())
        playerManager.release()
    }

    @Test
    fun `playing false during buffering keeps loading until ready`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 10000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        runCurrent()
        // seek 落点重新拉数据：BUFFERING 置加载，ExoPlayer 的 isPlaying 同时为假
        fakePlayer.pause()
        fakePlayer.storedListener?.onPlaybackStateChanged(Player.STATE_BUFFERING)
        assertTrue(playerManager.state.value.isLoading)
        fakePlayer.storedListener?.onIsPlayingChanged(false)
        // 旧逻辑这里无条件清 isLoading，与 BUFFERING 回调竞态把转圈闪没
        assertTrue(playerManager.state.value.isLoading)
        assertEquals(false, playerManager.state.value.isPlaying)
        // READY 后恢复出声：加载态收敛
        fakePlayer.play()
        fakePlayer.storedListener?.onPlaybackStateChanged(Player.STATE_READY)
        fakePlayer.storedListener?.onIsPlayingChanged(true)
        assertEquals(false, playerManager.state.value.isLoading)
        assertEquals(true, playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `play sets loading and custom cache key`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV99", 123, "t", "a", "", durationMs = 10000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        runCurrent()
        // loading should be false after success
        assertEquals(false, playerManager.state.value.isLoading)
        assertEquals(true, playerManager.state.value.isPlaying)
        // customCacheKey = bvid:cid:quality：URL 过期仍能命中，但换音质必须换键（编码不同）
        assertEquals("BV99:123:30232", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)
        assertEquals("BV99:123", fakePlayer.mediaItems.first().mediaId)
        playerManager.release()
    }

    @Test
    fun `play starts without resolving urls upfront`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        // 67 P 的 BV 也不该在起播前批量解析直链（否则瞬间打 67 次 playurl 触发风控）
        val tracks = (1..5).map { Track("BV1", it.toLong(), "t$it", "a", "", durationMs = 1000, subtitleUrl = null) }
        playerManager.play(tracks, 0)
        runCurrent()
        assertEquals(5, fakePlayer.mediaItems.size)
        assertEquals(0, fakeResolvers.resolveCalls)
        assertEquals(true, playerManager.state.value.isPlaying)
        assertEquals(null, playerManager.state.value.errorMessage)
        assertTrue(PlayUrlPipeline.isLazyUri(fakePlayer.mediaItems.first().localConfiguration!!.uri))
        playerManager.release()
    }

    @Test
    fun `play failure while old track playing restores old track and resumes`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BVOLD", 1, "old", "a", "", durationMs = 100_000, subtitleUrl = null)), 0)
        runCurrent()
        fakePlayer.play()
        fakePlayer.setCurrentPosition(30_000L)
        runCurrent()

        // 新曲目装载失败：不能留下「新标题 + 旧声音」
        fakePlayer.failSetMediaItems = true
        playerManager.play(listOf(Track("BVNEW", 2, "new", "a", "", durationMs = 10_000, subtitleUrl = null)), 0)
        runCurrent()

        val state = playerManager.state.value
        assertEquals("BVOLD", state.currentTrack?.bvid)
        assertEquals(100_000L, state.durationMs)
        assertEquals(false, state.isLoading)
        assertTrue(state.errorMessage != null)
        // 旧声音恢复，transport 队列未被新曲目污染
        assertTrue(fakePlayer.isPlaying)
        assertEquals("BVOLD:1", fakePlayer.mediaItems.first().mediaId)
        playerManager.release()
    }

    @Test
    fun `url expiry 403 triggers retry with lazy item`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 10000, subtitleUrl = null)), 0)
        runCurrent()
        val before = fakePlayer.mediaItems.first()
        assertEquals(0, fakePlayer.replaceCalls)
        // simulate 403 error from ExoPlayer
        val error = androidx.media3.common.PlaybackException("403", null, androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS)
        fakePlayer.storedListener?.onPlayerError(error)
        // allow retry delay 1s
        advanceTimeBy(1100L)
        runCurrent()
        // 换回同一个惰性 item 再 prepare：DataSource 打开时会重新解析直链
        assertEquals(1, fakePlayer.replaceCalls)
        assertEquals("BV1:1:30232", fakePlayer.mediaItems.first().localConfiguration?.customCacheKey)
        assertTrue(PlayUrlPipeline.isLazyUri(fakePlayer.mediaItems.first().localConfiguration!!.uri))
        assertEquals(before.mediaId, fakePlayer.mediaItems.first().mediaId)
        playerManager.release()
    }

    @Test
    fun `network restore auto retries connectivity playback error`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 100_000, subtitleUrl = null))
        fakeNetwork.setOnline(false)
        runCurrent()
        playerManager.play(tracks, 0)
        runCurrent()
        assertEquals(null, playerManager.state.value.errorMessage)
        // 深夜断网：直链超时，播放器经两次退避重试仍失败，转 fatal（带断网 cause）
        val cause = java.io.IOException(
            "$CONNECTIVITY_MARK，请检查网络后重试",
            java.net.UnknownHostException("dns"),
        )
        val error = androidx.media3.common.PlaybackException(
            "Source error",
            cause,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        )
        fakePlayer.storedListener?.onPlayerError(error)
        advanceTimeBy(1100L)
        runCurrent()
        fakePlayer.storedListener?.onPlayerError(error)
        advanceTimeBy(2100L)
        runCurrent()
        fakePlayer.storedListener?.onPlayerError(error)
        runCurrent()
        assertTrue(playerManager.state.value.errorMessage?.contains(CONNECTIVITY_MARK) == true)
        val base = fakePlayer.playCalls
        // 网络恢复 → 自动 playAt 同一入口（transport.play 被多调一次），从头播本集并清掉旧错；手动未介入
        fakeNetwork.setOnline(true)
        runCurrent()
        assertTrue(fakePlayer.playCalls > base)
        assertEquals(null, playerManager.state.value.errorMessage)
        playerManager.release()
    }

    @Test
    fun `network restore ignores non-connectivity errors`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 100_000, subtitleUrl = null))
        fakeNetwork.setOnline(false)
        runCurrent()
        playerManager.play(tracks, 0)
        runCurrent()
        // 解码器挂了：网络恢复也修不好，不该自动重试
        val error = androidx.media3.common.PlaybackException(
            "Decoder failed",
            null,
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        )
        fakePlayer.storedListener?.onPlayerError(error)
        runCurrent()
        assertTrue(playerManager.state.value.errorMessage != null)
        val base = fakePlayer.playCalls
        fakeNetwork.setOnline(true)
        runCurrent()
        assertEquals(base, fakePlayer.playCalls)
        assertTrue(playerManager.state.value.errorMessage != null)
        playerManager.release()
    }

    @Test
    fun `network restore stops after max attempts`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 100_000, subtitleUrl = null))
        fakeNetwork.setOnline(false)
        runCurrent()
        playerManager.play(tracks, 0)
        runCurrent()
        val base = fakePlayer.playCalls
        // 每次恢复都重试、每次都失败：3 次后停手，等用户手动（Phase 3 弹窗接管）。
        // 用"不可 handler 重试但认断网"的错误直达 fatal，专注计数逻辑本身。
        repeat(3) { round ->
            val cause = java.io.IOException(
                "$CONNECTIVITY_MARK，请检查网络后重试",
                java.net.UnknownHostException("dns"),
            )
            fakePlayer.storedListener?.onPlayerError(
                androidx.media3.common.PlaybackException(
                    "Source error",
                    cause,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
                ),
            )
            runCurrent()
            fakeNetwork.setOnline(true)
            runCurrent()
            assertEquals(base + round + 1, fakePlayer.playCalls)
            fakeNetwork.setOnline(false)
            runCurrent()
            // 冷却 30s：拨虚拟时钟，避免冷却门控干扰计数断言
            advanceTimeBy(31_000L)
        }
        // 第 4 次恢复不再自动播
        val cause = java.io.IOException(
            "$CONNECTIVITY_MARK，请检查网络后重试",
            java.net.UnknownHostException("dns"),
        )
        fakePlayer.storedListener?.onPlayerError(
            androidx.media3.common.PlaybackException(
                "Source error",
                cause,
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            ),
        )
        runCurrent()
        fakeNetwork.setOnline(true)
        runCurrent()
        assertEquals(base + 3, fakePlayer.playCalls)
        assertTrue(playerManager.state.value.errorMessage != null)
        // 停手即升级：UI 据此把错误升级为阻塞弹窗
        assertTrue(playerManager.state.value.autoRetryExhausted)
        playerManager.release()
    }

    @Test
    fun `dismiss clears error and suppresses auto retry until next error`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t", "a", "", durationMs = 100_000, subtitleUrl = null))
        fakeNetwork.setOnline(false)
        runCurrent()
        playerManager.play(tracks, 0)
        runCurrent()
        val base = fakePlayer.playCalls
        fun connectivityError() = androidx.media3.common.PlaybackException(
            "Source error",
            java.io.IOException(
                "$CONNECTIVITY_MARK，请检查网络后重试",
                java.net.UnknownHostException("dns"),
            ),
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
        )
        // 第一次失败 → 用户点"知道了"：关框，恢复网络也不打扰
        fakePlayer.storedListener?.onPlayerError(connectivityError())
        runCurrent()
        assertTrue(playerManager.state.value.errorMessage != null)
        playerManager.dismissPlaybackError()
        assertEquals(null, playerManager.state.value.errorMessage)
        fakeNetwork.setOnline(true)
        runCurrent()
        assertEquals(base, fakePlayer.playCalls)
        // 新错误来了重起一轮：恢复后照常自动重试
        fakeNetwork.setOnline(false)
        runCurrent()
        fakePlayer.storedListener?.onPlayerError(connectivityError())
        runCurrent()
        fakeNetwork.setOnline(true)
        runCurrent()
        assertEquals(base + 1, fakePlayer.playCalls)
        assertEquals(null, playerManager.state.value.errorMessage)
        playerManager.release()
    }

    @Test
    fun `playOrResume same track while playing does not rebuild`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 100_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 100_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        val itemsAfterPlay = fakePlayer.mediaItems.size
        assertTrue(playerManager.state.value.isPlaying)
        // 同集正在播：只返回 true，不重建、不归零
        val same = playerManager.playOrResume(tracks, 0)
        assertTrue(same)
        assertEquals(itemsAfterPlay, fakePlayer.mediaItems.size)
        assertTrue(playerManager.state.value.isPlaying)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }

    @Test
    fun `playOrResume same track while paused resumes`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(Track("BV1", 1, "t1", "a", "", durationMs = 100_000, subtitleUrl = null))
        playerManager.play(tracks, 0)
        playerManager.pause()
        assertFalse(playerManager.state.value.isPlaying)
        val playCallsBefore = fakePlayer.playCalls
        val same = playerManager.playOrResume(tracks, 0)
        assertTrue(same)
        assertTrue(playerManager.state.value.isPlaying)
        assertTrue(fakePlayer.playCalls > playCallsBefore)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }

    @Test
    fun `tick rollback emits diagnostic notice with throttle`() = runTest {
        // 诊断用（扫光回退取证）：热路径回拨必须上报且状态照常透传，提示条 10s 节流、计数照累
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.play()
        fakePlayer.setCurrentPosition(10_000L)
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(10_000L, playerManager.state.value.positionMs)
        // 走真事件把抑制窗口清零（停播事件 → grace=0，公开行为）：
        // 之后 tick 的回拨判定不再受 play 尾部异步赋值的时序影响，完全确定
        fakePlayer.storedListener?.onIsPlayingChanged(false)
        runCurrent()
        now = 5_000L
        val seen = mutableListOf<PositionRollback>()
        val job = backgroundScope.launch { playerManager.rollbackNotices.collect { seen += it } }
        runCurrent()
        // 回拨 300ms：上报 + 状态照常透传（诊断不改行为）
        fakePlayer.setCurrentPosition(9_700L)
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(9_700L, playerManager.state.value.positionMs)
        assertEquals(1, seen.size)
        assertEquals(300L, seen[0].gapMs)
        assertEquals(1L, seen[0].count)
        // 节流窗内再回拨：计数涨但不提示
        fakePlayer.setCurrentPosition(9_400L)
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(1, seen.size)
        // 节流窗外再回拨：提示第 3 次（第 2 次只计了数）
        now += 11_000L
        fakePlayer.setCurrentPosition(9_100L)
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(2, seen.size)
        assertEquals(300L, seen[1].gapMs)
        assertEquals(3L, seen[1].count)
        job.cancel()
        playerManager.release()
    }

    @Test
    fun `tick rollback ignores user seek scale jumps`() = runTest {
        // 2s 级回拨一定是真 seek/回卷，不是音频时钟修正：不上报、不打扰用户
        playerManager.testScope = this
        var now = 0L
        playerManager.clock = { now }
        playerManager.play(listOf(Track("BV1", 1, "t", "a", "", durationMs = 600_000, subtitleUrl = null)), 0)
        fakePlayer.play()
        fakePlayer.setCurrentPosition(30_000L)
        advanceTimeBy(600L)
        runCurrent()
        fakePlayer.storedListener?.onIsPlayingChanged(false)
        runCurrent()
        now = 5_000L
        val seen = mutableListOf<PositionRollback>()
        val job = backgroundScope.launch { playerManager.rollbackNotices.collect { seen += it } }
        runCurrent()
        fakePlayer.setCurrentPosition(10_000L)
        advanceTimeBy(600L)
        runCurrent()
        assertEquals(10_000L, playerManager.state.value.positionMs)
        assertEquals(0, seen.size)
        job.cancel()
        playerManager.release()
    }

    @Test
    fun `playOrResume different track plays new`() = runTest {
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 100_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 100_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 0)
        assertEquals(1L, playerManager.state.value.currentTrack?.cid)
        val same = playerManager.playOrResume(tracks, 1)
        assertFalse(same)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `playOrResume same track different folder source switches queue paused keeps position`() = runTest {
        // 复现：BV 队列暂停在某集时，从夹页点同一集「继续播放」应切到夹队列而非吞成原队列续播；
        // 且队列内进度保留（不被夹历史行的旧位置回拨），模式按夹历史行恢复（随机）
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val tracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 100_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 100_000, subtitleUrl = null),
        )
        playerManager.play(tracks, 1)
        playerManager.pause()
        assertFalse(playerManager.state.value.isPlaying)
        // 假装已播到 31s：内存态与 transport 同步对表
        fakePlayer.setCurrentPosition(31_000L)
        playerManager.seekTo(31_000L)
        assertEquals(31_000L, playerManager.state.value.positionMs)
        // 夹历史行记着同一集在 201s 且为随机模式——切过去应按夹模式起播，但位置保留 31s
        fakeHistory.put(
            HistoryEntity(
                bvid = "BV1", cid = 2, positionMs = 201_000, updatedAt = 1L,
                sourceType = HistoryEntity.SOURCE_FOLDER, sourceId = "7",
                playbackMode = PlaybackMode.SHUFFLE.code,
            )
        )
        val callsBefore = fakePlayer.setMediaItemsCalls
        val same = playerManager.playOrResume(tracks, 1, sourceTitle = "测试收藏夹", sourceFolderId = 7L)
        assertFalse(same)
        assertTrue(fakePlayer.setMediaItemsCalls > callsBefore)
        assertEquals(7L, playerManager.state.value.sourceFolderId)
        assertEquals(PlaybackMode.SHUFFLE, playerManager.state.value.playbackMode)
        assertEquals(31_000L, playerManager.state.value.positionMs)
        assertTrue(playerManager.state.value.isPlaying)
        playerManager.release()
    }

    @Test
    fun `playOrResume same track different BV source switches queue while playing`() = runTest {
        // 正在播同一集但从另一个 BV 入口点进来：来源不同也必须换队列（队列内容不同），
        // 模式/位置按新列表自己的历史行恢复，不走显式保进度分支
        playerManager.testScope = this
        playerManager.clock = { testScheduler.currentTime }
        val bvTracks = listOf(
            Track("BV1", 1, "t1", "a", "", durationMs = 100_000, subtitleUrl = null),
            Track("BV1", 2, "t2", "a", "", durationMs = 100_000, subtitleUrl = null),
        )
        playerManager.play(bvTracks, 1, sourceTitle = "BV标题", sourceFolderId = 7L)
        assertTrue(playerManager.state.value.isPlaying)
        val callsBefore = fakePlayer.setMediaItemsCalls
        val same = playerManager.playOrResume(bvTracks, 1)
        assertFalse(same)
        assertTrue(fakePlayer.setMediaItemsCalls > callsBefore)
        assertEquals(null, playerManager.state.value.sourceFolderId)
        assertEquals(2L, playerManager.state.value.currentTrack?.cid)
        playerManager.release()
    }
}
