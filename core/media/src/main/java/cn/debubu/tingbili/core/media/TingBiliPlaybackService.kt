package cn.debubu.tingbili.core.media

import android.app.PendingIntent
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Audio-only foreground service. Single source of truth — no Surface, low memory.
 * Holds ExoPlayer + MediaSession for notification/lock-screen/BT/耳机线控.
 * 注入的 Player 为 @ServiceScoped，唯一释放点为 onDestroy。
 */
@AndroidEntryPoint
class TingBiliPlaybackService : MediaSessionService() {

    @Inject lateinit var player: Player
    @Inject lateinit var prefs: cn.debubu.tingbili.core.data.datastore.PreferencesRepository
    companion object {
        /** 通知点击 → 直达播放页（MainActivity 读取后消费，见 AppRootNavHost） */
        const val EXTRA_OPEN_PLAYER = "cn.debubu.tingbili.extra.OPEN_PLAYER"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null

    /**
     * 刚切完轨、播放器还没开始准备新曲（STATE_IDLE）。
     * 这期间轨道列表仍是上一曲的，拿它补格式等于把上一曲的采样率/声道挂到新曲上。
     * 新曲准备好（非 IDLE）后第一发 onTracksChanged 才放开，并清掉这个标记。
     */
    private var awaitingNewTrackFormat = false

    override fun onCreate() {
        super.onCreate()
        // If Hilt provided a plain Player (ExoPlayer), configure audio attributes.
        // Guard: only configure if player is ExoPlayer (our provider gives ExoPlayer).
        if (player is ExoPlayer) {
            (player as ExoPlayer).setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true // handleAudioFocus
            )
            (player as ExoPlayer).setHandleAudioBecomingNoisy(true)
            (player as ExoPlayer).setWakeMode(C.WAKE_MODE_NETWORK)
            applyOffloadLive()
            // 可观测性：offload 是否真正接管 + 实际解码器名（logcat 搜 TingBiliAudio）
            (player as ExoPlayer).addAudioOffloadListener(object : ExoPlayer.AudioOffloadListener {
                override fun onSleepingForOffloadChanged(sleepingForOffload: Boolean) {
                    Log.i("TingBiliAudio", "sleepingForOffload=$sleepingForOffload")
                    AudioPipelineMonitor.onOffloadSleepingChanged(sleepingForOffload)
                }

                override fun onOffloadedPlayback(offloadedPlayback: Boolean) {
                    Log.i("TingBiliAudio", "offloadedPlayback=$offloadedPlayback")
                    AudioPipelineMonitor.onOffloadedPlaybackChanged(offloadedPlayback)
                }
            })
            // 切歌即清 offload 粘性标记：新的一轨要等新的 offload/decoder 回调重建证据，
            // 否则上一轨的 true 会漏到下一轨（CPU 解码 + 解码器复用时无 init 回调纠正）。
            // decoderName 故意保留（复用场景下名字不变，清掉就补不回来）。
            (player as ExoPlayer).addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    AudioPipelineMonitor.onNewTrack()
                    // 切轨那一刻播放器里的轨道列表可能还是上一曲的：置位挡住，
                    // 等新轨真正选好（onTracksChanged 里出现新格式）再放开
                    awaitingNewTrackFormat = true
                }

                // 格式兜底：解码格式回调是**事件**，切轨后这一轮不一定发生（重新 prepare、
                // 错误重试、缓存直放、同格式复用都可能跳过）。而"现在正在播的字节是什么格式"
                // 是**状态**，播放器随时能答。
                // 判据是「与已记录的不同才写」而不是「没记录过才写」：同一集内音轨格式也可能变
                // （seek 到不同编码区间、换档后重新选轨），那种情况必须更新，否则面板会一直
                // 显示旧格式——比「读取中」更具欺骗性。
                override fun onTracksChanged(tracks: Tracks) {
                    // 切轨后播放器还没开始准备新曲时，这里的轨道列表仍是上一曲的：
                    // 拿它补格式等于把上一曲的采样率/声道挂到新曲上，必须跳过。
                    // 新曲准备好后一定会再回调一次，那时才采纳。
                    if (awaitingNewTrackFormat) {
                        val exoPlayer = player as ExoPlayer
                        if (exoPlayer.playbackState == Player.STATE_IDLE) return
                        awaitingNewTrackFormat = false
                    }
                    val format = tracks.groups.asSequence()
                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                        .filter { it.isSelected }
                        .mapNotNull { it.getTrackFormat(0) }
                        .firstOrNull() ?: return
                    // 与已记录的一样就不写：避免无意义地反复推状态。
                    // 注意判据是"不同才更新"而不是"没记录过才更新"——同一集内音轨格式
                    // 也可能变（seek 到不同编码区间、换档后重新选轨），那时必须跟着更新。
                    if (AudioPipelineMonitor.sameFormat(format, AudioPipelineMonitor.audioFormat.value)) return
                    AudioPipelineMonitor.onAudioFormatChanged(format)
                }
            })
            (player as ExoPlayer).addAnalyticsListener(object : AnalyticsListener {
                override fun onAudioDecoderInitialized(
                    eventTime: AnalyticsListener.EventTime,
                    decoderName: String,
                    initializationDurationMs: Long,
                    initializationError: Long,
                ) {
                    Log.i("TingBiliAudio", "audioDecoder=$decoderName")
                    AudioPipelineMonitor.onDecoderInitialized(decoderName)
                }

                override fun onAudioInputFormatChanged(
                    eventTime: AnalyticsListener.EventTime,
                    format: Format,
                    decoderReuseEvaluation: DecoderReuseEvaluation?,
                ) {
                    AudioPipelineMonitor.onAudioFormatChanged(format)
                    // 实测兜底：缓存直放时没人解析直链，解码格式是唯一还能用的实测来源。
                    // 只补「还不知道档位」的情况，不覆盖直链解析给出的准确档位（AAC 各档无法区分）。
                    val item = player.currentMediaItem ?: return
                    val parts = item.mediaId.split(':')
                    if (parts.size != 2) return
                    val bvid = parts[0]
                    val cid = parts[1].toLongOrNull() ?: return
                    if (AudioBitrateRegistry.codeOf(bvid, cid) != null) return
                    val inferred = AudioCodeInference.fromFormat(format) ?: return
                    Log.i("TingBiliAudio", "quality inferred from decoder format: $inferred (${format.sampleMimeType})")
                    // bitrate 可能是 LENGTH_UNSET(-1)：AudioBitrateRegistry.put 只认 >0，传 0 更直白
                    val bps = format.bitrate.takeIf { it != C.LENGTH_UNSET && it > 0 } ?: 0
                    AudioBitrateRegistry.put(bvid, cid, bps, inferred)
                }

                override fun onAudioUnderrun(
                    eventTime: AnalyticsListener.EventTime,
                    bufferSize: Int,
                    bufferSizeMs: Long,
                    elapsedSinceLastFeedMs: Long,
                ) {
                    // offload 断流的硬证据：进程被冻结/限流时 HAL 那边缓冲被抽空才会记
                    Log.i(
                        "TingBiliAudio",
                        "audioUnderrun buffer=${bufferSize}B ${bufferSizeMs}ms sinceLastFeed=${elapsedSinceLastFeedMs}ms"
                    )
                    AudioPipelineMonitor.onAudioUnderrun()
                }
            })
        }
        // 通知渠道显式定义（REVIEW_REPORT A-03）：渠道名/说明/重要级可控，用户能在通知设置里单独识别；
        // 旧渠道（Media3 默认 default_channel_id，名字是 App 名）清掉，避免设置里出现两条。
        ensureNotificationChannel()
        val notificationProvider = androidx.media3.session.DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_notification_channel)
            .build()
        // 单色品牌图标（1.11 的 Builder 没有该参数，只能建完再设）：默认是 Media3 播放三角，
        // 状态栏/锁屏里认不出是谁在播，且彩色自适应图标会被系统抹成一团。
        notificationProvider.setSmallIcon(R.drawable.ic_notification_playback)
        setMediaNotificationProvider(notificationProvider)
        // 点通知/锁屏卡片的「应用」区域要能回到 App：不设 sessionActivity 时默认 contentIntent 是 null（G-13）。
        // 用 getLaunchIntentForPackage 而不是直接引用 MainActivity，避免 core:media 反向依赖 app 模块。
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)?.apply {
            // P1：点通知应直达播放页，而不是回到上次的 tab
            putExtra(EXTRA_OPEN_PLAYER, true)
            addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val sessionActivity = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        mediaSession = MediaSession.Builder(this, player)
            .apply { sessionActivity?.let { setSessionActivity(it) } }
            .setCallback(TRUSTED_CONTROLLERS_ONLY)
            .build()
    }

    /**
     * offload 开关运行时下发: 创建时只定初始值(见 ServicePlayerModule), 这里监听开关变化实时重下发, 下一首生效.
     * 直接操作 Service 内的 ExoPlayer, 不走 MediaController(无对应会话命令).
     *
     * 策略与 ServicePlayerModule 保持一致：能力已知且全不支持时不下发 offload 请求。
     */
    private fun applyOffloadLive() {
        serviceScope.launch {
            prefs.audioOffload.collect { on ->
                val exo = player as? ExoPlayer ?: return@collect
                exo.trackSelectionParameters = exo.trackSelectionParameters
                    .buildUpon()
                    .setAudioOffloadPreferences(offloadPreferencesFor(on))
                    .build()
            }
        }
    }

    /** 按「用户意愿 × 本机能力」决定实际下发的 offload 参数。 */
    private fun offloadPreferencesFor(
        userEnabled: Boolean,
    ): TrackSelectionParameters.AudioOffloadPreferences {
        val anyFormatSupported = OffloadProbe.awaitCapability()?.values?.any { it }
        // 未探测完(null)按支持处理：ENABLED 是尽力而为，不支持会自动回落
        val request = userEnabled && (anyFormatSupported ?: true)
        return if (request) {
            TrackSelectionParameters.AudioOffloadPreferences.Builder()
                .setAudioOffloadMode(TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED)
                .setIsGaplessSupportRequired(true)
                .setIsSpeedChangeSupportRequired(false)
                .build()
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.DEFAULT
        }
    }

    /**
     * 服务需要 exported=true（系统 UI/蓝牙/车机要绑定），但不能对任意 App 开放会话能力：
     * 只接受本应用进程与系统信任的媒体控制器（SystemUI/蓝牙/车机），其余拒绝。
     */
    private val TRUSTED_CONTROLLERS_ONLY = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            if (isTrustedController(controller)) return super.onConnect(session, controller)
            return MediaSession.ConnectionResult.reject()
        }
    }

    private fun isTrustedController(controller: MediaSession.ControllerInfo): Boolean =
        controller.packageName == packageName || controller.isTrusted

    /** 常驻但不响铃（IMPORTANCE_LOW）：媒体控制要可见，但不能在播放时弹提示音 */
    private fun ensureNotificationChannel() {
        val nm = getSystemService(android.app.NotificationManager::class.java) ?: return
        val channel = android.app.NotificationChannel(
            CHANNEL_ID,
            getString(R.string.playback_notification_channel),
            android.app.NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.playback_notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
        runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        mediaSession?.release()
        player.release()
        serviceScope.cancel()
        super.onDestroy()
    }
}

private const val CHANNEL_ID = "tingbili_playback"
private const val LEGACY_CHANNEL_ID = "default_channel_id"
