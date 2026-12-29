package cn.debubu.tingbili.feature.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import cn.debubu.tingbili.core.biliui.BiliErrorBox
import cn.debubu.tingbili.core.biliui.BiliNoAuthGate
import cn.debubu.tingbili.core.data.Result
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.AppWindowLayout
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.BackNavIcon
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import cn.debubu.tingbili.data.bilibili.BiliRepository
import cn.debubu.tingbili.data.bilibili.auth.AuthRepository
import cn.debubu.tingbili.data.bilibili.dto.BiliFavFolder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class BiliFavoritesViewModel @Inject constructor(
    private val repo: BiliRepository,
    val auth: AuthRepository,
) : ViewModel() {

    val session = auth.sessionFlow

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** 目录是否已完成过一次加载（成功/失败均置 true，避免重建/重试循环自动重复请求）。 */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _folders = MutableStateFlow<List<BiliFavFolder>>(emptyList())
    val folders: StateFlow<List<BiliFavFolder>> = _folders.asStateFlow()

    private var loadJob: Job? = null
    private var loadGeneration = 0
    private var stateUid: Long? = null
    private var loadedUid: Long? = null
    private var loadingUid: Long? = null

    /**
     * 宽窗 List-Detail 当前选中的收藏夹 id（窄窗不消费）。
     * 存 VM：旋转/跨断点保持；null 表示未选，由页面解析为默认收藏夹 / 第一项。
     */
    var selectedFolderId: Long? by mutableStateOf(null)
        private set

    fun selectFolder(folderId: Long?) {
        selectedFolderId = folderId
    }

    /**
     * 组合进入/重建时调用：已为当前会话加载过则不再重跑，避免转屏重建把 _loading 重新置 true
     * 导致折叠自动进详情判定拿不到已加载目录；同会话在途请求也不重复发。
     * 注意新建 VM 时 _loading 初始为 true 不代表已有请求，首次仍必须加载（不看 _loading 判断）。
     */
    fun ensureLoaded() {
        val uid = auth.sessionFlow.value?.uid ?: return
        // 在途请求属于其它账号（A→B 切回 A）：必须重新 load() 取消旧请求并清状态，
        // 不能因 _loaded+loadedUid 命中 A 就直接返回，否则 B 的晚到响应会写串目录。
        if (loadJob?.isActive == true && loadingUid != uid) {
            load()
            return
        }
        if (_loaded.value && loadedUid == uid && stateUid == uid) return
        if (loadJob?.isActive == true && loadingUid == uid) return
        load()
    }

    /** 强制重新加载（顶栏刷新/错误重试）：显示 loading 并重拉目录；uid 变化时先清空旧账号状态。 */
    fun load() {
        val uid = auth.sessionFlow.value?.uid ?: return
        val gen = ++loadGeneration
        if (stateUid != uid) {
            // 切账号：立即清空旧账号缓存，避免新账号加载期间短暂展示上一账号目录/错误/选中夹；
            // 同 uid 的转屏/重组/强制刷新不清，保留已有目录与选中。
            stateUid = uid
            _folders.value = emptyList()
            _error.value = null
            _loaded.value = false
            loadedUid = null
            selectedFolderId = null
        }
        loadJob?.cancel()
        loadingUid = uid
        _loading.value = true
        _error.value = null
        loadJob = viewModelScope.launch {
            try {
                when (val result = repo.getAllFavFolders(uid)) {
                    is Result.Success -> if (gen == loadGeneration) _folders.value = result.data
                    is Result.Error -> if (gen == loadGeneration) {
                        _error.value = result.msg.ifBlank { "加载失败" }
                    }
                }
                // 成功/失败都算“已加载过”，避免 ensureLoaded 在错误页反复自动请求
                if (gen == loadGeneration) {
                    _loaded.value = true
                    loadedUid = uid
                }
            } finally {
                if (gen == loadGeneration) {
                    _loading.value = false
                    if (loadingUid == uid) loadingUid = null
                }
            }
        }
    }
}

