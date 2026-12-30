# 横屏「我的」切换逻辑重设计蓝图（Gemini 宽屏三区参照）

> 日期：2026-12-29｜维护：UI Design Lead｜性质：**设计蓝图与留痕，只读源码、只写 docs/design/，不改业务代码、不操作真机；待确认项经用户拍板后才由开发实施（§10 问题原文交主编排者转达，不代选）**
> 基线：HEAD `0258adf`（常驻分栏壳 A 档已实施，`SettingsSplitShell` 在位）。依据：`MINE_SETTINGS_SPLIT_REVIEW.md`（下称 SPLIT_REVIEW，§5 蓝图/§9 留痕）、`MINE_SETTINGS_REPAIR_PLAN.md`（下称 REPAIR_PLAN）、`MINE_PORTRAIT_WEB_REPLICA_SPEC.md`（竖屏「我的」结构盘点）、`UI_DESIGN_SYSTEM.md` §5.2/§6。
> **2026-12-30 修订**：§14「横屏 Tab 横滑卡壳结构性修复裁决」调整三区宿主——`MainTabsRoute` **不再套分栏壳**，Expanded 下「我的」三区由 pager 第 3 页自身渲染，`SettingsSplitShellHost` 只包裹我的域子路由（设置/登录/B站三列表/收藏夹详情）。本文其余涉及「MainTabs-Me 进壳」「壳随 MainTabs 组合」的表述以 §14 为准，历史留痕不改写。
> 参考来源：Gemini 共享应用 `https://share.gemini.google/e8oGxDiNit59`，由主编排者在用户 Chrome 实测（预览 iframe 内应用），**以实测描述为准，本轮未再打开该链接**。实测结构摘要：横屏（宽容器）下「我的」域 = 最左图标导航栏（搜索/收藏/历史/我的四签竖排）+ 左侧常驻面板 + 右侧详情面板三部分并存；左面板 = 竖屏「我的」概览整块（账号卡+四宫格+5 分组行带副标题与箭头、选中高亮+底部登录按钮），不随右栏切换变化；点左面板任意行/格/账号卡 → 右面板整块替换（无返回箭头、栈不增长、左高亮同步），右面板内再点子行 → 右面板换子页面且标题旁出现返回箭头、点箭头退回分类页，两栏各自独立滚动；切顶栏页签离开 → 只剩导航栏+居中单列内容，不保留左右两栏。

---

## 1. 一句话结论

现行常驻壳已达成「壳只组合一次、左栏不变、右栏替换」（SPLIT_REVIEW §5），但**左栏内容与右栏层级仍与参照相反**：现左栏是紧凑三段（粘性资料行+仅标题的 6 项导航+粘性账号卡），四宫格被放在右栏概览顶部（SPLIT_REVIEW Q2 决策），右栏子页无返回箭头只靠面包屑，登录/B站列表在宽屏下整屏离开壳。本蓝图把宽屏「我的」域改为参照的三区形态：**图标轨恒在（宽屏我的域内）+ 左面板=竖屏概览整块单滚动 + 右面板整块替换（主级无箭头、子级带返回箭头）**；单栏（S/M/字号回退）形态与现行完全一致，不动。

## 2. 现状核实（HEAD 0258adf，带文件:行号）

| 项 | 现状事实 |
|---|---|
| 壳组合 | `AppNavHost.kt:417-447` 设置域分支在 NavHost 外组合 `SettingsSplitShellHost`（只一次）；`shellSelection==Hidden` 时 NavHost 全幅，跨域换父重组一次（SPLIT_REVIEW §9.2 已接受 Q4） |
| 壳域判定 | `SettingsSplitPolicy.kt:44-54`：13 设置路由 + `MainTabsRoute` 且 pager 在 Me 页（page==3）才入壳；其余 Hidden |
| 左栏 | `SettingsSplitShell.kt:129-173`：粘性紧凑资料行（`MeCompactProfileRow`，头像 32/40dp+名/UID+明暗钮，`MeWorkspace.kt:54-101`）+ 唯一可滚区（`SettingsOverviewNavItem`「我的（概览）」伪项 `SettingsWorkspace.kt:195-209` + 5 分类行，**只有标题无副标题**）+ 粘性底账号卡；滚动 `rememberScrollState()` 壳持有（`:115,145`） |
| 四宫格 | 在右栏概览占位详情顶部（`MeWorkspace.kt:176-186` `MeOverviewDashboard` 内 `MeQuickGrid`），左栏无；点格：本地缓存→`StorageRoute` 留壳内，其余三格→`BiliFavorites/History/ToviewRoute`（`MainTabsPager.kt:78-80`）**离开壳全幅** |
| 右栏概览 | `MeOverviewDashboard`（`MeWorkspace.kt:119-223`）：四宫格+5 张摘要卡，与左栏分类重复表达，仅分类可点 |
| 右栏设置页 | 嵌入分支 `SettingsWorkspace.kt:306-356`：`PaneHeader`（标题/面包屑、无返回箭头）+ 内容，无整份 Scaffold；二级页靠面包屑点父分类（`:388-427`，已带 `Role.Button`+「返回X」语义） |
| 登录 | `LoginRoute` 不在设置域：点左栏资料行/账号卡（`SettingsSplitShell.kt:217,232`→`AppNavHost.kt:439-441`）`navigate(LoginRoute)` 后壳消失、整屏登录页（自带 `TingBiliScaffold`+返回箭头顶栏，`LoginScreen.kt:168-172`） |
| 切分类 | `openSettingsSectionEmbedded`（`AppNavHost.kt:496-522`）：目标在栈→pop 到它；不在栈→`popUpTo` 工作区根 inclusive 后压入目标一级，栈形「Tabs+目标一级」；概览项走 `openSettingsOverview`（`:525-529`）pop 回 MainTabs |
| 进子页 | 右栏子行普通 `navigate` 压栈（`AppNavHost.kt:151-155,222-224`），栈深 +1；系统返回逐层退（SPLIT_REVIEW §5.4：SUBPAGE→SECTION→概览共 2 退） |
| 导航轨 | `MainTabsScaffold.kt:126,177`：仅 `inTabs`（MainTabs 目的地）显示轨/底栏；进任一 sibling 目的地 `layoutType=None`，**设置页/Login/B站列表均无轨**；轨选中按 `pagerState.currentPage`（`:81-84`） |
| 切页签 | pager `beyondViewportPageCount=1`（`MainTabsPager.kt:36`）：Me 页（3）与搜索页（0）相距 3，互切时 Me 页销毁、靠 saveable 恢复滚动（`MainTabsPager.kt:23-24` 口径）。切到搜索页时 `shellSelection=Hidden`，只剩轨+pager 单列——**此点已与参照一致** |
| 安全区/Mini | 外层 `MainTabsScaffold` shellInsets（Horizontal+Bottom）一次消费（`MainTabsScaffold.kt:116-123,179-184`）；壳根 `statusBarsPadding()` 一次（`SettingsSplitShell.kt:122-127`，横向含 cutout 不重复）；右 pane 容器 `.padding(bottom=MiniPlayerClearance)` + 嵌入时值置 0 去重（`:184-198`） |
| 保态 | 设置页滚动 saveable 工厂、草稿在页面 VM（HomeKeywords `HomeKeywordsScreen.kt:65`、Login `LoginViewModel.kt:60` 口径）；左栏滚动、资料/概览流的订阅纪律见 SPLIT_REVIEW §9.3/§9.7（叶子订阅、壳顶层不收集） |

与 REPAIR_PLAN 的关系：其判定收敛（L1 单点、1.3/1.5 分工）、保态、五组件去重、HomeKeywords/Backup 归口、Login 独立等结论**全部保留**（见 §3 保留清单）；本蓝图只 supersede SPLIT_REVIEW §8 S1–S4 已落地的**内容分配与层级交互**（见 §11 清单 T1–T8），不动 A 档机制（Nav2 手工常驻壳、零新路由、零新依赖）。

## 3. 目标形态：宽屏「我的」三区

### 3.1 三区构成

```
宽屏我的域（split 成立时）：
┌─ 导航轨（80dp，NavigationSuiteScaffold）─┬─ 左面板（232/320/360dp）─┬─1dp─ 右面板（弹性）─┐
│ 搜索 收藏 历史 我的（图标上文字下）        │ 账号头块              │ PaneHeader          │
│ 宽屏我的域内恒在（含子页/登录/B站列表）；  │ 四宫格卡              │  主级: 标题, 无箭头    │
│ 切到其他页签 → 仅轨+居中单列（无左右栏）   │ 5 分组行(副标题+箭头)  │  子级: ←箭头+标题     │
│ 单栏形态轨显隐不变（仅 pager 页显示）      │ 底部登录/退出按钮      │  内容(各自滚动)        │
└──────────────────────────────────────────┴────────────────────────┴──────────────────────┘
```

| 区 | 存在条件 | 内容 | 滚动 | 宽度 |
|---|---|---|---|---|
| 导航轨 | 宽屏 split 成立且当前在「我的」域（§6 统一口径）；切其他页签时轨保留、左右栏卸载 | 4 页签（搜索/收藏/历史/我的），选中按当前域派生（我的域恒亮「我的」） | 无 | 80dp（M3 rail 现行值，不改） |
| 左面板 | 同上且 L0=我的 | 竖屏概览整块（§3.2），恒定组合、与右栏无关 | **整块单滚动区**（壳持有 saveable `rememberScrollState()`），不分段粘性（待确认 Q4） | 沿用现行 `resolveSettingsLeftWidth`：H 232 / L 320 / XL 360（`SettingsWorkspace.kt:116-120`）数值不改 |
| 右面板 | 同上 | `PaneHeader`（48dp，H 40dp；子级带返回箭头）+ 当前页内容；初始态=占位或默认页（待确认 Q1） | 每页各自 saveable 滚动，与左/右其他页互不带动 | 弹性吃满剩余；≥720dp 时页内预览+控件等既有宽内容规则不变 |

