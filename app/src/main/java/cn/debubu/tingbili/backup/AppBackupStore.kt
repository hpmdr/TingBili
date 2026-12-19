package cn.debubu.tingbili.backup

import android.content.Context
import androidx.room.withTransaction
import cn.debubu.tingbili.core.data.backup.AuthBackup
import cn.debubu.tingbili.core.data.backup.BackupData
import cn.debubu.tingbili.core.data.backup.BackupPayload
import cn.debubu.tingbili.core.data.backup.BackupStore
import cn.debubu.tingbili.core.data.backup.BvFavoriteBackup
import cn.debubu.tingbili.core.data.backup.BvPageBackup
import cn.debubu.tingbili.core.data.backup.FolderBackup
import cn.debubu.tingbili.core.data.backup.HistoryBackup
import cn.debubu.tingbili.core.data.backup.ImportMode
import cn.debubu.tingbili.core.data.backup.ImportResult
import cn.debubu.tingbili.core.data.backup.TrackBackup
import cn.debubu.tingbili.core.data.backup.hasAnyData
import cn.debubu.tingbili.core.data.db.BvFavoriteEntity
import cn.debubu.tingbili.core.data.db.BvFavoritePageEntity
import cn.debubu.tingbili.core.data.db.DEFAULT_FOLDER_ID
import cn.debubu.tingbili.core.data.db.FavoriteDao
import cn.debubu.tingbili.core.data.db.FavoriteFolderEntity
import cn.debubu.tingbili.core.data.db.FavoriteTrackEntity
import cn.debubu.tingbili.core.data.db.HistoryDao
import cn.debubu.tingbili.core.data.db.HistoryEntity
import cn.debubu.tingbili.core.data.db.PlayQueueDao
import cn.debubu.tingbili.core.data.db.TingBiliDatabase
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 备份实现放 :app：同时需要 Room、DataStore 和 data:bilibili 的登录仓储，
 * 只有聚合层不会产生模块反向依赖（同 AppCacheManager 的思路）。
 */
