# TingBili 全站 UI 设计系统（Design System）

> 版本：v1.0（2026-12-26）｜维护：UI Design Lead
> 唯一设计基准：`docs/design/UI_DESIGN_SYSTEM.md`（本文）+ `docs/ADAPTIVE_REFLOW_PLAN.md`（布局重排与逐页蓝图 §3/§10，含留痕 §9）。
> `docs/design/UI_DESIGN_REQUIREMENTS.md` 为早期 8 页/游客模式文档，**已过时，仅作历史参考**，与本文冲突时以本文为准。
> 约束范围：`core/ui`、`app` 壳层、`feature:*` 共 28 个页面。本文是可执行规范，不是灵感板；实现偏离必须先由 UI Design Lead 在 `ADAPTIVE_REFLOW_PLAN.md` §9 记录决策再改代码。

---

## 1. 品牌与视觉方向

### 1.1 一句话方向

**为"把 B 站视频当音频听"的人做的现代 Android 播放器**：Material 3 的色彩角色与层级 + 克制的 Expressive 强调（封面、进度、播放焦点）+ 中文听书场景的舒适阅读节奏。观感目标：**干净、有层次、有活力、不油腻、不老气**。

三个关键词：

| 关键词 | 含义 | 落地手段 |
|---|---|---|
| 温暖聆听（Listen） | 长时间听书/听剧不累 | 低饱和背景 `surface`/`background`；卡片用色调表面分层而不是厚阴影/重描边；正文 14–16sp 行高舒展 |
| 清晰现代（Clean） | 一眼看出"现在在哪、听哪本、下一步点哪" | 严格 M3 Type Scale；每页只有 1 个主行动（primary Filled 按钮/主色播放键）；弱化次要边框 |
| 有活力（Expressive） | B 站/音频产品的年轻感 | 品牌粉只作为 seed 派生整套色；播放焦点（当前集、进度、播控、音波）允许柔和主色渐变高亮；动效 150–250ms 利落 |

### 1.2 审美红线（逐条可审查）

- **禁止**：满屏 `Color(0xFF...)` 写死色、满屏 `Color.White`/`Color.Black`、页面各自定义品牌色、9sp/10sp 微字、随手圆角（13/14/18dp 等无规范值）、`elevation` 堆叠阴影、每块都加边框/卡片、无效留白、只换颜色不拉字阶层级。
- **禁止**：为了"看起来像平板"把手机竖屏也压成双栏；禁止把"限宽 840dp 居中"当成自适应（见 §6）。
- **允许**：媒体覆盖层（封面上的时长/播放中角标）、二维码白卡、图片格式示意插画、HSV 取色器覆盖层/色环等**极少数媒体/工具专属色**，但必须收敛为 §2.5 的命名 Token，不得散落。
- **层级手段优先顺序**：字号字重 > 色调表面（`surface` → `surfaceContainerLow` → `surfaceContainerHigh`）> 间距 > 图标/色彩强调 > 描边/阴影。描边与阴影只做兜底，不做好看的主要来源。

### 1.3 与官方/行业的关系

- 基线：Material 3（Compose Material3，BOM `2026.11.01`）色彩角色、Type Scale、状态层、可达性（48dp）。
- 自适应：Material 3 Adaptive（`WindowSizeClass`、`NavigationSuiteScaffold`、canonical layouts: list-detail / supporting pane / feed），`adaptive 1.5.0` 已在 `gradle/libs.versions.toml`；官方 scaffold 与现有壳层集成冲突时的最终兜底见 `ADAPTIVE_REFLOW_PLAN.md` §7-1。
- 行业参照：网易云/QQ 音乐 HD 的播放页双栏与"内容区不无限拉伸"；YouTube Music/PiliPlus 的右栏常驻 Tab；Android Settings 的左导右页；M3 "Do 设最大宽度/按 pane 思考，Don't 只拉伸或只缩小"。

---

## 2. 色彩与主题系统

### 2.1 主题入口（唯一）

- 应用主题统一走 `TingBiliTheme(darkTheme, themeMode, customThemeColorArgb, darkAmoled)`，位于 `core/ui/theme/Theme.kt`；页面与组件**不得**自己构造 `ColorScheme` 或品牌色。
- 三种模式：
  - `DEFAULT`：品牌默认 seed `#FF6699` 经 `brandedColorScheme(seed, dark, amoled)` 派生（深色主色提亮 12%，容器按比例压暗/提亮，前景色按 WCAG 对比度自动黑/白）。
  - `SYSTEM`：API 31+ 用 `dynamicLight/DarkColorScheme(context)`，深色 + 纯黑时叠加 `applyAmoledBlack`；低版本自动回退默认色。
  - `CUSTOM`：用户取色 seed 走同一 `brandedColorScheme`，实时预览与落库同源。
- 深色风格：`darkAmoled=false` 走 M3 默认深灰；`true` 走 `applyAmoledBlack`（background/surface/surfaceDim 纯黑，容器 `0A/12/1A/24` 保持层级）。页面**禁止**再写 `if (dark) Color(0xFF...) else ...` 来模拟深色。判断明暗用 `LocalDarkTheme.current`，判断纯黑用 `LocalDarkAmoled.current`（仅确有覆盖需求时，正常一律用 `MaterialTheme.colorScheme`）。

### 2.2 色彩角色使用规则

| 用途 | Token | 说明 |
|---|---|---|
| 页面底色 | `background` / `surface` | 全局壳层、顶栏容器、滚动页底色；两者不混用制造色带（顶栏收起态也用 `background`，见 `TingBiliTopAppBar` 注释） |
| 一级卡片 / 设置分组 | `surfaceContainerLow` | `SettingsGroup`、列表卡片；可加 1dp `outlineVariant` 0.55 分隔 |
| 悬浮/强调卡片、迷你条（宽屏） | `surfaceContainerHigh` / `surfaceContainer` | 手机 mini 条 `surfaceContainer`；宽屏浮动 mini 卡 `surfaceContainerHigh`（现有 `MiniPlayerBar` 行为） |
| 弹层 / 底部表 | `surfaceContainerHigh` 或 `surface`（按现有 `TingBiliBottomSheet`/`SheetOverlayHost`） | 遮罩一律 `colorScheme.scrim.copy(alpha = 0.32f)`，不得写 `Color.Black` |
| 主行动、选中指示、当前播放 | `primary` / `onPrimary` / `primaryContainer` / `onPrimaryContainer` | 主按钮、当前 Tab/轨道、进度、播放键、音波、当前行标题 |
| 次强调 / 分类第二色 | `secondary` / `secondaryContainer` / `onSecondaryContainer` | 分类图标底、弱选中；不得与 primary 抢主行动 |
| 第三强调 | `tertiary` / `tertiaryContainer` | 少量区分（如 VIP/特殊标记）；不要 3 个强调色同屏 |
| 正文 | `onSurface` | 标题/正文/主标签 |
| 次要文字 | `onSurfaceVariant` | 副标题、meta、说明、图标弱态；不用于主行动文字 |
| 分割 / 边框 | `outlineVariant`（0.5–1dp）、`outline`（输入框/强边框） | 设置组内分隔 `outlineVariant` alpha 0.55；不要每行都加边框 |
| 错误 / 危险 | `error` / `onError` / `errorContainer` / `onErrorContainer` | 加载失败、不可逆操作确认；不用于普通提醒 |
| 禁用 | 内容 `.alpha(0.38f)`（整行统一压） | 现有 `SettingRow`/`SettingSwitchRow` 口径；启用内容不得低于 0.38 |
| 选中行高亮 | `primary` 低透明度渐变 + 1dp `primary` 边 | 见 §2.3；只用于"当前播放/当前选中项"这一个语义 |
| Snackbar | `surfaceContainerHigh` + `onSurface`，动作用 `primary` | 沿用 `TingBiliSnackbarHost`（不用 M3 默认 inverseSurface 翻白） |

### 2.3 强调/选中配方（Token 化）

把这些值收敛到 `core/ui/theme/TingBiliTokens.kt`（R0 新建），页面不内联 alpha 魔法数：

- `TingBiliSelectionBrush`：水平渐变 `primary.copy(alpha = 0.16f)` → `primary.copy(alpha = 0.05f)`（暗色可保持同值，动态色自动跟随）；用于 `TingBiliTrackRow` 当前/强调行。
- `TingBiliSelectionBorder`：`primary.copy(alpha = 0.30f)`，1dp。
- `TingBiliAccentContainer`：图标底/分类块容器，`primary.copy(alpha = if (dark) 0.22f else 0.08f)`（或 `secondaryContainer`）；不得写死 hex。
- `TingBiliFocusRing`：3dp `primary`，仅键盘/外接设备焦点。

