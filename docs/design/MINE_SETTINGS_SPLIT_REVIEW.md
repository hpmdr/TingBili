# 「我的 + 设置」横屏分栏结构复审（06bfc77 后）——为何仍别扭与修订蓝图

> 日期：2026-12-28｜维护：UI Design Lead｜性质：**结构复审，只读源码、只写 docs，不改代码、不操作真机；不替用户选档（A/B 待拍板，见 §7）**
> 基线：HEAD `06bfc77 fix(mine): 修复我的与设置横屏逻辑并收敛判定`（已提交）；设计依据 `MINE_SETTINGS_REPAIR_PLAN.md`（A 档阶段 0–4 已实施，本轮多条旧决定被本文 supersede，见 §8）、`ADAPTIVE_REFLOW_PLAN.md` §9、`UI_DESIGN_SYSTEM.md` §6.3。
> 用户原话：「我觉得还是很粗糙，设置左右分栏目的话，怎么左右是一整个页面的，我看别人家的设计，都是右侧设置子页面，左侧的大选项不变化的，你重新仔细调研一下吧，现在的横屏页面逻辑就很别扭」
> 本轮只回答结构问题，不重复 A 档已达成的判定收敛 / 保态 / 去重结论（那些结论本轮复核仍成立，见 §1 注）。

---

## 0. 结论（一句话）

**别扭感不在阈值、文案或左栏宽，而在组合树层级错位：当前实现是「每个二级目的地各建一份完整的 `AdaptiveSplitLayout` + `SettingsNavPane`」，而不是「一个常驻 split 壳、目的地只替换右栏」。** 点左栏/概览卡 = `navigate` 到一个新 Nav2 目的地，NavHost 用 `SharedAxisX` 把**整屏（含左栏）**当一个页面滑动替换；新目的地从零组合一份左栏（内容还换了一套）、右栏则是一整份 `TingBiliScaffold`+全幅顶栏。官方 List-Detail（adaptive skill Step 3 / Nav3 `ListDetailSceneStrategy`）恰恰相反：**list pane 是常驻入口实体、只组合一次，detail 只替换右栏**。修法是把 split 壳**上提为只组合一次的常驻壳**（§5），左栏从此与目的地无关，右栏是真正的详情窗格。此结论不依赖真机新证据——06bfc77 的代码组合树本身即可判定（§2 全部带文件行号）。

> 仍成立、不需重做的 A 档成果（本轮复核）：L1 判定单点（`WindowLayoutPolicy.kt:64-72,85-105`）、1.3/1.5 分工、设置页滚动 saveable 化、五组件去重、HomeKeywords/Backup 归口、双栏无返回箭头+面包屑（`SettingsWorkspace.kt:254-265,283-320`）。本轮**只 supersede 结构层决定**（§8 清单），不动这些。

---

## 1. 用户体感的逐项还原

| 用户说 | 代码事实 | 体感来源 |
|---|---|---|
| 「左右是一整个页面」 | 目的地切换走 root `NavHost` 的 `SharedAxisX` 转场（`AppNavHost.kt:64-69`），整棵 split（含左栏）一起横移进场/退场 | 左栏看起来和右栏同属一个被替换的「页面」，没有「左常驻、右替换」的分工 |
| 「左侧大选项应该不变化」 | 进子页后左栏**内容真的变了**：概览下左栏有资料卡+四宫格+账号卡，子页下三者全消失（§2.3） | 点一次分类，左侧跳变一截，用户合理地认为「左栏被重做了」 |
| 「右侧是设置子页面（独立窗格）」 | 右栏是完整 `TingBiliScaffold`（M3 `Scaffold`）+ 全宽 `TingBiliTopAppBar`（`SettingsWorkspace.kt:270-278`），与单栏时同一套壳 | 右栏自带顶栏/背景/安全区，像「缩小版整页贴上去」，窗格分界只剩 1dp 线（`AdaptiveSplitLayout.kt:69-78`） |
| 「逻辑很别扭」 | 切分类实际走 `openSettingsSection` 的 popUpTo 根 + navigate（`AppNavHost.kt:330-352`）：栈被拆掉重压；返回次数随来源变化（REPAIR_PLAN §11 阶段2 已自认待真机断言） | 同一个左栏点击，在不同来源下行为不一致（有时 pop 回栈内、有时整段重建） |

---

## 2. 当前组合树还原（06bfc77 后，逐层带行号）

### 2.1 壳层三级（自上而下）

```
MainActivity
└─ MainTabsScaffold（全进程唯一、常驻，AppRootNavHost 唯一调用点）
   └─ NavigationSuiteScaffold + Box(shellInsets)
      ├─ AppRootNavHost（root NavHost，start=MainTabsRoute）     ← 目的地在此切换
      └─ MiniPlayerOverlay / TabletMiniPlayer（悬浮层）
└─ LocalWindowLayout（L1 单点，AppWindowLayout）
```

- **常驻的只有 `MainTabsScaffold` 这层壳**（导航轨/底栏、mini 条、安全区下发）。split 壳不在这层——每个目的地自己建（见下）。
- root `NavHost` 有全屏 `SharedAxisX` 转场（`AppNavHost.kt:64-69`）：任意目的地切换都是**整屏**滑动，左栏无豁免。

### 2.2 「我的」Tab 目的地内部（概览态）

「我的」不是 Nav2 目的地，而是 `MainTabsRoute` 里的 `HorizontalPager` 第 3 页（`MainTabsPager.kt:71-83` → `MeScreen`）。

```
MainTabsRoute
└─ MainTabsPager(page=3)
   └─ MeScreen（MeScreen.kt:182-219）
      ├─ split=true → MeWorkspace（MeWorkspace.kt:92-138）
      │    └─ AdaptiveSplitLayout(split=true)
      │         ├─ leftPane: SettingsNavPane(current=null,
      │         │              header=MeWorkspaceHeader(资料卡+四宫格),   ← MeWorkspace.kt:100-112
      │         │              footer=MeAccountCard)                     ← :113-124
      │         └─ rightPane: MeOverviewDashboard（概览摘要卡，:268-361）
      │              └─ 自理背景/statusBarsPadding/cutout/verticalScroll(:310-326)，无顶栏
      └─ split=false → MeSingleColumn（单列整页，MeScreen.kt:236-330）
```

要点：概览态左栏的 `header/footer` **只属于 `MeWorkspace` 这一次组合**；`SettingsNavPane` 本体（`SettingsWorkspace.kt:120-159`）虽是同一函数，但参数不同（`current=null` + header/footer），组合实例、滚动实例都随 `MeScreen` 而生。

### 2.3 任一设置子页目的地内部（如外观）

AppNavHost 为 13 个设置页各注册了一个 sibling `composable<…Route>`（`AppNavHost.kt:97-182`：Appearance/Settings/Quality/Cover/Subtitle/ShuffleRepeat/Storage/General/ImageFormat/HomeKeywords/About/Backup/AudioDecoders）。每个页面组件内部调用**同一份建法、各自一份实例**的 `SettingsSubpageScaffold`（`SettingsWorkspace.kt:237-279`）：

