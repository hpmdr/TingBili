# 全页面横竖屏适配计划（活文档）

> 2026-12-26 建立。覆盖全部 **28 个页面面**（4 个主 Tab + 24 个二级/三级/全屏页）。
> 规则：每完成一步必须在本文件回写状态、问题、真机验证结论与提交号；未验证不算完成。
> 冲突时以根 `AGENTS.md`、`docs/CONVENTIONS.md`、`docs/ADAPTIVE_PLAN.md` 为准。

## 总原则

- 按窗口尺寸类 / 容器约束适配，禁止按横竖屏方向或设备类型判断。
- 壳层尺寸决策继续单点：`WindowLayout.kt`（`rememberMainNavigationSuiteType` / `rememberIsCompactHeight`）；叶子组件可用自身约束（`BoxWithConstraints`）做布局。
- 不锁方向；浏览页状态栏保持可见；播放页维持现有沉浸策略。
- 优先修「不可用/裁掉按钮/丢状态」，再做横屏布局重排，最后做大字体与平板体验。
- 每个步骤完成口径：**定向构建 + 相关单测/lint + 真机验证**（竖屏、横屏、矮窗、必要时大字体），并在本文件记录。
- 真机验证由 `android-device-tester` 子智能体执行；构建/门禁日志尽量交给 `android-gate-verifier`。适配一个页面/小批次后立即真机验证再提交，不攒大改。

## 当前状态总览

| 状态 | 数量 | 页面 |
|---|---:|---|
| ✅ 已专项适配并真机验证 | 28 | 全 28 页面面（4 主 Tab + A2~A4 通用组件 + B1~B5 + C1~C19） |
| 🟡 基础适配（限宽 840 + 通用顶栏 + 可滚动） | 0 | — |
| 🔴 有明确横竖屏/键盘/矮窗缺陷 | 0 | （B1~B5 与 C 阶段已清零） |

说明：二期 A 已给约 21 个文件补 `centeredContentWidth()` 限宽，二期 C 已让 `TingBiliTopAppBar` 使用矮窗顶栏收起；本计划已逐页完成横竖屏/矮窗/大字体专项适配。剩余壳层级收尾见阶段 D（D1 单一 NavHost、D2 大字体/平板增强与迷你条避让高度）。

## 全页面逐页清单