### 2.4 允许的例外 Token（必须命名、集中管理、逐项可查）

| Token 组 | 定义建议 | 使用边界 |
|---|---|---|
| 媒体覆盖 `MediaScrim*` | `MediaScrimStrong = Color(0xB3000000)`（≈70%）、`MediaScrimMedium = Color(0x99000000)`（60%）、`MediaScrimSoft = Color(0x59000000)`（35%）；覆盖文字 `MediaOnScrim = Color.White` | **仅**用于图片/封面/封面色块之上的角标底：时长角标（`MediaScrimMedium`）、播放中角标（`MediaScrimStrong`）、封面进度轨道衬底（`MediaScrimSoft`）。覆盖文字一律 `MediaOnScrim`，不用于普通表面文字 |
| 二维码 `QrCode*` | 白卡 `QrCodeSurface = Color.White` + `QrCodeBorder = Color(0xFFEAEAEA)`；白卡上状态色固定深色：`QrCodeOnSurface = Color(0xFF1F1F1F)`、`QrCodeOnSurfaceVariant = Color(0xFF5F6368)`、`QrCodeError = Color(0xFFB3261E)`、`QrCodeSuccess = Color(0xFF146C43)` | **仅**登录二维码白卡；二维码必须黑码白底才能被相机识别，不随深色反转；白卡内状态字/图标走上述固定深色 Token（**不得**跟随深色主题的浅色 `primary`/`error`/`onSurfaceVariant`，否则白底对比度不足），并受 `TingBiliContrastTest` ≥4.5:1 守卫；不得再写灰/绿/红 hex |
| 取色器 `PickerOverlay*` | 白/黑渐变压暗层、白/黑选环 | **仅** HSV 取色浮层与外观预览的明暗示意；必须同时有浅/深两套并在组件内封装，不外溢 |
| 图片格式插画 `FormatIllustration*` | 三套场景色（AVIF/WebP/JPEG） | **仅** `ImageFormatScreen` 的示意插画；属内容插画不随动态取色，本身不承载可读文字，需有明暗两套 |
| 主题预览 `ThemePreviewSurface` | `surfaceContainerLowest`（纯黑预览）/`surfaceContainerHigh`（深灰预览）/亮色 `surface` | 外观页"深色风格"小样与实时预览卡必须用主题角色渲染，不得写 `#26262E`/`#333333`/`#1E1E1E` |
| 设置图标分类 `SettingAccent` | 保留现有 7 色语义（PINK/GREEN/AMBER/PURPLE/INDIGO/CYAN/BLUE）+ DANGER，但从 `SettingAccent.kt` 内联常量升级为 `core/ui/theme/SettingAccentTokens.kt` 的命名色板 | 仅用于设置行 34dp 图标容器、质量徽章等**分类**提示；不得用颜色单独表意（需配文字/图标）；PINK 不作为主行动色，主行动一律 `primary`；DANGER 继续走 `error`/`errorContainer`；要求 tint 对 background ≥4.5:1（小字）/3:1（图标），接入对比度单测 |

> 除 §2.4 列出的 Token 外，`feature/**` 与 `app/**` 的业务/布局代码**禁止**出现 `Color(0x...)`、`Color.White`、`Color.Black`（`Color.Transparent` 仅用于清除背景/形状占位，允许）。

### 2.5 现状硬编码问题清单（带位置，R0/R2/R4 清理）

| 位置 | 现状问题 | 替换 Token / 方案 | 优先级 |
|---|---|---|---|
| `feature/mine/.../MeScreen.kt:472-478` | 四宫格"稍后再看/本地缓存"写死紫/琥珀 tint 与深色底 hex，动态取色下与其他两格割裂 | `SettingAccent.PURPLE/AMBER.colors()` 或 `TingBiliAccentContainer`；四格统一同一容器配方 | P1 |
| `feature/mine/.../MeScreen.kt:489`、`:407`、`:560-570`、`:234/295/365/375` | 卡片色按 `dark/amoled` 手写 `#121212/#1E1E1E`；多处 22/20/14/13/12/10.sp 散落字号 | 卡片用 `surface`/`surfaceContainerLow`（进度卡/概览卡统一 `surfaceContainerLow`）；字号改 `titleLarge/titleMedium/bodyLarge/bodyMedium/labelSmall` | P0（R2） |
| `feature/mine/.../QualityScreen.kt:117` | 徽章 `fontSize = 10.sp` + 固定 `SettingAccent` | `labelSmall`（11sp）+ `padding(h=6,v=2)`，颜色走 `SettingAccent` Token | P1 |
| `feature/history/.../HistoryScreen.kt:253-272`、`:264-265` | 进度条/百分比写死 `Color.White/Black`+10sp/12sp | `MediaScrimSoft`/`MediaScrimStrong` + `labelSmall` + 时间数字 tabular | P1 |
| `feature/home/.../HomeScreen.kt`、`feature/space/.../SpaceScreen.kt`、`feature/detail/.../DetailScreen.kt` | 时长角标写死 `Color(0x99000000)`/`Color.Black`/`Color.White` 与 9–10sp | `MediaScrimMedium` + `MediaOnScrim` + `labelSmall`（min 11sp，字号不再低于 Type Scale） | R4/R5 已核对清理 |
| `feature/space/.../SpaceScreen.kt:418`、`:669`、`feature/player/.../SpeedSheet.kt:390` | `labelSmall.copy(fontSize = 9.sp/11.sp)` 微字 | 一律 `labelSmall`（11sp）；紧凑处用 `labelSmall` + 2 行省略，不缩到 9sp | P1 |
| `feature/mine/.../LoginScreen.kt`（R4 前 478,515,527,533,543,551,556,573 行） | 灰/红/绿状态色写死；二维码白卡合理但边框/状态色未 Token 化 | 白卡 `QrCodeSurface/QrCodeBorder`；卡内状态字用固定深色 `QrCodeOnSurface/QrCodeOnSurfaceVariant/QrCodeError/QrCodeSuccess`（白底对比度 ≥4.5:1） | R4 已清理 |
| `feature/mine/.../AppearanceScreen.kt:287,294,299,304,409,475-476,526-527,541-542` | 预览小样写死 `#26262E/#333333/白色`；HSV 覆盖层未封装 Token | 预览小样用 `surfaceContainerLowest/High`、`outlineVariant`；HSV 覆盖层与选环收进 `PickerOverlay*` Token 并由 `LocalDarkTheme` 分支 | P1（R2） |
| `feature/mine/.../ImageFormatScreen.kt:107-132` | 三套插画色写死且缺统一命名/明暗说明 | 收进 `FormatIllustration*`（`IllustrationTokens.kt`），固定明暗两套，仅装饰 | P2 |
| `feature/player/.../PlayerComponents.kt:232`、`core/ui/.../TingBiliPlayingChip.kt`（`Color.Black.copy(alpha=0.65f)`） | 媒体遮罩散落 | `MediaScrimSoft` / `MediaScrimStrong` | P1（R0） |
| `feature/player/.../PlayerSheets.kt:546` | 定时数字 `56.sp/76.sp` 硬编码 | 定义 `TingBiliType.PlayerCountdown = MaterialTheme.typography.displayMedium`（45sp，随字体缩放；宽屏可 displayLarge 57sp），不写 76sp | P1（R0） |
| `core/ui/.../SettingAccent.kt:29-54` | 色板常量散在组件里，缺对比度说明/测试 | 抽 `SettingAccentTokens.kt` + 对比度单测（§8） | P2（R0 顺手） |
| `app/.../MiniPlayerBar.kt`、`core/ui` 各组件 | 已有主题色使用正确，但圆角/高度魔法数散落（见 §4） | 收敛到 `TingBiliShapes`/`TingBiliDimens` Token | P2 |

### 2.6 限宽滥用与字号硬编码统计（审计基线）

- 21 个页面文件使用 `centeredContentWidth()`（默认 840dp 单列）：收藏、历史、详情、评论、B 站收藏/详情、收藏夹、首页搜索区、我的及 11 个设置页、UP 主、备份、登录等——**这是上一轮"限宽即适配"的核心反例**，R0–R4 按 `ADAPTIVE_REFLOW_PLAN.md` §3 重排为双栏/网格/预览+控件；单列页仅保留"最大可读行宽"（640–760dp 文本/表单，840dp 列表）并必须配套 §6 原语，不再作为宽屏唯一方案。
- `fontSize = x.sp`（含 `labelSmall.copy(fontSize=...)`）共 21 处，集中在 `MeScreen`(7)、`SpaceScreen`(3)、`HistoryScreen`(1)、`QualityScreen`(1)、`SpeedSheet`(1)、`PlayerSheets`(1)、`SubtitleStage`(1) 等，详见上表；唯一合理例外是字幕渲染 `SubtitleStage.kt:693`（用户可调字幕字号，随 `fontScale` 叠加）与转场/动画内部 `sp` 步进参数（`PlayerComponents.kt:271-273` 等），后者不是文案字号。