```
<XxxRoute 目的地>（如 AppearanceRoute）
└─ AppearanceScreen
   └─ SettingsSubpageScaffold(currentSection, onOpenSection)     ← 每页各组合一次
      └─ AdaptiveSplitLayout(split, leftWidth)
           ├─ singlePane: TingBiliScaffold(topBar)               ← 单栏时走此支
           ├─ leftPane: SettingsNavPane(current=本页分类)          ← 无 header/footer（:274-276）
           └─ rightPane: TingBiliScaffold(topBar = TingBiliTopAppBar{title/面包屑, 无返回箭头})
                                                            ← 完整 Scaffold+顶栏（:277）
```

与概览态对比，**子页左栏与概览左栏不是同一组合、不是同一滚动容器、不是同一选中来源**：

| 项 | 概览态（`MeWorkspace`） | 子页态（`SettingsSubpageScaffold`） | 影响 |
|---|---|---|---|
| `SettingsNavPane` 实例 | `MeScreen` pager 页组合内（`MeWorkspace.kt:97`） | 各子页目的地组合内（`SettingsWorkspace.kt:275`） | 目的地切换 = 左栏 dispose + 新建，`rememberScrollState()`（`SettingsWorkspace.kt:134`）**新建实例**，左栏滚动回顶；且新目的地 SavedStateRegistry 与 pager 页不同，回不到概览时的滚动位 |
| header | 资料卡（`MeProfileHeader`）+ 四宫格（`MeWorkspaceHeader`，`MeWorkspace.kt:141-180`） | 无（不传 header） | 进子页左栏顶部塌掉一截（H 232dp 宽下约 150dp+），5 项分类**上移跳变**——正是用户感知的「左栏变了」 |
| footer | 登录/退出卡（`MeAccountCard`，`MeWorkspace.kt:113-124`） | 无（不传 footer） | 左栏底部同时变化，退出入口在子页不可达（需回概览） |
| `current` 选中 | 恒 `null`（`MeWorkspace.kt:98`），无选中态 | 本页 `SettingsSection`（如 SETTINGS），子页借父分类高亮 | 选中项在「无→有」之间跳变；用户点概览卡进页时左栏像「换了一份导航」 |
| 滚动 | 左栏本体一个 `verticalScroll`（header+5 项+footer 同滚，`SettingsWorkspace.kt:128-158`） | 同函数同滚，但实例新建、内容高度不同（无 header/footer 时总高骤减） | 即使按旧偏移恢复，视觉位置也必然漂移 |

> 这不是 bugfix 能修的：`header/footer 有无` 是 2026-12-27 设计裁决写进两份文档的（REFLOW §2.3-4、UI_DESIGN_SYSTEM §5.2），理由是 H 左栏高度不足。裁决本身与「左栏恒定」原则冲突，是本轮要 supersede 的决定之一（§8-S1）。高度问题有解（§5.3 紧凑头+粘性结构），不必靠删内容解决。

### 2.4 点击后的实际重组路径（概览 → 外观 → 字幕标准路径）

| 步 | 动作 | 导航栈变化 | 组合变化 |
|---|---|---|---|
| 0 | 横屏停在「我的」Tab | `[MainTabsRoute]`（pager page=3） | `MeWorkspace` 的 split 在 pager 页内组合；左栏=资料+四宫格+5 项+账号卡，`current=null`；右栏=概览仪表盘 |
| 1 | 点左栏「外观设置」或概览「外观」卡 | `MeScreen` 回调 → `navController.navigate(AppearanceRoute)`（`MainTabsPager.kt:73`） | root NavHost 整屏 `SharedAxisX` 转场：**pager 页（含左栏）随 MainTabsRoute 退场 dispose**；`AppearanceScreen` 新建自己的 split：左栏无 header/footer、`current=APPEARANCE`、左栏滚动归零；右栏是带顶栏全称标题「外观设置」的整份 `TingBiliScaffold` |
| 2 | 页内再进二级（如 播放设置 → 字幕） | `navigate(SubtitleSettingsRoute)` 压栈（`AppNavHost.kt:109`） | 又一次整屏转场；`SubtitleSettingsScreen` 再建一份 split，左栏 `current=SETTINGS`、右栏换成「播放设置 / 字幕」面包屑顶栏。左栏再次新建、再次回顶 |
| 3 | 左栏点别的分类（如 存储） | `openSettingsSection`（`AppNavHost.kt:330-352`）：目标不在栈 → 找「工作区根」`popBackStack(root, inclusive=true)` 再 `navigate(StorageRoute)` | pop 掉当前页（及其 SavedState）+ push 新页：等于**整页销毁重建**，左栏第三次新建。目标在栈内（如面包屑回父级）则 `popBackStack` 到该条目，那条条目原实例恢复——**同一手势两种建法**，返回/滚动表现不一致 |
| 4 | 系统返回 | `popBackStack()` 逐层退（`AppNavHost.kt:99,105…`） | 每退一层，该层 split 左栏重新组合一次；退回「我的」时左栏恢复 header/footer 且滚动归零。用户预期「返回只是右栏换回概览、左栏不动」，实际左栏重组+内容跳变一起发生 |

跨断点（旋转）另见 §2.6。

### 2.5 右栏为何像「一整个页面」而非详情窗格

| 维度 | 现状 | 为何像整页 |
|---|---|---|
| 顶栏 | 右栏是完整 `TingBiliScaffold(topBar=TingBiliTopAppBar)`（`SettingsWorkspace.kt:277`），H 时 40dp 紧凑常驻（`TingBiliTopAppBar.kt:70-82`）、L 时常规 TopAppBar（64dp+）。左栏无顶栏（`SettingsWorkspace.kt:132-133` 自理状态栏 padding） | 右栏顶栏规格与单栏页面顶栏**完全同级**，且只罩右栏宽——像「页面被裁了一半贴上去」，不像窗格头。全站规范 §5.2/§6.3 本就要求「双栏不双份顶栏、每栏仅 `PaneHeader`」，此实现是明确偏离且无留痕豁免 |
| 转场 | root NavHost `SharedAxisX`（`AppNavHost.kt:64-69`） | 右栏替换时左栏也滑动——没有「左静右动」的窗格感 |
| 背景 | 左栏 `background`（`SettingsWorkspace.kt:131`）、右栏走 M3 `Scaffold` 默认 `surface`（`TingBiliScaffold.kt:15-22` 未设 containerColor），视觉近同色 | 两栏同底同色，分界只靠 1dp 线，深色下几乎看不见边界 |
| 分隔线 | `AdaptiveSplitLayout.kt:69-78`：1dp `outlineVariant` 0.55 | 规范值没错，但单独存在时分界感弱；官方/系统 Settings 的分界同时靠 list/detail **不同底色层** + detail 头部独立（见 §3） |
| 安全区 | 左栏自理 `statusBarsPadding + cutout 横向`（`SettingsWorkspace.kt:132-133`）；右栏顶栏自理（`TingBiliTopAppBar.kt:98-100,153-154`）；右栏内容再自理滚动 | 三套各自为政且都「像页面根」——新壳应把状态/cutout **在壳层消费一次**（§5.2） |
| MiniPlayer 避让 | 各页自理：页面滚动内容 `.padding(bottom=MiniPlayerClearance)`（如 `SettingsScreen.kt:136,206`，11 页各一份）；左栏只给固定 `Spacer`（`SettingsWorkspace.kt:157`） | 「整页」式避让逐页复制；壳层右栏应统一承接（§5 风险项） |
| 宽 | 左 232/320/360dp（`SettingsWorkspace.kt:104-108`）+ 1dp 线，右栏吃满剩余（H ≈591dp，L 1280 ≈880dp） | 宽度本身合规，本轮不改数值；问题在右栏**内部骨架**而非宽度 |

