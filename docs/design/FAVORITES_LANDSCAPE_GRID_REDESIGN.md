# 横屏收藏 Tab 网格化与「导航轨恒显」重设计蓝图

> 日期：2026-12-30｜维护：UI Design Lead｜性质：**设计定稿（用户 2026-12-30 已对原 §11 全部问题 Q1–Q11（含 6b/7b）逐项拍板，见 §11 裁决记录；本文件为 compose-ui-dev 实施与真机/审查验收的唯一蓝图依据；本轮仍只改 docs，不改业务代码、不操作真机）**
> 关联：`docs/design/UI_DESIGN_SYSTEM.md`（下称「系统」）、`docs/ADAPTIVE_REFLOW_PLAN.md`（下称 REFLOW，§3 页 3/17/18/21、§9 流水、§10 逐页审计）、`docs/design/LANDSCAPE_MINI_PLAYER_RESEARCH.md`、`docs/design/MINE_LANDSCAPE_SWITCH_REDESIGN.md`
> 基线：2026-12-29 工作区（含横屏「我的」三区、横屏 mini 盘面 E1/v4、`RailDarkToggleLeaf`）

---

## 1. 用户原话与已对齐理解

用户原话（按时间顺序）：

1. 「收藏页面的横屏版本，我觉得应该改一下 UI，就是改成历史那种左右并排两个的。那个收藏夹，第一个、第二个就是我的最爱和 B 站收藏，然后下面就并排显示那些收藏。」
2. 「它首页的收藏。左侧最左侧不是有四个小按钮吗？搜索、收藏、历史和我的。然后点击收藏的时候，横屏模式它就两个并排显示，然后点击那个收藏的 item，右侧就显示这个 item 的详情，比如说收藏夹详情、BV 收藏详情。左侧依然是竖排的那四个小按钮。」
3. 「横屏模式，左右两栏，左栏就只有左边非常竖条的、很小的那一栏，右边一栏就是右栏整个都是内容页。它并排显示，然后你点进去，整个右栏就在横屏模式下显示这个收藏的详情。」
4. 「对，我希望的就是横屏模式下，它反正屏幕比较宽，左侧那四个小按钮就一直显示，它占不了多少空间。然后右侧就是内容页。」

已对齐理解（用户 2026-12-30 已逐项拍板，最终口径以 §11 裁决记录与本节为准；全文不再保留待确认项）：

- **生效窗口档 = Expanded 档（窗口宽 ≥840dp，即 L / H / XL）**：最左 80dp 导航轨（搜索/收藏/历史/我的）**恒显**，仅全屏播放页（`PlayerRoute`）例外，登录页也常显；右侧整个内容区 = 当前页面内容；取消「收藏 Tab 横屏 = 左 300/340dp 收藏目录 + 右收藏夹内容」的 List-Detail。
- **M 档（窗口宽 600–839dp，如平板竖屏 720×1280）不套用本次改动**：保持现状单列卡片列表、压栈二级页仍隐藏导航轨（仅主 Tab 页及「我的」域三区成立时显示，现状不变）。
- 「收藏」Tab（Expanded 档）内容区：**收藏目录卡片网格**（同历史 Tab 的网格口径：H 内容 824→一行两张；L 内容 1200→一行三张、XL 居中封顶 1200；2x 回退单列横卡）；第一行两张卡固定为「我的最爱」「B站收藏」入口，下面自建收藏夹与 BV 条目按现有排序行优先并排。
- 点任意卡片：右侧内容区整块替换为该收藏详情（收藏夹详情走 `FavoriteFolderRoute` 路由压栈 / BV 详情走 `VideoDetailRoute`），导航轨保持；返回回到收藏目录网格。
- 收藏夹详情（Expanded 档）= 单列详情（复用 `FavoriteFolderPane`，H 64dp / L 120dp 头，居中封顶 900dp）；「我的」域 B站收藏 / B站收藏夹详情 / B站历史 / 稍后再看保持现状三区（导轨 + 我的左面板 + 右栏）。
- 竖屏（S / M）现有单列布局与卡片不变；数据层不动。

---

## 2. 现状核实（带文件:行号）

| 项 | 现状事实（基线 2026-12-29） |
|---|---|
| 导航轨显隐 | `app/.../navigation/MainTabsScaffold.kt:110-111` `showSuite = inTabs || mineDomainRail`；`:223` `layoutType = if (showSuite) layoutType else NavigationSuiteType.None`。`mineDomainRail`（`:94-98`）= 我的域 sibling（13 设置路由 + Login + B站收藏/历史/稍后再看/收藏夹详情 BiliFavDetail）+ `resolveSettingsWorkspaceSplit` 成立。**本地 `FavoriteFolderRoute`、`VideoDetailRoute`、评论、UP 主主页等压栈页横屏隐藏导轨、内容占满 904dp**。 |
| 导航形态判定 | `app/.../navigation/WindowLayout.kt:22-25`：Compact(<600) → NavigationBar；**Medium/Expanded(≥600) → NavigationRail(80dp)**。即 M（如 720×1280 平板竖屏）也已是导轨形态，不是底栏。 |
| 收藏 Tab 横屏 | `feature/favorites/.../FavoritesScreen.kt:62-63,148-158`：`resolveFavoritesWorkspaceSplit(window)`（`FavoritesWorkspacePolicy.kt:41-42`：panePolicy≠Single 且 fontScale≤1.3）→ `FavoritesWorkspaceSplit`（`FavoritesWorkspace.kt:47-136`）：左 `FavoriteDirectoryPane` 300/340/360dp + 右 `FavoriteFolderPane`；窄窗/2x 走 `FavoritesSingleList`（`:193-341`）。 |
| 收藏目录行 | `FavoriteDirectoryPane.kt:163-325`：我的最爱（0）/B站收藏入口（1）/混排 entries（+2）；拖拽排序用 `rememberReorderableLazyListState`（LazyColumn）；来源定位下标 `sourceTargetIndex`；`FavoriteSourceBadge` 20dp 圆。 |
| 收藏夹详情 | `FavoriteFolderScreen.kt:81-106`：wide 走 `FavoriteFolderSplitScreen`（`:110-197`，**同样是左目录+右内容 List-Detail**，并带 `FavoritesCatalogTopBar`）；窄窗走 `FavoriteFolderSingleScreen`（`:201-402`，顶栏文件夹名+返回+更多 → 240/200/120dp 横幅 → 全宽播放按钮 → 集列表 → 定位当前，max 720）。 |
| 跨断点自动进详情 | `FavoritesScreen.kt:81-96` + `CollapseAutoOpenEffect.kt:30-67` + `favoriteAutoOpenTarget`（`FavoritesWorkspacePolicy.kt:161-171`）：曾活跃+RESUMED 见过双栏 → 折叠单栏时自动 push `FavoriteFolderRoute`。B站收藏共用 `CollapseAutoOpenEffect`（`BiliFavoritesScreen.kt:204-220`）。 |
| 收藏卡片 | `FavoriteCards.kt`：`FavoriteFolderCard`/`BvFavoriteCard`/`BiliEntryCard`（136dp 16:9 封面 + 2 行标题 + meta + 右侧箭头；`surfaceContainerLow` 圆角 20dp）；`FavoriteTypeTag` 中性胶囊；`FavoriteCover` 16:9 占位/网络图。 |
| 收藏顶栏 | `FavoritesWorkspace.kt:252-307` `FavoritesCatalogTopBar`：标题「收藏」+ 副标题/紧凑 meta「N 个收藏夹 · N 个 BV」+ 更多（新建收藏夹 / 排序收藏）或排序模式「完成」；`compactScrollAway=false`。 |
| 历史网格（参照） | `feature/history/.../HistoryScreen.kt:127-222`：`BoxWithConstraints` → `resolveAdaptiveGridColumns(maxWidth, fontScale)`（`core/ui/.../AdaptiveCardGrid.kt:47-61`：minCell 340 + 间距 12，封顶 3 列；fontScale>1.3 回退 1 列）→ `resolveHistoryCardStyle(columns, compactHeight)`（`HistoryPolicy.kt:21-29`：1 列=Row 横卡；多列且矮窗=CompactGrid 紧凑横卡 104×58；多列高窗=Grid 纵向卡 16:9）→ `LazyVerticalGrid`，单列居中 720 / 多列居中封顶 1200，间距 12，左右 padding 16。 |
| 列数测算（同口径） | 按**内容容器宽**（壳层已扣导轨 80dp 后实测，`WindowLayoutPolicy.kt:35`）：S 407 → ((407+12)/352)=1 列；M 720 窗−80=640 → 1 列；**H 904 窗−80=824 → 2 列（格宽 (824-32-12)/2≈390dp）**；L 1280 窗−80=1200 → 3 列（格宽≈384dp）；XL 1600 → 封顶 3 列。2x（>1.3）一律 1 列。 |
| 横屏 mini 与明暗钮 | `MainTabsScaffold.kt:132-150,239-281`：轨形态右缘 76dp 盘面（`LandscapeMiniBlob.kt`，默认停 65% 高、沿边纵拖吸附、切页自动收坨），轨形态 `MiniPlayerClearance=0.dp`；轨底明暗钮 `RailDarkToggleLeaf` 在 `showSuite && layoutType==Rail` 时显示（`:271-281`）。 |
| 我的域三区 | `SettingsSplitPolicy.kt:18-42,65-107` + `SettingsSplitShell` / `AppNavHost.kt:460-484`：13 设置路由 + Login + B站收藏/历史/稍后再看/B站收藏夹详情 在宽窗 = 导轨 + 我的左面板（232/320/360dp）+ 右 pane；`BiliFavoritesScreen.kt:196-197` 嵌入态强制单列清单（不自建 List-Detail）；本地 `FavoriteFolderRoute` 不在我的域。 |
| 详情页横屏宽度 | `DetailScreen`（视频详情）横屏自有双栏（`DetailLayoutPolicy`，`alwaysSplit` 按宽）：当前 904 宽量得 42%/58%（约 380/524dp）；若套用导轨恒显，实测内容宽变 824 → 约 346/478dp，仍满足两栏最小宽（≥640dp）。 |