@Singleton
class AppBackupStore @Inject constructor(
    private val db: TingBiliDatabase,
    private val favoriteDao: FavoriteDao,
    private val historyDao: HistoryDao,
    private val playQueueDao: PlayQueueDao,
    private val prefs: PreferencesRepository,
    private val auth: AuthRepository,
    @ApplicationContext private val context: Context,
) : BackupStore {

    override suspend fun export(includeAuth: Boolean): BackupPayload = withContext(Dispatchers.IO) {
        // 启动后加密会话是异步加载的：必须等待加载完成，不能 sessionNow() 直接读可能为 null 的内存快照。
        val session = if (includeAuth) auth.awaitSession() else null
        BackupPayload(
            appVersion = appVersion(),
            exportedAt = System.currentTimeMillis(),
            includesAuth = session != null,
            data = BackupData(
                settings = prefs.snapshotSettings(),
                folders = favoriteDao.getAllFolders().map { it.toBackup() },
                tracks = favoriteDao.getAllTracks().map { it.toBackup() },
                bvFavorites = favoriteDao.getAllBvFavorites().map { it.toBackup() },
                bvPages = favoriteDao.getAllBvPages().map { it.toBackup() },
                history = historyDao.getAll().map { it.toBackup() },
                auth = session?.toBackup(),
            ),
        )
    }

    override suspend fun import(payload: BackupPayload, mode: ImportMode): ImportResult =
        withContext(Dispatchers.IO) {
            val data = payload.data
            val dbResult = db.withTransaction {
                if (mode == ImportMode.REPLACE) {
                    favoriteDao.clearTracks()
                    favoriteDao.clearFolders()
                    favoriteDao.clearAllBvPages()
                    favoriteDao.clearAllBvFavorites()
                    historyDao.clearAll()
                    // 当前播放队列属于本机播放现场，不随备份迁移；替换后旧队列可能指向已删除/重映射的收藏夹，一并清掉。
                    playQueueDao.clear()
                }

                val defaultFolderId = ensureDefaultFolder()
                val localFolders = favoriteDao.getAllFolders().toMutableList()
                val folderIdMap = mutableMapOf<Long, Long>()
                var foldersAdded = 0
                var foldersMatched = 0
                var nextFolderSortOrder =
                    (localFolders.filter { !it.isDefault }.maxOfOrNull { it.sortOrder } ?: -1) + 1

                val backupFolders = data.folders.sortedWith(
                    compareByDescending<FolderBackup> { it.isDefault }
                        .thenBy { it.sortOrder }
                        .thenBy { it.createdAt }
                        .thenBy { it.id }
                )
                backupFolders.forEach { folder ->
                    if (folder.isDefault) {
                        folderIdMap[folder.id] = defaultFolderId
                        return@forEach
                    }
                    val sameName = localFolders.firstOrNull { !it.isDefault && it.name == folder.name }
                    if (sameName != null) {
                        folderIdMap[folder.id] = sameName.id
                        foldersMatched++
                    } else {
                        val createdAt = folder.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                        // REPLACE 是全量还原：保留备份里的统一序号（与 BV 混排顺序一致，不能重新密集编号）。
                        // MERGE 保留既有追加语义：排在本地文件夹之后。
                        val sortOrder = if (mode == ImportMode.REPLACE) folder.sortOrder else nextFolderSortOrder++
                        val newId = favoriteDao.insertFolder(
                            FavoriteFolderEntity(
                                name = folder.name,
                                isDefault = false,
                                createdAt = createdAt,
                                sortOrder = sortOrder,
                            )
                        )
                        if (newId > 0L) {
                            folderIdMap[folder.id] = newId
                            localFolders += FavoriteFolderEntity(
                                id = newId,
                                name = folder.name,
                                isDefault = false,
                                createdAt = createdAt,
                                sortOrder = sortOrder,
                            )
                            foldersAdded++
                        }
                    }
                }

                // 收藏曲目按备份里的顺序追加到映射后的本地收藏夹；order 基于本地最大值重排，避免合并时撞号。
                val tracksByFolder = data.tracks.groupBy { it.folderId }
                var tracksAdded = 0
                var tracksSkipped = 0
                folderIdMap.forEach { (backupFolderId, localFolderId) ->
                    val backupTracks = tracksByFolder[backupFolderId].orEmpty().sortedBy { it.order }
                    if (backupTracks.isEmpty()) return@forEach
                    var nextOrder = favoriteDao.maxOrder(localFolderId) + 1
                    val entities = backupTracks.map { track ->
                        FavoriteTrackEntity(
                            folderId = localFolderId,
                            bvid = track.bvid,
                            cid = track.cid,
                            title = track.title,
                            author = track.author,
                            cover = track.cover,
                            durationMs = track.durationMs,
                            videoTitle = track.videoTitle,
                            pageIndex = track.pageIndex,
                            pageCount = track.pageCount,
                            firstFrame = track.firstFrame,
                            order = nextOrder++,
                        )
                    }
                    val insertedRows = favoriteDao.insertTracksIgnore(entities)
                    tracksAdded += insertedRows.count { it != -1L }
                    tracksSkipped += insertedRows.count { it == -1L }
                }

                val bvFavorites = data.bvFavorites.map { backup ->
                    // MERGE 时本地已有 BV 的手动序优先，备份里的旧序号（缺省 0）不覆盖本地排序
                    val localSortOrder = if (mode == ImportMode.MERGE) {
                        favoriteDao.getBvFavorite(backup.bvid)?.sortOrder
                    } else {
                        null
                    }
                    backup.toEntity(sortOrder = localSortOrder ?: backup.sortOrder)
                }
                if (bvFavorites.isNotEmpty()) favoriteDao.insertBvFavorites(bvFavorites)
                data.bvFavorites.forEach { favorite ->
                    val pages = data.bvPages
                        .filter { it.bvid == favorite.bvid }
                        .sortedBy { it.order }
                        .map { it.toEntity() }
                    // 备份里没有该 BV 的分 P（旧备份/未缓存）时保留本地分 P；有时再按 bvid 替换，避免旧分 P 残留。
                    if (pages.isNotEmpty()) {
                        favoriteDao.clearBvPages(favorite.bvid)
                        favoriteDao.insertBvPages(pages)
                    }
                }

                var historyAdded = 0
                var historyUpdated = 0
                if (mode == ImportMode.REPLACE) {
                    val rows = data.history.map { it.toEntity(folderIdMap) }
                    if (rows.isNotEmpty()) {
                        historyDao.insertAll(rows)
                        historyAdded = rows.size
                    }
                } else {
                    data.history.forEach { history ->
                        val row = history.toEntity(folderIdMap)
                        val existing = historyDao.getSource(row.sourceType, row.sourceId)
                        when {
                            existing == null -> {
                                historyDao.save(row)
                                historyAdded++
                            }
                            row.updatedAt >= existing.updatedAt -> {
                                historyDao.save(row)
                                historyUpdated++
                            }
                        }
                    }
                }

                ImportResult(
                    foldersAdded = foldersAdded,
                    foldersMatched = foldersMatched,
                    tracksAdded = tracksAdded,
                    tracksSkipped = tracksSkipped,
                    bvFavorites = bvFavorites.size,
                    historyAdded = historyAdded,
                    historyUpdated = historyUpdated,
                    settingsRestored = data.settings.hasAnyData(),
                )
            }

            // DataStore 与加密存储不参与 Room 事务：数据库成功后再写，失败不回滚 DB。
            prefs.restoreSettings(data.settings)
            if (favoriteDao.hasAnyFavorite()) prefs.markFavoriteEver()

            var authRestored = false
            if (payload.includesAuth) {
                data.auth?.takeIf { it.sessdata.isNotBlank() }?.let {
                    auth.save(it.toSession())
                    authRestored = true
                }
            }
            dbResult.copy(authRestored = authRestored)
        }

    private suspend fun ensureDefaultFolder(): Long {
        favoriteDao.getDefaultFolder()?.let { return it.id }
        favoriteDao.insertFolder(
            FavoriteFolderEntity(
                id = DEFAULT_FOLDER_ID,
                name = "我的最爱",
                isDefault = true,
                sortOrder = 0,
            )
        )
        return favoriteDao.getDefaultFolder()?.id ?: DEFAULT_FOLDER_ID
    }

    private fun appVersion(): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (_: Exception) {
        ""
    }
}