### 2.6 旋转 / 跨断点现状

- `LocalWindowLayout` 由 `MainTabsScaffold` 上报内容宽单点计算（`WindowLayoutPolicy.kt:126-156` 经 MainActivity），旋转本身不换 NavHost——这层是对的。
- 但 split 判定在**每个目的地内**各查一次 `resolveSettingsWorkspaceSplit`（`MeScreen.kt:182`、`SettingsWorkspace.kt:247`）：竖→横时当前目的地从 `singlePane` 分支翻到 `leftPane+rightPane` 分支，`AdaptiveSplitLayout.kt:54-57` 是「非 split 只渲染 singlePane」的整段分支切换——该目的地的左栏、右栏组合整体重建一次（滚动靠 saveable 恢复，位置在）。横→竖同理。
- 结构化表述：**目的地身份 = 组合树根**。只要 split 挂在目的地内部，任何目的地切换必然重建左栏，旋转必然整树翻面。这是结构决定，不是任何阈值或 `remember` 写法的锅（已 saveable 化的滚动解决的是「旋转不回顶」，解决不了「切分类左栏重组+内容变+回顶」）。

---

## 3. 官方规范对照（adaptive skill / Nav3 List-Detail / 行业惯例）

依据：本仓 `.agents/skills/adaptive` Step 3 与官方 Nav3 Material List-Detail recipe（`references/android/guide/navigation/navigation-3/recipes/material-listdetail.md`）。

| 官方要求 | 官方做法 | 当前实现 | 差距 |
|---|---|---|---|
| list pane 常驻同一组合 | `ListDetailSceneStrategy.listPane()` 的 entry 是**栈底常驻实体**；加 detail 时 list entry 不退出组合（recipe:15-16,20） | list（左栏）随每目的地各建一份，切换即 dispose（§2.3） | **根因差距** |
| detail 只替换右栏 | 栈加 `detailPane()` entry（recipe:118-121），策略引擎只换右 pane；list 的滚动/选中保态由框架托管 | `navigate` 新目的地 + 整屏转场 + popUpTo 重建（§2.4） | 根因差距 |
| 无选中时右栏占位 | `listPane(detailPlaceholder={…})`（recipe:104-108） | 概览靠 `MeWorkspace` 在 pager 页内自建 split 冒充占位，且占位态左栏与 detail 态左栏内容不同 | 占位与 list 未解耦 |
| 两栏时 detail 无返回箭头 | skill Step 3 明令（「Detail screens must not show a back arrow」） | 已对齐（`SettingsWorkspace.kt:265` split 时不传 navigationIcon） | ✅ 保留 |
| Compact 自动单窗、选中保留 | 策略按窗宽自动收为单 pane，选中项不丢（recipe:18） | 靠每目的地内 `split` 布尔分支（`AdaptiveSplitLayout.kt:54-57`），旋转时整树翻面 | 语义等价、机制不等价；常驻壳方案下单窗分支只在壳层一处（§5） |
| 保态：saveable 系列、禁用锁方向 | skill Step 6：`rememberSaveable`/`rememberScrollState()` 工厂、禁 `configChanges` | A 档已 saveable 化（设置页滚动/左栏 `rememberScrollState()`） | ✅ 保留；但左栏实例 per-目的地使保态失效于切分类场景（见 §2.3），属结构问题非工厂问题 |
| 判定单点 | `WindowSizeClass` 壳层算一次、页面消费 | L1 `LocalWindowLayout` 已单点（`WindowLayoutPolicy.kt`） | ✅ 保留 |

**行业惯例**（与官方同向）：Android 系统 Settings 两栏——左列分类树在进任何子页后**原样不动**（同组合、滚动位保持），点子页只换右详情；Gmail 平板版 list pane 常驻、点邮件只换右侧阅读窗格，左栏不随选中重组。二者共同点：**list 是壳，detail 是壳的内容**。这正是用户引用的参照，本轮审计确认其判断成立。

---

## 4. 根本偏差判定（回答任务问题 3）

1. **是。**「每目的地建一份 split」就是根因：左栏的组合身份绑定在目的地条目上，而 Nav2 的目的地切换必然 dispose 上一个。06bfc77 的 A 档（REPAIR_PLAN §7 阶段2）只对齐了**语义**（无返回箭头、面包屑、popTo 纪律），没有、也无法在 Nav2 sibling 目的地模型下对齐**组合身份**——语义对齐了，体感仍是整页替换。
2. **概览与子页左栏不一致本身就是独立问题**，且是偏差中用户最直接感知的一项：同一函数 `SettingsNavPane` 传不同 header/footer/current，H 下高度骤变。即使将来只修组合身份（壳上提）而保留 header/footer 差异，左栏仍会跳变——所以修订蓝图必须同时定死左栏恒定内容（§5.3）。
3. **右栏全幅 `TingBiliScaffold` 确实削弱分界**：完整 Scaffold+全级顶栏+自理安全区使右栏读作「页面」而非「窗格」。改为壳层统一的 pane 容器 + `PaneHeader` 后，分界由「底色层差 + 头部分隔 + 左静右动转场」三者共同建立（§5.2）。
4. 明确**非根因**：阈值（600/840/480、232/320/360）、字号门控（1.3/1.5）、文案、预组合范围——本轮均不归因于它们（见 §0 注）。

---

## 5. 修订蓝图：单个常驻 split 壳（目的地只换右栏）

### 5.1 目标组合树（A/B 两档共用的目标形态，仅机制不同）

```
┌─ SettingsSplitShell（设置域常驻壳，只组合一次；本体在 NavHost 之外或为 NavDisplay 的 Scene） ─┐
│  ┌─ leftPane（恒定组合，与目的地无关） ─────────┐  ┌─ rightPane（按当前选中替换） ────────┐ │
│  │ 紧凑资料行（粘性，48–56dp）                    │1│ PaneHeader（标题/面包屑/动作，40–48dp）│
│  │ ────────────────────────────────────────── │d│ ─────────────────────────────────────  │
│  │ 分类导航（可滚区，5 项 + 概览项*，滚动保态）    │p│ 当前页内容（各自滚动，底加                │
│  │ ────────────────────────────────────────── │  │   MiniPlayerClearance）                │ │
│  │ 账号卡（粘性底，登录/退出）                    │  │ 概览态 = MeOverviewDashboard（占位详情）  │ │
│  └────────────────────────────────────────────┘  └──────────────────────────────────────┘ │
└────────────────────────────────────────────────────────────────────────────────────────┘
* 概览项为待拍板 Q1（§7）：在左栏顶部加「我的（概览）」伪项可点回占位详情，
  使 list 成为可完整导航的列表；不加则回概览只能靠系统返回。
```

要点：**壳只组合一次**；左栏的 header/footer/scroll/current 全部上提为壳状态；右栏内容函数签名不变（页面仍收 `PaddingValues`/滚动状态），只是宿主从「目的地自带 Scaffold」换成「壳的右 pane」。切分类 = 右 pane 的 `AnimatedContent(key=route)` 替换，左栏零重组、零转场。

### 5.2 右栏窗格化（与左栏恒定内容配套，一并定死）