---

## 3. 设计目标与总原则

1. **信息架构改回「一主内容区 + 导轨」**：Expanded 档（窗口宽 ≥840dp，L/H/XL）收藏 Tab 不再有内部左右双栏；详情是内容区的一次整块替换（路由复用），返回整块退回网格。
2. **与历史网格同一套网格语言**：列数/间距/居中封顶/卡片底座/封面/字阶/角标/进度条全部复用 `resolveAdaptiveGridColumns` + 历史卡片规格（`core/ui` Token），不造第二套视觉。
3. **纯窗口/容器尺寸判定**：沿用 `LocalWindowLayout` + `BoxWithConstraints`（不读方向/设备）；「本次改动生效」单点判据为**窗口宽度尺寸类 `Expanded`（≥840dp）**（`AppWindowLayout.widthClass == WindowWidthClass.Expanded`，非方向/设备、也非实测内容宽）；导航轨形态由 `NavigationSuiteType.NavigationRail` 派生（Expanded 必为轨形态）。
4. **S / M 零改动**：S（Compact，底栏）与 M（Medium 600–839：「我的」域三区/单列卡片列表维持现状、压栈二级页仍隐藏导航轨）不套用本次设计；Expanded 2x 大字体回退单列横卡；数据层、播放语义、文案不变（除排序模式沿用现有「完成」等外不新增文案）。
5. **可审查**：每项决策均有用户裁决（§11 定稿记录）与替代方案；实现偏离须回设计留痕。

---

## 4. 蓝图 A：横屏收藏 Tab 网格页（`FavoritesRoute`，**仅 Expanded 档**）

> **适用窗口**：`window.widthClass == WindowWidthClass.Expanded`（窗口宽 ≥840dp，覆盖 H 904×407 / L 1280×800 / XL）。S（<600）与 M（600–839）保持现行单列列表与既有导航行为（见 §4.2 表末行与 §11 Q10）。

### 4.1 页面结构

```
┌──────────┬───────────────────────────────────────────────────────────┐
│ 搜索     │ 顶栏 40dp(H) / 64dp(L)：收藏 · N个收藏夹·N个BV   [更多 ⋮]  │
│ 收藏 ●   ├───────────────────────────────────────────────────────────┤
│ 历史     │  [ 我的最爱        ][ B站收藏          ]  ← 第一行固定两卡 │
│ 我的     │  [ 收藏夹A         ][ 收藏夹B          ]                  │
│          │  [ BV收藏1         ][ 收藏夹C          ]  ← 行优先两列     │
│          │  … 纵向滚动（右侧 76dp 盘面浮动，不占位）                 │
│ (明暗钮) │                                                           │
└──────────┴───────────────────────────────────────────────────────────┘
  80dp 轨                     内容区 = 实测容器宽（904 窗 → 824dp）
```

- 导航轨 80dp 由 `NavigationSuiteScaffold` 提供（`MainTabsScaffold`，Expanded 档恒显，详见 §6），选中「收藏」高亮。
- 内容区沿用 `TingBiliScaffold` + `FavoritesCatalogTopBar`（标题/计数 meta/更多不变；H 40dp 常驻、L 64dp 常驻），下方为收藏目录网格。
- 网格：`LazyVerticalGrid(GridCells.Fixed(columns))`，`columns = resolveAdaptiveGridColumns(widthDp = maxWidth, fontScale)`（复用现有纯函数）；`contentPadding = start/end 16dp, top 8dp, bottom 12dp + MiniPlayerClearance`（轨形态 clearance=0）；`vertical/horizontalArrangement = spacedBy(12dp)`；`centeredContentWidth(gridMaxWidth)`，`gridMaxWidth = if (columns <= 1) 720dp else 1200dp`（单列 720 居中，多列封顶 1200 居中，XL 不无限拉长）。
- 默认网格常驻 `rememberLazyGridState()`（saveable），转屏/跨断点后按同一 item 下标恢复滚动（§7）。
- 排序顺序：item 下标 0 = 我的最爱、1 = B站收藏、2..n = 现有混排 entries 顺序（与窄窗列表一致，行优先：第 3 项在第二行左、第 4 项第二行右，第 5 项第三行左，依此类推；L 3 列时每行 3 张同样行优先线性下标）。

### 4.2 列数与卡片形态（对齐历史口径，**用户裁决 Q5/Q10/Q11**）

| 窗口/容器条件 | 列数 | 卡片形态 | 说明 |
|---|---|---|---|
| **H（Expanded + heightCompact**；904 窗内容 824） | **2** | `CompactGrid` 横向紧凑卡（封面 104×58 + 两行标题 + 一行信息 + 进度条） | 同 `HistoryCompactGridCard`；首屏 327dp 内容高可见约 2.5–3 行（裁决 Q5/Q7） |
| **L（Expanded + 非矮窗**；1280 窗内容 1200） | **3**（封顶 3） | `Grid` 纵向卡（16:9 封面 + 2 行标题 + 信息 + 进度条） | 同 `HistoryGridCard`（裁决 Q5/Q7） |
| **XL（Expanded**；内容 ≥1200） | **3** | 同上，整体 1200 居中 | 不增列、不无限拉长（裁决 Q5） |
| **Expanded 且 fontScale>1.3（2x）** | **1** | `Row`（复用现有 `FavoriteFolderCard` / `BvFavoriteCard` / `BiliEntryCard`，max 720 居中） | 回退单列横卡（同历史口径；裁决 Q11）；仍居中 720、轨仍恒显 |
| **S（Compact <600）与 M（Medium 600–839）** | — | **不套用本设计**：保持现行单列卡片列表与既有导航（M 二级页仍隐藏导轨） | 裁决 Q10；M 内容 640 单列现状。为保 S↔H↔L 旋转滚动连续，正常模式内部可统一用 `LazyVerticalGrid`（S/M 恒 1 列、Row 卡片、max 720 居中，视觉/交互与现状单列逐一一致，**不启用多列网格**）；排序模式 S/M 仍为现行单列拖拽列表 |

> 列数口径：`resolveAdaptiveGridColumns(824)=2`、`(1200)=3`（minCell 340 + spacing 12，边界 692/1044）；fontScale>1.3 回退 1 列。
> 窗口判定单点：仅 `window.widthClass == Expanded` 进入本设计（含 H/L/XL 与 Expanded 2x）；`M` 的 `showSuite` 仍用现行 `inTabs || mineDomainRail`（§6.1）。

### 4.3 卡片 anatomy（Token 化，全部走系统 §2/§3/§4/§5）

**统一底座**：`Card(surfaceContainerLow, TingBiliShapes.large 16dp, elevation TingBiliElevation.card 1dp)`，无外边框（与历史/视频卡一致）；选中/当前播放不用外边框（网格无选中态，见下）。