| # | 页面 / 文件 | 当前状态 | 计划动作 | 验收要点 | 步骤 |
|---:|---|---|---|---|---|
| 1 | 首页 `feature/home/HomeScreen.kt` | ✅ 已适配 | 保持；随通用组件改动回归 | 搜索头部收缩、网格、旋转状态 | 回归 |
| 2 | 播放页 `feature/player/PlayerScreen.kt` 等 | ✅ 已适配 | 保持；CreateFolderDialog 等共用弹窗后续统一 | 4 套模式、浮层、安全区 | 回归 |
| 3 | 收藏 Tab `feature/favorites/FavoritesScreen.kt` | ✅ 已适配（C17 回归） | 弹层/草稿状态迁 VM；新建夹居中弹层；定位按钮对齐 840 列 | 40dp 顶栏、列表滚动、弹窗旋转保持 | B/C 完成 |
| 4 | 历史 Tab `feature/history/HistoryScreen.kt` | ✅ 已适配 | 共用弹窗升级后回归；清空确认可达 | 40dp 顶栏、列表滚动 | 回归 |
| 5 | 我的 `feature/mine/MeScreen.kt` | ✅ 已适配（C1） | 补 `MiniPlayerClearance`、横向挖孔避让；四宫格 ≥1.5x 2x2；退出确认态迁 VM | 横屏滚动、cutout 避让、2x 2x2、旋转保持 | C1 完成 |
| 6 | 播放设置 `feature/mine/SettingsScreen.kt` | ✅ 已适配（C2） | StepSheet 动态高度；快捷档位 `FlowRow`；弹层状态迁 VM | 横屏开步长 sheet、2x 字体、旋转保持 | C2 完成 |
| 7 | 外观 `feature/mine/AppearanceScreen.kt` | ✅ 已适配（C3） | 取色浮层去嵌套滚动、取色板响应式高度；草稿/Hex 迁 VM | 横屏取色滚动不冲突、旋转保留 | C3 完成 |
| 8 | 存储 `feature/mine/StorageSettingsScreen.kt` | ✅ 已适配（C4） | 用量/清理行权重与行数约束；弹窗状态迁 VM | 横屏/2x 不挤压、确认框旋转保持 | C4 完成 |
| 9 | 其他设置 `feature/mine/GeneralSettingsScreen.kt` | ✅ 已适配（C5） | 回归验证 | 横屏可滚、点击正常 | C5 完成 |
| 10 | 图片格式 `feature/mine/ImageFormatScreen.kt` | ✅ 已适配（C6） | fontScale≥1.5 三列改 2+1 两列自适应换行 | 2x 字体不溢出/不裁切 | C6 完成 |
| 11 | 关于 `feature/mine/AboutScreen.kt` | ✅ 已适配（C7） | 依赖 UpdateAvailableDialog 升级后回归 | 横屏页面 + 更新弹窗 | C7 完成 |
| 12 | 默认音质 `feature/mine/QualityScreen.kt` | ✅ 已适配（C8） | 回归验证 | 横屏可滚、选项可点 | C8 完成 |
| 13 | 播放封面 `feature/mine/CoverSettingsScreen.kt` | ✅ 已适配（C9） | 回归验证 | 横屏可滚、开关正常 | C9 完成 |
| 14 | 字幕设置 `feature/mine/SubtitleSettingsScreen.kt` | ✅ 已适配（C10） | 共用分段控件大字体处理（A4）+ 回归 | 横屏滑杆/分段不截断 | C10 完成 |
| 15 | 随机与循环 `feature/mine/ShuffleRepeatSettingsScreen.kt` | ✅ 已适配（C11） | 回归验证 | 横屏可滚 | C11 完成 |
| 16 | 解码器 `feature/mine/AudioDecodersScreen.kt` | ✅ 已适配（C12） | 改 `LazyColumn`；补 `MiniPlayerClearance`；右侧 tag ≤160dp 两行省略 | 横屏滚动、底部不被盖、tag 不压标题 | C12 完成 |
| 17 | B 站收藏 `feature/favorites/BiliFavoritesScreen.kt` | ✅ 已适配（C13） | 共用 Bili 列表/顶栏升级后回归 | 横屏列表、空态/错误态 | C13 完成 |
| 18 | B 站收藏详情 `feature/favorites/BiliFavDetailScreen.kt` | ✅ 已适配（C14） | 共用 BiliVideoList 升级后回归；定位按钮 840 对齐 | 横屏列表、定位按钮 | C14 完成 |
| 19 | B 站历史 `feature/mine/BiliHistoryScreen.kt` | ✅ 已适配（C15） | 共用 BiliVideoList 升级后回归；未登录门禁 | 横屏列表、空态/门禁 | C15 完成 |
| 20 | 稍后再看 `feature/favorites/BiliToviewScreen.kt` | ✅ 已适配（C16） | 共用 BiliVideoList 升级后回归 | 横屏列表 | C16 完成 |
| 21 | 收藏夹详情 `feature/favorites/FavoriteFolderScreen.kt` | ✅ 已适配（C17） | 弹窗状态迁 VM；共用居中弹层升级；定位按钮 840 对齐 | 横屏列表、重命名/删除/BV 取消防弹层旋转保持 | C17 完成 |
| 22 | 评论 `feature/detail/CommentScreen.kt` | ✅ 已适配（A1/C18） | 矮窗保留视频标题上下文、排序栏对齐 840；长评展开态迁 VM | 横屏排序栏、标题可见、展开态旋转保持 | C18 完成（跨 600dp 列表回首页待 D1） |
| 23 | 评论详情 `feature/detail/CommentRepliesScreen.kt` | ✅ 已适配（A1/C19） | 矮窗保留视频标题上下文；共用 `CommentRow` 展开态迁 VM 后回归 | 横屏列表、标题可见 | C19 完成（长文样本与评论页共用） |
| 24 | 首页推荐词 `feature/mine/HomeKeywordsScreen.kt` | ✅ 已适配（B1） | 已加 `adjustResize`、`imePadding`；草稿/输入词迁 VM；矮窗紧凑顶栏常驻 | 横屏键盘不挡输入/添加、旋转不丢草稿 | B1 完成 |
| 25 | UP 主主页 `feature/space/SpaceScreen.kt` | ✅ 已适配（B2） | 已补 IME 避让/矮窗紧凑顶栏/搜索时隐藏排序行；按钮 48dp；统计与元信息 FlowRow；搜索状态迁 VM | 横屏搜索键盘、触摸目标、旋转保留 | B2 完成 |
| 26 | 备份与恢复 `feature/mine/BackupScreen.kt` | ✅ 已适配（B3） | 已换居中可滚弹层（预览/替换确认）；按钮 FlowRow；开关与确认态迁 VM | 904×407 弹层正文/按钮全可达，旋转保持 | B3 完成 |
| 27 | 登录 `feature/mine/LoginScreen.kt` + `GeetestDialog.kt` | ✅ 已适配（B4） | 矮窗隐藏 Hero、二维码改 148dp 双栏布局、卡片紧凑；极验改同窗口居中弹层且 WebView 高度自适应；表单/标签状态迁 VM | 横屏首屏二维码完整、极验弹层可取消、旋转保留输入 | B4 完成（网页资源加载待复测） |
| 28 | 视频详情 `feature/detail/DetailScreen.kt` | ✅ 已适配（B5） | 矮窗封面封顶居中、紧凑顶栏；Tab/弹层/选择/新建名迁 VM；多选收藏夹改页内单列表浮层；新建收藏夹矮窗紧凑输入；定位按钮对齐居中线；竖屏浮层避开 mini | 首屏可见标题/操作、弹层可达、旋转保留 | B5 完成 |

