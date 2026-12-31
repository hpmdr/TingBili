# 横屏全量检查问题修复建议书（2026-12-31）

> 依据：`docs/LANDSCAPE_AUDIT_2026-12-31.md`（横屏全量检查台账，编号 L-01~L-27、D-01~D-04）。
> 范围：双设备（手机红米 duchamp 2712×1220 + 平板 TB335FC 2560×1600）横屏检查发现；包版本 vc36 / HEAD ff7674f。
> 性质：**只读源码审查**形成的修复建议文档，供用户逐条审查后再决定实施顺序；本文件不涉及任何源码/配置/测试改动。
> 说明：源码行号均为 2026-12-31 只读核对所得（HEAD 基线），若后续有改动以当时代码为准。

---

## 一、总览

### 1.1 问题统计

| 分类 | 编号 | 数量 |
|---|---|---|
| P1（功能/数据风险/双机不一致） | L-01、L-02、L-03、L-13、L-17、L-22 | 6 |
| P2（体验/一致性） | L-04~L-12、L-14~L-16、L-18~L-21、L-23~L-25、L-27 | 19 |
| 待裁决（行为与蓝图字面不符，先记录不判 FAIL） | D-01~D-04 | 4 |
| 环境/非本 App（不入修） | L-12（外部浏览器 WebView 拦截，待判） | — |

### 1.2 建议修复顺序

按用户「一项一项优化」节奏：**每项独立提交 + 定向单测 + 走 gate-verifier + 对应页真机回归（双机）+ 回填台账状态/提交号**。

1. **第一批（P1 必修，除 L-22 需先复核）**：L-01（返回先收坨）→ L-02（历史单删确认）→ L-03（存储单项清理确认）→ L-13（定时键盘盖钮）→ L-17（UP 搜索双机形态）。
2. **L-22（UP 分页终点）**：先真机/日志复核平板是否提前停滚、是否代码判定，再决定是否改 `SpacePagingSource`。
3. **第二批（P2）**：按「数据/状态类先于纯样式」排序：L-20（切排序清旧线程）→ L-16（返回口径）→ L-14（收藏确认）→ L-23（列表回顶）→ L-24（定位钮裁切）→ L-15/L-11（平板状态栏）→ L-05（新建弹层 IME）→ L-09/L-10/L-21/L-08/L-18/L-27。
4. **第三批（待裁决 D-01~D-04 + L-06/L-25 等）**：用户逐条拍板后再排期；其中 D-01/L-25/L-27 关联路由栈与入口设计，建议一起讨论。

---

## 二、P1 问题逐条

### L-01 横屏坨展开态按系统返回直接退桌面、不先收坨

- **现象与复现**：横屏宽屏（轨形态）点开贴边坨展开条，按系统返回键直接退到桌面（任务进后台），而非先收回坨；重进 App 展开条仍展开、播放继续。B0 平板复现 2 次。
- **根因线索**：`app/.../LandscapeMiniBlob.kt` 全文无 `BackHandler`/`NavigationBackHandler`；展开态 hoist 在 `MainTabsScaffold.kt:135-137`（`var blobExpanded by rememberSaveable` + `LaunchedEffect(destination, currentPage) { blobExpanded = false }`），只在切页/切 destination 时收坨，系统返回无人消费，交由 NavHost 根返回 → Activity 退后台；Activity 未销毁，`rememberSaveable` 状态保留故重进仍展开。
- **建议修法**：在 `LandscapeMiniPlayer` / `LandscapeMiniBlobContent` 叶子最外层（或 `MainTabsScaffold` 挂载坨的同一条件处）加 `BackHandler(enabled = effectiveExpanded)`，回调 `onExpandedChange(false)`；仅在展开且非模态（`effectiveExpanded`）时启用，模态浮层自身已有 `SheetOverlayHost.kt:138` 的 `BackHandler` 优先消费（组合顺序保证叶子内层拦截优先于 NavHost 根返回）。注意不要解 `rememberSaveable`（用户明确不要求跨冷启动保留，仅收坨）。替代方案 B：在 `MainTabsScaffold` 顶层加 `BackHandler(enabled = blobExpanded)`——更集中但需保证与 `SheetOverlayHost`、页面内 `BackHandler`（如 `FavoritesScreen.kt:115`）的注册顺序正确（Compose 后注册先消费）。
- **改动范围**：`app` 壳（`LandscapeMiniBlob.kt` 或 `MainTabsScaffold.kt`）+ 相关单测；不跨模块。
- **需用户拍板？**：否（按台账预期「返回先收坨」）。
- **验证方式**：单测：可抽纯判定或 Compose UI 测试断言展开态 `BackHandler` 启用/收起后禁用（若现有 `LandscapeMiniBlob` UI 测试可扩展）；真机回归：双机横屏展开坨 → 系统返回 → 先收坨不退出；再按返回才退页；模态打开时返回先关模态再收坨。注意平板 2x / 手机旋转后展开态不残留。
- **工作量**：小；**优先级：P1**。

### L-02 历史单条「删除记录」无确认直接实删

- **现象与复现**：本地历史页点单条记录「删除」立即删除（手机 13→12），无任何确认；与顶栏「清空」的二次确认不一致，且已真实删除不可恢复。`b1_hist_del_phone.png`。
- **根因线索**：`feature/history/.../HistoryScreen.kt:100` `onDelete = { vm.delete(it) }` 直接调用；ViewModel `HistoryViewModel.kt:184-187` 立即 `historyRepository.deleteSource(...)`；同页「清空」走 `showClearConfirm` + `TingBiliConfirmDialog`（`HistoryScreen.kt:53,74,107-119`）。即单条删除漏了确认弹层，不是有意无确认。
- **建议修法**：新增 `pendingDelete: HistoryEntity?`（`rememberSaveable` 或 VM 状态，建议页面 `remember`/`rememberSaveable` 存 key 或直接存 `HistoryEntity` 不可 saveable 时存 `sourceType:sourceId`），卡片 `onDelete` 改为设置待删目标，屏幕根部渲染 `TingBiliConfirmDialog(title="删除这条记录？", confirmLabel="删除", destructive=true)`，确认后才调 `vm.delete(entity)`。建议同时归纳通用口径：**所有单项破坏性操作统一走 `TingBiliConfirmDialog`**（本次同类 L-03、L-14 一并按此规范核对）。
- **改动范围**：`feature/history` UI 层（`HistoryScreen.kt`，可能需把 `HistoryGridContent` 的 `onDelete` 语义改为 `onRequestDelete`）+ 单测（可用现有 UI 测试或纯状态辅助函数）。不跨模块。
- **需用户拍板？**：否（按台账「单删确认」已列 P1）；可选 B：只对删除本地历史确认、B 站嵌入历史不确认——不推荐，口径不统一。
- **验证方式**：单测：删除按钮只置 pending、不直接调 VM；确认后调 VM 一次；取消不删除。真机回归：双机横屏单条删除弹确认，取消不删，确认删除计数 -1；清空确认仍正常。
- **工作量**：小；**优先级：P1**。

### L-03 存储单项音频「清理」无确认直接清空

- **现象与复现**：存储与缓存页点「音频缓存 · 清理」立即从 306.5MB 清到 11.4MB，无确认；与「全部清空」/「缓存上限」弹层不一致。缓存可再生、影响小但口径不一致。B2a 平板实测。
- **根因线索**：`feature/mine/.../StorageSettingsScreen.kt:144-146`（宽版）、`:189-191`（窄版）各自 `onClearAudio = { vm.clearAudioCache() }` 等直接调用；行内按钮 `CacheClearRow` 的 `TextButton(onClick = onClear) { Text("清理") }` 在 `:545`；同页「全部清空」有确认（`:219-231`）。同样属于单项破坏操作漏确认。
- **建议修法**：新增 `pendingClear: CacheClearKind?`（Audio/Image/Subtitle 枚举，页面 `rememberSaveable` 存枚举名/序号），`StorageClearSection` 三个 `onClearX` 改为 `onRequestClear(Kind)` 只置 pending；根部渲染 `TingBiliConfirmDialog`（文案示例：「清理音频缓存？将删除约 X MB 本地音频缓存，不影响账号与收藏；下次播放会重新缓存」，`destructive=true`，确认后调对应 `vm.clearXxxCache()`）。与 L-02 共用「单项破坏操作统一确认」的通用组件/写法，不新增平行模式。
- **改动范围**：`feature/mine` UI 层（`StorageSettingsScreen.kt`）+ 单测。不跨模块。
- **需用户拍板？**：否；可选 B：缓存类不确认、只加 Toast/撤销——不推荐，用户已明确记「与确认弹层不一致」。
- **验证方式**：单测：点击「清理」不直接调用 VM；确认后调用一次；取消无副作用。真机回归：双机横屏宽/窄两分支都弹确认（含 2x 字体），图片/字幕同理；「全部清空」与「上限」弹层仍正常。
- **工作量**：小；**优先级：P1**。

### L-13 播放页定时自定义键盘盖住「开始定时」按钮/输入区，面板未上移