/**
 * B 站收藏页：
 * - S/M（或 2x 回退）：沿用单列路由列表，点击收藏夹 `onFolderClick(id, title)` 进详情路由；
 * - L/H（panePolicy 双栏且 fontScale ≤1.3）：List-Detail —— 左栏 [BiliFavDirectoryPane]（稍后再看 +
 *   默认收藏夹 + 我创建的收藏夹），右栏 [BiliFavDetailPane]（视频列表 + 定位/分页，刷新仅在页级顶栏），
 *   顶栏「B站收藏 + 返回 + 刷新」：刷新目录并重载当前右栏；点收藏夹只切右栏不 push；
 *   未登录门禁保持 [BiliNoAuthGate]（居中限宽 420）。
 */
@Composable
fun BiliFavoritesScreen(
    onBack: () -> Unit,
    onFolderClick: (Long, String) -> Unit,
    onToviewClick: () -> Unit,
    onLogin: () -> Unit,
    onVideoClick: (String) -> Unit = {},
    vm: BiliFavoritesViewModel = hiltViewModel(),
    detailVm: BiliFavDetailViewModel = hiltViewModel(),
) {
    val session by vm.session.collectAsStateWithLifecycle()
    if (session == null) {
        BiliNoAuthGate(title = "B站收藏", onBack = onBack, onLogin = onLogin)
        return
    }

    LaunchedEffect(session?.uid) { vm.ensureLoaded() }
    val window = LocalWindowLayout.current
    // 宽屏三区嵌入（Q5/T4）：右面板已是「我的」域详情窗，页内不再自建收藏 List-Detail，
    // 强制单列清单（点收藏夹走 onFolderClick 压 D2 详情）；单栏/域外维持原双栏判据不变。
    val embedded = cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current
    val split = resolveBiliFavoritesWorkspaceSplit(window) && !embedded
    val folders by vm.folders.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val resolvedSelectedId = resolveBiliSelectedFolderId(vm.selectedFolderId, folders)

    // 跨断点裁决：只有曾在该路由活跃+RESUMED 见过 L/H 双栏，折叠到单栏时才自动进详情一次；
    // 被详情页覆盖期间旋转返回不补推，未登录/加载中/无有效选中不跳转，重组不重复 push。
    CollapseAutoOpenEffect(
        split = split,
        active = true,
        onCollapsed = {
            val targetId = biliAutoOpenTarget(
                split = split,
                loggedIn = session != null,
                loading = loading,
                selectedId = resolvedSelectedId,
                folders = folders,
            )
            if (targetId != null) {
                val title = folders.firstOrNull { it.id == targetId }?.title.orEmpty()
                onFolderClick(targetId, title)
            }
        },
    )

    if (split) {
        BiliFavoritesSplitScreen(
            window = window,
            onBack = onBack,
            onToviewClick = onToviewClick,
            onVideoClick = onVideoClick,
            vm = vm,
            detailVm = detailVm,
        )
    } else {
        BiliFavoritesSingleScreen(
            onBack = onBack,
            onFolderClick = onFolderClick,
            onToviewClick = onToviewClick,
            vm = vm,
        )
    }
}

@Composable
private fun BiliFavoritesSplitScreen(
    window: AppWindowLayout,
    onBack: () -> Unit,
    onToviewClick: () -> Unit,
    onVideoClick: (String) -> Unit,
    vm: BiliFavoritesViewModel,
    detailVm: BiliFavDetailViewModel,
) {
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val resolvedSelectedId = resolveBiliSelectedFolderId(vm.selectedFolderId, folders)

    // 默认选中默认收藏夹，没有则第一项；选中项被删后同样回退（只写 VM 状态，旋转保持）
    LaunchedEffect(folders, resolvedSelectedId) {
        if (folders.isNotEmpty() && vm.selectedFolderId != resolvedSelectedId) {
            vm.selectFolder(resolvedSelectedId)
        }
    }

    var refreshToken by remember { mutableIntStateOf(0) }

    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "B站收藏",
                navigationIcon = { BackNavIcon(onBack = onBack) },
                compactScrollAway = false,
                actions = {
                    IconButton(
                        onClick = {
                            refreshToken += 1
                            vm.load()
                            detailVm.load()
                        },
                        enabled = !loading,
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && folders.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                error != null && folders.isEmpty() -> BiliErrorBox(
                    message = error ?: "加载失败",
                    onRetry = { vm.load() },
                )

                else -> BiliFavoritesWorkspace(
                    window = window,
                    favoritesVm = vm,
                    detailVm = detailVm,
                    selectedFolderId = resolvedSelectedId,
                    refreshToken = refreshToken,
                    fallbackTitle = "收藏夹",
                    onSelectFolder = { vm.selectFolder(it.id) },
                    onToviewClick = onToviewClick,
                    onVideoClick = onVideoClick,
                )
            }
        }
    }
}