## 分期步骤

### 阶段 0：计划与基线
- [x] 全页面静态审计完成，建立本计划。

### 阶段 B：P0 页面缺陷（先修不可用项）
- [x] **B1 首页推荐词**：`imePadding` + 草稿/输入词迁入 ViewModel + 紧凑顶栏常驻 + `adjustResize`；单测、构建、lint 与真机 5 项复验通过。
- [x] **B2 UP 主主页**：IME 避让 + 48dp 触摸目标 + 大字体约束 + 搜索框/输入状态迁 VM + 真机验证通过。
- [x] **B3 备份与恢复**：新增 `TingBiliCenteredDialog`；导入预览/替换确认改居中可滚弹层；开关/确认状态迁 VM；真机验证通过。
- [x] **B4 登录 + 极验**：矮窗双栏二维码/紧凑卡片 + 极验同窗口自适应居中弹层 + 表单/标签状态迁 VM；真机验证通过（极验网页加载失败待网络环境复测）。
- [x] **B5 视频详情**：矮窗封面封顶 124dp + 紧凑顶栏；Tab/弹层状态迁 VM；收藏夹多选改页内单 LazyColumn 并保留选择/新建名；新建收藏夹矮窗紧凑输入；定位按钮对齐 840 列；竖屏浮层让出 mini 高度；真机验证通过。

### 阶段 A：通用组件与弹窗基建（跨页面）
- [x] **A1 顶栏**：`TingBiliTopAppBar` 按 fontScale 撑高（2x 下 108dp 不裁切 title/subtitle）、标准顶栏与 CompactPinned 均避让横向 displayCutout、CompactPinned 改 `heightIn(min=40)` 自适应高；评论/回复页矮窗正文顶部补视频标题、排序栏对齐 840 居中列；真机验证通过。
- [x] **A2 弹层正文**：`TingBiliSheetContent` 改为标题/副标题/actions 先测量、正文 `weight(1f, fill=false)` 吃剩余高度，去掉 182/110dp 固定预留；真机验证步长/取色/缓存上限弹层横屏动作固定可见、正文可滚。浏览页弹层不强制迁移 `ModalBottomSheet`（现网浏览页弹层已复用本组件或页内浮层，避免扩大改动面）。
- [x] **A3 通用弹窗**：`TingBiliConfirmDialog` / `UpdateAvailableDialog` / `MainActivity.NotificationDisabledDialog` 统一走 `TingBiliCenteredDialog`（同窗口居中、长正文滚动、actions `FlowRow` 换行）；新建收藏夹及收藏页/收藏夹页弹层草稿状态迁 ViewModel（C17 同步完成）；真机验证横竖屏弹层可达、旋转保持。
- [x] **A4 共用组件**：`BiliNoAuthGate`/`BiliErrorBox` 居中限宽可滚；新增 `TingBiliLocateCurrentButtonOverlay` 让定位按钮贴 840dp 居中列右缘；分段控件 fontScale≥1.5 忽略固定段高、图标上下排、标题/副标题两行；`SettingRow`/`SettingSliderRow` 右侧长值 ≤160dp 两行省略；真机验证 2x 字体与横竖屏通过。

