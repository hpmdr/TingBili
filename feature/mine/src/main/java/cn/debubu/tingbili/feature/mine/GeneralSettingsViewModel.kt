package cn.debubu.tingbili.feature.mine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.ImageFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 「其他设置」：B 站图片格式、首页推荐词（版本更新已迁到「关于」页）。 */
@HiltViewModel
class GeneralSettingsViewModel @Inject constructor(
    private val prefs: PreferencesRepository,
) : ViewModel() {

    val imageFormat: StateFlow<ImageFormat> = prefs.imageFormat.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ImageFormat.default()
    )

    fun setImageFormat(v: ImageFormat) {
        viewModelScope.launch { prefs.setImageFormat(v) }
    }

    /** 首页推荐词（设置页可增减，至少保留一个） */
    val homeKeywords: StateFlow<List<String>> = prefs.homeKeywords.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), PreferencesRepository.DEFAULT_HOME_KEYWORDS
    )

    fun addHomeKeyword(keyword: String) {
        val k = keyword.trim()
        if (k.isEmpty()) return
        viewModelScope.launch {
            val cur = homeKeywords.value
            if (k !in cur) prefs.setHomeKeywords(cur + k)
        }
    }

    fun removeHomeKeyword(keyword: String) {
        viewModelScope.launch {
            val cur = homeKeywords.value
            if (cur.size <= 1) return@launch // 至少保留一个
            prefs.setHomeKeywords(cur - keyword)
        }
    }

    /** 推荐词弹层使用草稿编辑，完成时一次性提交。 */
    fun setHomeKeywords(keywords: List<String>) {
        val cleaned = keywords
            .map(String::trim)
            .filter(String::isNotEmpty)
            .distinct()
            .ifEmpty { listOf(PreferencesRepository.DEFAULT_HOME_KEYWORDS.first()) }
        viewModelScope.launch { prefs.setHomeKeywords(cleaned) }
    }

    // 首页推荐词草稿放 ViewModel：手机横竖屏跨 600dp 会切换壳分支，
    // 页面级 rememberSaveable 会丢；且此处草稿本就不应提前落盘。
    var keywordDraft by mutableStateOf<List<String>?>(null)
        private set
    var keywordInput by mutableStateOf("")
        private set
    private var keywordDraftDirty = false

    fun syncHomeKeywordDraft(saved: List<String>) {
        val draft = keywordDraft
        if (draft == null || (!keywordDraftDirty && draft != saved)) {
            keywordDraft = saved
            keywordDraftDirty = false
        }
    }

    fun updateKeywordInput(value: String) {
        keywordInput = value
    }

    fun addKeywordToDraft() {
        val keyword = keywordInput.trim()
        if (keyword.isNotEmpty()) {
            val draft = keywordDraft.orEmpty()
            if (keyword !in draft) {
                keywordDraft = draft + keyword
                keywordDraftDirty = true
            }
        }
        keywordInput = ""
    }

    fun removeKeywordFromDraft(keyword: String) {
        val draft = keywordDraft ?: return
        if (draft.size > 1) {
            keywordDraft = draft - keyword
            keywordDraftDirty = true
        }
    }

    fun commitHomeKeywordDraft() {
        keywordDraft?.let(::setHomeKeywords)
        keywordDraft = null
        keywordInput = ""
        keywordDraftDirty = false
        clearDiscardKeywordsConfirm()
    }

    /**
     * 当前是否有未保存修改（壳层拦截单点读数）：草稿（null 按已保存回退，与页内
     * `draft = vm.keywordDraft ?: saved` 同口径）≠已保存或输入框有未添加词。
     * 纯内存读数，不订阅流——调用方在点击回调里同步读取，不产生组合期重组订阅。
     */
    fun hasUnsavedHomeKeywordChanges(): Boolean {
        val savedState = homeKeywords.value
        val draft = keywordDraft ?: savedState
        return isHomeKeywordsDirty(draft = draft, saved = savedState, keywordInput = keywordInput)
    }

    // 未保存修改的丢弃确认状态与草稿同放 VM：跨壳分支切换（600dp）/旋转重组不丢弹层。
    var showDiscardKeywordsConfirm by mutableStateOf(false)
        private set

    /** 确认后要执行的首次离开目标（普通返回 / 左栏主级目的地，见 [HomeKeywordsDiscardTarget]）。 */
    var pendingDiscardTarget by mutableStateOf<HomeKeywordsDiscardTarget?>(null)
        private set

    /**
     * 请求显示丢弃确认（dirty 时离开前调用，页内回调与 app 壳层左栏共用）。
     * 已在确认中时不覆盖待执行目标：确认框打开期间系统返回/左栏连按只应等用户选择，
     * 不能改掉首次离开的目标（取消留页、确认执行首次目标的语义不变）。
     */
    fun requestDiscardKeywordsConfirm(target: HomeKeywordsDiscardTarget) {
        if (showDiscardKeywordsConfirm) return
        pendingDiscardTarget = target
        showDiscardKeywordsConfirm = true
    }

    /** 关闭确认框并清空待执行目标：取消仅清状态不改草稿；确认执行退出前、保存提交后同样调用。 */
    fun clearDiscardKeywordsConfirm() {
        showDiscardKeywordsConfirm = false
        pendingDiscardTarget = null
    }

    /**
     * 确认丢弃：显式重置草稿与输入并清确认态（不落盘）。随后页面以已保存列表回退显示、
     * 同步回调亦随即放行——正确性不依赖条目 VM 必然被导航销毁这一隐式约定
     * （与 [commitHomeKeywordDraft] 同形，仅不写存储）。
     */
    fun discardHomeKeywordDraft() {
        keywordDraft = null
        keywordInput = ""
        keywordDraftDirty = false
        clearDiscardKeywordsConfirm()
    }
}
