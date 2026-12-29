package cn.debubu.tingbili.feature.mine

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.debubu.tingbili.core.ui.adaptive.LocalWindowLayout
import cn.debubu.tingbili.core.ui.component.EmbeddedPaneScaffold
import cn.debubu.tingbili.core.ui.component.LocalSettingsEmbedded
import cn.debubu.tingbili.core.ui.component.TingBiliPrimarySegmentColors
import cn.debubu.tingbili.core.ui.component.TingBiliScaffold
import cn.debubu.tingbili.core.ui.component.TingBiliSegmentOption
import cn.debubu.tingbili.core.ui.component.TingBiliSlidingSegmentedRow
import cn.debubu.tingbili.core.ui.component.TingBiliTopAppBar
import cn.debubu.tingbili.core.ui.theme.QrCodeBorder
import cn.debubu.tingbili.core.ui.theme.QrCodeError
import cn.debubu.tingbili.core.ui.theme.QrCodeOnSurface
import cn.debubu.tingbili.core.ui.theme.QrCodeOnSurfaceVariant
import cn.debubu.tingbili.core.ui.theme.QrCodeSuccess
import cn.debubu.tingbili.core.ui.theme.QrCodeSurface
import cn.debubu.tingbili.core.ui.component.centeredContentWidth
import cn.debubu.tingbili.core.ui.theme.QrCodeBorder
import cn.debubu.tingbili.core.ui.theme.QrCodeSurface
import cn.debubu.tingbili.core.ui.theme.TingBiliDimens
import cn.debubu.tingbili.core.ui.theme.TingBiliElevation
import cn.debubu.tingbili.core.ui.theme.TingBiliShapes
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 登录页：扫码（默认/主路径）+ 短信 + 密码 + Cookie 导入（兜底）。
 *
 * 版式（ADAPTIVE_REFLOW_PLAN §3 页 27 / §10.27）：
 * - Single（S/M/2x/窄 H/IME 弹出）：居中单列 max 520（H 紧凑 480），Hero → 方式切换 + 表单卡 → 本地凭证提示；
 * - Wide（L，≥840dp 非矮窗）：左 42%（max 420）品牌侧栏 + 右登录卡（max 480）垂直居中；
 * - CompactWide（H，≥720dp 未弹 IME）：左 260–300dp 精简品牌侧栏 + 右登录卡 max 480；
 *   IME 弹出/2x 字体/窄窗回退单列（隐藏左栏）。
 * 卡片与输入框统一 TingBiliShapes + 主题角色；二维码白卡走 QrCodeSurface/QrCodeBorder Token。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onSuccess: () -> Unit,
    vm: LoginViewModel = hiltViewModel(),
    autoStartQr: Boolean = true,
) {
    val session by vm.session.collectAsStateWithLifecycle()
    LaunchedEffect(session) {
        if (session != null) onSuccess()
    }
    // 转屏/折叠屏展开/进程重建后保留当前 tab；跨壳分支由 VM 承担
    val tab = vm.tab
    DisposableEffect(Unit) {
        onDispose { vm.stopQr() }
    }

    // 扫码取码统一走这里（初次进入/切回），避免重复生成浪费请求
    // 切走扫码页即停轮询（省请求、防风控）；切回 resumeQr：有效续跑、失效重取
    LaunchedEffect(tab, autoStartQr) {
        if (!autoStartQr) return@LaunchedEffect
        if (tab == QR_TAB) {
            vm.resumeQr()
        } else {
            vm.stopQr()
        }
    }
    val loginBody: @Composable (PaddingValues) -> Unit = { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            val window = LocalWindowLayout.current
            val compactHeight = window.heightCompact
            val imeVisible = WindowInsets.isImeVisible
            val mode = resolveLoginLayout(
                containerWidth = maxWidth,
                compactHeight = compactHeight,
                allowsTextSplit = window.allowsTextSplit,
            )
            if (mode == LoginLayoutMode.Single) {
                LoginSingleLayout(vm = vm, tab = tab, compactHeight = compactHeight)
            } else {
                // H 弹出 IME 只隐藏左品牌栏，登录卡留在同一组合槽位，避免输入焦点丢失导致键盘抖动
                val hideBrand = shouldHideLoginBrandPane(mode, imeVisible)
                LoginWideLayout(
                    mode = mode,
                    hideBrand = hideBrand,
                    leftWidth = if (hideBrand) 0.dp else resolveLoginLeftPaneWidth(maxWidth, mode),
                    vm = vm,
                    tab = tab,
                )
            }
            val gee by vm.gee.collectAsStateWithLifecycle()
            (gee as? LoginViewModel.GeeUi.Showing)?.let { showing ->
                GeetestDialog(
                    gt = showing.gt,
                    challenge = showing.challenge,
                    onSuccess = { validate, seccode, challenge ->
                        vm.onGeeResult(validate, seccode, challenge)
                    },
                    onCancel = { vm.onGeeCancel() },
                )
            }
        }
    }
    // Q5/T4：宽屏入三区右面板（D1 无箭头，PaneHeader 承接标题，安全区/IME 作用域限右面板）；
    // 单栏维持全幅独立页 + 返回箭头顶栏不变。四表单/扫码状态机/VM 零改。
    if (LocalSettingsEmbedded.current) {
        EmbeddedPaneScaffold(
            title = "登录哔哩哔哩",
            compact = LocalWindowLayout.current.heightCompact,
            content = loginBody,
        )
    } else {
        TingBiliScaffold(
            topBar = {
                TingBiliTopAppBar(
                    title = "登录哔哩哔哩",
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    compactScrollAway = false,
                )
            },
            content = loginBody,
        )
    }
}

