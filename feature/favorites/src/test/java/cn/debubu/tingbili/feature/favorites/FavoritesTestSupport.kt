package cn.debubu.tingbili.feature.favorites

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.db.AudioQualityRecordDao
import cn.debubu.tingbili.core.data.db.AudioQualityRecordEntity
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.BvFavoritePageEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteFolderSummary
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.PlayQueueDao
import cn.debubu.tingbili.core.data.db.PlayQueueSnapshotEntity
import cn.debubu.tingbili.core.data.db.PlayUrlCacheDao
import cn.debubu.tingbili.core.data.db.PlayUrlCacheEntity
import cn.debubu.tingbili.core.data.model.AddTracksResult
import cn.debubu.tingbili.core.data.model.BvFavoriteSnapshot
import cn.debubu.tingbili.core.data.model.Track
import cn.debubu.tingbili.core.data.repository.FavoriteEntryKey
import cn.debubu.tingbili.core.data.repository.FavoritesRepository
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.core.media.PlayerHandle
import cn.debubu.tingbili.core.media.PlayerManager
import cn.debubu.tingbili.data.bilibili.BiliApi
import cn.debubu.tingbili.data.bilibili.BiliMediaResolvers
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthStore
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import cn.debubu.tingbili.data.bilibili.dto.BiliHistoryDto
import cn.debubu.tingbili.data.bilibili.dto.FavDetailDto
import cn.debubu.tingbili.data.bilibili.dto.FavFolderDto
import cn.debubu.tingbili.data.bilibili.dto.PlayUrlDto
import cn.debubu.tingbili.data.bilibili.dto.RelatedDto
import cn.debubu.tingbili.data.bilibili.dto.SearchDto
import cn.debubu.tingbili.data.bilibili.dto.SubtitleDto
import cn.debubu.tingbili.data.bilibili.dto.ToviewDto
import cn.debubu.tingbili.data.bilibili.dto.ViewDto
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

/** 收藏模块 VM 单测的公共 fake 脚手架（与 feature:history/detail 单测同源口径）。 */
internal class FakeFavPlayerHandle : PlayerHandle {
    var mediaItems: List<MediaItem> = emptyList()
    var startIndex: Int = -1
    var seekToPos: Long? = null
    var playCalled = false
    var lastTracks: List<Track> = emptyList()
    var lastIndex: Int = -1
    override var repeatMode: Int = Player.REPEAT_MODE_OFF
    override val currentMediaItemIndex: Int get() = startIndex.coerceAtLeast(0)
    private var _pos: Long = 0L
    override val currentPosition: Long get() = _pos
    override val duration: Long get() = 100_000L
    override val isPlaying: Boolean get() = true
    fun setPos(v: Long) { _pos = v }

    override fun setMediaItems(items: List<MediaItem>, startIndex: Int, startPositionMs: Long) {
        mediaItems = items
        this.startIndex = startIndex
        _pos = startPositionMs
    }
    override fun replaceMediaItem(index: Int, item: MediaItem) {
        if (index in mediaItems.indices) {
            mediaItems = mediaItems.toMutableList().also { it[index] = item }
        }
    }
    override val mediaItemCount: Int get() = mediaItems.size
    override fun addMediaItem(index: Int, item: MediaItem) {
        mediaItems = mediaItems.toMutableList().also { it.add(index.coerceIn(0, it.size), item) }
    }
    override fun removeMediaItem(index: Int) {
        mediaItems = mediaItems.toMutableList().also { if (index in it.indices) it.removeAt(index) }
    }
    override fun prepare() {}
    override fun play() { playCalled = true }
    override fun pause() {}
    override fun seekTo(positionMs: Long) { seekToPos = positionMs; _pos = positionMs }
    override fun setPlaybackSpeed(speed: Float) {}
    override fun addListener(listener: Player.Listener) {}
    override fun release() {}
}

internal class FakeFavHistoryDao : HistoryDao, HistoryRepository {
    private val flow = MutableStateFlow<List<HistoryEntity>>(emptyList())
    private val map = mutableMapOf<String, HistoryEntity>()
    private fun key(e: HistoryEntity) = "${e.sourceType}:${e.sourceId}"