- **现象与复现**：横屏播放页右栏点「定时」→ 选「自定义」弹键盘 → 键盘遮住右栏下半（含「开始定时」按钮/输入区），面板不上移，主操作不可达；双机一致（平板 `b3a-tab-timer-kbd2.png`、手机 `b3a3-phone-timer-kbd*.png`）。
- **根因线索**：横屏（手机 COMPACT_LANDSCAPE 与平板 SUPPORTING_PANE）`sidePaneLayout == true`（`feature/player/.../PlayerScreen.kt:246-247`），定时入口走 `onTimerClick = sidePaneToggle(TIMER)`（`:262-266`）→ 右栏页 `PlayerSidePaneTimer`（`PlayerSidePane.kt:285-303`，`verticalScroll` + `SleepTimerSheetSection(inline=true)`）。父布局 `PlayerCompactLandscapeLayout`（`PlayerLayoutCompactLandscape.kt:102-107`）与 `PlayerLayoutSupportingPane`（`PlayerLayoutSupportingPane.kt:37-40`）只用 `playerSafeInsetsPadding()`；该修饰符**明确不含 IME**（`PlayerComponents.kt:105-112` 注释「播放页本身无文本输入，键盘由页内弹层根节点自行 imePadding 消费」），而 `PlayerSidePane` 内部也无 `imePadding`。因此只对 S（居中弹层 `SheetOverlayHost.kt:153` 有根 `imePadding`）成立，侧栏页键盘不避让。
- **建议修法**：推荐给 `PlayerSidePane` 内容容器（`PlayerSidePane.kt:91` 的 `Box(Modifier.weight(1f).fillMaxWidth())`）或右栏根加 `.imePadding()`，或仅对 `PlayerSidePaneTimer` 的滚动容器加 `imePadding`（更小范围）；同时确认 `PlayerCompactLandscapeLayout` 的底部辅助栏在键盘弹起时不被顶出/遮挡（可让侧栏容器整体 imePadding，底层左栏不缩放，符合 `PlayerComponents.kt:107-108` 设计意图）。注意 `SleepTimerSheet.kt` 里 `:738-744` 的 `heightIn(max = maxHeight)` + `verticalScroll` 已为键盘预留兜底，但前提是外层拿到缩小的可用高。替代方案 B：横屏定时改回居中 `SheetOverlayHost`（自带 `imePadding`）——改动更小但违背「横屏不弹窗、一个按钮一页」的 2026-12-27 决议，不推荐。
- **改动范围**：`feature/player` UI 层（`PlayerSidePane.kt` 或 `PlayerLayoutCompactLandscape.kt`/`PlayerLayoutSupportingPane.kt`，单点修）+ 单测（若加纯函数）/ UI 测试。不跨模块。
- **需用户拍板？**：否。
- **验证方式**：真机双机横屏播放页→定时→自定义→键盘弹出，确认「开始定时」与输入框完整可见可点、收起键盘恢复；平板 L 布局与手机 H 布局都要验；竖屏弹层不受影响。单测：若抽「定时页是否需避让键盘」纯策略可加断言（当前无现成纯函数可跳过）。
- **工作量**：中（需双布局、IME 动画实测）；**优先级：P1**。

### L-17 UP 主页搜索形态双机不一致（平板未强制单列、左资料未隐藏；手机全宽单列隐藏左资料）

- **现象与复现**：UP 主页展开搜索框：手机横屏整页单列、资料头隐藏、搜索栏占满宽；平板横屏仍双栏、左资料卡保留、搜索只在右栏。`b3b_tab_up_search.png`、`b3b5_phone_up_search*.png`。
- **根因线索**：`feature/space/.../SpaceScreen.kt:145-148` 写 `val compactSearch = compactHeight && searchOpen`，`:174-180` 仅 `if (compactSearch) SpaceLayoutMode.Single else policyMode`；「搜索展开强制单列」被 `compactHeight` 门控。手机横屏高 <480dp → `heightCompact=true` 生效；平板 1280×800dp 高 ≥480 → `compactHeight=false` → 搜索时仍走 `SpaceSplitLayout`（保留左资料卡，右栏排序/搜索）。设计注释 `SpaceLayoutPolicy.kt:9` 与 `SpaceScreen.kt:126` 都写「搜索展开走单列」，但代码只在矮窗实现。
- **建议修法**：把 `searchOpen` 对版式的影响从「矮窗语义」提升为「全尺寸统一」：`val searchSingle = searchOpen`（`compactSearch` 仅保留矮窗 UI 细节，如排序行隐藏/`scrollToItem(1)` 的紧凑行为）；或在 `resolveSpaceLayout` 中新增 `searchOpen` 入参返回 `Single`（纯函数可单测），统一双机形态。若产品希望平板 L 搜索保持双栏（左资料+右搜索），则反向明确口径：手机矮窗单列、平板双栏——两种都可，但需在 `SpaceLayoutPolicy` 注释与设计规范统一，**默认建议按蓝图「搜索展开单列」全尺寸统一**。同步检查 `SpaceSplitLayout` 右栏 `SortSection(compactSearch=false)`（`:388-407`）与左栏是否隐藏。
- **改动范围**：`feature/space`（`SpaceScreen.kt`、`SpaceLayoutPolicy.kt`）+ 单测（`SpaceLayoutPolicy` 现有测试补搜索展开断言）。不跨模块。
- **需用户拍板？**：是。选项 A（推荐）：搜索展开全尺寸强制单列、隐藏左资料（对齐蓝图注释）；选项 B：保留双机差异，锁定「矮窗单列、宽窗双栏」并在设计/注释写明。
- **验证方式**：单测：`resolveSpaceLayout`/`searchOpen` 在 900×407 与 1280×800 都返回 Single（若选 A）。真机：双机横屏 UP 主页展开搜索 → 均单列、关闭恢复原形态；键盘盖搜索框/结果可见；旋转保持关键词与形态；N 卡顿/状态不丢。
- **工作量**：小~中；**优先级：P1**。

### L-22 UP 分页终点双机不一致（平板停滚判底、手机继续加载）

- **现象与复现**：平板滚至「李荣浩…12-19」停滚判底；手机越过该条继续加载至 2022-11-21 锚点仍未到底。平板是否提前停滚待复核。
- **根因线索**：`SpaceScreen.kt` 网格/单列**没有自定义「到底」判断**，全靠 Paging 3 `LoadState.append`（`:456-554` 只渲染 loading/error）；分页终止条件在 `feature/space/.../SpacePagingSource.kt:31-35`：`nextKey = if (videos.isEmpty()) null else page + 1`——只看原始页是否空，不看 `has_more`/总数；`SpaceRepository.kt:39-45` → `SpaceDto.kt:172` `page.count` 只当总数，未返回 hasMore；`SpaceViewModel.kt:68-81` 配置 `pageSize=30, prefetchDistance=6, maxSize=240`（**maxSize=240 条上限**，超过将丢弃远端页且可触发「无法再 append」表现）。**平板双列网格每屏可见项数更多、`prefetchDistance` 按 item 计，可能提前触发到底或 `maxSize` 上限截断**；也可能是网格页脚「加载更多」未滚到/手势阈值差异，需复核。当前线索：判定逻辑（仅 `videos.isEmpty()` + `maxSize=240`）优先，滚动手势/网格 prefetch 次之。
- **建议修法**：先复核（读 logcat/抓 Paging `LoadState` 与已加载条数、`maxSize` 是否触顶、接口 `page.count`/页大小、平板是否出现 append 错误/停止）；确认后推荐：①`SpacePagingSource` 用接口 `has_more`/总页数判定终止（若接口有）或按 `page.count` 与已加载去重数判底，并把 `nextKey` 保留 `page+1` 直到达到 count；②调高/移除 `maxSize=240` 或改 `PagingConfig` 适配大 UP 投稿量；③双列网格确认页脚可见（`contentPadding bottom` 含 `MiniPlayerClearance` 已加，见 `SpaceScreen.kt:415-420`），必要时触底自动 `paging.loadMore`/`retry` 或在底端提示。**在复核前不盲改阈值**。
- **改动范围**：若确认需改：`feature/space`（`SpacePagingSource.kt`、`SpaceViewModel.kt`、可能 `SpaceDto.kt` 增 has_more 字段）+ 单测；若改 DTO 涉及 `data:bilibili`。可能跨模块（需主智能体授权改 `data:bilibili`）。
- **需用户拍板？**：是（先复核再定）。选项 A（推荐）：复核确认判定/上限问题后按上修，统一双机到底口径；选项 B：仅调整 `PagingConfig` 观察、不改 DTO；选项 C：判为接口数据差异不改，明确口径。
- **验证方式**：单测：`SpacePagingSource` 空页终止、count 达成终止、去重后空页仍继续下一页等纯逻辑断言。真机：双机横屏滚到列表底部，确认最后锚点一致、不再出现「停滚不加载」；检查大 UP（投稿 >240）不截断；切排序/搜索后分页重置正常。
- **工作量**：中（含复核）；**优先级：P1（先核）**。

---

## 三、P2 问题逐条

### L-04 「我的」账号头点按无反应（已登录态，双机）

- **现象与复现**：已登录态点账号头（姓名/头像）多次仍停 D0，无反应；手机头像+姓名、平板头像+姓名均复现。
- **根因线索**：`feature/mine/.../MeCompactHeader.kt:60` `.clickable(enabled = session == null, onClick = onUserClick)`；竖屏 `MeScreen.kt:184` `val onUserClick = { if (session == null) onOpenLogin() }` 与 `:468-471` 同样 `clickable(enabled = session == null)`。**代码显式设计为「仅未登录可点进登录」**（KDoc `MeCompactHeader.kt:44` 已写明）；所以已登录无反应是既定行为，不是事件丢失。与 L-26（已登录无登录表单入口）同源。
- **建议修法**：需产品定行为。选项 A（推荐）：已登录点账号头进入账号页/登录页（登录页已登录态可显示账号信息/切换账号/退出？需检查 `LoginScreen` 已登录态内容）；选项 B：保持不可点但在卡面明确「已登录」无点击暗示（现状已无 ›），并接受 L-26「已登录无表单入口」口径；选项 C：已登录点账号头弹账号操作 sheet（切换账号/退出/重新登录）。注意不要误改未登录点击路径。
- **改动范围**：`feature/mine` UI（`MeCompactHeader.kt`、`MeScreen.kt` 门控与文案）+ 可能的 `LoginScreen` 已登录态；不跨模块。
- **需用户拍板？**：是（选项 A/B/C；默认建议先 B 明确口径，若要让用户可进登录再选 A/C）。
- **验证方式**：单测：点击回调门控按新决策断言；真机：双机已登录/未登录分别点账号头与头像/姓名；无障碍 TalkBack 语义正确（可点/不可点）。
- **工作量**：小；**优先级：待裁决/关联 L-26**。