/** 窄窗单列（S/M 或 2x 回退）：收藏夹点击保持既有路由跳转。 */
@Composable
private fun BiliFavoritesSingleScreen(
    onBack: () -> Unit,
    onFolderClick: (Long, String) -> Unit,
    onToviewClick: () -> Unit,
    vm: BiliFavoritesViewModel,
) {
    val loading by vm.loading.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()

    val defaultFolder = folders.firstOrNull { it.isDefault }
    val createdFolders = folders.filterNot { it.isDefault }

    val refreshAction: @Composable () -> Unit = {
        IconButton(onClick = { vm.load() }, enabled = !loading) {
            Icon(Icons.Default.Refresh, contentDescription = "刷新")
        }
    }
    val body: @Composable (PaddingValues) -> Unit = { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                loading && folders.isEmpty() -> Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }

                error != null && folders.isEmpty() -> BiliErrorBox(
                    message = error ?: "加载失败",
                    onRetry = { vm.load() },
                )

                else -> LazyColumn(
                    modifier = Modifier.fillMaxHeight().centeredContentWidth(),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = 12.dp + MiniPlayerClearance,
                    ),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    item(key = "toview") {
                        Column {
                            ToviewEntry(onClick = onToviewClick)
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }

                    defaultFolder?.let { folder ->
                        item(key = "default_header") {
                            SectionTitle("默认收藏夹")
                        }
                        item(key = "default_${folder.id}") {
                            Column {
                                BiliFolderCard(
                                    folder = folder,
                                    onClick = { onFolderClick(folder.id, folder.title) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }

                    item(key = "created_header") {
                        SectionTitle("我创建的收藏夹")
                    }

                    if (createdFolders.isEmpty()) {
                        item(key = "created_empty") {
                            Text(
                                text = if (defaultFolder != null) {
                                    "还没有创建其他收藏夹"
                                } else {
                                    "暂无收藏夹"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                            )
                        }
                    } else {
                        items(createdFolders, key = { it.id }) { folder ->
                            Column {
                                BiliFolderCard(
                                    folder = folder,
                                    onClick = { onFolderClick(folder.id, folder.title) },
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }

                    if (error != null) {
                        item(key = "error_banner") {
                            Text(
                                text = "刷新失败：$error",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    // Q5/T4 嵌入右面板（D1 无箭头）：PaneHeader 承接标题 + 刷新动作位不变；单栏维持全幅顶栏不变。
    if (cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded.current) {
        cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold(
            title = "B站收藏",
            compact = LocalWindowLayout.current.heightCompact,
            trailing = refreshAction,
            content = body,
        )
    } else {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = "B站收藏",
                    navigationIcon = { BackNavIcon(onBack = onBack) },
                    compactScrollAway = false,
                    actions = { refreshAction() },
                )
            },
            content = body,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 18.dp, end = 16.dp, bottom = 6.dp),
    )
}

@Composable
private fun ToviewEntry(onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(TingBiliShapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.WatchLater,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("稍后再看", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "B站账号的稍后再看列表",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BiliFolderCard(folder: BiliFavFolder, onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BiliFolderCover(
                folder = folder,
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 9f),
                iconSize = 28.dp,
                shape = TingBiliShapes.small,
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = folder.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (folder.isDefault) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "默认",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    text = "${folder.count} 个视频",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