- 右栏不再使用整份 `TingBiliScaffold`：壳提供 pane 容器（背景与左栏拉开一级：左 `surface` / 右 `surfaceContainerLowest` 或反之由实现按主题层级选，同组统一；深色/AMOLED 下仍有可辨层差），`PaneHeader` 高 48dp（H 40dp）含标题（或面包屑）+ 右侧动作，底部 1dp `outlineVariant` 分隔；无返回箭头（Compact 时 PaneHeader 换回带返回箭头的单栏顶栏，由壳决定）。
- 状态栏/cutout 横向安全区由**壳消费一次**（左右各加起始侧 padding），页面与 PaneHeader 不再各自 `statusBarsPadding`（现状三处自理全部收口）。
- `MiniPlayerClearance` 由壳的右 pane 滚动容器统一加底（`MainTabsScaffold` 悬浮层不变）；各页现有 `.padding(bottom=MiniPlayerClearance)` 在嵌入模式下删除以免双倍（文件级清单见 §6）。
- 右栏替换动效：仅右 pane `AnimatedContent` 150–220ms 淡入+轻横移（`FastOutSlowInEasing`），尊重减弱动效；跨断点不整页淡入淡出（沿用设计系统 §4.6）。

### 5.3 左栏恒定结构（解决 H 高度旧裁决的原因为何成立、解法为何不同）

旧裁决（子页删 header/footer）出发点是真的：H 可用高约 350dp，资料卡+四宫格+5 项+账号卡全滚必然挤。解法不需要删减**种类**，需要改左栏**内部布局**：

```
Column(fillMaxHeight)
├─ 紧凑资料行（粘性，不滚；H 时头像 32dp + 名/UID 一行 + 明暗钮右置，≈52dp）
├─ 分类导航 Column(weight=1f, verticalScroll(壳持有))  ← 唯一滚动区，概览项*+5 项
└─ 账号卡（粘性底；H 紧凑一行登录/退出，≈56dp）
```

- 四宫格：移出左栏，作为**概览占位详情（右栏）的顶部快捷区**（它本就是概览语义，放回概览是语义归位）；左栏只留资料行（身份锚点）+ 分类 + 账号。此安排同时使 L 宽下左栏不再重复「概览有什么」。
- 若用户要求四宫格留在左栏（待拍板 Q2），则左栏中段在概览态展开四宫格、子页态收起——但那又回到内容跳变，Lead 不推荐；且须接受「恒定组合、条件显隐」的折中（组合在、高度变，滚动位仍漂移）。
- H 232dp 宽：资料行文字列约 112dp，沿用现有 `compactListenDisplay` 分行写法（`MeWorkspace.kt:443-457`）不截断数值。
- 左栏滚动状态由壳 `rememberScrollState()` 持有（saveable 工厂），**切分类/旋转/回概览均不重置**——此为验收断言项（§5.6）。

### 5.4 点击 / 返回 / 旋转路径（目标语义，A/B 共用状态机；与 REPAIR_PLAN §2.1 图同语义、不同载体）

- **点击**：左栏点分类 → 右 pane 原地替换（AnimatedContent），左栏滚动/选中外的任何状态不变；点概览卡 → 等价于点对应分类；点概览项*（若加）→ 右 pane 换回占位详情。栈深不增（A 档壳内选中态切换；B 档栈加 detail entry）。
- **返回（双栏）**：二级页 → 系统返回/预测性返回先回一级页（面包屑层），再回概览占位，再退设置域回上一页（计数与现 §9 N-1~N-3 一致：SUBPAGE→SECTION→OVERVIEW 共 2 退到概览）。实现上二级→一级在双栏下是「右 pane 替换」而非出栈（A）/栈顶替换（B），不得丢左栏滚动。
- **返回（单栏 Compact）**：维持现压栈语义（OVERVIEW→SECTION→SUBPAGE，顶栏带返回箭头），与现状一致，仅栈内容收敛。
- **旋转/跨断点**：壳层按 `panePolicy` 在「双栏（一壳两 pane）↔ 单栏（仅右 pane 内容全幅）」间切换，**同一选中页不变**；竖→横自动并排显示当前页，横→竖自动全幅显示当前页（返回栈语义按单栏压栈重建当前页）。冷启动在概览不触发任何自动导航。
- **二级页层级**：右 pane 内 `PaneHeader` 面包屑「父分类 / 本页」可点回父级（保留现实现 `SettingsWorkspace.kt:283-320` 的语义与 48dp 命中）；一级页 PaneHeader 只显示分类名。

### 5.5 档位矩阵

| 档 | 壳形态 | 备注 |
|---|---|---|
| S（<600dp） | 无壳：单窗（现状单栏目的地/页面原样） | 壳层 `split=false` 只渲染右 pane 内容全幅；「我的」仍是 pager 单列整页 |
| M（600–839dp） | 单窗为主（官方 Medium 推荐）；内容居中 max 720 | 同 S；右栏预览双栏由页内容器宽判定（现机制保留） |
| H（高<480、字号≤1.3） | 常驻双栏：左 232 + 右 pane | 左栏粘性三段（§5.3）；字号 >1.3 或右 pane <320dp → 单栏回退 |
| L（≥840dp） | 常驻双栏：左 320 + 右 pane | 同 H，行高/间距用常规档 |
| XL（≥1200dp） | 常驻双栏：左 360 + 右 pane 居中 max | 整体 max 1280 居中口径不变 |

### 5.6 验收断言清单（交 device-tester，全部需控件树 bounds 证据）

1. **左栏恒定**：概览 → 外观 → 播放设置 → 字幕 → 存储（经左栏与经概览卡各一轮）每步读控件树：左 pane bounds、5 项 bounds、资料行/账号卡存在性**像素级不变**（仅选中指示差）；左栏滚动到中段后切分类，左栏 `scrollOffset` 不变（锚点行 bounds 不漂移）。
2. **右栏独立**：右 pane 存在 `PaneHeader`（高 40/48dp、底分隔线）、无全级 TopAppBar 高度元素、无返回箭头（双栏）；面包屑在二级页出现且可点回一级；右栏滚动不带动左栏。
3. **转场**：切分类时左 pane bounds 全程静止（录屏/连续控件树采样不得出现左栏横移）。
4. **返回计数**：双栏 SUBPAGE→（返回）SECTION→（返回）概览，共 2 退；单栏逐层退；预测性手势与系统键一致。
5. **旋转保态**：双栏子页中段滚动 → S → 回 H，同页同选中、左右滚动位保持；H rot1/rot3 cutout 不遮左栏资料行与右 PaneHeader。
6. **深链/直达**：从播放页三处入口（默认音质/字幕/封面，`AppNavHost.kt:307-310`）直达二级页，双栏下左栏恒定且高亮父分类、面包屑正确；杀进程恢复后栈顶仍为该二级页、左栏选中正确。
7. **MiniPlayer**：右 pane 滚到底，末行（及危险操作钮）不被悬浮 mini 卡遮（L/H）；Compact 单栏同理。
8. 2x 字体 H 回退单列、深/浅/AMOLED 层差可辨、键盘弹起（HomeKeywords）时右 pane 输入区可见且左栏不被 IME 挤压变形（或全幅单窗避让，验收时记录实际策略）。

### 5.7 与现行规范的冲突处置