### L-05 平板新建收藏夹弹层 IME 遮下半（含取消/创建钮）

- **现象与复现**：平板「收藏」Tab 更多→新建收藏夹，键盘弹起后弹层下半被盖，须先 back 收键盘才能看到取消/创建。手机未报。
- **根因线索**：`core/ui/.../CreateFolderDialog.kt:40,49-104`：`compactHeight=true`（手机横屏）走紧凑 `SheetOverlayHost(centered=true)`（`:51-82`）；`false`（平板 800dp 高）走 `TingBiliCenteredDialog`（`:84-103`）→ `TingBiliCenteredDialog.kt:30` `SheetOverlayHost(centered=true)`；两者最终同源都用 `TingBiliBottomSheet.kt:153` 根 `BoxWithConstraints(.fillMaxSize().imePadding())`。**手机/平板差异仅因分支不同**：手机分支本身上下排布紧凑；平板分支 `TingBiliCenteredDialog` 内 `Column(.weight(1f, fill=false))`（`:43`）+ 外层面板 `heightIn(max=panelMaxHeight)`（`:189`）在 IME inset 下高度预算需要复核；若 `imePadding` 未生效/未及时消费（如平板键盘为浮动/停靠模式、或根 `imePadding` 被 `MainActivity` edge-to-edge 配置影响）就会盖住。**根因待定位（已给出线索文件）**：需真机确认 `WindowInsets.ime` 是否到达 `SheetOverlayHost`、面板 `maxHeight` 是否随键盘缩小。
- **建议修法**：先真机/日志复核平板 IME inset 报告；若到达但面板未缩：检查 `TingBiliCenteredDialog` 的 `weight(1f, fill=false)` 在无界高约束下失效问题，可改 `heightIn(max = panelMaxHeight)` 与可用高联动，或让 `TingBiliCenteredDialog` 内容区按剩余高滚动（已有 `verticalScroll`）；若 `imePadding` 未生效：改用 `WindowInsets.isImeVisible`/`ime` 显式消费并加 `navigationBarsPadding` 组合，或给 `CreateFolderDialog` 非紧凑分支也复用与紧凑分支同款的「底部锚定浮层」（`SheetOverlayHost` 非 centered + `imePadding` 已验证手机正常）。推荐方向：让 `SheetOverlayHost` 根 `imePadding` 生效 + 居中/底部面板高度自适应可用高（含键盘），两机共用同一路径。
- **改动范围**：`core/ui`（`TingBiliBottomSheet.kt` / `TingBiliCenteredDialog.kt`，优先一处修全站浮层）；不跨模块。
- **需用户拍板？**：否（按台账 L-05 待修）；若改浮层行为影响其他 `TingBiliCenteredDialog` 使用者，回归评论/播放器/确认弹层。
- **验证方式**：真机平板+手机新建/重命名收藏夹弹层键盘弹起：取消/创建/输入框始终可见可点，back 先收键盘或关弹层符合预期；同时回归 `TingBiliConfirmDialog`、播放页收藏弹层、详情收藏夹选择弹层。
- **工作量**：中；**优先级：P2**。

### L-06 推荐词未保存返回无丢弃确认、直接退出；重进确认无落库

- **现象与复现**：编辑首页推荐词后点返回/系统返回直接退出且改动丢失；再次进入确认未保存（草稿不落库）。双机一致。
- **根因线索**：`feature/mine/.../HomeKeywordsScreen.kt:64-69` 草稿在 VM（`keywordDraft`/`keywordInput`），`:76-83` 顶栏保存才 `commitHomeKeywordDraft()` 并 `onBack()`；`SettingsSubpageScaffold` 的返回箭头直接 `onBack`；系统返回走 NavHost 栈弹出；**全屏无 `BackHandler`/未保存判断**（`canSave = draft.isNotEmpty() && draft != saved` 已存在但未被返回路径消费）。草稿保留在 VM 且 `syncHomeKeywordDraft(saved)`（`:66`）说明重进以 saved 为准。
- **建议修法**：在 `HomeKeywordsScreen` 外包一层 `requestBack()`：若 `canSave`（或 `keywordInput.isNotBlank()` 有未添加输入）则弹 `TingBiliConfirmDialog`「放弃未保存的修改？」，确认后 `onBack()`；取消留在页面。同时 `SettingsSubpageScaffold` 的 `onBack` 传 `requestBack`，并 `BackHandler(enabled = dirty)` 截系统返回。注意不要破坏保存按钮 `enabled=canSave`；重进不落库属预期（未保存不落库），文案需说明。
- **改动范围**：`feature/mine`（`HomeKeywordsScreen.kt`）+ 单测（抽 dirty 判定可测）；不跨模块。
- **需用户拍板？**：是（L-06 待裁决「是否加丢弃确认」）：选项 A（推荐）加确认；选项 B 不加确认保持现有轻量，但需明确「未保存即丢弃」文案；默认建议 A。
- **验证方式**：单测：dirty 判定/返回拦截触发条件；真机：双机横屏编辑后返回弹确认，取消保留草稿、确认丢弃；保存后返回不弹；无改动返回不弹。
- **工作量**：小；**优先级：待裁决**。

### L-07 坨默认右缘中部盖各页最右列边缘

- **现象与复现**：默认位（右缘中部）坨盖播放设置字幕行值、睡眠/共用上限行尾、JPEG 卡右缘、详情分 P 第 5 行时长、字幕页顶部说明行右端、UP/评论右栏角标区等；可拖走/纵拖（平板 `[2408,941]→[2408,543]` 已证）；不挡核心控件（定位当前钮未被盖死）。
- **根因线索**：默认位 `LandscapeMiniBlobPolicy.kt:11` `LANDSCAPE_BLOB_DEFAULT_FRACTION_Y = 0.65f`（可用高 65% 处，落在中部偏下）；吐尺寸 76dp（`:22-23`）；贴右缘且收起态 `endPadding = edgeInset(0)+0`（`LandscapeMiniBlob.kt:367` `EXPANDED_EDGE_PADDING*sizeMorphP` 仅展开有 12dp；`LANDSCAPE_BLOB_EDGE_INSET_PX = 0f` 在 `LandscapeMiniBlobPolicy.kt:20`）；各页右缘内容无统一避让（`MiniPlayerClearance` 在轨形态归 0，`MainTabsScaffold.kt:142-149`），坨浮在内容上。
- **建议修法**：选项 A：默认位下移到更低档（如 `0.875f` 或底档），减少中部行尾遮挡；选项 B：给收起态也加统一右缘内缩（如 4–8dp）并在各页右缘加 `padding(end)`/避让区（工作量大、跨页）；选项 C：保持现状仅明确口径「坨可拖走、默认位不保证不遮内容」；选项 D：按页面内容让右缘关键控件（按钮/时长）留 76dp 安全区（跨多 feature）。推荐 A（默认档位下调到接近底缘的吸附档，且保留可拖/吸附规则）或 C；B/D 成本高且需设计确认。
- **改动范围**：选项 A 仅改 `LandscapeMiniBlobPolicy.kt` 常量 + 单测（默认位断言）；B/D 跨 `app`+`core/ui`+多 feature。不涉及数据层。
- **需用户拍板？**：是（A/B/C/D；默认建议 A 或 C）。
- **验证方式**：单测：默认 fraction 变化/吸附档位/展开条钳制边界；真机双机逐页（播放设置/存储/图片格式/详情/字幕/UP/评论）看默认位遮挡是否可接受，拖动吸附正常，展开不越界。
- **工作量**：A 小、B/D 大；**优先级：待用户定口径**。

### L-08 平板 2x Rail 首项「搜索」顶部略被裁；手机展开条时间文本似截断

- **现象与复现**：B0 收尾记录：平板 2x 字号导航轨首项「搜索」顶部略被裁；手机展开条右侧时间文本看似截断（待复核）。
- **根因线索**：Rail 项高/字号：`RailDarkTogglePolicy.kt:10-20` 已推导「项高 ≈ 44+16×fontScale，2.0 时约 76dp」；首项裁切线索在 `MainTabsScaffold.kt` 用锁定版 `NavigationSuiteScaffold 1.5.0`（无自定义 header/padding），`shellInsets` 只含 Horizontal+Bottom（`:155-157`），导航轨顶部未额外避让状态栏/cutout（`NavigationSuiteScaffold` 默认 rail 是否消费 top inset 待复核）。展开条时间：`MiniPlayerBar.kt:156-158,260-269` 时间 `Text(maxLines=1)` 无 `overflow`（默认 Clip），展开总宽 `EXPANDED_MAX_WIDTH=320.dp`（`LandscapeMiniBlob.kt:108`），行宽需容纳收起钮 48dp + 封面 112 + 间距 + 文字列 + 播放钮 48 + 内边距，2x 字号/长曲名时时间列被压缩裁切。
- **建议修法**：Rail 项：复核实测究竟是 2x 标签高导致首项被顶裁还是窗口顶部 cutout/inset；若是项高溢出，可给 rail 顶部加 `statusBarsPadding`/`windowInsetsPadding(displayCutout)`（需确认 `NavigationSuiteScaffold` 是否已消费），或限制导航轨在 2x 时使用可滚动/紧凑行（需设计确认）。展开条时间：给时间 `Text` 加 `softWrap=false, overflow=TextOverflow.Ellipsis` 或允许时间独立一行/缩小字号 token（优先用主题 `TingBiliType`，不硬编码 `sp`）；或评估 2x 时展开宽上限提升/时间省略策略（**禁止新增硬编码 fontSize**，走设计 token/主题）。**根因待复核**（两者均需真机 2x 与常规对比确认）。
- **改动范围**：`app` 壳（`MainTabsScaffold.kt`/`MiniPlayerBar.kt`）+ 可能主题 token；不跨模块。
- **需用户拍板？**：否（先复核，复核后再定）。
- **验证方式**：真机双机 2x/1.3x/1.0x：平板导航轨四签完整不裁切；手机展开条时间完整或优雅省略；旋转/切换不闪。
- **工作量**：小~中；**优先级：待复核**。