| 卡类型 | CompactGrid（H，横卡） | Grid（L/XL，竖卡） |
|---|---|---|
| **我的最爱**（固定第 1 张） | 左 104×58 16:9 `FavoriteCover`（无封面 `Favorite` 心形图标 18dp）+ 右列：标题 `titleMedium` SemiBold 2 行 + `FavoriteTypeTag("收藏夹")`（与标题同行右端）；信息行 `bodySmall onSurfaceVariant`：「N 集 · 上次听到 12:34」或「N 集 · 日期」（无内容「暂无内容」）；有上次位置时下方 4dp 进度条（主色/轨 `outlineVariant`，同历史 `HistoryProgressBar`） | 顶部 16:9 全宽封面（`FavoriteCover`，Card 裁圆角）+ 12dp 内边距文本区（标题/标签/信息/进度条同左） |
| **B站收藏**（固定第 2 张） | 左 104×58 16:9 圆角底块 `primaryContainer`（居中 `Star` 图标 24dp `onPrimaryContainer`）+ 右列：标题「B站收藏」`titleMedium` SemiBold 2 行 + 信息 `bodySmall onSurfaceVariant`「稍后再看 · 收藏夹」/「登录后查看 B站收藏」+ 右端 `KeyboardArrowRight` 20dp `onSurfaceVariant`（裁决 Q7b：主题色圆角底块 + 星标） | 顶部 16:9 `primaryContainer` 圆角底块（居中 `Star` 48dp `onPrimaryContainer`）+ 文本区标题/信息同上；不另放右箭头（星标底块 + 标题表达入口） |
| **收藏夹**（自建） | 封面/标题/类型标签同上（类型标签「收藏夹」）；信息行：有上次位置→主色 `bodySmall`「上次听到 xx」+ 4dp 细条；无→「N 集 · 日期」；无内容→「暂无内容」。当前播放来源 → 封面左下叠 `TingBiliPlayingChip`（见下） | 同左纵向排布 |
| **BV 收藏** | 封面（`FavoriteCover`，无则 `Album` 图标）+ 标题 `titleMedium` SemiBold 2 行 + `FavoriteTypeTag("BV")`；信息行「作者 · N P」或「收藏于 日期」（优先作者 · N P，与窄卡一致）；长按 = 「取消收藏」确认弹层（`combinedClickable`，同现行） | 同左纵向排布 |

统一规则：

- **当前播放来源标记**：该收藏夹/BV 正是当前播放队列来源时，封面左下叠 `TingBiliPlayingChip`（播放中/暂停，现有组件，3dp 内边距）；不另给整卡加高亮底（裁决 Q8）。同时保留现有 `sourceFolderId/sourceBvid/isPlaying` 数据口径。
- **无选中态（裁决 Q8）**：网格项点击即进详情，不设「上次点开」高亮/选中边框；仅保留当前播放来源角标 + 定位当前按钮。
- **来源标签 `FavoriteTypeTag`**：`labelSmall`、中性 `surfaceContainerHighest` 胶囊，不变（不抢强调色）。
- **计数/文案**：全部沿用现有字符串（「暂无内容」「N 集 · …」「收藏于 …」「稍后再看 · 收藏夹」「登录后查看 B站收藏」等），不新增文案（「完成」沿用排序模式现有）。
- **点击/长按/无障碍**：整卡可点（`Card(onClick)` / `combinedClickable`）；TalkBack 语义：收藏夹/BV 卡带类型与数量信息（文字本身已可读）；非排序模式下长按 BV 的「取消收藏」语义保留（`onLongClickLabel`）。
- **排序模式卡片（裁决 Q6/6b）**：网格列数/卡片形态不变；每张**可排序**条目（下标 ≥2）卡片上显示 48dp 拖拽把手（`FavoriteDragHandle`：H 横卡位于右端/信息行尾，L 竖卡叠于封面右上角 48dp 热区），**整卡长按或按住把手均可起拖**；单击不触发进详情、长按不弹取消收藏；「我的最爱」「B站收藏」两张固定卡不显示把手、不可拖、不可被拖过（详见 §4.5）。TalkBack 保留现有 `CustomAccessibilityAction("上移"/"下移")`。
- **可滚动与高频进度**：卡片不订阅播放进度流；`FavoriteFolderPane` 内 `FavoriteTrackRow` 保持叶子订阅。

### 4.4 顶栏与动作

- 顶栏沿用 `FavoritesCatalogTopBar`：标题「收藏」；`compactMeta/subtitle` = 「N 个收藏夹 · N 个 BV」；更多菜单「新建收藏夹」「排序收藏（entries≥2 才可用）」；排序模式右侧「完成」。
- 新建收藏夹：居中弹层 `CreateFolderDialog`（`TingBiliCenteredDialog`，宽 ≤560dp），横屏 IME 弹出时输入框与按钮可见（`imePadding` 沿用）。
- 不新增悬浮 FAB 或“新建”占位卡（保持现有更多菜单入口；节省网格空间）。

### 4.5 排序模式（**用户裁决 Q6：网格内直接拖拽**；Q6b：前两卡固定不可拖）

**生效范围**：Expanded 档的网格页（H 2 列 / L·XL 3 列 / Expanded 2x 回退 1 列）；S/M 维持现行单列排序列表不变（Q10）。

- **入口**：顶栏更多 →「排序收藏」（`entries.size >= 2` 才可用，沿用现状）→ 顶栏右侧变「完成」（`TextButton`，沿用现状），内容区**保持网格（不切换单列）**；退出排序后留在网格、滚动位按 `LazyGridState` 保持。
- **排序对象与线性顺序**：只有 `entries`（下标 ≥2 的收藏夹/BV 混排项）可排序，顺序沿用现有 `entries` 行优先线性下标（2 列网格：第二行左=第 1 个条目、右=第 2 个；3 列同理每行 3 个）；拖拽跨行/跨列移动时按行优先线性位置换算到 `entries` 的 from/to，沿用 `vm.onDragMove(fromEntry.entryKey, toEntry.entryKey)`（移动即落库，同现行语义），松手 `vm.finishDrag()`。
- **固定项（裁决 Q6b）**：item 下标 0「我的最爱」、1「B站收藏」占网格第一行（H 2 列正好一行；L 3 列第一行前两格固定、第三格起为可排序条目），**`enabled=false`：不显示拖拽把手、不可起拖、不可作为落点被交换**（拖到第一行附近时落点钳制到第一个可排序位置，front 两卡顺序不变）。TalkBack 仍为固定项无「上移/下移」动作。
- **起拖方式（两/三列网格长按拖拽）**：每张可排序卡片显示 48dp 拖拽把手（`FavoriteDragHandle`，图标 `DragHandle`）；**长按整卡**（约 400ms 系统长按）或**按住把手**均可起拖（两者同一 `ReorderableItem` 作用域，`onDragStarted/onDragStopped` 走既有触感反馈 `GestureThresholdActivate`/`GestureEnd`）；排序模式下单击卡片不触发进详情/长按不触发取消收藏；拖拽跟手、被拖卡抬升（elevation `TingBiliElevation.raised` 或 2dp 轻阴影/缩放 1.03 二选一须 Token 化，实施取轻抬升即可）；松手后位置按线性顺序写回 `entries`，网格重排。
- **自动滚动**：拖到网格上下边缘触发纵向自动滚动，`scrollThresholdPadding` 底部沿用 `12dp + MiniPlayerClearance`（同现行 `FavoritesScreen.kt:229`）；H 内容高约 327dp，需保证跨行拖到屏幕外可滚。
- **实现技术核查（已核实，2026-12-30 开发确认）**：`reorderable 3.1.0` **支持 LazyGrid 网格拖拽**（`rememberReorderableLazyGridState` + `LazyGridItemScope.ReorderableItem`）；实现按此接入网格排序状态，替代原 LazyColumn 的 `rememberReorderableLazyListState`/`ReorderableItem` 用法；前两卡固定（无把手/不可起拖/不可作落点）需在网格拖拽状态/落点侧保持（`enabled=false`/落点钳制到下标 ≥2），按 §9 真机验收确认拖拽跨行与固定项行为。
- **可访问性**：保留 `CustomAccessibilityAction("上移"/"下移")`（在 `entries` 线性顺序中 `vm.moveEntry(entryKey, ±1)`）；拖拽把手 `clearAndSetSemantics {}`（同现行）；排序模式入口/退出通过顶栏按钮可达；TalkBack 用户不依赖长按拖拽即可完成排序。