### 3.2 左面板内容（= 竖屏概览整块，组件复用单列实现）

顺序与竖屏 `MeSingleColumn`（`MeScreen.kt:236-330`）一致，仅宽度适配与头部压缩：

1. **账号头块**：渐变底（`primaryContainer→surface`）+ 标题行「我的」+ 明暗切换钮 + 资料行（头像/昵称/UID 或「登录后同步你的收藏与历史」/收听时长）——复用 `MeHeader`（`MeScreen.kt:367-`）但 H 紧凑档头像收至 40dp、内边距收紧；未登录整行可点→右栏登录页（§5）。232dp 宽下名/UID 沿用现有分行写法（`MeWorkspace.kt:443` 现 `compactListenDisplay` 口径思路，数值不截断）。
2. **四宫格卡**：复用 `MeQuickGrid`（`MeScreen.kt:575-620`）单点实现，顺序/图标/值行不变（B站收藏/B站历史/稍后再看/本地缓存）；格宽 <64dp 时 2×2（由容器宽纯函数决定，与现有「fontScale≥1.5 退 2×2」1.5 口径叠加，见 §6）。四格点击去向见 §4 迁移表。
3. **分组设置行**：复用 `MeSectionRows`（`MeScreen.kt:337-352`）+ `meSectionSubtitle`（`:355-363`）单点生成，两组小标题（个性化与播放/空间与其他）与竖屏一致；行结构 = 图标底+标题/副标题+右箭头，当前右栏对应项**高亮**（选中底+边框+3dp 指示，复用 `SettingsNavRow` 选中皮肤 `SettingsWorkspace.kt:211-272`，并对 TalkBack 保持 `selectable/Role.Tab`）。
4. **底部登录/退出卡**：复用 `MeAccountCard`（`MeScreen.kt:675-728`），未登录「登录哔哩哔哩账号」→右栏登录；已登录「退出登录（名）」→确认框（壳渲染口径不变，`SettingsSplitShell.kt:79-88`）。去留/粘性见待确认 Q3。

### 3.3 与现有常驻壳的差异清单（保留 / 推翻）

| # | 项 | 现状（0258adf） | 目标 | 处置 |
|---|---|---|---|---|
| 1 | 左栏组成 | 粘性资料行+6 项纯标题导航+粘性账号卡 | 竖屏概览整块（账号头+四宫格+带副标题分组行+底按钮） | **推翻重组**（T1） |
| 2 | 左栏滚动 | 中段唯一可滚、头尾粘性 | 整块单滚动（推荐，Q4 待确认） | 推翻结构、保留壳持有 saveable 一条 |
| 3 | 「我的（概览）」伪项 | 左栏顶部常驻、点回右栏占位 | 删除：左面板本身即概览，无回跳需求；回初始态靠系统返回/切页签（§4） | **删除**（T2） |
| 4 | 四宫格位置 | 右栏概览顶部 | 左面板账号头之下（竖屏原位） | **回迁**（T1） |
| 5 | 右栏初始/概览占位 | `MeOverviewDashboard`（四宫格+5 摘要卡） | 占位提示或默认主级页（Q1）；摘要卡与左行重复、删除 | 推翻（T3） |
| 6 | 壳域成员 | 13 设置路由 + MainTabs-Me | 再纳入 Login、BiliFavorites、BiliHistory、BiliToview、BiliFavDetail（宽屏入右栏；单栏维持全幅压栈） | **扩张**（T4） |
| 7 | 右栏子页头 | `PaneHeader` 无箭头 + 面包屑可点回父 | `PaneHeader` 带**返回箭头**（48dp 命中）回父级；面包屑保留为标题区文字或与箭头并存（Q6） | 推翻无箭头（T5；偏离通用 list-detail，理由见 §4 注） |
| 8 | 后备左栏 `SettingsNavPane` | 兜底分支专用（`tabsEntry==null`） | 与新左面板共用同一组件（单点），不再保留纯标题版分叉 | 收敛（T6） |
| 9 | 导航轨显隐 | 仅 pager 页显示 | 宽屏我的域内（含子页/登录/B站）恒在；单栏不变 | **推翻单栏外全隐**（T7，§6） |
| 10 | 壳机制本身 | Nav2 手工常驻壳只组合一次、左栏与目的地解耦 | 不变（目的地仍只换右栏 NavHost 内容） | **保留** |
| 11 | 判定/保态/去重 | L1 单点、1.3/1.5、saveable 工厂、五组件单点、叶子订阅 | 不变 | **保留** |
| 12 | 切分类手法 | `openSettingsSectionEmbedded` popUpTo 替换、栈深不增 | 沿用并泛化为「左面板主级目的地统一替换」（§8），仅扩映射表 | 保留+泛化 |

## 4. 切换状态机

### 4.1 层级定义（3 层）

| 层 | 名称 | 取值 | 载体 |
|---|---|---|---|
| L0 | 页签域 | 搜索 / 收藏 / 历史 / **我的（宽屏三区）** / 域外全幅页（播放/详情等） | pager 页号；sibling 目的地栈顶 |
| L1 | 左选中项 | 无（初始占位）/ 账号（登录）/ 四格（B站收藏·B站历史·稍后再看）/ 外观 / 播放 / 存储 / 其他 / 关于 | 由栈顶路由纯函数派生（`SettingsSplitPolicy` 扩张版，唯一映射点） |
| L2 | 右栏深度 | D0 占位（无选中）→ D1 主级页 → D2 子页面（带箭头） | Nav2 栈：MainTabs / Tabs+主级 / Tabs+主级+子级 |

层级关系：L1 由 L2 栈顶决定（子页归父级高亮，对齐现行 `settingsSectionForRoute` 口径）；点左面板主级项把 L2 置 D1（替换，栈深不变）；点右栏子行把 L2 置 D2（压栈 +1）；点箭头/系统返回在 L2 内逐层退。**主级页之间互跳不经 D0**（直接替换），所以「栈不增长」仅对主级互跳成立，D1→D2 仍压一层（这是参照实测「子页带箭头」的前提）。

> 与官方 List-Detail（adaptive skill Step 3「detail 不显示返回箭头」）的偏离说明：参照实现与 Android 系统 Settings 平板版子页均为「子级带箭头回父」，且本域 D2 是**右栏内二级深度**而非独立 detail 目的地——箭头只退右栏一层、不退域，符合用户实测与行业惯例；D1 主级仍无箭头，系统返回在 D1 的语义见迁移表第 9–10 行。偏离须在 `UI_DESIGN_SYSTEM.md` §5.2 留痕（实施时同步，本蓝图 §11-T5）。

### 4.2 完整迁移表（宽屏 split 成立时；单栏语义见 §6，不在本表）

> 「栈变化」以 Nav2 栈记（T=MainTabsRoute）。左高亮：●=选中高亮，○=无高亮，其余行不变。

| # | 触发（当前层级） | 右栏结果 | 左栏高亮 | 栈变化 |
|---|---|---|---|---|
| 1 | 点分组行（L0=我的，任意 L1/L2） | 替换为该分类一级页（D1，无箭头） | 该分类行 ● | popUpTo 我的域主级根 inclusive 后压目标一级：恒「T+一级」；目标已在栈（D2 点父类行）→ pop 到该一级 |
| 2 | 点四宫格·本地缓存（任意层） | 替换为存储与缓存一级页（D1） | 存储行 ●（格为别名，不单独高亮，见 §3.2） | 同 #1（目标=StorageRoute） |
| 3 | 点四宫格·B站收藏/历史/稍后再看 | 替换为对应 B站列表（D1，无箭头）；未登录时页内门禁不变 | 对应格 ● | 同 #1（popUpTo 主级根后压目标列表路由） |
| 4 | 点四宫格·B站收藏后点收藏夹行 | 右栏换收藏夹详情（D2，带箭头，标题=收藏夹名） | B站收藏格保持 ● | 压栈 +1（T+B站收藏+详情） |
| 5 | 点账号头块（未登录）/ 底部登录按钮 | 替换为登录页（D1，无箭头；页内四表单/IME 规则不变） | 账号头块 ●（底按钮仅入口不表选中，Q3） | 同 #1（目标 LoginRoute） |
| 6 | 点账号头块（已登录） | 无导航（沿用现行：仅未登录可点，`MeWorkspace.kt:76` 口径） | 不变 | 不变 |
| 7 | 点底部退出卡（已登录） | 弹退出确认框（壳渲染，不换页） | 不变 | 不变；确认退出后登录态刷新，账号头/底按钮同步变未登录 |
| 8 | 点右栏子行（如播放→字幕/封面/音质/随机/解码器；其他→图片格式/推荐词/备份） | 右栏换子页面（D2，标题旁返回箭头） | 父分类行保持 ● | 压栈 +1（T+一级+子级） |
| 9 | 点子页头**返回箭头**（D2） | 退回父一级页（D1） | 父分类行保持 ● | pop 子级 1 层 |
| 10 | **系统返回**（D2，含预测性手势） | 同 #9：退回父一级页（推荐口径，Q2 待确认） | 父分类行保持 ● | pop 1 层（与箭头同路） |
| 11 | **系统返回**（D1 主级页） | 退回初始态（D0 占位，推荐口径，Q2） | 置 ○（无高亮） | pop 主级 → 回 T（pager Me 页） |
| 12 | **系统返回**（D0 占位） | 离开我的域：回上一 pager 页签或退出 App（MainTabs 为 start 目的地，标准行为：退后台；若本进程曾由搜索页签切入，仍以系统标准为准，不自创跳页签） | — | 不变（栈在 T） |
| 13 | 点主级页内「登录」引导（B站列表未登录门禁→登录） | 替换为登录页（D1）或压栈？ → 推荐**替换**（与 #5 同路、栈不增长） | 账号头块 ● | 同 #1（popUpTo 主级根） |
| 14 | 右栏列表点视频 → 视频详情/播放（域外页） | 离开三区：全幅详情页（轨隐藏、mini 规则按现行） | —（左栏卸载） | 正常压栈；返回逐层回 D1 列表 |
| 15 | 点导航轨**我的**（已在我的域任意层） | no-op（停在当前右栏页） | 不变 | 不变 |
| 16 | 点导航轨搜索/收藏/历史（我的域任意层） | 离开三区 → 仅轨 + 该页签居中单列内容（参照实测） | —（左右栏卸载） | pop 到 MainTabs + pager 切页（§8）；我的域栈条目销毁（§5） |
| 17 | 点导航轨搜索后点**我的**回来 | 右栏回初始态（D0；或 Q1 选定默认，见 §5） | ○ 或默认项 ●（随 Q1） | 停 T，pager=Me 页；不自动重建旧主级页（除非 Q1 选「上次选中」） |
| 18 | **竖→横旋转**（单栏主级页中段） | 同一级页在右栏并排显示（D1→D1），滚动位保持 | 对应分类 ● | 路由不变，仅壳分支切三区 |
| 19 | **竖→横旋转**（单栏子页，带箭头顶栏） | 同子页入右栏（D2），并出现右栏内返回箭头（单栏顶栏箭头退场） | 父分类 ● | 路由不变 |
| 20 | **竖→横旋转**（单栏概览） | 右栏初始态（D0，Q1） | ○（或默认项） | 停 T，不自动导航（沿用现行「冷启动在概览不触发」纪律） |
| 21 | **横→竖旋转**（三区任意层 D1/D2） | 单栏全幅显示当前页：D1 一级页（顶栏带返回箭头）、D2 子页（顶栏带返回箭头回一级） | —（左栏卸载） | 路由不变；返回逐层退与单栏现行一致 |
| 22 | **横→竖旋转**（D0 占位） | 竖屏概览单列整页 | — | 停 T |
| 23 | **深链/域外直达子页**（播放页三处直推字幕/封面/音质；或进程冷启直达） | 宽屏：右栏显示该子页（D2，带箭头回父一级）；栈下无父一级时点箭头 → 补建父一级替换（popUpTo 域根后压父一级，§8 风险项） | 父分类 ● | 直达栈形按现行深链；补建仅在「栈内无父一级」时发生，防空返回 |
| 24 | **进程重建恢复**（栈顶为主级/子级/登录/B站列表） | 恢复同一右栏页与层级（D1/D2），左高亮由路由派生 | 与栈顶对应项 ● | NavController saveable 恢复原栈；壳不另存选中态 |

