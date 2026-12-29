# 横屏 mini 播放器落位调研（设计调研留痕）

> 2026-12-29 制定。触发：用户反馈「竖屏 mini 挺好，横屏怎么看都别扭；尤其横屏设置页 mini 占右侧底部、当前页很难看」。
> 本文档只调研 + 给候选方案，不改业务代码、不替用户拍板。待确认问题见 §6，主智能体转达用户后另行立项。
> 关联：`docs/ADAPTIVE_REFLOW_PLAN.md` §2.3-7/§3、§9 裁决 4（2026-12-27 视频详情 H 右栏 mini 预留）；
> `docs/design/UI_DESIGN_SYSTEM.md` §6（mini 条口径，行 311/328）；`docs/design/MINE_LANDSCAPE_SWITCH_REDESIGN.md`（横屏我的三区壳）。

---

## 1. 现状证据（代码实测，非猜测）

### 1.1 宿主与壳结构

- 全站唯一壳 `MainTabsScaffold`（`app/src/main/java/cn/debubu/tingbili/navigation/MainTabsScaffold.kt:72-263`）：
  `NavigationSuiteScaffold`（:146）+ 内容 `Box`（:207-242）内并排 `AppRootNavHost` 与悬浮 mini。
  导航形态单点决策 `WindowLayout.kt:24,37`：Compact→底栏，Medium+→收起导航轨（`NAV_RAIL_WIDTH = 80.dp`，`MainTabsScaffold.kt:266`）。
- mini 存废单点：`showMiniPlayer = !onPlayerOrLogin && !playerBelowTop`（`MainTabsScaffold.kt:119-125`）。
  即：播放页/登录页不显示；栈内有播放页垫底的二级页不显示（防「播放页→二级页→mini→播放页」成环）；
  其余顶层页签页、压栈二级页、「我的」域设置子页**均常驻显示**。
- 「我的」域横屏三区时轨恒显（`mineDomainRail`，:89-97,106），结构 = 导航轨 80dp + 左面板（H 232dp / L 320dp＋）
  + 右详情单列滚动（`SettingsSplitShell.kt:102-138` 的 Row）；mini 盖在该内容 Box 的右下角，
  落点正压**右详情栏底部右段**。

### 1.2 横屏（宽屏轨形态）与竖屏（底栏形态）的差异 —— 这是别扭的根因

| 维度 | 竖屏 S（Compact 底栏） | 横屏/宽屏 M/L/H（导航轨） |
|---|---|---|
| 挂载 | `MiniPlayerOverlay`，`BottomCenter + fillMaxWidth`（`MainTabsScaffold.kt:223-230`） | `TabletMiniPlayer`，`BottomEnd + padding(16.dp) + width(320.dp)`（:231-239） |
| 样式 | `floating=true, bottomFlush=true`（`BottomNavWithCenterPlayer.kt:69-76`）：直角贴底栏上沿、与底栏连成一体 | **未传 `floating`** → 默认 `false`（`MiniPlayerBar.kt:103`）：`RectangleShape`、海拔 0、无阴影（:258-265），是一块贴着右下角的无圆角矩形块 |
| 滚动收起 | 有：壳层 `nestedScroll(miniPlayerVisibility.connection)`（:149）→ 上滑收起、下滑出现（`MiniPlayerVisibility.kt:21-31`），位移+淡出不改布局（`MiniPlayerBar.kt:196-207`） | **没有**：`TabletMiniPlayer` 不接 `visibility`，`scrollVisible` 恒默认 `true`（:314-336），滚动设置页时它一直杵在右下角 |
| 条高 | 封面 63dp + 顶 8 + 间隔 4 + 进度 3 ≈ **78dp**（1x；2x 随文字长高，`MiniPlayerBar.kt:181-183,267-277`） | 同 78dp，但宽仅 320dp；底部另带 16dp padding，壳层避让按「实测高 + 16dp」计（`MainTabsScaffold.kt:132-134`），基准 76dp×fontScale（`MiniPlayerClearance.kt:12`，`MainTabsScaffold.kt:131`） |

行为（两形态共用 `MiniPlayerBar`）：整条 `Surface(onClick=onOpen)` 点击进播放页（:213-214,330/65）；
播放/暂停 48dp 钮（:338-353）；条上上滑过阈值 `max(72px, 35% 条高)` 或快甩（≥500px/s）打开全屏（:209,238-257）；
**刻意不提供滑动关闭**——同曲无召回入口、进不去播放页，代价太大（:87-88；`MiniPlayerVisibility.kt:15`）。横屏轨形态因只剩 320dp 宽，上滑热区更小、且无滚动收起补位，手感与竖屏不一致。

### 1.3 与设置右栏滚动区的冲突（用户点名页）

- 设置三区壳把避让做在**容器层**：右栏 `Box(...).padding(bottom = miniClearance)`（`SettingsSplitShell.kt:125-131`），
  并把内层 `LocalMiniPlayerClearance` 置 0 防双倍（:132-135，注释 :34-35）。后果：右栏滚动视口被真实削掉约 94dp
  （条高 78 + 16，1x）——H 档可用高仅约 367–407dp，**约占四分之一**；且这条空白带横贯右栏整宽，
  mini 却只占其中右端 320dp，左段是无意义的空带、右端是无圆角矩形块，正是「占着右侧底部、页面难看」的结构成因。
- 其他双栏页（收藏/评论/视频详情等）多数只在滚动内容底部加 `contentPadding.bottom = MiniPlayerClearance`，
  浮条会盖住中间滚动位置的行（`ADAPTIVE_REFLOW_PLAN.md` §9 裁决 4 已记录视频详情 H 此症，并要求 H 右栏改为
  容器真实预留；设置页现行做法与该裁决同向，但视觉空带问题被放大）。
- 压栈页：非「我的」域压栈页 `layoutType=None` 时轨隐藏、但 mini 仍按 `showMiniPlayer` 规则显示（:205,221），
  宽屏同样走右下 320dp 浮块；「我的」域子页因三区壳轨恒显，形态与顶层页一致。

### 1.4 既往留痕

- `UI_DESIGN_SYSTEM.md:311,328`：现行口径为「宽屏右下浮动卡 320dp 不遮主行动 + `MiniPlayerClearance` 动态避让」；
  本调研结论若被采纳，需同步修订该行（本轮按任务要求不改现有正文）。
- `ADAPTIVE_ALL_PAGES_PLAN.md:130,133`（D1/D2 期）：曾按「宽屏横屏均显示 320dp 右下卡片」验收通过，
  属上一轮「不遮挡」门禁口径，未做横屏落位美学/滚动收起评估。

**一句话根因**：竖屏是「贴底栏上沿的通栏 docked 条 + 滚动可收起」；横屏被降格为「右下角 320dp 无样式矩形浮块 +
常驻不收起 + 设置页整宽空白带」，落位、样式、显隐三处同时与竖屏及内容栏脱节。

## 2. 官方依据

