package cn.debubu.tingbili.feature.mine

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.data.backup.BackupCodec
import cn.debubu.tingbili.core.data.backup.BackupPayload
import cn.debubu.tingbili.core.data.backup.BackupPreview
import cn.debubu.tingbili.core.data.backup.BackupStore
import cn.debubu.tingbili.core.data.backup.ImportMode
import cn.debubu.tingbili.core.data.backup.ImportResult
import cn.debubu.tingbili.core.data.backup.settingCount
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 「其他设置 → 备份与恢复」：导出/解析预览/合并或替换导入。 */
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val store: BackupStore,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    sealed interface UiState {
        data object Idle : UiState
        data object Working : UiState
        data class Exported(val fileName: String) : UiState
        data class Preview(val payload: BackupPayload, val preview: BackupPreview) : UiState
        data class Imported(val result: ImportResult) : UiState
        data class Error(val message: String) : UiState
    }

    private val _state = MutableStateFlow<UiState>(UiState.Idle)
    val state = _state.asStateFlow()

    // 弹层/开关状态放 ViewModel：手机横竖屏跨 600dp 切换壳分支后仍保留
    var includeAuth by mutableStateOf(false)
    var showReplaceConfirm by mutableStateOf(false)
        private set

    fun requestReplaceConfirm() {
        showReplaceConfirm = true
    }

    fun dismissReplaceConfirm() {
        showReplaceConfirm = false
    }

    fun confirmReplaceImport() {
        showReplaceConfirm = false
        confirmImport(ImportMode.REPLACE)
    }

    fun export(uri: Uri, includeAuth: Boolean) {
        if (_state.value == UiState.Working) return
        viewModelScope.launch {
            _state.value = UiState.Working
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val payload = store.export(includeAuth)
                    val text = BackupCodec.encode(payload)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("无法写入所选文件")
                }
            }
            _state.value = result.fold(
                onSuccess = { UiState.Exported(uri.lastPathSegment ?: "备份文件") },
                onFailure = { UiState.Error(it.message ?: "导出失败") },
            )
        }
    }

    fun parseImport(uri: Uri) {
        if (_state.value == UiState.Working) return
        viewModelScope.launch {
            _state.value = UiState.Working
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = readTextLimited(uri, MAX_FILE_CHARS)
                    BackupCodec.decode(text).getOrThrow()
                }
            }
            _state.value = result.fold(
                onSuccess = { UiState.Preview(it, it.toPreview()) },
                onFailure = { UiState.Error(it.message ?: "导入失败") },
            )
        }
    }

    fun confirmImport(mode: ImportMode) {
        val preview = _state.value as? UiState.Preview ?: return
        viewModelScope.launch {
            _state.value = UiState.Working
            val result = runCatching { store.import(preview.payload, mode) }
            _state.value = result.fold(
                onSuccess = { UiState.Imported(it) },
                onFailure = { UiState.Error(it.message ?: "导入失败，请检查当前数据后重试") },
            )
        }
    }

    fun dismissPreview() {
        showReplaceConfirm = false
        _state.value = UiState.Idle
    }

    fun reset() {
        showReplaceConfirm = false
        _state.value = UiState.Idle
    }

    private fun BackupPayload.toPreview(): BackupPreview {
        val data = data
        val settings = data.settings
        // 与导入逻辑保持一致：只有标记包含登录且确实有非空 SESSDATA 才会恢复登录。
        val willRestoreAuth = includesAuth && !data.auth?.sessdata.isNullOrBlank()
        return BackupPreview(
            appVersion = appVersion.ifBlank { "未知" },
            exportedAt = exportedAt,
            includesAuth = willRestoreAuth,
            folderCount = data.folders.size,
            trackCount = data.tracks.size,
            bvFavoriteCount = data.bvFavorites.size,
            historyCount = data.history.size,
            searchHistoryCount = settings.searchHistory?.size ?: 0,
            settingsCount = settings.settingCount(),
        )
    }

    /** 流式读取并限制字符数，避免误选超大文件时先把整个文件读进内存。 */
    private fun readTextLimited(uri: Uri, maxChars: Int): String {
        val reader = context.contentResolver.openInputStream(uri)?.bufferedReader()
            ?: error("无法读取所选文件")
        return reader.use { input ->
            val out = StringBuilder()
            val buffer = CharArray(8192)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (out.length + n > maxChars) error("备份文件过大")
                out.append(buffer, 0, n)
            }
            out.toString()
        }
    }

    private companion object {
        /** JSON 字符数上限，防止误选超大文件把内存打满。 */
        const val MAX_FILE_CHARS = 10 * 1024 * 1024
    }
}