迁移表共 **24 行**。未列触发（弹层内操作、开关/滑杆等页内控件）不改变层级，仅页内状态变化（§5）。

### 4.3 初始化初始态（D0）三候选（推荐第 1，待确认 Q1）

| 候选 | 形态 | 利 | 弊 | Lead 意见 |
|---|---|---|---|---|
| **A 占位提示（推荐）** | 右栏居中：图标+「从左侧选择查看」类提示文案（新文案，见 Q1） | 不替用户选页；与官方 `detailPlaceholder` 语义一致；#11 系统返回有合法落点（回 D0） | 右栏首屏为空，与参照「点了才换」体验一致但略显空 | **推荐 A**：知识点左栏即换，空态只出现于首次进入/旋转至概览/从 D1 按返回，均为可预期时刻 |
| B 默认第一项 | 右栏直接停「外观设置」一级页、左行高亮 | 首屏饱满、旋转零学习 | 用户没选却被迫看外观；从概览按返回还要多退一层才离域；与「点左栏才换」的参照点击模型相悖 | 不推荐 |
| C 上次选中 | 记住本进程上次 L1（saveable），无记忆时回 A | 切页签回来续看 | 边界多（按返回退出后是否清记忆？未登录/已登录切换后登录项失效？）；与 #11/#17 叠加出第三落点 | 可作 A 的增补（仅「切页签离开再回来」场景），需 Q1 一并拍板 |

## 5. 状态保留（期望口径 vs 实现风险）

| 状态 | 期望（方案声明，实现须对齐） | 风险点（dev 须实测/留痕） |
|---|---|---|
| 左面板滚动位 | 切右栏、旋转、切页签离开再回来**均保留** | 现左滚由壳内 `rememberScrollState()` 持有，壳随 `shellSelection` 分支卸载（切页签到搜索→Hidden 卸载）时实例销毁；须把滚动状态上提至 `AppRootNavHost` 层（分支之上）`rememberSaveable` 持有或经 MainTabs 条目 VM 作用域，**且 key 不随分支变化**——否则 #17 回来必回顶。验收 V-03 把关 |
| 左选中项 | 由栈顶路由派生，不单独存（进程恢复天然正确） | 唯一例外：D0 无选中；若 Q1-C 启用「上次选中」，该记忆须 saveable 且与派生不打架（派生优先） |
| 右栏主级页滚动 | **不保留跨主级切换**：点别的左项替换后，原页条目被 popUpTo inclusive 销毁，回来重建回顶（与现行嵌入切分类一致、与「栈不增长」内在一致） | 与参照「两栏各自独立滚动」字面有差：独立指互不带动、不指跨切换保位；如用户期望保位须改压栈模型（不在本蓝图，见 Q7） |
| 右栏子页滚动+草稿 | 子页在栈期间保留：D2→D1（箭头/返回）子页销毁、回 D2 需重新点入；但**旋转不丢**（条目不销毁，saveable 工厂+页面 VM 口径不变） | 例外：HomeKeywords 草稿在 VM——它绑条目作用域，切走主级（销毁条目）草稿随 VM 销毁。用户在推荐词输入一半点左侧「外观」，草稿丢失是否可接受，列 Q7；本蓝图按现行口径（销毁）声明，不擅自保 |
| 切页签离开（#16）后回来 | 仅保留：左滚动位（见上行）、登录态、播放队列、pager 页位（回 Me 页）；**不保留**右栏主级/子级栈与页内滚动/草稿 | #16 须 pop 到 MainTabs 才能切 pager（sibling 栈顶时滚 pager 无效），条目销毁不可避；Tab 双击回顶等现行行为不受影响。参照实测「只剩轨+单列」与此一致 |
| 进程重建 | 栈、层级、左高亮、右页 saveable 滚动恢复（#24） | 登录页表单草稿走 `LoginViewModel` SavedStateHandle 既有口径，宽屏嵌入不得破坏（验收 V-10） |

## 6. 断点、回落与统一口径

| 情形 | 结论 |
|---|---|
| 三区成立条件 | 沿用现行单点：`resolveSettingsWorkspaceSplit` = `panePolicy!=Single && allowsTextSplit`（`SettingsWorkspace.kt:96-97`，即 Expanded 窗 或 高Compact 宽窗、且 fontScale ≤1.3）**且**右栏实测宽 ≥320dp（文本类最小宽，沿用 REFLOW §2.1）；两条件任一不满足 → 单栏（竖屏推送栈：概览下推一级、再推子级，顶栏带返回箭头，底栏隐藏），**不新增阈值、不自算方向** |
| M 档（600–839 高窗） | 现行 `panePolicy=Single` 单窗为主 → 单栏；左面板概览在 M 的居中单列内呈现（四格可 4 列），行为与现行一致。不借本蓝图把 M 拉进双栏 |
| 字号 >1.3（至 2.0） | 回落单栏（四宫格内部仍按 1.5 退 2×2 的既有分工）；四格在 232dp 左宽下若 fontScale>1.3 已被单栏排除，左栏字号问题自然消失 |
| 导航轨是否恒在（统一口径，T7） | **宽屏且 L0=我的域：恒在**（D0/D1/D2、登录、B站列表、收藏夹详情均保留轨，「我的」亮）。**宽屏非我的域**（详情/播放全幅、其他页签单列）：轨在（pager 页）/不在（全幅页）按现行。**单栏：不变**——仅 pager 页有底栏，进任何压栈页无栏。口径一句话：**轨的存废由「单栏压栈页无栏」一条总则管，宽屏我的域是其唯一例外**（因左右栏已占导航职责外的内容区，轨只作页签切换）。与现有「从竖屏推进无栏」差异仅限宽屏我的域显式例外，留痕于此 |
| 旋转边沿 | 壳在 `AppRootNavHost` 分支层按 `panePolicy` 切「三区 ↔ 单栏全幅 NavHost」，**路由栈零变化**（#18–#22）；仅边沿触发一次，不自动导航、不清选中（冷启动在概览不触发，沿用现行纪律） |
| 迷你条避让 | 由**壳层单点**负责（不变）：右 pane 容器统一 `MiniPlayerClearance` 底 padding + 嵌入置 0 去重（`SettingsSplitShell.kt:184-198`）；登录页在三区内继续不显 mini（现行 `onPlayerOrLogin` 口径 `MainTabsScaffold.kt:95-101`）；左面板底按钮若为单滚动末项，末行靠左栏自身底部 Spacer 同口径避让（宽屏浮动卡在右下，不压左栏） |
| 安全区/刘海 | **壳层单点**（不变）：外层 shellInsets 横向+底部一次（`MainTabsScaffold.kt:116-123`）、壳根状态栏一次（`SettingsSplitShell.kt:122-127`）；轨在宽屏自动避让起始侧，左面板起始侧不再自理 cutout；rot1/rot3 验收 V-11 |
| IME | 登录/推荐词在右栏内：`imePadding` 作用域限右栏，左面板/轨不形变（验收 V-12）；单栏维持现行 |

## 7. 右栏各页落位表（宽屏）