---

## 3. 字体系统（Type Scale）

### 3.1 总则

- 唯一来源：`MaterialTheme.typography`（`core/ui/theme/Type.kt` 现为默认 M3 `Typography()`，保持默认字形，不自造字体）。**禁止**在业务页面写 `fontSize =`、`lineHeight =`（字幕渲染与计时器大数字样式对象除外）；需要微调只用 `fontWeight`（Medium/SemiBold）与 `style.copy()` 封装在 `core/ui` 内。
- 字重只用 Normal/Medium/SemiBold；标题用 SemiBold，按钮/行标题用 Medium。
- 时间、进度、百分比等数字使用 `fontFeatureSettings = "tnum"`（新 token `TingBiliType.numeric`，R0 加到 core/ui）；避免跳动。
- 层级至少拉开 2 级（如 titleLarge 22 vs bodyMedium 14 vs bodySmall 12），靠字号/字重/颜色三者同时建立层级。

### 3.2 角色映射表

| M3 样式 | 规格 | 用途 | 禁止/注意 |
|---|---|---|---|
| `displaySmall` 36sp | 播放页/弹层大数字 | 倒计时数字（可用 `TingBiliType.PlayerCountdown`） | 不用于页面标题 |
| `headlineSmall` 24sp | 空态/结果计数大数字（谨慎） | 仅空态/概览 hero 数字 | 首页品牌字可保留特型但需按令牌 |
| `titleLarge` 22sp SemiBold | 页面顶栏标题、弹层标题、详情页主标题 | `TingBiliTopAppBar` 标题、`TingBiliCenteredDialog` 标题 | 默认行高 28sp；2x 自动换行/撑高 |
| `titleMedium` 16sp SemiBold | 卡片标题、列表主标题、紧凑顶栏标题、分组主标题 | 视频/收藏夹/历史卡片主标题（2 行省略） | 不用于顶栏（顶栏用 titleLarge/紧凑 titleMedium） |
| `titleSmall` 14sp Medium | 小节标题、Tab 标签、按钮内强调 | Tab、分段、二级小标题 | 不用于长正文 |
| `bodyLarge` 16sp | 设置行标题、大号正文、简介正文 | SettingRow title、简介/评论正文 | 评论长文 16sp/24 行高 |
| `bodyMedium` 14sp | 常规正文、副标题、说明、按钮文字 | 设置副标题、卡片 meta、Snackbar | 主要可读正文 |
| `bodySmall` 12sp | 次要 meta、日期、角标旁说明 | 卡片作者/集数/日期、说明脚注 | 最小可读正文；不得再降到 10sp |
| `labelLarge` 14sp Medium | 分段标签、按钮、FilterChip、设置小节标签 | `SettingSectionLabel`、主要按钮 |  |
| `labelMedium` 12sp Medium | 紧凑标签、定位当前胶囊、角标 | `TingBiliLocateCurrentButton`、Tab 小标签 |  |
| `labelSmall` 11sp Medium | 封面时长、进度百分比、徽章、播放中角标 | **媒体角标唯一字阶**（替代 9/10sp） | 不可再 `.copy(fontSize=9.sp)` |

### 3.3 截断与换行

- 标题：列表/卡片最多 2 行 `Ellipsis`；顶栏标题 1 行（2x 随高度换行由顶栏撑高，见 `TingBiliTopAppBar`）；详情页标题最多 3 行。
- 设置行值/副标题：副标题默认不限制行数（自然换行）；右侧 `value` 最多 2 行、`widthIn(max = 160.dp)`（2x 时仍 2 行省略，保证行高自然增长）。
- 长文/简介/评论：正文可多行；阅读列最大宽度 720dp（L/XL 不拉满）；行高不手动覆盖。

---

## 4. 间距、圆角、海拔、描边、图标、动效

### 4.1 间距（8dp 网格，4dp 半档）

定义 `TingBiliDimens`（R0）：`space1=4, space2=8, space3=12, space4=16, space5=20, space6=24, space8=32, space12=48`。

| 场景 | 值 |
|---|---|
| 页面水平内边距（S/M 单列、H 紧凑） | 16dp（卡片网格列表可 12dp 外沿 + 卡片内 12dp） |
| 分组间距（设置组之间 / 详情大块之间） | 20–24dp |
| 卡片内边距 | 16dp（紧凑卡片 12dp） |
| 行垂直内边距 | 设置行 12dp（min 高 56dp）；列表行 12dp（min 高 72dp）；紧凑 H 行 min 高 48–52dp |
| 网格间距 | 12dp；卡片列表间距 12dp |
| 双栏窗格间距 | 1dp 分隔线（`outlineVariant` 0.55）或 16dp 无分隔（H 紧凑用 8–12dp + 分隔线） |
| 图标与文字间距 | 8/12dp（行内 12dp，按钮内 8dp） |
| 底部滚动避让 | `MiniPlayerClearance + 12.dp`（现有口径；宽屏浮动卡额外 16dp 已含） |

### 4.2 形状（Shape Scale）

定义 `TingBiliShapes`（R0），**禁止**新增未列数值（历史 13/14/18dp 逐步归并）：

| Token | 值 | 用途 |
|---|---|---|
| `extraSmall` | 4dp | 封面角标、小徽章底色 |
| `small` | 8dp | 小封面缩略图、紧凑封面、Snackbar 内小元素 |
| `medium` | 12dp | 列表项封面（136×72 等）、内嵌高亮小块、图标容器（10dp 归并为 12dp） |
| `large` | 16dp | 播放列表行高亮卡、中型卡片、迷你条浮卡、BottomSheet 内卡 |
| `xLarge` | 20dp | 设置分组卡、信息卡、概览卡（`SettingsGroup` 现行 20dp 保持） |
| `xxLarge` | 28dp | 弹层/对话框外轮廓（`TingBiliCenteredDialog`）、底部表顶部圆角 24–28dp |
| `full` | 50%/999dp | 胶囊按钮、FilterChip、分段药丸、头像/图标圆底、定位当前 |

细节：16:9 大封面细节页 16dp；详情页顶部大封面 16dp；收藏夹横幅 20dp；`TingBiliTrackRow` 16dp；历史卡片 16dp。

### 4.3 海拔与色调表面

- 默认无阴影；优先 `surface` → `surfaceContainerLow` → `surfaceContainerHigh` 分层。
- 允许低海拔：卡片 `elevation = 1.dp`（或 0 + 1dp `outlineVariant` 0.55 边框，二选一，同组统一）；"我的"四宫格悬浮卡 2dp；浮动定位胶囊/宽屏迷你卡 6–8dp（保留现有 `MiniPlayerBar` 阴影手感，但需统一到 `TingBiliElevation.floating = 6.dp`）。
- 纯黑 AMOLED 下容器色由 `applyAmoledBlack` 提供 `0A/12/1A/24`，不得再用 `if (amoled)` 分支。

### 4.4 描边与分隔

- 组内分隔：`HorizontalDivider(color = outlineVariant.copy(alpha = 0.55f))`（`SettingDivider` 现成）。
- 选中卡：`1.dp primary.copy(alpha = 0.30f)`；危险卡：`1.dp error.copy(alpha = 0.5f)`。
- 输入框：M3 `OutlinedTextField` 默认 `outline`；错误 `error`。
- 禁止整页无差别给每张卡加边框；边框只用于选中/危险/输入框/浮动元素。

### 4.5 图标

- 图标库沿用 Material Icons（core/extended）；默认 24dp，行内 20dp，图标容器内 18–20dp；统一 `contentDescription`：独立图标按钮必须有中文描述（"返回""更多""清空""播放/暂停""关闭""刷新"），装饰性/伴随文字图标 `null`。
- 所有可点击图标按钮命中区 ≥48dp（`IconButton` 默认 48dp）；紧凑顶栏用 `requiredHeight(48.dp)` 包裹（已有 `CompactPinnedTopAppBar` 写法）。
- 禁止用 emoji 代替图标。

### 4.6 动效