/** 单列（S/M/2x/窄 H/IME 弹出）：居中 max 520（矮窗 480），可滚 + 底部安全区。 */
@Composable
private fun LoginSingleLayout(
    vm: LoginViewModel,
    tab: Int,
    compactHeight: Boolean,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = if (compactHeight) LOGIN_CARD_MAX_WIDTH else LOGIN_SINGLE_MAX_WIDTH)
                .fillMaxWidth()
                .padding(
                    start = TingBiliDimens.space4,
                    end = TingBiliDimens.space4,
                    top = if (compactHeight) TingBiliDimens.space2 else TingBiliDimens.space3,
                    bottom = if (compactHeight) TingBiliDimens.space4 else TingBiliDimens.space8,
                ),
            verticalArrangement = Arrangement.spacedBy(
                if (compactHeight) TingBiliDimens.space3 else TingBiliDimens.space4
            ),
        ) {
            // 矮窗（手机横屏）优先保证表单与二维码首屏完整，隐藏装饰性 Hero
            if (!compactHeight) LoginHero()
            LoginCard(compact = compactHeight) {
                LoginMethodSwitch(selected = tab, onSelect = { vm.tab = it })
                when (tab) {
                    QR_TAB -> QrContent(vm, compact = compactHeight)
                    SMS_TAB -> SmsContent(vm)
                    PASSWORD_TAB -> PasswordContent(vm)
                    else -> CookieContent(vm)
                }
            }
            LocalOnlyHint()
        }
    }
}

/** 双栏（Wide/CompactWide）：左品牌侧栏 + 右登录卡垂直居中。 */
@Composable
private fun LoginWideLayout(
    mode: LoginLayoutMode,
    hideBrand: Boolean,
    leftWidth: Dp,
    vm: LoginViewModel,
    tab: Int,
) {
    val compact = mode == LoginLayoutMode.CompactWide
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .centeredContentWidth(LOGIN_WIDE_MAX_WIDTH),
    ) {
        if (!hideBrand) {
            LoginBrandPanel(
                compact = compact,
                modifier = Modifier
                    .width(leftWidth)
                    .fillMaxHeight(),
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            val viewportHeight = maxHeight
            // R5: 不用可滚 Column + Arrangement.Center（内容超视口时居中溢出顶部、滚动不可达）；
            // 改外层滚动 Box + 内层 heightIn(min=视口) 居中：短内容视口内居中，高内容随卡长高完整可滚
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = viewportHeight)
                        .padding(
                            horizontal = TingBiliDimens.space4,
                            vertical = if (compact) TingBiliDimens.space4 else TingBiliDimens.space6,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    LoginCard(
                        compact = compact,
                        modifier = Modifier.widthIn(max = LOGIN_CARD_MAX_WIDTH),
                    ) {
                        LoginMethodSwitch(selected = tab, onSelect = { vm.tab = it })
                        when (tab) {
                            QR_TAB -> QrContent(vm, compact = compact)
                            SMS_TAB -> SmsContent(vm)
                            PASSWORD_TAB -> PasswordContent(vm)
                            else -> CookieContent(vm)
                        }
                    }
                }
            }
        }
    }
}