| 右栏页 | 级别 | PaneHeader | 左高亮 | 单栏形态（不变） |
|---|---|---|---|---|
| 外观/播放/存储/其他/关于 | D1 | 全称标题，无箭头 | 对应分组行 | 顶栏+返回箭头压栈 |
| 字幕/封面/随机循环/默认音质/解码器 | D2（属播放） | 返回箭头+子页标题 | 播放行 | 顶栏返回箭头压栈 |
| 图片格式/首页推荐词/备份恢复 | D2（属其他） | 返回箭头+子页标题（推荐词右上「保存」动作保留） | 其他行 | 同上 |
| 登录（扫码/短信/密码/Cookie 四表单） | D1 | 「登录哔哩哔哩」无箭头；品牌行/H 隐藏策略沿用页内现规则 | 账号头块 | 独立全幅+返回箭头 |
| B站收藏/历史/稍后再看 | D1 | 页名标题，无箭头；页内刷新等动作位不变 | 对应四宫格 | 全幅+返回箭头 |
| B站收藏夹详情 | D2 | 返回箭头+收藏夹名标题 | B站收藏格 | 全幅+返回箭头 |
| 视频详情/播放页 | 域外 | 离开三区全幅 | — | 不变 |

## 8. 实现蓝图边界（模块级；不含代码细节）

| 模块/文件 | 职责变化 | 路由/依赖 |
|---|---|---|
| `feature/mine/SettingsSplitShell.kt` | 左栏由「三段粘性」改为 `MeLandscapePanel`：单滚动列 = 账号头块（复用 `MeHeader` 紧凑档）+ 四宫格卡 + 分组行（副标题+箭头+选中高亮）+ 底账号卡；新增入参由壳按路由派生给出 `leftSelection`（账号/三格/五分类/无），点格/点行/点账号统一走 `onOpenLeftDestination` 回调；删除 `SettingsOverviewNavItem` 使用、粘性资料行 `ShellProfileRowLeaf` 的粘性段（其内容并入头块）；左滚动状态上提键位（§5 风险项）；退出确认壳渲染不变 | 无新路由；不新增依赖 |
| `feature/mine/MeScreen.kt` / `MeWorkspace.kt` | `MeOverviewDashboard` 宽屏停用并删除（摘要卡组件一并删除）；嵌入分支（`LocalSettingsEmbedded` 为真且栈顶 MainTabs-Me）改渲染 D0 占位组件（Q1-A 时）；`MeSingleColumn` 不变（左面板与单列共用 `MeHeader/MeQuickGrid/MeSectionRows/MeAccountCard` 四组件单点，仅容器与滚动宿主不同——防双写回潮） | — |
| `feature/mine/SettingsWorkspace.kt` | `SettingsSubpageScaffold` 嵌入分支：`pageTitle!=null`（子级）时 `PaneHeader` 加返回箭头（回调=`popBackStack` 到父一级路由，语义与系统返回同路），主级不变；面包屑去留随 Q6；兜底 `SettingsNavPane` 改调 `MeLandscapePanel`（同组件、传当前选中），纯标题导航行退役 | `LocalSettingsEmbedded` 须**下沉 core/ui**（见下行），mine 内引用改指 |
| `feature/mine/LoginScreen.kt`、`feature/favorites/Bili*.kt` | 各加嵌入分支：读 core/ui 的 `LocalSettingsEmbedded` 为真时改「PaneHeader（D1 无箭头 / 收藏夹详情带箭头）+ 原内容」，不渲染自带 `TingBiliScaffold`/顶栏，安全区/底部避让交壳；内容组件与 VM 零改（Login 四表单、扫码状态机、B站列表分页全保留） | feature 间禁止互依：`LocalSettingsEmbedded` 从 `feature/mine` 移至 `core/ui`（`PaneHeader` 所在包），mine/favorites 均只依赖 core/ui——此为本蓝图唯一跨模块结构动作 |
| `app/.../navigation/SettingsSplitPolicy.kt` | 映射泛化：路由 → `LeftSelection`（13 设置路由归五分类同现行 + Login→账号 + BiliFav→收藏格 + BiliFavDetail→收藏格(D2) + B站历史/稍后再看→对应格 + MainTabs-Me→无）；`Hidden` 仅余域外路由与 MainTabs 非 Me 页 | 纯函数单测扩表（每路由一断言） |
| `app/.../navigation/AppNavHost.kt` | 新增 `openLeftDestinationEmbedded(dest)` 泛化 `openSettingsSectionEmbedded`：主级互跳统一走「目标在栈→pop 到它；栈顶属我的域→popUpTo 我的域根 inclusive 后压目标；栈顶 MainTabs→直接压」；域根探测扩至 Login/Bili 路由；`openSettingsOverview` 退役（D0 靠系统返回#11）；单栏 `openSettingsSection` 不动；Login/Bili 目的地注册窗格转场（与现设置域同组）；深链补父规则（#23）在此落地 | **零新增路由**：复用 13 设置兄弟路由 + `LoginRoute/BiliFavoritesRoute/BiliHistoryRoute/BiliToviewRoute/BiliFavDetailRoute`（`Routes.kt:79-98` 均已存在） |
| `app/.../navigation/MainTabsScaffold.kt` | 轨显隐加宽屏我的域例外：`layoutType` 选择改为「inTabs ∨（split 成立 ∧ 栈顶属我的域扩展集）」；我的域内点其他页签：先 `popBackStack(MainTabsRoute)` 再切 pager（#16）；选中「我的」由域派生兜底（栈顶为 sibling 时 pager 仍停 page 3，一致；深链无 tabs 条目时以域派生为准） | mini/安全区口径不变 |
| 13 设置页文件 | **零改**（现行嵌入分支已在 scaffold 单点，子级箭头只改 scaffold 一处） | — |

**Navigation3 判断**：沿用 SPLIT_REVIEW §6.2 与 REPAIR_PLAN §7 结论，不推翻——A 档手工常驻壳已实施且本蓝图只是换壳内左栏内容与扩域成员，迁 Nav3（`adaptive-navigation3` 新增依赖、50+ 文件、28 页回归）收益不抵成本；`gradle/libs.versions.toml` 现无 `adaptive-navigation3`，维持零新增依赖。官方 `ListDetailSceneStrategy` 的 `detailPlaceholder` 语义由 D0 占位手动对齐。

## 9. 验收清单（交 android-device-tester，逐条可勾选；全部需控件树 bounds/文本证据）

- [ ] **V-01 左栏恒定**：宽屏我的域内依次点五分组行→四格→账号（路径：外观→播放→字幕→存储→B站收藏→任一收藏夹→登录），每步左面板 bounds、账号头/四格/底按钮存在性不变（仅高亮差）；左面板滚至中段后切右栏任意页，锚点行 bounds 不漂移。
- [ ] **V-02 右栏替换两步**：D1（播放设置）无返回箭头控件 → 点「字幕」右栏换子页且出现返回箭头 → 点箭头回播放设置；全程左栏高亮播放、轨「我的」亮。
- [ ] **V-03 切页签保态**：左面板滚至底（底按钮可见）→ 点轨搜索（确认只剩轨+搜索单列）→ 点我的回来：左滚动位保持（锚点行位置差 ≤1 行高）、右栏回 D0（或 Q1 选定默认）、底按钮文案与登录态一致。
- [ ] **V-04 系统返回三层**：D2 子页按返回 → 父一级；D1 按返回 → D0 占位（无高亮）；D0 按返回 → 标准退后台流程（不跳页签、不崩）。预测性手势与系统键结果一致（各走一轮）。
- [ ] **V-05 旋转竖→横**：单栏子页（字幕）滚中段 → 横屏：同子页在右栏 D2、箭头出现、滚动位保持、父行高亮；再横→竖回单栏子页顶栏箭头、滚动保持。
- [ ] **V-06 旋转横→竖（D0/概览）**：三区 D0 → 竖屏概览单列，账号头/四格/分组行/底按钮齐全可点。
- [ ] **V-07 主级递归深链**：播放页三处半入口（默认音质/字幕/封面）宽屏直达子页：左栏完整、父行高亮、箭头可退回补建的父一级（#23）；杀进程恢复栈顶仍该子页（V-10）。
- [ ] **V-08 B站域内闭环**：四格三格点入右栏列表；B站收藏→收藏夹详情（D2 带箭头）→箭头回列表；列表点视频离开三区全幅详情，返回回列表页（左栏恢复、高亮不变）。
- [ ] **V-09 登录域内**：未登录点账号头/底按钮 → 右栏登录页（无箭头、轨在、mini 不显）；扫码面板可见、切短信/密码/Cookie 表单完整；IME 弹起时输入框+提交钮可见、左面板/轨不形变。
- [ ] **V-10 进程重建**：D2 子页（播放→字幕停中段）杀进程重进：层级/子页/左高亮/滚动恢复；登录半填草稿状态按现行 VM 口径不回滚到空白页外形态。
- [ ] **V-11 安全区**：H rot1/rot3 cutout 不遮轨图标、左账号头、右 PaneHeader 返回箭头/标题；浅/深/AMOLED 三轮左 `surface`/右 `surfaceContainerLowest` 层差可辨。
- [ ] **V-12 回落**：fontScale 2.0 宽窗回单栏（概览单列+压栈箭头、轨仅 pager 页）；600dp 窄分屏单栏；回落/恢复旋转各一轮无状态错位。
- [ ] **V-13 Mini 避让**：宽屏右栏滚到底，末行（存储危险区/关于页尾）不被右下浮动 mini 卡遮；单栏同理；登录页全程无 mini。
- [ ] **V-14 2x/1.5 边界**：fontScale 1.5 竖屏四格 2×2 不变；H 宽窗 1.0 四格排布不裁切、分组副标题可读（≤2 行不截断语义值）。

## 10. 待主智能体/用户确认（问题原文转交，不代选；用户确认前开发不得开工）

> **状态更新（2026-12-29）：Q1–Q8 已由用户拍板决议——全部按 Lead 推荐项（见各条末尾「【已决议】」标记与 §13.1）。以下问题原文保留不变，不删改。**