- 时长：状态切换 150–200ms，页面/窗格过渡 220–250ms，sheet/dialog 进入 250ms spring（现有 `TingBiliBottomSheet` 保留）；`FastOutSlowInEasing`。
- 仅 3 类有意义的动效：①顶栏随滚动收起/展开（现有 `enterAlways`/紧凑常驻）；②窗格切换/展开用 `AnimatedVisibility`/`AnimatedPane` 轻量过渡（不改变滚动位置）；③播放焦点音波（`TingBiliPlayingEqBars`，仅播放时）与进度拖拽手柄放大（现成）。
- 进度 1Hz 刷新**不得**加动画/跨组件传播；尊重系统"减弱动效/动画时长 0"；跨断点不做整页淡入淡出。

---

## 5. 组件规范与状态

> 现有组件在 `core/ui/component/**` 已具备的直接复用；缺失的 R0–R4 统一补到 `core/ui`，feature 不私造副本。所有状态至少覆盖：默认、按下（M3 ripple）、禁用（内容 0.38）、加载（保留尺寸 + 18dp ProgressIndicator）、错误（错误色 + 重试/说明）。

### 5.1 按钮与行动

| 类型 | 组件 | 使用 | 规格 |
|---|---|---|---|
| 主行动 | `Button`（Filled primary） | 播放全部、保存、登录、导出 | 高 40dp 视觉/48dp 触控（`heightIn(min=48.dp)`），圆角 `full`/`large`（整行主按钮用 20dp）；文字 `labelLarge` |
| 次行动 | `FilledTonalButton` / `OutlinedButton` | 重试、次要确认、刷新 | 同上；同屏主按钮不超过 1 个 |
| 文本行动 | `TextButton` | 弹层取消/确认、顶栏"清空/保存/刷新" | `labelLarge`；危险 `color = error`（`TingBiliConfirmDialog` 已有） |
| 图标行动 | `IconButton` | 返回、更多、删除、刷新、定位 | 48dp；`contentDescription` 必填 |
| 悬浮胶囊 | `TingBiliLocateCurrentButton` | 定位当前 | `labelMedium`；`surfaceVariant` 底（建议 R0 起改 `surfaceContainerHigh` + 1dp `outlineVariant`，与卡片体系一致） |
| 破坏性确认 | `TingBiliConfirmDialog(destructive = true)` | 清空历史/缓存/删除收藏夹 | 确认按钮 `error` 文字；取消在前；不默认聚焦危险键 |

加载态：按钮文字不变，左侧 16–18dp 圆环或替换图标，按钮宽度不跳；禁用态统一 `alpha 0.38`。

### 5.2 顶栏

- **常规顶栏** `TingBiliTopAppBar`：`titleLarge` SemiBold + 可选 `bodySmall onSurfaceVariant` 副标题；容器 `background`（含收起态，避免色带）；insets = `TopAppBarDefaults.windowInsets ∪ displayCutout(Horizontal)`；2x 字体自动撑高（现有实现保留）。
- **H 紧凑顶栏**（高 <480dp 非播放页）：40dp 常驻单行 `CompactPinnedTopAppBar`（`titleMedium` SemiBold + inline `compactMeta` bodySmall），可点击区 48dp；不设副标题第二行；`compactScrollAway=false` 时把壳层共享滚动偏移归零（现有实现保留）。
- **双栏页级顶栏**：跨两栏的常规/紧凑顶栏；右栏不再放第二个顶栏；pane 内用 48dp `PaneHeader`（`titleMedium` + 关闭/动作）或 40dp `PaneHeaderCompact`（H）。
- **「我的+设置」常驻分栏壳（2026-12-28 A 档结构修订，supersede 下列旧表述）**：宽窗（L/H 且文本门控内）不是「每个目的地各建一份 split」，而是**单个常驻 split 壳只组合一次**（`SettingsSplitShell`，位于 `AppRootNavHost` 设置域分支、NavHost 之外——`AppNavHost.kt:417-447`；纯判定单点 `SettingsSplitPolicy.kt:15-54` 按路由派生壳选中态）：
  - **左栏恒定三段、与目的地无关**：紧凑资料行（粘性，头像 32/40dp + 名/UID + 明暗钮）+ 分类导航（唯一可滚区、壳持有 `rememberScrollState()`，含「我的（概览）」伪项 + 5 分类，二级/三级页归父分类高亮）+ 账号卡（粘性底，登录/退出）（`SettingsSplitShell.kt:154-219`）。**本条 supersede 2026-12-27 设计裁决「11 个设置子页宽窗左栏只保留 5 类分类导航（无资料/四宫格/账号卡）」**（SPLIT_REVIEW §8-S1）：H 高度问题由「资料行紧凑化 + 账号卡粘性底 + 分类区唯一滚动」解决，不再靠删段；子页左栏不再删任何一段。
  - **右 pane 承接目的地、无整份 Scaffold**：右栏由壳容器渲染，以 `PaneHeader`（L 48dp / H 40dp、底 1dp `outlineVariant` 分隔、标题或面包屑、右侧动作、**无返回箭头**——`PaneHeader.kt:44`、`SettingsWorkspace.kt:298-351` 嵌入分支）承接当前页；**本条 supersede 旧表述「SettingsWorkspace 右栏保留子页紧凑顶栏（返回/关闭 + 标题）」及同义的「右栏保留紧凑顶栏」**（SPLIT_REVIEW §8-S3）：双栏嵌入态右栏不再使用整份 `TingBiliScaffold`/全级顶栏，单栏（S/M/回退）仍走现状 `TingBiliScaffold` + 带返回箭头顶栏。`PaneHeader` 底色角色：左 `surface` / 右 `surfaceContainerLowest`（`core/ui/.../TingBiliTokens.kt:54-56,147-151`，分隔 1dp、`paneDividerAlpha` 0.55），深色/AMOLED 下仍须可辨层差。
  - **概览 = 右 pane 占位详情**：未选分类时右 pane 显示 `MeOverviewDashboard` 占位详情，**四宫格位于其顶部快捷区**（归位概览语义），左栏任何状态不变；**本条 supersede REPAIR_PLAN §2.1 规则 5「概览既是左栏上半部分也是单栏整页」**（SPLIT_REVIEW §8-S2）。单栏时概览仍为 pager 单列整页（`MeSingleColumn`），与双栏占位详情是两种宿主、共用同一内容组件拼装，不再共用「左栏上半」概念。
  - **双栏切分类为壳内右 pane 替换**：点左栏分类仅替换 NavHost 内部目的地（`openSettingsSectionEmbedded` 原地 `popUpTo` 当前条目替换 / 点概览项 `openSettingsOverview` 回 MainTabs，`AppNavHost.kt:495-519`），左栏零重组、栈深不增；**本条 supersede REPAIR_PLAN §7 阶段 2 以 `openSettingsSection` popUpTo 工作区根作双栏切分类实现的手法**（SPLIT_REVIEW §8-S4）：`openSettingsSection` 仅保留单栏压栈与域外进入语义。
  - **壳级归口**：状态栏 + 横向 cutout 由壳根**一次消费**（`SettingsSplitShell.kt:164-168`，各 pane/页面不再各自 `statusBarsPadding`）；右 pane 底部 `MiniPlayerClearance` 由壳容器统一承接，嵌入时 `LocalMiniPlayerClearance` 置 0 对各页自带避让去重（`SettingsSplitShell.kt:231-245`），不得双倍。历史数值口径不变：左栏 232/320/360dp、断点 600/840/480、字号门控 1.3/1.5 分工均不改。**D-04 注记（2027-01-02）**：左栏三档（232/320/360dp）判定输入为扣 Rail 内容宽（窗宽 − 80dp Rail 实测宽）——内容宽 ≥1200dp → 360dp（XL 档）、其余 L 档 320dp、矮窗（H）232dp；平板 1280dp 窗内容宽 1200dp 故 360dp，属 §6.1「左栏固定 320–440dp」区间内，不算偏离；「预估 320」是 L 档值误用于 XL 窗（见 `ADAPTIVE_REFLOW_PLAN.md` §9 D-04 条）。

### 5.3 导航（壳层唯一）