本轮 supersede 的旧决定见 §8 清单（逐条注明被替代的原文位置）。净效果：REFLOW §2.3-4「子页左栏只 5 分类」与 UI_DESIGN_SYSTEM §5.2 同条裁决**作废**；REPAIR_PLAN §2.1 规则 5「概览既是左栏上半部分…」作废（概览改为右 pane 占位详情）；§5.2/§6.3 中「右栏保留子页紧凑顶栏」改为「右 pane 用 PaneHeader」，顶栏规范正文同步修订。新旧关系写入 REFLOW §9 索引条（本轮已追加）。

---

## 6. 文件级改造点、A/B 两档改动面与风险（供实现排期；本轮不选档）

### 6.1 A 档（Nav2 手工常驻壳，最小改动面）

**做法**：在 `AppRootNavHost` 外层加一层与 NavHost 同级的常驻壳逻辑——手工版 `ListDetailSceneStrategy`：观察当前目的地，属设置域且 split 时，`Row{ 左 pane（壳持有）; Box{ NavHost } }`，NavHost 本体不搬家（其在树上的位置在设置域内恒定，目的地只换 NavHost 内部内容）；非设置域/单栏时 NavHost 直接全幅。页面通过 `LocalSettingsEmbedded`（CompositionLocal）感知「我被嵌在右 pane 内」。

| 文件 | 改造点 | 风险/备注 |
|---|---|---|
| `app/.../navigation/AppNavHost.kt` | 新增壳分支：目的地属设置域（13 路由 + `MainTabsRoute` 且 pager 在「我的」页）且 `resolveSettingsWorkspaceSplit` 为真时渲染 `SettingsSplitShell{ left=SettingsNavPane(壳状态), right={ NavHost(...) } }`；`openSettingsSection` 在双栏嵌入态改为仅 `popBackStack/navigate` 到目标路由（不再 popUpTo 工作区根重建——目的地切换不再触碰左栏）；`NavigationTest` 同步 | **跨出设置域时 NavHost 会在树上换父**（全幅 ↔ 右 pane `Box`）：全域切换是少数路径（切 Tab 到首页等），会重组 NavHost 子树一次——VM/条目存活于 NavController（在壳之上），`rememberSaveable` 恢复；须真机验首页/收藏滚动与 pager 位置不丢。若不可接受则改 B 档或接受单次重启（决策点 Q3） |
| `app/.../navigation/MainTabsScaffold.kt` | **原则上不动**：壳在其下（`AppRootNavHost` 内层）组合，导航轨/mini 悬浮层/shellInsets 归属不变 | mini 悬浮卡（宽屏右下 320dp）仍盖在右 pane 底端之上——避让由壳右 pane 承接（见下） |
| `feature/mine/.../SettingsWorkspace.kt` | `SettingsNavPane` 改壳持有：加 `scrollState` 形参（壳 `rememberScrollState()`）、粘性三段结构（资料行/导航/账号底）、`current` 由壳按当前路由派生、加可选概览项（Q1）；`SettingsSubpageScaffold` 拆两路：嵌入模式 → `Column{ PaneHeader; content }`（无 `TingBiliScaffold`/顶栏，`PaddingValues` 仅含 PaneHeader 高）；单栏模式 → 现状 `TingBiliScaffold`+返回箭头不变。`SettingsBreadcrumb` 原样保留 | 13 页调用点各加一行判断或在 scaffold 内单点判断（推荐后者，页文件零改） |
| `feature/mine/.../MeWorkspace.kt` | **删除独立 split**：`MeOverviewDashboard` 改为概览占位内容组件（保留卡片生成/两列布局），去除自理 `statusBarsPadding/cutout`（壳统一消费）、去除自有 `verticalScroll` 的 saveable 语义由壳右 pane 容器承接；`MeWorkspace`/`MeWorkspaceHeader` 删除（资料行迁壳、四宫格迁占位详情顶） | MeScreen 分支简化：`split` 时渲染占位详情内容，单栏时 `MeSingleColumn`（需补：单栏时四宫格/资料仍在单列内，两种宿主共用同一内容组件的不同布局——按现 `MeQuickGrid`/`MeProfileHeader` 组件复用拼装） |
| `feature/mine/.../MeScreen.kt` | 删除 `resolveSettingsWorkspaceSplit → MeWorkspace` 分支（`:182-219`）；嵌入概览态只渲染 dashboard 内容；退出确认浮层不变（仍在页面根） | pager 常驻页 Shader：`HomeKeywords` 等在右 pane 内的 IME 行为需复验（§5.6-8） |
| 13 个设置页（`SettingsScreen` 等） | 仅 scaffold 内部改；各页底部 `MiniPlayerClearance` 在嵌入模式由壳右 pane 统一承接后须去重（二选一写死：壳加 或 页加，不得双倍） | 逐页回归底部可达性 |
| `app/.../navigation/Routes.kt` | **零新增路由**（A 档优势：现 13 条 sibling 路由全保留） | 深链（播放页直推二级）天然兼容：NavHost 在右 pane 内 pop/push，左栏恒定 |
| 测试 | `NavigationTest` 改壳语义断言（双栏切分类左栏 bounds 不变属真机断言，单测只断言 `resolveSettingsSplitDomain` 纯逻辑 + 选中派生映射表） | 恢复语义：NavController 本身 saveable，杀进程恢复后壳按栈顶路由派生选中，左栏滚动 saveable 恢复 |

**A 档手势返回风险**：预测性返回由 root NavHost 的 `predictivePop*Transition`（`AppNavHost.kt:68-69`）驱动，整屏动画在设置域内切换时仍会动**整个 NavHost 宽度（含右 pane）**——左栏在壳内静止、右 pane 内容随 NavHost 转场滑动，过渡区会露出壳背景。缓解：嵌入模式下为设置域目的地注册自定义转场（仅右半区交叉淡入）或关闭该域的 SharedAxisX；验收断言 3 将把关。此风险是 A 档手工对齐的固有成本，须在排期中留真机迭代轮次。

**A 档规模估算**：约 8–12 文件（AppNavHost、SettingsWorkspace、MeWorkspace 删除/改造、MeScreen、13 页至多 scaffold 调用一行、NavigationTest），无新依赖。一周内可完成含真机轮次。

### 6.2 B 档（Nav3 `ListDetailSceneStrategy`，官方路线）

**做法**：全量迁 Nav3（依赖 `adaptive-navigation3` 1.5.0 对齐），`NavDisplay` + `rememberListDetailSceneStrategy`；设置域：list pane entry = 常驻 `SettingsNavPane` 实体（无路由条目/或以 WorkSpaceList key 占栈底），`detailPlaceholder` = 概览仪表盘，SECTION/SUBPAGE entries 标 `detailPane()` metadata，Compact 自动单窗保留选中。既有 Routes（@Serializable）多数可直接作 NavKey 复用，壳层 `MainTabsScaffold`/`NavigationSuiteScaffold` 保留、NavHost 调用点替换为 NavDisplay。预测性返回改 `NavigationEvent` handler（沿用既有 skill 要求）。

- **改动面**：全导航（Routes/NavHost/壳层对接/28 页回归/测试重写），50+ 文件、新增依赖、一周级工程（REPAIR_PLAN §7 阶段5 已估算，本轮不重复展开）。
- **试点可行性**：Nav3 的 `NavDisplay` 须为根宿主，无法与现 Nav2 NavHost 半量共存于同一 Activity——「只试设置域」要么整树迁、要么在同 Activity 内嵌双导航器（不推荐：手势/mini/状态双轨）。故 B 档**无低成本试点档**，这是与 A 档的关键差别，选 B 即接受全量排期。
- **回滚**：5b（按域迁完）之前可整树切回 Nav2 分支；之后回滚成本陡增（REPAIR_PLAN §7 已述）。