- **Q1 右栏初始默认页（D0）**：首次进横屏「我的」时右栏停在哪——A「占位提示（从左侧选择查看，新文案需拍板字面）」（Lead 推荐）、B「第一个分类·外观设置」、还是 C「上次选中项（无记忆回 A）」？若选 C 请同时定：从 D1 按系统返回回 D0 后、再切页签回来是否仍记上次选中？【已决议：选 A 占位提示，文案「从左侧选择查看」】
- **Q2 系统返回在 D1/D2 的落点**：D2 按返回退回父分类（Lead 推荐，两退至 D0）；还是 D2 一退直接回概览初始态？D1 按返回退到初始态（Lead 推荐）；还是直接离开我的域/退后台？【已决议：按推荐，D2→父分类(D1)→D0 逐层退】
- **Q3 左面板底部行按钮去留与形态**：保留竖屏同款底部登录/退出卡（Lead 推荐，位置随单滚动在底部，H 需滚至底可见）；还是改为粘性底栏恒可见（偏离整块单滚动）？还是删除（登录入口只留账号头块点击）？【已决议：按推荐，保留底部登录/退出卡，随整块滚动置底】
- **Q4 左面板滚动策略**：整块单滚动（Lead 推荐，仿竖屏原版）；还是「账号头粘性顶+中段（四格+分组行）滚动+底按钮粘性底」（现行壳的粘性解法，H 首屏信息密度高但偏离原版且头尾占高）？【已决议：按推荐，左面板整块单滚动】
- **Q5 四格与账号在宽屏的点入范围**：登录页/B站三列表在宽屏入右栏（本蓝图 §7，已含在参照实测内）；请确认登录是否也入右栏（备选：登录维持全幅独立页、仅其余入右栏——代价是点账号头离开三区、回来落点复杂）。【已决议：按推荐，登录宽屏入右栏，单栏全幅不变】
- **Q6 子页头形态**：返回箭头+页标题（Lead 推荐，参照实测）；还是箭头+面包屑「父分类 / 子页」并存（如现行面包屑加箭头，信息全但头宽占）？【已决议：按推荐，返回箭头+页标题，不加面包屑】
- **Q7 右栏主级页保态口径**：切走主级页回来滚动回顶、条目草稿销毁（Lead 按现行 popUpTo 模型声明，§5）；若期望「切走再回来滚动/草稿全保留」须改主级压栈保留模型（栈增长、与参照「栈不增长」冲突），请拍板取舍。【已决议：按推荐，主级切走回来回顶、草稿销毁，不改压栈模型】
- **Q8 导航轨点击「我的」自指行为**：已在我的域时点我的=无反应停当前页（Lead 推荐）；还是回初始态 D0（相当于概览项的快捷回跳，替代被删的「我的（概览）」伪项）？【已决议：按推荐，已在我的域内点「我的」自指无反应】

## 11. 取代/推翻清单（对 SPLIT_REVIEW 与 REPAIR_PLAN 的处置，逐条）

| 编号 | 被取代原文 | 新结论 | 生效条件 |
|---|---|---|---|
| T1 | SPLIT_REVIEW §5.3/Q2 决策「四宫格移入右栏概览顶部、左栏只留紧凑资料行+分类+账号卡」（及 §9.1 四宫格入右 pane 顶部落点、`SettingsSplitShell.kt` 粘性三段） | 四宫格回左面板账号头之下（竖屏原位）；左栏=竖屏概览整块 | 用户参照实测确认本节即其诉求；Q4 定滚动细节 |
| T2 | SPLIT_REVIEW §5.1/Q1「左栏加『我的（概览）』伪项回右栏占位」 | 删除伪项；D0 无左项选中，回初始态靠系统返回（#11）或 Q8 的轨自指 | Q8 若选回跳则以轨承载、不复活伪项 |
| T3 | SPLIT_REVIEW §5.2「概览态=右 pane `MeOverviewDashboard` 占位详情」 | 右栏初始改为 D0 占位/默认页（Q1）；`MeOverviewDashboard` 与摘要卡删除 | Q1 |
| T4 | SPLIT_REVIEW §5.1 壳域=13 设置路由+MainTabs-Me；REPAIR_PLAN §6「Login 标独立工作流页不接入设置外壳」 | 宽屏壳域扩张至 Login+B站三列表+收藏夹详情；单栏 Login 仍全幅（归口结论仅宽屏被 supersede，单栏保留） | Q5 |
| T5 | SPLIT_REVIEW §8-S3/UI_DESIGN_SYSTEM §5.2「右 pane `PaneHeader` 无返回箭头、子页仅面包屑」 | 子级（D2）`PaneHeader` 带返回箭头回父级；主级（D1）仍无箭头 | Q2/Q6；实施时同步修订设计系统 §5.2/§6.3 对应句 |
| T6 | `SettingsWorkspace.kt`「`SettingsNavPane` 兜底专用」及纯标题导航 | 兜底与常态共用 `MeLandscapePanel` 一组件，纯标题版退役 | 无待确认（内部收敛） |
| T7 | SPLIT_REVIEW §5.2/§9.2「导航轨/mini 悬浮层归属不变、轨随 `inTabs` 显隐」（`MainTabsScaffold.kt:177` `layoutType=None` 非 tabs） | 宽屏我的域内轨恒在（§6 统一口径）；单栏与域外全幅形态不变 | Q8 仅影响点击行为、不影响显隐 |
| T8 | SPLIT_REVIEW §5.4「双栏返回计数 SUBPAGE→SECTION→概览共 2 退」（终点=概览占位详情） | 计数不变但终点概念改为 D0 初始态（无高亮）；从 D0 再按返回为离域标准行为（#12） | Q2 |

**保留不变（REPAIR_PLAN/SPLIT_REVIEW 已决成果，本蓝图不重开）**：A 档 Nav2 手工壳与零新依赖（§8 Nav3 判断）、L1 判定单点与 600/840/480、1.3/1.5 字号分工、左宽 232/320/360、壳层安全区与 MiniPlayer 单点归口、切分类 `openSettingsSectionEmbedded` 的 popUpTo 手法（仅泛化映射）、五组件去重与叶子订阅纪律、13 页文件零改原则、跨域换父一次重组已接受（Q4 旧决，SPLIT_REVIEW §9.2）。

## 12. 留痕索引

- 本蓝图为 SPLIT_REVIEW §7 Q1/Q2 未决项的用户参照再确认（Q2 改判为四宫格回左栏；Q1 概览伪项改判删除）与 §5.4 返回计数的终点修订，关系见 §11 T1–T8。
- 与竖屏盘点（MINE_PORTRAIT_WEB_REPLICA_SPEC §2）的对应：左面板逐块对应 §2.1 账号头、§2.2 四宫格、§2.3 分组行、§2.4 底按钮，组件与文案口径以该盘点为准。
- 用户确认 §10 后：由开发按 §8 边界实施，Lead 按 §9 清单验收；`UI_DESIGN_SYSTEM.md` §5.2/§6.3 与 REFLOW §9 流水在实施后同步 supersede 注记，本蓝图 §11 即其依据。

## 13. 实施收尾（2026-12-29，三关全过）

> 本节为实施后收尾留痕：记录 Q1–Q8 决议、实施落位与 §8 的偏差、三关结论、P2 遗留、残余风险与未覆盖验证项。事实口径以门禁/真机/代码审查三关结论为准，不改写前文蓝图原文（§10 仅加决议标记）。

### 13.1 Q1–Q8 用户决议（全按推荐）

| 编号 | 决议 |
|---|---|
| Q1 | 选 A：右栏初始 D0 占位提示，文案「从左侧选择查看」 |
| Q2 | 系统返回逐层退：D2→父分类(D1)→D0→离域（箭头与系统返回同路） |
| Q3 | 保留竖屏同款底部登录/退出卡，随整块单滚动置底（不粘性、不删除） |
| Q4 | 左面板整块单滚动（账号头+四宫格+分组行+底按钮一整列） |
| Q5 | 登录宽屏入右栏（单栏维持全幅独立页不变）；B站三列表同入右栏 |
| Q6 | 子页头（D2）= 返回箭头+页标题，不加面包屑 |
| Q7 | 主级页切走回来滚动回顶、条目草稿销毁（现行 popUpTo 替换模型，不改主级压栈保留） |
| Q8 | 已在「我的」域内点导航轨「我的」= 自指无反应，停当前右栏页 |

### 13.2 实施落位（与 §8 的偏差）

实施按 §8 模块边界落位（`LocalSettingsEmbedded` 下沉 core/ui、`MeLandscapePanel` 左面板整块、D0 占位、D2 箭头+标题、壳域扩张至 Login+B站三列表+收藏夹详情、轨宽屏我的域恒在、左滚 ScrollState 上提、零新路由、零新依赖、13 设置页本体零改），与 §8 一致。

**唯一偏差注记**：收藏夹详情（`BiliFavDetail`，带参路由）在 `SettingsSplitPolicy` 域/左选中派生中以标记对象适配带参路由判定（而非 §8 表格字面「路由对象→LeftSelection」直映）；语义不变（详情归收藏格高亮、D2 带箭头）。除此一处外与 §8 无偏差。

### 13.3 设计审查结论（一句话）

**实现与蓝图状态机一致，设计审查通过**——真机证据：字幕 D2→系统返回→播放分类(D1)→再返回→D0 无高亮、`播放/存储`主级无箭头、旋转到竖屏落字幕页本体且 BACK 落播放单列，与 §4.2 迁移表 #9–#12/#21 状态机逐项对齐。

### 13.4 三关结论

- **门禁 `GATE_PASS`**：`assembleDebug`（裸跑）+ 六模块 555 条单测（`NavigationTest` 33/33、`SettingsSplitPolicyTest` 5/5）+ `lintDebug` 新增 0 + `assemblePerfDebug` R8 冒烟全绿；曾因 `LocalWindowLayout` 未解析失败一次，已补两行 import 修复后复跑通过（REFLOW §9 编译修复补记）。
- **真机 `DEVICE_PASS`**（VC36 覆盖安装新包）：横屏三区+右栏 D0 占位、播放/存储主级无箭头、左栏选中高亮、字幕 D2→系统返回→播放分类→再返回→D0、旋转到竖屏落字幕页本体且 BACK 落播放单列、四宫格 B站收藏右栏落位、迷你条与右栏底相接不遮挡。
- **代码审查 `REVIEW_PASS`**：P0/P1 = 0，6 条 P2 不阻塞（见 §13.5）。