### 阶段 C：基础适配页面逐页加固
- [x] **C1 我的**：底部让出 `MiniPlayerClearance`、header/body 横向 displayCutout 避让；四宫格 fontScale≥1.5 改 2x2 且文字最多两行；退出登录确认态迁 `MeViewModel`。
- [x] **C2 播放设置**：步长弹层显示/草稿迁 `SettingsViewModel`（受控 StepSheet）；快捷档位 `FlowRow` 自动换行；补 VM 单测。
- [x] **C3 外观**：自定义取色浮层去嵌套滚动，取色板高度 `(maxHeight*0.45f).coerceIn(100,200)dp`；草稿/Hex/预览迁 `AppearanceViewModel`；补草稿/Hex 单测。
- [x] **C4 存储**：用量顶行两段权重 + 上限文案 3 行省略；清理行右侧值 ≤120dp 两行省略；弹层/确认态迁 `StorageSettingsViewModel`。
- [x] **C5 其他设置**：横屏打开并滚动到底回归通过。
- [x] **C6 图片格式**：fontScale≥1.5 三列改 2+1 两列布局，标题/后缀/标签不裁切；1x 恢复三列。
- [x] **C7 关于**、**C8 默认音质**、**C9 播放封面**、**C11 随机与循环**：横屏打开并滚动回归通过。
- [x] **C10 字幕设置**：共用分段控件大字体适配（A4）+ 横屏滑杆/分段回归通过。
- [x] **C12 解码器**：改 `LazyColumn`、补底部 `MiniPlayerClearance`、右侧 tag ≤160dp 两行省略。
- [x] **C13 B站收藏**、**C14 B站收藏详情**、**C15 B站历史**、**C16 稍后再看**：共用 Bili 门禁/错误块/列表与定位按钮升级后回归通过（B站历史空态正常）。
- [x] **C17 收藏夹详情**：重命名/删除/BV 取消收藏弹层状态迁各自 VM；新建/重命名弹层受控草稿、旋转保留；定位按钮改 840 对齐浮层；回归通过。
- [x] **C18 评论**：长评展开态迁入 `CommentViewModel`（`expandedCommentIds`），横→竖保持展开；评论页与楼中楼共用该逻辑。
- [x] **C19 评论详情**：共用 `CommentRow` 展开逻辑升级后回归；实测样本为短回复，无长文样本，展开路径与评论页共用。

### 阶段 D：壳层与最终回归
- [x] **D1 单一 NavHost 壳层**：`MainTabsScaffold` 改为全设备唯一 `NavigationSuiteScaffold` 壳（删掉 `MainActivity` 手机 `Scaffold` 分支与重复 `AppRootNavHost`，移除 `MainBottomNav` 重复实现）；手机底栏/宽屏 Rail 随 `layoutType` 切换不重建导航树；壳层统一给内容区下发横向+底部安全区（`systemBars ∪ displayCutout`）；宽屏二级页 mini 统一全局常驻；真机验证通过（跨 600dp 页面/Tab/评论列表/展开态保持，评论横屏继续加载不复现提前结束）。
- [ ] **D2 大字体/平板增强**：1.3x/2.0x 全页面回归；设置页/列表页扩展宽度体验（按需）；迷你条避让高度随实际条高/字体比例自适应（当前固定 76dp 在 2x 下不足）。
- [ ] **D3 全量真机回归与文档收尾**：28 页面验收矩阵、更新 `ADAPTIVE_PLAN.md` 状态记录、提交收尾。

## 问题与决策记录（只追加）