### 6.3 两档共同的风险与回滚

| 风险 | A 档 | B 档 | 回滚 |
|---|---|---|---|
| 手势/预测性返回 | 设置域转场需定制（上）；嵌套域边界（进/出设置域）仍走 root SharedAxisX 可接受 | Nav3 entry 转场原生以 pane 为单位 | A：恢复每目的地 split 外壳（单文件 `SettingsSubpageScaffold`+`MeWorkspace` 复原）即回 06bfc77 形态 |
| 深链直达二级（进程未起/播放页直推） | sibling 路由不变，天然兼容；左栏选中由壳按路由派生 | 须保证冷启动栈构造含 list entry + detail entry（`rememberNavBackStack(listKey, detailKey)` 形态），验收 §5.6-6 | 同上 |
| 进程恢复/旋转 | NavController + saveable 滚动整体恢复；壳按栈顶派生 | Nav3 `rememberNavBackStack` saveable 同理 | — |
| MiniPlayer 与安全区归属 | 壳在 `MainTabsScaffold` 内容 Box 之下：shellInsets 已在该 Box 消费（横向+底部），壳内左/右 pane 只补起始侧 cutout 与状态栏——**严禁二次消费同一 insets**（现左栏/顶栏各自消费的写法须删除，见 §6.1） | 同左（NavDisplay 置于同一 Box） | 还原外壳即回滚 |
| IME（HomeKeywords/步长弹层浮层） | 右 pane 内 `imePadding` 范围变小，逐页实测（§5.6-8） | 同 | — |

---

## 7. 待主智能体/用户确认（不代选，问题原文转交）

- **Q1 概览项**：左栏顶部是否加一项可点的「我的（概览）」伪导航项（选中态表示右栏是概览占位详情，点它从任意子页回概览而不走系统返回）？（Lead 推荐：加——list 必须是可完整导航的列表，回概览是最高频回路，靠系统返回 1~2 次退是次优；代价是一行常驻高度。）
- **Q2 四宫格归属**：四宫格移入右栏概览详情顶部（Lead 推荐，左栏恒定且语义归位），还是保留在左栏（H 时须压缩为一行四图标或可收起，且重新接受高度协商）？
- **Q3 档位**：A 档手工常驻壳（Nav2 不动路由、8–12 文件、数天、转场需定制且留真机迭代轮次），还是 B 档全量 Nav3（官方路线、无低成本试点、一周级、深链/恢复/手势全量回归）？（Lead 推荐仍为先 A 同 REPAIR_PLAN §7，但本轮补充：A 档必须把「壳」做实、不能停在语义对齐层——06bfc77 的教训正是语义对齐了结构没对齐。）
- **Q4 跨域换父验收**：A 档跨出设置域时 NavHost 子树重组一次（§6.1），是否可接受「切 Tab 到首页时全树重组、靠 ViewModel/saveable 保态」？若不可接受则 B 档或「设置域永不切 Tab」产品改动需另行裁决（涉及 Tab 心智，Lead 不擅改）。
- **Q5 右栏底色层**：左 `surface` / 右 `surfaceContainerLowest` 的一明一暗分工，H 下是否够辨？（无数据，留实现期浅/深/AMOLED 三轮抽查后定，可调。）

---

## 8. 本轮 supersede 清单（对 06bfc77 所依据文档的修订项）

| 编号 | 被替代原文 | 替代结论 |
|---|---|---|
| S1 | `UI_DESIGN_SYSTEM.md` §5.2 与 REFLOW §2.3-4「11 个设置子页宽窗左栏只保留 5 类分类导航（无资料/四宫格/账号卡）」 | 作废。左栏恒定三段：紧凑资料行（粘性）+ 分类导航（可滚）+ 账号卡（粘性底）；四宫格在概览右 pane 内（Q2 待确认）。高度问题由粘性结构解决，不靠删段 |
| S2 | REPAIR_PLAN §2.1 规则 5「概览既是左栏上半部分也是单栏整页；概览右栏=摘要仪表盘占位」 | 概览改为右 pane 的占位详情（`detailPlaceholder` 语义），左栏任何状态下不变；单栏时概览（`MeSingleColumn`）与双栏单窗全幅时的排版分别定义，不再共用「左栏上半」概念 |
| S3 | REPAIR_PLAN §7 阶段2「双栏右栏顶栏不传返回箭头、pane 头加面包屑」的载体（`SettingsSubpageScaffold` 的 `TingBiliScaffold` 右栏） | 语义保留（无返回箭头+面包屑），载体改为壳的 `PaneHeader`；右栏不再使用整份 `TingBiliScaffold`/全级顶栏（UI_DESIGN_SYSTEM §5.2「右栏保留子页紧凑顶栏」、§6.3 同款表述一并修订） |
| S4 | REPAIR_PLAN §7 阶段2 的导航手法（`openSettingsSection` popUpTo+重建）作为双栏切分类的实现 | 双栏切分类改为壳内右 pane 替换（A）/detail 替换（B）；`openSettingsSection` 仅保留单栏压栈与域外进入语义；排期估算「数天」不变，但必须包含真机结构断言轮次（§5.6） |

> 不变并继续有效：H 候选 A 形态数值（左 232+右单列、无返回箭头）、1.3/1.5 分工、三页归口（HomeKeywords/Backup 接外壳、Login 独立）、顶栏全称统一、判定单点与保态写法、§4.4/§5 的去重成果（`SettingsSection` 单点、五组件单点——常驻壳直接复用其成果）。

---

## 9. 实施留痕（2026-12-28 A 档 dev 实施后补记；gate 已 PASS，真机待验）

> 基线：`06bfc77`（§8 supersede S1–S4 的被替代基线）｜实施者：compose-ui-dev｜本节由 UI Design Lead 落盘：结论与 REFLOW §9:2120-2135（dev 拟文与审查修复条目，经最终口径订正）逐项核对源码后定稿。
> **验收状态（最终口径）：构建 / 单测 / lint 已由 gate-verifier 独立复跑 `GATE_PASS`（324 条 0 失败、lint 0 新增、perfDebug 冒烟过），原「待 gate 复跑」句已订正；真机 §5.6 八条结构断言仍待 android-device-tester（结果未回前不写 `DEVICE_PASS`）；下列「完成效果」为静态核对结论，真机结论以 tester 证据为准。**

### 9.1 实施文件清单（与 REFLOW §9:2123 一致，本节只读核对在位）

