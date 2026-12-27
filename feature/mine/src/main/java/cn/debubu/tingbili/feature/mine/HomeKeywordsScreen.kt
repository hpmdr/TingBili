package cn.debubu.tingbili.feature.mine

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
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
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeKeywordsScreen(
    onBack: () -> Unit,
    vm: GeneralSettingsViewModel = hiltViewModel(),
) {
    val saved by vm.homeKeywords.collectAsStateWithLifecycle()
    // 草稿与输入放 ViewModel：跨 600dp 旋转壳分支切换时 rememberSaveable 会丢，VM 实例保留
    LaunchedEffect(saved) { vm.syncHomeKeywordDraft(saved) }
    val draft = vm.keywordDraft ?: saved
    val newKeyword = vm.keywordInput
    val canSave = draft.isNotEmpty() && draft != saved
    TingBiliScaffold(
        topBar = {
            TingBiliTopAppBar(
                title = "首页推荐词",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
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
                // 矮窗（手机横屏）保持紧凑顶栏常驻，避免 IME 拉起后顶栏收起、保存按钮被状态栏遮住
                compactScrollAway = false,
            )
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
                fontScale = window.fontScale,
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