### 13.5 P2 遗留清单（不阻塞，原文要点登记）

1. 留痕验证字段矛盾待订正（本轮文档收尾已订正 REFLOW §9 本次条目，见 §13.6）。
2. `SettingsWorkspace` 手写 `PaneHeader` 与 `EmbeddedPaneScaffold` 双实现可收敛。
3. 兜底 `SettingsNavPane` 的 `onOpenDestination` 只处理 Section，Login/三格/LocalCache 在 `tabsEntry==null` 分支点击无反应（建议透传或注释声明）。
4. `PaneHeader` 重复 import + 多文件全限定名引用 `LocalSettingsEmbedded` 口径不一。
5. `SettingsSplitPolicy.isMineDomainRouteObject` 主代码零调用、`MainTabsScaffold` 另行重派生同一判定。
6. 测试缺口：四宫格门控常量凑数断言、`NavigationTest` 未覆盖详情唯一域根回退与深链补父级箭头。

### 13.6 REFLOW §9 订正登记

`docs/ADAPTIVE_REFLOW_PLAN.md` §9 本次条目（横屏「我的」三区切换重设计实施，2026-12-29）验证字段已由本轮收尾订正为上述 `GATE_PASS`/`DEVICE_PASS` 事实口径，并补「副作用与恢复」字段；P2 遗留指回本节 §13.5。该条其余既有事实口径未改写。`UI_DESIGN_SYSTEM.md` §5.2/§6.3 的 T5 同步注记不在本轮两文件范围，按主编排者另行安排（见 §11-T5 生效条件）。

### 13.7 残余风险（2 条）

1. 播放直推子页栈下保留 Player 条目，沿袭 legacy 语义，蓝图未覆盖（深链补父仅覆「栈内无父一级」情形，播放页直推栈形待后续单独定口径）。
2. 进程重建 / fontScale 2.0 无真机证据（仅代码层与单测覆盖，见 §13.8）。

### 13.8 未覆盖验证项清单

- 播放中态（真机仅静态/暂停态路径）；
- 浅色主题；
- 字体 fontScale 2.0（宽窗回单栏落点未真机）；
- 进程重建（杀进程恢复栈/滚动未真机）；
- 预测性返回手势观感；
- 搜索页签离开分栏与左滚保态的完整链（左滚保态仅有代码层 saveable 上提证据，未走完整真机链）。

---

## 14. 2026-12-30 结构修复裁决：我的三区并入 pager 第 3 页（横屏 Tab 横滑卡壳根治）

> 执行：UI Design Lead（设计裁决与定稿收尾；只写 docs，未改业务代码）。
> 状态：**设计裁决已定稿，并已完整实现、通过门禁/审查/真机复验（2026-12-31，见 §14.7）**。本方案不改变既有三区视觉、左面板内容、路由与返回语义，只调整三区宿主位置与壳域判定；保留横屏四页横滑（符合用户「横屏也能左右滑动切换那四个页面」的明确要求），因此**不需要用户二选一**。

### 14.1 真机问题与根因（已核对源码）

- **现象**（Expanded 档：内容区约 824×367 + 左 80dp 导航轨）：4 Tab `HorizontalPager` 在「历史（pager 2）↔ 我的（pager 3）」之间横滑，经常停在两页中间不回弹；真机初始即复现「屏幕左半历史列表、右半我的页」，轻扫后出现「我的左栏 + 历史页 + 我的占位」三块同屏；点轨「历史」可恢复。搜索↔收藏、收藏↔历史不触发。
- **根因链**：
  1. `AppNavHost.kt:71-79`：`pagerIsMePage = derivedStateOf { pagerState.currentPage == 3 }` → `resolveSettingsShellSelection(MainTabsRoute, pagerIsMePage)` → pager 拖过中点时 `currentPage` 提前变 3（未 settle）→ `shellSelection = Overview`。
  2. `SettingsSplitPolicy.kt:92-107`：`MainTabsRoute + pagerIsMePage=true → Overview`，使 `MainTabsRoute` 自身进入「我的域分栏壳」。
  3. `AppNavHost.kt:458-481`：`shellSelection != Hidden` 时 NavHost 被包进 `SettingsSplitShellHost` 右栏（左栏 `MeLandscapePanel`，宽 232/320/360，`SettingsSplitShell.kt:51-140`）；`Hidden` 时直接 `navHostContent()`。两处**不同调用点** → 组合树换父，NavHost/pager 子树重建。
  4. 同一瞬间 pager 宿主宽从内容区全宽（824）突变为壳右栏宽（≈824−232=592/544；L 档更小），正在进行的 `HorizontalPager` 拖拽/吸附动画被打断、offset 残留 → 卡在两页中间；`rail` 高亮仍按旧帧/旧页；残留叠加即见三块同屏。
- **性质**：12-28/29「我的 + 设置」横屏三区常驻壳（`SettingsSplitShellHost` + `MainTabsRoute-Me` 嵌壳）引入的结构性缺陷；本轮横屏收藏网格/导航轨改版未改该段逻辑。与数据、播放、主题无关。

### 14.2 候选方案评估（Lead 推荐与取舍）

| 方案 | 做法 | 利 | 弊 / 验收风险 | Lead 意见 |
|---|---|---|---|---|
| A settledPage 驱动切壳 | `pagerIsMePage = pagerState.settledPage == 3` | 一行改动、拖动中不切壳，不回弹卡死 | 落定瞬间仍跳变：滑入时看到整页单列「我的」，落定立刻变三区壳+占位；滑出时 pager 在壳右栏窄宽（~544）里按窄宽渲染，落定后整幅 824 再重排+跳宽；仍出现页面宽度突变/内容重排，不算根治 | 不推荐 |
| B 横屏禁用 pager 横滑 | Expanded 仅 rail 点击切页（`scrollToPage` 瞬时） | 彻底稳、实现最小 | 违背用户明确要求「横屏也能左右滑动切换那四个页面」；且 rail 切换时 page3 仍以壳右栏宽渲染、与其它页 824 不一致，仍存在宽度跳变 | 不推荐（除非用户改口放弃横滑，需重新拍板；**本次不选**） |
| C 仅禁止 历史↔我的 边界横滑 | 0↔1↔2 可滑，2↔3 拦截 | 局部止住该路径 | 交互困惑（滑到我的滑不过去）；仍保留「我的页在壳右栏宽 544 vs 其它页 824」的形态不一致；需自定义手势拦截，维护成本高 | 不推荐 |
| **D 结构改造：我的三区由 pager 第 3 页自身渲染（推荐）** | `MainTabsRoute` 不再套壳（`resolveSettingsShellSelection(MainTabsRoute) == Hidden`）；Expanded 且 `resolveSettingsWorkspaceSplit` 成立时，`MeScreen` 自己渲染「左 `MeLandscapePanel` + 1dp 分隔 + 右 `MePlaceholderDetail`」三区；仅进入我的域子路由（设置/登录/B站三列表/收藏夹详情）时壳宿主显示左面板 + 右 pane | 滑动全程四页等宽（内容区实宽）、无换父、无宽度突变、无跳变；横滑完整保留；与既有子路由三区形态/左栏视觉一致；三区只换宿主不改交互 | 改动面中等：`SettingsSplitPolicy/AppNavHost/MainTabsPager/MeScreen/SettingsSplitShell` + 单测；页 3 在 Expanded 邻页预组合时也会渲染左面板（低频叶子订阅，与旧整页单列成本相近）；设计初稿担心的「进子路由跨父一次」已由实施定稿的稳定宿主消除（`SettingsSplitShellHost` 无条件组合、NavHost 单一固定调用点，见 §14.7） | **推荐，采纳** |
| E 其它：壳常驻但左面板与 pager 解耦 | 例如壳始终包裹 NavHost、仅隐藏/显示左栏，或左栏做 overlay | 理论上可保留壳实例 | 若左栏占位始终存在则四页 pager 都少 232–360dp（破坏收藏网格/详情全幅）；若仅切换左栏显隐仍是 pager 宽度突变/需 overlay 遮挡其它页内容，等价或复杂于 D | 不采用 |

**裁决**：采纳 **D**。核心原则：**pager 页面容器在拖动、落定全过程宽度恒定；任何「全幅页 ↔ 分栏壳」的宿主切换只能发生在导航跳转（点击/返回），绝不能由 `pager.currentPage` 的拖动中间值触发**。

### 14.3 交互规格（定稿，供实现与真机验收逐条对齐）

1. **宿主与宽度（仅 Expanded 档，`resolveSettingsWorkspaceSplit(window)` 为真时；即窗口宽 ≥840dp 且 `fontScale ≤1.3`）**
   - `MainTabsRoute` 的 `shellSelection` 恒为 `Hidden`：AppRootNavHost 不再因 pager 页号换壳；`HorizontalPager` 四页始终占据内容区实宽（H：824dp，L：1200dp），拖动/落定无尺寸变化。
   - pager **第 3 页（我的）自身**渲染三区：`Row(fillMaxSize().statusBarsPadding()) { MeLandscapePanel(selection=None, compact=window.heightCompact, scrollState=mineLeftScrollState, modifier=width(resolveSettingsLeftWidth(window))) ; 1dp 分隔 ; 右 pane(fill) { MePlaceholderDetail() } }`，背景/分隔/左右底色/右 pane 的 `LocalSettingsEmbedded=true` 与 `LocalMiniPlayerClearance=0` 等与 `SettingsSplitShell` 同一实现（见 §14.4 共享布局组件）。
   - 页 3 的左面板内容/顺序/点击语义、`MePlaceholderDetail` 文案「从左侧选择查看」、左栏宽 232/320/360（H/L/XL）、`heightCompact` 紧凑档全部不变。
   - 非 split（S、M、2x 字体）第 3 页仍为 `MeSingleColumn`（现状），不渲染左面板。
