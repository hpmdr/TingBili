package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 「本机音频解码器」独立页：MediaCodecList 实测 audio/ 解码器，仅展示定位用，不做厂商分支。 */
@HiltViewModel
class AudioDecodersViewModel @Inject constructor() : ViewModel() {

    private val _decoders = MutableStateFlow<List<cn.debubu.tingbili.core.media.AudioDecoderInfo>>(emptyList())
    val decoders: StateFlow<List<cn.debubu.tingbili.core.media.AudioDecoderInfo>> = _decoders.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    // 列表滚动位置挂 ViewModel：配置变化/横竖切换跨壳分支时 rememberSaveable 会丢，
    // 单列（S/H/回退）与宽内容右栏各自保留独立滚动位置。
    val narrowListState = LazyListState()
    val wideListState = LazyListState()

    init {
        // 启动时 AudioCapability 已汇总过一次，优先直接用，避免进页面又枚举一遍
        cn.debubu.tingbili.core.media.AudioCapability.state.value
            ?.let { _decoders.value = it.decoders }
        refresh()
    }

    /** 重读本机音频解码器（IO 线程枚举，失败置空不抛）。 */
    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            _decoders.value = try {
                cn.debubu.tingbili.core.media.AudioDecoderInspector.queryAudioDecoders()
            } catch (_: Exception) {
                emptyList()
            }
            _loading.value = false
        }
    }
}
