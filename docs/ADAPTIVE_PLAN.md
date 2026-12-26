# 自适应布局开发计划（横版 / 平板 / 折叠内屏）

> 本文件是跨会话的计划存档：新会话先读本文件 + `docs/ACCEPTANCE_ADAPTIVE_PHASE1.md` 再动手，不要凭记忆重定方案。

## 总原则

> **本计划是活文档，不是定版图纸。** 开发过程中每完成一项、每遇到问题、每产生建议或变更方案（如 2B 内容划分、实现选型），都要当场回写更新本文件并随最近一次代码提交一并入库；下游分期内容允许被上游实测结论推翻改写，禁止按旧计划硬做到尾。文末「状态记录」为流水账，只追加不改写历史条目。
>
> 已定不再议的项（推翻须在状态记录写明理由）：

- 按**窗口尺寸类**布局，不按设备类型/方向判断（官方 Adaptive Apps 方案：developer.android.com/develop/adaptive-apps）。
- 断点：宽 Compact <600dp / Medium 600–839 / Expanded 840–1199 / Large 1200–1599 / XL ≥1600 决定导航与窗格；高 Compact <480 / Medium 480–899 / Expanded ≥900 决定 chrome（顶栏/状态栏策略，见二期 C，2026-12-25 新增）。禁止用横竖屏方向或设备类型做判断。
- 导航：Compact 底部栏；≥600dp 收起轨 80dp。**不用 220dp 展开宽轨**（仅 4 个一级目的地，手机横屏 904dp 窗宽下展开轨占 1/4，2026-12-23 实测决定）。
- 不锁方向（Manifest 已删 `screenOrientation`；API 36+ 在 sw≥600dp 本就忽略方向锁）。
- 列表行类大屏限宽：`centeredContentWidth()` 居中封顶 840dp（core/ui，已有）。
- 尺寸类单点决策：`rememberMainNavigationSuiteType()` / `rememberIsCompactHeight()`（WindowLayout.kt）负责壳层导航/顶栏；播放页由 `resolvePlayerLayoutMode()`（`PlayerScreen.kt`，官方 WindowSizeClass 断点 480/600/840dp 的纯函数，有 `PlayerLayoutPolicyTest`）做唯一布局判定；页面禁再自行读尺寸类或按方向判断；叶子组件用自身约束（BoxWithConstraints）。
- 状态连续性：旋转/折叠/改窗时 Tab、滚动、播放不丢（现有 pagerState/Lazy 状态为 saveable，已实测）。

## 一期（已完成，2026-12-23，提交见 git log）

- 删方向锁；导航单点决策（底栏/收起轨两档）；收藏/历史/首页搜索区限宽 840dp。
- 首页网格本就是 `GridCells.Adaptive(156dp)`，横屏自动多列，未改。
- 双机实测通过：手机（duchamp，1220×2712，横屏约 904dp：窄轨+4 列）与平板（TB335FC，1600×2560，竖 800dp 窄轨+4 列 / 横 1280dp 窄轨+6 列、840dp 居中）。验收清单见 ACCEPTANCE_ADAPTIVE_PHASE1.md。

## 二期 A：二级页限宽（已完成，2026-12-23）

落地记录：21 文件。mine 各页 Column（fillMaxSize+innerPadding+verticalScroll 模式）在 padding(innerPadding) 后插 centeredContentWidth；MeScreen 为 fillMaxSize 后插入；LazyColumn 类（BiliFavorites/FavoriteFolder/Detail/Comment/CommentReplies/BiliVideoList/Space）改 fillMaxHeight+centeredContentWidth。BiliHistory/BiliToview/BiliFavDetail 共用 core:bili-ui 的 BiliVideoList，一处覆盖三页。平板横屏实测：外观页、我的页、B站收藏页列宽精确 840dp 居中；我的页头部渐变随列居中成一条带，观感可接受。

横屏拉伸的页面统一套 `centeredContentWidth()`（或同等限宽），不动布局结构：

- `feature/mine`：MeScreen、SettingsScreen 及各设置子页（Appearance/General/Storage/Quality/Cover/Subtitle/ShuffleRepeat/ImageFormat/HomeKeywords/About/Backup/AudioDecoders）
- `feature/favorites`：BiliFavoritesScreen、FavoriteFolderScreen、BiliFavDetailScreen、BiliToviewScreen
- `feature/detail`：DetailScreen、CommentScreen、CommentRepliesScreen
- `feature/space`：SpaceScreen
- `feature/mine/LoginScreen`：已限宽 520dp，跳过

验收（逐页，两台设备各一遍）：
- 平板横屏打开该页：列表/行居中封顶，不再贴满左右边；顶栏标题与返回可用。
- 平板竖屏、手机横竖屏：与改动前一致（限宽只在窗口 >840dp 时生效，窄窗无变化）。
- 每页抽一处交互冒烟（点击行、开关、返回），确认限宽未挡点击。

## 二期 B：播放页自适应（已完成；2026-12-23 初版，2026-12-25 按 PLAYER_ADAPTIVE_REFACTOR_PLAN 收口）

> 当前实现的唯一口径见 `docs/PLAYER_ADAPTIVE_REFACTOR_PLAN.md`（Phase 1-4 已完成）。早期三栏/`compactTwoPane` 等历史过程见文末状态记录，本节已更新为收口后的现状。