2. **横滑（四页全方向保留）**
   - 搜索↔收藏↔历史↔我的 全部可左右滑；历史→我的、我的→历史拖动与吸附全程页宽恒定，不回弹卡死、不换父、不跳宽。
   - 滑入我的时整页（左面板 + 右占位）随页横移；落定后不重建、不闪跳；`rail` 选中高亮按既有 `pagerState.currentPage` 跟随，无壳切换。
   - 横向滑动从页 3 左面板上起手同样交给 pager（与其它页列表手势一致）。
3. **左面板点击（页 3 三区 → 我的域子路由）**
   - 点击账号头/四宫格/分组行/底部登录按钮走 `openLeftDestinationEmbedded(navController, dest)`（与壳左面板同一泛化替换：栈顶 MainTabs → 直接压入目标主级；目标已入栈 → pop 到它；域根替换等）；路由不变（复用既有路由）。
   - 导航开始后 `shellSelection` 由路由计算变为 `Section/Login/BiliFavorites/...`，稳定宿主 `SettingsSplitShellHost` 切出左面板（`showShell` 只控左面板显隐，NavHost 不换父、不重建）：左面板选择对应项高亮（页 3 时为 `None`）、右 pane 显示目标页；左面板位置/宽度/配色与页 3 完全一致，滚动状态用同一上提的 `mineLeftScrollState`（不重置）。
   - 过渡：沿用 `SettingsPaneEnter/Exit`（180ms pane fade）；真机已确认无「页 3 左面板 + 壳左面板」双影/错位（见 §14.7.1）。
   - 退出确认：页 3 三区分支由 `MeScreen` 根组合弹层（`showLogoutConfirm`）一次；子路由分支仍由 `SettingsSplitShellHost` 组合一次；二者互斥，不得双弹窗。
4. **rail 点击**
   - 在 Tabs 内点 rail：沿用现有 `scrollToPage` 瞬时切页（无拖拽中间态）；点「我的」→ 切到 pager 3，页 3 三区直接呈现（不经过壳）。
   - 在我的域子路由（D1/D2）点 rail：沿用现行 — 先 `popBackStack(MainTabsRoute)` 再切 pager；我的域内点「我的」自指无反应（保持 `mineDomainRail` 规则）；栈底无 MainTabs 走 navigate 兜底（`RailPinnedPolicy` 不变）。
   - Expanded 轨恒显规则不变（`railPinned` 全站非 Player 路由，含登录页/二级页）。
5. **返回（系统返回 / 预测性返回）**
   - D2 子页 → 退父级 D1（左面板父分类保持高亮）；D1 主级 → pop 回 `MainTabsRoute`（pager 仍停第 3 页）→ 壳消失，页 3 自身三区接管：左面板同位置同滚动、`selection=None`、右占位（与 12-29 决议 D0 语义一致）；D0 再返回为系统标准退后台（不跳页签）。
   - 从子路由返回页 3 后，再横滑到历史等页正常（页宽恒定，不再触发旧 bug）。
6. **旋转 / 跨断点**
   - Expanded 页 3 三区 ↔ S/M/2x 单列：同一 `MainTabsRoute` 与 pager 页码保持；`split` 成立与否由 `resolveSettingsWorkspaceSplit(window)` 决定，页 3 在「三区 ↔ MeSingleColumn」间切换，左面板滚动状态由 `rememberSaveable` 上提保留，不自动导航。
   - Expanded 子路由（三区壳）↔ S/M（单列全幅路由）：路由栈不变（现有行为）；返回语义不变。
   - M（600–839）/S：页 3 始终 `MeSingleColumn`；二级路由无壳、rail 按既有 `showSuite` 规则（M 二级页仍隐藏轨，Q10 不变）。
   - 2x 字体（`allowsTextSplit=false`）：页 3 单列，子路由壳退化为单栏右 pane（既有行为）；Expanded 轨仍恒显（Q1/Q11 不变）。
7. **mini 播放器 / 明暗钮 / 安全区 / 状态**
   - 页 3 三区沿用壳布局组件的安全区：`MainTabsScaffold` 外层 shellInsets 消费横向+底部；页 3 根 `statusBarsPadding()` 一次（与壳根一致），不再重复 cutout 横向 padding；左右底色与壳一致；mini 贴边坨/避让/明暗钮落位不变（`MiniPlayerClearance=0` 轨形态）。
   - 状态保留：左面板滚动 `mineLeftScrollState` 上提在 `AppRootNavHost`，页 3 与壳共用同一 `ScrollState`（页 3 ↔ 子路由 ↔ 切页签均连续）；`MeViewModel` 按 `MainTabs` 条目作用域取（页 3 与壳同一实例，退出确认/资料/缓存快照一致）；`MePlaceholderDetail` 无状态。pager 页位/各页滚动按既有 `rememberSaveable`/Lazy state 保持。
   - 性能/订阅：页 3 三区只复用 `MeLandscapePanel` 各叶子低频订阅（session/缓存/偏好），壳顶层不收集高频流；`pager` 邻页预组合（`beyondViewportPageCount=1`）下与旧整页 `MeSingleColumn` 成本同档，无新增高频订阅读取。

### 14.4 需要改动的模块/文件清单（给 compose-ui-dev）

> **实施定稿修正（2026-12-31）**：`SettingsSplitShellHost` 最终实现为**无条件稳定宿主**——`AppRootNavHost` 无条件调用一次，`showShell` 只控制左面板显隐/容器背景/inset/padding，`rightPane`（NavHost）在 `MineThreePaneSurface` 中单一固定调用点渲染；取代下表「Hidden 时直调 `navHostContent()`、否则壳包裹」的双调用点写法。其余文件与职责按表落地，详见 §14.7。

| 模块/文件 | 预期改动 |
|---|---|
| `app/.../navigation/SettingsSplitPolicy.kt` | `resolveSettingsShellSelection(route)` 去掉 `pagerIsMePage` 参数；`MainTabsRoute` 恒返回 `Hidden`（不再返回 `Overview`）；删除/退役 `SettingsShellSelection.Overview`；同步 KDoc（壳只服务我的域子路由；页 3 三区由 `MeScreen` 自渲染）；`mineLeftSelectionForRoute` 其余映射与 `isMineDomainRouteObject` 不动（`MainTabsRoute→None` 可保留供纯映射/测试）。 |
| `app/.../navigation/AppNavHost.kt` | 删除 `pagerIsMePage` 的 `derivedStateOf` 与实参（消除 pager 拖动中间值触发整壳重组）；`shellSelection = resolveSettingsShellSelection(route)`；仅在 `shellSelection != Hidden` 时用 `SettingsSplitShellHost` 包 NavHost（MainTabs 永远走全幅 `navHostContent()`）；把 `mineLeftScrollState` 与 `onOpenLeftDestination = { openLeftDestinationEmbedded(navController, it) }` 经 `MainTabsPager` 传入 `MeScreen`（仅页 3 三区分支使用）；其余回调/路由/转场不动。 |
| `app/.../navigation/MainTabsPager.kt` | 增加上述两个入参并透传给 `MeScreen`（页 0/1/2 不变；不加页面 padding、不改页宽）。 |
| `feature/mine/SettingsSplitShell.kt` | 抽出/开放可复用的分栏布局组件（如内部 `MineThreePaneSurface(leftSelection, onOpenLeftDestination, leftScrollState, rightPane)`），`SettingsSplitShellHost` 与 `MeScreen` 共用；视觉/尺寸/inset/`LocalSettingsEmbedded`/`LocalMiniPlayerClearance`/右 pane 底部 padding 与现状逐项一致；`split` 判定仍用 `resolveSettingsWorkspaceSplit(LocalWindowLayout.current)`；壳路径行为基本不变。 |
| `feature/mine/MeScreen.kt` | 删除/失去「被壳包裹时只渲染占位」的 `LocalSettingsEmbedded` 分支；改为：`resolveSettingsWorkspaceSplit(window)` 为真 → 渲染共享三区布局（`MeLandscapePanel(selection=MineLeftSelection.None, ...)` + `MePlaceholderDetail` 右占位，使用传入的 `leftScrollState` 与 `onOpenLeftDestination`）；否则走既有 `MeSingleColumn` 与既有回调；退出确认 `showLogoutConfirm` 在根组合一次（不再依赖 `!embedded`）；`MePlaceholderDetail` 文案/样式不变。 |
| **不改** | `Routes.kt`、数据层/Room/网络/播放、`MeLandscapePanel` 内部与三区视觉组件（`MeHeader/MeQuickGrid/MeSectionRows/MeAccountCard/MePlaceholderDetail`）、`MainTabsScaffold`（轨恒显/明暗钮/mini 落位）、`RailPinnedPolicy`、B站页/收藏网格/详情页、设置 13 页内容、`PaneHeader`/`LocalSettingsEmbedded` 定义；零新增依赖/零新增路由。 |

### 14.5 单测与真机验收点

**单测（随实现更新/新增）**
- `app/.../SettingsSplitPolicyTest.kt`：改签名调用；断言 `resolveSettingsShellSelection(MainTabsRoute) == Hidden`（不再有 Overview / pager 依赖）；设置/Login/B站三列表/收藏夹详情映射保持 `Section/Login/...`；域外（Player/VideoDetail/null）仍 `Hidden`。
- `app/.../NavigationTest.kt`：Expanded/任意档：`MainTabsRoute` 壳选择 Hidden；从 MainTabs 导航到 `AppearanceRoute`/`LoginRoute`/`BiliFavoritesRoute` 时壳选择为对应项；pop 回 MainTabs 后变 Hidden（栈/pager 页位保持 3）；若已有 `resolveRailTabAction`/主页标签点击用例保持通过。
- `feature/mine/.../SettingsWorkspacePolicyTest.kt`：保持现有 split/leftWidth 断言（页 3 与壳共用同一判定：904×407/824×367/1280×800 为 true，M/2x 为 false）；新增（可选）注释/用例说明页 3 三区复用该纯函数。
- 其它：`RailPinnedPolicyTest`、`RailDarkTogglePolicyTest`、`FavoritesWorkspacePolicyTest` 不应受影响，保持全绿。真机/Compose UI 若已有测试脚手架的，可补「pager 切页后壳不随 currentPage 切换」的 UI 断言（如不具备可仅靠纯函数 + 真机验收）。

