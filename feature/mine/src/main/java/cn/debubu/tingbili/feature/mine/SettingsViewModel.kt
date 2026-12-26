package cn.debubu.tingbili.feature.mine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.SweepStyle
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.data.bilibili.dto.AudioQuality
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 字幕新三档（设置页顶部总开关；完整 / 均衡 / 省电）。
 * 由两个底层 pref 推导，不新增 key，零数据迁移：static 开→POWER_SAVER；否则 sweep 开→FULL；否则 BALANCED。
 * miniGradient 已退为独立通用开关，不再参与推导（老 ECO 用户的值原样保留）。
 */
enum class SubtitlePlaybackMode { FULL, BALANCED, POWER_SAVER }

/** 「播放设置」：步长 + 字幕字号 + 播放封面 + 随机与循环 + 睡眠偏好 + 解码开关 + 默认音质（播放页 ⋮→播放设置跳这里，唯一入口）。图片格式与推荐词在其他设置，缓存在存储设置。 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: PreferencesRepository,
) : ViewModel() {

    val stepSec: StateFlow<Int> = prefs.stepSec.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 15)
    fun setStep(v: Int) {
        viewModelScope.launch { prefs.setStep(v.coerceIn(5, 60)) }
    }

    /** 步长草稿弹层显隐与草稿值：放 VM 以跨 600dp 壳分支/转屏保留 */
    var showStepSheet by mutableStateOf(false)
    var stepDraft by mutableIntStateOf(15)

    fun openStepSheet(currentStep: Int) {
        stepDraft = currentStep.coerceIn(5, 60)
        showStepSheet = true
    }

    fun closeStepSheet() {
        showStepSheet = false
    }

    fun applyStepDraft() {
        setStep(stepDraft)
        showStepSheet = false
    }

    /** 随机播放方式（洗牌 / 纯随机；开关本身在播放列表里，不全局常开） */
    val randomPlayMode: StateFlow<RandomPlayMode> = prefs.randomPlayMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), RandomPlayMode.SHUFFLE
    )
    fun setRandomPlayMode(mode: RandomPlayMode) {
        viewModelScope.launch { prefs.setRandomPlayMode(mode) }
    }

    /**
     * 顺序模式播完队尾是否回头（App 级偏好）。只写 prefs，由 PlayerManager 订阅后
     * 与当前队列的播放模式一起下发，设置页不依赖播放器实例。
     * 纯随机下此开关不生效（纯随机本身就是无限循环，优先级更高）。
     */
    val loopAfterListEnd: StateFlow<Boolean> = prefs.loopAfterListEnd.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    fun setLoopAfterListEnd(enabled: Boolean) {
        viewModelScope.launch { prefs.setLoopAfterListEnd(enabled) }
    }

    /** 字幕字号四档（相对系数，跟随系统缩放；0.85 小 / 1.0 标准 / 1.15 大 / 1.3 特大） */
    val subtitleScale: StateFlow<Float> = prefs.subtitleScale
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1.1f)
    fun setSubtitleScale(v: Float) {
        viewModelScope.launch { prefs.setSubtitleScale(v) }
    }

    /** 全屏歌词锚点位置（10~55%，默认 33） */
    val fullscreenAnchorRatio: StateFlow<Int> = prefs.fullscreenAnchorRatio
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 33)
    fun setFullscreenAnchorRatio(v: Int) {
        viewModelScope.launch { prefs.setFullscreenAnchorRatio(v) }
    }

    /** 全屏当前行最小缩放（80~100%，默认 88） */
    val fullscreenScaleMin: StateFlow<Int> = prefs.fullscreenScaleMin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 88)
    fun setFullscreenScaleMin(v: Int) {
        viewModelScope.launch { prefs.setFullscreenScaleMin(v) }
    }

    /** 全屏歌词焦点半径（20~90%，默认 40） */
    val fullscreenFocusRadius: StateFlow<Int> = prefs.fullscreenFocusRadius
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 60)
    fun setFullscreenFocusRadius(v: Int) {
        viewModelScope.launch { prefs.setFullscreenFocusRadius(v) }
    }

    /** 全屏当前行最大缩放（100~130%，默认 114） */
    val fullscreenScaleMax: StateFlow<Int> = prefs.fullscreenScaleMax
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 115)
    fun setFullscreenScaleMax(v: Int) {
        viewModelScope.launch { prefs.setFullscreenScaleMax(v) }
    }

    /** 字幕行间距（小卡与全屏共用，dp 0~12，默认 2） */
    val subtitleLineSpacing: StateFlow<Int> = prefs.subtitleLineSpacing
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    fun setSubtitleLineSpacing(v: Int) {
        viewModelScope.launch { prefs.setSubtitleLineSpacing(v) }
    }

    /** 行内软边扫光（小卡与全屏共用，默认开，可关） */
    /** 扫光偏移（ms；正数提前、负数延后，默认提前 1000） */
    val karaokeSweepOffsetMs: StateFlow<Int> = prefs.karaokeSweepOffsetMs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 600)
    fun setKaraokeSweepOffsetMs(v: Int) {
        viewModelScope.launch { prefs.setKaraokeSweepOffsetMs(v) }
    }

    /** 扫光样式：经典=暗底粉扫；亮扫=主题底亮层（默认经典） */
    val sweepStyle: StateFlow<SweepStyle> = prefs.sweepStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SweepStyle.CLASSIC)
    fun setSweepStyle(style: SweepStyle) {
        viewModelScope.launch { prefs.setSweepStyle(style) }
    }

    /** 全屏视口上下渐隐（默认开） */
    val edgeFade: StateFlow<Boolean> = prefs.edgeFade
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    fun setEdgeFade(enabled: Boolean) {
        viewModelScope.launch { prefs.setEdgeFade(enabled) }
    }

    /** 全屏显示歌词锚线（默认关） */
    val showAnchorLine: StateFlow<Boolean> = prefs.showAnchorLine
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setShowAnchorLine(enabled: Boolean) {
        viewModelScope.launch { prefs.setShowAnchorLine(enabled) }
    }

    /** 小卡行间连续渐变（默认开） */
    val miniGradient: StateFlow<Boolean> = prefs.miniGradient
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)
    fun setMiniGradient(enabled: Boolean) {
        viewModelScope.launch { prefs.setMiniGradient(enabled) }
    }

    /** 静态歌词：无滚动/扫光动画，行切换直接闪现（默认关） */
    val staticLyrics: StateFlow<Boolean> = prefs.staticLyrics
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    fun setStaticLyrics(enabled: Boolean) {
        viewModelScope.launch { prefs.setStaticLyrics(enabled) }
    }

    /** 播放模式总开关：写两个底层 pref（进 POWER_SAVER 只置 static 位，sweep 原值保留，退出时自动回到之前档）。 */
    val playbackMode: StateFlow<SubtitlePlaybackMode> =
        combine(prefs.staticLyrics, prefs.karaokeSweep, ::playbackModeOf)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubtitlePlaybackMode.FULL)
    fun setPlaybackMode(mode: SubtitlePlaybackMode) {
        viewModelScope.launch {
            when (mode) {
                SubtitlePlaybackMode.FULL -> {
                    prefs.setKaraokeSweep(true)
                    prefs.setStaticLyrics(false)
                }
                SubtitlePlaybackMode.BALANCED -> {
                    prefs.setKaraokeSweep(false)
                    prefs.setStaticLyrics(false)
                }
                SubtitlePlaybackMode.POWER_SAVER -> prefs.setStaticLyrics(true)
            }
        }
    }

    val coverDisplayMode: StateFlow<CoverDisplayMode> = prefs.coverDisplayMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), CoverDisplayMode.BV_COVER
    )

    val singlePartUsesBvCover: StateFlow<Boolean> = prefs.singlePartUsesBvCover.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    fun setCoverDisplayMode(mode: CoverDisplayMode) {
        viewModelScope.launch { prefs.setCoverDisplayMode(mode) }
    }

    /** 仅在播放封面选择「BV 首帧」时作为子设置展示。 */
    fun setSinglePartUsesBvCover(enabled: Boolean) {
        viewModelScope.launch { prefs.setSinglePartUsesBvCover(enabled) }
    }

    /** 章节行显示队列序号（播放页/迷你条/通知栏同步；关掉只显示 P 名） */
    val showQueueNumber: StateFlow<Boolean> = prefs.showQueueNumber.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )
    fun setShowQueueNumber(v: Boolean) {
        viewModelScope.launch { prefs.setShowQueueNumber(v) }
    }

    /** 播放页常亮（默认关）：仅正在播放且停留在播放页（含全屏歌词）时保持亮屏 */
    val keepScreenOnInPlayer: StateFlow<Boolean> = prefs.keepScreenOnInPlayer.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )
    fun setKeepScreenOnInPlayer(v: Boolean) {
        viewModelScope.launch { prefs.setKeepScreenOnInPlayer(v) }
    }

    /** 睡眠定时「到点后播完本章再停」默认开关（落盘；播放页定时弹窗沿用，下次定时生效） */
    val sleepFinishChapter: StateFlow<Boolean> = prefs.sleepFinishChapter.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )
    fun setSleepFinishChapter(v: Boolean) {
        viewModelScope.launch { prefs.setSleepFinishChapter(v) }
    }

    /** DSP 音频卸载开关（默认开；切换后下一首生效；能否同时调速取决于本机 HAL，实测判定） */
    val audioOffload: StateFlow<Boolean> = prefs.audioOffload.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    /** 音频优先硬解开关（默认开；切换后下一首生效） */
    val audioHwDecode: StateFlow<Boolean> = prefs.audioHwDecode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), true
    )

    fun setAudioHwDecode(v: Boolean) {
        viewModelScope.launch { prefs.setAudioHwDecode(v) }
    }

    fun setAudioOffload(v: Boolean) {
        viewModelScope.launch { prefs.setAudioOffload(v) }
    }

    /**
     * 本次会话 offload 是否真的接管（来自 core:media 的实时探针）。
     * 设置页用它区分「开关已开」与「本机生效」——两者在 MTK/小米机型上经常不一致。
     */
    val offloadEverActive: StateFlow<Boolean> = cn.debubu.tingbili.core.media.AudioPipelineMonitor.offloadEverActive

    /** 当前实际解码器名（软解时有值，如 c2.android.aac.decoder；offload 生效时通常为 null） */
    val currentDecoderName: StateFlow<String?> = cn.debubu.tingbili.core.media.AudioPipelineMonitor.decoderName

    /** 默认音质偏好（默认标准 132K；未知值回落默认；切换后下一首生效） */
    val audioQuality: StateFlow<Int> = prefs.audioQuality.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), PreferencesRepository.DEFAULT_AUDIO_QUALITY
    )

    fun setAudioQuality(code: Int) {
        val safe = if (AudioQuality.isKnown(code)) code else AudioQuality.DEFAULT_CODE
        viewModelScope.launch { prefs.setAudioQuality(safe) }
    }
}

/** 底层双 pref → 播放模式（我的页与设置页共用，零 key 零迁移） */
internal fun playbackModeOf(static: Boolean, sweep: Boolean): SubtitlePlaybackMode = when {
    static -> SubtitlePlaybackMode.POWER_SAVER
    sweep -> SubtitlePlaybackMode.FULL
    else -> SubtitlePlaybackMode.BALANCED
}