- 文件结构：`PlayerScreen.kt`（入口/状态/弹层宿主/布局分发）+ `PlayerLayoutSinglePane.kt` + `PlayerLayoutSupportingPane.kt` + `PlayerLayoutCompactLandscape.kt`（含 `COMPACT_NARROW`）+ `PlayerComponents.kt` + `PlayerLyricsPanes.kt` + `PlayerSheets.kt`；布局回调聚合为 `PlayerLayoutActions`。
- 判定单点：`resolvePlayerLayoutMode(widthDp, heightDp, lyricFullscreen)`（`PlayerScreen.kt`，纯函数 + `PlayerLayoutPolicyTest`），使用官方 WindowSizeClass 断点 480/600/840dp，不按方向/设备判断：
  - `lyricFullscreen=true` → `SINGLE_PANE`（单列全屏歌词）
  - 高 <480dp 且宽 ≥600dp → `COMPACT_LANDSCAPE`（手机/老手机横屏沉浸两分栏：左封面/章节/进度/播控，右字幕/5 辅助；隐藏状态栏，退出恢复原 `systemBarsBehavior`）
  - 高 <480dp 且宽 <600dp → `COMPACT_NARROW`（窄矮窗紧凑单列 + 垂直滚动兜底；保留状态栏）
  - 宽 ≥840dp 且高 ≥480dp → `SUPPORTING_PANE`（主窗格 62% + 右侧字幕窗格 38%；主窗格封面高度上限 48% 窗高）
  - 其他 → `SINGLE_PANE`（竖屏/平板竖屏/窄窗单列）
- 覆盖：手机竖屏 407×904、21:9 横屏 904×407、老 16:9 横屏 640×360（`COMPACT_LANDSCAPE`）、小屏/窄分屏 568×320（`COMPACT_NARROW`）、平板 1280×800（`SUPPORTING_PANE`）；不再有旧阈值下老手机横屏/窄矮窗落入普通单列溢出的覆盖缺口。
- 安全区与沉浸：四套布局统一 `playerSafeInsetsPadding()`（`systemBars ∪ displayCutout`，不含 IME）；`SheetOverlayHost` 面板容器补 `navigationBars ∪ displayCutout`；仅 `COMPACT_LANDSCAPE` 隐藏状态栏（上滑临时呼出不改变 insets、无整体跳动；退出/旋回恢复原 `systemBarsBehavior`），其他模式保留状态栏。
- 无障碍/大字体：进度条 48dp 触摸盒（视觉线仍 3dp，紧凑时间行只文字铺底防遮挡进度线）；辅助项与可点多轨 CC 芯片 min 48dp；紧凑横屏底部预算按 `onSizeChanged` 实测高度动态计算（左栏 ≥240dp 保 5×48dp 播控行），紧凑窄窗歌词卡最小高度随 `fontScale` 放大。
- 状态保存：全屏歌词与 8 个弹层开关放 `PlayerViewModel`（backstack entry 作用域）；壳层跨 600dp 双 NavHost 调用点会丢 `rememberSaveable` 的问题已于 2026-12-26 全页面适配 D1 解决（`MainTabsScaffold` 统一单一 `NavigationSuiteScaffold` + 全进程唯一 `AppRootNavHost`，跨 600dp 页面/Tab/列表状态连续）。
- 折叠屏仍按三期搁置（无设备验证）。

## 二期 C：高度档自适应 chrome —— 矮窗口顶栏滚动收起（已实施，2026-12-25）

背景（用户实测提出）：手机横屏时状态栏+顶栏几乎占竖直空间三分之一，浪费严重；平板横屏则无此感。调研结论（官方文档+知名 App 公开资料，详见状态记录 2026-12-25 条）：保留状态栏+64dp 标准顶栏本身合规，但固定不收起的顶栏在矮窗口不经济；主流合规手段是顶栏滚动收起（enterAlways），不是压扁顶栏、不是浏览页隐藏状态栏、不是锁方向。

### 关键事实：高度档天然分离手机横屏与平板横屏（与屏幕比例无关）

chrome nominal = 状态栏 inset（各 OEM 不同，实测测试手机横屏 40dp）+ M3 Small TopAppBar 64dp。占比 = 88dp（或实测 104dp）/ 窗口高。代表设备（dp 按常见出厂密度换算）：

| 设备形态 | 竖屏窗（宽×高 dp） | 横屏窗（宽×高 dp） | 高度档（竖/横） | 横屏 chrome 占比（88/104dp） | 策略 |
|---|---|---|---|---|---|
| 手机 21:9（实测 duchamp 1220×2712@480） | 407×904 | 904×407 | Expanded/Compact | 22%/26% | 横屏收起 |
| 手机 20:9（1080×2400@420 ≈411×914） | 411×914 | 914×411 | Expanded/Compact | 21%/25% | 横屏收起 |
| 手机 19.5:9（≈407×881） | 407×881 | 881×407 | Medium/Compact | 22%/26% | 横屏收起 |
| 老手机 16:9（1080×1920@480=360×640） | 360×640 | 640×360 | Medium/Compact | 24%/29% | 横屏收起 |
| 小屏手机（320×568 基准） | 320×568 | 568×320 | Medium/Compact | 28%/33% | 横屏收起 |
| 平板 16:10（实测 TB335FC 1600×2560@320） | 800×1280 | 1280×800 | Expanded/Medium | 11%/13% | 常驻 |
| 平板 4:3（1200×1600@320=600×800） | 600×800 | 800×600 | Medium/Medium | 15%/17% | 常驻 |
| 大平板 16:10（≈840×1340） | 840×1340 | 1340×840 | Expanded/Medium | 11%/12% | 常驻 |
| 折叠内屏近方屏（≈840×900，三期再议） | 840×900 | 900×840 | Expanded/Medium | ≈10%/12% | 常驻 |