**真机验收（Expanded H 904×407 优先；L 1280×800 无真机时用预览/单测注明）**
1. **横滑不回弹**：历史↔我的慢滑、快滑、拖到中途松手、临界点反复轻扫各 3 轮 → 每次完整落定到某一页，绝不停在中间；拖动中页宽不变、无白屏/无跳变、`rail` 高亮与落定页一致；**不再出现「左历史 + 右我的占位」或「我的左栏 + 历史页 + 我的占位」三块同屏**。
2. **四页全方向横滑**：搜索↔收藏、收藏↔历史、历史↔我的、我的↔历史均正常；从页 3 左面板区域起手横滑也跟随 pager；从页 3 右占位区横滑正常。
3. **落定后形态**：页 3 落定即 `rail + 左面板（232dp，账号头/四宫格/分组行/底按钮）+ 1dp 分隔 + 右占位『从左侧选择查看』`，与改前视觉/尺寸一致；内容不因切壳重建重排。
4. **页 3 左面板点入子路由**：点外观设置/播放设置/B站收藏/B站历史/稍后再看/本地缓存/账号头/底登录 → 壳出现、左面板 bounds 与滚动位不变、目标项高亮、右 pane 显示目标页、`rail` 仍「我的」；过渡 180ms 无明显双左栏闪影/错位（有则按 §14.3-3 P2 处理）。
5. **子路由返回**：D2 → 父级 D1 → 系统返回 → 回页 3（三区、左面板滚动保持、无高亮、右占位）；再横滑到历史仍不回弹；预测性返回手势与按钮返回结果一致。
6. **rail 点击**：Tabs 内点四签瞬时切页（我的页即三区）；子路由点其他页签先回 MainTabs 再切页且页宽正确；我的域内点「我的」无反应；冷启深链兜底不崩。
7. **旋转/大字体**：页 3 三区 ↔ 竖屏单列（页码 3 保持、左滚状态保存）；子路由 Expanded ↔ 竖屏（路由不变）；fontScale 2.0 页 3 单列且 Expanded 轨仍显；M 720×1280 页 3 单列、二级页仍隐藏轨（Q10）。
8. **安全区/主题/mini**：rot1/rot3 cutout 不遮页 3 左面板与右占位；浅/深/AMOLED 左 `settingsLeftPaneColor`/右 `settingsRightPaneColor` 层次可辨；明暗钮在轨底可见；mini 贴边坨/展开/纵拖/切页收起正常，不遮左面板操作。
9. **退出确认**：页 3 三区与子路由各点退出登录均只弹 1 个居中确认框（取消无副作用）；不重复弹窗。
10. **回归**：`MINE_LANDSCAPE_SWITCH_REDESIGN.md` §9 V-01–V-14 三区原验收项复跑（左栏恒定、D0/D1/D2 返回、左滚保态、B站域内闭环、登录、图标/安全区、min/避让 等），仅宿主改为页 3/子路由两种形态。

### 14.6 风险、回归与回滚

- **风险**：①**（已解决，2026-12-31 实施定稿）** 原「从页 3 点入子路由仍有一次全宽→壳包裹跨父」已过时：现实现 `SettingsSplitShellHost` 为**无条件稳定宿主**（`AppRootNavHost` 无条件调用一次；`showShell` 只控制左面板显隐/背景/inset/padding；`MineThreePaneSurface` 中 `rightPane`/NavHost 为单一固定调用点），进出我的域子路由**不重建 NavHost**；真机已确认 180ms pane 过渡无双左栏闪影/重叠（截图证据，见 §14.7.1）。②页 3 在邻页预组合时渲染左面板，保持既有订阅纪律（`MeLandscapePanel` 叶子细分低频订阅，不新增流；真机验收无异常）。③`MeScreen` 的 `LocalSettingsEmbedded` 占位分支已退役；壳不包 MainTabs、子路由不组合 MeScreen，未发现其它调用点依赖旧行为。
- **回滚**：代码层面集中在本裁决 §14.4 的五个文件 + 附带修复文件（`core/ui/.../PreserveScrollOffset.kt`、`PagerStateRestoreTest`、`AppNavHost`/`MainTabsPager` 相关接线）+ `SettingsSplitPolicyTest`；按相关提交整体 revert 即恢复「MainTabs-Me 嵌壳」旧形态（旧 bug 随之回归，仅作回滚底线）。仅 docs 修改可整体 revert。
- **后续**：实施与验证结果见 §14.7；`ADAPTIVE_REFLOW_PLAN.md` §9 已留实现、P1/P2 修复与真机验收流水。UI Design Lead 复核结论：**通过（与 §14 设计一致，0 P0/P1）**。

### 14.7 实施与验证结果摘要（2026-12-31 定稿）

- **状态**：**已完整落地并通过门禁/审查/真机复验（GATE_PASS / REVIEW_PASS / DEVICE_PASS）**。按 §14.4 五文件落地，并追加以下定稿修正：
  - **P1 修复：NavHost 单一稳定调用点**。`SettingsSplitShellHost` 由 `AppRootNavHost` **无条件调用一次**；`showShell` 只控制左面板显隐/容器背景/inset/padding，`MineThreePaneSurface` 中 `rightPane`（NavHost）始终在同一固定位置调用 → 页 3 ↔ 我的域子路由进出不换父、不重建 NavHost；页 3 与子路由共享同一 `MeViewModel`（MainTabs 条目作用域）、`mineLeftScrollState` 与转场连续；真机确认无双左栏闪影/重叠（截图证据，见 §14.7.1）。
  - **附带修复的仓库既有问题（非 §14 引入，真机复验发现）**：
    1. `HorizontalPager` 已移出组合的页（收藏/历史等）在 `MainTabsRoute` 离开 NavHost 组合进子路由时 `rememberSaveable` 丢失 → 返回后收藏网格等回顶。修复：`AppRootNavHost`（NavHost 之外）上提 `rememberSaveableStateHolder()`，`MainTabsPager` 每页用 `SaveableStateProvider(tabPageSaveableKey(page))` 包住页内容（`PagerStateRestoreTest` 覆盖）。
    2. 竖屏「我的」单列 `ScrollState` 在底栏隐藏转场期间因视口变高被 `ScrollState.maxValue` clamp，进子页（如关于）返回几乎回顶。修复：`core/ui/PreserveScrollOffset.kt` 保存用户滚动偏移并在视口恢复后 `scrollTo` 还原（不抢手势、多步 clamp 取最大偏移）；`AppRootNavHost`/`MainTabsPager`/`MeScreen` 上提 `singleColumnScrollOffset`（`PagerStateRestoreTest` 含 clamp 复现、还原、多步 clamp、用户优先等用例）。
- **门禁**：`STATUS: GATE_PASS` —— app 139 / feature:mine 90 / feature:favorites 26 / core:ui 62 单测全绿；lint 新增 0。
- **代码审查**：`STATUS: REVIEW_PASS` —— 0 P0 / 0 P1（P2 已清理/小修）。
- **真机验收**：`STATUS: DEVICE_PASS` —— 横屏历史↔我的 10 轮横滑 0 异常（无中间卡死、无三块同屏、无页宽跳变）；三区与子路由左面板 bounds 不变；收藏/历史/左面板/竖屏单列经子路由返回滚动保持；2x 字体、横竖旋转、浅/深主题、退出确认弹窗单次均通过。
- **未覆盖**：L/XL/M 档、折叠屏多步 clamp、播放中、平板真机未测（L/XL/M 靠 `SettingsWorkspacePolicyTest`/`RailPinnedPolicyTest` 与预览/单测覆盖）。

#### 14.7.1 真机/门禁证据摘要（2026-12-31）

- **横屏三区**：`/tmp/opencode/v2_me_settled.png`、`/tmp/opencode/p5_me.png` —— 页 3 落定三区形态（导航轨 + 左面板 + 右占位）正确。
- **子路由左面板 bounds 不变**：`/tmp/opencode/w1.json` + `/tmp/opencode/w1_after_tap_bili.png` —— 点入 B站收藏前后左面板 bounds 不变，无重叠、单左面板（无双左栏闪影）。
- **横滑落定**：`/tmp/opencode/p9.json`、`p10.json`、`p12.json`、`p8.json` —— 历史↔我的 10 轮横滑 0 异常（无中间卡死/三块同屏/页宽跳变）。
- **收藏/历史滚动保持**：`p1→p2`、`p3→p4` —— 经我的域子路由返回后滚动位置保持（上提 `SaveableStateHolder` 生效）。
- **竖屏单列滚动保持**：`x4→x6`、`x7→x8` —— 进子页返回后滚动位置保持（外观设置 y=843；`PreserveScrollOffset` 生效）。
- **2x 大字体**：`/tmp/opencode/s1_font2x_me.png`、`u1–u3.json` —— 2x 回归通过。
- **退出确认**：`/tmp/opencode/y6_logout_dialog.png` + `y7.json` —— 退出弹窗仅弹一次、无重复。
- **浅色主题**：`/tmp/opencode/y8_light_me.png` —— 浅色三区验收通过。
- **门禁证据**：`STATUS: GATE_PASS` —— app 139 / feature:mine 90 / feature:favorites 26 / core:ui 62 单测全绿；lint 新增 0；release 签名 + `APP_VERSION_CODE=36` 覆盖包重编通过。
- **设备终值**：`font_scale=1.0`、`user_rotation=1`、`accelerometer_rotation=1`；App 留横屏历史页；播放已暂停。
- **流水**：详见 `docs/ADAPTIVE_REFLOW_PLAN.md` §9 收尾流水。