### L-09 平板 2x 切回 1x 时短暂出现无 Rail 混合双栏，点返回恢复

- **现象与复现**：平板 2x 字号切回 1x 瞬间出现无导航轨的混合双栏（瞬时），点返回后恢复；疑重组瞬态。`b1_final_tablet_state.png`。
- **根因线索**：布局形态由 `MainTabsScaffold` 的 `layoutType`/`showSuite`（`:110-111,223`）与 `SettingsSplitShellHost` 的 `split`（`SettingsSplitShell.kt:51,86`）共同驱动；`LocalWindowLayout` 的 `panePolicy` 按内容宽/字号重算（`WindowLayoutPolicy.kt:120-155`），字号门控分两处：`navigationSuiteItems` 的 `showSuite = inTabs || mineDomainRail`（`:111`），以及 `mineDomainRail` 依赖 `resolveSettingsWorkspaceSplit`（`:94-98`）；字号切换瞬间 fontScale/窗口状态不同帧刷新可能短暂不同步（`NavigationSuiteScaffold` 重组与 panePolicy 切换次序），产生无 rail 双栏瞬态。**根因待定位（线索：`MainTabsScaffold.kt:90-137`、`SettingsSplitShell.kt:85-94` 的 split 判定、`WindowLayoutPolicy.kt:132-155` 的 remember 键）**。
- **建议修法**：先复核复现路径（2x→1x 是否在设置/我的域、平板具体页）；修复方向：确保 `LocalWindowLayout`/`layoutType`/`split` 来自同一状态帧（`MainActivity` 上报内容尺寸与 `WindowSizeClass` 同一次派生，避免两套源）；必要时把 `mineDomainRail` 与壳 split 统一到同一判定结果（当前一处用 `resolveSettingsWorkspaceSplit`、一处用 `inTabs`），或给 NavHost 加 `key`/过渡保护避免瞬态。复核前不动代码。
- **改动范围**：`app` 壳 + `feature/mine`（若统一判定）；不跨模块。
- **需用户拍板？**：否（待复核）。
- **验证方式**：真机平板 2x↔1x 反复切换/旋转，抓控件树与截图确认无无 rail 双栏瞬态；切页签正常；单测若抽状态派生纯函数补断言。
- **工作量**：中（复核+定位）；**优先级：待复核**。

### L-10 手机其他设置页横屏约 592dp 未出期望 2+1 卡（实际单列 3 行）

- **现象与复现**：手机横屏「其他设置」页容器约 592dp，按 ≥560dp 阈值应显示入口卡网格（2+1），实际单列 3 行列表；`ph4_general.png`。
- **根因线索**：`feature/mine/.../GeneralSettingsScreen.kt:76` 判 `isWideGeneralSettingsContent(maxWidth, allowsSettingsTextSplit())`；策略 `SettingsPageLayoutPolicy.kt:64-65,95-97` 阈值 560dp + `allowsTextSplit`（`WindowLayoutPolicy.kt:64-65` fontScale ≤1.3）；卡片列数 `GeneralSettingsScreen.kt:114-125`（内宽扣 32dp、minCell 220dp、gap 12dp）。若实际 `maxWidth` ~592dp 且 fontScale ≤1.3，应走 `GeneralSettingsCards`（592-32=560 → 2 列 2+1）。实际单列说明 **实测 `maxWidth` 或 `allowsTextSplit` 与 592dp 假设不一致**（如 592 为含 padding 的毛宽/整页宽，真正 BoxWithConstraints 容器宽可能扣右栏/壳 padding 后 <560；或系统字号 >1.3 使 allowsTextSplit=false；或该页此时处于嵌入右栏/单栏不同分支）。**根因待定位（已给线索文件）**：需真机抓 `maxWidth`、fontScale 与 `LocalSettingsEmbedded`/split 状态。
- **建议修法**：先复核（控件树/日志确认容器宽与字号）；若容器宽确实 592 但被误判，核对测量链（`SettingsSubpageScaffold` 嵌入右 pane 扣减/`PaddingValues`）并修正；若因字号门控，则按设计保持单列并在口径说明；若阈值口径需改（≥560 下扣 32dp 内宽后 560 才 2 列），明确 `isWideGeneralSettingsContent` 取「内容宽」还是「扣 padding 后内宽」并在注释/测试固定。不改阈值前先确认。
- **改动范围**：`feature/mine`（`GeneralSettingsScreen.kt` / `SettingsPageLayoutPolicy.kt`）+ 单测；不跨模块。
- **需用户拍板？**：否（先复核）。
- **验证方式**：单测：`isWideGeneralSettingsContent`/列数边界（560/720/内宽）；真机手机横屏其他设置页确认 2+1 卡片或明确单列原因；平板/竖屏回归。
- **工作量**：小~中；**优先级：待核对阈值逻辑**。

### L-11 平板播放页收起态顶部状态栏可见

- **现象与复现**：平板播放页收起态截图顶部状态栏可见（15:15 及图标），与「横屏隐藏状态栏」预期不符，待区分瞬态/持续残留；`b3a-tab-player*.png`。
- **根因线索**：同 L-15：隐藏状态栏只在 `PlayerLayoutCompactLandscape.kt:84-100`（`COMPACT_LANDSCAPE`，矮窗横屏）的 `DisposableEffect` 中；平板 `SUPPORTING_PANE`（`PlayerScreen.kt:239-243`：高 ≥480、宽 ≥840）不执行该逻辑，`PlayerLayoutSupportingPane.kt:36-40` 只有 `playerSafeInsetsPadding`。**持续残留**（非瞬态），与 L-15 同根因。
- **建议修法**：与 L-15 合并处理（见 L-15 选项）；若口径定「H 矮窗横屏沉浸、L 宽屏不隐藏」，则 L-11 判「按设计」并在台账关单；若定「播放页全宽屏沉浸」，则把 `DisposableEffect` 的 hide/show 上移到 Player 统一层（按布局模式门控），同时处理收起态与展开态。
- **改动范围**：同 L-15（`feature/player` 布局/`PlayerScreen.kt`）。
- **需用户拍板？**：同 L-15。
- **验证方式**：真机平板播放页收起/展开/旋转/退页，状态栏按定稿口径显隐且退出恢复原状态；手机仍正常。
- **工作量**：同 L-15；**优先级：P2（与 L-15 合并）**。

### L-12 浏览器外链页多次 back 未回 App（WebView 拦截，非本 App 代码）

- **现象与复现**：平板浏览器外链页按 back ×3 未回 App，靠 home 重进恢复。
- **根因线索**：外部浏览器/WebView 自身历史栈消费返回，非本 App 代码；本 App 无 WebView 页面（`openUrlInBrowser` 拉起外部浏览器）。
- **建议修法**：不修（按台账「待判」）；确认是否为外部浏览器行为即可；若后续 App 内出现 WebView 页再按该页返回栈处理。
- **改动范围**：无。
- **需用户拍板？**：是（是否确认关单「非本 App 缺陷/不修」）。
- **验证方式**：无需复测；台账标注「不修（外部浏览器）」。
- **工作量**：无；**优先级：不修（待用户确认）**。

### L-14 视频详情「收藏BV」短点即时收藏无确认；取消收藏需确认且确认后跳首页搜索流

- **现象与复现**：未收藏时短点「收藏BV」立即收藏（无确认/无选择收藏夹），取消收藏需确认；确认取消后退出详情回到来源页（手机从首页搜索流进入时表现为跳首页搜索流）；长按才弹分P多选可取消。
- **根因线索**：`feature/detail/.../DetailScreen.kt:244-246`：`if (isFavorited) viewModel.showCancelFavorite = true else viewModel.toggleFavorite()`；`DetailViewModel.kt:392-405` `toggleFavorite()` 直接 `favoritesRepository.addBvFavorite(...)`（即时落库，无确认）；取消确认 `DetailScreen.kt:257-269` → `DetailViewModel.kt:323-328` `removeFavorite(onDone)` 成功后 `onDone()`（即 `onBack`，`AppNavHost.kt:371` `navController.popBackStack()`）→ 回到来源路由（若来源是首页搜索流即回到首页）。长按 `:247` `openFolderPicker` 才是多选弹层。**两方向确认口径不对称是代码事实**，不是漏事件。
- **建议修法**：选项 A（推荐）统一为「短点收藏也走 `FavoriteFolderSinglePickerContent` 或确认（含默认收藏夹提示）」，取消后**不强制退出详情**（留在当前页更新为未收藏态，`toggleFavorite` 的移除分支已不退出，见 `DetailViewModel.kt:394-397`；可让 `removeFavorite` 不调 `onDone` 或由调用方决定是否返回）；选项 B：保持收藏即时，新增「撤销」snackbar；选项 C：仅修「取消收藏确认后不自动退出详情」，收藏侧保持现状。若选 A 注意与播放页收藏弹层/详情长按分P多选组件复用（`core:ui` 已有 `FavoriteFolderSinglePickerContent`，避免新建平行弹层）。
- **改动范围**：`feature/detail`（`DetailScreen.kt`、`DetailViewModel.kt`）+ 可能复用 `core:ui` 组件；不跨模块。
- **需用户拍板？**：是（A/B/C；默认建议 A 或 C，需明确「确认取消后是否返回上一页」）。
- **验证方式**：单测：收藏/取消路径调用次数与返回回调；真机双机横屏：短点收藏有确认或即时+撤销；取消确认后停留详情且状态变未收藏（或按定稿返回）；长按分P多选仍可取消不落库。
- **工作量**：小~中；**优先级：P2**。