- 2026-12-26：建立计划。静态审计确认 28 页面中仅 4 页做过专项横竖屏适配；其余多为通用限宽 + 矮窗顶栏，5 页存在明确缺陷。暂按 B → A → C → D 顺序执行：先修不可用项，再沉淀通用组件，最后处理壳层状态连续性（D1 改动面大，需单独真机回归）。
- 2026-12-26 **B1 首轮真机验证失败（3 项）**：
  1. 横屏 IME 聚焦后整页 pan 上移，输入框/「添加」/顶栏出屏（`AndroidManifest.xml` Activity 未声明 `windowSoftInputMode`，默认 adjustPan 与 `imePadding` 叠加）→ 已补 `android:windowSoftInputMode="adjustResize"`。
  2. 横屏→竖屏跨 600dp 后草稿与输入词恢复滞后一轮，首轮丢失、再转才回来 → 根因是手机/横屏壳分支不同调用点各挂一次 `AppRootNavHost`（D1 系统性问题），页面级 `rememberSaveable` 不可靠；B1 先将推荐词草稿与输入词迁入 `GeneralSettingsViewModel`，并保留跨分支后仍需做 D1 的结论。
  3. 横屏 IME 拉起后共享 `enterAlways` 顶栏收起卡住，「保存」被状态栏半遮 → B1 顶栏改 `compactScrollAway = false`，矮窗用 40dp 紧凑常驻顶栏；全站其他矮窗页的顶栏收起/恢复问题继续在 A1 统一核查。
  - 修复后已通过 `:feature:mine:testDebugUnitTest`、`:app:assembleDebug`、`:app:lintDebug`；真机复验 5 项全部通过（横屏聚焦输入框/添加/保存均在 IME 上方、顶栏常驻；草稿跨 4 次横竖屏切换保持；未添加输入词跨转屏保留；无崩溃/ANR，设备已恢复）。
  - 备注：`adjustResize` 为全局 Window 配置，后续适配 Login/Space 等输入页直接受益，但需在整体回归时确认不影响播放页；D1 仍需实施，届时可移除各页对跨分支状态丢失的页面级规避。