    override suspend fun insertAll(rows: List<HistoryEntity>) {}
    override suspend fun save(e: HistoryEntity) {
        map[key(e)] = e
        flow.value = map.values.sortedByDescending { it.updatedAt }
    }
    override suspend fun getSource(sourceType: Int, sourceId: String): HistoryEntity? =
        map["$sourceType:$sourceId"]
    override suspend fun getLatestForTrack(bvid: String, cid: Long): HistoryEntity? =
        map.values.filter { it.bvid == bvid && it.cid == cid }.maxByOrNull { it.updatedAt }
    override suspend fun getAll(): List<HistoryEntity> = map.values.toList()
    override fun observeAll(): Flow<List<HistoryEntity>> = flow
    override fun observeTotalListenMs(): Flow<Long> = flowOf(0L)
    override fun observeByBvid(bvid: String): Flow<List<HistoryEntity>> =
        flow.map { list -> list.filter { it.bvid == bvid } }
    override fun observeByBvids(bvids: List<String>): Flow<List<HistoryEntity>> =
        flow.map { list -> list.filter { it.bvid in bvids } }
    override fun observeTodayCount(todayStart: Long): Flow<Int> =
        flow.map { list -> list.count { it.updatedAt >= todayStart } }
    override suspend fun deleteSource(sourceType: Int, sourceId: String) {
        map.remove("$sourceType:$sourceId")
        flow.value = map.values.sortedByDescending { it.updatedAt }
    }
    override suspend fun clearAll() {
        map.clear()
        flow.value = emptyList()
    }
}

internal class FakeFavFavoritesRepository : FavoritesRepository {
    val folders = mutableMapOf<Long, FavoriteFolderEntity>()
    val tracks = mutableMapOf<Long, List<FavoriteTrackEntity>>()
    /** 按 folderId 挂起 getTracks（模拟慢 IO；用 NonCancellable 时可在取消后晚到）。 */
    var getTracksGate: (suspend (Long) -> Unit)? = null

    override fun observeFolderSummaries(): Flow<List<FavoriteFolderSummary>> = flowOf(emptyList())
    override fun observeFolders(): Flow<List<FavoriteFolderEntity>> = flowOf(folders.values.toList())
    override fun observeFolder(id: Long): Flow<FavoriteFolderEntity?> = flowOf(folders[id])
    override suspend fun getFolder(id: Long): FavoriteFolderEntity? = folders[id]
    override fun observeTracks(folderId: Long): Flow<List<FavoriteTrackEntity>> =
        flowOf(tracks[folderId].orEmpty())
    override suspend fun getTracks(folderId: Long): List<FavoriteTrackEntity> {
        getTracksGate?.invoke(folderId)
        return tracks[folderId].orEmpty()
    }
    override fun observeBvFavorites(): Flow<List<BvFavoriteEntity>> = flowOf(emptyList())
    override fun observeBvFavorite(bvid: String): Flow<BvFavoriteEntity?> = flowOf(null)
    override fun observeBvPages(bvid: String): Flow<List<BvFavoritePageEntity>> = flowOf(emptyList())
    override fun observeFolderIdsContaining(bvid: String, cid: Long): Flow<Set<Long>> = flowOf(emptySet())
    override fun observeTrackInFolder(folderId: Long, bvid: String, cid: Long): Flow<Boolean> =
        flowOf(false)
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

internal class FakeFavBiliApi : BiliApi {
    var onFavFoldersAll: suspend (upMid: Long) -> FavFolderDto = { FavFolderDto(code = 0) }
    var onFavMedias: suspend (mediaId: Long, pn: Int, ps: Int) -> FavDetailDto = { _, _, _ ->
        FavDetailDto(code = 0)
    }
    var onToview: suspend (pn: Int, ps: Int) -> ToviewDto = { _, _ -> ToviewDto(code = 0) }