### L-15 横屏状态栏：平板播放器持续残留（SYSTEM 窗 `[0,0][2560,78]`），手机播放器已隐藏

- **现象与复现**：双机静置截图+控件树：平板播放页状态栏持续可见（`[0,0][2560,78]`），手机播放页已隐藏；`blockquote` 双机不一致。与 L-11 同根因。
- **根因线索**：`feature/player/.../PlayerLayoutCompactLandscape.kt:84-100` 用 `DisposableEffect` 获取 `WindowCompat.getInsetsController` → `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` + `hide(statusBars())`，onDispose `show(statusBars())` 恢复。该布局仅在 `COMPACT_LANDSCAPE`（`PlayerScreen.kt:112-118, 313`：高 <480 且宽 ≥600）组合；平板 1280×800dp 走 `SUPPORTING_PANE`（`:338`），布局内无 hide 调用。手机 904×407 走 COMPACT_LANDSCAPE 所以已隐藏。设计规范 `docs/design/UI_DESIGN_SYSTEM.md:326` 写「H 非播放页状态栏显示，播放页沉浸（进入隐藏、退出恢复原行为）」，「H」指矮窗；平板 L 是否算沉浸范围需确认。
- **建议修法**：选项 A（推荐先确认设计口径）：播放页在**所有宽屏布局（COMPACT_LANDSCAPE + SUPPORTING_PANE）**统一沉浸，把 hide/show 提炼成 Player 级共享 effect（按 `resolvePlayerLayoutMode` 结果门控，成对恢复原 `systemBarsBehavior`）；注意平板竖屏（宽度 800<840 → SINGLE_PANE）不会命中，无需额外方向判断。选项 B：仅 H 矮窗沉浸，L 平板保留状态栏——按现状并在规范/文档明确「L 播放页不隐藏状态栏」，L-11/L-15 按设计关单。禁止按设备类型/横竖方向判断，保持单点判定。
- **改动范围**：`feature/player`（`PlayerScreen.kt` / 两布局文件抽共享 effect）；不跨模块。
- **需用户拍板？**：是（A 统一沉浸 / B 仅矮窗沉浸；默认建议 A，需设计确认平板竖屏不命中）。
- **验证方式**：真机平板播放页（L）进入隐藏/退页恢复、手机 H 保持；平板竖屏 SINGLE_PANE 状态栏不被误隐藏；弹层在沉浸中不闪状态栏（回归 SheetOverlayHost）。
- **工作量**：小~中；**优先级：P2（与 L-11 合并）**。

### L-16 返回口径不一致：平板展开态系统 back 两级、顶栏一步退；手机系统 back/顶栏均一步退

- **现象与复现**：平板展开态（宽屏 Supporting pane）系统 back 先收右栏再退页（两级），顶栏返回箭头一步退；手机横屏（COMPACT_LANDSCAPE 无收起态）系统 back/顶栏均一步退页。B3a 双机落点。
- **根因线索**：`feature/player/.../PlayerScreen.kt:301-311`：`sidePaneOnSubPage = sidePaneLayout && vm.sidePaneTab != LYRICS`（`:303`）先拦截「非歌词右栏页回歌词」；`canCollapseOnBack = layoutMode == SUPPORTING_PANE && !vm.sidePaneCollapsed`（`:308`）仅宽窗 L 拦截收右栏；`CompactTopBar`/顶栏 `onBack = actions.onBack`（`PlayerLayoutCompactLandscape.kt:239`、`PlayerMainPane` 的返回），**顶栏返回不走 `sidePaneCollapsed` 折叠判断**，直接 `onBack` 退出。手机 COMPACT_LANDSCAPE `canCollapseOnBack` 恒 false（2026-12-27 决议横屏无收起态），故一步退。
- **建议修法**：统一「顶栏返回」与「系统返回」同一条路径：让顶栏返回按钮调用与系统 back 相同的 `handleBack()`（先关当前右栏子页 → 再收右栏（若支持）→ 再退页），或反向定口径「顶栏返回一步退页（当前行为），系统 back 按层级」。推荐前者（UI 按钮与系统返回一致），收敛为 `PlayerScreen` 内单一 `onNavigateBack` lambda 传给所有 layout 的 `actions.onBack`（`PlayerScreen.kt:253-254` 当前直接 `onBack = onBack`）。注意 `COMPACT_LANDSCAPE` 无收起态，`canCollapseOnBack` 维持仅 `SUPPORTING_PANE`；顶栏按钮回退顺序与 `:301-311` 一致。
- **改动范围**：`feature/player`（`PlayerScreen.kt` + 摆渡 actions）；不跨模块。
- **需用户拍板？**：是（统一方向：顶栏跟随系统 back 层级 vs 系统 back 跟随顶栏一步退；默认建议顶栏跟随系统 back 层级）。
- **验证方式**：单测：若抽返回优先级纯函数（子页→收栏→退页）可测；真机双机：平板右栏章节/定时页时系统 back 与顶栏返回落点一致；手机横屏两者一步退；竖屏不变。
- **工作量**：小；**优先级：P2**。

### L-18 UP 关搜索重开不保词（双机一致），排序保持「最新发布」

- **现象与复现**：UP 主页搜索后关闭再重开，输入词不保留（清空）；排序保持「最新发布」不保？—台账写「排序保持『最新发布』」为实测结果。
- **根因线索**：`feature/space/.../SpaceViewModel.kt:109-113` `closeSearch() { searchOpen=false; searchInput=""; setSearchKeyword("") }` — 关闭即清空输入与过滤词；排序 `_order` 保存在 VM（`:51-52`），切排序 `setOrder` 保留。**这是显式设计代码**，非丢状态。
- **建议修法**：选项 A（推荐）明确口径「关闭搜索即清空关键词，排序保持当前」并补充说明（如关闭时如有关键词给清空提示？不必须）；选项 B 改为「关闭搜索仅收起、保留输入/关键词，重开恢复」——需确认是否要保留过滤结果（关闭后列表是否仍按关键词过滤？产品需定）。若保留需分离 `searchOpen` 与 `searchKeyword`，并确认列表是否恢复全量。推荐先与用户对齐是否期望保词。
- **改动范围**：`feature/space`（`SpaceViewModel.kt`，若 B 还需 UI 状态清理逻辑）+ 单测。
- **需用户拍板？**：是（A 保持现状明确口径 / B 改保词；默认建议 A 或明确产品意图后再 B）。
- **验证方式**：单测：`closeSearch` 后 `searchOpen/searchInput/searchKeyword` 断言；真机双机：UP 搜索-关闭-重开、切换排序、旋转，行为与定稿一致。
- **工作量**：小；**优先级：待裁决**。

### L-19 评论计数不一致：预览 264 vs 右栏 247；短线预览 12 vs 右栏 11

- **现象与复现**：评论列表预览盒显示「共 X 条回复」与点进右栏/楼中楼头部「相关回复共 Y 条」数字不一致（264 vs 247、12 vs 11），双机/双线程复现。
- **根因线索**：预览计数来自主列表接口 `/x/v2/reply/main` 的根评论 `ReplyItemDto.count ?: rcount`（`data/bilibili/.../dto/ReplyDto.kt:56-58, 113-123`：`replyCount = count.takeIf { it > 0 } ?: rcount`，注释明说两者口径不同）；右栏/楼中楼 total 来自 `/x/v2/reply/reply` 的 `ReplyDetailPageDto.page.count ?: root.replyCount`（`ReplyDto.kt:155-172`）；`CommentPanes.kt:346-349` 显示「相关回复共 X 条」，`CommentWidgets.kt:291-293` 预览显示「共 X 条回复」。**两个接口字段口径不同**（含被折叠/已删/过滤计数差异），非单一字段计算错误。
- **建议修法**：选项 A（推荐）：统一显示口径——右栏/楼中楼 total 改用与预览同源的 root `replyCount`（若接口 `page.count` 更权威则反向统一预览用 `page.count`，需真机/接口对比决定权威源）；选项 B：文案区分「预览显示根评论回复数、右栏显示相关回复（排序后可见）数」，并在口径注释写明（不改数字）。注意若统一用 `page.count` 会增加主列表额外请求，不推荐。推荐 A 并加单测固定映射。
- **改动范围**：`data:bilibili` DTO 映射（若改 `ReplyDto`）或 `feature/detail` 展示层（若仅 UI 取值）+ 单测；可能跨模块（改 `data:bilibili` 需授权）。
- **需用户拍板？**：是（A 统一口径 / B 分别标注；默认建议 A，需确认以哪接口字段为准）。
- **验证方式**：单测：DTO 解析/计数映射断言（count/rcount/page.count 优先序）；真机双机评论页对照同一评论的预览数 vs 右栏数一致（或文案区分正确）。
- **工作量**：小；**优先级：P2**。

### L-20 切排序保留不可见旧线程：左列表换序后右栏仍显示不在可见区的旧线程