- 形态：Compact（<600dp）`NavigationBar`；Medium+ `NavigationRail` 80dp（收起式，图标上文字下，仅 4 个一级目的地）；`NavigationSuiteScaffold` 全进程唯一调用点（`MainTabsScaffold`）。
- 配色：`NavigationSuiteDefaults.itemColors()` 默认；选中图标 Filled + 指示器 `secondaryContainer`，未选 Outlined；图标 24dp，标签 `labelMedium`；图标 `contentDescription = null`（标签已有文字，避免重复朗读；若 TalkBack 需要以 `selected` 语义表达）。
- 双栏/宽窗下，页面内左栏/目录是**内容窗格**不是第二套导航；不新增 220dp 展开导航轨。
- **导航轨恒显（2026-12-30 用户拍板定稿，见 `docs/design/FAVORITES_LANDSCAPE_GRID_REDESIGN.md` §6）**：**Expanded 档（窗口宽 ≥840dp，L/H/XL）所有路由**常驻左侧 80dp 四签导航轨，**唯一例外为全屏播放页（`PlayerRoute`）**，登录页也常显；内容区恒为轨右实测宽（H 904 窗→824dp）；选中页签按来源页签（我的域恒亮「我的」），压栈详情页点页签先回 MainTabs 再切页；字号门控不适用于导航轨（Expanded 2x 轨仍显）。**M 档（600–839）与 S 档（<600）不套用**：M/S 维持现行 `showSuite = inTabs || mineDomainRail`（M 压栈二级页仍隐藏导轨）。本口径 supersede 旧「压栈页隐藏导轨」泛指（仅 Expanded 生效）。
- **主 Tab 横滑（2026-12-30 结构修复裁决，2026-12-31 已实现并验收，见 `docs/design/MINE_LANDSCAPE_SWITCH_REDESIGN.md` §14）**：横屏（所有档位）4 Tab 保留 `HorizontalPager` 左右滑；**`MainTabsRoute` 不得套「我的」分栏壳**，四页在拖动与落定全程等宽（内容区实宽），不得由 `pager.currentPage` 的拖动中间值触发壳切换或改变 pager 宽（否则会卡在两页中间/三块同屏）。Expanded 下「我的」三区由 pager 第 3 页自身渲染：`resolveSettingsWorkspaceSplit(window)` 成立时左 `MeLandscapePanel`（None 选中，共用上提的 `mineLeftScrollState`）+ 右 `MePlaceholderDetail`（与壳共用同一布局组件），否则 `MeSingleColumn`；我的域子路由（设置/登录/B站三列表/收藏夹详情）时 `SettingsSplitShellHost` 为无条件稳定宿主（`showShell` 只控左面板显隐，`rightPane`/NavHost 单一固定调用点，进出子路由不重建 NavHost）。
- 返回规则：宽窗右栏/详情打开时返回先收右栏/回列表；再按返回退页；路由复用方案见 `ADAPTIVE_REFLOW_PLAN.md` §4。网格→详情（收藏 Tab 新提案）返回回到网格、网格滚动位置由 saveable 恢复。

### 5.4 卡片与列表行

- **内容卡（Feed/历史/收藏卡）**：`surfaceContainerLow`，圆角 16/20dp，1dp 海拔或 1dp `outlineVariant` 0.55 边框（同组二选一）；内边距 12–16dp；封面 16:9 圆角 10→统一 `medium 12dp`；标题 `titleMedium` 2 行；meta `bodySmall onSurfaceVariant`；当前播放沿用 `TingBiliPlayingChip` + 主色进度/标题强调。
- **设置分组卡**：`SettingsGroup`（20dp、`surfaceContainerLow`、1dp）；内行 `SettingRow` / `SettingSwitchRow` / `SettingRadioRow` / `SettingSliderRow`：
  - 图标容器 34dp 圆角 12dp（原 10dp 归并），图标 18–20dp，配色 `SettingAccent`（只表分类）；
  - 标题 `bodyLarge` Medium，副标题 `bodyMedium onSurfaceVariant`，行高 `heightIn(min=56.dp)`，水平 16dp/垂直 12dp；
  - 行末值 `bodyMedium onSurfaceVariant` 右对齐最多 2 行 ≤160dp；箭头 20dp；
  - 开关/单选：默认 M3 `Switch`/`RadioButton`，整行 `toggleable/selectable` 单一焦点（现有语义保留）。
- **播放列表行** `TingBiliTrackRow`：保持统一骨架；当前行用 `TingBiliSelectionBrush` + 边框 + 序号/标题 `primary` + 音波 chip；非当前普通文本行不加卡片；行最小高 56dp；标题默认 1 行（详情分P/收藏列表可 2 行，按页面蓝图），`titleMedium`/`bodyLarge` 与槽位宽度统一。
- **历史行**：封面 136×72（S 可 120×68 紧凑），标题 `titleMedium` 2 行，章节/UP `bodySmall`，进度 `primary` + 4dp 细条，删除 48dp 触达；L/H 改卡片网格（见 §6 原语 D）。
- **封面/占位**：`rememberCoverPlaceholderPainter()`（`surfaceVariant`）或 `CoverPlaceholder`；无封面用唱片图标 `primaryContainer` 底；加载 crossfade 默认，不闪白。封面角标：时长右下 `MediaScrimMedium` + `labelSmall`；播放中左下 `TingBiliPlayingChip`；进度百分比 `labelSmall`。

### 5.5 分段、标签、滑杆、开关

- **分段** `TingBiliSlidingSegmentedRow`：2–3 项；轨道 `surfaceContainerHighest`/`surfaceVariant`，药丸 `primaryContainer` 或 `surface`，选中文字 `onPrimaryContainer`/`onSurface`；高度 ≥40dp、触控行 ≥48dp；选项 subtitle 用 `bodySmall`。无图标分段用 `SingleChoiceSegmentedButtonRow`（M3）或现有组件保持全站一种。
- **FilterChip / 建议词 chips**：`FilterChip`/`SuggestionChip` 默认 M3，圆角 full，选中 `secondaryContainer`；chips 间距 8dp；在 FlowRow 中 2x 自动换行；删除图标 18dp 带描述（"删除 xxx"）。
- **滑杆** `TingBiliStepSlider`（设置弹层/数值档位，细轨 + 圆点 + 刻度 + 触感，`primary` 激活/`onSurface 0.16` 轨）；连续滑杆（音量/进度/取色）用 M3 `Slider`；均要求触控高度 ≥48dp、拖动放大、`ProgressBarRangeInfo` 语义（现有 `TingBiliStepSlider` 已实现语义）。
- **Tab**：主 Tab 栏（详情页分P/相关、播放页右栏歌词/章节/信息）用 M3 `PrimaryTabRow`（64dp）或 `SecondaryTabRow`（48dp）；H 紧凑用 40dp 高 + 48dp 触达；选中指示 `primary`，标签 `titleSmall/labelLarge`；吸顶容器 `background` + 底部 `outlineVariant` 分隔。

### 5.6 顶栅提示与反馈

- **Snackbar**：全局唯一 `GlobalSnackbarHost`，样式 `TingBiliSnackbarHost`（`surfaceContainerHigh` 圆角 12dp（`TingBiliShapes.medium`）、1dp 描边 `onSurface 0.08`、动作 `primary`）；显示位置顶栏下沿（`GlobalSnackbarTopOffset = 64.dp`，或按当前顶栏高度）；支持"撤销"（如歌词点行跳播 4s 撤销，沿用现有时长与文案）；不遮挡 IME/主行动。
- **Toast/消息**：短反馈走全局 Snackbar/消息总线；不改成弹窗（删除/清空/替换等危险操作除外，统一 `TingBiliConfirmDialog`）。
- **弹层/底部表**：`SheetOverlayHost` 同窗口覆盖；居中弹层 `TingBiliCenteredDialog`（圆角 28dp、最大宽 **560dp**、内容可滚、按钮 `FlowRow` 换行、`imePadding`；实际宽 = `min(560dp, 可用宽 − 48dp)`，窄窗/分屏不得超出可用宽，H/L 宽窗不得拉满全宽）；列表选择类底部表最大宽 640dp、顶部圆角 24dp、内容单一 `LazyColumn`（避免嵌套滚动冲突）；取消/确认顺序保持"取消在左、确认在右"；危险确认 `destructive = true`。所有居中弹层（确认框/新建收藏夹/极验/更新提示/备份预览）共用这一 560dp 口径；实现须保证 `widthIn(max)` 在 `fillMaxWidth()` 外层，避免宽窗被撑满（详见 `ADAPTIVE_REFLOW_PLAN.md` §9 2026-12-27 修复裁决）。

### 5.7 三态（加载/空/错误）与占位