| 文件 | 改动 |
|---|---|
| `feature/mine/.../SettingsSplitShell.kt`（新增） | `SettingsSplitShellHost`（按 MainTabs 条目作用域取同一 `MeViewModel`、收集资料/概览快照、双栏退出确认互斥渲染）+ `SettingsSplitShell`（非双栏仅透传右 pane；双栏恒定三段左栏） |
| `app/.../navigation/SettingsSplitPolicy.kt`（新增）+ `SettingsSplitPolicyTest.kt`（新增，3 条） | 路由对象 → 壳选中态纯函数单点（13 设置路由归父分类、`MainTabsRoute` + Me 页为 Overview、其余 Hidden） |
| `app/.../navigation/AppNavHost.kt` | 设置域分支在 NavHost 外组合壳（共享 `navHostContent()`，只组合一次）；双栏切分类改 `openSettingsSectionEmbedded`、概览项改 `openSettingsOverview`；单栏保留 legacy `openSettingsSection` |
| `app/.../navigation/NavTransitions.kt` | 新增 `SettingsPane*` 条件转场（域内 180ms 淡入淡出、跨域回退 `SharedAxisX`） |
| `feature/mine/.../SettingsWorkspace.kt` | 新增 `LocalSettingsEmbedded` 与「我的（概览）」项；`SettingsSubpageScaffold` 拆嵌入分支（`Column{PaneHeader + 1dp 分隔 + 内容}`、无 `TingBiliScaffold`/顶栏）/单栏现状两路 |
| `feature/mine/.../MeWorkspace.kt`、`MeScreen.kt` | 删除独立 split（`MeWorkspace/MeWorkspaceHeader/MeProfileHeader`），新增 `MeCompactProfileRow`；`MeOverviewDashboard` 改概览占位详情（顶部四宫格快捷区、去自理安全区/bottom clearance）；`MeScreen` 嵌入态只渲染 dashboard 内容、退出确认嵌入时抑制（单栏页内渲染） |
| `core/ui/.../component/PaneHeader.kt`、`theme/TingBiliTokens.kt` | `PaneHeader` 新增可选 `titleContent`（面包屑替代标题）；新增 pane 底色角色（`settingsLeftPaneColor` = `surface` / `settingsRightPaneColor` = `surfaceContainerLowest`，`TingBiliTokens.kt:147-151`）与 `paneDividerThickness` 1dp / `paneDividerAlpha` 0.55 Token（`:54-56`） |
| `app/.../NavigationTest.kt` | 新增嵌入替换/概览回退用例 1 条 |
| 13 页文件本体、`Routes.kt` | **零改**（13 条 sibling 路由保留、零新增路由；13 页底部 `MiniPlayerClearance` 靠壳侧置 0 去重，页文件不动） |

### 9.2 组合树落地（核对结论）

- **壳只组合一次**：`MainTabsScaffold → AppRootNavHost` 设置域分支（`shellSelection != Hidden`）渲染 `SettingsSplitShellHost{ 左 pane 恒定三段 | 右 pane{ NavHost } }`（`AppNavHost.kt:417-447`），与 §5.1 目标树同形；非设置域/单栏走 `navHostContent()` 全幅（`SettingsSplitShell.kt:147-153`，嵌入标记为假）。
- **左栏恒定三段**：`Row{ Column(左栏宽){ MeCompactProfileRow（粘性）; Column(weight=1f, verticalScroll(壳持有 rememberScrollState())){ 概览项 + 5 分类 }; MeAccountCard（粘性底） } | 1dp 分隔 | 右 pane }`（`SettingsSplitShell.kt:164-230`）——与目的地无关，切分类/旋转/回概览均不重置滚动（`:156`）。
- **Me 嵌入只渲染概览占位、无双左栏**：嵌入态 `MeScreen` 只渲染 dashboard 内容（`MeScreen.kt:184` 读 `LocalSettingsEmbedded`），概览占位详情顶部承载四宫格快捷区；壳与概览共用同一 `MeViewModel` 实例（按 MainTabs 条目作用域下发，`AppNavHost.kt:422-428`），退出确认双栏由壳渲染、单栏由页内渲染互斥（`SettingsSplitShell.kt:115-126`）。
- **跨域换父重组一次（Q4 已接受）**：跨出设置域时 NavHost 在树上换父（全幅 ↔ 右 pane `Box`），子树重组一次；状态靠 NavController（位于壳之上）+ saveable 保态，须真机验首页/收藏滚动与 pager 位置不丢（§5.6 断言范围）。

### 9.3 转场与安全区 / MiniPlayer 归壳（核对结论）

- **转场**：设置域内目的地注册 `NavTransitions.SettingsPane*` 条件转场——两端均在设置域时仅 `fadeIn/fadeOut(tween(180ms, FastOutSlowInEasing))`，跨域回退根 `SharedAxisX`（`NavTransitions.kt:103-143`，`PANE_FADE_MS = 180`）；因 NavHost 已嵌在右 pane 容器内，位移也只发生在窗格宽度内，左栏静止。预测性返回仍为 NavHost 级 `PredictiveSharedAxisX`（库限制），观感待真机确认（§5.6-3）。
- **安全区归壳一次消费**：壳根 `statusBarsPadding` + 横向 `displayCutout` 一次应用（`SettingsSplitShell.kt:164-168`），左右 pane 与嵌入页不再各自消费；非双栏壳不消费任何安全区（页面顶栏自理，`:147-153`）。
- **MiniPlayer 去重**：右 pane 容器统一 `.padding(bottom = MiniPlayerClearance)`，同时 `LocalMiniPlayerClearance provides 0.dp` 使各页自带底部避让自动失效（`SettingsSplitShell.kt:231-245`）——13 页零改、不双倍（与 §5.2/§6.1「二选一」口径一致，选「壳加」）。

### 9.4 验收状态（待验证，不冒报）

- **构建 / 单测 / lint（最终口径）**：**gate-verifier 已独立复跑并 `GATE_PASS`**（324 条单测 0 失败、`:app:lintDebug` 0 新增、`:app:assemblePerfDebug` 冒烟过）；dev 自检 324 条为审查修复前基线、审查修复轮 dev 自检 shell 被拒未运行的历史事实不变（与 REFLOW §9:2130/2134 最终订正口径一致），本节原「待 gate 复跑、未跑通前不写通过」句已被 gate 复跑结果 supersede。覆盖范围含 `:app:assembleDebug`、`:feature:mine/:core:ui/:app` 相关单测（`SettingsSplitPolicyTest` 3 条与 `NavigationTest` 嵌入用例）与 `AppNavHost.kt:422` 的 `remember(navController, backStackEntry)` lint 修复（见 §9.6 改法二）。
- **真机**：未做（按分工由 android-device-tester 执行）。**待验 §5.6 八条断言**：1 左栏恒定（bounds/滚动零漂移）2 右 pane 独立（`PaneHeader` 40/48dp + 分隔、无全级顶栏/无返回箭头、面包屑可点）3 转场左栏静止 4 返回计数（双栏 SUBPAGE→SECTION→概览 2 退、预测性与系统键一致）5 旋转保态 + cutout 6 深链直达二级 + 进程恢复 7 MiniPlayer 避让（L/H + 单栏）8 2x 字体 H 回退、深/浅/AMOLED 层差、HomeKeywords IME 时右 pane 可见且左栏不变形。
- **已知待验风险**（承 REFLOW §9:2126）：预测性返回过渡区露壳背景观感、跨域换父一次重组保态、深链直推时面包屑回父级栈形与 legacy 略有差异——均以真机结论为准，FAIL 则按 §6.3 回滚点（恢复每目的地 split 外壳即回 06bfc77 形态）返工。

### 9.5 与既有留痕的对齐