结论：16:9～21:9 所有手机横屏高度均 <480dp（Compact），所有常见平板横屏高度均在 480–900dp（Medium）。**按高度档（<480dp）单点决策即可同时覆盖「手机横屏收起、平板横屏常驻、竖屏分屏矮窗收起、横屏平板不误触发」**，比例差异不改变分界；无需方向/设备类型判断。

### 目标策略（按高度档，不按方向）

- 高度 Compact（<480dp）：浏览页顶栏启用 `enterAlways` 滚动收起（下滚收起、反滚恢复，M3 官方行为）；顶栏只留单行标题（subtitle 迁至列表头部行）；状态栏浏览页保持可见（官方沉浸边界：不能仅为省空间隐藏；播放页维持已隐藏不变）；导航维持现状（手机横屏宽 ≥600dp 已走 Rail，不占高度）。
- 高度 Medium/Expanded（≥480dp）：顶栏常驻，行为与现状完全一致（回归面为零，这是本期重要约束）。
- 不做：48dp 自制矮顶栏（违 M3 默认高）、浏览页隐藏状态栏、横竖屏各写一套 UI、锁方向。

> **2026-12-25 二次/三次调整（用户拍板，覆盖上述策略中顶栏部分）**：用户实测手机横屏收藏/历史下滚后顶栏整条滑走、状态栏区域留下 `scrolledContainerColor` 默认 `surfaceContainer` 的 `#121212` 色带（纯黑下视觉偏暗青；深灰/动态取色更明显），且搜索页收缩、收藏/历史滑走、我的随内容滚走三套行为割裂。最终口径（三次调整后）：`TingBiliTopAppBar` 收起态 `scrolledContainerColor` 显式跟 `background`，消除色带；首页四种一级页保持各自语义——搜索保留现有搜索框收缩；收藏/历史矮窗改为 **40dp 紧凑常驻单行顶栏**（与搜索折叠后 40dp 顶区等高），计数内联在标题同一行并移除列表计数头行，动作按钮常驻且保留 48dp 触摸高度（`requiredHeight` 上下溢出 4dp）；**我的横屏恢复为与竖屏一致，不再有固定标题栏**（标题与明暗切换留在渐变头部内随内容滚走）；其余二级页仍保持原 `enterAlways` 收起。非 Compact（竖屏/平板）布局与改前一致。

### 实施步骤（门禁：每步构建+lint+相关单测+双机实测后才进下一步）

1. **盘点（无行为变化）**：逐页登记 `TingBiliTopAppBar` 的 29 处调用：页型（LazyColumn 长列表 / Column+verticalScroll 设置页 / 不可滚动表单页如 Login）、是否有 subtitle、返回/操作按钮的重要性、滚动容器位置。Home 等自有头部单列一行。产出一张清单回写本节，控件点位以 `android layout` 实测截图为准。
2. **单点决策**：`WindowLayout.kt` 增高度决策（如 `rememberIsCompactHeight()`，基于 `WindowSizeClass.isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND)`），与 `rememberMainNavigationSuiteType()` 并列为唯二决策点；页面禁自行读取尺寸类。决策状态下发通道与现有 `layoutType` 同模式。
3. **顶栏 API 改造（core/ui）**：`TingBiliTopAppBar` 支持 compactHeight 模式：内部 `rememberTopAppBarState` + `TopAppBarDefaults.enterAlwaysScrollBehavior(state)`，通过新增参数把 scrollBehavior/nestedScrollConnection 暴露给页面挂到滚动容器；非 Compact 时行为逐字节不变。
4. **页面接线（按盘点分类）**：
   - 长列表页（收藏/历史/详情/评论/空间/Bili 视频列表族）：滚动容器挂 `nestedScroll(connection)`，进入收起模式。
   - 设置类短页（Column+verticalScroll）：同样挂接（滚不动时自然不收起），保持一致性。
   - 不可滚动页（Login 等）：不接，保持常驻。
   - 双 nestedScroll 连接共存验证：壳层已有 mini 播放条显隐的 nestedScroll 连接（MainActivity/MainTabsScaffold），须实测二者不冲突、顺序正确。
5. **subtitle 迁移**：盘点中带 subtitle 的调用（计数类文案）改为列表第一行头部行；Compact 高度下顶栏单行。非 Compact 高度可保留 subtitle（或统一迁移，二选一，实施时定）。
6. **验证与回写**：按下方验收矩阵实测后回写状态记录；若实测与预期冲突（如共存冲突无法解），本节方案允许下调范围（只覆盖长列表页）。