- 统一组件建议 `TingBiliStateBlock(icon, title, message?, actionLabel?, onAction)`：
  - 加载：居中 `CircularProgressIndicator`（24–32dp，`primary`）+ 现有文案（如"正在加载..."）；首屏加载不画假骨架、不闪空态；
  - 空：图标 48dp 放 `primaryContainer` 圆底（或 M3 图标），标题 `titleMedium`，说明 `bodyMedium onSurfaceVariant`，可选主/次行动按钮；保持现有文案不改；
  - 错误：`TingBiliErrorBanner` 行内错误卡（`errorContainer` 底/`onErrorContainer` 字，圆角 12dp）或居中错误态 + `重试` 按钮；`error` 色用于强调；
  - 三者均居中于所在 pane/内容区（双栏时在各自 pane 内），底部 `MiniPlayerClearance` 避让；不覆盖顶栏。

---

## 6. 窗口档位与五类页面原语

### 6.1 窗口档位（只用窗口/容器尺寸，不看方向/设备）

| 档 | 条件 | 页面骨架 | 页面最大宽/内边距 |
|---|---|---|---|
| S | 宽 <600dp | 单窗单列；内容可滚动 | 单列满宽 - 16dp×2；表单/文本最大 640–720dp 居中；播放页最大 640–680dp |
| M | 600≤宽<840 且高≥480 | 单窗单列；网格自适应列数 | 内容居中 max 720dp（列表/设置）；网格满宽 |
| L | 宽≥840 且高≥480 | 两栏/窗格为主（List-Detail、Supporting、Preview+Controls、双卡）；列表页网格 | 整体居中 max 1280dp（XLarge 1320）；左栏固定 320–440dp、右弹性；pane 最小 300dp（文本 320dp）（**D-04 注记（2027-01-02）**：设置域左栏定值三档以扣 Rail 内容宽判定——≥1200dp → 360dp（XL 档）、320dp 为 L 档、矮窗 232dp；360 落在本区间内） |
| H | 高<480 且宽≥600 | 紧凑重排：40dp 顶栏 + 左右分栏或单列紧凑 | 内容区 = 窗宽 − 80dp Rail = 824dp@904；pane ≥300dp（文本 ≥320dp）且 `fontScale≤1.3`，否则回退单列 |
| XL | 宽≥1200 且高≥480 | 在 L 基础放大固定栏/列数/可拖拽宽，不新增第 3 窗格（播放器可拖宽） | 整体 max 1320dp；网格 col ≤6；文本行宽 ≤720dp |

判定入口：`app/.../navigation/WindowLayout.kt` 扩展为 `AppWindowLayout(widthClass, heightClass, isCompactHeight, layoutType)` + `LocalWindowLayout`（R0），纯函数 `resolvePanePolicy(widthDp, heightDp, fontScale, minPaneWidth): PanePolicy`（`Single` / `Split` / `CompactSplit`），可单测覆盖 412×904、600×960、720×1280、904×407、824×367、1280×800、1600×1000 与 fontScale 1.0/1.3/1.5/2.0。

> **D-04 注记（2027-01-02，§6.1 L 档 Home 行口径补明）**：Home 品牌+计数收缩与窗高档位绑定、非设备绑定——非矮窗（窗高 ≥480dp，含 L/XL 平板横屏与手机竖屏高窗）品牌+计数常驻、深滚不收缩；仅矮窗（窗高 <480dp，`compactHeight`）挂载收合、收为 48dp 品牌+计数（手机竖屏 904dp 高同样不收）。此口径与 L-11/L-15 高度分档先例同构；本行不改上表 L 档定义，仅补明 Home 在 L 档下的头部行为（见 `ADAPTIVE_REFLOW_PLAN.md` §9 D-04 条）。

### 6.2 五类原语骨架与规则

| 原语 | 页面 | 骨架 | 选中/高亮 | 返回 | 滚动/落盘 |
|---|---|---|---|---|---|
| **A 舞台 + 辅助窗格**（Supporting） | 播放页、视频详情 | L/H：左主舞台 + 右常驻辅助栏；页级顶栏跨两栏；中间 1dp 分隔；左右独立滚动；H 左栏信息压缩、右栏 Tab 常驻 | 右栏 Tab 当前项 `primary` 指示；章节/分P 当前行 `TingBiliTrackRow` 高亮；左栏封面/主按钮不压缩可点 | 先收弹层/全屏歌词 → 再收右栏（如可收起）→ 退页 | Tab/收起态/左右滚动位置存 VM/`SavedStateHandle`；H 不整页滚动（左栏一屏内），右栏独立滚 |
| **B List-Detail** | B站收藏、B站收藏详情、评论、评论详情、设置工作区（我的+设置）（**收藏/收藏夹详情 2026-12-30 已定稿改归 D 网格 + 整块详情，仅 Expanded 档，见 `FAVORITES_LANDSCAPE_GRID_REDESIGN.md`；B站收藏及我的域保持三区，M 档不套用**） | L/H：左 320–440dp 列表/目录 + 右详情（每栏独立滚动）；窄窗保持现路由单栏；左栏选中项高亮；空选中占位/默认选中第一项 | 左栏当前项 `secondaryContainer` 或 `primary` 浅底 + 左侧 3dp 指示/加粗；右栏标题用 `PaneHeader` | 右栏打开时返回先回列表/收右栏；路由复用避免堆栈 | 选中 id/排序/滚动位置存 VM；跨断点保持当前选中：**L→S 当右栏有有效选中详情时自动进入该详情（返回回列表；B站收藏在 Tab 页用一次性路由跳转），S→L 自动并排并保持同一选中（详情路由宽窗直接复用 List-Detail，不 push/pop）**；冷启动/首次单列、未加载完、排序模式不触发；详见 `ADAPTIVE_REFLOW_PLAN.md` §9 2026-12-27 修复裁决（**收藏 Tab 自 2026-12-30 定稿起不再走本行：取消 split 与自动进详情，点卡压栈详情、返回回网格**）（**2027-01-02 订正**：B站收藏/详情页17/18 的页内独立 List-Detail、`selectedFolderId` 与跨断点自动进详情表述已过时，该页内实现已删；现行形态为三区嵌入 D1/D2 + 右栏单列，见 `ADAPTIVE_REFLOW_PLAN.md` §9 L-25/D-01 条目） |
| **C 预览 + 控件**（Preview + Controls） | 外观、字幕设置、存储缓存、播放封面、图片格式（可选播放设置） | 宽内容（容器 ≥720dp 且高 ≥480）：左 38–52% 粘性预览/摘要（`surfaceContainerLow` 卡），右滚动控件列；窄内容自动单列 | 预览随控件即时更新（主题/字幕参数/缓存条/封面示意） | 无特殊；弹层仍居中 | 草稿/弹层/预览状态沿用现有 VM；旋转/跨断点保持；不新增落库语义 |
| **D Feed / Grid** | 首页/搜索、历史、B站历史、稍后再看、UP 主作品（**收藏 Tab 横屏 2026-12-30 已定稿加入，仅 Expanded 档**：第一行固定「我的最爱」「B站收藏」，其余收藏夹/BV 行优先网格；H 2 列紧凑横卡 / L·XL 3 列纵向卡 / 2x 回退 1 列；网格内长按拖拽排序且前两卡固定；卡片/网格口径见 `FAVORITES_LANDSCAPE_GRID_REDESIGN.md` §4） | S/M：单列（M 可 2 列）；L：`AdaptiveCardGrid` 2–3 列（minCell 300–340dp，XL 封顶 3–4）；H：824 宽 2 列紧凑卡（或紧凑列表行，见页面蓝图）；全宽分组头；**收藏无需分组头，行优先两列/三列** | 当前播放大卡用角标/主色进度；无卡片选中态（点击即进）；收藏网格仅「当前播放来源」角标 + 定位当前 | 正常退页；收藏网格点卡→整块进详情（`FavoriteFolderRoute`/`VideoDetailRoute`），返回回网格 | 滚动位置 `rememberLazyGridState`/paging 状态；分组头吸顶；网格列数纯函数可测；收藏 S↔H↔L 共用 `LazyGridState` 保态 |
| **E 表单/工具** | 登录、备份恢复、首页推荐词、默认音质、其他设置、解码器、弹层类 | 窄：单列 max 520–720 居中；宽内容：双卡/左右面板（如登录左右、备份双卡、推荐词双卡）；根 `imePadding` + 可滚（**D-04 注记（2027-01-02）：推荐词双卡门槛现行值为常规容器宽 ≥720dp、矮窗 ≥760dp，字号 >1.3 回退单列；原常规 840dp 门槛已 supersede 为 720dp（矮窗 760dp 不变、字号门控不变），与设置域 720dp 宽内容家族对齐**） | 单选/开关/分段沿用 M3；主行动唯一 | 未保存草稿返回丢弃（现有语义）；IME 弹出时主按钮保持可见 | 草稿/输入/弹层状态存 VM；旋转保持；IME 焦点不丢；H 2x 回退单列 |