### 4.6 定位当前（来源项）

- `sourceTargetIndex` 口径改为网格 item 下标：0=我的最爱、1=B站收藏、`entries.indexOf…+2`。
- 用 `derivedStateOf` 检查该下标项是否完整可见（`LazyGridState.layoutInfo.visibleItemsInfo` 的 `index` 与 `IntOffset.y`，同 `BiliVideoCardGrid.kt:142-155`）；不可见且非排序模式时显示 `TingBiliLocateCurrentButtonOverlay`，`contentMaxWidth = gridMaxWidth`，点击 `LazyGridState.scrollToItemCentered(index)`（`core/ui/LazyScrollExt.kt:23` 已有）。
- 位置：右下角，轨形态 clearance=0 → 距底 12dp；不与右缘 mini 盘面争位（盘面默认 65% 高，FAB 在底部；按 Q9 裁决不改）。

### 4.7 空态 / 加载 / 错误

- 加载（`!loaded`）：内容区居中 `CircularProgressIndicator`（导轨保留，顶栏保留），同现状。
- **空目录**（`entries.isEmpty()`）：第一行仍显示「我的最爱」「B站收藏」两卡；其下插入 `GridItemSpan(maxLineSpan)` 的全宽提示项「还没有收藏夹或 BV 收藏，点右上角新建收藏夹」（`bodyMedium onSurfaceVariant`，居中或左对齐 16dp 内边距），与窄窗文案一致。
- 「我的最爱」尚未初始化（`defaultFolder == null`）：保留占位文字「我的最爱初始化中」（`EmptyHint` 样式），不请求额外接口。
- 错误：沿用 `FavoritesViewModel.message` → 全局 Snackbar（`TingBiliMessageBus`）；不新增错误页。

### 4.8 横屏空间与系统元素

- **mini 贴边盘面（裁决 Q9）**：轨形态 `LandscapeMiniPlayer` 覆盖在内容区右缘（默认 65% 高、76dp 盘面），不占网格网格宽度；网格滚动可直达盘面下方（`MiniPlayerClearance=0`）；**接受现状遮挡**：盘面浮在右列卡片右缘之上，用户沿边纵向拖动避开，不为网格另留右侧避让空间。
- **顶栏与高度预算（H 904×407）**：总高 407 → 顶栏 40（`compactScrollPinned`）→ 内容 367；网格 top padding 8 + 一行紧凑卡（约 82–92dp 含 12dp 间距）→ 首屏可见完整第一行（我的最爱/B站收藏）+ 约 2.5 行。Expanded 2x 字体（裁决 Q11）：1 列 Row 卡（高度自然增长），仍可滚。
- **cutout/inset**：导航轨与内容区右侧/底部安全区由壳层（`NavigationSuiteScaffold` + `shellInsets`）统一消费；`NavigationRail` 自身避让起始侧 cutout（rot1 左、rot3 右）；内容网格仅用 `contentPadding`。不新增 insets 逻辑。
- **明暗钮**：沿用 `RailDarkToggleLeaf`（轨底 48dp 热区、仅轨形态 + `showSuite` 渲染、矮窗门控 `shouldShowRailDarkToggle`）。导航轨恒显后，收藏网格与详情页均显示；全屏播放页不显示（轨隐藏）。
- **XL**：网格内容 1200dp 居中；顶栏保持全宽（现有 `TingBiliTopAppBar` 行为），或可选与网格同宽（不强制，保持与历史/首页一致的全宽顶栏）。

---

## 5. 蓝图 B：详情在右侧内容区的呈现

### 5.1 收藏夹详情（`FavoriteFolderRoute(folderId)`）

**目标（裁决 Q3/Q4）**：Expanded 档（窗口宽 ≥840dp）下不再自建「左目录 + 右内容」List-Detail，改为**单列详情内容**铺在内容区（导轨左侧恒显）；点收藏网格卡片经 `FavoriteFolderRoute` 压栈进入（Q3），返回整块退回网格。

| 档位 | 布局 |
|---|---|
| S/M | 不变（现行 `FavoriteFolderSingleScreen`：顶栏文件夹名+返回+更多 → 横幅 240/200 → 全宽播放按钮 → 集列表 → 定位当前）。M 档 `resolveFavoritesWorkspaceSplit` 本就为 false（单列），本页 M 无改动、二级页仍隐藏轨（Q10） |
| H（Expanded + heightCompact；904×407，内容 824×367） | 顶栏 40dp（返回 + 文件夹名 + 更多[非默认]）；内容复用 `FavoriteFolderPane(compact = true)`：紧凑 header 64dp（72×40 封面 + 名称 + `N 集 · 日期` + 播放圆钮 48dp + 更多）→ 集列表行高 ~52dp（`FavoriteTrackRow`）→ 定位当前（右下，`MiniPlayerClearance + 12dp`）；内容居中封顶 900dp（H 下即铺满 824） |
| L/XL（Expanded + 非矮窗；≥1200 内容） | 顶栏 64dp（返回 + 文件夹名 + 更多[非默认]）；内容复用 `FavoriteFolderPane(compact = false)`（120dp 渐变 header + 封面 + 名称 + 集数 + 全宽播放按钮 + 更多）→ 集列表 → 定位当前；整体内容居中封顶 900dp（`FAVORITES_DETAIL_MAX_WIDTH`），XL 两侧留白 |
| Expanded 且 2x（>1.3x） | 单列详情保持（按现行单屏详情口径：max 720 居中、横幅 120dp）；导航轨仍恒显（轨不受字号门控，§6.1） |

- 弹层：重命名/删除/移除单集沿用 `FavoriteFolderDialogs`（居中 ≤560dp，取消无副作用）。
- 删除当前夹：无默认夹或删除的是默认夹 → `onBack()` 回上一层（网格）；删除自建夹 → 回默认夹或回网格（沿用既有删除回退逻辑改挂在详情页）。
- 空夹：`FavoriteFolderEmptyState`（文案不变）。
- 定位当前：沿用 `FavoriteFolderPane` 内判定（滚动过 header 且当前集不在屏内）。
- 复用组件：`FavoriteFolderPane` 已具备 L/H 两套 header 与列表/定位/空态；需把「页级顶栏」从旧 `FavoritesCatalogTopBar` 改为详情顶栏（返回+文件夹名+更多），并把 pane 内「更多」菜单与顶栏菜单二选一（建议只保留 pane header 内「更多」，顶栏仅返回+标题，避免两处重命名/删除入口；窄屏保持原顶栏更多）。窄屏与宽屏**入口合流**为一个详情 composable，避免两套逻辑漂移。
- 收藏夹 `onBiliClick/onBvClick`：单列详情不再有目录，不再需要（保留路由签名/参数不影响外部）。

### 5.2 BV 收藏详情（`VideoDetailRoute(bvid)`）

- 点 BV 收藏卡沿现有 `onBvClick` → `navigate(VideoDetailRoute(bvid))`；Expanded 档导轨恒显后，`DetailScreen` 在内容区（824×367）继续使用其既有 H 双栏（左 42% ≈ 346dp 信息 + 右 58% ≈ 478dp 分P/相关，`alwaysSplit` 按宽），**不改详情页结构**；检验 824 宽下左栏主按钮首屏可见、右栏不被盘面遮挡（沿用现有 §3 页 28 验收条目，测量容器宽由 904→824）。
- 返回：顶栏返回/predictive 返回 `popBackStack` → 回到收藏网格（滚动位置由网格 saveable 恢复）。
- 从 BV 详情再进评论、UP 主主页等：同样保留导轨（§6 总规则），返回逐层退回详情 → 网格。

### 5.3 B站收藏入口（`BiliFavoritesRoute`）与 B站收藏夹详情（`BiliFavDetailRoute`）

- **裁决 Q2：保持现状三区不变**：这两页与 B站历史、稍后再看同属「我的」域，Expanded 档为「导轨 + 我的左面板 + 右栏内容」（`SettingsSplitShell`；`BiliFavoritesScreen` 嵌入态强制单列清单）；不改网格、不改左面板、不改路由。
- 结果说明：从收藏网格点「B站收藏」卡会进入「导轨 + 我的左面板 + 右栏 B站收藏列表」（左面板出现），此为用户已拍板接受的行为（Q2）。
- 本轮**不修改** B站相关列表与数据。

### 5.4 返回行为与选中态