- 与 REFLOW §9:2120-2126（常驻壳 A 档实施条）逐项一致：组合树、转场 180ms、壳级安全区、MiniPlayer 置 0 去重、Q1–Q5 已拍板项（加概览伪项/四宫格入右 pane 顶部/A 档零新路由/跨域一次重组可接受/左 `surface` 右 `surfaceContainerLowest`）均对齐；REFLOW §9:2128 的「复审索引（未实施）」条为本轮复审的历史条目，被 §9:2120-2126 的实施条 supersede 其实 施状态句（蓝图与 supersede 清单本身不变）。
- 与 §8 supersede 清单的对应：S1（左栏恒定三段）→ `SettingsSplitShell.kt:170-219`；S2（概览改右 pane 占位）→ `MeOverviewDashboard` 占位详情 + 顶部四宫格；S3（`PaneHeader` 载体）→ `SettingsWorkspace.kt:298-351` 嵌入分支；S4（壳内替换）→ `AppNavHost.kt:495-519`。设计系统 §5.2/§6.3 已同步修订（supersede 句式落点见各节条目），REPAIR_PLAN §12 末尾已补索引一行指向本节。

### 9.6 编译与 lint 补记（2026-12-28，compose-ui-dev 修复，与 REFLOW §9:2130 对齐）

- **根因**：`app/.../navigation/AppNavHost.kt:414` NavHost 内容 lambda 结尾误写 `)`（应为 `}`）——多余 `)` 使其后 463 行起的顶层函数被解析为局部函数，`openSettingsSectionEmbedded` 等连锁未解析（REFLOW §9:2130 记「83 行连锁未解析」）；该函数本体（`:495`）与嵌入/单栏分流接线经核无误。
- **改法一（编译）**：`:414` `)` → `}`。纯括号残留修正，壳组合/选中派生/嵌入替换语义不变。
- **改法二（顺修 lint 新增 error）**：`getBackStackEntry(MainTabsRoute)` 外的 `remember(navController)` → `remember(navController, backStackEntry)`（REFLOW §9:2130 记 `:423`，现源码 `:422-424`）。MainTabs 条目取值不变，仅补齐 remember key 合规（条目身份随 backStackEntry 变化时正确失效），无行为变化。
- **验收状态（历史句，superseded by §9.7/最终条）**：当时记「dev 自检通过，待 gate 独立复跑」——dev 运行 `:app:assembleDebug` + `:core:ui/:feature:mine/:feature:detail/:feature:favorites/:feature:player/:feature:space` 单测 + `:app:testDebugUnitTest`（`*NavigationTest*` 32 条、`*SettingsSplitPolicyTest*` 3 条，合计 324 条全 pass）+ `:app:lintDebug`（0 errors、12 条存量 warnings 零新增）+ `:app:assemblePerfDebug` 冒烟，BUILD SUCCESSFUL；该「待复跑/不冒报 gate」句已由 §9.7 最终条 supersede：gate-verifier 已独立复跑 `GATE_PASS`（324 条 0 失败、lint 0 新增、perfDebug 冒烟过）。真机 §5.6 八条结构断言仍待 android-device-tester，未验、不写 `DEVICE_PASS`。
- **回滚**：还原上述两处 hunk（`:414` 括号、`:422-424` remember key）。

### 9.7 审查修复轮（gate 已 PASS，2026-12-28，与 REFLOW §9:2132-2135 最终口径对齐）

> 来源：android-code-reviewer REVIEW_BLOCK（P1×2、P2×4，REFLOW §9:2133）。本节只读核对源码在位；**验收状态（最终口径）：gate-verifier 已独立复跑并 `GATE_PASS`（324 条单测 0 失败、lint 0 新增、perfDebug 冒烟过）**；324 条为审查修复前 dev 自检基线、审查修复轮 dev 自检 shell 被拒未运行的历史事实不变，本节原「待 gate 复跑」句与 §9.6 历史句均以本最终条为准（REFLOW §9:2134-2135 已同步订正）。`1.3f` 两处语义不变：`WindowLayoutPolicy.kt:72` L1 分栏门控（≤ 通过）+ `DetailLayoutPolicy.kt:42` 密度阈值（≥ 收起，方向相反，见 `:37-42` 注释）。

- **P1 壳顶层订阅删除**：`SettingsSplitShellHost` 删除顶层流收集与概览快照构造、不再构造 `overview`/`totalListenMs`，仅透传 VM 与 lambda（`SettingsSplitShell.kt:48-50,63-65` KDoc 与实现）；`session` 改由左栏叶子各自订阅——`ShellProfileRowLeaf`（`:210`）与 `ShellAccountCardLeaf`（`:228`）`collectAsStateWithLifecycle()`，四宫格/概览数据只由右 pane 内 `MeScreen` 消费。
- **P1 横向 cutout 删（supersede §9.3「壳根横向 cutout 一次应用」句）**：壳内删除横向 `displayCutout` `windowInsetsPadding`，modifier 链收敛为「外层 `MainTabsScaffold` shellInsets(Horizontal+Bottom) + 壳 `Row.statusBarsPadding()`」（`SettingsSplitShell.kt:41-42,122-127`）——横向（含 cutout）只消费一次（外层），顶部状态栏外层未消费、仅壳根一次。
- **P2 二级切分类栈统一**：`openSettingsSectionEmbedded` 栈外目标改为 `popUpTo` 工作区根(inclusive) 后压入，栈形收敛「Tabs + 目标一级」、系统返回直达概览（`AppNavHost.kt:491-492,511-518` KDoc 与本体），单栏 legacy 不动；`NavigationTest` 嵌入用例同步新栈形并补「返回直达 tabs」（REFLOW §9:2133，计数 324 不变，gate 已复跑 `GATE_PASS`，本节不改数值）。
- **P2 账号卡 compact**：`ShellAccountCardLeaf` 的 `compact` 改用 `window.heightCompact` 现值经壳参数传入（`SettingsSplitShell.kt:112,167-171,221-233`），L 常规档恢复非紧凑，不再写死。
- **P2 KDoc 兜底**：`SettingsNavPane` 标注兜底专用（常态由常驻壳恒定组合，`SettingsWorkspace.kt:123-127`）、`SettingsSubpageScaffold` 非嵌入 split 分支标注「仅 `tabsEntry==null` 时壳不可达走此路」（`SettingsWorkspace.kt:278-279`）。
- **lint `remember(key)` 补记**（承 §9.6 改法二，与 REFLOW §9:2130 对齐）：`AppNavHost.kt:422` `remember(navController, backStackEntry)` 取 MainTabs 条目，key 由 `navController` 补 `backStackEntry`，条目不变、仅合规，gate lint 已复核 `GATE_PASS`（0 新增）。
- **待验（真机，不冒报）**：gate 已独立复跑 `:app:assembleDebug` + 相关模块单测（`NavigationTest`/`SettingsSplitPolicyTest` 在内，324 条 0 失败）+ `:app:lintDebug`（0 新增）+ `:app:assemblePerfDebug` 冒烟过，本轮 gate 状态为 `GATE_PASS`（原「待复跑」句已订正）；真机 §5.6 八条断言仍待 android-device-tester（结果未回前不写 `DEVICE_PASS`，断言清单不变，见 §9.4 第二条），尤其新增栈形下「双栏 SUBPAGE→SECTION→概览」返回计数与预测性返回观感（P2-c 本轮不强改，REFLOW §9:2133）。
- **回滚**：逐项 revert 本轮 hunk 即恢复审查前形态（叶子收集改回 Host 顶层收集、恢复壳内 cutout 声明、嵌入函数恢复 `popUpTo` 当前条目、账号卡 `compact` 写死、两处 KDoc 还原），无路由/数据/依赖变更，13 页文件仍零改（REFLOW §9:2135）。