// ── 品牌区 / 侧栏 ──────────────────────────────────────

private const val BRAND_GRADIENT_START_ALPHA = 0.55f

/** S/M 顶部紧凑品牌区：48dp 主题圆 + 标题/副标题（原文案保留）。 */
@Composable
private fun LoginHero() {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Headphones,
                contentDescription = null,
                tint = scheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.width(TingBiliDimens.space3))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "登录解锁高音质与字幕",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            Text(
                text = "同步收藏 · 历史 · 稍后再看",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 宽窗左侧品牌/价值侧栏：柔和主题色渐变整栏；耳机图标 + 标题 + 副标题 + 底部本地凭证提示。
 * 不新增功能文案；内容超出一屏可内部滚动，短内容底部提示贴底。
 */
@Composable
private fun LoginBrandPanel(
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val brush = remember(scheme.primaryContainer, scheme.surfaceContainerLow, scheme.surface) {
        Brush.verticalGradient(
            colors = listOf(
                scheme.primaryContainer.copy(alpha = BRAND_GRADIENT_START_ALPHA),
                scheme.surfaceContainerLow,
                scheme.surface,
            ),
        )
    }
    BoxWithConstraints(modifier = modifier.background(brush)) {
        val viewportHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .navigationBarsPadding()
                .padding(
                    horizontal = if (compact) TingBiliDimens.space4 else TingBiliDimens.space6,
                    vertical = if (compact) TingBiliDimens.space4 else TingBiliDimens.space6,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(
                    if (compact) TingBiliDimens.space3 else TingBiliDimens.space4
                ),
            ) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 48.dp else 64.dp)
                        .clip(CircleShape)
                        .background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = scheme.onPrimaryContainer,
                        modifier = Modifier.size(if (compact) 24.dp else 32.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space2)) {
                    Text(
                        text = "登录解锁高音质与字幕",
                        style = if (compact) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "同步收藏 · 历史 · 稍后再看",
                        style = if (compact) {
                            MaterialTheme.typography.bodySmall
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            LocalOnlyHint(modifier = Modifier.padding(top = TingBiliDimens.space4))
        }
    }
}

// ── 登录方式切换 ──────────────────────────────────────

private data class LoginMethod(
    val label: String,
    val icon: ImageVector,
    val index: Int,
)

private val LOGIN_METHODS = listOf(
    LoginMethod("扫码", Icons.Filled.QrCodeScanner, QR_TAB),
    LoginMethod("短信", Icons.Filled.Sms, SMS_TAB),
    LoginMethod("密码", Icons.Filled.Key, PASSWORD_TAB),
    LoginMethod("Cookie", Icons.Filled.Cookie, COOKIE_TAB),
)

/** 登录方式切换：四段图标+文字，弹性滑动走全局 TingBiliSlidingSegmentedRow（Tab 角色保持不变）。 */
@Composable
private fun LoginMethodSwitch(selected: Int, onSelect: (Int) -> Unit) {
    TingBiliSlidingSegmentedRow(
        options = LOGIN_METHODS.map { method ->
            TingBiliSegmentOption(method.index, method.label, icon = method.icon)
        },
        selected = selected,
        onSelect = onSelect,
        colors = TingBiliPrimarySegmentColors().copy(
            track = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        role = Role.Tab,
        trackRadius = TingBiliDimens.space3,
        internalPadding = TingBiliDimens.space1,
        gap = TingBiliDimens.space1,
        segmentHeight = TingBiliDimens.space12,
        titleTextStyle = MaterialTheme.typography.labelMedium,
    )
}

// ── 表单卡片骨架 ──────────────────────────────────────

@Composable
private fun LoginCard(
    compact: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = TingBiliShapes.xLarge,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = TingBiliElevation.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TingBiliDimens.space4),
            verticalArrangement = Arrangement.spacedBy(
                if (compact) TingBiliDimens.space3 else TingBiliDimens.space4
            ),
            content = content,
        )
    }
}