- `FavoriteFolderRoute` / `VideoDetailRoute`：顶栏返回箭头 + 系统返回 + 预测性返回均 `popBackStack` → 回 `MainTabsRoute`（收藏页网格）；网格 `LazyGridState` 通过 back stack entry 的 saveable 恢复滚动。
- 导轨页签点击（见 §6.2）：从详情点「收藏」→ 先 `popBackStack(MainTabsRoute, inclusive=false)` 回收藏网格（若已在网格选中则不重复滚动）；从详情点其他页签 → pop 到 MainTabs 并 `scrollToPage`。
- 网格不保留「上次点开」选中态；保留「当前播放来源」标记（§4.3）。当前播放某收藏夹时，该卡封面显示播放/暂停 chip；未在可见区时「定位当前」按钮出现。

---

## 6. 蓝图 C：横屏导航轨恒显规则裁决

### 6.1 规则定义（单点；用户裁决 Q1/Q10/Q11）

- **生效档判定（单点）**：只看窗口宽度尺寸类 `window.widthClass == WindowWidthClass.Expanded`（窗口宽 ≥840dp，即 L/H/XL；`AppWindowLayout` 既有字段，不读方向/设备，也不看实测内容宽）。Expanded 档必为 `NavigationSuiteType.NavigationRail`（`navigationSuiteType()`），因此「Expanded 档」即「宽窗/横屏轨形态」。
- **显隐判定（定稿总则）**：**Expanded 档所有页面恒显**，唯一例外是全屏播放页：
  `railPinned = window.widthClass == Expanded && destination !is PlayerRoute`
  `showSuite = inTabs || mineDomainRail || railPinned`
  - **M 档（Medium 600–839）与 S 档（Compact <600）不套用**：继续用现行 `showSuite = inTabs || mineDomainRail`（主 Tab 页显示轨/底栏；M 的压栈二级页仍隐藏轨，如 `FavoriteFolderRoute`/`VideoDetailRoute`/`BiliFavoritesRoute` 在 M 隐藏；我的域三区仍按 `resolveSettingsWorkspaceSplit` 成立才显示）。
  - **字号门控不适用于导航轨**：Expanded 档即使 `fontScale > 1.3`（2x，panePolicy 回退 Single、我的域左面板不显示、收藏网格回退 1 列）轨仍恒显；`allowsTextSplit` 只管文本双栏/网格列数，不管导航轨。
  - **登录页也常显**（Q1）：Expanded 档登录页（含从播放页进入的 `LoginRoute`）同样显示导航轨；`PlayerRoute` 是唯一不显轨的页面。
- **选中高亮**：`mineDomainRail`（我的域宽度三区成立时的域内路由）→「我的」恒亮（现行）；其余按 `pagerState.currentPage` 对应页签高亮（`Home=搜索 / 1=收藏 / 2=历史 / 3=我的`）——即详情页高亮「来源页签」（从收藏进收藏夹详情→收藏亮；从首页进视频详情→搜索亮）。M 档沿用现行选中逻辑。
- **点击页签**：
  - `mineDomainRail && page == 3`：自指无反应（沿用 Q8）；
  - 其他 `!inTabs`：先 `popBackStack(MainTabsRoute, inclusive=false)` 回主容器，再 `scrollToPage(page)`；
  - `MainTabsRoute` 不在栈中（冷启深链直达详情）：`navigate(MainTabsRoute) { popUpTo(0) }` 后 `scrollToPage(page)`（实现需防重复入栈）；
  - 已在 `inTabs`：沿现有 `onTabClick`（首页双击回顶等不变）。
- **返回键**：详情页 popBackStack 回上一层（不额外处理）；在 `MainTabsRoute` 维持现行行为（退后台/切页签逻辑不变）；我的域维持既有 D2→D1→D0 逐层退（不改）。

### 6.2 覆盖范围与例外名单（裁决定稿）

| 路由 / 窗口档 | Expanded（窗口宽 ≥840）轨显隐 | 选中页签 | 备注 |
|---|---|---|---|
| MainTabsRoute（4 Tab 页） | 显 | 当前 pager 页 | 不变（S/M 亦为现行行为） |
| 13 个设置路由 + Login + B站三列表/详情（我的域 sibling） | 显 | 我的 | 三区壳不变（Q2） |
| `FavoriteFolderRoute`（收藏夹详情） | **新增显**（原隐藏） | 来源页签（通常收藏/历史） | 内容区改单列详情（§5.1）；M 仍隐藏 |
| `VideoDetailRoute` | **新增显** | 来源页签 | 内容区继续双栏（§5.2）；M 仍隐藏 |
| `VideoCommentsRoute` / `VideoCommentRepliesRoute` | **新增显** | 来源页签 | 各自双栏/单栏按容器重排（实测内容宽变 824 仍满足 List-Detail） |
| `UpSpaceRoute`（UP 主主页） | **新增显** | 来源页签 | 自身分栏按实测 824 重排（H 左 260/右 ~560 仍成立） |
| `LoginRoute`（含从 PlayerRoute 进入） | **显**（Q1 明确登录页也常显） | 来源页签 / 我的（我的域内） | 登录页按 824 内容宽自适应；我的域嵌入分支不变 |
| `PlayerRoute`（全屏播放页） | **不显（唯一例外，Q1）** | — | 沉浸隐藏状态栏；H media console 按 904 保留；轨底明暗钮不渲染 |
| 深链冷启直达任意二级路由（Expanded） | 显；点页签按 §6.1 兜底入 MainTabs | 默认 pager 页 | 栈底无 MainTabs 时兜底 |
| **M（Medium 600–839）/ S（Compact <600）任何路由** | **不套用本次改动**：`showSuite = inTabs || mineDomainRail` 现状（M 压栈二级页隐藏轨；我的域按现有 split 判据） | 现行逻辑 | 裁决 Q10；M 保持单列列表/现状 |

> 说明：上述「新增显」仅指 Expanded 档；理由（Q1 拍板）：与「我的」域三区已建立的「宽窗保留四签」体验一致，避免不同二级页轨忽隐忽现导致内容宽度跳变（904↔824）与状态/过渡抖动。

### 6.3 与「我的」域三区的关系与一致性

- 我的域三区 = 轨 + 左面板 + 右内容（Q2 保持现状）；收藏网格/详情 = 轨 + 内容区。二者共享同一条轨（`MainTabsScaffold` 唯一实例）、同一宽 80dp、同一选中样式与明暗钮落位。
- 从我的域（轨 + 左面板 + 右栏）点「收藏」页签：先 pop 回 MainTabs 再切到收藏页 → 壳隐藏（`shellSelection=Hidden`）、轨保留（Expanded 档）、内容区变为收藏网格（现有 #16 规则）。
- 从收藏详情点「我的」页签：pop 回 MainTabs 切到「我的」页 → 壳出现三区。跨域换父一次组合（已接受口径）。
- `mineDomainRail` 判定不变（仍按 `SettingsSplitPolicy` + `resolveSettingsWorkspaceSplit`，负责选中高亮/三区成立）；`railPinned` 只负责「Expanded 档非播放页都保留轨」。M 档 `railPinned` 恒假，`showSuite` 与现状逐字一致。

### 6.4 明暗钮 / inset / cutout / mini / 宽度变化

- **明暗钮**：`RailDarkToggleLeaf` 条件 `showSuite && layoutType == NavigationRail` 自然覆盖新页面；`shouldShowRailDarkToggle(height, fontScale)` 门控不变（407dp 显示、383dp 隐藏、矮分屏隐藏）。竖屏头钮不变（双落位同源偏好）。
- **inset/cutout**：壳层 `NavigationSuiteScaffold` 消费轨自身与起始侧 cutout；内容 Box 继续 `shellInsets = systemBars ∪ displayCutout (Horizontal+Bottom)`；页面不再各自处理横向安全区。轨恒显后内容区左缘永远从轨右缘开始，`displayCutout` 起始侧由轨避让（rot1 左挖孔）——需真机 rot1/rot3 验四签与内容不遮。
- **mini 贴边盘面**：`showMiniPlayer` 谓词不变（`onPlayerOrLogin`/`playerBelowTop`）；盘面渲染在内容 Box 内（轨右），不覆盖轨；切 destination/页签自动收坨（现有 `LaunchedEffect(destination,currentPage)`）；轨形态 `MiniPlayerClearance=0` 不变。
- **内容实测宽变化（仅 Expanded 档）**：以前隐藏轨的页面（Detail/FavoriteFolder/Comments/Space 等）在 Expanded 横屏内容宽从 904 → **824**（H）/ 1280→**1200**（L）；M 档不变（仍全幅、无轨）。`MainActivity` 的 `contentSizePx` 上报 → `LocalWindowLayout.widthDp/panePolicy` 自动按 824 重算；`resolvePanePolicy(824,367)` 仍为 `CompactSplit`；需逐个相关页确认其双栏/最小宽策略在 824 下仍成立（Detail 42/58、Comments 340/484、Space 260/560 均成立）。
- **进入/退出动画**：导航轨不再随压栈消失/出现，页面转场（SharedAxisX）发生在内容区内部（轨静止）；收藏网格→详情→返回均为内容区内部路由转场，观感与「我的」壳内切换一致。