- 2026-12-26 **B2 首轮真机验证发现横屏 IME 遮挡搜索框（P1）**：UP 详情横屏 407dp 高，IME 弹出后列表可视区仅约 103px；普通 64dp 顶栏 + 排序行占满，`SpaceSearchField` 落到键盘后被完全遮挡。修复：矮窗顶栏改 `compactScrollAway = false`（40dp 紧凑常驻）；`LocalCompactHeight && searchOpen` 时隐藏排序行、去掉顶部 8dp 留白并收紧搜索栏下边距到 8dp，使 48dp 搜索框与关闭按钮完整落在 IME 上方。
- 2026-12-26 **B2 复验残留两处并修复**：① 横屏列表在顶部首次展开搜索时，资料头未滚走导致输入框底边超出 IME 48px → 增加 `compactSearch` 时 `scrollToItem(1)` 吸顶；② 跨 600dp 壳分支时 `rememberTextFieldState` 恢复了旧分支文字（空输入转竖屏回显旧词）→ 进入搜索框时先以 ViewModel 输入值校正一次再开始同步。复验通过（输入框/关闭按钮 bounds 均在 IME 上方；旧词回显两轮测试消除；搜索/关闭/排序行恢复、无崩溃/ANR）。观察项：首次旋转进入立即展开搜索曾出现 1 次 12px 瞬时底部偏差，未能稳定复现，留待 A1/最终慢机回归观察。
- 2026-12-26 **B3 备份与恢复真机验证通过**：横屏导入预览/替换确认均在当前窗口居中显示，标题/可滚正文/操作按钮全部在屏内；替换确认层与预览层跨横竖屏保持；「包含登录信息」旋转保持；未真实导入、无崩溃/ANR；测试文件已清理。额外观察：横屏下系统文件选择器本身只给半屏底栏、列表过窄，属系统组件行为，非 App 缺陷，后续文档可提示横屏选文件不便。
- 2026-12-26 **B4 登录 + 极验真机验证通过（临时测试入口已还原）**：因测试机已登录，临时构建仅将启动页改为 Login 并跳过 session 自动返回，验证后已还原源码并重建正式包；未触碰登录凭证。实测横屏二维码白卡 148dp 完整在首屏、Hero 隐藏、卡片无溢出、倒计时持续；短信/密码/Cookie 输入与显示密码开关跨横竖屏保留；极验居中弹层标题/WebView/提示/取消均完整在屏内、旋转保持、取消可返回（WebView 内极验页面报「验证码加载失败，请重试」，属网络/风控资源加载问题，弹层本体验证通过，待后续网络环境复测）。
- 2026-12-26 **B5 视频详情首轮真机通过 4/5，新建收藏夹弹层失败并记录**：① `TingBiliCenteredDialog` actions 用 Box 未自动横排，导致新建收藏夹「取消」被「创建」叠住 → 改 `FlowRow` 自动换行（B3 备份预览因调用方已有 FlowRow 未暴露）；② 横屏 IME 弹出后 `SheetOverlayHost` 可用高度仅约 107dp，居中弹层标题+输入框+按钮被压没 → 新建收藏夹在矮窗改用无拖拽柄的紧凑单行布局；③ 复验发现新建收藏夹输入名跨 600dp 转屏两方向各保留旧值 → 名称状态上提至 `DetailViewModel`，`CreateFolderDialog` 支持受控 `name/onNameChange`；④ 竖屏收藏夹多选弹层底部操作区被壳层悬浮 mini 条遮挡（既有问题）→ 详情页竖屏给浮层底部让出 `MiniPlayerClearance`（矮窗无 mini 不留白）。
- 2026-12-26 **B5 复验通过**：横屏首屏封面/标题/播放收藏按钮齐全；相关推荐 Tab 旋转保持、吸顶正常；收藏夹多选弹层单一滚动列表可达、勾选跨转屏保留；新建收藏夹横屏无键盘/有键盘/竖屏转横屏输入名（`b5test`→`ptest`）均保留，取消/创建不再重叠；竖屏收藏夹弹层按钮底边 2412px 位于 mini 条顶 2478px 之上；无崩溃/ANR，未产生收藏/新建数据。
- 2026-12-26 **A1 真机验证通过**：横屏评论页顶栏「评论」+ 正文视频标题（底 372 < 排序栏顶 396 不重叠）；排序栏热/新按钮与列表左右留白对称（内容 x144..2568，列表 840dp 居中）；评论详情横屏同样保留视频标题上下文且可滚；本机横屏 displayCutout insets `Rect(120,0-0,0)`（LEFT），标准顶栏与紧凑顶栏返回按钮左缘均从 12 右移到 132 避让；2x 字体（`font_scale=2.0`）竖屏评论页标准顶栏撑高约 108dp、标题/副标题完整不裁切，横屏详情紧凑顶栏自适应高 48dp 标题完整；无崩溃/ANR，字体比例已恢复 1.0。备注：评论副标题 2x 下超长横向省略属既有 `maxLines=1` 设计。
- 2026-12-26 **A2–A4 首轮真机验证 2 项失败并修复**：
  1. 收藏 Tab → 更多 → 新建收藏夹：菜单关闭后弹层不出现。根因：`FavoritesScreen`/`MeScreen` 把弹层作为 `TingBiliScaffold` 旁的第二根节点挂在 Pager 页内，Pager 页只认单个根节点导致浮层被丢弃 → 两页外层改单一 `Box` 包住 Scaffold 与弹层；同时新建/重命名/删除/退出确认状态迁入各自 ViewModel。
  2. 2x 字体竖屏「存储与缓存」标题逐字竖排：15:11 测试包构建早于 `SettingGroup` 右侧值 `widthIn(max=160dp)` + 两行省略改动 → 15:52 包复验标题横排、值 ≤2 行且与标题/说明不重叠。
  - 其余 A2–A4 项首轮通过：步长/取色 BottomSheet 横屏标题/滑杆/快捷档/取消应用均在屏内（取色正文可滚且底部 Hex 可及）；存储「全部清空」确认框横屏按钮不重叠、取消不清缓存；2x 字幕/外观分段不裁切；2x 存储横屏行正常；收藏夹详情定位按钮右缘对齐 840 列（2572px），上滚出现/点击回 P36 后消失（`listAtHeader` 首项≥2 时隐藏符合预期）。