    override suspend fun search(keyword: String, searchType: String, page: Int): SearchDto =
        SearchDto(code = 0)
    override suspend fun view(bvid: String): ViewDto = ViewDto(code = 0)
    override suspend fun related(bvid: String): RelatedDto = RelatedDto()
    override suspend fun playUrl(
        bvid: String, cid: Long, fnval: Int, qn: Int?, guest: Boolean,
    ): PlayUrlDto = PlayUrlDto(code = 0)
    override suspend fun subtitle(bvid: String, cid: Long): SubtitleDto = SubtitleDto(code = 0)
    override suspend fun favFoldersAll(upMid: Long): FavFolderDto = onFavFoldersAll(upMid)
    override suspend fun favMedias(
        mediaId: Long, pn: Int, ps: Int, keyword: String, order: String,
        type: Int, tid: Int, platform: String,
    ): FavDetailDto = onFavMedias(mediaId, pn, ps)
    override suspend fun toview(pn: Int, ps: Int): ToviewDto = onToview(pn, ps)
    override suspend fun historyCursor(type: String, ps: Int, max: Long, viewAt: Long): BiliHistoryDto =
        BiliHistoryDto(code = 0)
}

internal class FakeFavAudioQualityRecordDao : AudioQualityRecordDao {
    private val map = mutableMapOf<String, AudioQualityRecordEntity>()
    override suspend fun get(key: String): AudioQualityRecordEntity? = map[key]
    override suspend fun getAll(): List<AudioQualityRecordEntity> = map.values.toList()
    override suspend fun putAll(rows: List<AudioQualityRecordEntity>) {
        rows.forEach { map[it.key] = it }
    }
    override suspend fun pruneOverflow(keep: Int) {
        map.values.sortedByDescending { it.updatedAt }.drop(keep).map { it.key }
            .forEach { map.remove(it) }
    }
    override suspend fun clear() { map.clear() }
}

internal class FakeFavPlayUrlCacheDao : PlayUrlCacheDao {
    private val map = mutableMapOf<String, PlayUrlCacheEntity>()
    override suspend fun get(key: String): PlayUrlCacheEntity? = map[key]
    override suspend fun getAll(): List<PlayUrlCacheEntity> = map.values.toList()
    override suspend fun putAll(rows: List<PlayUrlCacheEntity>) {
        rows.forEach { map[it.key] = it }
    }
    override suspend fun pruneExpired(cutoffMs: Long) {
        map.entries.removeIf { it.value.fetchedAtMs < cutoffMs }
    }
    override suspend fun delete(key: String) { map.remove(key) }
    override suspend fun pruneOverflow(keep: Int) {
        map.values.sortedByDescending { it.fetchedAtMs }.drop(keep).map { it.key }
            .forEach { map.remove(it) }
    }
}

internal class FakeFavPlayQueueDao : PlayQueueDao {
    var snapshot: PlayQueueSnapshotEntity? = null
    override suspend fun get(): PlayQueueSnapshotEntity? = snapshot
    override suspend fun save(s: PlayQueueSnapshotEntity) { snapshot = s }
    override suspend fun clear() { snapshot = null }
}

internal class FakeFavAuthStore : AuthStore {
    var session: BiliSession? = null
    override fun load(): BiliSession? = session
    override fun save(session: BiliSession?) { this.session = session }
}

/** 一次性搭好 repo/auth/playerManager；测试各自持有 fake 以注入挂起门控。 */
internal class FavoritesTestEnv(
    dispatcher: CoroutineDispatcher,
    val fakeApi: FakeFavBiliApi = FakeFavBiliApi(),
    val fakeFavorites: FakeFavFavoritesRepository = FakeFavFavoritesRepository(),
    val fakeHistory: FakeFavHistoryDao = FakeFavHistoryDao(),
    val fakePlayer: FakeFavPlayerHandle = FakeFavPlayerHandle(),
) {
    val repo = BiliRepository(fakeApi, io = dispatcher)
    val auth = AuthRepository(Json { ignoreUnknownKeys = true }, FakeFavAuthStore(), io = dispatcher)
    val playerManager: PlayerManager

    init {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.preferencesDataStoreFile("test_favorites_prefs_${System.nanoTime()}")
        if (file.exists()) file.delete()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + dispatcher),
            produceFile = { file },
        )
        val prefs = PreferencesRepository(dataStore)
        val resolvers = BiliMediaResolvers(repo, prefs)
        playerManager = PlayerManager(
            fakePlayer,
            fakeHistory,
            prefs,
            resolvers,
            resolvers,
            resolvers,
            FakeFavPlayUrlCacheDao(),
            FakeFavAudioQualityRecordDao(),
            FakeFavPlayQueueDao(),
            context,
        )
    }
}

private fun Context.preferencesDataStoreFile(name: String): java.io.File =
    java.io.File(cacheDir, "$name.preferences_pb")
