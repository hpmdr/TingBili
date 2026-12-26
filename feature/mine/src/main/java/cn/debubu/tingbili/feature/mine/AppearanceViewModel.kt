package cn.debubu.tingbili.feature.mine

import android.graphics.Color as AndroidColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.datastore.PreferencesRepository
import cn.debubu.tingbili.core.data.model.DarkMode
import cn.debubu.tingbili.core.data.model.DarkThemeStyle
import cn.debubu.tingbili.core.data.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AppearanceViewModel @Inject constructor(
    private val prefs: PreferencesRepository
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = prefs.themeMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.DEFAULT
    )
    val darkMode: StateFlow<DarkMode> = prefs.darkMode.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), DarkMode.FOLLOW_SYSTEM
    )
    val darkThemeStyle: StateFlow<DarkThemeStyle> = prefs.darkThemeStyle.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), DarkThemeStyle.DARK_GRAY
    )
    val customThemeColor: StateFlow<Int> = prefs.customThemeColor.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        PreferencesRepository.DEFAULT_THEME_COLOR
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setDarkMode(mode: DarkMode) {
        viewModelScope.launch { prefs.setDarkMode(mode) }
    }

    fun setDarkThemeStyle(style: DarkThemeStyle) {
        viewModelScope.launch { prefs.setDarkThemeStyle(style) }
    }

    fun setCustomThemeColor(color: Int) {
        viewModelScope.launch { prefs.setCustomThemeColor(color) }
    }

    /** 自定义取色浮层显隐与草稿：放 VM 以跨 600dp 壳分支/转屏保留（旋转不丢选色进度） */
    var showCustomSheet by mutableStateOf(false)
    var draftHue by mutableFloatStateOf(0f)
    var draftSaturation by mutableFloatStateOf(0f)
    var draftBrightness by mutableFloatStateOf(1f)
    var draftHexText by mutableStateOf("")
    var draftHexError by mutableStateOf(false)

    fun openCustomColorSheet(initialColor: Int) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(initialColor, hsv)
        draftHue = hsv[0]
        draftSaturation = hsv[1]
        draftBrightness = hsv[2].coerceAtLeast(0.15f)
        draftHexText = hexOf(draftHue, draftSaturation, draftBrightness)
        draftHexError = false
        showCustomSheet = true
    }

    fun closeCustomColorSheet() {
        showCustomSheet = false
    }

    fun syncDraft(h: Float, s: Float, v: Float) {
        draftHue = h.coerceIn(0f, 360f)
        draftSaturation = s.coerceIn(0f, 1f)
        draftBrightness = v.coerceIn(0.15f, 1f)
        draftHexText = hexOf(draftHue, draftSaturation, draftBrightness)
        draftHexError = false
    }

    fun updateHexInput(input: String) {
        val upper = input.uppercase().take(7)
        draftHexText = upper
        // 按有效位判：不带 # 输 6 位即完整（如 5B8DEF），避免 6 位无 # 卡住不解析
        if (upper.trim().removePrefix("#").length < 6) {
            draftHexError = false
        } else {
            val parsed = parseHexToHsv(upper)
            if (parsed != null) {
                syncDraft(parsed[0], parsed[1], parsed[2])
            } else {
                draftHexError = true
            }
        }
    }

    fun previewColor(): Int = hsvToArgb(draftHue, draftSaturation, draftBrightness)

    private fun hexOf(h: Float, s: Float, v: Float): String =
        String.format("#%06X", hsvToArgb(h, s, v) and 0xFFFFFF)
}