- 2026-12-26 **A2–A4 复验 + C 阶段真机验收全部通过（15:52 构建，含 29 文件改动）**：
  - A2–A4 复验：收藏 Tab 新建收藏夹弹层正常出现，横屏标题/输入框/取消/创建不重叠；输入 `a4test` 横→竖保留，取消后仍 1 个收藏夹；2x 竖屏「字幕缓存」标题 `[96,406][442,532]` 横排、说明 `[96,532][486,980]`、值 `[510,597][870,789]` ≤2 行无重叠，横屏同行正常。
  - C1 我的：1x 横屏标题/正文卡片左缘 x=408~420 避开 cutout 0~120；2x 四宫格 2x2 不挤；退出确认框横→竖仍在、取消仍登录；1x 横屏「退出登录」卡片 `[408,806][2664,878]` 与迷你条 `[1704,938][2664,1172]` 不遮挡。
  - C2/C3/C4：步长弹层点 30s 横→竖保留读数/选中、取消后页面仍 15s，2x 四档单行不溢出；取色浮层横屏点色板草稿 Hex `#934962`，横→竖保留、取消后主题仍 `#FF6699`；2x 深色三分段完整；存储「全部清空」确认框与缓存上限弹层横竖屏可达、取消不改缓存/上限。
  - C6/C10/C12：2x 图片格式 2+1 两列（第三张半宽）不裁切，1x 恢复 3 列；2x 字幕/外观分段文字均在段内不裁切；解码器 35 项 tag 左缘 ≥2188 不压标题（标题右缘 ≤1154）、滚到底「重新读取」可见。
  - C13–C17 回归：B站收藏/收藏夹详情/B站历史空态/稍后再看横屏滚动正常；收藏夹重命名弹层输入 `c17test` 横→竖保留、取消不保存；删除确认框/长按 BV 取消收藏确认框横屏可见、取消不删；无崩溃/错乱。
  - C18/C19：评论长评折叠 h=407 → 展开 h=1067，横→竖后仍 h=1067；楼中楼详情横屏旋转正常（实测回复为短文，无长文可展开样本）。
  - 观察项（P2，已纳入阶段 D）：① 评论页转横屏后因双 NavHost 壳分支重建回到首屏，连续上滑出现「没有更多评论了」而总数 486，长评所在页未加载（D1 单一 NavHost 后复测，必要时再看热门分页 `is_end`）；② 2x 横屏「我的」首屏悬浮迷你条 `[1704,807][2664,1172]` 覆盖四宫格右列上部，滚动可见；固定 `MiniPlayerClearance=76dp` 小于 2x 条高+边距约 138dp → D2 改自适应高度并复验末项。
  - 设备恢复：`font_scale=1.0`、竖屏 1220×2712、自动旋转默认、桌面、IME 收起、crash buffer 空、无 ANR、播放已暂停/无活跃 media session；未新增/删除收藏夹、未收藏/清缓存/应用主题/改设置。测试副作用：搜索词与历史、播放进度为测试值（非仓库数据）。
- 2026-12-26 **D1 单一 NavHost 壳层真机验证通过（6 项）**：
  - 手机竖屏底栏 `[0,2472][1220,2712]`（240px），「搜索/收藏/历史/我的」四项文字完整、依次点击切页选中态正常；内容/列表底 2238、mini 条 `[0,2238][1220,2472]` 条底贴底栏顶 2472 不重叠。
  - 跨 600dp 保态：停在「我的」→横屏仍为「我的」且 Rail 选中；横屏切收藏→我的→竖屏仍「我的」；「存储与缓存」四次横竖切换均停留原页；评论页（共 486 条）竖屏加载并展开长评（h=480→840）→横屏仍同批评论、长评全文可见（6 行）→横屏继续上滑 7 屏均正常加载新评论、不再提前出现「没有更多评论」→返回键回原视频详情。
  - 安全区：rotation1 左 cutout 120 时 Rail 起于 120、二级页返回按钮左缘 132≥120；rotation3 右 cutout 120 时内容右缘 2592（=2712−120），搜索框/更多按钮/迷你条（右 2544）均未进入 cutout。
  - 迷你条：竖屏 Tab 页贴底栏上沿、二级页贴底部安全区且列表上滑可收起；宽屏横屏 Tab 与二级页（存储/评论/详情）均显示 320dp 右下卡片，存储底部「全部清空/刷新统计」不被遮挡，rotation3 右缘 2544≤2592。
  - 壳层回归：横屏 Rail/底栏无裁切、顶栏无重复空白；4 个主 Tab 可滚动；无崩溃/ANR，设备已恢复。观察：评论页横→竖后列表因行高差异滚动位置有偏移，长评已滚出视口未二次复取 bounds；VM 展开集合与已加载列表均保持，未回首页，可在 D3 回归补测。