### 6.3 统一规则

- **高度紧凑 H**：非播放页顶栏 40dp 常驻；内容一屏优先，次要信息收进滚动；文本双栏按下方「字号门控分工」以 1.3 门控回退单列（旧「`fontScale≥1.5` 时文本双栏一律回退单列」表述以 1.3 口径为准，见 `MINE_SETTINGS_REPAIR_PLAN.md` §4.3）；播放/视频详情可保持双栏（左栏压缩/隐藏次要元素，2x 时保证播放键 48dp + 进度可点）。**视频详情矮窗两栏最小宽例外（2026-12-27 裁决）**：`alwaysSplit` 只取消字体回退，仍须满足两栏最小宽前提；**内容宽不足（600–640dp 区间）时即使 1x/2x 也回退单列**，避免两栏被压坏（对齐 §2.1 H 双栏最小宽：pane ≥300dp / 文本 ≥320dp；与 §7-3 的 2x 保持双栏不矛盾——2x 以宽度足够为前提）。
- **字号门控分工（2026-12-28 裁决，`MINE_SETTINGS_REPAIR_PLAN.md` §4.3）**：文本双栏 = 1.3（`TEXT_SPLIT_MAX_FONT_SCALE` / `allowsTextSplit`，管分栏，>1.3 回退单列，播放/详情 `alwaysSplit` 例外不变）；四宫格退列 = 1.5（管格内文字）；两数分工保留、不合并。
- **双栏不双份顶栏**：页级顶栏跨栏或每栏仅 `PaneHeader`；设置工作区左栏无顶栏。**「我的+设置」域以常驻分栏壳为此条的实现形**（2026-12-28 A 档修订，见 §5.2 同名条目）：左栏恒定三段、右 pane 以 `PaneHeader`（48dp / H 40dp + 1dp 分隔、无返回箭头）承接目的地、概览为右 pane 占位详情（四宫格在其顶部快捷区）；**本条 supersede §5.2 旧表述「子页左栏只 5 分类」「右栏保留子页紧凑顶栏」及 REPAIR_PLAN §2.1 规则 5、§7 阶段 2 的 popUpTo 手法**（SPLIT_REVIEW §8 S1–S4），双栏切分类为壳内右 pane 替换、不再 popUpTo 工作区根。数值口径不变：左 232/320/360dp、600/840/480 断点、1.3/1.5 分工。**D-04 注记（2027-01-02）：此处左栏三值判定输入为扣 Rail 内容宽，≥1200dp → 360dp（XL 档）、320dp 为 L 档、矮窗 232dp。** 实施留痕（待验证）见 `docs/design/MINE_SETTINGS_SPLIT_REVIEW.md` §9——构建/单测/lint 待 gate 复跑、真机 §5.6 八条断言待 device-tester，未通过前不得当作已验收口径。**2026-12-30 结构修复裁决（2026-12-31 已实现并验收，`MINE_LANDSCAPE_SWITCH_REDESIGN.md` §14）**：常驻分栏壳只服务我的域子路由（设置/登录/B站三列表/收藏夹详情），**`MainTabsRoute` 不进壳**（`resolveSettingsShellSelection(MainTabsRoute)==Hidden`，删除 `pagerIsMePage` 中间态触发）；Expanded 下 pager 第 3 页自身渲染三区（左面板 + 右侧 `MePlaceholderDetail`，条件同为 `resolveSettingsWorkspaceSplit`，非 split 仍 `MeSingleColumn`），四页等宽保留横滑；左侧上提滚动状态在页 3 与子路由壳之间共用，视觉与既有三区一致；`SettingsSplitShellHost` 为无条件稳定宿主（`showShell` 只控左面板显隐，NavHost 单一固定调用点，进出子路由不重建 NavHost）。
- **窗口判定单点**：页面只消费 `LocalWindowLayout` / `BoxWithConstraints` 容器约束，不读方向/设备类型；断点常量集中纯函数并单测。
- **导航轨恒显与收藏网格（2026-12-30 用户拍板定稿，仅 Expanded 档）**：`window.widthClass == Expanded`（窗口宽 ≥840dp，L/H/XL）下轨恒显（唯一例外 `PlayerRoute`，登录页也显；字号不门控轨）；**M（600–839）/ S（<600）不套用**（M 保持现行单列列表、二级页隐藏轨）。收藏 Tab（Expanded）改为「轨 + 内容区网格（行优先，格宽按 `resolveAdaptiveGridColumns`：H 2 列 / L·XL 3 列封顶 1200 居中 / Expanded 2x 回退 1 列；H 紧凑横卡 104×58 / L·XL 纵向卡 16:9；「我的最爱」「B站收藏」固定前两卡且不可拖，B站收藏用 `primaryContainer` 圆角底块 + `Star` 星标；网格无选中高亮，仅当前播放来源角标 + 定位当前；mini 盘面遮挡按现状接受可纵拖）」，点卡片内容区整块进详情（`FavoriteFolderRoute` 压栈、返回回网格；`VideoDetailRoute` 沿用详情双栏）；收藏夹详情（Expanded）改单列详情（复用 `FavoriteFolderPane`，H 64dp / L 120dp 头，居中封顶 900dp）；取消收藏 Tab 横屏 List-Detail 与 `CollapseAutoOpenEffect` 自动进详情；排序模式在网格内长按/把手拖拽（**已核实**：`reorderable 3.1.0` 支持 LazyGrid 拖拽，`rememberReorderableLazyGridState` + `LazyGridItemScope.ReorderableItem`，按此实现；「我的最爱」「B站收藏」前两卡固定不可拖）。完整蓝图与验收见 `docs/design/FAVORITES_LANDSCAPE_GRID_REDESIGN.md`（§11 已定稿）。
- **空态/错误/加载**：每个窗格独立处理，不因右栏加载影响左栏（反之亦然）。
- **mini 播放条**：`MiniPlayerClearance` 竖屏动态下发、双栏滚动容器底部避让（口径不变）；横屏/宽屏（轨形态）现行 **E1 贴边坨**（`LandscapeMiniPlayer`，supersede 旧「宽屏右下浮动卡 `TabletMiniPlayer`」口径）：坨贴右缘、点击原位弹 320dp 横条、点面进播放页，不形成"播放页→二级页→mini→播放页"环（现有 `playerBelowTop` 规则保留）；轨形态 clearance 归 0、右栏满高，详见 `LANDSCAPE_MINI_PLAYER_RESEARCH.md` §10。**H 紧凑视频详情右栏例外（2026-12-27 裁决，E1 落地后轨形态 clearance 归 0 时以满高 + 浮坨拖动避让为准）**：浮动卡与右栏高度重叠不能只靠内容 padding 躲避，右栏列表容器底部按 `MiniPlayerClearance` 预留（详见 `ADAPTIVE_REFLOW_PLAN.md` §3 页 28 / §9）；L/XL 保持内容 padding 避让以保留密度。

---

## 7. 无障碍、安全区、IME、大字体

- **触控目标**：所有可点元素 ≥48×48dp（含顶栏图标、列表删除键、开关行、Tab、chips、定位胶囊、播放控制 5 键）；视觉小按钮用 `requiredHeight/Size(48.dp)` 保留热区。
- **语义**：
  - 独立图标按钮 `contentDescription` 必填（返回/更多/清空/刷新/关闭/播放/暂停/上一首/下一首/前进/后退）；
  - 列表项整行可点带文本即可，不重复朗读内部装饰图标；播放/暂停用 `stateDescription`/文案（"播放中/暂停中"现有）；
  - 开关行/单选行整行 `toggleable/selectable` + `Role`（现有 SettingGroup 已做），不产生两个焦点；
  - 滑杆带 `progressBarRangeInfo` + `setProgress`（现有 `TingBiliStepSlider` 已做）；进度条 `ProgressBarRangeInfo`；
  - 居中对齐的装饰性空态图标 `contentDescription = null`，标题文字承担语义。