---

## 7. 状态保持、跨断点 / 转屏、导航与路由影响

### 7.1 状态与转屏

- **收藏网格滚动**：`rememberLazyGridState()`（saveable）挂在 `FavoritesScreen` 根；S↔H↔L 旋转列数变化后保持首个可见 item 下标（LazyGrid 按 index 恢复）。若实现为「单列留 LazyColumn、多列用 LazyVerticalGrid」，S↔H 切换会丢滚动位——**要求正常模式统一用 LazyGrid**（S/M 与 Expanded 2x 均 1 列也用 `LazyVerticalGrid`，视觉与现行单列卡片一致；Caveat：仅承载容器统一，不改变 S/M 单列外观与交互，不属 Q10 的「套用多列网格/轨恒显」）。
- **收藏详情滚动**：`FavoriteFolderPane` 的 `LazyColumn` 使用 `rememberLazyListState`（saveable），旋转/返回后保持。
- **排序模式**：`FavoritesViewModel.sortMode` 已在 VM，旋转保持；Expanded 网格内拖拽中旋转按现行重排后重新组合（排序模式保持、网格状态可接受回顶，低频态）；S/M 现行单列拖拽列表保持。
- **新建/重命名/删除弹层**：沿用各自 VM 草稿与 `TingBiliCenteredDialog`，旋转保持（现有行为）。
- **跨断点自动进详情（`CollapseAutoOpenEffect`）**：
  - **收藏 Tab 取消**：Expanded 收藏页不再有「双栏右栏选中夹」语义；`FavoritesScreen` 移除 `CollapseAutoOpenEffect` 调用与底部 `FavoriteFolderDialogs` 挂载；`favoriteAutoOpenTarget` 变为死代码（删除并同步删其单测，保留 `advanceCollapseAutoOpen` 供 B站收藏使用）。收藏页 `folderVm` 注入同步移除。
  - 转屏语义：在收藏网格（Expanded）↔ 单列列表（S/M）保持当前页与滚动；在 `FavoriteFolderRoute` 详情（Expanded）↔ 单列详情（S/M）保持同一路由与滚动（原有行为）。不再出现「横屏收藏 → 旋转竖屏自动跳进收藏夹详情」。
  - **B站收藏保留**：`BiliFavoritesScreen` 的 `CollapseAutoOpenEffect` 不变（其仍为我的域 List-Detail 逻辑，嵌入态 split=false 不触发）。
- **跨断点导航栈**：路由不变（不新增路由）。`FavoriteFolderRoute`、`VideoDetailRoute` 在宽/窄都走同一路由；不再需要 List-Detail 路由复用分支处理收藏/收藏夹。
- **M 档隔离**：M（600–839）不进入网格多列/轨恒显/单列详情新分支；`favorites` 只按「Expanded 才启用多列网格与单列详情」，M 走现行 `resolveFavoritesWorkspaceSplit=false` 的单列路径与 `showSuite` 现行逻辑（Q10）。

### 7.2 代码影响面（给 compose-ui-dev 的边界，本轮不改）

| 模块 | 预期改动 |
|---|---|
| `app/.../navigation/MainTabsScaffold.kt` | 新增 `railPinned = window.widthClass == Expanded && destination !is PlayerRoute`（纯函数抽到可单测处，如 `RailPinnedPolicy.kt`）；`showSuite = inTabs || mineDomainRail || railPinned`；点击/选中/深链兜底按 §6.1；M 档行为逐字不变 |
| `feature/favorites/FavoritesScreen.kt` | Expanded 档网格（`LazyVerticalGrid` + 3 种卡片形态 + 列数/样式纯函数）；S/M 保持单列外观（与 Expanded 共用同一 LazyGridState 容器）；**排序模式在网格内长按/把手拖拽（含固定前两卡、跨行拖拽、边缘自动滚动）**；移除 split/`CollapseAutoOpenEffect`/`folderVm` 依赖；保留 `FavoritesCatalogDialogs` |
| `feature/favorites/FavoritesWorkspace.kt` | 删除/退役 `FavoritesWorkspaceSplit`（确认零调用后）；保留 `FavoritesCatalogTopBar`、`FavoritesCatalogDialogs`、`FavoriteFolderDialogs` |
| `feature/favorites/FavoritesWorkspacePolicy.kt` | 新增 `resolveFavoritesCatalogStyle(columns, compactHeight)`（Row/CompactGrid/Grid）纯函数 + 网格定位下标纯函数；删除 `favoriteAutoOpenTarget`；`resolveFavoritesWorkspaceSplit/LeftWidth` 保留供 B站复用（`resolveBiliFavoritesWorkspaceSplit/LeftWidth`） |
| `feature/favorites/FavoriteCards.kt` | 新增 `FavoriteFolderGridCard` / `BvFavoriteGridCard` / `BiliEntryGridCard`（CompactGrid/Grid 形态或参数化）；Row 卡片保留给单列；排序模式把手（48dp）与拖拽抬升 Token 化 |
| `feature/favorites/FavoriteDirectoryPane.kt` | `FavoriteDirectoryPane` 本地目录面板退役；保留 `DirectorySelectionRow` / `FavoriteDragHandle`（B站目录在用）；网格统一 `TingBiliPlayingChip` |
| `feature/favorites/FavoriteFolderScreen.kt` | Expanded 档改单列详情（复用 `FavoriteFolderPane` + 详情顶栏）；删除 `FavoriteFolderSplitScreen`；S/M/2x 保持现行单列详情 |
| `feature/favorites/FavoriteFolderPane.kt` | 复用为主；其它按需小改（不强制） |
| `app/.../navigation/AppNavHost.kt` | 路由与回调无需新增；如删 `FavoriteFolderScreen` 未用参数（`onBiliClick/onBvClick`）同步清理调用传参 |
| 网格拖拽库 | **已核实支持**：`reorderable 3.1.0` 的 `rememberReorderableLazyGridState` + `LazyGridItemScope.ReorderableItem` 接入网格内拖拽排序（前两卡固定不可拖/不可作落点） |

不改：数据层/Room/网络/播放语义/`Routes.kt`/B站相关页/我的域三区/M 档行为/竖屏其他页/`core/ui` Token（如无需新 Token）。

### 7.3 `NavigationTest` 影响

- 新增/调整用例（§8）：Expanded 档导航轨在二级路由恒显、PlayerRoute 不显、M 档二级路由仍隐藏；收藏页签点击从详情回网格；网格卡片点击进详情与返回；深链直达二级后点页签兜底；Expanded 2x 轨仍显。
- 现有 `NavigationTest` 中「仅 pager 页显示 rail / 二级页隐藏 rail」类断言（如有）：若测试窗口为 Expanded 需按新总则更新；M/Compact 断言保留。
- `FavoritesWorkspacePolicyTest`：删除 `favoriteAutoOpenTarget` 用例；`advanceCollapseAutoOpen` 用例保留（B站收藏仍用）；新增网格样式/列数/固定项落点断言。

---

## 8. 单测清单（供实现阶段）