- **现象与复现**：宽窗评论 List-Detail 下切换排序（热门↔最新），左列表重排/清空重拉，右栏仍显示之前选中的旧评论线程（不在新列表可见区）。双机同现。
- **根因线索**：`feature/detail/.../CommentViewModel.kt:227-231` `setSort(sort) { if same return; _ui.update { copy(sort=sort) }; reload() }` — `reload()`（`:234-275`）清空 `_ui.comments` 但**不清理 `_selectedRoot`（`:86-87`）与 `_threadUi`（`:89-90`）**；`CommentScreen.kt:69-74` `onSort` 只 `scrollToItem(0)`，不调 `viewModel.closeThread()`；`closeThread` 在 `:105-110` 存在但未被排序路径调用。结果右栏保留旧线程（且左栏选中高亮可能消失但仍显示右侧内容）。
- **建议修法**：切排序时关闭右栏：在 `CommentViewModel.setSort` 内或 `reload()` 时调用 `closeThread()`（清 `_selectedRoot=null`、`_threadUi=CommentThreadUiState()`、取消 `threadJob`），使左右栏状态一致；或在 `CommentScreen.onSort` 中先 `viewModel.closeThread()` 再 `setSort`。推荐在 VM 的 `setSort` 统一处理（不依赖 UI 调用顺序），并注意 `setSort` 清空后 `threadGeneration` 递增/取消旧请求防回写。替代方案 B（若产品希望保留线程）：在左列表找不到 `selectedRoot.rpid` 时自动关闭或显示占位——不如 A 简洁。
- **改动范围**：`feature/detail`（`CommentViewModel.kt` 为主，可能 `CommentScreen.kt`）+ 单测。不跨模块。
- **需用户拍板？**：是（台账 L-20 待裁决：切排序是否关闭右栏；默认建议关闭/清空）。
- **验证方式**：单测：`setSort` 后 `selectedRoot==null && threadUi==初始`；真机双机横屏评论页选一条→切排序→右栏回占位，再选新评论正常加载；窄窗切排序行为不变。
- **工作量**：小；**优先级：P2**。

### L-21 手机 UP 搜索单列时顶部残留「04-06」剪切碎片

- **现象与复现**：手机横屏 UP 主页展开搜索（单列）时顶部残留一小条「04-06」剪切碎片；`b3b5_phone_up_search*.png`。
- **根因线索**：`feature/space/.../SpaceScreen.kt:257-259` `LaunchedEffect(compactSearch) { if (compactSearch) listState.scrollToItem(1) }` 滚到 `index=1`（`:279` `item("space_header")` 是 0，`:288` `stickyHeader { SortSection }` 是 1），试图隐藏资料头只留吸顶搜索栏；但 `SpaceHeader` extras 会渲染生日等（`:663-677`，`info.birthday` 如「04-06」），且 LazyColumn 吸顶头在滚动到 1 时可能仍留 header 底边残页/特效时机差异（`imePadding()` `:272` + `contentPadding top=0` `:274-277`）。**根因待真机复核**（碎片是否来自 `SpaceHeader` extras 行或 stickyHeader 重叠）；线索文件 `SpaceScreen.kt:257-259,279-309,663-677`。
- **建议修法**：推荐搜索展开（`searchOpen && compactSearch`）时**不组合 `SpaceHeader`**（条件跳过 item，直接以搜索栏为首项），从根上避免残留与多余资料头，同时让 `scrollToItem` 逻辑简化（不再依赖 index 1）；若要保持资料头可滚动，改为 `SpaceSingleLayout` 在搜索态把 `SpaceHeader` 折叠/隐藏（符合 L-17 搜索形态统一）。修时注意 LazyColumn 稳定 key 与 `scrollToItem` 索引（搜索态 item 数变化后索引需同步）。
- **改动范围**：`feature/space`（`SpaceScreen.kt`）+ UI 测试（`SpaceSingleLayout` 搜索态断言可扩展）。不跨模块。
- **需用户拍板？**：否（与 L-17 一并实施，避免重复改同一块）。
- **验证方式**：真机手机横屏（及平板若选 L-17 A）UP 搜索展开顶部无「04-06」碎片；键盘弹出/收起、关闭搜索恢复资料头正常；旋转保持搜索态。
- **工作量**：小；**优先级：P2（并入 L-17）**。

### L-23 点视频进详情→系统返回后列表回滚到顶部

- **现象与复现**：从列表点视频进详情再系统返回，列表滚动位置丢失回到顶部：B站收藏 D2（双机）、B站历史嵌入（平板）跨页复现；手机稍后再看因列表不可滚未定性。`b4a_phone_d2_back_top.png`、`b4b2-tab-hist-afterback.png`。
- **根因线索**：(a) `feature/mine/.../BiliHistoryScreen.kt:129` `LaunchedEffect(Unit) { vm.load() }`：每次重新进入组合（返回）都重拉；`load()`（`:69-88`）设 `_loading=true` 并替换 `_list`，虽 `loading && list.isEmpty()` 不切转圈，但列表数据整体替换可触发滚动/网格重测量。(b) `core/bili-ui/.../BiliVideoCardGrid.kt:137`、`BiliAccountUi.kt:260` 的 `rememberLazyGridState()/rememberLazyListState()` 是页内状态；滚动位置依赖组合保存，而 `app/.../AppNavHost.kt:460-484` 在 `shellSelection` 为 Hidden（去 VideoDetail 等域外页）与非 Hidden（我的域嵌入）之间**切换 NavHost 调用位置**（`navHostContent()` 在 `:461` 和 `:481` 两个不同分支），NavHost 子树在组合树中搬家，`rememberSaveableStateHolder` 状态无法按原节点恢复 → 返回后列表状态回默认顶部。(c) `BiliFavDetailScreen.kt:196-203` 返回后 `LaunchedEffect` 重跑 `vm.bind`（同 mediaId 不重拉，但组合重建仍发生）。B站收藏 D2 双机、B站历史平板嵌入式均命中 (b)。
- **建议修法**：首选 (b) 根因：把 `navHostContent` 用 `remember { movableContentOf { ... } }` 包装（或让 `SettingsSplitShellHost` 始终包住 NavHost，仅壳形态变，不切换 NavHost 位置），保证 NavHost 子树身份稳定 → 返回时 NavBackStackEntry 的 `rememberSaveable`（含 `LazyListState/LazyGridState`）正常恢复。配合 (a)：`BiliHistoryScreen` 的 `LaunchedEffect(Unit){ vm.load() }` 改为仅在 VM 未加载时拉（类似 `BiliFavoritesViewModel.ensureLoaded()` 的 `_loaded` 门控），避免返回重拉丢位置；若产品要刷新，应在返回后保留状态并静默刷新。并把 `BiliVideoCardGrid/BiliVideoList` 的 state 可选提升或确认 rememberSaveable 恢复。**验证时注意跨域/嵌入切换与 Tab 切换的保存语义（`AppNavHost` KDoc 说明保留目标）**。
- **改动范围**：`app` 壳（`AppNavHost.kt`，用 `movableContentOf` 或统一壳结构）+ `feature/mine`（`BiliHistoryScreen.kt` 加载门控）+ 可能 `core/bili-ui`（状态提升）；调研涉及多模块，但改动集中在 app 壳与 mine。
- **需用户拍板？**：否（台账 P2 待修）；若涉及「返回是否刷新列表」的产品语义可顺带确认。
- **验证方式**：真机双机：B站收藏 D2、B站历史/稍后再看待看嵌入、本地收藏 D2 滚到中部→进详情→系统返回，列表停原位置；切 Tab/旋转仍保态；从详情再返回 D1 链路正常；单测：若抽「ensureLoaded」门控可测（VM 单测）。
- **工作量**：中；**优先级：P2**。

### L-24 B站历史嵌入首屏右下「定位当前」钮底边部分被裁切

- **现象与复现**：平板 B站历史嵌入页右下「定位当前」钮 bounds `[2340,1479][2528,1575]` 贴底/部分被裁；功能仍可点跳当前行。`b4b-tab-history.png`/`b4b-tab-locate.png`。
- **根因线索**：`core/ui/.../TingBiliLocateCurrentButton.kt:73-88` 浮层 `bottomPadding ?: (MiniPlayerClearance + 12.dp)`，默认只留 12dp；嵌入壳把 `LocalMiniPlayerClearance` 置 0（`feature/mine/.../SettingsSplitShell.kt:130-135`）使 `MiniPlayerClearance = 0`；壳内容区 `MainTabsScaffold.kt:155-157,225-229` 的 `shellInsets = systemBars ∪ displayCutout` 只含 Horizontal+Bottom 但注释说明 `NavigationSuiteScaffold` 会消费导航条/轨 insets，内容区实际拿到的 bottom inset 可能为 0（导航轨模式），导致右 pane 底部贴到系统导航区/手势条 → overlay 12dp 不足而被裁。线索：`TingBiliLocateCurrentButton.kt:79-87`、`SettingsSplitShell.kt:130-135`、`MainTabsScaffold.kt:152-157,225-229`。
- **建议修法**：推荐：`TingBiliLocateCurrentButtonOverlay` 增加 `WindowInsets.navigationBars.union(WindowInsets.displayCutout)` 底部安全区（`.windowInsetsPadding(...only(Bottom))` 或 `navigationBarsPadding()`），使全站调用方（BiliVideoCardGrid/BiliVideoList/Favorites 等）统一避让系统手势区；同时检查嵌入壳右 pane 是否需补 `navigationBarsPadding`（若导致其他页底部内容贴底，一并修）。备选：调用方传 `bottomPadding = navigationBarsBottom + 12.dp`（分散、易漏，不推荐）。
- **改动范围**：`core/ui`（`TingBiliLocateCurrentButton.kt`）+ 可能 `feature/mine`/`app` 壳底部 inset；不跨数据层。
- **需用户拍板？**：否（台账 P2 待修）。
- **验证方式**：单测：overlay 边距计算若可抽纯函数补断言（bottom = inset + 12dp）；真机平板横屏 B站历史/稍后再看/收藏/详情列表右下按钮完整不被导航条裁切，且不遮挡列表可点区；手机横屏同样正常；2x 字体正常。
- **工作量**：小；**优先级：P2**。