private fun FavoriteFolderEntity.toBackup(): FolderBackup =
    FolderBackup(id, name, isDefault, createdAt, sortOrder)

private fun FavoriteTrackEntity.toBackup(): TrackBackup =
    TrackBackup(folderId, bvid, cid, title, author, cover, durationMs, videoTitle, pageIndex, pageCount, firstFrame, order)

private fun BvFavoriteEntity.toBackup(): BvFavoriteBackup =
    BvFavoriteBackup(bvid, title, author, authorMid, cover, durationMs, pageCount, addedAt, lastSyncedAt, sortOrder)

private fun BvFavoritePageEntity.toBackup(): BvPageBackup =
    BvPageBackup(bvid, cid, pageIndex, title, durationMs, firstFrame, order)

private fun HistoryEntity.toBackup(): HistoryBackup =
    HistoryBackup(bvid, cid, positionMs, updatedAt, listenDurationMs, sourceType, sourceId, sourceTitle, playbackMode)

private fun BvFavoriteBackup.toEntity(sortOrder: Int = this.sortOrder): BvFavoriteEntity =
    BvFavoriteEntity(bvid, title, author, authorMid, cover, durationMs, pageCount, addedAt, lastSyncedAt, sortOrder)

private fun BvPageBackup.toEntity(): BvFavoritePageEntity =
    BvFavoritePageEntity(bvid, cid, pageIndex, title, durationMs, firstFrame, order)

private fun HistoryBackup.toEntity(folderIdMap: Map<Long, Long>): HistoryEntity {
    val mappedSourceId = if (sourceType == HistoryEntity.SOURCE_FOLDER) {
        idOfFolder(sourceId, folderIdMap) ?: sourceId
    } else {
        sourceId.ifBlank { bvid }
    }
    return HistoryEntity(
        bvid = bvid,
        cid = cid,
        positionMs = positionMs,
        updatedAt = updatedAt,
        listenDurationMs = listenDurationMs,
        sourceType = sourceType,
        sourceId = mappedSourceId,
        sourceTitle = sourceTitle,
        // 旧备份缺字段为默认 0；异常 code 钳回合法模式，防手改备份把脏值写进库
        playbackMode = cn.debubu.tingbili.core.media.PlaybackMode.fromCode(playbackMode).code,
    )
}

private fun idOfFolder(sourceId: String, folderIdMap: Map<Long, Long>): String? =
    sourceId.toLongOrNull()?.let { folderIdMap[it] }?.toString()

private fun BiliSession.toBackup(): AuthBackup =
    AuthBackup(sessdata, biliJct, uid, userName, face, refreshToken, extras)

private fun AuthBackup.toSession(): BiliSession =
    BiliSession(sessdata, biliJct, uid, userName, face, refreshToken, extras)