**纯函数/策略（feature/favorites `FavoritesWorkspacePolicyTest` 扩展）**
1. `resolveFavoritesCatalogStyle`：columns=1 → Row（无论 compactHeight）；columns≥2 且 compactHeight → CompactGrid；columns≥2 且非 compact → Grid。
2. 列数口径沿用 `resolveAdaptiveGridColumns`（`core/ui` 既有 `AdaptiveCardGridPolicyTest` 已覆盖 412/720/904/1280/1600/2x）：在 favorites 测试补断言关键场景：`resolveAdaptiveGridColumns(407)=1`、`(640)=1`、`(824)=2`、`(1200)=3`、`(824, fontScale=1.3)=2`、`(824, 2.0)=1`。
3. 网格定位下标纯函数（如新增 `favoriteCatalogSourceIndex(sourceFolderId, sourceBvid, defaultFolderId, entries)`）：0/1/entries+2/-1。
4. 排序线性下标映射纯函数（若拖拽需把网格位置换算为 entries 下标）：固定项 0/1 不可作为排序落点（拖到下标 0/1 钳制为 2）；2 列/3 列行优先 index↔entry 映射（如 index=2→entries[0]、index=3→entries[1]…；不同列数下拖拽 from/to 换算）。断言固定前两卡永不被重排、entries 顺序按线性下标更新。
5. 保留：`resolveFavoritesWorkspaceSplit`/`resolveFavoritesLeftWidth`/`resolveBiliFavoritesWorkspaceSplit`/`resolveBiliFavoritesLeftWidth`（B站复用）；删除 `favoriteAutoOpenTarget` 及其测试；保留 `advanceCollapseAutoOpen`/`biliAutoOpenTarget` 测试。

**策略单点（app，建议新增 `RailPinnedPolicyTest` 或并入既有政策测试）**
6. `railPinned(window, route)`：Expanded（904×407 / 1280×800 / 1600×1000）非 Player 路由 = true（含 `FavoriteFolderRoute`/`VideoDetailRoute`/评论/UP/Login/设置页）；Expanded + `PlayerRoute` = false；M（720×1280）与 Compact（412×904）任何路由 = false（M 主 Tab 页仍由 `inTabs` 显轨、其二级页仍隐藏）。

**导航（app `NavigationTest` 扩展）**
7. Expanded 档进入 `VideoDetailRoute` 或 `FavoriteFolderRoute`：导航轨节点仍存在且选中来源页签；`PlayerRoute` 时导航轨不存在；M 档进入同一二级路由时导航轨不存在（Q10 边界）。
8. 从收藏网格点收藏夹卡 → `FavoriteFolderRoute`；返回 → 回收藏网格（页面标题/meta 重建正确、网格 item 可再次命中、滚动恢复）。
9. 在 `FavoriteFolderRoute`（来源收藏）点轨「搜索」→ 回 `MainTabsRoute` 且当前页为搜索；点「收藏」→ 回收藏网格。
10. 深链直达二级路由（栈底无 MainTabs）点轨页签 → 进入 MainTabs 对应页（不崩不重复）。
11. 排序模式（Expanded）：进入后仍为网格（非单列切换）、可排序卡片出现拖拽把手、前两卡无把手且不可拖；「上移/下移」自定义动作保持线性顺序语义；点「完成」退出排序回网格。
12. Expanded 2x（fontScale 2.0）：导航轨仍存在、收藏网格为 1 列 Row 横卡。

**回归（保留既有）**
13. `RailDarkTogglePolicyTest` 不变（门控）；补 1 条「Expanded `showSuite && Rail` 时明暗钮叶子组合」的 UI 断言（按现有测试手段）。
14. `FavoritesTestSupport`/`FavoriteFolderViewModelTest`/`Bili*Test` 不应受布局重构影响，保持全绿。

---

## 9. 真机验收检查点（H 904×407 优先；裁决已定稿）

前置：真机 2712×1220 密度 3（横屏 904×407dp），测试账号已登录；不改数据（不实际新建/重命名/删除/取消收藏；排序拖拽测试只拖回原位或退出不落库；弹层只点取消）。每轮记录 font_scale/旋转/桌面/IME 并恢复。

**A. 轨道恒显（Expanded 档 H rot1 与 rot3；裁决 Q1）**
1. 进入收藏 Tab：最左 80dp 导航轨四签（搜索/收藏/历史/我的）可见、收藏高亮、四签 bounds 中心在轨内；轨底明暗钮可见（407dp 高、1.0x）。
2. 点收藏夹卡进详情：导航轨仍在、bounds 不变（不漂移）；内容区起点仍为轨右缘（≈80dp），顶栏返回/标题不被左/右 cutout 遮；系统返回与顶栏返回均回网格。
3. 点 BV 收藏卡进视频详情：导航轨仍在、收藏高亮；详情 H 双栏在 824 宽下左栏主按钮完整可见、右栏可滚；返回回网格。
4. 点轨其他页签（搜索/历史/我的）：从详情直接切走 → 回对应 Tab 根页；从「我的」域进入的页面选中「我的」不变。
5. 评论 / UP 主主页 / 设置子页 / 登录页（含从播放页进登录）：Expanded 档均可见导航轨与所选来源页签；内容按 824 宽正常重排。
6. 播放页（`PlayerRoute`）：导航轨不存在（唯一例外）；返回后轨恢复。

**B. 收藏网格（H 1.0x；裁决 Q5/Q6/Q6b/Q7/Q7b/Q8/Q9）**
7. 顶栏 40dp：「收藏」+「N 个收藏夹 · N 个 BV」+ 更多按钮；不换行/不遮挡。
8. 网格一行两张：第一行左「我的最爱」、右「B站收藏」；第二行起为自建收藏夹/BV 收藏（顺序与竖屏一致、行优先）；卡片 bounds 两列等宽（约 390dp）、间距 12dp、左右 16dp；H 为紧凑横卡（封面 104×58 16:9 + 两行标题 + 信息行）。
9. 「我的最爱」有播放历史时显示「上次听到 xx」+ 4dp 进度条；当前播放来源卡封面左下显示播放/暂停 chip；无封面显示主题色占位图标（不写死色）；网格无选中高亮（Q8）。
10. 「B站收藏」卡显示主题色圆角底块 + `Star` 星标 + 文案（已登录「稍后再看 · 收藏夹」/未登录「登录后查看 B站收藏」）；点击进入 B站收藏页 → 期望「导轨 + 我的左面板 + 右栏单列 B站收藏列表」三区（Q2 已定现状）。
11. BV 卡长按 → 取消收藏确认弹层居中 ≤560dp；取消不改数据。
12. 更多 → 新建收藏夹弹层：输入框可输入、IME 弹出后输入框与按钮仍在可见区；取消无落库。
13. 更多 → 排序收藏（网格内拖拽，Q6/Q6b）：
    - 进入后仍为两列网格，顶栏右侧显示「完成」；下标 ≥2 的卡片显示 48dp 拖拽把手，前两卡无把手；
    - 长按某可排序卡或按住其把手可起拖，拖动可跨行换位（2 列行优先；L 3 列同）；松手按新顺序排列；拖到第一行附近不改变「我的最爱」「B站收藏」顺序；
    - 排序模式下单击卡片不进详情、长按 BV 不弹取消收藏；点「完成」退出回网格；
    - 测试只拖回原位或仅验证视觉/语义后退出，不留数据副作用（若仅测试落库后需手动拖回并确认恢复）。
14. 定位当前：来源项滚出屏后右下出现胶囊，点击滚回并居中；与默认 65% 高的 mini 盘面共存不冲突（Q9 接受盘面覆盖右列卡片右缘，可纵拖盘面避开）。
15. 空数据/空收藏夹文案与样式（若可构造：测试不删数据；可用未登录态或无 BV 收藏验证入口文案）。

**C. 收藏夹详情（H；裁决 Q3/Q4）**
16. 点收藏夹卡 → 内容区整块显示该夹详情（`FavoriteFolderRoute` 压栈；顶栏返回+文件夹名；紧凑 header 64dp 含封面/集数/播放圆钮/更多；集列表行高紧凑）；无旧「左侧目录」残留；导航轨仍在；内容宽 ≤900 居中（H 即 824）。
17. 播放圆钮/集行可播后暂停；定位当前出现/点击；更多（非默认）→ 重命名/删除弹层居中、取消无副作用；默认夹无重命名/删除入口。
18. 空收藏夹显示空态文案与占位图标，不被盘面/底部裁切。
19. 旋转竖屏：落同一收藏夹单列详情（原窄屏横幅/列表），滚动尽量保持；再转横屏回紧凑详情；系统返回回网格。

**D. 旋转 / 字体 / 主题 / 安全区**
20. 网格（H）↔ 竖屏单列（S）：同一 Tab 内容不跳详情；滚动位置按 item 下标保持（记录前后首个可见卡片）；列表顺序/计数不变。
21. fontScale 1.3：H 网格仍 2 列、标题不重叠；fontScale 2.0（Q11）：网格回退 1 列 Row 横卡（720 居中），导航轨仍恒显（字号不门控轨），明暗钮按 `shouldShowRailDarkToggle` 门控显示/隐藏（407dp@2x 门控为隐藏，记录实测）。
22. 浅色/深色/AMOLED/自定义主题：卡片 `surfaceContainerLow` 层次、占位块 `primaryContainer`、标签胶囊、进度条对比可读；无写死颜色。
23. rot1（左 cutout）/rot3（右 cutout）：四签、轨底明暗钮、网格左右列、mini 盘面不遮关键操作。
24. 横屏 mini 盘面（Q9）：默认 65% 高贴右缘，覆盖右列卡片右缘为已接受现状；点击展开横条、点面进播放页、切页自动收坨、可纵拖避开。

