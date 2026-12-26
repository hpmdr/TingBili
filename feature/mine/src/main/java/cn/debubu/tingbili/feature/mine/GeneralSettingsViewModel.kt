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
    }
}
