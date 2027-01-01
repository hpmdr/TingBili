package cn.debubu.tingbili.feature.mine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.SimpleCache
import cn.debubu.tingbili.core.data.repository.HistoryRepository
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.CoverDisplayMode
import cn.debubu.tingbili.core.data.model.DarkMode
import cn.debubu.tingbili.core.data.model.ImageFormat
import cn.debubu.tingbili.core.data.model.RandomPlayMode
import cn.debubu.tingbili.core.data.model.ThemeMode
import cn.debubu.tingbili.core.ui.component.darkModeAfterToggle
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.auth.BiliSession
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Calendar
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 「我的」页数据：
 * - 历史数 = 今日新增条数；缓存 = 音频缓存实际占用
 * - 听视频累计时长暂无数据源，未登录态头部显示引导文案
 */
@HiltViewModel
class MeViewModel @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val prefs: PreferencesRepository,
    private val audioCache: SimpleCache,
    private val auth: AuthRepository
) : ViewModel() {

    val session = auth.sessionFlow

    private companion object {
        /** 失效提示置位到跳登录页的短延迟（给提示进队一帧；≤200ms，用户基本无感，单测虚拟时钟可推进）。 */
        const val LOGIN_INVALID_NAVIGATE_DELAY_MS = 150L
    }

    /** 「退出登录」确认弹层显隐：放 VM 以跨 600dp 壳分支/转屏保留，避免误触草稿态丢失 */
    var showLogoutConfirm by mutableStateOf(false)

    fun logout() {
        showLogoutConfirm = false
        viewModelScope.launch { auth.logout() }
    }

    /** 一次性提示（与 favorites/detail 同款：界面经 TingBiliMessageBus 显示后调 [consumeMessage] 清掉）。 */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    /** 账号头登录态校验在途标记：校验中账号头禁用点击（由各消费叶子订阅后传 enabled）。 */
    private val _checkingLoginValidity = MutableStateFlow(false)
    val checkingLoginValidity: StateFlow<Boolean> = _checkingLoginValidity.asStateFlow()

    private var checkLoginValidityJob: Job? = null

    /**
     * 登录态校验注入点（单测 seam，同 LoginViewModel.clock 惯例；`checkLoginValidity` 非 open 无法子类覆写）：
     * 生产走 [AuthRepository.checkLoginValidity] 三态（success 内布尔 / failure），不默认改数据层。
     */
    internal var loginValidityChecker: suspend () -> Result<Boolean> = { auth.checkLoginValidity() }

    /**
     * 账号头点按分发（横屏紧凑头与竖屏渐变头共用单点）：
     * 未登录直接走原登录入口 [onOpenLogin]，不发校验请求；已登录走 [checkLoginValidity]。
     */
    fun onAccountHeaderClick(isLoggedIn: Boolean, onOpenLogin: () -> Unit) {
        if (!isLoggedIn) {
            onOpenLogin()
            return
        }
        checkLoginValidity(onOpenLogin)
    }

    /**
     * 已登录点头校验当前登录态（L-04/L-26）：在途单飞（Job 活跃时重复点击直接吞掉，不重发请求）；
     * 有效仅提示正常、明确失效先置位提示、短延迟待页面把提示送入全局总线后才走 [onSessionInvalid]
     * 引导登录页（只跳一次，不清本地登录态，清态留既有失效路径）、failure 按网络不确定仅提示、绝不跳页/登出。
     */
    private fun checkLoginValidity(onSessionInvalid: () -> Unit) {
        if (checkLoginValidityJob?.isActive == true) return
        checkLoginValidityJob = viewModelScope.launch {
            _checkingLoginValidity.value = true
            try {
                val result = try {
                    loginValidityChecker()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                when (result.getOrNull()) {
                    true -> _message.value = "登录状态正常"
                    false -> {
                        _message.value = "登录已失效，请重新登录"
                        // 先给页面一帧把提示消费进全局总线（TingBiliMessageBus），再跳登录页：
                        // 竖屏登录路由会替换「我的」页，同帧跳转可能拆掉提示出口导致提示丢失/迟到。
                        delay(LOGIN_INVALID_NAVIGATE_DELAY_MS)
                        onSessionInvalid()
                    }
                    null -> _message.value = "登录状态校验失败，请检查网络"
                }
            } finally {
                _checkingLoginValidity.value = false
            }
        }
    }

    val darkMode: StateFlow<DarkMode> = prefs.darkMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), DarkMode.FOLLOW_SYSTEM
    )

    /** 设置入口动态副标题用：播放步长 / 字幕模式 / 音质偏好 / 图片格式 / 推荐词 / 缓存上限 / 主题模式（其他设置） */
    val stepSec: StateFlow<Int> = prefs.stepSec.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), 15
    )
    /** 我的页播放设置副标题用：与设置页同一推导 */
    val subtitlePlaybackMode: StateFlow<SubtitlePlaybackMode> =
        combine(prefs.staticLyrics, prefs.karaokeSweep, ::playbackModeOf)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubtitlePlaybackMode.FULL)
    val audioQuality: StateFlow<Int> = prefs.audioQuality.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), PreferencesRepository.DEFAULT_AUDIO_QUALITY
    )
    val imageFormat: StateFlow<ImageFormat> = prefs.imageFormat.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ImageFormat.default()
    )
    /** 首页推荐词数量（其他设置副标题用） */
    val homeKeywords: StateFlow<List<String>> = prefs.homeKeywords.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), PreferencesRepository.DEFAULT_HOME_KEYWORDS
    )
    /** 音频缓存上限（存储副标题用） */
    val cacheMaxMb: StateFlow<Int> = prefs.cacheMaxMb.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), PreferencesRepository.DEFAULT_CACHE_MAX_MB
    )
    val themeMode: StateFlow<ThemeMode> = prefs.themeMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DEFAULT
    )
    /** 宽窗概览「播放设置」摘要用：封面来源 / 随机方式 / 播完是否循环（只读偏好，不新增数据 key） */
    val coverDisplayMode: StateFlow<CoverDisplayMode> = prefs.coverDisplayMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), CoverDisplayMode.BV_COVER
    )
    val randomPlayMode: StateFlow<RandomPlayMode> = prefs.randomPlayMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), RandomPlayMode.SHUFFLE
    )
    val loopAfterListEnd: StateFlow<Boolean> = prefs.loopAfterListEnd.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), false
    )

    /** 头部明暗快捷切换：目标档位与轨底钮共用 core:ui 单点 [darkModeAfterToggle]（同一偏好源）。 */
    fun toggleDarkMode(currentEffectiveDark: Boolean) {
        viewModelScope.launch { prefs.setDarkMode(darkModeAfterToggle(currentEffectiveDark)) }
    }

    /** 本地累计收听时长（ms），无需登录 */
    val totalListenMs: StateFlow<Long> = historyRepository.observeTotalListenMs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    /** 今日零点（VM 存续期只算一次，跨天重进页面即刷新；DB 侧 COUNT，不拉全表） */
    private val todayStart: Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val historyTodayCount: StateFlow<Int> = historyRepository.observeTodayCount(todayStart)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    init {
        refreshCache()
    }

    fun refreshCache() {
        viewModelScope.launch {
            _cacheBytes.value = try {
                audioCache.cacheSpace
            } catch (_: Exception) { 0L }
        }
    }
}