### 验收矩阵

设备：手机 duchamp（21:9）、平板 TB335FC（16:10，USB）；可选补充：手机分屏矮窗（竖屏分屏高 <480dp，验证按高度而非方向触发）、大字体 1.3 倍、不同窗口高（借分屏/自由窗口扫 320/360/407/480/600dp 高验证分界 480dp 前后）。

- 手机横屏（407dp）：长列表下滚顶栏收起、仅剩状态栏；反滚顶栏恢复且返回/按钮可点；状态栏全程可见（浏览页无 SYSTEM 窗口变化）；subtitle 不在顶栏第二行出现。
- 手机竖屏（904dp）：与改前一致，顶栏常驻、subtitle 照常。
- 平板横屏（800dp）/竖屏（1280dp）：与改前逐像素级一致（截图对比），双窗格播放页、限宽 840dp 不受影响。
- 播放页两机型回归：横屏沉浸隐藏状态栏、弹窗浮层行为不回退（3b50043 已验收项）。
- 交互冒烟：顶栏收起状态下反滚恢复后点返回/溢出菜单；键盘弹起页（搜索）顶栏行为不遮挡输入。

### 待用户拍板（实施前确认）

1. 阈值用官方 480dp（推荐，分界最干净）；或按占比 20% 自定阈值（约 <520dp）——差别只影响 480–520dp 的窄矮窗，实际设备罕见。
2. 设置类短页是否接收起（推荐接：无滚动时无副作用，一致性好）。
3. subtitle 在 Medium 高度（平板横屏）保留还是统一迁至列表头（推荐统一迁移，单一路径）。
4. 浏览页状态栏保持可见（推荐，合规）；若实测后仍嫌高，再议播放页式隐藏——须单独决策，不在本期范围。

**2026-12-25 用户授权代选并实施，最终组合**：阈值官方 480dp；设置短页同样启用（无滚动时不触发）；subtitle 在 Compact 时顶栏单行化，计数类（历史/收藏）迁列表头部行随滚动走，视频标题类（评论/回复）直接省略（页面内容已有标题）；浏览页状态栏保留。实现要点：壳层根部单点算高度档 + 一个 enterAlwaysScrollBehavior 经 CompositionLocal 下发给 TingBiliTopAppBar，滚动连接挂壳根 Box 与既有 mini 收起连接共链；非 Compact 时行为为 null，顶栏逐字节回归。

**同日补充评估（用户反馈后，常识纠偏：别人「缩小」是大顶栏 152dp→64dp 的 exitUntilCollapsed，我们 Compact 顶栏已是单行 64dp 最小行，再缩到 48dp 只多省 16dp 且违 M3 默认高、需自研行为，故顶栏全隐藏不变）+ 搜索页补修**：搜索页头部不走 TingBiliTopAppBar（自绘：状态栏 40 + 搜索行约 56 + 计数行约 24 ≈ 120dp/29%），改缩小式——矮窗滚动时「搜索」标题淡出收窄、上下留白 10dp→2dp、计数行高度归零，36dp 搜索框保留常驻；编辑中/快捷搜索态与回顶（搜索提交/双击回顶/下拉刷新）强制展开；比例由 HomeScreen 的 NestedScrollConnection 驱动、只在叶子 HomeTopHeader 读，滚动帧不重组整页。非 Compact 时比例恒 0 与改前一致。

## 三期：折叠屏姿势（有设备再做）

- `currentWindowAdaptiveInfoV2().windowPosture` / `collectFoldingFeaturesAsState()` 感知铰链。
- Tabletop（半开横铰链）：视觉上半 + 控件下半（播放页优先）；双窗格避开竖铰链（`HingePolicy.AvoidSeparating` 思路）。
- 目前无折叠设备验证条件，模拟器（1:1 / 4:3 内屏）先行，真机后补。
- 验收：模拟器折叠/展开与桌面/书本姿势切换时，控件不压铰链、可点可达；展开横屏≈平板双窗格验收标准，折叠外屏≈手机 Compact 验收标准。
- **搁置（2026-12-23 用户决定）**：折叠屏先不做，只管现手机和平板。若日后重启：本机无 emulator 包/系统镜像/AVD，装模拟器数 GB 须先经用户同意，或等折叠真机；未决前不盲写姿势布局代码。

## 设备与安装约定

- 平板 HA2CK1JW（TB335FC）：官方包 vc36，本机包须 `APP_VERSION_CODE=36` 构建才可覆盖，数据保留。
- 手机 duchamp：新包为 release 签名，与旧 debug 签名包不兼容，覆盖须先卸载（会清数据，用户已备份）。
- 构建一律 `--no-daemon`；真机读状态用 `android layout`，操作用 `android input` 选择器（见 AGENTS.md）。

## 状态记录（流水账，只追加：日期 + 事项 + 结论/问题/建议）