**E. L / XL / M（无真机时用预览/单测并在记录注明）**
25. 1280×800（Expanded，内容 1200）：3 列、整体 1200 居中；收藏夹详情单列 900 居中；Expanded 2x 回退 1 列 720 居中 + 轨仍显。
26. M 720×1280（如可测/预览，Q10）：**不套用**：收藏为现行单列卡片列表；二级页（收藏夹详情/视频详情/评论等）隐藏导航轨；我的域三区按现行 split 判据（M 为单栏）。

---

## 10. 实施边界与回滚

- **用户已拍板（§11），可交 compose-ui-dev 实施**；`reorderable 3.1.0` 的 LazyGrid 拖拽能力已核实支持（`rememberReorderableLazyGridState` + `LazyGridItemScope.ReorderableItem`），按 `feature/favorites` 网格+详情（含网格内拖拽）→ `app` 导航轨 Expanded 总则 → `NavigationTest`/策略单测；真机验收按 §9。
- 零新增依赖（若 LazyGrid 拖拽确需升级/补库须先获用户批准）、零新增路由、零数据层变更；`Routes.kt` 不动。
- 回滚：收藏网格/详情/排序拖拽为 `FavoritesScreen.kt`/`FavoriteFolderScreen.kt`/`FavoriteCards.kt` 等行为级重构，回滚点按提交整体 revert；导航轨总则为 `MainTabsScaffold.kt`（+纯函数政策文件）条件级 revert；M/S 路径保持现状，回滚不影响它们。

---

## 11. 用户裁决记录（2026-12-30 逐项拍板，定稿；原问题原文保留）

> 状态：**Q1–Q11（含 6b/7b）全部已拍板，定稿，不再有未决项**。下表中「问题」保留原问题摘要，「裁决」为用户原话/定论口径，全文各节已按此统一改写。

| 编号 | 问题（原问题原文） | 用户裁决（定稿） |
|---|---|---|
| **Q1** | 导航轨恒显范围：只收藏域 / 全站横屏都常显？播放页？登录页？ | **全站横屏（宽窗 / Expanded 档：L/H/XL）所有页面常显**，**仅全屏播放页（`PlayerRoute`）例外**；**登录页也常显**（含从播放页进入的登录）。M/S 见 Q10 |
| **Q2** | 「我的」域 B站收藏 / B站收藏夹详情 / B站历史 / 稍后再看：保持三区还是改网格？ | **保持现状三区**（导轨 + 我的左面板 + 右栏）；从收藏网格点「B站收藏」进入三区形态为已接受行为 |
| **Q3** | 点收藏夹卡打开方式：路由压栈整块替换 / 页内切换？ | **整块替换右侧内容区（复用 `FavoriteFolderRoute` 路由压栈）**，返回回收藏网格 |
| **Q4** | 收藏夹详情横屏结构：单列详情 / 保留内部双栏？ | **单列详情**（复用 `FavoriteFolderPane`；H 64dp / L 120dp 头；内容居中封顶 900dp） |
| **Q5** | L/XL 列数：按历史口径自动 3 列 / 始终固定 2 列？ | **按历史口径自动一行 3 张**（H 2 列；L 1200 宽 3 列；XL 居中封顶 1200） |
| **Q6** | 网格下「排序收藏」：A 切回单列列表 / B 网格内直接拖拽 / C 按钮？ | **B：网格内直接拖拽**（两列/三列网格里长按拖动排序；H 2 列、L/XL 3 列同语义，行优先线性顺序） |
| **Q6b** | 「我的最爱」「B站收藏」两张是否保持固定最前不可拖？ | **维持固定最前、不可拖动**（不显示把手、不可作为落点被交换；拖拽只作用于 `entries` 下标 ≥2 条目） |
| **Q7** | 网格卡片样式：H 紧凑横卡 + L/XL 纵向卡 / 统一横卡？ | **H 紧凑横卡（104×58） + L/XL 纵向卡（16:9）**；Expanded 2x 见 Q11 |
| **Q7b** | 「B站收藏」入口卡样式：主题色圆角底块 + 星标 / 16:9 封面占位？ | **主题色圆角底块（`primaryContainer`）+ `Star` 星标**（H 104×58 底块 + 24dp 星；L/XL 16:9 底块 + 48dp 星） |
| **Q8** | 网格选中态：不设选中高亮仅保留播放来源角标+定位当前 / 记住上次点开高亮？ | **不设选中高亮**，仅保留当前播放来源角标（`TingBiliPlayingChip`）+ 定位当前 |
| **Q9** | mini 贴边盘面遮挡：接受现状可纵拖避开 / 为网格预留避让？ | **接受现状遮挡，可纵向拖动避开**（不为网格预留避让空间；盘面默认 65% 高、`MiniPlayerClearance=0` 不变） |
| **Q10** | M 档（600–839）是否也套用横屏网格 + 轨恒显？ | **不套用**；只在横屏/宽屏 **Expanded 档（≥840 窗宽）**生效；**M 保持现状单列列表、二级页仍隐藏导轨**（我的域三区按现行判据） |
| **Q11** | 横屏 2x 大字体：回退单列横卡 / 仍两列？ | **回退单列横卡**（同历史口径；Expanded 2x 仍显示导航轨，字号不门控导航轨，仅网格列数/文本分栏回退） |

**口径一致性自检（定稿）**
- Q1 与 Q10 的边界：恒显判据为**窗口宽度尺寸类 `Expanded`（≥840dp）**，不含 M（600–839）与 S（<600）；「横屏/宽屏」在本文一律指 Expanded 档（L/H/XL），不按方向/设备判断。Expanded 2x 仍属 Expanded → 轨恒显（Q1），网格列数因 2x 回退 1 列（Q11），二者不矛盾（«字号门控只管文本双栏/网格列数，不管导航轨»）。
- Q6 与 Q6b：排序模式不切换布局，仍是网格；可拖拽对象仅 `entries`（网格 item 下标 ≥2）；前两张固定卡 `enabled=false` 无把手、落点钳制到下标 ≥2；行优先线性顺序在 2 列与 3 列下统一定义（§4.5）。
- Q2 与 Q1：B站收藏/B站收藏夹详情/B站历史/稍后再看归「我的」域三区（轨 + 左面板 + 右栏），Expanded 档轨同样恒显（本就由三区提供）；Q2 只决定「不加网格、不删左面板」。
- Q10 与 §4.2：S/M 的列表外观与交互不变；为保 S↔H↔L 旋转滚动连续，正常模式实现上可共用 `LazyVerticalGrid` 容器（S/M 恒 1 列 Row 卡片、720 居中），**不视为套用多列网格/轨恒显**；M 二级页轨显隐仍按现行逻辑。
- Q11 与 Q1：Expanded 2x 导航轨仍显（Q1 未设字号例外），仅网格回退 1 列横卡（Q11）。

---

## 12. 文档影响与留痕索引

- 本蓝图（定稿）：`docs/design/FAVORITES_LANDSCAPE_GRID_REDESIGN.md`（新增；2026-12-30 设计定稿，§11 决议记录）。
- 已按裁决同步（去掉待确认标注）：
  - `docs/design/UI_DESIGN_SYSTEM.md`：§5.3 导航轨恒显定稿；§6.2 B/D 原语行定稿注记（收藏 Tab→D 网格 + 详情单列；B站保留 B）；§6.3 统一规则定稿条目（Expanded 范围、M 不套用、2x 轨仍显）。
  - `docs/ADAPTIVE_REFLOW_PLAN.md`：§3 页 3/页 21 定稿注记；§9 追加 2026-12-30「用户裁决定稿」留痕条目。
- 后续流程：由 compose-ui-dev 按 §7.2 边界实现（reorderable 3.1.0 LazyGrid 拖拽能力已核实支持），`android-device-tester` 按 §9 验收，UI Design Lead 按蓝图复核后在本文件补「实施偏差 + 审查结论」。
