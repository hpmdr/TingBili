package cn.debubu.tingbili.feature.mine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.MiniPlayerClearance
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.TingBiliConfirmDialog
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes

/**
 * 三级页：首页推荐词（其他设置 → 推荐词进入唯一入口）。草稿编辑点保存落盘并返回。
 *
 * 布局（ADAPTIVE_REFLOW_PLAN §3 页 24 / §10.24）：
 * - S/M/2x：单列居中 max 640，当前推荐词卡 → 添加推荐词卡；
 * - L/XL 与 1.3x 及以下的 H：左右双卡（左 56/55% 当前词卡、右 44/45% 添加卡），两卡等高、整页单滚动；
 * - 顶栏「保存」TextButton 48dp 触达，矮窗常驻不收起；IME 由 `imePadding` + 整页滚动保证输入/添加/保存可达。
 * - 有未保存修改（草稿≠已保存或输入框未添加词）时，顶栏返回箭头与系统返回先弹丢弃确认：
 *   取消保留草稿，确认才退出；无改动返回、保存后返回不弹（L-06）。草稿不点保存不落库属预期。
 * - 常驻壳左栏/登录/B 站目的地与导航轨页签不经页内回调离开：由 app 壳层在点击时读同一 VM 的
 *   dirty 状态、先置待确认目标并复用本页这同一确认框（见 AppNavHost/MainTabsScaffold 壳层拦截），
 *   确认执行在下方按目标分发：分类走 onOpenSection、其余左栏目的地走 onOpenLeftDestination、
 *   页签走 onOpenTab（pop 回 MainTabs 后切 pager 的完整两步由壳执行体承接）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeKeywordsScreen(
    onBack: () -> Unit,
    onOpenSection: (SettingsSection) -> Unit = {},
    /** 非分类左栏目的地（登录/B 站列表/本地缓存）的确认后执行：由 app 壳的有守卫入口承接。 */
    onOpenLeftDestination: (MineLeftDestination) -> Unit = {},
    /** 轨/底栏页签的确认后执行（页号）：由 app 壳的无守卫执行体承接（先丢弃后切换，见下方顺序）。 */
    onOpenTab: (Int) -> Unit = {},
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val saved by vm.homeKeywords.collectAsStateWithLifecycle()
    // 草稿与输入放 ViewModel：跨 600dp 旋转壳分支切换时 rememberSaveable 会丢，VM 实例保留
    LaunchedEffect(saved) { vm.syncHomeKeywordDraft(saved) }
    val draft = vm.keywordDraft ?: saved
    val newKeyword = vm.keywordInput
    val canSave = draft.isNotEmpty() && draft != saved
    // 未保存判定单点（HomeKeywordsBackPolicy）：草稿≠已保存或输入框有未添加词。
    val dirty = isHomeKeywordsDirty(draft = draft, saved = saved, keywordInput = newKeyword)
    // 单一返回出口：单栏顶栏箭头走 scaffold onBack；双栏嵌入分支 PaneHeader 箭头/面包屑走
    // onOpenSection（SettingsWorkspace 嵌入分支），故两回调收敛同一判定：
    // dirty 先弹丢弃确认，确认后执行首次离开的目标（Back / onOpenSection），取消仅关弹层不改草稿。
    // 常驻壳左栏/轨页签不经本页回调：壳层点击时读同一 VM 的 dirty、先置待确认目标
    // 复用下方同一确认框，确认后分类仍回 onOpenSection、其余目的地回 onOpenLeftDestination、
    // 页签回 onOpenTab。
    val requestBack: () -> Unit = {
        when (resolveHomeKeywordsExitDecision(dirty)) {
            HomeKeywordsExitDecision.ExitNow -> onBack()
            HomeKeywordsExitDecision.ConfirmDiscard ->
                vm.requestDiscardKeywordsConfirm(HomeKeywordsDiscardTarget.Back)
        }
    }
    val guardedOnOpenSection: (SettingsSection) -> Unit = { section ->
        when (resolveHomeKeywordsExitDecision(dirty)) {
            HomeKeywordsExitDecision.ExitNow -> onOpenSection(section)
            HomeKeywordsExitDecision.ConfirmDiscard ->
                vm.requestDiscardKeywordsConfirm(
                    HomeKeywordsDiscardTarget.LeftDestination(MineLeftDestination.Section(section)),
                )
        }
    }
    // 系统返回与顶栏箭头同路；无改动时禁用本拦截、交回 NavHost 栈弹出。
    BackHandler(enabled = dirty) { requestBack() }
    // 页内确认浮层须与页面内容同根 Box（与存储页同一约束，否则弹层被遮）。
    Box(modifier = Modifier.fillMaxSize()) {
        SettingsSubpageScaffold(
            currentSection = SettingsSection.GENERAL,
            pageTitle = "首页推荐词",
            onBack = requestBack,
            onOpenSection = guardedOnOpenSection,
            actions = {
                TextButton(
                    onClick = {
                        vm.commitHomeKeywordDraft()
                        onBack()
                    },
                    enabled = canSave,
                    modifier = Modifier.heightIn(min = TingBiliDimens.minTouchTarget),
                ) { Text("保存") }
            },
        ) { innerPadding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                val window = LocalWindowLayout.current
                val layout = resolveHomeKeywordsLayout(
                    containerWidth = maxWidth,
                    allowsTextSplit = window.allowsTextSplit,
                    compactHeight = window.heightCompact,
                )
                val leftFraction = resolveHomeKeywordsLeftFraction(window.heightCompact)
                val contentMaxWidth = if (layout == HomeKeywordsLayout.TwoColumn) {
                    HOME_KEYWORDS_WIDE_MAX_WIDTH
                } else {
                    HOME_KEYWORDS_SINGLE_MAX_WIDTH
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .centeredContentWidth(contentMaxWidth)
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = TingBiliDimens.space4,
                            end = TingBiliDimens.space4,
                            top = TingBiliDimens.space3,
                            bottom = MiniPlayerClearance + TingBiliDimens.space4,
                        ),
                    verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
                ) {
                    if (layout == HomeKeywordsLayout.TwoColumn) {
                        // 左右两卡等高自适应：整页唯一滚动，无嵌套滚动；H 367dp 仍可整页滚
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
                        ) {
                            CurrentKeywordsCard(
                                draft = draft,
                                onRemove = vm::removeKeywordFromDraft,
                                modifier = Modifier
                                    .weight(leftFraction)
                                    .fillMaxHeight(),
                            )
                            AddKeywordCard(
                                value = newKeyword,
                                onValueChange = vm::updateKeywordInput,
                                onAdd = vm::addKeywordToDraft,
                                modifier = Modifier
                                    .weight(1f - leftFraction)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        CurrentKeywordsCard(
                            draft = draft,
                            onRemove = vm::removeKeywordFromDraft,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        AddKeywordCard(
                            value = newKeyword,
                            onValueChange = vm::updateKeywordInput,
                            onAdd = vm::addKeywordToDraft,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        if (vm.showDiscardKeywordsConfirm) {
            TingBiliConfirmDialog(
                title = "放弃未保存的修改？",
                text = "返回将丢弃未保存的推荐词修改（不会落盘）；已保存的推荐词不受影响。",
                confirmLabel = "放弃修改",
                destructive = true,
                onConfirm = {
                    val target = vm.pendingDiscardTarget ?: HomeKeywordsDiscardTarget.Back
                    // 先显式丢弃草稿再导航：下方回调（含壳层有守卫入口）随即读到 clean 直放行，
                    // 不依赖正被弹出条目的 VM 销毁时序；取消路径不走这里、草稿保留。
                    vm.discardHomeKeywordDraft()
                    when (target) {
                        HomeKeywordsDiscardTarget.Back -> onBack()
                        is HomeKeywordsDiscardTarget.LeftDestination -> {
                            val destination = target.destination
                            if (destination is MineLeftDestination.Section) {
                                onOpenSection(destination.section)
                            } else {
                                onOpenLeftDestination(destination)
                            }
                        }
                        is HomeKeywordsDiscardTarget.Tab -> onOpenTab(target.page)
                    }
                },
                onDismiss = { vm.clearDiscardKeywordsConfirm() },
            )
        }
    }
}

/** 推荐词卡统一底座：surfaceContainerLow / 圆角 20dp / 1dp 低海拔 / 内边距 16dp。 */
@Composable
private fun KeywordsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = modifier,
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TingBiliDimens.space4),
            verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space3),
        ) {
            content()
        }
    }
}