### L-25 独立入口不可达（限定结论）：BiliFavorites/BiliHistory/BiliToview 未见独立 List-Detail/网格直达；源码有独立分支（AppNavHost.kt:293/316）

- **现象与复现**：双机「收藏」Tab 卡片与「我的」四宫格均只落「我的」域嵌入 D1/D2，未见 BiliFavorites/BiliHistory/BiliToview 独立 List-Detail/网格直达；源码存在独立路由分支 `AppNavHost.kt:293/316`。
- **根因线索**：路由确实存在：`AppNavHost.kt:293` `composable<BiliFavoritesRoute>`、`:316` `composable<BiliFavDetailRoute>`、`:340` BiliHistoryRoute、`:354` BiliToviewRoute；但入口 `MainTabsPager.kt:78-80`（我的域入口）与 `MeLandscapePanel.kt:148-151`（四宫格）都导航到这些路由，在宽屏/嵌入时由 `AppNavHost.kt:460-484` 套入 `SettingsSplitShellHost` 并置 `LocalSettingsEmbedded=true`。而 `BiliFavoritesScreen.kt:196-197` 写 `split = resolveBiliFavoritesWorkspaceSplit(window) && !embedded`（embedded 时强制单列）；`BiliFavDetailScreen.kt:190-191` 同；`resolveBiliFavoritesWorkspaceSplit`（`FavoritesWorkspacePolicy.kt:41-46`）与壳 split（`SettingsWorkspace.kt:94-95` 用同一 `panePolicy != Single && allowsTextSplit`）条件一致 → **当壳 split 为真时 embedded 恒真强制单列；壳 split 为假时该函数也恒假 → 独立 List-Detail 分支（`BiliFavoritesScreen.kt:222-238`、`BiliFavDetailScreen.kt:204-213`）实际不可达**；B站历史/稍后再看虽用 `BiliVideoCardGrid`，但也是嵌入右 pane 而非独立全幅页。`BiliFavoritesWorkspace` 里的 `BiliFavoritesSplitScreen` 等在嵌入路径被绕过。此分支可视为「入口设计 vs 死分支」的残留。
- **建议修法**：选项 A（推荐）：明确入口口径——所有入口统一由「我的」域嵌入壳承载，保留路由对象（深链/返回栈/测试稳定性），但在代码注释/KDoc 与测试中标注「embedded 强制单列，独立 List-Detail 分支仅单栏兜底保留」，并清理明显冗余分支或加 `if (split)` 不可达说明，避免误以为有独立入口；选项 B：开放独立直达入口（如需在收藏 Tab 提供独立全幅 List-Detail），需重设计入口与壳/域归属（工作量大且与三区壳冲突，可能造成双壳）；选项 C：彻底删除独立 List-Detail 分支与相关测试（降低维护面，但路由和 UI 测试可能大面积改，需评估）。推荐 A（保留+说明+清理冗余）或 C（若确认永不使用）。
- **改动范围**：视选项：A 文档/注释+少量清理（`feature/favorites`、`app`）；C 跨 `feature/favorites`+`app`+测试。不涉及数据层。
- **需用户拍板？**：是（A 保留并说明/清理死分支、B 做独立入口、C 删分支；默认建议 A）。
- **验证方式**：若 A：不改变行为，跑现有收藏路由/入口测试与真机双机入口落点确认符合；若 C：需补路由覆盖测试并回归 D1/D2/返回栈/旋转全部路径。
- **工作量**：A 小、B 大、C 中；**优先级：待定性/用户拍板**。

### L-26 已登录态无登录表单入口（双机）

- **现象与复现**：已登录态账号头点按无反应（L-04）、左栏无独立「登录」行、其他设置→备份与恢复仅备份文件导出/导入无表单；扫码/短信/密码/Cookie/极验未覆盖（全程未登出未输入）。
- **根因线索**：与 L-04 同源（`MeCompactHeader.kt:60`/`MeScreen.kt:468-471` `enabled = session == null`）；左栏入口仅账号头 + 四宫格 + 分组行 + 底部登录/退出卡（`MeLandscapePanel.kt:62-82`，底部卡 `:220-233` 已登录只弹退出确认 `SettingsSplitShell.kt:63-72`）；`LoginScreen` 入口为 `LoginScreen.kt`（需检查已登录态内容，未核）。**入口设计问题/已登录无表单**；同时台账说明未登出设备，需授权另测。
- **建议修法**：与 L-04 一起定：选项 A 在已登录账号头/底部卡提供「账号与登录/切换账号」入口到登录页（登录页已登录态需有明确内容或可重新登录/切换账号）；选项 B 维持现状并明确口径「已登录无重新登录表单，需退出后登录」，把退出口径写清。登录表单四方式/极验属未覆盖项，另安排登出态真机验证（需用户授权）；**本次不建议改登录流程实现**，只解决入口可达性/口径。
- **改动范围**：`feature/mine`（`MeCompactHeader.kt`/`MeScreen.kt`/`MeLandscapePanel.kt` 入口或 `LoginScreen`）；不跨模块。
- **需用户拍板？**：是（A 补入口 / B 明确口径；默认建议先 B，登出态验证后按需 A）。
- **验证方式**：真机双机已登录态检查账号头/底部卡/左栏入口落点；登出后另测登录表单与极验（需用户提供登出态或测试账号）；单测：入口回调/门控断言。
- **工作量**：小（入口/口径）；登录表单验证另计；**优先级：待定性**。

### L-27 手机 B站收藏 D1→详情 back 链深度 3 级才回 D0（详情→列表→D1→D0）

- **现象与复现**：手机 B 站收藏 D1→收藏夹详情（列表）→视频详情，系统 back 先后退到列表、D1、才回 D0（比「两级」预期多 1 级）。`b5_phone_back1_list.png`、`b5_phone_back2_d0.png`。
- **根因线索**：`AppNavHost.kt` 路由栈：我的域 D0→`BiliFavoritesRoute`（`MainTabsPager.kt:78` / `MeLandscapePanel.kt:148` 导航）→ 收藏夹点击 `BiliFavoritesScreen.kt` 的 `onFolderClick`（`AppNavHost.kt:302` `navController.navigate(BiliFavDetailRoute(id, title))`）→ 视频点击 `onVideoClick`（`AppNavHost.kt:312,328` `navController.navigate(VideoDetailRoute(bvid))`）= 3 次压栈 `D1→D2→VideoDetail`；而 `openLeftDestinationEmbedded`（`AppNavHost.kt:551-581`）只在「左栏主级替换」时用 `popUpTo` 收敛栈，子级详情走普通 navigate 压栈，故返回需逐级弹出。台账「与两级预期多 1 级」需对照设计蓝图确认期望（若期望详情返回直达 D1，则 D2 应原地替换或返回时 pop 到 D1）。
- **建议修法**：先与用户/设计核定期望返回层级；选项 A（推荐，若目标「视频详情返回回列表 D2」）：保持压栈，明确口径为 3 级（D0→D1→D2→视频详情），并在返回语义说明文档化；选项 B：视频详情由 D2 进入时，D2 用原地替换或在 VideoDetail back 时跳过 D2 回 D1（需改导航回调/参数，影响多入口共享 VideoDetailRoute，风险较大，需统一规则）；选项 C：与 L-25 一起把 D1/D2 统一为嵌入三区替换模型，可能自然消除多余栈层（大改，先讨论）。**默认建议先 A 明确口径，B/C 若要改需设计确认**。
- **改动范围**：A 仅文档/台账；B/C 涉及 `app` 壳（`AppNavHost.kt`/`Routes.kt` 回调）、`feature/favorites`（入口回调）；跨模块。
- **需用户拍板？**：是（A 明确 3 级 / B 跳过 D2 / C 统一嵌入模型；默认建议 A 并复核）。
- **验证方式**：真机双机复现路径记录返回层级并与定稿一致；其他入口（收藏 Tab、我的四宫格、深链）不受影响；路由测试/返回栈单测。
- **工作量**：A 小、B/C 大；**优先级：待核对/用户拍板**。

---

## 四、待裁决 D-01~D-04（需用户拍板）

### D-01 收藏左栏点「B站收藏」跳转：跳「我的」页右栏子页而非右栏切片

- **行为事实**：收藏 Tab 双栏左栏的「B站收藏入口」行 `onBiliClick`（`FavoriteDirectoryPane.kt:252,483-492` / `FavoriteCards.kt` 卡片）回调到 `MainTabsPager.kt:59` `navController.navigate(BiliFavoritesRoute)` → 进入「我的」域 D1 嵌入页（`AppNavHost.kt:293` + `SettingsSplitShellHost`），而不是在收藏 Tab 的右栏内切换切片。
- **可能设计口径**：① 既有快捷跳转：复用「我的」域 B站收藏页（保持单点实现）；② 期望右栏切片：收藏 Tab 内右栏直接展示 B站收藏内容，不跨域切页（避免导航跳变/左栏变化）。
- **建议默认**：选项 A 保留快捷跳转并在文案/文档明确（实现最省、复用现有页）；若产品要一致体验再评估选项 B（需把 B站收藏内容做成可嵌入右栏的切片，跨 feature 复用，工作量大）。
- **需用户拍板？**：是。
- **验证方式**：真机双机收藏左栏点 B站收藏落点符合拍板；返回层级正常。

