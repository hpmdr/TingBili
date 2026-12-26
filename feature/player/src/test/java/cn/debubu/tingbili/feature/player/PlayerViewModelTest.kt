package cn.debubu.tingbili.feature.player

import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.BvFavoritePageEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.AddTracksResult
import cn.debubu.tingbili.core.data.model.BvFavoriteSnapshot
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.media.AudioPipelineMonitor
import cn.debubu.tingbili.core.media.PlayerHandle
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.data.bilibili.BiliApi
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.SubtitleCache
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.core.data.network.NetworkMonitor
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.SearchDto
import cn.debubu.tingbili.data.bilibili.dto.RelatedDto
import cn.debubu.tingbili.data.bilibili.dto.SubtitleData
import cn.debubu.tingbili.data.bilibili.dto.SubtitleDto
import cn.debubu.tingbili.data.bilibili.dto.SubtitleInfo
import cn.debubu.tingbili.data.bilibili.dto.SubtitleItem
import cn.debubu.tingbili.data.bilibili.dto.ViewDto
import cn.debubu.tingbili.data.bilibili.dto.PlayUrlDto
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.ResponseBody.Companion.toResponseBody
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PlayerViewModelTest {

    @get:Rule
    val instantTask = InstantTaskExecutorRule()

    private val dispatcher = StandardTestDispatcher()

    /** 字幕接口巨慢（10s）：复现“打开播放页闪一下未播放”的窗口 */
    class SlowSubtitleApi : BiliApi {
        var subtitleCalls = 0
        override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto = SearchDto()
        override suspend fun view(bvid: String): ViewDto = ViewDto()
            override suspend fun related(bvid: String): RelatedDto = RelatedDto()
        override suspend fun playUrl(bvid: String, cid: Long, fnval: Int, qn: Int?, guest: Boolean): PlayUrlDto = PlayUrlDto(code = 0)
        override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto {
            subtitleCalls++
            delay(10_000)
            return SubtitleDto()
        }
        override suspend fun favFoldersAll(upMid: Long): cn.debubu.tingbili.data.bilibili.dto.FavFolderDto = cn.debubu.tingbili.data.bilibili.dto.FavFolderDto()
        override suspend fun favMedias(mediaId: Long, pn: Int, ps: Int, keyword: String, order: String, type: Int, tid: Int, platform: String): cn.debubu.tingbili.data.bilibili.dto.FavDetailDto = cn.debubu.tingbili.data.bilibili.dto.FavDetailDto()
        override suspend fun toview(pn: Int, ps: Int): cn.debubu.tingbili.data.bilibili.dto.ToviewDto = cn.debubu.tingbili.data.bilibili.dto.ToviewDto()
        override suspend fun historyCursor(type: String, ps: Int, max: Long, viewAt: Long): cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto = cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto()
    }

    class FakePlayerHandle(
        /** true=模拟 HAL 接受 offload 变速；false=静默丢弃（回读仍是 1.0x）。 */
        private val acceptsSpeedChange: Boolean = false,
    ) : PlayerHandle {
        var speed = 1f
        override val currentPlaybackSpeed: Float
            get() = if (acceptsSpeedChange) speed else 1f
        override var repeatMode: Int = Player.REPEAT_MODE_OFF
        override val currentMediaItemIndex: Int get() = 0
        override val currentPosition: Long get() = 0L
        override val duration: Long get() = 0L
        override val isPlaying: Boolean get() = false
        override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {}
        override fun replaceMediaItem(index: Int, item: MediaItem) {}
        override fun addMediaItem(index: Int, item: MediaItem) {}
        override fun removeMediaItem(index: Int) {}
        override fun prepare() {}
        override fun play() {}
        override fun pause() {}
        override fun seekTo(positionMs: Long) {}
        override fun setPlaybackSpeed(speed: Float) { this.speed = speed }
        override fun addListener(listener: Player.Listener) {}
        override fun release() {}
    }

    class FakeAudioQualityRecordDao : cn.debubu.tingbili.core.data.db.AudioQualityRecordDao {
        val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>()
        override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity? =
            map[key]
        override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity> =
            map.values.toList()
        override suspend fun putAll(rows: List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>) {
            rows.forEach { map[it.key] = it }
        }
        override suspend fun pruneOverflow(keep: Int) {
            map.values.sortedByDescending { it.updatedAt }.drop(keep).map { it.key }
                .forEach { map.remove(it) }
        }
        override suspend fun clear() {
            map.clear()
        }
    }

    class FakePlayUrlCacheDao : cn.debubu.tingbili.core.data.db.PlayUrlCacheDao {
        val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>()
        override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity? = map[key]
        override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity> = map.values.toList()
        override suspend fun putAll(rows: List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>) {
            rows.forEach { map[it.key] = it }
        }
        override suspend fun pruneExpired(cutoffMs: Long) {
            map.entries.removeIf { it.value.fetchedAtMs < cutoffMs }
        }
        override suspend fun delete(key: String) { map.remove(key) }
        override suspend fun pruneOverflow(keep: Int) {
            map.values.sortedByDescending { it.fetchedAtMs }.drop(keep).map { it.key }.forEach { map.remove(it) }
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

    class FakeFavoritesRepository : FavoritesRepository {
        override fun observeFolderSummaries(): Flow<List<FavoriteFolderSummary>> = flowOf(emptyList())
        override fun observeFolders(): Flow<List<FavoriteFolderEntity>> = flowOf(emptyList())
        override fun observeFolder(id: Long): Flow<FavoriteFolderEntity?> = flowOf(null)
        override suspend fun getFolder(id: Long): FavoriteFolderEntity? = null
        override fun observeTracks(folderId: Long): Flow<List<FavoriteTrackEntity>> = flowOf(emptyList())
        override suspend fun getTracks(folderId: Long): List<FavoriteTrackEntity> = emptyList()
        override fun observeBvFavorites(): Flow<List<BvFavoriteEntity>> = flowOf(emptyList())
        override fun observeBvFavorite(bvid: String): Flow<BvFavoriteEntity?> = flowOf(null)
        override fun observeBvPages(bvid: String): Flow<List<BvFavoritePageEntity>> = flowOf(emptyList())
        override fun observeFolderIdsContaining(bvid: String, cid: Long): Flow<Set<Long>> = flowOf(emptySet())
        override fun observeTrackInFolder(folderId: Long, bvid: String, cid: Long): Flow<Boolean> = flowOf(false)
        override fun observeIsBvFavorited(bvid: String): Flow<Boolean> = flowOf(false)
        override suspend fun ensureDefaultFolder(): Long = 1L
        override suspend fun createFolder(name: String): Long = 2L
        override suspend fun renameFolder(id: Long, name: String) {}
        override suspend fun deleteFolder(id: Long): Boolean = true
        override suspend fun reorderFolders(orderedIds: List<Long>) {}
        override suspend fun reorderUnified(orderedKeys: List<FavoriteEntryKey>) {}
        override suspend fun addTracksToFolders(
            folderIds: Set<Long>,
            tracks: List<Track>,
        ): AddTracksResult = AddTracksResult(tracks.size, 0)
        override suspend fun removeTrack(folderId: Long, bvid: String, cid: Long) {}
        override suspend fun toggleDefaultTrack(track: Track): Boolean = true
        override suspend fun toggleTrackInFolder(folderId: Long, track: Track): Boolean = true
        override suspend fun addBvFavorite(snapshot: BvFavoriteSnapshot) {}
        override suspend fun removeBvFavorite(bvid: String) {}
        override suspend fun refreshBvFavorite(snapshot: BvFavoriteSnapshot) {}
        override suspend fun hasAnyFavorite(): Boolean = false
    }

    class FakeNetworkMonitor(initial: Boolean = true) : NetworkMonitor {
        private val _online = MutableStateFlow(initial)
        override val isOnline: StateFlow<Boolean> = _online.asStateFlow()
        fun setOnline(v: Boolean) { _online.value = v }
    }

    class FakeHistoryDao : HistoryDao {
        override suspend fun insertAll(rows: List<HistoryEntity>) {}
        override suspend fun save(e: HistoryEntity) {}
        override suspend fun getSource(sourceType: Int, sourceId: String): HistoryEntity? = null
        override suspend fun getLatestForTrack(bvid: String, cid: Long): HistoryEntity? = null
        override suspend fun getAll(): List<HistoryEntity> = emptyList()
        override fun observeAll(): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeTotalListenMs(): Flow<Long> = flowOf(0L)
        override fun observeByBvid(bvid: String): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeByBvids(bvids: List<String>): Flow<List<HistoryEntity>> = flowOf(emptyList())
        override fun observeTodayCount(todayStart: Long): Flow<Int> = flowOf(0)
        override suspend fun deleteSource(sourceType: Int, sourceId: String) {}
        override suspend fun clearAll() {}
    }

    class FakeAuthStore(var session: BiliSession? = null) : AuthStore {
        override fun load(): BiliSession? = session
        override fun save(session: BiliSession?) { this.session = session }
    }

    private lateinit var api: SlowSubtitleApi
    private lateinit var repo: BiliRepository
    private lateinit var player: PlayerManager
    private lateinit var fakePlayQueue: FakePlayQueueDao
    private lateinit var prefs: PreferencesRepository
    private lateinit var authStore: FakeAuthStore
    private lateinit var auth: AuthRepository
    private val testJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        api = SlowSubtitleApi()
        repo = BiliRepository(api)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        prefs = PreferencesRepository(
            androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                produceFile = { context.preferencesDataStoreFile("player_test_prefs") }
            )
        )
        val resolvers = cn.debubu.tingbili.data.bilibili.BiliMediaResolvers(repo, prefs)
        fakePlayQueue = FakePlayQueueDao()
        player = PlayerManager(FakePlayerHandle(), FakeHistoryDao(), prefs, resolvers, resolvers, resolvers, FakePlayUrlCacheDao(), FakeAudioQualityRecordDao(), fakePlayQueue, context)
        authStore = FakeAuthStore()
        auth = AuthRepository(testJson, authStore)
    }

    /** 登录态在 AuthRepository 构造时从 store 快照：先设 session 再建 auth */
    private fun loginAndRebuildAuth() {
        authStore.session = BiliSession(sessdata = "s", biliJct = "j", uid = 1L)
        auth = AuthRepository(testJson, authStore)
    }

    private fun demoTrack() = Track(
        bvid = "BV1xx", cid = 1001, title = "P1 · 测试", author = "up",
        cover = "", durationMs = 60_000, subtitleUrl = null,
        pageCount = 1, videoTitle = "测试书", pageIndex = 1
    )

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `uiState shows track without waiting for slow subtitles`() = runTest(dispatcher) {
        loginAndRebuildAuth()
        val track = demoTrack()
        // 用“冷启动恢复” seeding 当前曲目：只跑有限任务，不启动无限轮询，
        // runTest 收尾不会卡死（见 CONVENTIONS 坑 1）。
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        // 恢复与预热都是挂起等真线程 IO，直接调、等它完事，不确定性到此为止
        player.restoreLastPlayback()
        prefs.stepSec.first()
        assertEquals("BV1xx", player.state.value.currentTrack?.bvid)
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            advanceTimeBy(100) // 字幕 delay(10s) 还没回来
            val s = vm.uiState.value
            // 回归断言：没修之前这里 track=null，顶栏闪“未播放”
            assertEquals("BV1xx", s.track?.bvid)
            assertEquals("测试书", playerHeaderTitle(s.track))
            assertEquals(SubtitleLoadState.Loading, s.subtitleLoadState)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `logged out shows NoAuth without network`() = runTest(dispatcher) {
        val track = demoTrack()
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        prefs.stepSec.first()
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            advanceTimeBy(100)
            val s = vm.uiState.value
            assertEquals("BV1xx", s.track?.bvid)
            assertEquals(SubtitleLoadState.NoAuth, s.subtitleLoadState)
            assertEquals(0, api.subtitleCalls)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `subtitle error then retry recovers`() = runTest(dispatcher) {
        loginAndRebuildAuth()
        val failingApi = object : BiliApi {
            var calls = 0
            var fail = true
            override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto = SearchDto()
            override suspend fun view(bvid: String): ViewDto = ViewDto()
            override suspend fun related(bvid: String): RelatedDto = RelatedDto()
            override suspend fun playUrl(bvid: String, cid: Long, fnval: Int, qn: Int?, guest: Boolean): PlayUrlDto = PlayUrlDto(code = 0)
            override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto {
                calls++
                if (fail) throw RuntimeException("cdn 抽风")
                return SubtitleDto()
            }
            override suspend fun favFoldersAll(upMid: Long): cn.debubu.tingbili.data.bilibili.dto.FavFolderDto = cn.debubu.tingbili.data.bilibili.dto.FavFolderDto()
            override suspend fun favMedias(mediaId: Long, pn: Int, ps: Int, keyword: String, order: String, type: Int, tid: Int, platform: String): cn.debubu.tingbili.data.bilibili.dto.FavDetailDto = cn.debubu.tingbili.data.bilibili.dto.FavDetailDto()
            override suspend fun toview(pn: Int, ps: Int): cn.debubu.tingbili.data.bilibili.dto.ToviewDto = cn.debubu.tingbili.data.bilibili.dto.ToviewDto()
            override suspend fun historyCursor(type: String, ps: Int, max: Long, viewAt: Long): cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto = cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto()
            fun callCount() = calls
        }
        val cache = SubtitleCache(BiliRepository(failingApi), FakeSubtitleDiskDao())
        val track = demoTrack()
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        prefs.stepSec.first()
        val vm = PlayerViewModel(player, cache, auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            advanceTimeBy(100)
            assertEquals(SubtitleLoadState.Error, vm.uiState.value.subtitleLoadState)
            failingApi.fail = false
            vm.retrySubtitles()
            runCurrent()
            advanceTimeBy(100)
            assertEquals(SubtitleLoadState.Empty, vm.uiState.value.subtitleLoadState)
            assertEquals(2, failingApi.callCount())
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `network restore retries failed subtitles`() = runTest(dispatcher) {
        loginAndRebuildAuth()
        val failingApi = object : BiliApi {
            var calls = 0
            var fail = true
            override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto = SearchDto()
            override suspend fun view(bvid: String): ViewDto = ViewDto()
            override suspend fun related(bvid: String): RelatedDto = RelatedDto()
            override suspend fun playUrl(bvid: String, cid: Long, fnval: Int, qn: Int?, guest: Boolean): PlayUrlDto = PlayUrlDto(code = 0)
            override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto {
                calls++
                if (fail) throw java.net.UnknownHostException("dns down")
                return SubtitleDto()
            }
            override suspend fun favFoldersAll(upMid: Long): cn.debubu.tingbili.data.bilibili.dto.FavFolderDto = cn.debubu.tingbili.data.bilibili.dto.FavFolderDto()
            override suspend fun favMedias(mediaId: Long, pn: Int, ps: Int, keyword: String, order: String, type: Int, tid: Int, platform: String): cn.debubu.tingbili.data.bilibili.dto.FavDetailDto = cn.debubu.tingbili.data.bilibili.dto.FavDetailDto()
            override suspend fun toview(pn: Int, ps: Int): cn.debubu.tingbili.data.bilibili.dto.ToviewDto = cn.debubu.tingbili.data.bilibili.dto.ToviewDto()
            override suspend fun historyCursor(type: String, ps: Int, max: Long, viewAt: Long): cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto = cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto()
        }
        val fakeNetwork = FakeNetworkMonitor(false)
        val cache = SubtitleCache(BiliRepository(failingApi), FakeSubtitleDiskDao())
        val track = demoTrack()
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        prefs.stepSec.first()
        val vm = PlayerViewModel(player, cache, auth, prefs, repo, FakeFavoritesRepository(), networkMonitor = fakeNetwork, subtitleIo = dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            advanceTimeBy(100)
            // 断网失败粘住 Error（之前到此为止，只能手动点卡片重试）
            assertEquals(SubtitleLoadState.Error, vm.uiState.value.subtitleLoadState)
            assertEquals(1, failingApi.calls)
            // 网络恢复 → 自动重拉一次，无需手动点
            failingApi.fail = false
            fakeNetwork.setOnline(true)
            runCurrent()
            advanceTimeBy(100)
            assertEquals(SubtitleLoadState.Empty, vm.uiState.value.subtitleLoadState)
            assertEquals(2, failingApi.calls)
            // 成功后标记清零：再来一次恢复不再重拉
            fakeNetwork.setOnline(false)
            runCurrent()
            fakeNetwork.setOnline(true)
            runCurrent()
            advanceTimeBy(100)
            assertEquals(2, failingApi.calls)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `fresh disk snapshot shows Ready with zero network`() = runTest(dispatcher) {
        loginAndRebuildAuth()
        val track = demoTrack().copy(subtitleUrl = null)
        val disk = FakeSubtitleDiskDao()
        val seed = SubtitleCache(repo, disk)
        val tracks = listOf(cn.debubu.tingbili.data.bilibili.dto.SubtitleTrack("zh-CN", "中文", "https://x/s.json", false))
        val lines = listOf(cn.debubu.tingbili.data.bilibili.model.LyricLine(1000L, "你好"))
        seed.store(track.bvid, track.cid, tracks, 0, lines, "中文", false)
        val callsBefore = api.subtitleCalls
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        val vm = PlayerViewModel(player, SubtitleCache(repo, disk), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            advanceTimeBy(100)
            assertEquals(SubtitleLoadState.Ready, vm.uiState.value.subtitleLoadState)
            assertEquals(lines, vm.uiState.value.lyrics)
            assertEquals(callsBefore, api.subtitleCalls)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `refreshBv keeps old queue on view failure`() = runTest(dispatcher) {
        loginAndRebuildAuth()
        val track = demoTrack()
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        // SlowSubtitleApi.view 回空 data → getViewDetail 走 Error（真机对应“刷新失败”）
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.uiState.collect {} }
        try {
            runCurrent()
            vm.refreshBv()
            runCurrent()
            advanceTimeBy(200)
            assertEquals("刷新失败，已保留旧数据", vm.message.value)
            assertEquals(listOf(track), vm.uiState.value.queue)
            vm.consumeMessage()
            assertEquals(null, vm.message.value)
        } finally {
            collectJob.cancel()
        }
    }

    @Test
    fun `refreshBv works without uiState collectors`() = runTest(dispatcher) {
        // 回归：屏幕改收三层分流后 uiState 无生产订阅者，事件函数若读 uiState.value
        // 会拿到 track=null 的初值而静默 return（真机点刷新毫无反应）
        loginAndRebuildAuth()
        val track = demoTrack()
        fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(listOf(track)), currentIndex = 0, sourceTitle = "测试书")
        player.restoreLastPlayback()
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        // 故意不 collect vm.uiState：SlowSubtitleApi.view 回空 data → 走 Error 分支
        runCurrent()
        vm.refreshBv()
        runCurrent()
        advanceTimeBy(200)
        assertEquals("刷新失败，已保留旧数据", vm.message.value)
    }

    @Test
    fun `speed unsupported by dsp toasts instead of inline error`() = runTest(dispatcher) {
        // 回归：DSP 接管时先真发一次再回读验证；本机 HAL 丢弃变速 → Toast 提示，不写字幕上方内联区
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        runCurrent()
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        vm.setSpeed(1.25f)
        runCurrent()
        advanceTimeBy(600)
        assertEquals("本机 DSP 播放不支持调速，可在设置里关闭 DSP 省电", vm.message.value)
        assertEquals(null, player.state.value.errorMessage)
        assertEquals(1f, player.state.value.speed)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
    }

    @Test
    fun `speed applies when dsp accepts speed change`() = runTest(dispatcher) {
        // 本机 HAL 支持 offload 变速时应正常生效，不能误报"不支持"
        val halHandle = FakePlayerHandle(acceptsSpeedChange = true)
        val resolvers = cn.debubu.tingbili.data.bilibili.BiliMediaResolvers(repo, prefs)
        val halPlayer = PlayerManager(
            halHandle, FakeHistoryDao(), prefs,
            resolvers, resolvers, resolvers,
            FakePlayUrlCacheDao(), FakeAudioQualityRecordDao(), fakePlayQueue,
            ApplicationProvider.getApplicationContext(),
        )
        prefs.setAudioOffload(true)
        AudioPipelineMonitor.onOffloadSleepingChanged(true)
        runCurrent()
        val vm = PlayerViewModel(halPlayer, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        vm.setSpeed(1.25f)
        runCurrent()
        advanceTimeBy(600)
        assertEquals(null, vm.message.value)
        assertEquals(1.25f, halPlayer.state.value.speed, 0.001f)
        AudioPipelineMonitor.onOffloadSleepingChanged(false)
    }

    @Test
    fun `setSpeed applies and persists to prefs`() = runTest(dispatcher) {
        // 清掉其它用例遗留的「DSP 已接管」粘性标记，确保走常规变速路径
        AudioPipelineMonitor.onDecoderInitialized("c2.android.aac.decoder")
        // 未接管 DSP 的常规路径：变速直接生效并落盘
        val vm = PlayerViewModel(player, SubtitleCache(repo, FakeSubtitleDiskDao()), auth, prefs, repo, FakeFavoritesRepository(), dispatcher)
        vm.setSpeed(1.5f)
        runCurrent()
        advanceTimeBy(600)
        assertEquals(1.5f, player.state.value.speed, 0.001f)
        assertEquals(1.5f, prefs.speed.first(), 0.001f)
    }

    @Test
    fun `subtitle scale defaults persists and clamps`() = runTest(dispatcher) {
        assertEquals(1.1f, prefs.subtitleScale.first())
        prefs.setSubtitleScale(1.15f)
        assertEquals(1.15f, prefs.subtitleScale.first())
        prefs.setSubtitleScale(99f)
        assertEquals(1.3f, prefs.subtitleScale.first())
        prefs.setSubtitleScale(0f)
        assertEquals(0.85f, prefs.subtitleScale.first())
    }

    @Test
    fun `side pane defaults to lyrics expanded and open tab expands panel`() = runTest(dispatcher) {
        val vm = PlayerViewModel(
            player,
            SubtitleCache(repo, FakeSubtitleDiskDao()),
            auth,
            prefs,
            repo,
            FakeFavoritesRepository(),
            dispatcher,
        )
        assertEquals(PlayerSidePaneTab.LYRICS, vm.sidePaneTab)
        assertEquals(false, vm.sidePaneCollapsed)
        vm.sidePaneTab = PlayerSidePaneTab.CHAPTERS
        vm.sidePaneCollapsed = true
        // 辅助栏入口：切 Tab 同时展开面板
        vm.openSidePaneTab(PlayerSidePaneTab.INFO)
        assertEquals(PlayerSidePaneTab.INFO, vm.sidePaneTab)
        assertEquals(false, vm.sidePaneCollapsed)
    }

    @Test
    fun `switching episode runs subtitle pipeline once and remembers track`() = runTest(dispatcher) {
        // S1-3 M 回归：切集不再 (新轨, 旧idx) 跑两遍；回切记住上次选轨。
        // 全虚拟：轨列表走计数 stub，正文走 OkHttp 拦截器（无真网络），repo.io 走测试调度器。
        loginAndRebuildAuth()
        var subtitleCalls = 0
        var lineCalls = 0
        val bodies = ArrayDeque<String>()
        fun body(text: String) = "{\"body\":[{\"from\":0.0,\"to\":1.0,\"content\":\"" + text + "\"}]}"
        // 每集两轨（先 AI 后人工，管线按中文人工排首轨）
        val api = object : BiliApi {
            override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto = SearchDto()
            override suspend fun view(bvid: String): ViewDto = ViewDto()
            override suspend fun related(bvid: String): RelatedDto = RelatedDto()
            override suspend fun playUrl(bvid: String, cid: Long, fnval: Int, qn: Int?, guest: Boolean): PlayUrlDto = PlayUrlDto(code = 0)
            override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto {
                subtitleCalls++
                return SubtitleDto(
                    code = 0,
                    data = SubtitleData(
                        subtitle = SubtitleInfo(
                            subtitles = listOf(
                                SubtitleItem(id = 1, lan = "ai-zh", lanDoc = "AI", subtitleUrl = "https://cdn.example/$bvid-ai.json", type = 1),
                                SubtitleItem(id = 2, lan = "zh-CN", lanDoc = "中文", subtitleUrl = "https://cdn.example/$bvid-m.json", type = 0),
                            )
                        )
                    )
                )
            }
            override suspend fun favFoldersAll(upMid: Long): cn.debubu.tingbili.data.bilibili.dto.FavFolderDto = cn.debubu.tingbili.data.bilibili.dto.FavFolderDto()
            override suspend fun favMedias(mediaId: Long, pn: Int, ps: Int, keyword: String, order: String, type: Int, tid: Int, platform: String): cn.debubu.tingbili.data.bilibili.dto.FavDetailDto = cn.debubu.tingbili.data.bilibili.dto.FavDetailDto()
            override suspend fun toview(pn: Int, ps: Int): cn.debubu.tingbili.data.bilibili.dto.ToviewDto = cn.debubu.tingbili.data.bilibili.dto.ToviewDto()
            override suspend fun historyCursor(type: String, ps: Int, max: Long, viewAt: Long): cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto = cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto()
        }
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            lineCalls++
            okhttp3.Response.Builder()
                .request(chain.request())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200).message("OK")
                .body(bodies.removeFirst().toResponseBody("application/json".toMediaType()))
                .build()
        }.build()
        val countRepo = BiliRepository(api, client, testJson, dispatcher)
        val a = demoTrack().copy(bvid = "BVaaa", cid = 1001, title = "A")
        val b = demoTrack().copy(bvid = "BVbbb", cid = 1002, title = "B")
        fun seed(queue: List<Track>, index: Int) {
            fakePlayQueue.snapshot = cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity(
                tracksJson = cn.debubu.tingbili.core.data.db.PlayQueueJson.encode(queue),
                currentIndex = index,
                sourceTitle = "测试书",
            )
        }
        seed(listOf(a), 0)
        player.restoreLastPlayback()
        prefs.stepSec.first()
        val vm = PlayerViewModel(player, SubtitleCache(countRepo, FakeSubtitleDiskDao()), auth, prefs, countRepo, FakeFavoritesRepository(), dispatcher)
        val collectJob = launch { vm.lyricUi.collect {} }
        try {
            // 首集：1 次轨列表 + 1 次正文（0 号人工轨），落 idx 0
            bodies.addLast(body("A人工"))
            runCurrent()
            assertEquals(1, subtitleCalls)
            assertEquals(1, lineCalls)
            assertEquals(0, vm.lyricUi.value.subtitleIndex)
            assertEquals(SubtitleLoadState.Ready, vm.lyricUi.value.subtitleLoadState)
            // 用户切到 1 号 AI 轨：按需再拉一次
            bodies.addLast(body("A-AI"))
            vm.selectSubtitle(1)
            runCurrent()
            assertEquals(2, lineCalls)
            assertEquals(1, vm.lyricUi.value.subtitleIndex)
            // 切到 B 集：单遍（轨列表 1 次 + 0 号轨正文 1 次），旧实现会先错拉 B-1 号轨再跑第二遍
            bodies.addLast(body("B人工"))
            seed(listOf(a, b), 1)
            player.restoreLastPlayback()
            runCurrent()
            assertEquals(2, subtitleCalls)
            assertEquals(3, lineCalls)
            assertEquals(0, vm.lyricUi.value.subtitleIndex)
            // 切回 A：记忆 idx=1，正文命中内存不再下载
            seed(listOf(a, b), 0)
            player.restoreLastPlayback()
            runCurrent()
            assertEquals(1, vm.lyricUi.value.subtitleIndex)
            assertEquals(3, lineCalls)
        } finally {
            collectJob.cancel()
        }
    }
}

private fun android.content.Context.preferencesDataStoreFile(name: String): java.io.File = java.io.File(cacheDir, "$name.preferences_pb")

/** 字幕盘内存替身：空盘=老行为（纯内存），预存=冷启动快照 */
private class FakeSubtitleDiskDao(
    private val map: MutableMap<String, cn.debubu.tingbili.core.data.db.SubtitleDiskEntity> = mutableMapOf()
) : cn.debubu.tingbili.core.data.db.SubtitleDiskDao {
    override suspend fun get(key: String) = map[key]
    override suspend fun save(e: cn.debubu.tingbili.core.data.db.SubtitleDiskEntity) { map[e.cacheKey] = e }
    override suspend fun prune(keep: Int) {
        map.values.sortedByDescending { it.lastAccess }.drop(keep).forEach { map.remove(it.cacheKey) }
    }
    override suspend fun touch(key: String, now: Long) { map[key]?.let { map[key] = it.copy(lastAccess = now) } }
    override suspend fun count(): Int = map.size
    override suspend fun clear() = map.clear()
    override suspend fun deleteByPrefix(prefix: String) { map.keys.filter { it.startsWith(prefix) }.forEach { map.remove(it) } }
    override suspend fun rowSizes(): List<cn.debubu.tingbili.core.data.db.SubtitleRowSize> = map.values.map { cn.debubu.tingbili.core.data.db.SubtitleRowSize(it.tracksJson, it.linesJson) }
}