/** 统一错误条：比裸露红字更好定位，也不打断阅读节奏。 */
@Composable
private fun ErrorNotice(message: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.medium)
            .background(scheme.errorContainer)
            .border(1.dp, scheme.error.copy(alpha = 0.18f), TingBiliShapes.medium)
            .padding(
                horizontal = TingBiliDimens.space3,
                vertical = TingBiliDimens.space2,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = scheme.onErrorContainer,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(TingBiliDimens.space2))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onErrorContainer,
        )
    }
}

@Composable
private fun HelperText(text: String, center: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
        modifier = if (center) Modifier.fillMaxWidth() else Modifier,
    )
}

@Composable
private fun PrimaryActionButton(
    text: String,
    loading: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TingBiliDimens.minTouchTarget),
        enabled = enabled && !loading,
        shape = TingBiliShapes.large,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalContentColor.current,
            )
            Spacer(Modifier.width(TingBiliDimens.space2))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun LocalOnlyHint(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Lock,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(TingBiliDimens.space1))
            Text(
                "凭证仅加密保存在本机",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(TingBiliDimens.space1))
        Text(
            "第三方非官方客户端 · AGPLv3 开源",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
        )
    }
}

/** 表单输入的统一外观：填充容器 + medium(12dp) 圆角（与全站文本输入一致），跟随主题明暗。 */
@Composable
private fun loginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.3f),
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    disabledBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    cursorColor = MaterialTheme.colorScheme.primary,
)

// ── 扫码 ────────────────────────────────────────────

@Composable
private fun QrContent(vm: LoginViewModel, compact: Boolean = false) {
    val qr by vm.qr.collectAsStateWithLifecycle()
    if (compact) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
        ) {
            QrPanel(qr = qr, size = 148.dp)
            QrInfo(vm = vm, qr = qr, compact = true, modifier = Modifier.weight(1f))
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            QrPanel(qr = qr, size = 208.dp)
            QrInfo(vm = vm, qr = qr, compact = false)
        }
    }
}

/**
 * 二维码白卡：永远黑码白底，所以不跟随深色（QrCodeSurface/QrCodeBorder 白名单 Token）。
 * 卡内 loading/成功/失败状态字全部走主题 role（onSurfaceVariant/primary/error/outline）。
 */