/** 当前推荐词卡：标题 + 数量 + FlowRow chips（点 chip 删除，至少保留一个由 VM 保证）；空时给提示。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrentKeywordsCard(
    draft: List<String>,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    KeywordsCard(modifier = modifier) {
        Text(
            text = "当前推荐词（${draft.size}）",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (draft.isEmpty()) {
            Text(
                text = "暂无推荐词",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
                verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
            ) {
                draft.forEach { keyword ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(keyword) },
                        label = {
                            Text(
                                text = keyword,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "删除 $keyword",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        shape = TingBiliShapes.full,
                        colors = InputChipDefaults.inputChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurface,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }
}

/** 添加推荐词卡：输入行（输入框 + 添加按钮）+ 规则说明；不实际保存（由顶栏「保存」提交草稿）。 */
@Composable
private fun AddKeywordCard(
    value: String,
    onValueChange: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    KeywordsCard(modifier = modifier) {
        Text(
            text = "添加推荐词",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text("添加推荐词") },
                singleLine = true,
                shape = TingBiliShapes.medium,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = onAdd,
                enabled = value.isNotBlank(),
                modifier = Modifier.heightIn(min = TingBiliDimens.minTouchTarget),
                shape = TingBiliShapes.large,
            ) { Text("添加") }
        }
        Text(
            text = "首页发现流按这些词轮换搜索；点词条删除至少保留一个。点右上保存后生效。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