- **对比度**：正文/标题 `onSurface` on `surface`/`surfaceContainer*` ≥4.5:1；次要文字 `onSurfaceVariant` ≥4.5:1；禁用 0.38 不要求但不得更淡；`SettingAccent` tint on background 图标 ≥3:1、小字 ≥4.5:1（加单测）；深色/AMOLED/动态色/自定义 seed（含高亮黄、深蓝）都要可读——由 `contentColor()` 自动黑/白 + 主题角色保证。
- **2x 字体**：禁止固定高度容器装文字；用 `heightIn(min=...)`、行数省略、`FlowRow` 换行；标题 2 行省略，设置值 2 行省略；H 文本双栏按 `fontScale≤1.3` 门控，≥1.5 单列；播放/详情 H 保持双栏但左栏封面等比缩小、隐藏次要行，播控键 48dp 不缩小（**视频详情内容宽不足 600–640dp 两栏最小宽时回退单列，见 §6.3**）；底部/按钮不被裁切、不重叠。TalkBack/2x 均不得丢行动。
- **安全区与 cutout**：全 App edge-to-edge；顶栏处理 status bar + `displayCutout` 水平方向（现有）；壳层内容区接收系统栏/挖孔/底部安全区；横屏 rotation1/3 挖孔 120px 不遮返回/标题/内容/mini；H（矮窗）非播放页状态栏显示；播放页沉浸**仅限 H 矮窗横屏的 `COMPACT_LANDSCAPE` 布局**（进入隐藏、退出恢复原行为，保存原 `WindowInsetsControllerCompat` 行为），宽屏 `SUPPORTING_PANE`（含平板横屏，L/XL）播放页**保留系统状态栏、不隐藏**；状态栏显隐判定按布局模式单点（`COMPACT_LANDSCAPE` 的 DisposableEffect）决定，不按设备类型/朝向硬编码（2027-01-01 用户拍板选项 B，关单 L-15/L-11）；弹层在独立 Dialog 窗口时用 `TingBiliBottomSheet`/`applyWindowInsets` 同窗处理，不闪状态栏。
- **IME**：搜索/推荐词/登录/UP 搜索/新建收藏夹等输入页 `imePadding`/`adjustResize`，聚焦输入框与主按钮滚入键盘上方；H 登录/UP 搜索在 IME 时收起左栏（见页面蓝图）；弹层内输入同样处理。
- **mini 条避让**：`LocalMiniPlayerClearance` 动态高度（含 fontScale ≥1 与宽屏 16dp）已下发；新双栏/网格页所有滚动容器底部必须消费；悬浮定位按钮 `bottom = MiniPlayerClearance + 16dp`（`TingBiliDimens.space4`，另叠加未消费底部安全区，见 §9 L-24）。

---

## 8. 反例清单与实现强制规则（审查用）

### 8.1 审查时可直接判 FAIL 的项

1. `feature/**`、`app/**` 出现 `Color(0x...)`/`Color.White`/`Color.Black`（§2.4 白名单 Token 文件除外）；
2. 业务代码出现 `fontSize =`、`lineHeight =`（字幕渲染与 `core/ui` 内样式 Token 除外）或任何 9sp/10sp 字号；
3. 新增非 Shape Scale 圆角（13/14/18dp 等）或新阴影;
4. 宽屏（L/XL）仍是单列 840dp 限宽、右栏/第二窗格无真实内容；
5. H 双栏文本页在 `fontScale≥1.5` 未回退单列，或 pane 宽度 <320dp 仍强行双栏；
6. 页面在顶层订阅 `progressUi`/`player.state` 等高频流（只在叶子消费）；
7. 48dp 触控目标不足、图标按钮无 `contentDescription`、2x 下文字裁切/重叠；
8. 双栏重复顶栏、右栏阻塞左栏、返回键不先收右栏；
9. 弹层不同窗导致状态栏闪烁，或新弹层绕过 `SheetOverlayHost`/`TingBiliCenteredDialog`；
10. 未在 `ADAPTIVE_REFLOW_PLAN.md` §9 留痕的 UI 变更。

### 8.2 R0 需要落地的共享 Token/组件（供 compose-ui-dev 执行）

- `core/ui/theme/TingBiliTokens.kt`：`TingBiliDimens`、`TingBiliShapes`、`TingBiliElevation`、`TingBiliMotion`；媒体遮罩 `MediaScrimStrong/Medium/Soft`、选中配方 `TingBiliSelectionBrush/Border`、`TingBiliAccentContainer`；`TingBiliType`（`numeric` tabular、`PlayerCountdown`）。
- `core/ui/theme/SettingAccentTokens.kt`：迁出 `SettingAccent` 色板并补对比度单测（`TingBiliContrastTest`）。
- `app/.../navigation/WindowLayout.kt`：`AppWindowLayout` + `LocalWindowLayout` + 纯函数 `resolvePanePolicy` 与其单测（`AdaptiveLayoutPolicyTest`）。
- `core/ui/component/`：`AdaptiveSplitLayout`（或官方 scaffold 封装）、`PaneHeader`、`AdaptiveCardGrid`、`TingBiliStateBlock`、`TingBiliTabRow`（如 M3 TabRow 不足时统一封装）；原有 `TingBiliTopAppBar`、`SettingsGroup`、`TingBiliTrackRow`、`TingBiliStepSlider`、`TingBiliSlidingSegmentedRow` 保持 API 兼容并改用 Token。
- 清理：`MeScreen`、`QualityScreen`、`HistoryScreen`、`SpaceScreen`、`LoginScreen`、`AppearanceScreen` 等 §2.5 清单；先在 R0/R2 触及页面同步替换，其余随 R2–R4 页面阶段收敛。**R5 全量 `git grep` 复查结论（2026-12-27，经 2026-12-27 设计审计勘误）**：`feature/**`、`app/**` 业务代码无新增硬编码色/字号/圆角；剩余颜色/字号命中仅白名单 Token 文件（`TingBiliTokens`/`SettingAccentTokens`/`IllustrationTokens`/`Theme`）与文档化例外——`SubtitleStage` 用户可调字幕字号、`PlayerComponents` 歌词标题 `TextAutoSize` 步进参数、`TingBiliPlayingChip` 行高修剪对齐、`KaraokeSweep` 扫字遮罩渐变黑——均非样式写死，不得外溢出上述语境。**圆角现状（2026-12-27 修复后更新）**：`feature/**`、`app/**` 为 0；`core/ui` 共享组件已完成 Token 化（`TingBiliBottomSheet` 28/50→`xxLarge`/`full`、`SettingGroup` 20/10→`xLarge`/`medium`、`TingBiliTrackRow` 16/4→`large`/`extraSmall`、`TingBiliSnackbarHost` 14→12/`medium`，见 §5.6）；**仅余 `TingBiliSlidingSegmentedRow` 3 处变量派生圆角（几何派生，默认 `trackRadius` 建议 `TingBiliShapes.medium`）与 `SHEET_TOP_SHAPE` 结构值未 Token 化**，属文档化例外，不得再称“全仓归零”。
- 单测：`ThemeTest` 扩展 AMOLED/动态回退；`SettingAccent` 对比度；断点/pane 策略；网格列数纯函数；高频订阅回归（沿用 FIX_PLAN 埋点，仅临时）。

---

## 9. 验证矩阵（UI 验收基线）

| 维度 | 必查 |
|---|---|
| 窗口 | S 412×915/407×904；M 720×1280；L 1280×800；H 904×407（rotation1/3 cutout）；XL 1600×1000（预览/模拟需注明方式） |
| 字体 | fontScale 1.0 / 1.3 / 2.0 |
| 主题 | 默认粉 / 跟随系统 / 自定义；浅色 / 深色 / AMOLED 纯黑 |
| 页面状态 | 默认 / 加载 / 空 / 错误 / 禁用 / 长标题 / 2x / 无封面 / 选中态 |
| 状态连续 | 旋转/跨断点/折叠：Tab、选中项、右栏、展开、草稿、输入、滚动、播放进度 |
| 证据 | 控件树 bounds + 关键状态截图（仅 UI 验收时按 `android-device-tester` 视觉验收模式）；记录在 `ADAPTIVE_REFLOW_PLAN.md` §9 |

> **证据口径补注（2026-12-27）**：截至 R5 真机仅覆盖 S 407×904 / H 904×407（rotation1/3）/ fontScale 1.0–2x；M 720、L 1280×800、XL 1600×1000 未有真机/模拟器截图覆盖（仅策略单测与宽度推算），不得当作真机通过；所有涉及 L/XL 的验收项待补测后关闭。

---

## 10. 文档关系与变更

- 本文件是设计规范唯一来源；`docs/design/UI_DESIGN_REQUIREMENTS.md` 已标注过时，保留历史正文。
- 逐页设计审计/蓝图见 `docs/ADAPTIVE_REFLOW_PLAN.md` §10（28 页），布局矩阵见 §3，窗口/组件基础见 §2，留痕见 §9。
- 任何 Token/组件/页面规范变化：先更新本文件并追加 `ADAPTIVE_REFLOW_PLAN.md` §9 记录，再交实现。
