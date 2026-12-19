package cn.debubu.tingbili.core.data.backup

import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    @Test
    fun `round trip keeps all sections and auth`() {
        val payload = BackupPayload(
            appVersion = "0.3.0",
            exportedAt = 123L,
            includesAuth = true,
            data = BackupData(
                settings = SettingsBackup(
                    stepSec = 30,
                    audioQuality = 30280,
                    coverDisplayMode = CoverDisplayMode.FIRST_FRAME.name,
                    singlePartUsesBvCover = true,
                    showQueueNumber = false,
                    fullscreenAnchorRatio = 45,
                    fullscreenFocusRadius = 55,
                    fullscreenScaleMin = 92,
                    fullscreenScaleMax = 120,
                    showAnchorLine = true,
                    karaokeSweep = false,
                    karaokeSweepOffsetMs = 1500,
                    sweepStyle = "BRIGHT",
                    edgeFade = false,
                    miniGradient = false,
                    homeKeywords = listOf("悬疑", "有声书"),
                    searchHistory = listOf("盗墓"),
                ),
                folders = listOf(FolderBackup(1, "我的最爱", isDefault = true)),
                tracks = listOf(TrackBackup(1, "BV1", 1001, "曲目", pageCount = 3, firstFrame = "https://first")),
                bvFavorites = listOf(BvFavoriteBackup("BV1", "合集")),
                bvPages = listOf(BvPageBackup("BV1", 1001, 1, "P1")),
                history = listOf(HistoryBackup("BV1", 1001, 5000, 1000, 3000, 0, "BV1", playbackMode = 2)),
                auth = AuthBackup("SESS", "JCT", 42, "user", extras = mapOf("buvid3" to "b3")),
            ),
        )

        val decoded = BackupCodec.decode(BackupCodec.encode(payload)).getOrThrow()
        assertEquals(payload, decoded)
    }

    @Test
    fun `rejects wrong format marker`() {
        val result = BackupCodec.decode("""{"format":"other","formatVersion":1,"data":{}}""")
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects newer format version`() {
        val raw = """{"format":"tingbili-backup","formatVersion":99,"data":{}}"""
        val result = BackupCodec.decode(raw)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("更高版本"))
    }

    @Test
    fun `ignores unknown fields for forward compatibility`() {
        val raw = """
            {
              "format": "tingbili-backup",
              "formatVersion": 1,
              "futureField": {"a": 1},
              "data": {
                "settings": {"stepSec": 20, "futureSetting": true},
                "folders": []
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw).getOrThrow()
        assertEquals(20, decoded.data.settings.stepSec)
    }

    @Test
    fun `old backup history without playbackMode decodes with default sequential`() {
        val raw = """
            {
              "format": "tingbili-backup",
              "formatVersion": 1,
              "data": {
                "history": [
                  {"bvid": "BV1", "cid": 1001, "positionMs": 5000, "updatedAt": 1000,
                   "listenDurationMs": 3000, "sourceType": 0, "sourceId": "BV1", "sourceTitle": "合集"}
                ]
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw).getOrThrow()
        val history = decoded.data.history.single()
        assertEquals(5000L, history.positionMs)
        assertEquals(0, history.playbackMode)
    }

    @Test
    fun `settings count covers every field without a manual list`() {
        val all = SettingsBackup(
            stepSec = 30,
            repeatMode = 1,
            loopAfterListEnd = true,
            randomPlayMode = 1,
            speed = 1.2f,
            subtitleScale = 1.1f,
            fullscreenAnchorRatio = 33,
            fullscreenScaleMin = 88,
            fullscreenFocusRadius = 60,
            fullscreenScaleMax = 115,
            subtitleLineSpacing = 2,
            karaokeSweep = true,
            karaokeSweepOffsetMs = 600,
            sweepStyle = "BRIGHT",
            edgeFade = false,
            miniGradient = false,
            staticLyrics = true,
            showAnchorLine = true,
            audioHwDecode = true,
            audioOffload = true,
            audioQuality = 30280,
            sleepFinishChapter = true,
            sleepLastMinutes = 60,
            themeMode = "system",
            customThemeColor = 0xFF112233.toInt(),
            darkMode = "dark",
            darkThemeStyle = "pure_black",
            imageFormat = "WEBP",
            coverDisplayMode = "FIRST_FRAME",
            singlePartUsesBvCover = false,
            showQueueNumber = false,
            keepScreenOnInPlayer = true,
            homeKeywords = listOf("悬疑"),
            cacheMaxMb = 2048,
            autoCheckUpdate = false,
            searchHistory = listOf("盗墓"),
        )
        assertTrue(all.hasAnyData())
        // 36 个字段里 searchHistory 单独展示/计数，设置项为 35。
        assertEquals(35, all.settingCount())
        assertFalse(SettingsBackup().hasAnyData())
        assertEquals(0, SettingsBackup().settingCount())
    }

    @Test
    fun `old backup with removed smooth scroll field still decodes`() {
        val raw = """
            {
              "format": "tingbili-backup",
              "formatVersion": 1,
              "data": {
                "settings": {"stepSec": 20, "smoothLyricScroll": false},
                "folders": []
              }
            }
        """.trimIndent()
        val decoded = BackupCodec.decode(raw).getOrThrow()
        assertEquals(20, decoded.data.settings.stepSec)
        assertEquals(null, decoded.data.settings.fullscreenFocusRadius)
    }
}