@Composable
private fun QrPanel(qr: QrUi, size: Dp) {
    val compact = size <= 160.dp
    Surface(
        shape = if (compact) TingBiliShapes.large else TingBiliShapes.xLarge,
        color = QrCodeSurface,
        border = BorderStroke(1.dp, QrCodeBorder),
        modifier = Modifier.size(size),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) TingBiliDimens.space2 else TingBiliDimens.space3),
            contentAlignment = Alignment.Center,
        ) {
            when (qr) {
                is QrUi.Ready -> {
                    val bitmap = remember(qr.url) { qrBitmap(qr.url, 480) }
                    if (bitmap != null) {
                        Image(
                            bitmap,
                            contentDescription = "登录二维码",
                            modifier = Modifier.fillMaxSize(),
                        )
                        // 中心品牌标记；生成时已用 H 级纠错，遮挡不影响识别。
                        // 白卡固定底色，图标用固定深色 Token 保证暗色/AMOLED 下对比度。
                        Box(
                            modifier = Modifier
                                .size(if (compact) 26.dp else 36.dp)
                                .clip(if (compact) TingBiliShapes.small else TingBiliShapes.medium)
                                .background(QrCodeSurface),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Headphones,
                                contentDescription = null,
                                tint = QrCodeOnSurface,
                                modifier = Modifier.size(if (compact) 15.dp else 20.dp),
                            )
                        }
                    } else {
                        Text(
                            "二维码渲染失败，请刷新",
                            style = MaterialTheme.typography.bodySmall,
                            color = QrCodeError,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                is QrUi.Generating, is QrUi.Idle -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                        strokeWidth = 2.5.dp,
                        color = QrCodeOnSurfaceVariant,
                    )
                    Spacer(Modifier.height(if (compact) TingBiliDimens.space1 else TingBiliDimens.space2))
                    Text(
                        "正在生成二维码…",
                        style = MaterialTheme.typography.bodySmall,
                        color = QrCodeOnSurfaceVariant,
                    )
                }

                is QrUi.Success -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = QrCodeSuccess,
                        modifier = Modifier.size(if (compact) 28.dp else 34.dp),
                    )
                    Spacer(Modifier.height(if (compact) TingBiliDimens.space1 else TingBiliDimens.space2))
                    Text(
                        "扫码成功",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = QrCodeSuccess,
                    )
                    Text(
                        "正在进入…",
                        style = MaterialTheme.typography.bodySmall,
                        color = QrCodeOnSurfaceVariant,
                    )
                }

                is QrUi.Failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = QrCodeError,
                        modifier = Modifier.size(if (compact) 22.dp else 28.dp),
                    )
                    Spacer(Modifier.height(TingBiliDimens.space2))
                    Text(
                        qr.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = QrCodeError,
                        textAlign = TextAlign.Center,
                        maxLines = if (compact) 2 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 二维码右侧/下方状态信息：横屏矮窗放在二维码右侧，竖屏放在下方。 */
@Composable
private fun QrInfo(
    vm: LoginViewModel,
    qr: QrUi,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (qr) {
            is QrUi.Ready -> {
                if (!compact) Spacer(Modifier.height(TingBiliDimens.space3))
                LinearProgressIndicator(
                    progress = { qr.secondsLeft / LoginViewModel.QR_TTL_SEC.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHigh,
                    strokeCap = StrokeCap.Round,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "有效期剩余 ${qr.secondsLeft}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { vm.startQr() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(TingBiliDimens.space1))
                        Text(
                            "刷新",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                qr.notice?.let {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = scheme.tertiary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(TingBiliDimens.space1))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.tertiary,
                        )
                    }
                }
                Text(
                    "使用哔哩哔哩 App 扫码登录",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = TingBiliDimens.space1),
                )
            }

            is QrUi.Generating, is QrUi.Idle -> Unit

            is QrUi.Success -> Unit

            is QrUi.Failed -> {
                if (!compact) Spacer(Modifier.height(TingBiliDimens.space3))
                Button(
                    onClick = { vm.startQr() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TingBiliDimens.minTouchTarget),
                    shape = TingBiliShapes.large,
                ) {
                    Text("刷新二维码", style = MaterialTheme.typography.labelLarge)
                }
                HelperText(
                    "扫不上？可能被风控（412），换个网络再试，或改用 Cookie 导入",
                    center = true,
                )
            }
        }
    }
}

// ── 短信 ────────────────────────────────────────────

