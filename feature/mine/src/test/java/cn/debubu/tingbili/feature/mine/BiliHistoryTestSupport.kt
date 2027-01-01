package cn.debubu.tingbili.feature.mine

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.media.PlayerHandle
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.data.bilibili.BiliApi
import cn.debubu.tingbili.data.bilibili.BiliMediaResolvers
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryData
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryItem
import cn.debubu.tingbili.data.bilibili.dto.FavDetailDto
import cn.debubu.tingbili.data.bilibili.dto.FavFolderDto
import cn.debubu.tingbili.data.bilibili.dto.HistoryRef
import cn.debubu.tingbili.data.bilibili.dto.PlayUrlDto
import cn.debubu.tingbili.data.bilibili.dto.RelatedDto
import cn.debubu.tingbili.data.bilibili.dto.SearchDto
import cn.debubu.tingbili.data.bilibili.dto.SubtitleDto
import cn.debubu.tingbili.data.bilibili.dto.ToviewDto
import cn.debubu.tingbili.data.bilibili.dto.ViewDto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.Json

/** B站历史 VM/屏幕单测公共 fake 脚手架（与 feature:favorites / feature:history 口径一致）。 */
internal class FakeHistoryBiliApi : BiliApi {
    var onHistory: suspend (ps: Int, max: Long, viewAt: Long) -> BiliHistoryDto =
        { _, _, _ -> BiliHistoryDto(code = 0) }

    override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto =
        SearchDto(code = 0)

    override suspend fun view(bvid: String): ViewDto = ViewDto(code = 0)

    override suspend fun playUrl(
        bvid: String,
        cid: Long,
        fnval: Int,
        qn: Int?,
        guest: Boolean,
    ): PlayUrlDto = PlayUrlDto(code = 0)

    override suspend fun related(bvid: String): RelatedDto = RelatedDto()

    override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto = SubtitleDto(code = 0)

    override suspend fun favFoldersAll(upMid: Long): FavFolderDto = FavFolderDto(code = 0)

    override suspend fun favMedias(
        mediaId: Long,
        pn: Int,
        ps: Int,
        keyword: String,
        order: String,
        type: Int,
        tid: Int,
        platform: String,
    ): FavDetailDto = FavDetailDto(code = 0)

    override suspend fun toview(pn: Int, ps: Int): ToviewDto = ToviewDto(code = 0)

    override suspend fun historyCursor(
        type: String,
        ps: Int,
        max: Long,
        viewAt: Long,
    ): BiliHistoryDto = onHistory(ps, max, viewAt)
}

internal class FakeHistoryAuthStore(private var session: BiliSession? = null) : AuthStore {
    override fun load(): BiliSession? = session
    override fun save(session: BiliSession?) {
        this.session = session
    }
}

internal class FakeHistoryPlayerHandle : PlayerHandle {
    override val currentPosition: Long get() = 0L
    override val duration: Long get() = 0L
    override val isPlaying: Boolean get() = false
    override var repeatMode: Int = Player.REPEAT_MODE_OFF
    override val currentMediaItemIndex: Int get() = 0
    override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {}
    override fun replaceMediaItem(index: Int, item: MediaItem) {}
    override fun addMediaItem(index: Int, item: MediaItem) {}
    override fun removeMediaItem(index: Int) {}
    override fun prepare() {}
    override fun play() {}
    override fun pause() {}
    override fun seekTo(positionMs: Long) {}
    override fun setPlaybackSpeed(speed: Float) {}
    override fun addListener(listener: Player.Listener) {}
    override fun release() {}
}

internal class FakeHistoryDao : HistoryDao {
    override suspend fun save(e: HistoryEntity) {}
    override suspend fun insertAll(rows: List<HistoryEntity>) {}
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

internal class FakeHistoryAudioQualityRecordDao :
    cn.debubu.tingbili.core.data.db.AudioQualityRecordDao {
    private val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>()
    override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity? =
        map[key]
    override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity> =
        map.values.toList()
    override suspend fun putAll(
        rows: List<cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity>,
    ) {
        rows.forEach { map[it.key] = it }
    }
    override suspend fun pruneOverflow(keep: Int) {
        map.values.sortedByDescending { it.updatedAt }.drop(keep).map { it.key }.forEach { map.remove(it) }
    }
    override suspend fun clear() {
        map.clear()
    }
}

internal class FakeHistoryPlayUrlCacheDao : cn.debubu.tingbili.core.data.db.PlayUrlCacheDao {
    private val map = mutableMapOf<String, cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>()
    override suspend fun get(key: String): cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity? =
        map[key]
    override suspend fun getAll(): List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity> =
        map.values.toList()
    override suspend fun putAll(rows: List<cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity>) {
        rows.forEach { map[it.key] = it }
    }
    override suspend fun pruneExpired(cutoffMs: Long) {
        map.entries.removeIf { it.value.fetchedAtMs < cutoffMs }
    }
    override suspend fun delete(key: String) {
        map.remove(key)
    }
    override suspend fun pruneOverflow(keep: Int) {
        map.values.sortedByDescending { it.fetchedAtMs }.drop(keep).map { it.key }.forEach { map.remove(it) }
    }
}

internal class FakeHistoryPlayQueueDao : cn.debubu.tingbili.core.data.db.PlayQueueDao {
    var snapshot: cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity? = null
    override suspend fun get(): cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity? = snapshot
    override suspend fun save(s: cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity) {
        snapshot = s
    }
    override suspend fun clear() {
        snapshot = null
    }
}

internal class BiliHistoryTestEnv(
    dispatcher: CoroutineDispatcher,
    val fakeApi: FakeHistoryBiliApi = FakeHistoryBiliApi(),
) {
    val repo = BiliRepository(fakeApi, io = dispatcher)
    val auth = AuthRepository(
        Json { ignoreUnknownKeys = true },
        FakeHistoryAuthStore(),
        io = dispatcher,
    )
    val playerManager: PlayerManager

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_bili_history_prefs_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + dispatcher),
            produceFile = { file },
        )
        val prefs = PreferencesRepository(dataStore)
        val resolvers = BiliMediaResolvers(repo, prefs)
        playerManager = PlayerManager(
            FakeHistoryPlayerHandle(),
            FakeHistoryDao(),
            prefs,
            resolvers,
            resolvers,
            resolvers,
            FakeHistoryPlayUrlCacheDao(),
            FakeHistoryAudioQualityRecordDao(),
            FakeHistoryPlayQueueDao(),
            context,
        )
    }
}

/** 测试用 B 站历史 DTO：uri 带 BV 号、business=archive 保证 map 后可播放；oidStart 可区分游标来源。 */
internal fun biliHistoryDto(
    vararg bvids: String,
    oidStart: Long = 1L,
): BiliHistoryDto = BiliHistoryDto(
    code = 0,
    data = BiliHistoryData(
        list = bvids.mapIndexed { index, bvid ->
            BiliHistoryItem(
                title = bvid,
                cover = "",
                uri = "bilibili://video/$bvid",
                authorName = "UP",
                viewAt = 1_000_000L - index,
                duration = 60L,
                history = HistoryRef(oid = oidStart + index, business = "archive"),
            )
        },
    ),
)