- 2026-12-23：一期完成并提交（afabf42）；二期 A 为下一步。每个分期均已注明验收口径，验收以对应设备实测为准（控件树+截图），未过不进下一期。
- 2026-12-23：确立活文档规则（见总原则）——用户打算以 goal 模式一口气完成二三期；执行中须逐项回写：完成项勾选、实测问题、被推翻的方案及理由、新建议，不得只改代码不改记录。
- 2026-12-23：二期 A 完成（21 文件，lint+受影响模块单测绿）。平板横屏抽验外观/我的/B站收藏三页均 840dp 居中。问题记录：无。
- 2026-12-23：二期 B 完成（仅 PlayerScreen.kt）。先按队列窗格实现并在平板实测（点队列切歌正常），用户随即纠正「字幕分出去而不是章节」——改字幕窗格（主 62% 封面/控件、右 38% 字幕）；队列窗格代码已替换，章节内容抽取保留共用。手机横屏实测发现矮窗溢出，用 compactTwoPane 紧凑+滚动解决，辅助栏可达。平板/手机双机截图证据在 /tmp/opencode（tablet_player_lyr_land2、phone_player_land3_scroll3 等）。lint+player 单测绿。
- 2026-12-23：三期阻塞——本机无模拟器环境，待用户在「装模拟器」/「等折叠真机」之间拍板（见三期节）。
- 2026-12-23：用户决定折叠屏先不做（见三期节更新）；另反馈手机横屏播放页别扭，要求按不同横屏比例重新设计并先出响应式网页原型选型。原型已交付（player-landscape-preview.html，未入库）：矮窗高度<480dp 三方案对比——现行紧凑版 / 方案B 三栏 / 方案C 左封面+右字幕控件；平板横屏维持现行双窗格、竖屏不变。待用户选定后回写本节并实施。
- 2026-12-23：用户看原型后反馈两点并已改原型：①方案C网页画得比真实 App 优雅，真实进度条+控制行+辅助行叠加约占一半垂直高；②三栏方案中栏与右栏重复字幕不合理，中栏应放其他内容。原型新增两版：C改＝进度压薄（时间同行）+控制行与辅助行合并单行（底栏三行变两行，约占23%高）＋B改＝三栏中栏改播放队列（不再重复字幕）+同款单行底栏。待用户在 C改/B改 间选定后实施。
- 2026-12-23：用户再调原型方向：三栏改为封面|字幕|操作（按钮靠右栏底部、上方先留空不放内容），网页仅简单模拟比例。原型新增方案D：904×407 时右栏剩余约 221dp 高 × 271dp 宽（按钮簇：进度+控制+辅助约 122dp）。留空处放什么待看清剩余空间后用户再定；选型未定，不落 App。
- 2026-12-23：方案 D 落 App 并双机实测（截图 phone_player_D_land3 / tablet_player_v5_land）：手机横屏三栏成立（封面大图、字幕中栏、右栏操作靠底且辅助 5 项完整，上方留空区约占右栏上半）；平板横屏封面 48% 窗高响应式占高、辅助栏完整。右栏留空处内容待用户看实机后定。lint+player 单测绿。
- 2026-12-23：用户反馈手机三栏「根本没法看」，提供 Gemini 三方案设计稿并选定方案二（沉浸歌词）。已按方案二重做矮窗横屏（替换 D 三栏）：全宽顶栏（标题/UP/全屏字幕/更多）+ 左封面（16:9 高度封顶 27% 窗高，实测 32% 时章节下 CC 字幕行被挤掉故下调）+章节标题/CC 字幕标签/收藏心 + 右大面积字幕 + 底部通栏播控台（进度+核心播控|辅助工具栏，辅助栏去顶部分隔线）。手机横屏实测截图 phone_player_s2_land2；平板横屏与手机竖屏走原路径复验无回归（tablet_player_final2 / phone_player_portrait）。lint+player 单测绿。
- 2026-12-23：用户拿 Gemini 方案二真实渲染截图对照，指出落地版差距：状态栏可隐藏、底部操作栏占高过大。据此再改：矮窗横屏隐藏状态栏（WindowInsetsController transient，退出播放页自动恢复已实测）、播放钮紧凑 48dp、进度条紧凑（触摸盒 24dp+小字时间行）、播控台内边距收紧，封面放回全宽 16:9（高度上限 40% 窗高）。手机实测截图 phone_player_s2_v2 比例已接近设计稿。lint+player 单测绿。
- 2026-12-23（下班交接）：当日全部提交已推送（从 bb3751c 到 fab76cd 共 13 个提交）。明日续开发前先读本文件状态记录末尾：当前停在「手机横屏方案二已按截图压缩底栏+隐藏状态栏，用户待看实机反馈」；折叠屏仍搁置（无模拟器/真机）；平板双窗格与竖屏维持已验收状态。各阶段代码均已双机 debug 包实测，release 包未验。
- 2026-12-25：手机横屏播放页再调（用户实测反馈）：①底部播控台占高过大——进度条紧凑模式改为单行（24dp 触摸盒内进度线居中、当前/总时长与剩余时长同行两端，文字自带 surface 底盖线段），播控台圆角 20→16dp、内边距 16/6→12/4dp，上下 Spacer 8dp 收紧/去掉，整段底栏约 116dp→88dp；②横屏不再放「全屏字幕」入口，顶栏原位改为 CC 芯片（点开字幕切换弹层，已实测）；③UP主从顶栏标题下挪到左栏 P 名（章节名）下，顶栏恢复单行。手机实测截图 phone_player_s2_v3；lint+player 单测绿。
- 2026-12-25：用户纠正顶栏 CC 做法——不能只放裸「CC」粉底块，要与竖屏字幕卡头同款：ClosedCaption 图标 + 当前轨道名文本（如「中文（AI）」，轨道名自带语言与 AI 标注）表示当前语言/是否 AI；仅当字幕 Ready 且轨道数 >1 时追加 SwapHoriz 提示可切换、整段可点开切换弹层（竖屏同门控，单轨不可点）。已按此替换，手机实测截图 phone_player_s2_v4（测试视频为单轨，只显示图标+中文（AI）、无切换箭头，符合竖屏行为）。lint+player 单测绿。
- 2026-12-25：横屏整体改两分栏（用户定）：左栏=响应式封面（吃满除P名行外全部剩余高度、Crop填满，不再写死40%窗高或16:9）+P名/UP主/收藏+播放按钮行；右栏=字幕+其他5按钮行。底部去掉卡片边框/底色/内边距与竖分隔线：全宽进度行下方，播放按钮行用与左栏相同的0.34比例+16dp间隔、SpaceBetween两端齐平封面列，aux区占右栏全宽SpaceEvenly齐平字幕区，左右对称。控件树实测：上一首触摸盒左缘48px=左栏左缘、下一首右缘937px=左栏右缘（0.34×内宽+48）。手机实测截图 phone_player_s2_v5（封面高框Crop会裁两侧画面，符合「尽可能占垂直空间」要求）。lint+player 单测绿。
- 2026-12-25：用户纠正封面比例——上一版固定0.34列宽+weight拉高封面导致画面比例失真（两侧裁切）。改为「以封面为基准」测量：BoxWithConstraints内左栏高度预算128dp（章节行48+间隔8+紧凑进度24+播放按钮48）之外全给封面高，封面宽=高×16:9反推，左栏宽即此封面宽（右栏字幕至少留160dp，超宽时封面以宽封顶、高度按比例回缩）；进度条收进左栏（宽=封面宽）；所有图标固定dp不缩放。实测左栏宽410dp（封面410×231dp、16:9不裁），上一首触摸盒左缘与下一首右缘分别与封面左右缘齐平，右栏字幕+aux占剩余宽度。截图 phone_player_s2_v6。lint+player 单测绿。
- 2026-12-25：横屏弹窗整改（用户实测：弹窗显示不完全 + 状态栏忽然闪现）。调研结论：①矮窗约407dp高，更多/定时/信息等不可滚动 Column 超高被裁（更多「播放」组、定时确认按钮在横屏完全够不到）；②根因是 ModalBottomSheet 宿主在独立 Dialog 窗口，状态栏隐藏按窗口生效，弹窗窗口不知情必然亮栏，关弹窗又恢复；真机验证在弹窗内容里对弹窗窗口反复 hide 状态栏（WindowInsetsController）无效（HyperOS/系统忽略非宿主窗口请求），故弃用该路线。整改（用户拍板：一套弹窗横竖通用、不用弹窗内嵌套滑动）：播放页 8 类弹窗统一改页内浮层外壳 SheetOverlayHost（core/ui，与页面同窗口，横竖共用同一容器、内容组件不变，底部锚定宽≤640dp/高≤窗高-56dp、遮罩+手柄下拉+返回关闭、根部统一消费键盘 inset）；内容按可用宽自动换排法：信息宽窗音频/播放双列、更多内容/播放两组并排、定时左右分栏（左读数预设、右自定义/开关/确认），章节列表高按可用高封顶，倍速矮窗收紧间距，音质/字幕/收藏走 TingBiliSheetContent 高封顶兜底滚动；播放失败改居中浮层。手机横屏实测：全部弹窗操作可达、状态栏全程无 SYSTEM 窗口、定时键盘弹起时面板缩到键盘上方、返回先收键盘再关弹窗不退页；竖屏定时/倍速/信息回归正常。lint+player+core:ui 单测绿。遗留：收藏夹新建的 AlertDialog 仍是系统弹窗窗口，横屏下新建收藏夹时会闪一次状态栏（窄场景，后续可迁页内）。
- 2026-12-25：横屏浏览页顶栏占比问题调研+高度档适配计划（用户提出：手机横屏状态栏+顶栏占近 1/3，平板横屏无此感；本轮只定计划，未改代码）。调研结论：①官方 Window Size Classes 高度档 Compact <480dp 覆盖 99.78% 手机横屏，官方示例即以高度分界决定是否显示 TopAppBar；M3 规范要求顶栏用默认高 64dp、不得自制矮顶栏，滚动收起（enterAlways）是官方认可的省空间路径；沉浸模式官方明确「省空间」不构成隐藏系统栏理由，浏览页应保留状态栏（播放页已隐藏属媒体消费场景，不受此限）。②知名 App 公开证据多只覆盖播放/全屏页（YouTube、网易云横屏播放页等），浏览页 chrome 无可核实的市场统计，不引用未核实细节下结论。③实测本机：手机横屏窗 904×407dp，状态栏 40dp（HyperOS）+顶栏 64dp=104dp≈26%；平板 TB335FC 横屏窗 1280×800dp，占比≈13%，与用户体感一致。④关键量化：16:9～21:9 所有手机横屏高 320–430dp 均 Compact，常见平板横屏高 600–840dp 均 Medium，高度档 480dp 分界天然分离两类形态，屏幕比例不改变分界。计划落入「二期 C」：高度 Compact 时顶栏滚动收起+subtitle 迁列表头（状态栏浏览页保留），≥480dp 行为与现状一致；含盘点→单点决策→core/ui API→页面接线→验收矩阵六步与四项待拍板问题（阈值/设置页范围/subtitle 统一与否/状态栏去留），用户确认后再实施。
- 2026-12-25：二期 C 实施完成（用户授权代选：阈值官方 480dp、设置短页也接、subtitle Compact 单行+计数迁列表头、浏览页状态栏保留；含交互网页预览 landscape-chrome-preview.html 供用户确认手感）。实现：WindowLayout 新增 rememberIsCompactHeight() 单点高度决策；core/ui 新增 LocalCompactHeight/LocalTopBarScrollBehavior，TingBiliTopAppBar 在 Compact 时传 enterAlwaysScrollBehavior 并抑制 subtitle 第二行；MainActivity 壳根创建行为实例（rememberTopAppBarState）经 CompositionLocalProvider 下发、根 Box 挂 nestedScroll 连接（与 mini 收起共链、互不消费），目的地变化（OnDestinationChangedListener）与翻 Tab（snapshotFlow）时重置 heightOffset/contentOffset；历史/收藏计数迁列表头部行（收藏用 ReorderableItem(enabled=false) 进列表并同步定位下标 headerOffset），评论类视频标题 subtitle 在 Compact 直接省略。双机实测：手机横屏收藏/历史/设置页下滚顶栏收起、上滚恢复，计数行随列表滚走，状态栏浏览页全程可见；竖屏 subtitle 回顶栏且无重复计数行；平板横屏（1280x800）subtitle 仍在顶栏、无头部行，行为无变化；播放页未受影响。已知取舍：回退到「已滚动」列表时顶栏最终仍为收起态（展开压缩可视区与恢复滚动的嵌套滚动互相推回，延迟重置实测无效），与滚动位置一致、上滚即恢复，接受。lint + player/core:ui 单测绿。截图 /tmp/opencode/c6..c24。
- 2026-12-25：搜索页头部补修 + 顶栏全隐藏评估确认（用户问：顶栏现在全部隐藏吗、别人好像是缩小高度、搜索页没有变化）。核实：TingBiliTopAppBar 走框架 enterAlways，滚动时整条滑出（64dp 全隐藏）；「缩小」类 App 多为大顶栏→小顶栏（152/112→64dp），我们 Compact 已单行 64dp，再缩 48dp 仅省 16dp（约 4% 窗高）且违 M3 默认高、需自研部分收起行为，收益不成立——用户拍板保持全隐藏。真漏项是搜索页：自绘头部约 120dp（29%）且无任何收起。本轮补修：HomeScreen 新增 searchCollapse 比例（48dp 滚动行程）由根 Column 的 NestedScrollConnection 驱动，HomeTopHeader 叶子据此收缩（标题淡出收窄、留白 10→2dp、计数行 24dp→0），搜索框保留；inputFocused/showSuggestions 时禁用并复位，回顶路径（提交/双击回顶/下拉刷新）强制展开；非 Compact 比例恒 0。实测：手机横屏搜索页下滚标题与计数消失仅剩瘦搜索行、上滚恢复，聚焦编辑与键盘/快捷搜索正常；竖屏与平板横屏（vc36 包）滚动前后与改前一致。lint + home/player/core:ui 单测绿。截图 /tmp/opencode/e1..e8。
- 2026-12-25：播放页自适应改造 Phase 1-4 完成、Phase 5 收尾（独立活文档 `docs/PLAYER_ADAPTIVE_REFACTOR_PLAN.md`；提交 e847430f、e3157241、b2a2f9d7、ba9a65e1、a98a223e 及本次收尾 commit）。要点：拆 7 文件；判定单点收口到官方 480/600/840dp 断点；补 `COMPACT_NARROW` 窄矮窗滚动兜底覆盖老 16:9 手机横屏/小屏/窄分屏；补横屏左右挖孔安全区（systemBars ∪ displayCutout）、状态栏隐藏恢复原 `systemBarsBehavior`、弹层/全屏歌词状态迁移 `PlayerViewModel`（真机发现壳层双 NavHost 跨 600dp 丢 rememberSaveable，已记为后续独立项）；进度条与辅助项 48dp 触摸目标；紧凑横屏移除 128dp 固定预算改实测高度、大字体 1.3x/2.0x 复验；修正紧凑时间行左侧底色盖住进度线的问题。Phase 5 门禁：`assembleDebug`、`core:data/core:media/feature:player` 单测、`:app:lintDebug` 通过；真机 duchamp：竖屏/紧凑横屏 904×407/窄矮窗 568×320/模拟宽屏双窗格 1356×610dp 均正常，横竖屏 6 类弹层（更多/定时/章节/倍速/音质/信息）可开可关、播放/暂停/进度拖动/收藏切换通过、2.0x 横屏无重叠；当前曲目仅单条字幕轨，字幕切换入口按设计不显示（多轨 CC 未真机触发）；无平板在线，平板宽屏以 `wm density 320` 模拟；测试结束已恢复 `wm size/density`、`font_scale=1.0`、自动旋转/竖屏、暂停播放并返回桌面。
- 2026-12-25：手机横屏首页四 Tab 顶栏统一（用户反馈：收藏/历史下滚整条滑走后顶部出现暗青色带，搜索是缩小，希望四个页面统一成缩小）。排查：`TingBiliTopAppBar` 只设了 `containerColor = background`，M3 `scrolledContainerColor` 默认 `surfaceContainer`，收起时（`overlappedFraction > 0.01`）切到该色；纯黑主题 `background=#000000`、`surfaceContainer=#121212`，实测截图顶部整条为 `RGB(18,18,18)`（视觉贴黑偏青），深灰/动态取色带壁纸色相更明显。实施：`TingBiliTopAppBar` 新增 `compactScrollAway` 参数（默认 true 保持二级页收起），并显式设 `scrolledContainerColor = background`；收藏/历史传 `compactScrollAway = false`，矮窗改为 48dp 紧凑常驻单行顶栏（标题+动作为常驻，计数行仍随列表滚）；我的页矮窗拆出同款 48dp 紧凑常驻标题栏（标题+明暗切换），渐变用户头部作为下方滚动内容、去掉内部重复标题行与 statusBarsPadding；紧凑常驻路径把壳层共享 scrollBehavior 的 heightOffsetLimit 归零，避免无人设置限位时吞掉页面滚动。搜索页保持现有搜索框收缩。真机 duchamp 实测：横屏收藏/历史/我的下滚顶栏常驻、顶部状态栏与顶栏区域全为纯黑 `RGB(0,0,0)`、无 `#121212` 色带，列表/页面可正常滚动；横屏搜索仍收缩；竖屏收藏/历史 subtitle 回顶栏、我的渐变头部标题行恢复无重复；lint + player 单测绿。手机保持横屏停在收藏页供查看。
- 2026-12-25：横屏首页顶栏三次微调（用户对比四个 Tab 后拍板）：①收藏/历史 48dp 常驻栏仍偏高，搜索折叠后顶区为 36dp 搜索框+上下 2dp=40dp，且收藏/历史顶部还有约 28–30dp 列表计数行，合计多占约 36dp；改为 40dp 紧凑常驻栏（标题 titleMedium + 计数 inline 到同一行），列表 `count_header` 行移除（收藏 `headerOffset` 归零并同步修正来源定位下标，历史同样移除），动作节点用 `requiredHeight(48.dp)` 保持 48dp 触摸高度（实测「更多」可点区域 144px=48dp，纵向上下一共溢出 4dp）；②「我的」横屏固定标题栏与竖屏（标题在渐变头部内随内容滚走）不一致，恢复为横竖都随内容滚动，去掉横屏紧凑固定栏；③搜索保持不变。真机 duchamp 实测：横屏收藏/历史顶栏 40dp（含状态栏共 80dp、与搜索折叠后一致）、计数 inline 正常、更多菜单可开、列表滚动正常、2.0x 字体标题与计数不溢出（标题行高 40dp 内）；横屏我的滚动后固定栏消失、内容正常滚动；竖屏无变化。lint + player 单测绿。
- 2026-12-26：**全页面横竖屏适配完成**（独立活文档 `docs/ADAPTIVE_ALL_PAGES_PLAN.md` 记录逐页状态/问题/验收）。按 B→A→C→D 完成：B1~B5 首页推荐词/UP 主主页/备份恢复/登录+极验/视频详情（提交 `0f6b6eac`、`3cd3b2a8`、`c94d475c`、`1752636a`、`eb346d9b`）；A1~A4 顶栏大字体与评论标题上下文/通用弹层/共用组件（`38318a2f`、`900444a5`）；C1~C19 全 28 页面逐页加固（`f8192c28`，C5/C7–C11/C13–C16/C19 为回归验证）；D1 单一壳层（`0f8cbac0`：`MainTabsScaffold` 统一 `NavigationSuiteScaffold`、移除 `MainActivity` 手机分支重复 `AppRootNavHost` 与 `MainBottomNav`、统一横向+底部安全区、宽屏二级页 mini 全局常驻；真机验证跨 600dp 页面/Tab/评论列表/展开态保持，评论横屏继续加载不再提前结束）；D2 迷你条避让动态化（`5ae2ac48`：`MiniPlayerBar` 上报实测高度，壳层按 `max(76dp×fontScale, 实测高度+宽屏16dp)` 经 `LocalMiniPlayerClearance` 下发；1x/1.3x/2x 实测条高 234/270/365px，所有列表/设置页末项与定位按钮不被遮挡）；D3 最终包 28 页面全量真机回归（实测 27 页 + 登录页沿用 B4 证据，无 P0/P1/P2/崩溃/ANR）。门禁：各阶段定向单测/构建/`:app:lintDebug` 通过，D3 无代码改动。遗留非阻塞：B4 极验网页资源加载待换网络复测；折叠屏姿势按原计划搁置；设置页/列表页保留 840dp 居中限宽（2x 实测无需扩展宽度）。