**先说清：官方没有 mini-player 条款。** 检索 Android 开发者文档与 M3 指南，未找到「mini 播放器在横屏应放何处」
的直接规范（Media3 `MiniController` 仅是组件本身——封面/元信息/播控/进度槽位，见
[Compose 中 Media3 UI](https://developer.android.google.cn/media/media3/ui/compose-material3)，不规定宿主落位）。
可引用的是相邻准则：

1. **持久性工具应 co-planar（同平面并排）、临时任务才 floating**——M3 Scaffold/Panes：
   「To stay accessible, persistent utilities like tool panels should be co-planar with primary content」；
   docked pane 通常钉在窗口底部（如 bottom sheet）；大屏上 docked 可转为 floating 或 co-planar，
   持续性播控属前者语境而非「悬浮小窗」。来源：[Scaffold – Material Design 3](https://m3.material.io/foundations/layout/scaffold/panes)。
2. **标准 bottom sheet 的官方用例就是音乐播放器**：「such as an audio player in a music app」，允许用户边浏览边播控；
   移动端全宽、Medium/Expanded 默认限宽并可覆盖、Expanded 可改 side sheet。
   来源：[Bottom sheets – Material Design 3](https://m3.material.io/components/bottom-sheets/guidelines)。
3. **自适应五问与窗格数**：Expanded（≥840dp，含手机横屏）推荐 2 窗格；控件型布局「allow the controls to reflow and
   content to reveal」；限宽只是护栏不是适配本身。
   来源：[Canonical layouts](https://developer.android.google.cn/develop/adaptive-apps/guides/canonical-layouts)、
   [Breakpoints – M3](https://m3.material.io/foundations/layout/breakpoints)、
   [Adapt layouts](https://developer.android.com/develop/ui/mobile/guides/layout-and-content/adapt-layout)。
4. **导航套件**：`NavigationSuiteScaffold` 按窗口尺寸在底栏/导航轨间切换，内容区 inset 由各屏自行负责，
   adaptive scaffold 不向内容 lambda 传 `PaddingValues`——常驻条若要「不占位悬浮」，各页必须自行避让，
   若要「占位」，应由壳层布局而非 overlay 实现。来源：[Build adaptive navigation](https://developer.android.google.cn/develop/adaptive-apps/guides/build-adaptive-navigation)、
   [NavigationSuiteScaffold API](https://developer.android.com/reference/kotlin/androidx/compose/material3/adaptive/navigationsuite/NavigationSuiteScaffold)。
5. **内容不可被遮挡**：edge-to-edge 下须确保 UI 不被系统条/浮层遮挡、关键操作可点；
   官方相邻表述针对系统栏，但「常驻条压住滚动内容中间行」属同类问题。
   来源：[Window insets](https://developer.android.google.cn/develop/ui/compose/system/insets)、
   [System bars](https://developer.android.com/design/ui/mobile/guides/foundations/system-bars)。

> 注意：Stream/Spotify 等为横屏大屏把播放器做成**右侧 supporting pane**（见 §3），与本项目「mini 条」不是同一物；
> TingBili 横屏已有双栏信息架构，mini 的问题是**残余常驻条**的落位，不宜照搬「再加一栏播放器」。

## 3. 行业对照（横屏/大窗形态）

| App | 横屏/大窗 mini 落位 | 是否常驻 | 遮挡处理 | 收起手段 | 证据强度 |
|---|---|---|---|---|---|
| Spotify（平板 2026 改版） | 播放侧栏成为右侧 co-planar 面板（横屏约占 2/5 宽：封面+播控+详情），底部导航保留；旧版为左侧置顶 now-playing 区 + 底部小条 | 展开播放时常驻侧栏，收起态回底部小条 | 面板占真实布局空间、与浏览区并排，不 overlay 遮挡 | 展开/收起面板二态 | 官方新闻稿 + 多家报道：[Spotify Newsroom](https://newsroom.spotify.com/2026-04-16/new-tablet-app-experience/)、[PCMag](https://au.pcmag.com/streaming-music-services/117173/spotify-overhauls-ipad-android-tablet-apps-to-help-you-be-a-better-dj)、[Android Police 2020](https://www.androidpolice.com/2020/08/14/spotify-gets-a-tablet-optimized-interface-for-android-tablets-and-chromebooks/) |
| YouTube Music | 手机/平板浏览态为**底部通栏 permanent miniplayer**（封面+标题左、播放/投放右）；平板Now Playing 为两栏（左播控 + 右 Up Next）；2025–26 改版加 dual-pane（封面/播控 + 下一首） | 常驻（2023 起 permanent 化） | 通栏 docked，内容区为其让高；Now Playing 大窗时升格为窗格 | 左右滑切歌；取消了「下滑清除队列」以避手势冲突，无滑动关闭 | [9to5Google miniplayer](https://9to5google.com/2023/06/29/new-youtube-music-miniplayer/)、[平板优化](https://9to5google.com/2022/02/11/youtube-music-tablet-ui/)、[2025 dual-pane](https://9to5google.com/2025/09/11/youtube-now-playing-2025-redesign/) |
| Apple Music（iPad） | MiniPlayer 底部常驻条，点按展开 Now Playing；官方支持页仅确认「可播/暂停/切下一首、点按展开」，未给出横屏几何细节 | 常驻 | 官方文档未述让位方式 | 左右滑切歌（标题区滑动） | 存在性可靠、几何细节证据弱：[Use the music player controls on iPad](https://support.apple.com/guide/ipad/use-the-music-player-controls-ipad9a4ba1e8/ipados) |
| QQ 音乐（HarmonyOS 大屏适配公开案例） | 横屏/大屏把底部导航收为**居中悬浮胶囊**，在其中**嵌入可折叠 Mini Bar**；播放页横屏左右分屏（封面+歌词） | 常驻但轻量、与导航合体 | 透亮材质 + 渐变减少遮挡；内容不被独立大浮块分割 | **滑动智能显隐**：向下浏览时导航+播放栏收起；悬浮控件跟随握持手 | 官方案例文（华为开发者联盟）：[QQ 音乐多设备适配实践](https://developer.huawei.com/consumer/cn/information/stories/1fe10e354b864ea2932fef31b62ced10) |
| 网易云音乐 | 未找到其横屏 **mini 条**落位的可靠公开证据；公开资料集中于横屏**播放页**本身（左右分屏：封面/播控 + 歌词/歌单） | —（mini 落位未证） | — | — | 设计师案例（播放页）：[Cloud Music Player Landscape Mode](https://www.kelyu.com/cloud-music-player-landscape-mode/)；mini 条落位如实标注未证，不推断 |
| Bilibili 官方 App | 未找到官方 App 横屏 mini 条位置的可靠公开证据（检索命中的多为第三方客户端的 PiP/小窗、网页版小窗，不能冒充官方手机 App 结论） | — | — | — | **未找到可靠公开证据**（不编造） |

行业共性（有证据者）：① 浏览态 mini 以**通栏 docked 或嵌入导航的合体条**存在，不做独立右下浮块；
② 大窗时播放升格为真实窗格（co-planar）而非放大浮块；③ 滚动时可收起（QQ 音乐）、或以手势让位（YTM 左右滑）；
④ 常驻条必然让出布局高度，不靠「盖住再滚过去」解决中间行遮挡。

## 4. 候选方案（本项目约束：轨 80dp + 左面板 + 右详情单列滚动）

记号：H = 手机横屏约 904×407dp（扣轨内容 824dp；我的域再扣左面板 232dp → 右栏约 591dp）；
L = ≥840dp 宽且高 ≥480dp。条高 1x 约 78dp（2x 更高）。

### 方案 A：全宽通栏 docked 条（壳层真布局，非 overlay）

- **结构**：轨形态时把 mini 从 `Box` overlay 改为 `NavigationSuiteScaffold` 内容列的底部真元素：
  内容区 `Column{ Box(weight=1){ NavHost }; MiniPlayerBar(fillMaxWidth) }`，占高 78dp、橫跨内容区整宽
  （不跨 80dp 导航轨）。视觉与竖屏同配方（可直角贴边或 `surfaceContainer` + 顶分隔线），播放键/进度线不变。
- **点击/返回**：与现状一致（点条进播放页、上滑打开、48dp 播/停）；返回路径不变。
- **冲突点**：设置三区——左面板与右栏同时变矮 78dp（H 高仅 367dp 可用 → 约 21%），
  左面板单滚动可接受、右栏滚动视口天然完整不再有「空带+浮块」；其余双栏页右栏同样受益
  （无需逐页 `MiniPlayerClearance` 假避让）。需同步收敛 `LocalMiniPlayerClearance` 语义（真布局后横屏应归 0，
  竖屏底栏形态保留现行悬浮+避让，或竖屏也一并改真布局——见 §6 确认项）。
- **代价量级**：中。`app/navigation` 壳 1–2 文件 + 设置壳 padding 归口调整 + 清单页避让复核；无新依赖、无路由变化。

### 方案 B：保留右下浮条，但补齐「滚动收起 + 悬浮样式」（对齐竖屏行为）

- **结构**：`TabletMiniPlayer` 改接 `MiniPlayerVisibility`（复用壳层 `nestedScroll`，:149 已挂但宽屏未消费），
  传 `floating=true`（圆角 `TingBiliShapes.large` + 3dp 海拔，按设计系统统一到 `floating` Token）；
  设置右栏容器 padding 或改为仅滚到底避让，避免整宽空带（保留容器预留但降低视觉存在：浮条样式化即可，
  或容器预留改回内容 padding——需与 H 详情裁决口径统一，避免中间行被盖）。
- **点击/返回**：不变；新增「上滑浏览时自动收起、下滑回看时出现」，与竖屏一致。手势上滑打开仍在条上。
- **冲突点**：静止阅读设置页时浮条仍在右下角（用户「难看」感只被缓解不被根除）；
  嵌套滚动是否从设置右栏/左面板冒泡到壳层 connection 需真机验证（左面板滚动与右栏滚动谁触发收起）。
- **代价量级**：小。`MainTabsScaffold.kt` 宽屏分支 + `SettingsSplitShell.kt` 避让口径 10–30 行级。

### 方案 C：藏入导航轨底部 mini 区（80dp 竖版迷你坞）

- **结构**：轨宽仅 80dp，完整条放不下：只能竖排「小封面 56dp + 播放键 48dp + 细进度」置于轨底
  （现轨底已有 `RailDarkToggleLeaf` 明暗钮占用，`MainTabsScaffold.kt:250-260`，需上下叠排或移位）。
  标题/章节/时间无法呈现，核心信息全丢。
- **点击/返回**：点封面区进播放页、点播钮切换；无标题可读性补偿弱。
- **冲突点**：与轨底明暗钮冲突；H 矮高时轨内空间紧张；深色/大字体下竖排易挤爆；无障碍标签需另设。
- **代价量级**：中大（新造竖版变体组件 + 轨底布局重排）。**不推荐**，仅作「彻底不占内容宽」的备选记录。

### 方案 D：仅顶层页签显示，压栈页/设置子页隐藏

- **结构**：把 `playerBelowTop` 规则泛化：目的地为压栈二级页（含我的域设置子页）时不组合 mini
  （顶层四页签仍显示，逻辑近 `isMainTabDestination`）。
- **点击/返回**：进播放页改走页内入口（列表行点播即进播放页的现行路径仍在）；设置页内无播控，
  暂停靠通知栏/回页签页/系统媒体控制。
- **冲突点**：设置页彻底清爽、右栏满高；但「设置中想暂停/看进度」失去应用内入口，是产品语义降级，
  须用户明确认可；且与现行「除播放/登录外二级页也常驻 mini」的既定决策（:117-118 注释）相悖。
- **代价量级**：小（谓词 + 单测）。作为「设置页隐藏」的议题**单列待确认**，不单独推荐为全局方案。

## 5. 推荐（待用户确认，不视为已决策）

**推荐组合 = A（L/XL 高 ≥480dp 通栏 docked）+ B 的滚动收起（H 矮窗继续用浮条但必须可收起）**，
D 作为设置页议题单列谈判，C 淘汰。理由：

1. 与官方相邻准则一致：常驻播控是 persistent utility，应 docked/co-planar 占真实布局，不应 levitate 压内容（§2-1/2）；
2. 与行业有证形态同向：通栏常驻（YTM/QQ 的合体条）或升格窗格（Spotify），无一家把浏览态 mini 做成右下独立浮块（§3）；
3. 治根：L/XL 高度充裕时通栏条的 78dp 占比可控，设置三区左/右栏等高变矮、空带与浮块同时消失；
4. H 矮窗（367dp 可用）若通栏占 21% 确实肉疼，故矮窗保留浮条但补齐竖屏既有的滚动收起，静止时靠圆角样式弱化存在感；
5. 竖屏（用户明确认可）**不动**——只改轨形态，风险面最小。

若用户更在意「设置页全高清爽」而非「设置页内可播控」，则改选 D（或 A+D：设置子页横屏隐藏、其余页通栏）；
若用户更在意改动面，则先落 B 作为第一步（半天量级），A 另行立项。

## 6. 待主智能体/用户确认（拍板前不得当作已决策）

1. **常驻范围**：横屏 mini 是否常驻？设置子页/压栈二级页是否隐藏（方案 D）？可否接受设置页内无播控（靠通知栏）？
2. **形态组合**：接受「L/XL 通栏 docked + H 浮条滚动收起」分档，还是全档统一一种？
3. **收起手段**：滚动收起是否足够？是否需要手动收起/展开钮（与现行「不提供滑动关闭」的既定理由冲突，见 `MiniPlayerBar.kt:87`）？
4. **竖屏是否连带**：竖屏维持现行悬浮贴底栏，横屏改真布局后 `MiniPlayerClearance` 双轨语义（横屏归 0、竖屏保留）可否接受？
5. **H 矮窗降级线**：高 <480dp 时浮条可否整条收起为仅封面+播放键的小坞？其触发条件是高度类还是内容宽？
6. **样式**：浮条圆角/海拔按 `TingBiliShapes.large` + 3dp 现行配方还是统一 `TingBiliElevation.floating`（6dp）？
7. **压栈页存废**：现行「播放页垫底则隐藏」外，视频详情/评论详情等压栈页横屏是否继续显示通栏条？

## 7. 落地验收要点（供后续立项执行包引用）

- 904×407（rotation1/3）与 1280×800 等效宽窗：设置三区（播放设置/外观/存储等子页）右栏滚动全程无浮块压行、
  无整宽空带；左面板滚动不受影响；返回键路径与现行一致（先收详情/弹层再退页）。
- 顶层页签（首页/收藏/历史/我的）横屏：mini 播/停 48dp 可点、点条/上滑进播放页、旋转保持曲目与展开态；无曲目时不占位（L/XL 通栏时内容区自动回全高，无 78dp 空行残留）。
- 2x 字体（fontScale 2.0）：通栏条随文字长高不裁切；H 浮条收起后不留可点透明区（`scrollVisible=false` 时禁交互已实现）；
  定位当前按钮不被条遮挡。
- 不得在壳顶层订阅播放进度（F4a 纪律）：订阅仍只在 `MiniPlayerSlot/TabletMiniPlayer` 叶子（`MainTabsScaffold.kt:309-312`）。

---

## 8. 候选 E 评估：贴边收缩、可拖动、点击展开（2026-12-29 追加，用户新提）

> 用户原话：「横屏可不可以做成一个贴边收缩，点击弹开的，可以滑动位置的组件呢中？」
> 本节只评估 + 写可实施规格，不替用户拍板；§6 原待确认问题中与 E 冲突者，在 §8.6 给出归并。
> A–D 原文（§4/§5）保留不动；被新证据修正的条目集中列在 §8.0，先读此处再读原文。

### 8.0 现行代码核对与勘误（以本轮实读为准，覆盖 §1/§4/§5/§7 的过时表述）

自 §1 写就后代码有改动，核对结论如下（行号为本轮实读）：

| 旧表述出处 | 现状（实读） | 影响 |
|---|---|---|
| §1.2「条上上滑过阈值打开全屏」、`§4A/B`「上滑打开仍在条上」、`§7`「点条/上滑进播放页」 | **已移除上滑打开**：`MiniPlayerBar.kt:79` 明文「点击打开全屏；不提供上滑打开或滑动关闭手势」，全文件无 `detect*DragGestures`，整条仅 `Surface(onClick=onOpen)`（:199-201） | A/B 的手势描述作废；现行打开路径只剩点击。竖屏「上滑打开已移除、点击打开保留」与用户说法一致 |
| §1.1/§1.2 宿主行号、`MiniPlayerBar.kt` 归属暗示在 `core/bili-ui` | 文件实际在 `app/src/main/java/cn/debubu/tingbili/navigation/MiniPlayerBar.kt`；`MainTabsScaffold.kt` 关键行基本未漂移（`showMiniPlayer` :119-125、内容 Box :207-242、竖屏 Overlay :223-230、宽屏 Tablet :231-239、轨底明暗钮 :250-259、轨宽 :266、叶子订阅纪律注释 :309-312） | 仅出处订正，结论不变 |
| §1.2「横屏没有滚动收起」 | 仍成立：`TabletMiniPlayer`（:314-336）调用 `MiniPlayerBar` 时不传 `scrollVisible`/`floating`，恒默认 `true/false`（`MiniPlayerBar.kt:94-95`）；竖屏仍有（`BottomNavWithCenterPlayer.kt:32-33,70` 传 `floating+bottomFlush+scrollVisible`，壳层 `nestedScroll` 在 `MainTabsScaffold.kt:149`） | B 方案「补齐滚动收起」前提前提不变 |
| §1.3 设置右栏避让（原引 `SettingsSplitShell.kt:125-135`） | 现行 :125-135，右栏容器 `padding(bottom=miniClearance)`（:130）、内层置 0（:132-135）未变 | E 若落地，此 94dp 整宽预留带可整段移除（见 §8.5 代价） |
| §1.2 样式行「`MiniPlayerBar.kt:258-265` 海拔 0」 | 现行形状/海拔在 :218-225（`!floating→RectangleShape`、`shadowElevation if floating 3.dp else 0`），宽屏仍走默认矩形 | 仅行号漂移 |

另：§4 方案 B 写「设置右栏容器 padding 或改为仅滚到底避让」——E 的代价评估（§8.5）确认：E 与 A 并存时横屏 `MiniPlayerClearance` 语义需整体收敛，不是一处 padding 的小事。

### 8.1 E 定义（可实施规格）

**适用范围（初步推荐）**：仅轨形态（Medium+ / 横屏宽窗）启用；竖屏 S 维持现行通栏浮条（用户明确认可竖屏，本轮不动）。存废谓词沿用 `showMiniPlayer`（`MainTabsScaffold.kt:125`），播放页/登录页仍不显示、播放页垫底仍隐藏。

**收缩态（贴边坨，初步推荐版）**

- 形态：竖排胶囊，紧贴**内容区右边缘**（壳内容 Box 右缘，`MainTabsScaffold.kt:207-242`，已扣 `shellInsets`），自由角（左上角/左下角）圆角 `TingBiliShapes.large`、贴边侧直角，`surfaceContainer` + `floating` 海拔 3dp（与现行浮条配方对齐，`MiniPlayerBar.kt:221,225`）；
- 尺寸量级：视觉 **64dp 宽 × 88dp 高**，整坨即触控热区（≥48dp 下限，见 §8.2）；
- 内容自上而下：封面缩略 48×48dp（方形裁切、`TingBiliShapes.small`）→ 播放状态字形 20dp（播放/暂停图标，仅状态指示、**不可单独点**；加载时换 `CircularProgressIndicator` 20dp，口径同条版 :290-315）→ 底部 3dp 进度线（宽 48dp，`primary`，与条版进度线同配方）；
- 备选 E-a「纯图标坨」：48×48dp 圆钮，仅音乐图标 + 状态点。占用最小，但无封面辨识、无曲目信息，可发现性差，不推荐；
- 备选 E-b「半条坨」：贴边伸出 160×56dp 横条（封面 + 可点播/停键需 48dp，挤）。辨识最好但遮挡回升、与右栏行尾控件冲突面最大，不推荐。

**展开态（初步推荐）**

- 点收缩坨 → 在同一边缘位置原地展开为现行宽屏条的浮动版（复用 `MiniPlayerBar(floating=true)`，320dp 宽、78dp 高量级），右缘与内容区右缘平齐（内缩 12dp），垂直中心对齐收缩坨中心并钳制在安全区内；
- 展开条内既有交互不变：播/停 48dp 钮、点条面进播放页（`onOpen`，:200）；
- 收起：点展开条外的收缩坨手柄/坨本体复位键、点条外空白区、或拖回贴边坨形态（见 §8.2）均可收起；**切页签/换目的地自动收回收缩坨**（状态在壳层，防在设置页展开状态带到下一页）；
- 备选「直进播放页」：点坨一步进全屏播放页。省一次点击，但立刻离开当前页、暂停需在播放页内操作，与 E「不离页播控」的诉求相悖；§8.6 列为待拍板 Q2。

**贴边选择**

- 默认且 v1 唯一：**右边缘**。理由：① 与现行宽屏落位（`BottomEnd`，:236）同侧，用户已熟悉；② 左边缘已被占用——导航轨 80dp + 轨底明暗钮（`BottomStart` 覆盖层 :250-259，热区 80dp 宽居中），我的域左面板（232dp）底部是账号登录/退出卡（`MeLandscapePanel.kt:78-83` 整块单滚动置底），左贴坨必然压轨底钮或在左面板滚到底时盖登录卡；③ 双手横握时右拇指可达性通常不弱于左。左边缘不进 v1；
- 不贴顶/底边：底边与现行避让/安全区纠缠，顶边压顶栏动作区（`TingBiliTopAppBar` 右侧图标），均排除。

**拖动范围两子版本**

|  | E1 只沿边拖 + 吸附（推荐子版本） | E2 全屏自由拖 + 松手吸附最近边 |
|---|---|---|
| 拖动 | 坨仅沿右边缘上下移动，跟手限于边带内；松手停在落点高度并轻量吸附（可选吸附到最近的 1/3、1/2、2/3 档位或自由停） | 二维自由拖至任意位置；松手吸附最近的左/右边缘（PiP 式，§8.4），吸附动画带坨滑回边缘 |
| 冲突：右栏滚动 | 坨压右缘 64dp 带，与右栏滚动条/行尾开关·箭头同区；向下拖坨与右栏滚动争手指——但争的只是坨足迹内起点，坨外照常滚，可接受 | 拖动中穿越任意窗格；落点可在屏幕中部压正文/按钮；吸附回边时横穿内容，动画干扰大 |
| 冲突：设置页按钮 | 坨可停在右栏任意高度，用户可自行挪开避让底部危险区按钮（存储页清空区等）；但默认停位若在下半区仍可能压行尾控件——默认停位取中下部（见 §8.6 Q3），且可被用户拖走是 E1 相对 B 的核心收益 | 同左，且可能停在左面板/中部卡片上；吸附左边缘时直接压左面板底登录卡或轨底明暗钮（见上），风险具体 |
| 冲突：双栏/三栏结构 | 坨恒在内容区最右缘，不跨窗格分隔线；三区右栏、双栏右窗格的足迹恒定在右缘带，纵向位置是唯一变量 → 状态与避让推理简单 | 可跨左面板/右栏分界落位，落位窗格语义不清；「吸附最近边」在三区结构下距左缘近的落点会被吸到轨左缘（80dp 轨上）还是内容左缘（左面板左缘）无定义，必须额外裁决 |
| 冲突：鼠标/触控板 | 鼠标拖动靠 hover 发现性差；触控板双指滚动压在坨上应滚内容而非移坨——单指针拖动判定（§8.2）天然排除双指 | 同左，且自由拖更易误移 |
| 代价量级 | 中：新拖动手势 + 状态（边固定、比例一维） | 大：二维拖动 + 吸附边判定 + 三区落位语义 + 左边冲突处理 |

### 8.2 手势规格

- **点按 vs 拖动判定**：用 `detectDragGestures`（其回调在超过系统 `touchSlop`，量级约 16–18dp，后才进入拖动态）；位移未过阈值且抬手时坨仍在原位 → 判点按（收缩坨点按=展开；展开条点按走既有 `onOpen` 进播放页，坨热区与条面热区不重叠）。未加速度甩动判定：甩速不改变落点规则（落下即停），避免甩尾误判；如后续做「甩向边缘收起」，须另立规格（本轮不引入）；
- **跟手与落点**：拖动态坨以抓取点偏移跟随手指，钳制在内容区安全界内（E1：仅纵向，横向恒贴边）；松手动画回落/吸附 200–250ms（对齐现行滚动显隐 `tween(250)`，`MiniPlayerBar.kt:189-191`），尊重系统减弱动效（动画时长倍率 0 时瞬时落位）；
- **自动收起：推荐不做定时收起**。展开条静止后自动变回坨，等于用户读设置时播控凭空变小、且「刚点开又收起」的惊吓感；PiP 的 stash 是用户主动拖到边缘触发，非定时。坨本体也不做「呆久了缩成半截 stub」（PiP 式半截藏边）：stub 可见部 <48dp，须靠不可见触控扩热区或破 48dp 下限，可达性与可发现性双输，列为 v2 可选；
- **多指/滚动冲突**：第二指落下（或指针数 >1）立即取消本次拖动，坨动画回拖前位且不触发点击；坨外滚动（含触控板双指）完全不受影响；E1 纵向拖与右栏纵向滚动同轴竞争——仅当手势起点在坨内且过阈值时坨获胜，坨外归右栏，符合「抓部件移部件」的通用预期；
- **键盘/焦点/TalkBack**：坨须为可聚焦语义节点。推荐标签模板（沿用文案原则新拟，上线前过文案审）：
  - 收缩态：`「迷你播放器，已暂停/播放中：〈章节名〉。点按展开播放控制」`，自定义动作：`展开`、`播放/暂停`；
  - 展开态条沿用现行条面语义，自定义动作追加 `收起`；
  - 位置移动给 TalkBack/键盘路径：自定义动作 `上移`/`下移`（每次移动 1/8 可用高）——拖动-only 的位置在 TalkBack 下不可达，不给动作则等于无障碍回归。量级：2 个语义标签模板 + 3–4 个自定义动作，不引入新页面文案；
  - 焦点键：坨聚焦时方向键上/下移位、Enter/Space 展开/收起（与自定义动作同效）；
- **热区下限**：全部交互热区 ≥48dp（坨视觉 64×88 本身达标，不需要透明扩边）；禁用模态弹层时坨热区整体停用而非缩小（见 §8.5 注）。

### 8.3 状态记忆

| 方案 | 位置恢复 | 旋转/改窗宽/折叠 | 代价 |
|---|---|---|---|
| 持久化（DataStore） | 边（E1 恒右，可省）+ 沿边比例 `fractionY`（0–1）+ 展开态，跨启动恢复 | 恢复按比例计算：`y = topInset + fractionY × (可用高 − 坨高)` 后钳制，窗宽变化（E1）无影响；折叠内↔外屏高变自动重钳 | 需 `playback-data-dev` 在 `PreferencesRepository`（`core/data/.../datastore/PreferencesRepository.kt:47`，DataStore 文件 `tingbili_prefs`）加 2 个键（比例 Float + 展开 Boolean）与读流；**不涉 Room 迁移**。纪律：壳顶层不订阅（F4a），由坨叶子组件 collect（学 `TabletMiniPlayer` 叶子模式，`MainTabsScaffold.kt:309-312`）。展开态是否持久化存疑：冷启动直接展开，与「安静默认」相悖——若持久化，建议只存位置、展开态不存（启动恒收缩） |
| `rememberSaveable`（推荐 v1） | 本任务存活期内保比例+展开态，杀进程/全新启动回默认位 | 同上按比例恢复；旋转不丢（Saveable 跨配置变更） | 零数据层牵连，仅 `compose-ui-dev`；代价=冷启动重新找位置（默认位若停在不碍事处，可痛性低） |
| `remember` | 旋转即丢回默认位 | 不满足「旋转是核心横屏场景」的连续性要求 | 淘汰 |

比例而非绝对像素是硬要求：H 367dp 与 L 800dp 高差一倍有余，存像素在折叠/旋转后必然越界或贴顶。

### 8.4 行业先例核实（本轮检索，找不到的如实标注）

- **QQ 音乐悬浮胶囊——核实后修正旧印象**：华为开发者联盟官方案例证实其机制是「底部导航收为居中悬浮胶囊 + 内嵌可折叠 Mini Bar（展开/折叠二态）」+「向下滑动浏览时导航栏与播放栏随之收起」的**滚动驱动显隐** + 系统握姿识别让悬浮控件跟随握持侧[1][2]；**没有找到用户手动拖动贴边/自由拖浮坨的证据**。结论：QQ 先例支撑的是「可折叠 mini + 滚动收起」（≈B 的强化版）而非 E 的手动拖动；E 的手动拖真祖是 PiP（下条）。另：其「随手而动」靠系统传感器，非用户拖位——本项目无此系统能力，不可比照宣传；
- **Facebook Chat Heads——常见说法需修正**：不是「被用户抛弃而下线」。可靠证据（Android 开发者官方博客 Messenger 团队访谈，2020-06-17[3]）：Messenger 弃自研 `SYSTEM_ALERT_WINDOW` 悬浮实现、转 Android 11 Bubbles API，官方理由是「在 Activity 之外托管复杂 Android UI 难以实现与维护」，迁移后更简单可维护；Bubbles 形态本身保留拖边/滑动与拖到底部 X 关闭[4]。对 E 的教训收窄为二条：① 浮层宿主的技术债真实存在——但 E 是**单 Activity 内 Compose 同窗兄弟节点**（与现行条同宿主，`MainTabsScaffold.kt:207-242`），不踩 SAW 坑，只承担应用内覆盖的拦截面，教训弱相关；② Bubbles 的「拖到 X 关闭」与 TingBili 既定「不给关闭入口」相悖（同曲无召回，`MiniPlayerVisibility.kt:15`；`MiniPlayerBar.kt:79`），E 不得引入拖拽关闭，自行发明的「甩出屏幕消失」尤忌；
- **Android PiP 窗口——最直接官方先例**：官方文档证实：可任意拖动；Android 12 起拖到左/右边缘 stash（半藏边停靠），点可见部或拖出 unstash；单点出控制菜单、双点在 min/max 尺寸间切换[5][6]。框架源码亦证实 PiP 以 snap fraction（比例）保存贴边位置、菜单显隐后按比例恢复[7]。借鉴点：贴边停靠词汇、比例恢复（§8.3）、「点可见部即唤回」。不可借鉴点：PiP 是系统独立窗口、可越出 App 压在别的应用上，E 是应用内组件且始终压在自己页面上——PiP 的「拖走躲开一切」自由度在应用内不存在，E2 的任意落位只是本页内挪窝；
- **Spotify / YouTube Music 不用可拖浮坨（推断，注明）**：基于公开形态推断、非官方声明——二者横屏走「通栏 docked 条」或「co-planar 侧面板占真实布局」（§3 有证），其导航/面板体系以窗格共面为骨架；可拖浮坨与该骨架的结构性冲突是：浮坨压住窗格内容行尾动作、且无法被窗格让位逻辑推理（§2-1「persistent utilities should be co-planar」）。此条为结构推断，未找到其官方解释原文。

[1] QQ 音乐 HarmonyOS 多设备适配实践（华为开发者联盟）：https://developer.huawei.com/consumer/cn/information/stories/1fe10e354b864ea2932fef31b62ced10
[2] HdsTabs/MiniBar 设计文档（折叠=圆形按钮、宽屏跟手）：https://developer.huawei.com/consumer/cn/doc/doccenter-ux-design/bottomtab-0000001956787789
[3] Android Developers Blog, Messenger and Conversations (2020-06-17)：https://android-developers.googleblog.com/2020/06/messenger-and-conversations.html
[4] XDA, Messenger chat heads switch to Android 11 Bubbles API (2020-06-04)：https://www.xda-developers.com/facebook-messenger-chat-heads-switch-android-11-bubble-notifications-api/
[5] Android 开发者文档 · Use picture-in-picture：https://developer.android.com/develop/ui/views/picture-in-picture （stash/拖动/单双点交互节）
[6] Android 设计指南 · Picture-in-picture：https://developer.android.com/design/ui/mobile/guides/home-screen/picture-in-picture
[7] AOSP frameworks/base PipTouchHandler/PipController（snap fraction 恢复语义）：https://android.googlesource.com/platform/frameworks/base/+/1185b830f5db9cf6bd4cac75cc660c1edb90e8be/libs/WindowManager/Shell/src/com/android/wm/shell/pip/phone/PipTouchHandler.java

### 8.5 同表对比 A/B/D/E 与推荐排序修订

记号沿用 §4：H 扣轨后内容约 824×367dp，条高 1x 约 78dp；设置右栏现预留约 94dp（条高+16，`MainTabsScaffold.kt:132-134`）。

| 维度 | A 通栏 docked | B 浮条+滚动收起 | D 子页隐藏 | E1 沿边拖坨（推荐子版本） | E2 自由拖坨 |
|---|---|---|---|---|---|
| 静止占用 | 真布局 78dp × 内容整宽 | 320×78dp overlay（滚动时可收起） | 子页 0 / 页签页同现状 | 64×88dp 右缘 overlay，无布局预留 | 64×88dp 任意位 overlay，无布局预留 |
| 展开占用 | 同静止（恒展开条） | 同静止 | — | 320×78dp overlay 浮条 | 同 E1 |
| 设置页观感 | 左右栏等高变矮 ~21%（H），无空带无浮块；L/XL 可接受 | 右下浮块仍在（样式化后弱化），预留带仍需 | 右栏满高、最干净 | 右栏满高，右缘一个小坨；**唯一兼得「满高+页内暂停」的组合** | 同 E1，坨位置不受控时可能停中部更显眼 |
| 实现代价量级 | 中（壳层真布局+清 `MiniPlayerClearance` 横屏语义） | 小（宽屏分支接 `visibility`+`floating`，§4 已估） | 小（谓词+单测） | **中大**：新坨组件+拖动/吸附手势+语义/键盘路径+壳层状态；且须逐页审计横屏 `MiniPlayerClearance` 消费方后才能移除设置预留带（`SettingsSplitShell.kt:130` 与多页 `contentPadding.bottom`），漏一页即出现「坨压行」回归 | 大（E1 全部 + 二维拖/吸附边/三区落位语义） |
| 遮挡风险 | 无（真布局） | 中（盖右栏行中段，裁决 4 旧症） | 无（子页） | 低-中（64dp 边带，位置可由用户拖走即其卖点；但默认位仍可能压行尾控件） | 中（可停任意处含正文/按钮上） |
| 误触风险 | 低 | 低 | 无 | 中（点/拖歧义靠阈值化解；边带拖动与右栏滚动起点竞争） | 中高（滚动误拽坨、松手被吸走横穿内容） |
| 可发现性 | 高（恒为完整条） | 高 | 中（离开子页才有播控） | 中低（坨是新形态，封面缩略+状态字形可助辨识；首次启动需默认位显眼，勿配 stub 藏边） | 中低（同 E1，且坨位置漂移更难找） |

补充一条 E 共性风险（A/B/D 无）：坨与展开条是壳层 Box 中 NavHost 的**兄弟节点**（:213-241 同位置），z 序压过页内 BottomSheet/Dialog 的 scrim 区——用户在设置子页开步长弹层等模态时，坨会浮在蒙层之上可点，属行为异常。v1 规格须含：模态路由/弹层打开期间坨自动收起为仅显示且禁交互（或隐藏），恢复后按记忆状态复原。现行条也有同结构但坨更小、且「压蒙层上点播控」不易被注意到点到——E 展开条面积同现行条，此风险与现行持平，不新增等级，仅须写入验收。

**推荐排序（修订 §5，原推荐不删除、以下为更新后结论）**：

1. **维持 §5 主推荐：A（L/XL 通栏 docked）+ B（H 浮条滚动收起）不变，排第 1。** 不因用户提 E 而改结论：A 在结构上消灭遮挡（真布局），与官方 co-planar 准则及有证行业形态（通栏/窗格，§8.4）同向；E 只是把遮挡缩小到 64dp 边带并交给用户拖动管理，治标且引入新学习成本与全站避让审计面，代价量级高于 A+B 之和的一半以上；
2. **E1 升为正式备选第 2，且为 H 矮窗的最强挑战者**：H 档 367dp 可用高下，A 占 ~21% 确实肉疼，A+B 组合里 H 走的正是 B 浮条（§5-4）——E1 在 H 档是唯一能同时给到「右栏满高 + 页内播控」的方案。若用户拍板走拖拽路线，**只认可 E1 胜过 A 的 H 档部分**；全档统一 E1（L/XL 也改坨）不推荐——L/XL 高度充裕，坨的收益消失而播控信息（标题/章节/时间）损失实存；
3. **A+E1 混合式（L/XL=A 通栏、H=E1 贴边坨）列为可选组合**：桌面上最优，但全站多一种形态、多一套验收矩阵，复杂度须用户知情后选择，设计侧不默认推荐；
4. D 降为第 3（仅当用户选择「设置页宁可无播控」时启用，与 §5 原立场一致）；E2 第 4（自由拖在三区结构下落位语义未定义、左吸附冲突具体，不值得为其买单）；C 仍淘汰。

### 8.6 仍需用户/主智能体拍板（压缩至 4 题，每题附设计推荐；拍板前均为备选）

原 §6 七问归并：Q1（常驻范围）→ 被 Q2/Q3 吸收（选 E 即默认常驻至坨）；Q2（形态组合）→ Q1；Q3（收起手段）→ Q3；Q4（竖屏连带）→ 本轮已定竖屏不动，不再列问；Q5（H 降级线）→ Q1/Q3；Q6（样式 Token）→ E1 坨沿用现行 `floating` 配方（`TingBiliShapes.large`+3dp，`MiniPlayerBar.kt:221,225`），实现级细节不单列；Q7（压栈页存废）→ 沿现行 `showMiniPlayer` 谓词，不单列。

1. **拖动范围：E1 沿边拖（推荐）还是 E2 全屏自由拖？** 推荐 E1：左吸附落位在三区壳下无定义且压左面板底卡/轨底钮（§8.1），E2 的自由度在本项目窗格结构里兑现不了 PiP 的价值。
2. **收缩坨点击展开目标：展开为播控横条（推荐）还是直进全屏播放页？** 推荐横条：保留当前页上下文、可页内暂停；直进播放页一步更快但每次播控都要离页（同现行条面点击语义，用户已接受的只是「条面」那一次）。
3. **默认锚点与自动收起：默认停右缘纵向比例约 0.65（中下部、避顶栏与底安全区）+ 仅手动收起、无定时收起（推荐）？** 备选：默认贴右下角（与现行 `BottomEnd+16dp` 习惯位一致，但正压右栏底部动作区）；备选：展开条静止 N 秒自动变回坨（不推荐，理由 §8.2）。
4. **位置是否跨启动记忆：`rememberSaveable` 仅本任务期（推荐 v1）还是 DataStore 持久化（含展开态与否）？** 推荐先 Saveable：旋转/折叠已覆盖（按比例恢复），冷启动回默认位；若真机试用后「每次重拖」投诉成立，再立项持久化——届时牵连 `playback-data-dev` 在 `PreferencesRepository` 加 2 键（`core/data`，无 Room 迁移），坨叶子 collect（不动壳顶层订阅纪律）。

### 8.7 若立项 E1 的验收要点（供后续执行包引用，补 §7）

- 904×407（rotation1/3）与 1280×800：设置三区右栏满高滚动无预留空带；坨拖至上/下限不越安全区、不压轨底明暗钮与顶栏动作；坨停任意高度时右栏行尾开关/箭头在坨外可点、被压处可拖坨避让后可点；
- 点/拖判定：短点展开、<阈值微抖不展开、拖动后落点与松手吸附动画 200–250ms 且方向锁定 E1 纵向；双指取消拖动不触发点击；坨外滚动全程不受坨影响；
- 状态连续：旋转 L↔H、改窗宽、折叠内↔外屏后坨按比例回位不越界；切页签展开态自动收坨；切歌坨封面/状态字形/进度线同步；模态弹层打开时坨不可点（§8.5 注）；
- 无障碍：TalkBack 全程可达坨（展开/收起/播放暂停/上下移自定义动作读出）、键盘方向键移位、热区 ≥48dp、2x 字体下坨内容（封面+字形+进度线）不裁切且热区不缩水；
- 订阅纪律不变（F4a）：进度仍只在坨/展开条叶子 collect，壳顶层零播放订阅新增。

---

## 9. 网页原型与拍板指引（2026-12-29 追加；§1–§8 结论不变）

### 9.1 原型路径与统一编号

- 原型：`docs/prototype-landscape-mini/index.html`（单文件、零外部依赖、双击可开；沿 `docs/prototype-mine-portrait` 单文件惯例）。舞台按 904×407dp 等比缩放（窗口变小整体缩、不裁切），复刻横屏「我的-设置」三区：左导航轨（四签 + 轨底明暗钮）+ 左面板分组行 + 右详情「播放设置」单列可滚动内容。**鼠标拖动即等价触摸拖动**；所有按钮只改原型内状态，不接真实数据/登录/路由。
- 四形态统一编号（原型、后续立项与汇报一律用此编号）：**现状**（§1 右下 320dp 无圆角浮块常驻 + 右栏整宽 94dp 预留空带）/ **A**（§4 通栏贴底真布局，原型占高约 72dp）/ **B**（§4 右下浮条 + 滚动收起）/ **E1**（§8.1 贴边坨推荐子版本）。原型控制条另含：H（904×407）/ L（1200×641 宽窗高档）档位切换、深/浅色整页切换、E1 兜底按钮（展开/收起/上移/下移/重置位置）。

### 9.2 用户已预选的 E 子项（原型已按此实现，拍板时无需重问）

1. 拖动范围 = **E1 沿右缘纵拖 + 松手吸附**（§8.6-Q1 已收敛到 E1；原型：跟手纵移、松手吸附最近档位、拖放带回弹过渡）；
2. 点坨展开目标 = **弹开横条播控**（复用横条形态：播放/暂停、上一首/下一首、进度、点条面进播放页示意），不是直进播放页（§8.6-Q2）；
3. 默认锚点 = **右缘约 65% 高**、收起为**手动收起**（收起钮/点条外）、**无定时自动收起**（§8.6-Q3，原型坨默认停 65%、静置不自动变小）；
4. 点击/拖动判定：位移过阈值（原型 12dp 舞台坐标）才进入拖动态且不触发展开，未过阈值抬手判点按弹横条。

### 9.3 拍板还剩下什么（待主智能体转达用户）

1. **整体方向：A+B（§5/§8.5 主推荐：L/XL 通栏 docked + H 浮条滚动收起）还是 E1（全档贴边坨）？** 或 §8.5 的 A+E1 混合式（L/XL=A、H=E1）。原型对比点：A 在 H 被条压矮 vs E1 右栏满高、坨压行尾需手拖避让；请在原型 H 与 L 两档各看一遍再选。
2. **若选 E1：是否接受位置记忆仅会话内（`rememberSaveable`，冷启动回 65% 默认位）？** §8.3/§8.6-Q4 的推荐 v1 是仅会话内；若不接受、要求跨启动记住，则需另立项给 `PreferencesRepository` 加比例键持久化（由 `playback-data-dev` 承担，原型「重置位置」按钮即为演示回默认位）。
3. 其余 §6/§8.6 问题不因本原型改变：竖屏不动、存废谓词沿现行、模态打开时坨禁交互等待落地时写入验收（§8.5 注）。

### 9.4 若选 A 时的 H 档降级说明（拍板前必读）

- A 在 H（904×407，有效高约 407dp）下通栏条占真实布局高约 72–78dp，左面板与右详情同步变矮 ≈18–21%：滚到底最后一行完整可见、无空带无浮块，但首屏露出的设置行明显变少——这是 A 在矮窗的真实代价，原型切到 H 档即可见。
- §5 原组合里 H 本就不走 A 而走 B 的浮条+滚动收起；若拍板「全档统一 A」，H 档需接受上述挤压，或在 H 另定降级（例如 H 仍浮条化，实质回到 A+B 分档）。原型 L 档（1200×641）下 A 占比回落到约一成，可直观看到「L 宜 A、H 肉疼」的分界。

---

## 10. 实施收尾（2026-12-29，用户拍板 E1 全量后落地）

> 本节为终局收尾：§5/§8.5 的设计推荐排序与 §9.3「待拍板两问」至此均被用户决议取代，保留作历史记录、不再作为待决口径。下文与 `ADAPTIVE_REFLOW_PLAN.md` §9「横屏 mini 播放器 E1 全量」条及代码审查结论一致。

### 10.1 用户拍板：E1 全量（覆盖 §9.3 待拍板两问）

- **整体方向已定：E1 全量贴边坨**，不走 A/B/D，亦不走 §8.5-3 的 A+E1 混合式。§9.3-1（A+B 还是 E1/混合式）以本决议为准：全档统一 E1。
- **位置记忆已定：仅会话内 `rememberSaveable`**，不落 DataStore/Room。§9.3-2 就此关闭：冷启动回默认位（右缘约 65% 高），旋转/折叠按比例恢复；跨启动持久化不在本期范围，后续如投诉成立再另立项（§8.3 持久化行）。
- **五子项（用户已拍板，§9.2 预选全部坐实）**：①沿边纵拖（E1），非 E2 全屏自由拖；②点击弹横条播控（复用 `MiniPlayerBar(floating=true)`），非直进播放页；③默认右缘约 65% 高；④手动收起（显式钮/切页自动收坨），无定时自动收起、无拖拽关闭；⑤`rememberSaveable` 会话内记住比例与展开态（壳根单点存活，条件卸载不丢，折叠/旋转按比例重钳）。

### 10.2 落位规格与最终形态（实现终值）

- **坨：64×88dp 竖胶囊**贴右缘（右直角 + 左 `large` 圆角、`surfaceContainer`、3dp 海拔；封面 48dp 缩略 + 20dp 状态字形/加载圈 + 底部 48dp 宽 3dp 进度线，无文字、字体免疫），继承现行 mini 浮条配方（`TingBiliShapes` + M3 表面色），封面/进度口径与横条共用 `MiniPlayerBar` 抽出的 helper。
- **展开条：320×78dp**（`MiniPlayerBar(floating=true)` 量级），右内缩 12dp、坨中心对齐 + 双向钳制（高于可用高时贴顶）；点面进播放页；展开态不可拖；收起 affordance 为坨叶子外层显式钮（48dp，「收起迷你播放器」）。
- **拖动/吸附**：`detectVerticalDragGestures` 跟手纵移、过 `touchSlop` 才进拖动态（未过抬手判点按，与 §8.2/§9.2 一致——微抖按规格判点按，见 REFLOW 上条方案权衡②）；吸附 1/8 档、松手就近、中点向上（纯函数锁定）；松手动画 `tween(225ms)`；第二指/系统取消回原位（`onDragCancel` 瞬跳回原值，见 §10.4 偏差登记）。
- **默认位与内缩**：默认 `fractionY=0.65`；右缘内缩常量 `LANDSCAPE_BLOB_EDGE_INSET_PX=0`（集中于政策文件，真机证争指后再调 4–8dp 当量）；右缘已吃壳 `shellInsets`（Horizontal ∪ cutout），不另避让正确侧。
- **模态禁交互**：`SheetOverlayHost` 以计数 CompositionLocal 发信号，打开模态弹层期间强制坨态且 pointer/focus/semantics 全禁、已 hoist 的展开态不改写，关闭自动恢复（独立窗口 Dialog 不走此计数，其窗口层级天然压宿主之上）。
- **clearance 预期变化**：轨形态 `MiniPlayerClearance=0`（竖屏公式逐字保留不变）——设置三区右栏整宽预留带消失、满高滚动；定位钮轨形态按 12dp 贴边落位（对应归 0 后的落位口径）。
- **播控语义不变**：现行条无上下首钮，本轮未新增（竖/宽同口径只有播放/暂停钮），坨/条共用播停与进度 helper；切歌同步、2x 字体下坨无字免疫、展开条沿现行 `IntrinsicSize` 长高并按实测高钳制。

### 10.3 三关结论（与 REFLOW §9 本条一致）

- **GATE_PASS**：550 条单测全过（含点名 `LandscapeMiniBlobPolicyTest` 18 + `LandscapeMiniBlobTest` 9 + `NavigationTest` mini 13）、`lintDebug` 0、`assemblePerfDebug` R8 过；中途三轮编译错均已修（历史事实）。
- **DEVICE_PASS（核心直测）**：展开 320×78、播/停翻转、点面进播放页、BACK 自动收坨、显式收起、沿边吸附、模态 sheet 禁交互、切页收坨、旋转比例误差 0、竖屏无坨回归；H 右缘横滑仅观察级 1 次未误退。
- **REVIEW_PASS**：P0/P1=0，P2×5 登记不阻塞（清单见 §10.4）。

### 10.4 P2 遗留与残余风险（与审查/REFLOW §9 一致）

1. TalkBack 全程未启、`customActions` 真机字段未读（UI 单测为据，布局树仅 CLICKABLE/FOCUSABLE + contentDescription）；
2. 极小微滑的工具粒度误展开未直测（UI 单测微抖口径为据）；
3. 横屏滚到底末行未直测（满高截图 + 单测为据）；
4. 矮于坨高窗极端边缘仅政策单测覆盖；右缘系统手势争指仅观察级 1 次，内缩 0 待证后调；
5. 已知偏差登记：`onDragCancel` 瞬跳回原值与规格「动画回位」字面偏差；展开容器与内层 `Surface` 重复焦点——均不阻塞。

### 10.5 后续可选跟进（不阻塞本期签核）

- 壳层级落位守护用例（坨/展开条 insets 与 `playerBelowTop` 存废的壳层断言）；
- TalkBack 真机一轮（坨展开/收起/播停/上下移走查 + 2x 字体下热区不缩水）；
- 定位钮轨形态 12dp 叠放观察（与右栏行尾控件的遮挡复核）；
- `onDragCancel` 动画化回位（消除 §10.4-5 字面偏差）与展开容器/内层 `Surface` 重复焦点收敛。