### D-02 历史日期分组头吸顶：滚动随内容离屏、无吸顶停留（页标题常驻）

- **行为事实**：本地历史 `HistoryGridContent` 用 `LazyVerticalGrid` + 全宽 `GridItemSpan(maxLineSpan)` 的分组头 item（`HistoryScreen.kt:148-168`；`HistoryPolicy.kt:54-57`），未使用 `stickyHeader`（LazyGrid 也暂无直接 stickyHeader API 用法），滚动时分组头随内容离屏；页标题由 `TingBiliTopAppBar` 常驻。双机一致。
- **可能设计口径**：① 接受现状（页标题已常驻提供上下文；LazyGrid 吸顶实现成本/兼容性）；② 需要日期头吸顶（可改用 LazyColumn + stickyHeader 或自定义 overlay sticky）。
- **建议默认**：选项 A 保持现状并明确口径「历史不吸顶，仅页标题常驻」；若必须吸顶另开专项（改列表容器风险）。
- **需用户拍板？**：是。
- **验证方式**：真机双机历史页滚动观察分组头行为符合拍板；不新增性能/滚动异常。

### D-03 平板收藏副标题「0 个收藏夹 · 2 个 BV」与左栏含「我的最爱」不符

- **行为事实**：`FavoritesScreen.kt:76-78`：`manualCount = folders.count { !folder.isDefault }`（排除默认收藏夹「我的最爱」），`bvCount = entries.count { it.bv != null }`；`FavoritesWorkspace.kt:266` `meta = "$manualCount 个收藏夹 · $bvCount 个 BV"`；而左栏目录含「我的最爱」（`FavoriteDirectoryPane.kt:205` 注释：0=我的最爱、之后才是混排条目）。既有文案口径导致 0 个收藏夹（只有默认夹时）与左栏显示「我的最爱」感觉不符。
- **可能设计口径**：① 既有口径「个收藏夹」指用户自建夹（不含系统默认夹「我的最爱」），保留并在文案/说明明确；② 改为包含默认夹（或文案区分「自建夹」）。
- **建议默认**：选项 A 保留计数逻辑但文案改清晰（如「自建收藏夹 0 · 2 个 BV」或「我的最爱 + 0 个收藏夹」），避免数字与左栏理解的歧义；是否改文案/改计数需用户确认。
- **需用户拍板？**：是。
- **验证方式**：单测：`manualCount` 口径断言；真机双机收藏 Tab 有/无自建夹时副标题与左栏一致且不歧义。

### D-04 平板左栏实际 360dp（预估 320dp）；推荐词右栏 880dp 实际单列非双栏；Home 深滚标题平板不收、手机收缩（双机不一致）

- **行为事实**：
  - 左栏宽：`SettingsWorkspace.kt:87-88,139-143` `resolveSettingsLeftWidth`：XL（`widthDp ≥ 1200dp`）→ 360dp，否则 L→320dp；平板 2560×1600（dp 宽度 ≥1200）命中 XL → 实际 360dp，符合代码。
  - 推荐词双栏：`HomeKeywordsScreen.kt:92-102` 走 `resolveHomeKeywordsLayout(containerWidth, allowsTextSplit, compactHeight)`；阈值 `HomeKeywordsLayoutPolicy.kt:10,28` 常规 840dp / 矮窗 760dp → 880dp 应 TwoColumn（若 `allowsTextSplit=true`）；实际单列需复核实测容器宽是否 880（扣内边距/壳 pane 后可能 <840）、fontScale 是否 >1.3 或读到的容器宽不同；线索已给。
  - Home 深滚标题：`feature/home/.../HomeScreen.kt:331` 注释「收缩只在矮窗（CompactHeight）生效，非 Compact 比例恒 0」→ 手机横屏高 <480dp `compactHeight=true` 会收缩，平板高 ≥480dp 不收缩，是既有门控设计，非 bug。
- **可能设计口径**：① 维持现状（XL 左栏 360、推荐词门槛按内容宽、Home 标题收缩仅矮窗）；② 统一口径调整（左栏 320 上限/推荐词内宽重算/Home 标题全尺寸一致收缩）。
- **建议默认**：先复核推荐词容器宽/字号定位单列原因；其余按现有设计口径固化并写入文档（左栏 360dp 是 XL 预期、Home 标题仅在 CompactHeight 收缩是明确设计）；若产品要求双机一致再列后续优化项。
- **需用户拍板？**：是（是否接受现有 XL/矮窗口径，及推荐词单列待复核后决定）。
- **验证方式**：真机平板/手机复核左栏宽 dp、推荐词页容器宽与双栏条件、Home 滚动标题行为；单测补阈值边界断言。

---

## 五、需用户拍板的决策清单汇总

| 编号 | 问题 | 选项 | 推荐 |
|---|---|---|---|
| L-04 | 已登录账号头无点击行为 | A 开放进账号/登录页；B 保持不可点明确口径；C 弹账号操作（切换/退出） | B 先明口径，或 A/C 按需 |
| L-06 | 推荐词未保存返回无确认 | A 加丢弃确认；B 保持现状明确「不保存即丢」 | A |
| L-07 | 坨默认位遮挡右缘 | A 默认位下移；B 加右缘内缩/各页避让；C 保持只明口径；D 各页右缘安全区 | A 或 C |
| L-10 | 其他设置横屏 592dp 未出卡 | 先复核容器宽/字号；按复核修测量链或明确阈值口径 | 先复核 |
| L-14 | 收藏 BV 无确认/取消后退出详情 | A 收藏也确认+取消不退出；B 收藏即时+撤销；C 仅取消不退出 | A 或 C |
| L-15/L-11 | 平板播放器状态栏残留 | A 播放页所有宽屏布局统一沉浸；B 仅矮窗沉浸并明口径 | A（需设计确认） |
| L-16 | 顶栏返回 vs 系统 back 口径 | 统一：顶栏跟随系统 back 层级 / 系统 back 跟随顶栏一步退 | 顶栏跟随系统层级 |
| L-17 | UP 搜索双机形态 | A 搜索展开全尺寸强制单列；B 保持矮窗单列/宽窗双栏 | A |
| L-18 | UP 关搜索不保词 | A 保持现状明口径；B 改保词（需定列表过滤语义） | A |
| L-19 | 评论预览 vs 右栏计数 | A 统一取同一字段口径；B 分别标注 | A（需定权威字段） |
| L-20 | 切排序保留旧线程 | A 切排序关闭右栏；B 保留+占位提示 | A |
| L-22 | UP 分页终点双机不一致 | A 复核后按判定/上限修并统一；B 仅调 PagingConfig；C 判接口差异不改 | 先复核再 A |
| L-23 | 详情返回列表回顶 | 根因修（稳定 NavHost 位置 + 返回不重拉），返回是否刷新另定 | 修根因 |
| L-25 | 独立入口/死分支 | A 保留入口并说明/清冗余；B 开放独立直达；C 删除分支 | A |
| L-26 | 已登录无登录表单入口 | A 加账号/切换账号入口；B 明口径需退出后登录 | B 先明口径 |
| L-27 | 手机收藏 back 深度 3 级 | A 明确 3 级口径；B 跳过 D2 回 D1；C 统一嵌入模型 | A（先复核蓝图预期） |
| D-01 | 收藏左栏 B站收藏跳转我的域 | A 保留快捷跳转；B 做收藏右栏切片 | A |
| D-02 | 历史日期分组头不吸顶 | A 接受现状；B 做吸顶（另开专项） | A |
| D-03 | 收藏副标题计数不含我的最爱 | A 改文案更清晰（保留排除默认夹）；B 计数含默认夹 | A |
| D-04 | 左栏 360dp / 推荐词单列 / Home 标题 | 复核推荐词容器宽；其余接受现有 XL/CompactHeight 口径或后续统一 | 先复核，默认接受现状 |
| L-05 | 平板新建收藏夹 IME 遮钮 | 先复核 IME inset 是否到达；统一浮层高度/避让修法 | 修（不拍板方向） |

---

## 六、未覆盖项与后续建议

（引用 `docs/LANDSCAPE_AUDIT_2026-12-31.md` 台账）
1. **登录表单需登出态**：扫码/短信/密码/Cookie/极验四方式未覆盖，全程未登出未输入；需用户授权登出态或提供未登录设备另测（L-26 后续）。
2. **手机旋转环境说明**：HyperOS（duchamp）`settings put user_rotation` / `cmd window user-rotation lock` / lock+`fixed-to-user-rotation` 均只能短时拉横、系统会重置；测试期采用「每页前台 lock 拉横再测」或物理横屏（非 App 缺陷，不入修）。
3. **其余未覆盖**：重命名收藏夹（入口未见）、未登录门禁、空夹/空态（稍后再看/本地夹空态已测部分除外）、播放中标记条件未触发页、2x 抽查未全量 28 页、平板 UP 分页终点复核（L-22）、平板 2x Rail/首页深滚等只在部分页验证（L-08/L-09/L-10 复核）。
4. **后续建议**：每项修复后按「独立提交 → 定向单测 → gate-verifier → 真机双机回归（android-device-tester）→ 回填台账状态/提交号」闭环；涉及 `data:bilibili`（L-19、L-22 候选）需主智能体授权后再改；涉及设计口径的（L-07/L-15/L-17/L-27/D-01~D-04）先由 ui-design-lead/用户拍板并留痕后再实现；本文件所有建议在用户逐条勾选「审查结论」前不动代码。