@Composable
private fun SmsContent(vm: LoginViewModel) {
    val sms by vm.sms.collectAsStateWithLifecycle()
    // 已输入的手机号/验证码在转屏后不能丢；跨壳分支状态放 ViewModel
    val zone = vm.smsZone
    val tel = vm.smsTel
    val code = vm.smsCode
    val codeFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // 发送成功（手机号已过校验）→ 光标自动进验证码框
    val sentKey = (sms as? LoginViewModel.SmsUi.Sent)?.captchaKey
    LaunchedEffect(sentKey) {
        if (!sentKey.isNullOrBlank()) codeFocus.requestFocus()
    }
    val sending = sms is LoginViewModel.SmsUi.Sending
    val submitting = sms is LoginViewModel.SmsUi.Submitting
    val sent = sms as? LoginViewModel.SmsUi.Sent
    val canSend = !sending && !submitting && (sent == null || sent.secondsLeft <= 0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
            verticalAlignment = Alignment.Top,
        ) {
            OutlinedTextField(
                value = zone,
                onValueChange = { vm.smsZone = it.filter(Char::isDigit).take(4) },
                modifier = Modifier.width(96.dp),
                label = { Text("区号") },
                prefix = { Text("+") },
                singleLine = true,
                shape = TingBiliShapes.medium,
                colors = loginFieldColors(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { codeFocus.requestFocus() }),
            )
            OutlinedTextField(
                value = tel,
                onValueChange = { vm.smsTel = it.filter(Char::isDigit).take(15) },
                modifier = Modifier.weight(1f),
                label = { Text("手机号") },
                singleLine = true,
                shape = TingBiliShapes.medium,
                colors = loginFieldColors(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { codeFocus.requestFocus() }),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(TingBiliDimens.space2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = code,
                onValueChange = { vm.smsCode = it.filter(Char::isDigit).take(6) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRequester(codeFocus),
                label = { Text("验证码") },
                singleLine = true,
                shape = TingBiliShapes.medium,
                colors = loginFieldColors(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        vm.submitSms(zone.toIntOrNull() ?: 86, tel, code)
                    },
                ),
            )
            FilledTonalButton(
                onClick = { vm.sendSms(zone.toIntOrNull() ?: 86, tel) },
                enabled = canSend,
                shape = TingBiliShapes.large,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(min = 108.dp),
                contentPadding = PaddingValues(horizontal = TingBiliDimens.space3),
            ) {
                Text(
                    text = when {
                        sending -> "发送中"
                        sent != null && sent.secondsLeft > 0 -> "${sent.secondsLeft}s 后重发"
                        else -> "获取验证码"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
        if (sms is LoginViewModel.SmsUi.Failed) {
            ErrorNotice((sms as LoginViewModel.SmsUi.Failed).message)
        }
        PrimaryActionButton(
            text = if (submitting) "登录中" else "登录",
            loading = submitting,
            enabled = !sending,
            onClick = {
                focusManager.clearFocus()
                vm.submitSms(zone.toIntOrNull() ?: 86, tel, code)
            },
        )
        HelperText("验证码 5 分钟内有效；发送前需先完成安全验证，风控期可换扫码或 Cookie")
    }
}

// ── 密码 ────────────────────────────────────────────

@Composable
private fun PasswordContent(vm: LoginViewModel) {
    val passwordUi by vm.password.collectAsStateWithLifecycle()
    // 用户名/密码/明文开关在转屏后保留；跨壳分支状态放 ViewModel
    val username = vm.username
    val password = vm.loginPassword
    val visible = vm.loginPasswordVisible
    val focusManager = LocalFocusManager.current
    val working = passwordUi is LoginViewModel.PasswordUi.Working
    val passwordState = rememberTextFieldState(password)
    LaunchedEffect(passwordState) {
        // 跨 600dp 壳分支可能恢复旧文本；进入时以 VM 值为准校正一次
        if (passwordState.text.toString() != password) {
            passwordState.setTextAndPlaceCursorAtEnd(password)
        }
        snapshotFlow { passwordState.text.toString() }
            .distinctUntilChanged()
            .collect { vm.loginPassword = it }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
    ) {
        OutlinedTextField(
            value = username,
            onValueChange = { vm.username = it.filter { c -> !c.isWhitespace() } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("手机号 / 邮箱") },
            singleLine = true,
            shape = TingBiliShapes.medium,
            colors = loginFieldColors(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next,
            ),
        )
        OutlinedSecureTextField(
            state = passwordState,
            inputTransformation = InputTransformation {
                val current = toString()
                val filtered = current.filter { c -> !c.isWhitespace() }
                if (current != filtered) replace(0, length, filtered)
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("密码") },
            shape = TingBiliShapes.medium,
            colors = loginFieldColors(),
            textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = KeyboardActionHandler {
                focusManager.clearFocus()
                vm.submitPassword(username, password)
            },
            trailingIcon = {
                IconButton(onClick = { vm.loginPasswordVisible = !visible }) {
                    Icon(
                        imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (visible) "隐藏密码" else "显示密码",
                    )
                }
            },
        )
        if (passwordUi is LoginViewModel.PasswordUi.Failed) {
            ErrorNotice((passwordUi as LoginViewModel.PasswordUi.Failed).message)
        }
        PrimaryActionButton(
            text = if (working) "登录中" else "登录",
            loading = working,
            onClick = {
                focusManager.clearFocus()
                vm.submitPassword(username, password)
            },
        )
        HelperText("密码经 RSA 加密后传输，明文不出本机；触发风控时请改用扫码或 Cookie")
    }
}

// ── Cookie 导入 ──────────────────────────────────────

@Composable
private fun CookieContent(vm: LoginViewModel) {
    val cookie by vm.cookie.collectAsStateWithLifecycle()
    // 粘贴到一半的 Cookie 串在转屏后保留；跨壳分支状态放 ViewModel
    val text = vm.cookieText
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(android.content.ClipboardManager::class.java)
    }
    val verifying = cookie is CookieUi.Verifying

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space4),
    ) {
        CookieHelp()
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "Cookie 字符串",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = {
                    clipboard?.primaryClip?.getItemAt(0)
                        ?.coerceToText(context)?.toString()
                        ?.takeIf { it.isNotBlank() }
                        ?.let { vm.cookieText = it }
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(
                    Icons.Filled.ContentPaste,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(TingBiliDimens.space1))
                Text("粘贴", style = MaterialTheme.typography.labelMedium)
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = { vm.cookieText = it },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Cookie 字符串" },
            placeholder = { Text("SESSDATA=xxx; bili_jct=yyy; DedeUserID=zzz") },
            minLines = 4,
            maxLines = 6,
            shape = TingBiliShapes.medium,
            colors = loginFieldColors(),
            supportingText = { Text("整段粘贴，不要只复制其中几项，少一项就会登录失败") },
        )
        if (cookie is CookieUi.Failed) {
            ErrorNotice((cookie as CookieUi.Failed).message)
        }
        PrimaryActionButton(
            text = if (verifying) "正在验证…" else "保存并验证",
            loading = verifying,
            onClick = {
                focusManager.clearFocus()
                vm.loginWithCookies(text)
            },
        )
        HelperText("手机上取不到，需要在电脑上复制后发到手机粘贴")
    }
}

@Composable
private fun CookieHelp() {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TingBiliShapes.large)
            .background(scheme.surfaceContainerHigh.copy(alpha = 0.55f))
            .padding(TingBiliDimens.space3),
        verticalArrangement = Arrangement.spacedBy(TingBiliDimens.space1),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Info,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(TingBiliDimens.space1))
            Text(
                "如何获取 Cookie",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
        CookieStep("1", "电脑打开 bilibili.com 并登录")
        CookieStep("2", "按 F12 → Network（网络）→ 刷新页面，点任意一条请求")
        CookieStep("3", "在「请求标头」里找到 Cookie，右键 → 复制值")
    }
}

@Composable
private fun CookieStep(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(
            "$number.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(18.dp),
        )
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** ZXing 生成二维码位图；H 级纠错保证中心品牌标记不破坏识别。失败返回 null。 */
private fun qrBitmap(url: String, sizePx: Int): ImageBitmap? = try {
    val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.H)
    val matrix = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
    val pixels = IntArray(sizePx * sizePx)
    for (y in 0 until sizePx) {
        for (x in 0 until sizePx) {
            pixels[y * sizePx + x] = if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
    }
    Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888).asImageBitmap()
} catch (_: Exception) {
    null
}

private const val QR_TAB = 0
private const val SMS_TAB = 1
private const val PASSWORD_TAB = 2
private const val COOKIE_TAB = 3
