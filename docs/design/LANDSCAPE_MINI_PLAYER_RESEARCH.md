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

---

## 11. E1 美学与动效升级调研（2026-12-29 追加；§1–§10 结论正文不变）

> 触发：用户反馈现行横屏贴边悬浮坨（E1）「不好看，弹出和收起没有动画、做得很粗糙」，要求先调研更好看的方案、满意后再改 App。
> 本节只调研 + 给候选 + 网页原型，不改业务代码、不替用户拍板。§10 的 E1 交互决议（沿边纵拖/点击弹条/会话内记忆/模态禁交互/clearance 归 0）是否保留，由候选拍板决定；本节推荐「保留 E1 交互逻辑、只换皮 + 补动效」时，决议除视觉/动效外全部沿用。
> 可达性说明：本会话 shell 被拒、browse 拒绝 `file://`（需 relay 开 `OPENCODE_BROWSER_ALLOW_FILE_URLS=1`），原型<b>未</b>实开自检，以下手势路径为代码走查结论，首开请用户确认控制台无报错（见 §11.6）。

### 11.0 现行 E1 代码核对（本轮实读，文件:行号）

| 项 | 现行实现 | 证据 |
|---|---|---|
| 坨尺寸/形状 | 64×88dp，左上/左下 `TingBiliShapes.large`（16dp）、右上/右下 0 直角；`surfaceContainer` + 3dp 海拔；右缘内缩常量 0 | `LandscapeMiniBlob.kt:74-76,269-274,312-321`；`LandscapeMiniBlobPolicy.kt:20` |
| 坨内容 | 封面 48dp（`small` 8dp 圆角、Crop）→ 6dp 间隔 → 20dp 状态字形/加载圈（`onSurface`，加载时 2dp 描圈）→ `Spacer(weight=1)` 空白 → 48dp 宽 ×3dp 进度线（`primary`/轨道 `onSurface` 0.06）→ 4dp 底距；无文字 | `:373-417` |
| 展开态 | 320dp 量级横条（`MiniPlayerBar(floating=true)`，78dp 量级）+ 左侧 48dp 收起钮（`KeyboardArrowRight`）；右内缩 12dp、坨中心对齐双向钳制 | `:78-82,183-265`；`LandscapeMiniBlobPolicy.kt:57-66` |
| **展开/收起动画** | **无**。坨与展开条是 `if (effectiveExpanded) {...} else {...}` 二选一组合（:183 / :266），`expanded` 布尔一翻，64×88 竖坨整块消失、320×78 横条整块出现，位置靠中心对齐公式跳到对应顶距，容器尺寸/形状/内容无任何过渡；收起同理硬切。`MiniPlayerBar` 内部的 `AnimatedVisibility`（`MiniPlayerBar.kt:107-112`，`visible` 恒默认 true）不参与此切换 | `LandscapeMiniBlob.kt:160,183,266` |
| 拖动动画（唯一现有动画） | `Animatable` 只管纵位置：跟手期 `dragTopPx` 瞬时偏移（:267,288-296），松手 `snapTo(fromPx)` 后由 `LaunchedEffect(settledTopPx)` 以 `tween(225)` 滑到吸附档（:177-181,297-304）；取消（第二指/系统）`onDragCancel` 瞬跳回原值（:305-308，已登记偏差 §10.4-5）。**展开/收起不走此 Animatable，旋转时按比例瞬落（:169-172）** | 见左 |
| 点按判定 | 独立 `detectTapGestures`（未过 slop 抬手判点按→展开）+ `detectVerticalDragGestures` 纵拖并行挂同一 `Surface`（:279-310） | |
| 模态禁交互 | `modalSheetCount>0` → 强制坨态（`effectiveExpanded` 置假）、pointer/focus/语义全禁、hoist 的 `expanded` 不改写，关闭自动恢复 | `:159-161`；测试 `LandscapeMiniBlobTest.kt:239-266` |
| clearance | 轨形态归 0（右栏满高，无底部预留带）；竖屏公式保留 | `MainTabsScaffold.kt:148-149`；坨挂点 `:252-260` |
| 测试 | 政策 18 条（`LandscapeMiniBlobPolicyTest`）+ UI 9 条（点展开/微抖判点按/纵拖吸附档/自定义动作×3/模态/收起钮/无曲目）。**无任何动效断言**（动画不进测试口径，「无动画」是规格外缺失而非回归） | `LandscapeMiniBlobTest.kt:31` 明文「真实吸附动画时长/手感不硬凑」 |

真机截图基线（`/tmp/opencode/A_blob.png`、`C_blob.png` 可访问，AMOLED 深色、外观设置页）：坨在右缘中下部，画面右侧边缘可见小块——封面图占满坨宽上部、其下单独一个小三角播放字形、底一条粉色细线。<b>关键观感：右直角边贴到屏幕物理边缘，左侧圆角 + 实色海拔投影，像一张卡被屏幕边缘裁掉一半；封面（16:9 裁 48dp 方）与独立小字形上下堆叠，字形与封面无容器关系，进度线只剩底边一截粉线贴在卡底；坨下半段大面积纯色空白（`Spacer(weight=1)`）让它读作「半截残卡」而非完整控件。</b>浅色/动态色截图本轮无证据（`E_sheet.png` 未能确认随读，两个 blob 图均为深色），浅色判断以代码色角色为准（`surfaceContainer` 实色、不透光）。

### 11.1 美学诊断（逐项：现象 → 根因）

1. **轮廓像被裁掉的卡（根因：右缘直角 + 屏幕边缘硬贴）**。`topEnd/bottomEnd = CornerSize(0)`（:271-272）且内缩 0（policy :20），坨右缘与屏幕物理边缘、与窗口 cutout 安全区重合；左圆角 16dp 只出现在一侧，视觉上不是「贴边把手」而是「卡片右半被 lex 裁掉」。行业贴边形态（PiP stash）也贴边，但它是**窗口被拖出屏幕只剩一截**的语义（用户主动 stash），静止坨缺这个语义锚点时只剩「残缺」读法。
2. **表面实色 + 3dp 硬阴影，与深色内容区打架**。坨用 `surfaceContainer` 实色（:313），AMOLED 下背景近纯黑、坨是深灰块，3dp 海拔在黑底上投出可见硬边阴影；浅色下同理是白/灰块压在 `surfaceContainerLowest` 右栏卡片上。它既不与背景融合（无半透明/模糊/描边收口），也不与右栏分隔线成体系——是「异物」不是「窗格的一部分」。横条（展开态）同配方（`MiniPlayerBar.kt:210-211` floating 3dp）尚有完整圆角读作浮卡，坨的半圆角让配方失效。
3. **信息层级断裂：封面、字形、进度线三件套互不咬合**。封面是条版 16:9 图裁成 48dp 方（`ContentScale.Crop`）——条版封面 112×63 与坨 48 方裁切口径不同（:374-382 vs `MiniPlayerBar.kt:231-234`），同一封面在坨/条两态构图跳变；状态字形 20dp 单独占一行（:385-403），播放时是暂停两竖线——在小块里像「缺了键帽的播放键」；进度线 48dp 宽悬在坨底（:405-415），条版是全宽贴底兼分割线（`MiniPlayerBar.kt:303-322`），坨里只剩一截，容易读成「选中下划线」或残缺描边。坨中段 `Spacer(weight=1f)` 留白使三件套被拉散（截图下半纯色块）。
4. **与双栏背景/分隔线/行尾控件的关系生硬**。三区壳右栏背景 `surfaceContainerLowest`、卡片 `surfaceContainerLow`（`UI_DESIGN_SYSTEM.md` §5.2），坨 `surfaceContainer` 比卡片再亮一级又压最右缘，正压右栏行尾开关/箭头（§8.5 已登记「靠拖动避让」）——它没有自己的「停靠带」，停在 65% 恰压一行设置行上，拖动后停哪都压行尾。对比竖屏条：它贴底栏上沿成一体（`bottomFlush`），有明确归属边；坨悬在右缘中段，没有任何背景元素替它定义「这里是我的地」。
5. **展开跳变：形状、尺寸、位置三跳**。点坨：64×88 竖 → 320×78 横，宽突然 +256dp、高 -10dp，顶距按坨中心重算（policy :63-65）可能再跳几 dp，收起钮（48dp）凭空出现在条左（:239-251）。用户点的是「坨」，画面却整块换成另一组件——物体恒常性（object constancy）被破坏，这就是用户说的「弹出很粗糙」的直接成因：不是慢，是<b>没有形变路径</b>。
6. **收起路径可达性弱**。收起只有左侧 48dp 小箭头钮 + 点条外（规格外，现行为点坨外？现行实现收起钮 + 自定义动作，见 :216-218）；视觉上收起钮（向右箭头）贴在条左侧，与「向右收回边缘」的动势相反，易读反。无「点条外空白收起」的示意（原型 §9 有此项，原型与实现在此不一致，实现没有空白点击收起）。
7. **拖动吸附手感：跟手生硬、松手单轴 tween**。拖动态坨与手指 1:1 硬跟（无阻尼/无放大反馈），松手 `snapTo(落点)` 再 `tween(225)` 到吸附档（:302-303）——从手指速度里丢失动量，看起来是「放手→自己滑一小段停住」，且取消时瞬跳（:305-308）。与展开硬切叠加，整个组件只有「拖位置」一种动画、「变形状」零动画，手感割裂。

一句话根因：<b>E1 当初按「占位小」设计了尺寸与位置，却没有同时设计它的形状语言与状态形变</b>——半圆角直贴边是 PiP stash 的借形、实色硬阴影是浮条配方的借皮、布尔 if 硬切容器是实现路径，三者拼起来必然像「贴在边缘的一块残卡，点一下换成另一块卡」。

### 11.2 官方依据（区分三档：官方明确推荐 / 相邻准则推导 / 设计者建议）

<b>官方明确推荐（可直接引用）：</b>

- **M3 运动转向物理系统**：M3 Expressive 起运动以弹簧（spatial/effects 两类 × fast/default/slow 三速）为默认，过渡（页面级）仍用 easing+duration；旧 easing/duration 系统「不再维护、仅作过渡回退」。本项目基线（`UI_DESIGN_SYSTEM.md` §4.6：150–250ms + `FastOutSlowIn`）属旧系统口径，升级时应向弹簧收敛而非再调 tween 魔数。<br>来源：[Motion overview – M3](https://m3.material.io/styles/motion/overview)、[Motion specs](https://m3.material.io/styles/motion/overview/specs)、[Easing and duration tokens](https://m3.material.io/styles/motion/easing-and-duration/tokens-specs)、[M3 Expressive motion theming 博客](https://m3.material.io/blog/m3-expressive-motion-theming)（`MotionScheme.expressive()/standard()`）。
- **时长的量级参考**：小工具型过渡 short 50–200ms；中等面积 medium 250–400ms（官方例：「FAB 展开成 sheet 400ms + emphasized」）；大面积英雄 long 450–600ms（「卡片展开全屏 500ms」）；进入用 emphasized decelerate、退出用 emphasized accelerate、双端在屏用 emphasized。<br>来源：同上 easing/duration 页及 [tokens-specs](https://m3.material.io/styles/motion/easing-and-duration/tokens-specs)。<b>注意：这些用于 transition 的旧配对今后由弹簧 token 替代，数值只作量级锚。</b>
- **Container transform 的适用边界**：官方定位为「shallow hierarchy 中展开看更多细节、再收 collapses回去」「seamless connection」「hero moments」，且明确警告「深层级/频繁使用会过度、不宜」；坨→横条正属浅层级展开/收起，是教科书适用场景。<br>来源：[Transitions – M3](https://m3.material.io/styles/motion/transitions/applying-transitions)、[Transition patterns](https://m3.material.io/styles/motion/transitions/transition-patterns)。
- **共享元素/共享边界的 Compose 能力边界**：`sharedBounds()` 官方即定位为 container transform 实现（「most common use case …is the container transform pattern」）；`sharedElement()` 要求两态视觉内容一致（封面图在坨/条同图同裁切才可用它做 hero 衔接）。两者均不自动动画形状裁切——形状需在动画内插值。<br>来源：[Shared element transitions in Compose](https://developer.android.google.cn/develop/ui/compose/animation/shared-elements)、[SharedTransitionScope API](https://developer.android.com/reference/kotlin/androidx/compose/animation/SharedTransitionScope)。
- **减弱动效**：官方要求 reduced-motion 时改用微妙淡入淡出、关掉变形/缩放类装饰动画；clean fades 原则（先全退再进、避免长时间交叉淡化脏帧）。<br>来源：[Transitions – M3](https://m3.material.io/styles/motion/transitions/applying-transitions)。
- **PiP 官方交互词汇**：拖到左右边缘 stash、点可见部 unstash、单点出菜单、双点在 min/max 间切换；Android 12 起 smoother enter/exit 用 `sourceRectHint` 做尺寸形变衔接。<br>来源：[Picture-in-picture 设计指南](https://developer.android.com/design/ui/mobile/guides/home-screen/picture-in-picture)、[Use picture-in-picture](https://developer.android.com/develop/ui/views/picture-in-picture)。

<b>相邻准则推导（本调研的推断，非官方条文）：</b>官方没有 mini-player 条款（§2 已确认）；「常驻工具应 co-planar、临时才 floating」（§2-1/2 出处不变）推导出坨应与右栏背景成体系而非异物浮块；「内容不可被遮挡」推导出坨压行尾须可被用户拖走。

<b>设计者建议（§11.3–11.5 全部属此档）</b>：候选 A/B/C 的形状、材质、动效参数均为本调研综合上述量级后的建议值，须真机手感验证后才可定版，不得称「按官方规格」。

### 11.3 行业参照（只引可核实公开证据；本轮新检索）

| 品牌/形态 | 解决「占位小不丑、展开有形变、表面融合」的规律 | 证据 |
|---|---|---|
| Spotify（2021 mini 改版起） | mini 自通栏改为<b>浮在内容之上</b>：圆角、封面同步小圆角化、进度线移至条底、表面色<b>跟随封面取色</b>、底栏加从透到深的渐变保证浮条周边可读——「小而独立但材质与内容/封面咬合」 | [Android Police 2021](https://www.androidpolice.com/2021/07/28/spotify-is-getting-a-redesigned-mini-player-ui-with-a-more-modern-look/) |
| Spotify 平板（2026 改版） | 大窗不放大浮块，而是升格为右侧 co-planar 侧栏（可折叠），横竖屏自适应重排不缩放 | [Spotify Newsroom 2026-04-16](https://newsroom.spotify.com/2026-04-16/new-tablet-app-experience/)、[9to5Mac](https://9to5mac.com/2026/04/16/spotifys-latest-update-is-a-redesign-for-ipads-with-four-features/) |
| YouTube Music | 通栏 permanent miniplayer（封面+标题左、播放右）、左右滑切歌、取消下滑清除；大窗升格双窗格（封面/播控 + Up Next）——<b>不做独立浮坨</b>，形变问题被「通栏→窗格」消解 | [9to5Google 2023](https://9to5google.com/2023/06/29/new-youtube-music-miniplayer/)、[平板优化 2022](https://9to5google.com/2022/02/11/youtube-music-tablet-ui/) |
| Apple Music（iPad） | 底部常驻条点按展开 Now Playing，无公开几何/动效细节（证据弱，不引细节结论） | [Apple 支持页](https://support.apple.com/guide/ipad/use-the-music-player-controls-ipad9a4b1e8/ipados) |
| QQ 音乐（HarmonyOS） | 底部导航收为居中悬浮胶囊内嵌可折叠 Mini Bar，滚动驱动收起；新 HDS 沉浸光感<b>材质层</b>（模糊）让播放栏与背景融合，展开进度统一驱动高度/位移/圆角——「一个进度值驱动形变」而非两块组件硬切 | [华为案例](https://developer.huawei.com/consumer/cn/information/stories/1fe10e354b864ea2932fef31b62ced10)、[HdsTabs/MiniBar 文档](https://developer.huawei.com/consumer/cn/doc/doccenter-ux-design/bottomtab-0000001956787789)、[开发者问答拆解](https://developer.huawei.com/consumer/cn/forum/topic/0202218652646131435) |
| Android PiP（官方） | 任意拖 + 贴边 stash（半藏边）+ 点可见部弹出 + 双点 min/max 尺寸切换，尺寸形变全程动画（框架弹簧 `PhysicsAnimator`、`snap fraction` 存比例）——「贴边感」来自<b>半藏边语义</b>而非直角贴边 | [PiP 设计指南](https://developer.android.com/design/ui/mobile/guides/home-screen/picture-in-picture) |
| Bilibili 官方 App | 手机横屏 mini 未找到可靠公开证据（如实，同 §3） | — |

抽出的规律（设计者归纳）：① 浮起的小播放器要么完整圆角+独立材质（Spotify 跟随封面取色）、要么干脆 docked 进锚边（QQ 胶囊合体/PiP 半藏边），没有一家做「半圆角直切边贴物理边缘的残卡」；② 展开质感来自<b>单一容器形变</b>（QQ expandProgress、PiP bounds 动画），不是两个组件交叉淡入；③ 背景融合靠<b>材质</b>——半透明/模糊/取色/渐变，不是纯实色加硬阴影；④ 进度线统一贴<b>容器底边</b>并与容器圆角收口（Spotify 移到条底、YTM 通栏底），不悬空截断在半截卡里。

### 11.4 三个候选（编号固定：现状 = E1 不动；A/B/C 为改造方向）

共同保留（E1 决议不动部分）：沿右缘纵拖 + 1/8 吸附、点坨展开、模态禁交互、clearance 轨形态归 0、位置记忆会话内、播/停与点面语义不变、不新增上下首钮。差异只在静止态形状/材质与展开形变。展开态三候选统一 320×78 量级横条（复用 `MiniPlayerBar(floating=true)` 配方与现有收起钮），分歧全在坨↔条的过渡。

#### 候选 A：边缘融合坞（贴边把手，容器形变向左展开）

- **静止态**：贴右缘竖把手，视觉宽 ~40dp、高 ~96dp（触控热区靠不可见外扩至 ≥48×96，视觉与热区分层）：半圆端（左/右？取左端全圆、右端贴边直）胶囊，`surfaceContainer` + 1dp `outlineVariant` 描边收口、无硬阴影（或 1dp 海拔）；封面缩为 30dp 圆，播放字形 20dp 居其下，进度线改<b>贴左缘竖线</b>（3dp）或封面下弧线——表达「我是边缘把手」而非残卡。右缘与内容区右缘之间留 0（融进 cutout 安全区外侧），左缘圆角与右栏卡片圆角呼应。
- **展开态**：同一容器从把手向左容器形变（width 40→320、圆角半圆→`large`16、右端始终锚在右缘），封面圆→条版 16:9 图在形变中交叉淡化，收起钮在形变后半程淡入。
- **与内容关系**：静止时是「右栏边缘上的一个把手」，不压行尾文字（视觉 40dp，只轻压行尾箭头区）；纵拖沿边不变；设置行尾控件在把手外侧可点区域增大。
- **动效**：容器形变（见 §11.5 规格 A）；中断可逆（拖动/点按中途反向直接按当前进度折返）。
- **复杂度**：中。坨重绘（圆+竖进度）+ 单容器形变状态（progress 0→1 驱动宽/圆角/内容交叉）+ 热区外扩；不碰数据层/路由/clearance。涉文件估：`LandscapeMiniBlob.kt` 重构 + `LandscapeMiniBlobPolicy.kt` 尺寸常量 + 新增形变 helper（`core/ui` 共享）。
- **优缺点**：最贴「边缘」心智、占位最小、与 PiP stash 语义同源；风险：40dp 视觉把手可发现性弱于现状 64dp 坨（需首次引导或保持封面圆辨识）、竖进度线需真机验证可读；圆把手中封面辨识弱于 B/C。

#### 候选 B：悬浮浮岛（完整圆角小卡，中心扩散展开）

- **静止态**：脱离右缘的完整圆角胶囊/小卡 64×88 量级（或横向小卡 120×56），四角 `large`/`xxLarge`、柔和大海拔阴影（6dp，统一 `TingBiliElevation.floating` 口径）+ 1dp 描边，表面半透明（`surfaceContainer` at ~82% + 背景模糊为可选加分，Android 需 `RenderEffect` 模糊、成本与降级另评）；封面 48dp 圆角（同条版构图）、字形改包进播钮底（`secondaryContainer` 圆底，与条版播钮同配方）避免裸字形悬空；进度线收进卡底圆角内（左右内缩与条版 floating 同口径 14dp）。
- **展开态**：以卡中心（或右缘侧三分点）为锚的缩放扩散 + 横条淡入（scale 0.92→1 + fade，容器边界不形变只缩放）；或横向小卡直接横扩到 320（宽形变、高近不变，形变幅度最小，是三候选中形变最稳的）。
- **与内容关系**：完整脱离边缘，需内缩 ≥12dp（同展开条口径）；位置词汇改为「悬浮岛」——纵拖带不变（仍沿右缘带上下移）但视觉脱边；压行尾问题与现状同级，靠拖动避让。
- **动效**：缩放锚点扩散 + 淡入（§11.5 规格 B）；QQ 式「expandProgress 单值驱动高/圆角/位移」亦可套用（横向变体）。
- **复杂度**：小–中。主要是换皮（形状/材质/封面构图统一）+ 展开缩放动画；若加背景模糊则升至中大（API 门槛与性能）。涉文件估：`LandscapeMiniBlob.kt` 形状/材质段 + `MiniPlayerBar.kt` 封面裁切对齐口径。
- **优缺点**：最像「成熟产品浮岛」（Spotify mini 同路），封面辨识最好、改动面最小；风险：脱边后与「贴边坞」心智断裂（用户已拍板沿边拖，脱边纵拖略违直觉）、半透明/模糊在 AMOLED 深色上需验对比度、若不上模糊纯换皮则融合感上界有限。

#### 候选 C：底角沉浸卡（右下完整小卡，横条形变）

- **静止态**：右下角完整圆角横向小卡 ~176×64（封面左 48dp 方 + 双行文「合集名/章节」+ 右侧小字形钮），底边距安全区 12dp、右内缩 12dp；`surfaceContainerHigh` + 描边，海拔 3–6dp；进度线贴卡底全宽收口（与条同配方）。它<b>不</b>恢复整宽预留带（clearance 仍 0，卡是浮层），只是落点固定在右下而非沿边任意高度。
- **展开态**：从右下卡向左横条形变（容器形变，锚右下角向左长出，宽 176→320、高 64→78 微变），文案行自然过渡到条版标题/章节/时间——<b>三候选中坨→条内容同构度最高</b>（一直是横排，封面构图可统一为条版 16:9）。
- **与内容关系**：固定右下 = 恒压右栏底部行（设置页危险区按钮、详情页最后一行）——这是 C 的先天代价：E1「可拖走避让」的核心收益被固定落点取消一半。沿边纵拖若保留（卡可沿右缘上下移、展开后锚当前位），则实质是「把现状坨换成横卡」。
- **动效**：容器形变（横向，§11.5 规格 C 与 A 同机制、方向差为锚点）；中断可逆。
- **复杂度**：中。静止态新增横卡版式（坨本体改横排）+ 容器形变；若保留沿边拖则拖动逻辑同现状。涉文件估：`LandscapeMiniBlob.kt` 本体版式 + 形变状态。
- **优缺点**：信息最全（合集名+章节静止即可见）、坨→条形变路径最短最自然；风险：右下固定压底部操作区（与用户最初「设置页右下难看」的原点相撞，见 §1）、横向 176dp 占位大于 A/B、与「沿边拖避让」的 E1 卖点部分冲突。

### 11.5 动效规格专章（五方式比较 + 推荐组合）

前提：现行只有拖动吸附一种动画（`tween(225)`，:179）。以下为<b>设计者建议</b>的参数范围（量级锚自 §11.2 官方值），非已决策规格；落地时以 `MotionScheme` 弹簧 token 为准（expressive 或 standard 二选一，全站统一），tween 仅作过渡实现选项。

| 方式 | 做法 | 适配候选 | 风险/代价 |
|---|---|---|---|
| ① 无动画硬切换（现状） | 布尔 if 换容器 | —（基线） | 已证伪：物体恒常性断裂（§11.1-5） |
| ② 淡入淡出 + 短位移 | 坨 fade+scale .98 退场、横条 fade+平移 8dp 进场 | B（浮岛扩散近亲）、任何候选的降级档 | 实现最便宜；但两块无关联仍显「换组件」，形变感弱 |
| ③ 缩放锚点扩散 | 以坨中心/边缘锚点 scale 0.85→1 + fade，容器不变形 | B | 便宜、稳；扩散感来自锚点（右缘锚则向左扩，与 A 的容器形变视觉接近但形状不变形） |
| ④ 共享元素容器形变 | 单容器 bounds 在坨/条两态间插值（`sharedBounds` 或手写 progress 驱动宽/高/圆角/锚边），内层内容后半程交叉淡化 | A、C（锚边形变）、B 横向变体 | 效果最好、QQ/PiP 同路；需处理封面两态构图对齐（建议坨封面先与条版同裁切）与 2x 字体下展开条 Intrinsic 长高钳制 |
| ⑤ 弹簧物理跟手吸附 | 拖动态弹簧跟随（位置+速度连续）、松手弹簧吸附档位（velocity 继承） | 三候选的拖动段通用 | 替现行 `snapTo+tween`（§11.1-7）；官方明确弹簧「无缝处理中断/重定向」，是拖动类动画的正解 |

<b>推荐组合（设计者建议）</b>：<b>展开/收起走 ④ 容器形变</b>（A/C 用）或 <b>③+②</b>（B 用）；<b>拖动吸附走 ⑤ 弹簧</b>（三候选通用，替换现行 tween，含取消回位动画化一并修 §10.4-5 偏差）。参数范围：

- 展开：时长等效 300–400ms（官方「FAB→sheet 400ms emphasized」量级；小坞→条面积增量中等，取 350ms 锚），进场 emphasized decelerate 语义 / spatial 弹簧 fast-default（dampingRatio 0.85–1.0 无回弹或微回弹 ≤1.03，stiffness 对应 fast spatial token）；封面共享元素以 `sharedElement` 跨态衔接（需先统一坨/条封面裁切口径）。
- 收起：等效 200–300ms（官方「退出短于进入」），emphasized accelerate 语义，略快于展开形成「弹快、收利落」节奏；收起按钮动点与形变方向一致（A/C 收起即向右锚边收，钮图标随箭头「› 向右」与动势同向——修正现状钮与动势反向问题 §11.1-6）。
- 内容交叉淡化：前 40% 退坨内层、后 60% 进条内层（clean fades 快交叉、避免脏帧，§11.2）；新内容不得在容器未展开到位前可点（动画中禁交互，结束后解锁）。
- 拖动：跟手段位置直接跟随（保留现行 `dragTopPx` 瞬时跟的确定性）+ 轻微 scale 1.02 放大反馈（可选手感项）；松手弹簧以手指末速为初速吸附最近档，velocity 钳上限防甩飞；取消时弹簧回原位（修瞬跳偏差）。
- 中断规则：形变进行中再点（或反向手势/切页）→ 按新目标从当前进度折返（弹簧天然支持，tween 实现须用 `Animatable` 当前值续算，禁止跳回起点重播）；旋转/改窗时取消形变按比例瞬落最终态（现状 :169-172 口径保留）。
- 降级：系统动画时长倍率 0 / reduced-motion → ②的短淡入淡出（≤120ms）并关形变/缩放；2x 字体下坞静止态无文字免疫（A/B 同现状）、展开条沿现行 Intrinsic 长高 + 钳制（形变终点尺寸按实测高算，不写死 78）；深色/AMOLED 下描边用 `outlineVariant` 角色色（深色下自动提亮可辨），浅色下半透明材质（B）需验 `onSurface` 对比度 ≥4.5:1；动态色下取色表面用 `surfaceContainer*` 角色不写死 hex（守 §2 红线）。
- 模态期间：强制坨态 + 禁交互不变（形变到一半开模态 → 直接定格坨态，不续播动画）。

### 11.6 网页原型（v2，拍板用）

- 路径选择：<b>新建目录 `docs/prototype-landscape-mini-v2/index.html`，旧原型 `docs/prototype-landscape-mini/index.html` 原样保留不动</b>（旧原型对应 §9 的 A/B/D/E1/E2 方向对比，本轮 v2 是 E1 之后的新维度对比，混放会误读编号）。单文件自包含、零外部依赖。
- 内容：同横屏三区设置页舞台（复用旧原型容量口径：H 904×407 / L 1200×641 两档、深/浅色切换、右栏可滚含危险区行）；候选切换含<b>现状 E1（硬切基线）</b> + A/B/C 四态；每态可演示：静止坨、点按展开、收起钮收起、沿右缘上下拖（过阈值进拖动态、松手 1/8 吸附）、播放/暂停字形切换、展开条点面示意进播放页（toast）、键盘 Tab+Enter/↑↓；舞台外控件：放慢动效 ×3、减弱动效、模拟模态弹层（禁交互）、重置位置。动效按 §11.5 规格的网页近似（CSS transition 模拟 emphasized 曲线；A/C 容器形变、B 中心扩散+淡入、现状硬切对照）。
- 自检状态：<b>未能在本会话实开</b>——browse 工具拒绝 `file://` URL（返回 `browse blocked … Set OPENCODE_BROWSER_ALLOW_FILE_URLS=1`），shell 亦被拒无法起本地服务。原型代码已按上列手势逐条走查（Pointer Events 阈值判定、吸附、主题/档位切换、模态锁定），但<b>控制台零报错未证、拖动/形变手感未证</b>，请用户首开时确认（双击打开即可；如有报错请回告行号再修）。不得当作已验收原型。

### 11.7 推荐排序（待用户拍板，非已决策）

1. <b>首选：保留 E1 交互逻辑，只换皮 + 动效，具体落 A（边缘融合坞 + 容器形变）</b>。理由：A 直接治 E1 三大根因——半圆把手给「贴边」一个正当形状语言（终结残卡读法）、容器形变补物体恒常性（终结两块卡跳变）、进度线竖化/收进把手解决悬空截线；同时 E1 已拍板的沿边拖/模态禁交互/clearance 全保留，改动面限定在坨本体与展开过渡，风险最低；与 PiP stash + QQ 单进度形变双先例同向。
2. 次选：B（悬浮浮岛）。若用户更接受「完整圆角浮卡」的成熟产品感、或不喜欢贴边把手的 40dp 弱辨识，B 封面辨识最好且换皮成本最低（缩放扩散实现便宜），代价是脱离边缘心智、融合感依赖材质实现深度。
3. 第三：C（底角沉浸卡）。形变最自然、信息最全，但固定右下与用户最初对设置页右下的不满相撞，且牺牲 E1 沿边避让卖点大半，不作首选。
4. 不推荐：维持现状只加淡入淡出（方式②单独用）——便宜但不治根（残卡轮廓与内容跳变仍在），只作减弱动效降级档。

### 11.8 待拍板问题（最多 4 题，专业推荐在前；拍板前均为备选）

1. <b>视觉方向：A 边缘融合坞（推荐）/ B 悬浮浮岛 / C 底角沉浸卡 / 维持 E1 现状？</b> 推荐 A：形状语言与贴边语义自洽、改动只限坨本体。选 B 的代价是全站从「贴边坞」改「浮岛」词汇。
2. <b>展开形变：容器形变 ④（推荐，用于 A/C）/ ③缩放扩散（用于 B）/ ②淡入淡出+位移（最省）？</b> 推荐 ④（或 B 选型下 ③）：这是治「弹出粗糙」的关键项，②治标不治本。
3. <b>拖动态是否保留沿边把手融合形态：A 把手纵拖时保持半圆把手（推荐）/ 拖动时展开为完整小卡再放？</b> 推荐保留把手原形跟手（形如 PiP 拖窗），避免拖起即变形的惊跳；拖起放大反馈（scale 1.02）仅可选微调。
4. <b>动效强度/时长偏好：利落型（展开 ~300ms / 收起 ~200ms，标准弹簧无回弹，推荐）/ 柔和型（展开 ~400ms、收起 ~300ms、微回弹）？</b> 推荐利落型：横屏设置页是工具场景，官方对工具型过渡的要求是「quick and easy to follow」；柔和型更适合英雄时刻。原型「放慢 ×3」可先感受形变路径再选强度。

### 11.9 若拍板后的验收增补（补 §8.7/§10 口径，不改既有结论）

- 形变连续性：点坨→展开全程同一容器无闪断（控件树 bounds 逐帧可见容器尺寸插值）、中途反点可折返、切页签在形变中触发→定格坨态；收起钮方向与收起动势同向（修正 §11.1-6）。
- 材质可读：深色/AMOLED/浅色/动态色四主题下坨与条的描边/表面与右栏 `surfaceContainerLow` 卡层级可分、字形与封面对比达标；2x 字体下把手（A）热区 ≥48 不缩水、展开条长高钳制不裁切。
- 吸附手感：松手弹簧速度继承、取消弹簧回位（修 §10.4-5）、拖动中模态打开→定格禁交互；动画中禁交互不吞首击。
- 封面同构：坨/条两态封面裁切口径一致（同图同构图，展开形变时封面不跳切）。

### 11.10 顺手勘误（不改 §1–§10 正文结论，仅登记）

- §11.1-1 原写「像被 lex 裁掉」为笔误，应为「像被屏幕边缘裁掉」，不影响结论。
- §8.2 曾述「松手动画回落/吸附 200–250ms」与现行实现 `tween(225)` 一致（`LandscapeMiniBlob.kt:179`），§11.5 建议以弹簧替代属升级建议，非对既有实现事实的勘误。
- 原型 §9.2-3 述「收起为手动收起（收起钮/点条外）」：现行实现只有收起钮与自定义动作，没有「点条外空白收起」（§11.1-6 已登记），原型口径与实现在此处不一致，拍板时以实现为准或在新规格中补齐。

---

## 12. 盘面重设计（2026-12-29 追加；用户否决 §11 A/B/C 后重做）

> **决议注记（追加于 §11 之后，不回改 §11 正文）**：用户已明确否定 §11.4 候选 **A（边缘融合坞）/ B（悬浮浮岛）/ C（底角沉浸卡）全部三案**，判定「都不好看、设计不合格、不要闭门造车」，并给出新方向：**进度条做成环绕封面的样式，暂停/播放按钮做到封面中央**。§11.7 推荐排序、§11.8 拍板题随之作废（保留作历史记录，不得再当作候选引用）。本节以行业实证调研为前提，按新方向重新命名 **D/E/F**，与旧 A/B/C 不混用、不换皮续改。

### 12.0 现行代码基线复核（本轮实读，覆盖 §11.0 行号漂移）

| 项 | 现行实现 | 证据 |
|---|---|---|
| 坨 | 64×88dp 竖胶囊（`BLOB_WIDTH/HEIGHT` :75-76）；左 `large` 圆角、右直角（:269-274）；`surfaceContainer` + 3dp 海拔（:313-314）；内缩常量 0（`LandscapeMiniBlobPolicy.kt:20`） | `LandscapeMiniBlob.kt:74-76,269-274,312-321` |
| 坨内容 | 封面 48dp 方（`small` 8dp、Cropped :374-382）→ 6dp → 20dp 状态字形/加载圈（:385-403）→ `Spacer(weight=1f)` 空白段 → 48dp 宽 ×3dp 线性进度（:405-415）；无文字 | `:369-417` |
| 展开态 | 320dp 量级横条 `MiniPlayerBar(floating=true)`（:252-263）+ 左侧 48dp 收起钮 `KeyboardArrowRight`（:239-251）；右内缩 12dp（:79,192）；坨中心对齐双向钳制（policy `expandedTopPx` :57-66）；展开态不可拖（注释 :128） | `:183-265`；`LandscapeMiniBlobPolicy.kt:57-66` |
| 展开/收起动画 | **仍无**：`if (effectiveExpanded)` 二选一（:160,183,266），布尔翻转硬切容器 | `:160,183,266` |
| 手势 | 点按=`detectTapGestures`→展开（:279-281）；纵拖=`detectVerticalDragGestures`+`consume()`（:284-310）；松手 1/8 吸附（policy :44-47）+ `tween(225)`（:179）；取消瞬跳回原位（:305-308） | `:275-311` |
| 语义 | 坨 `Role.Button`+自定义动作（展开/播放暂停/上移/下移，:339-365）；展开态模板（:212-234）；模态强制坨态+全禁（:159-161） | `:212-234,339-365` |
| 壳层 | `showMiniPlayer`（`MainTabsScaffold.kt:130`）；`blobFractionY/blobExpanded` `rememberSaveable` hoist（:135-136）；切 destination/页签自动收坨（:137）；轨形态 clearance=0（:148-149）；宽屏挂点（:252-260，叶子自订进度，壳零订阅） | `MainTabsScaffold.kt:130-149,252-260` |
| 横条共用口径 | `MiniPlayerBar.kt`：封面 112×63（:160-161,231-234）、48dp 播钮槽（:275-301）、底部 3dp 进度（:306-322）；共享 helper `rememberMiniCoverUrl/miniPlayerProgress/miniPlayerSubtitle`（:327-355）坨/条共用 | `MiniPlayerBar.kt:160-161,275-322,327-355` |
| 政策纯函数 | `clampBlobFraction/fractionToTopPx/snapBlobFraction(1/8)/stepBlobFraction/expandedTopPx`，默认 0.65（policy :11-66）| `LandscapeMiniBlobPolicy.kt:11-66` |

**结论**：§11.1 美学诊断（残卡轮廓、硬切、信息断裂）在现行代码仍全部成立；本节 D/E/F 的差异点全部在「坨本体改盘面 + 中央播钮语义 + 环进度 + 形变路径」，E1 已拍板行为（沿边纵拖/吸附、模态禁交互、切页收坨、clearance=0、会话内记忆、以 progress 比例定位）保留，不重新议价（旋转为唯一新增行为，只出现在 F 且默认须可关，见 §12.4-F）。

### 12.1 行业实证调研（每家可核查来源；查不到可靠证据如实标注）

> 检索纪律：只引产品官方页/支持页/官方技术文或可靠报道；形态细节（环/圆/中央钮）只在来源明示或截图可辨时写入，推断单列。**先说关键反直觉结论：环形进度不是行业通用做法**——Apple/Spotify/Media3 官方 mini 均为线性或无进度（见下），环形+中央钮是「网易黑胶盘面母题」与用户新方向的结合推导，不得冒充行业标准。

| 产品/形态 | 来源（可核查） | 封面形态 | 进度形态 | 中央/封面播控 | 静止↔展开 |
|---|---|---|---|---|---|
| **Apple Music（macOS/Windows MiniPlayer）** | [Apple Support · Use Music MiniPlayer on Mac](https://support.apple.com/guide/music/use-music-miniplayer-mus71d7dcfce/mac)；[Windows 版](https://support.apple.com/guide/music-windows/use-the-miniplayer-mus71d7dcfce/windows) | 方形小圆角专辑图（官方仅述「显示封面」，几何细节以产品截图为准，无官方尺寸文） | 官方支持页未述环形/线形进度（**未找到环形进度证据**） | **指针悬停封面时控件出现**（官方原文："When you move the pointer over the artwork, controls appear"）——hover 揭封面播控的有证先例；触屏无 hover，等价物须另定（见 §12.3 共通手势） | MiniPlayer 可缩至更小窗（Hide Large Artwork）；点封面经菜单进全屏播放器 |
| **Apple Music（iPad MiniPlayer）** | [Apple Support · Use the music player controls on iPad](https://support.apple.com/guide/ipad/use-the-music-player-controls-ipad9a4ba1e8/ipados) | 底部条内小封面（方形） | 官方仅确认可播/暂停/下一首、点按展开 Now Playing；**无环形进度公开证据** | 条右侧常规播钮，非封面中央 | 点 MiniPlayer→Now Playing；标题区左右滑切歌 |
| **Spotify（移动 mini，2021 改版）** | [Android Police 2021-07-28](https://www.androidpolice.com/2021/07/28/spotify-is-getting-a-redesigned-mini-player-ui-with-a-more-modern-look/)（可靠报道+截图） | 方形小圆角，随封面**取色**染条面；条浮于内容上、四角圆角 | 进度线由条顶移到**条底线性线**（同现行 TingBili 条口径），非环形 | 条内右侧播钮，非封面中央 | 点条展开 Now Playing；无公开的坨→条形变细节 |
| **Spotify（桌面 Miniplayer，2024）** | [Engadget](https://www.engadget.com/spotify-finally-launches-miniplayer-for-desktop-users-171507109.html)、[The Verge](https://www.theverge.com/2024/3/21/24107484/spotify-desktop-has-a-new-miniplayer)、[Chrome 官方博客（Spotify 工程文）](https://developer.chrome.com/blog/spotify-picture-in-picture) | 可调方形/条形浮窗，方形态封面占主体 | **初版无进度条**——社区与报道均有用户投诉要求加回进度线（Spotify Community 帖可核查）；此条证明「极简小窗常省进度」，是反面教材而非环形先例 | 方形态播控在封面旁/上，非封面中央（无中央钮公开证据） | 浮窗独立于主窗、置顶其他应用；点封面回主应用；可拖动缩放三态 |
| **Spotify（桌面 Now Playing 侧栏，2023）** | [Spotify Newsroom](https://newsroom.spotify.com/2023-06-20/spotify-desktop-experience-redesign-your-library-now-playing-views-customize/) | 侧栏大方形封面 | 底部常规线性（侧栏非 mini，不引细节） | 底部播放栏播钮 | co-planar 侧栏、宽可调——大窗升格窗格先例（§3 已有证） |
| **网易云音乐（黑胶播放条/播放页）** | [网易云音乐技术团队《桌面端 3.0 改版性能之旅》Sifou](https://segmentfault.com/a/1190000044864056)（官方团队技术文，含 CSS 原文） | **圆形黑胶盘面**：封面作唱片标签居中，盘面在底部播放条以**40s/圈线性无限旋转**（`animation: rotate 40s linear infinite`）；点播放条黑胶转盘唤起独立黑胶播放页 | 播放条进度另行线性呈现（技术文未述环形进度；黑胶页亦以常规进度为主）——**旋转盘面有实证，环形进度无网易实证** | 官方业绩材料与技术文均述黑胶播放页播控在页内常规位置；**底部条盘面中央播钮无公开证据**（点击盘面=进黑胶页，见技术文原文） | 点转盘进黑胶页；3.0 起黑胶页 DOM 常驻切换。性能实测：开启动画 CPU +约 6%、播放条 `backdrop-filter: blur` 因 GPU 占用被**禁用改静态色**、后台自动暂停旋转动画（`useWindowShow`） |
| **QQ 音乐（PC 精简/MINI 模式 + HarmonyOS 适配）** | [天极下载盘点（弱证据，仅形态旁证）](https://mydown.yesky.com/news/65515.html)；[华为开发者联盟·QQ 音乐多设备适配案例（强）](https://developer.huawei.com/consumer/cn/information/stories/1fe10e354b864ea2932fef31b62ced10) | PC 精简模式被述为「圆+长方形组合」、仅显当前歌曲信息、悬停才显操作（弱证据标级）；HarmonyOS 大屏为「居中悬浮胶囊内嵌可折叠 Mini Bar」+播放页横屏左右分屏 | 未见环形进度公开证据 | 未见封面中央播钮公开证据 | 滚动驱动显隐 + Mini Bar 展开/折叠二态（华为案例）；PC 端向屏幕边缘移动自动隐藏（百度经验弱证据，仅旁证） |
| **Bilibili 官方 App/网页小窗** | [B 站客户端更新专栏（iPad 小窗播放 5.53 等存在性）](https://www.bilibili.com/read/mobile-readlist/rl32746)；[小程序 live-player 文档（小窗吸附/关闭语义）](https://miniapp.bilibili.com/miniprogram-docs/component/live-player.html) | 视频窗（16:9），非封面盘面 | 视频线性进度（播放器常规） | 小窗点击回播放页、右上角关闭（小程序文档明示） | **官方手机 App 横屏音频 mini 的封面/进度/播控布点：未找到可靠公开证据**（同 §3 结论，不编造）；TingBili 是音频场景，不照搬视频小窗 |
| **Android Media3 官方 MiniController** | [Media3 UI Compose Material3 总览](https://developer.android.google.cn/media/media3/ui/compose-material3)；[MiniController API](https://developer.android.google.cn/reference/kotlin/androidx/media3/ui/compose/material3/MiniController.composable)；[MediaStyle 通知 API](https://developer.android.com/reference/kotlin/androidx/media3/session/MediaStyleNotificationHelper.MediaStyle) | `Artwork` 槽位（默认封面或默认图），槽内为方形缩略（API 未给统一 dp 尺寸，宿主自定） | **线性进度指示器**（文档明示 MiniController 含 progress indicator，组件表为 LinearProgressIndicator 系）；自定义进度走 `ProgressSlider` | 默认播控序：上一首/播放暂停/下一首成行（非封面中央）；通知 MediaStyle 展开最多 5 动作按钮、紧凑视图提升至多 3 个 | 点整条 `onClick` 开全屏；无坨形变规范 |

**唱片/黑胶 Turntable 视觉母题（可迁移，未混同产品实证）**：网易云黑胶（上表，唯一同时有「圆形盘面+持续旋转+封面作标签+性能代价实测」的产品实证）提供三要素——①封面居中作标签、同心圆纹理读作唱片；②唱臂/轴心是天然的中心视觉锚（对应「封面中央按钮」）；③慢速旋转（40s/圈≈9°/s）是氛围信号而非进度信号（转速与进度无关）。Groove/唱机外产品（Spotify 社区第三方 snippet 的「Circular Album Art/Spinning CD」属用户自制、非官方，不引为产品证据）。**可迁移推导（设计者推断，非实证）**：环形进度恰好落在唱片纹理的同心圆位上，相当于给《网易式盘面》加一圈「已播刻度」——这是本节 D/E/F 的母题来源；中央轴帽播钮对应真实唱机的主轴/适配器。晕动与电量须按网易实测警示处理（§12.4-F/§12.5）。

### 12.2 官方依据三档（圆盘/环进度/中央钮/动效/无障碍）

**官方明确推荐（可直接引用）**：
1. **M3 运动转向弹簧物理系统**：Expressive/Standard 两 scheme × spatial/effects × fast/default/slow；spatial 管位置/尺寸/圆角/旋转，effects 管颜色/透明度；静止坨→横条属 shallow hierarchy 展开/收起，官方定位 container transform 适用场景（英雄时刻、浅层级展开、无缝连接），并警告深层级/频繁使用慎用。展开等效量级锚：Expressive fast spatial ≈350ms、default spatial ≈500ms（官方 web 转换表）。来源：[Motion overview](https://m3.material.io/styles/motion/overview/)、[Motion specs](https://m3.material.io/styles/motion/overview/specs)、[Transitions](https://m3.material.io/styles/motion/transitions/applying-transitions)。
2. **减弱动效**：reduced-motion 时用微妙淡入淡出替代滑动/缩放，禁用装饰性形变（parallax/shape morph）；盘面旋转属装饰形变，须随减弱而关。来源：同上 Transitions 页。
3. **形状**：M3 shape 系统含 built-in shape morphing；完全圆角 = `full`（50% 或 `full` token），圆形封面盘面用全圆角矩形/圆形 clip 实现即可，形状本身不携带固有语义（官方明示 shape versatile, not semantic）——圆盘的「唱片」读法来自纹理/环/轴的组合，不是靠圆形本身。来源：[Shape – M3](https://m3.material.io/styles/shape)。
4. **触控下限 48dp**：可交互元素最小 48dp（含小于视觉尺寸时系统外扩触控区）；盘面整盘 ≥68dp 天然达标，中央按钮视觉可小但整数热区须 ≥48dp 且不得与盘面展开热区重叠歧义（见 §12.3）。来源：[Compose accessibility API defaults](https://developer.android.google.cn/develop/ui/compose/accessibility/api-defaults)。
5. **进度无障碍**：自定义进度组件须带 `progressBarRangeInfo` 语义（current/range/step），让 TalkBack 播报进度变化；确定型 `CircularProgressIndicator(progress)` 本身即标准环实现（determinate，默认无值间动画，可选 `ProgressIndicatorDefaults.ProgressAnimationSpec`）。来源：[Compose semantics](https://developer.android.google.cn/develop/ui/compose/accessibility/semantics)、[CircularProgressIndicator API](https://developer.android.com/reference/kotlin/androidx/compose/material3/CircularProgressIndicator.composable)。
6. **Media3 官方 mini 口径**：MiniController = 封面槽+标题/艺人+播控成行+**线性**进度（§12.1 已述）——官方无「环形进度优于线性」条文；选环形须自证可读性（本节验收 §12.7 覆盖）。

**相邻准则推导（本调研推断）**：①常驻播控 co-planar 原则（§2-1/2 出处不变）→ 盘面贴右缘带、展开条真形变而非凭空换件；②「内容不可遮挡」+ edge-to-edge 指南 → 盘面完整圆时右缘留间隙、环不被窗口边缘裁（F 出血变体例外，见 F）；③容器形变适用 shallow hierarchy → 坨↔条正是浅层级，形变正当、深跳播放页仍不做。

**设计者建议（§12.4–12.5 全部在此档）**：环宽 4–6dp、起点 -90° 顺时针、已播 `primary`/轨道 `onSurface` 低透明、中央钮常显 vs 悬停揭出（触屏取常显半透明）、40s/圈旋转等参数均为综合实证后的建议值，须真机验收后定版，不得称「按官方规格」。

### 12.3 D/E/F 共通盘面语法（先定共性，再列差异；差异见 §12.4）

- **盘面几何**：以正圆盘面为绝对主体。推荐量级：D 外径（含环）76dp、封面圆 64dp、环宽 5dp；E 盘 68dp（外径含环）、翼另计；F 外径 80dp、封面圆 68dp、环宽 5dp。三者封面均由现行条版图做**中心正方裁切后圆形 clip**（16:9 图裁圆必丢左右，验收须以真实封面查构图，见 §12.7）；无封面占位 = `surfaceContainerHigh` 圆盘 + 居中唱片/音乐图标（`primaryContainer` 圆底，口径同设计系统 §5.4 占位），环与中央钮照常。
- **环形进度画法（共通规格）**：Canvas/`drawArc` 自绘或确定型 CircularProgressIndicator 改色（推荐自绘以控轨道与端点）：起点正上方（-90°）、顺时针增长；已播 `primary`、未播轨道 `onSurface.copy(alpha=0.14~0.18)`（深/浅/AMOLED 均可辨，禁写死 hex）；环宽 4–6dp，圆端点（`StrokeCap.Round`）；无曲目（duration≤0）只显轨道圈不显已播弧（口径同 `miniPlayerProgress` 0 值）；加载态环定格在当前比例并整体压暗至 0.38，中央钮换 20dp 加载圈（口径同现行条 :277-282）；更新走 drawPhase 读 progress lambda，叶子 250–500ms tick 推进，不逐帧动画整圆（`animateFloatAsState` 只许用于展开形变尾段，不许绑 1Hz 进度跳动，守设计系统 §4.6）。
- **中央播/停（共通规格）**：按钮位于盘面正中央（轴帽位），视觉 40dp 圆、热区 48dp。**常显半透明浮层**（`Color.Black` 35% scrim 等价 Token `MediaScrim*` 同族 + 白图标，不写散装 hex）：播放时暂停字形以 ~80% 不透明常显，暂停时播放三角 100% 且盘面封面压暗一档——理由：触屏无 hover，Apple 的悬停揭出在手机上不可发现；常显代价是遮封面中心约 1/4 面积，靠封面中心多为构图留白的行业惯例可接受（列验收项核实）。点击语义分区：**点中央 48dp 热区 = 播放/暂停**；**点盘面其余（环与封面annulus）= 展开横条**；点/拖判定过阈值（touchSlop，量级同现行）→ 沿边纵拖，抬手未过阈值回落点按分区。**不赋双击/长按额外动作**（双击与播停首击冲突、长按与拖动起点冲突；展开已有整盘点按入口）。TalkBack：盘面单节点语义，标签含播放状态+章节（口径复用现行 :341），自定义动作「播放/暂停、展开、上移一档、下移一档」，并挂 `progressBarRangeInfo`（current=progress, 0..1）；键盘 Enter/Space 在中央钮聚焦时播停、盘面聚焦时展开（与现行双模板同分工，实现时拆两节点）。
- **信息层级**：盘面态默认**不出标题/歌手文字**（E 的翼只出章节一行，见 E）；标题全量只在展开条出现（复用 `MiniPlayerBar` 口径）。2x 字体下盘面无文字免疫（E 翼例外：翼只 1 行省略、随字号长高向上推盘面，钳制在可用高内）。
- **贴边与间隙（共通推荐）**：**完整圆 + 间隙**为推荐默认——盘面（环外沿）与内容区右缘（已吃 `shellInsets`）留 6–8dp（D 8dp、E 6dp 以翼计、F 例外见下）。理由：环是进度本体，出血裁切直接吃掉 3 点钟方向刻度、进度读数残缺；间隙同时避开系统侧边返回手势带（现行内缩 0 的争指风险登记见 §10.4-4，本轮顺带收敛）。沿边纵拖+1/8 吸附保留（现行政策纯函数不改语义，只换「坨高」入参为盘面外径）；拖动跟手形态与现行同（1:1 跟随+轻微放大反馈可选，不变形）；**展开横条不可拖**（同现行）。
- **模态/切页/记忆**：与现行 E1 全同——模态强制盘面态+全禁、切 destination/页签自动收坨、`rememberSaveable` 比例记忆、clearance 轨形态归 0。盘面禁交互期视觉下沉（`graphicsLayer` alpha/去阴影）不只靠变灰，须 pointer/focus/semantics 三禁（现行口径）。

### 12.4 三候选规格（真实差异：静止态、展开去向、贴边、旋转、复杂度）

#### D — 纯盘面极简（圆盘即全部控件）

- **静止盘面**：76dp 正圆封面盘面 + 5dp 环形进度（-90° 起顺时针，已播 `primary`/轨道 `onSurface` 0.16），中央轴帽播钮常显半透明（视觉 40dp、热区 48dp）。**不旋转**（静止封面保构图可读；旋转独占 F）。无任何文字/翼/状态点。
- **展开态**：单容器形变——宽 76→320dp、高 76→约 78dp（终高按条实测 Intrinsic 算）、圆角 50%→`large`，右缘锚定向左生长；盘面在形变前 60% 收缩并左移、后 40% 落位为条内 56dp 圆形封面（恒圆），环在后 40% 淡出、条底线性进度（复用 `MiniPlayerBar(floating=true)` 配方）接管；中央钮随盘面淡出（条内 48dp 播钮接管）。封面恒常性：盘面圆→条内圆是同图缩放，非方↔圆跳切（修正 §11.1-3 坨方/条16:9 构图不一致，D 统一两态圆构图）。
- **贴边/拖动**：完整圆 + 右缘 8dp 间隙（推荐默认）；纵拖吸附同现行；拖动中盘面原样跟手（不展开不变形）。
- **材质**：盘面靠封面本身区分层次，环轨道即描边收口；阴影走 `TingBiliElevation.floating` 同级（6dp）柔阴影 + 1dp `outlineVariant` 0.55 描边（深色下角色色自动提亮可辨）；无背景模糊（网易实测 blur GPU 代价已证伪，见 §12.1）。与右栏 `surfaceContainerLowest` 卡片的关系：完整圆+间隙读作「停靠在边缘的唱片」，不读残卡。
- **复杂度量级**：**中**。重写坨本体为圆盘组件（封面圆裁+自绘环+中央钮，1 新组件）+ 单容器形变状态（progress 0→1 驱动宽/高/圆角/内容交叉）；展开条复用 `MiniPlayerBar` 但需其封面槽改圆形可选口径（小改）；政策纯函数只换高度入参。触及：`LandscapeMiniBlob.kt`（本体+形变）、`LandscapeMiniBlobPolicy.kt`（尺寸常量）、`MiniPlayerBar.kt`（封面圆形变体）、新增 `DiscProgressRing.kt`（core/ui 或 navigation 包内）。

#### E — 盘面 + 底部小信息翼（圆盘挂章节签）

- **静止盘面**：68dp 圆盘（环宽 5dp，同共通画法）居右上，下方/左下挂一条**小信息翼**：药丸形签（高 28–30dp、宽按文最大约 112dp、左端与盘面左下相切），内含播放状态点（`primary` 7dp，播放时常亮、暂停变 `onSurfaceVariant`）+ 章节文案一行（`bodySmall`，口径同条版副标题，1 行省略）。中央播钮常显半透明同 D。翼是唯一文字面：回答「在哪一章」而盘面保封面。
- **展开态**：形变分两段感——翼在前 40% 向左展开溶入条的文字列（章节文案上滑成条副标题位，标题在形变后 60% 淡入补主标题）；盘面同 D 左移收成条内圆形封面，环后 40% 转线性。翼→文字列是本候选的形变卖点（静止已见的章节不跳位）。
- **贴边/拖动**：盘面完整圆 + 6dp 间隙，翼向左伸出不贴边；纵拖以「盘面+翼」整体计高入政策函数（总高约 106dp），拖动不变形。翼横向多占 44dp 左伸，压行尾面大于 D（代价登记，靠拖动避让同现行）。
- **材质**：翼面 `surfaceContainerHigh` + 1dp `outlineVariant` 描边 + 柔阴影，与盘面同级成一套「唱片+标签签」；深/浅色靠角色色；2x 字体下翼高随文字长（上限钳制、1 行省略优先于增高）。
- **复杂度量级**：**中**。D 的全部 + 翼组件（文字行+状态点）+ 翼→文字列形变衔接（多一层内容交叉时序）。触及文件同 D，另加翼文案沿用 `miniPlayerSubtitle` 现口径（无新文案）。

#### F — 旋转盘面 · 展开飞入横条左侧锚点（黑胶完整母题）

- **静止盘面**：80dp 黑胶盘面——封面圆（68dp）作唱片标签在转动层，中央**轴帽播钮不随转**（独立顶层不旋转，轴帽 28dp 视觉/48dp 热区，`primaryContainer` 底 + `onPrimaryContainer` 字形，如唱机中心适配器）；外圈环形进度 5dp（起点正上顺时针）**与旋转层分离**（环不随盘面转，否则进度起点漂移不可读）。播放时盘面 40s/圈匀速旋转（网易实测同量级）；暂停即停在当前角度；展开形变开始即在 150ms 内转速衰减并回正到最近 upright 角（封面不斜着入条）。
- **展开态**：飞行形变——盘面（已回正）沿左向弧线飞往横条左侧落点缩成 56dp 圆形封面锚点（`sharedElement` 跨态衔接，封面恒常圆），条容器自右缘向左生长、其余播控在盘面落位后淡入；环在飞行后段淡出转线性。区别于 D 的原地容器生长：F 是「盘面先飞、条后长」，锚点感最强（唱片落入唱机臂位）。
- **贴边/拖动（F 独有出血）**：允许**轻微出血**——盘面右缘内缩为 -6dp（约 7.5% 直径被窗口右缘裁），且环在正右方（3 点钟）预留 12° 缺口（determinate 指示器的 gap 惯例），被裁段恰为缺口、已播弧的起止（顶起+顺时针）不被吃；间隙/出血二选一时 F 以出血换「半张唱片探出边缘」的唱机停靠感，其余候选不跟随。
- **旋转的代价与关法（必读）**：晕动——40s/圈=9°/s，属慢速氛围旋转，周边视野长时刺激低但设置阅读时仍可分心；电量/性能——网易实测常开动画 CPU +约 6%、叠加 backdrop-filter 时 GPU 大涨（其已禁用 blur 保旋转）；Compose 侧以 `graphicsLayer.rotationZ` 驱动缓存层旋转可把代价压到单节点离屏绘制，但封面为图片层时仍逐帧重采样。**规格：旋转默认只在 F 且须有三重关**——① 系统动画时长倍率 0/reduced-motion → 不转；② App 后台/窗口不可见/横屏设置页快速滚动中 → 暂停（对应网易 `useWindowShow` 经验）；③ 轴帽钮长按不赋义（§12.3），开关走原型/验收期观察后在使用侧以系统「减弱动效」+ 产品设置（可选后续立项）控制，本期不新增设置页开关。
- **材质**：黑胶纹理 = 封面圆外加 2–3 圈 `onSurface` 0.08 同心细环（drawArc 细线，静态、随面转）区分「唱片」与「普通圆头像」；描边/阴影同 D。
- **复杂度量级**：**中大**。D 的全部 + 旋转状态机（播放/暂停/展开回正/减弱/后台四态）+ sharedElement 飞行衔接 + 出血时环缺口政策。触及文件同 D + 叶内旋转状态（`rememberInfiniteTransition` 或 `Animatable` 线性循环 + `LaunchedEffect(isPlaying)` 启停）；政策纯函数需增「回正角度」纯函数（角度→upright 最短路径）一条，其余复用。

### 12.5 动效规格专章（D/E/F 共通，F 增旋转段）

- **展开**：spatial 弹簧（推荐 `MotionScheme.standard` 的 fast spatial 等效；Expressive 微回弹只许在盘面落点 ≤1.02 处用一次，过冲禁用于容器宽高以防条面抖字）。等效时长 300–400ms（D/E 锚 350ms，F 飞行锚 400ms）；内容交叉：盘面内容前 40% 退、条内控件后 60% 进（clean fades，快交叉避脏帧）；动画中禁交互、结束后解锁（首击不吞：动画中反向点按按当前 progress 折返）。
- **收起**：等效 200–300ms（短于展开），effects 语义加速（emphasized accelerate 等效）；收起钮（保留在展开条左侧形态同现行，但箭头改向左/向盘面动势同向，修正 §11.1-6 动势反向——钮在条左侧、收起动向是向右回缘，图标用向右箭头与动势同向，此点与现行一致不动，仅登记）。
- **播/停图标**：中央钮图标切换走 `AnimatedContent` 交叉淡化+scale 0.9→1，等效 150ms effects 弹簧；盘面压暗切换走颜色 effects 弹簧同步，不跳帧。
- **环进度更新**：无动画直读（drawPhase progress lambda），禁止用 350ms 级 tween 平滑每 tick（会lag 在真实位置后）；展开形变中的环淡出随容器 progress 走，不另起动画。
- **拖动吸附**：沿现行手感升级——跟手期保持位置跟随（确定性），松手弹簧以手指末速为初速吸附最近 1/8 档（velocity 钳上限），取消时弹簧回位（修 §10.4-5 瞬跳偏差）；弹簧 spatial fast、dampingRatio 0.85–1.0。形变进行中被拖动打断→按当前 progress 定格盘面再跟手。
- **F 旋转**：linear 40s/圈匀速（非弹簧），启停各 150ms 速度渐变（effects）；展开回正走最短角路径 150ms；减弱动效/后台/滚动中暂停（§12.4-F）。
- **减弱降级**：系统倍率 0 或 reduced-motion → 形变降为 ≤120ms 纯淡入淡出、无飞行/缩放/旋转，环保留直读（进度是信息非装饰）；2x 字体下 D/F 盘面无字免疫、E 翼 1 行省略钳高；深/AMOLED/动态色：环轨道与描边走角色色，浅色下中央钮 scrim 白字对比由 Token 保证 ≥4.5:1（验收实测）。

### 12.6 推荐排序（待用户拍板，非已决策）

1. **首选 D（纯盘面极简）**。理由：最忠实用户新方向（封面绝对主角+环绕进度+中央播钮三要素全占、无冗余信息面），形变路径最短（圆→圆），不旋转故无晕动/电量账，且把「环可读性/圆裁构图」两个新风险隔离在最简面上先验证；若 D 的环在真机上可读，后续候选都只是加信息（E）或加氛围（F）。
2. **次选 E（盘面+信息翼）**。只在用户认为「静止态不知道在哪一章」时选：翼补章节一行，代价是横向多占边带+2x 钳制复杂度。若巡听场景章节辨识是高频痛点，E 优先于 F。
3. **第三 F（旋转盘面）**。黑胶母题最完整、与网易实证最同源，但旋转是氛围税（分心+能耗+回正状态机），且封面旋转时构图不可读与「封面为主角」自相矛盾——F 只在用户明确要唱片氛围、且接受默认可关策略时选；不作默认推荐。

### 12.7 待拍板问题（压缩至 4 题；推荐在前，拍板前均为备选）

1. **选哪只盘面：D 纯盘面（推荐）/ E 信息翼 / F 旋转盘面？** 推荐 D：先用最简面验证环可读性与圆裁构图，E/F 的增量可后加；选 F 须同时接受「旋转默认可关、晕动/电量观察后定默认开还是关」。
2. **中央播钮常显还是仅暂停时常显、播放时半隐？** 推荐常显（播放 80% / 暂停 100% 压暗封面分档见 §12.3）：触屏无 hover（Apple 悬停先例不可迁移），半隐会让「中央能点」不可发现；若嫌遮封面，可选播放态只显 40% 字形但热区不变——请在原型深/浅两色下看遮挡后定。
3. **盘面点按分区可否接受：中央=播停、盘面其余=展开、双击/长按不赋义（推荐）？** 备选：整盘点按=播停、展开只靠展开条外的显式小箭头（盘面边缘放 20dp 展开角标）——备选更易误学（播停与播放页入口两件事被整盘一个动作包办后，展开入口只剩角标）；推荐分区与现行「坨点=展开、条钮=播停」心智只平移半步。
4. **贴边默认：完整圆+6~8dp 间隙（推荐）还是允许出血？** 推荐完整圆+间隙（环不被裁、避系统返回手势带）；出血只在选 F 时按其 3 点钟缺口方案讨论（§12.4-F）。

### 12.8 验收增补（补 §8.7/§10/§11.9，拍板立项后生效）

- **环可读**：progress 0/25/50/75/100% 四档真机截图环弧起止与轨道对比，深/浅/AMOLED/动态色均可辨已播弧；duration≤0 只轨道；加载态环定格压暗+中央加载圈；切歌环复位不残留上首弧。
- **中央钮分区**：点中央→播停翻转（含图标动画与封面压暗）、点环/封面边→展开、双击不启停不双开、长按不触发、点拖阈值（touchSlop）内微抖判点按不展开、拖后不误播停；键盘中央钮 Enter=播停、盘面 Enter=展开各验一轮；TalkBack 读出 `progressBarRangeInfo` 变化与四自定义动作。
- **形变连续**：展开/收起逐帧 bounds 连续无硬切（控件树采样容器宽高插值）、中途反点折返、旋转中切页定格盘面不续转、模态中途打开→定格坨态禁交互；展开条点面进播放页、收起回盘面路径不回归。
- **F 专属（仅选 F 时）**：播放旋转/暂停停转/展开回正 upright/减弱动效不转/后台暂停 四态各验；出血位环缺口对准 3 点钟、已播弧不过裁；静置 60s 计帧率与发热观察（对照网易能耗警示）再定默认开闭。
- **封面圆裁构图**：以 16:9、方、竖长三类真实封面核圆裁后主体不被环/中央钮糊死；无封面占位盘可辨。2x 字体下 E 翼不裁切、D/F 热区不缩水。

### 12.9 网页原型与自检状态（如实登记）

- **路径**：`docs/prototype-landscape-mini-v3/index.html`（单文件自包含、零外部依赖；旧 v1 `docs/prototype-landscape-mini/` 与 v2 `docs/prototype-landscape-mini-v2/` **原样保留不动**）。舞台复刻横屏三区设置页（H 904×407 / L 1200×641、深/浅色、右栏可滚含危险区行）；候选切换含**现状 E1 对照** + D/E/F。
- **可演示清单**：静止盘面（SVG 环进度分数可视，滑杆实时拖进度）→ 点中央播停（图标/压暗/环推进同步）→ 点盘面展开（CSS emphasized 近似形变：容器宽高圆角过渡 + 内容交叉淡化）→ 横条播控（点面进播放页 toast、› 收起）→ 沿边纵拖（12dp 舞台坐标阈值进拖动态、松手 1/8 吸附）→ 切页自动收坨 → 模态 sheet 模拟锁定 → 深/浅、H/L、放慢 ×3、减弱动效（关形变近似+禁旋转）、F 旋转开关（40s 匀速、暂停/展开停转、中央轴帽不随转）→ 进度滑杆看环在任意比例形态。
- **自检方式（透明）**：本会话 **shell 被拒、browse 对 `file://` 仍拦截**（与 §11.6 同环境），**未实开浏览器逐候选点验**。原型已按上列清单逐条代码走查（pointer 阈值/吸附纯函数同口径、环 dashoffset 与进度滑杆/播放推进共用一处计算、模态路径强制坨态），但**控制台零报错未证、拖动/形变手感未证**，请用户首开确认（双击打开；如有报错请回告行号再修）。不得当作已验收原型。
- **口径注记**：原型点拖阈值 12dp 为舞台坐标（显示缩放时按比例换算屏幕位移），规格正文（§12.3）以 Compose `touchSlop` 量级 ~16–18dp 为准，两者是「原型演示阈沿用旧口径、规格以系统 slop 为准」的关系，落地以系统 slop 为准（同 §10 对原型与实现阈值差异的登记惯例）。

### 12.10 实现复杂度总表（只估算，不写代码）

| 候选 | 新增/重写 | 触及文件量级 | 政策函数 | 与现行复用 |
|---|---|---|---|---|
| D | 新圆盘组件（圆裁封面+自绘环+中央钮）+ 单容器形变 | `LandscapeMiniBlob.kt` 重构 + `Policy` 常量 + `MiniPlayerBar.kt` 封面圆形槽 + 新组件 1 个 | 高度入参换外径，纯逻辑不变 | 订阅叶子、拖动/吸附/模态/切页收坨、条配方全复用 |
| E | D + 信息翼组件 + 翼→文字列衔接 | 同 D + 翼段 | 总高计入，吸附逻辑不变 | 副标题口径复用 `miniPlayerSubtitle` |
| F | D + 旋转状态机 + 飞行衔接 + 环缺口 | 同 D + 旋转/叶内状态 + 政策新增回正角纯函数 1 条 | 新增 `uprightAngle` 纯函数 | 同 D，另需播放态/可见性订阅纪律内取数 |

---

## 13. v4 状态模型修订：播放无钮 / 暂停有钮（2026-12-29 追加；§1–§12 正文不变）

> **决议注记**：用户在 v3（D/E/F）基础上给出新交互模型（下文原话）。本节以 **D 纯盘面为唯一基底** 修订状态模型；E（信息翼）与 F（旋转飞行）不再作为主候选——理由：E 的翼是信息面问题、与本轮「播控收敛到展开条」的诉求无关，本轮不扩大范围；F 的旋转栖牲封面构图可读性且状态机最重，本轮只把其中「慢转」手法降级为播放指示的一种可选层（§13.2），不再整套采纳 F 的飞行/出血规格。§12.7 的四题中 Q2（中央钮常显/半隐）被本节取代，Q1/Q3/Q4 的结论随之调整（中央常显作废，见 §13.3）；其余 §12 规格（76dp 盘面、环画法、贴边间隙、形变、拖动吸附、模态/切页/记忆、clearance=0）保留。

### 13.0 用户模型原文与假设解释（歧义处已显式标注待确认）

用户原文：「我觉得只需要使用暂停状态就够了，播放状态不要在封面中显示按钮，找个更好地方式表示正在播放，其次播放控制的操作，应该让贴边弹出之后再操作」

主编排者转达解释（本节以此为准）：① 收起态播放时中央无任何按钮、封面干净，用指示组合表示正在播放；② 收起态暂停时中央才出现播放三角（半透明轴帽样式），点它直接恢复播放——收起态唯一直接播控例外；③ 播放时的暂停及上下首等控制先进贴边展开横条再操作；④ 收起态点盘面非中央区=展开，点中央（仅暂停时存在）=恢复播放；⑤ 形变/纵拖吸附/模态禁交互/切页收坨/竖屏零影响等既有规格保留。

**假设与待确认歧义（不自行扩大解释）**：
- 假设 A：「暂停状态就够了」指**收起态只需要暂停态的中央钮**（播放态不给钮），而不是整个 App 只保留暂停一种状态——播放/暂停的状态机本身不变，只是播控入口分工变了。此假设与转达解释三条自洽；若用户意指别的，§13.5-Q1 拍板时一并确认。
- 假设 B：中央「轴点」（9dp 静态圆点，见 §13.2）不算按钮——它只是唱片主轴的静态锚点、无字形无按压反馈、不可单独点（点它按整盘点按语义走）。若用户判定「任何中央元素都不要」，删轴点即可，不影响模型（列在 §13.5 备注，不单列拍板题）。
- 待确认：「点中央直恢」vs「点中央先展开」即 §13.5-Q1，本节默认前者、原型做成开关，不替用户定死。

### 13.1 行业实证：「不放按钮时如何表示正在播放」

| 产品/形态 | 来源 | 播放中指示手法 | 可迁移点 |
|---|---|---|---|
| **YouTube Music（列表内指示）** | [YouTube 官方社区 · 2024 新功能汇总](https://support.google.com/youtubemusic/thread/266600929/youtube-music-new-features-highlights-mar-2024)；[9to5Google 转述](https://9to5google.com/2024/04/01/youtube-music-new-features/) | 官方原文：移动端列表用「时髦的动态均衡器图形」表示当前播放，且**随歌曲节奏律动**（moves to the tempo） | **律动均衡器是最有据可依的「无钮播放指示」**：小柱律动=在播，停=不在播，无需按钮即可辨识 |
| **Spotify（Now Playing Canvas）** | [Spotify for Artists · Canvas 官方页](https://artists.spotify.com/canvas)；[Spotify Community FAQ](https://community.spotify.com/t5/FAQs/Spotify-Canvas-Clips/ta-p/4715120) | Canvas 以短循环视觉**替换封面**出现在 Now Playing；官方 FAQ 明示已优化为极低数据/电量、可在设置关闭 | 封面本身动起来是官方级「播放中」表达且有电量治理先例；但 Canvas 是艺人内容、非控件指示，只取其「低成本循环动效」治理经验 |
| **Spotify（列表行均衡器）** | 仅第三方设计套件旁证（非 Spotify 官方文档），**证据等级弱**，不作为官方结论 | 设计套件述为：当前行标题变色 + 封面角 3 柱均衡器随播动画、暂停冻结 | 仅作形态参考：3 柱小均衡器是业界通用的「在播」纹样；本节引用时标注弱证据 |
| **网易云音乐（黑胶盘面）** | [网易云技术团队《桌面端 3.0 改版性能之旅》](https://segmentfault.com/a/1190000044864056)（官方团队技术文） | 底部播放条黑胶以 **40s/圈匀速旋转**表示在播；唱针随播放/暂停动作（竞品文旁证）；官方实测常开动画 CPU **+约 6%**，后台（最小化/托盘/mini）自动暂停动画，后把 `backdrop-filter` 模糊禁用保旋转 | **慢转是有官方性能账的成熟手法**：角速度 360°/40s=9°/s 匀速、暂停即停；电量治理三件套（后台停、减弱关、模糊让位）可直搬 |
| **QQ 音乐（唱片动效）** | [腾讯 ISUX《QQ音乐V5设计过程》优设转载](https://www.uisdc.com/qq-music-v5-design)（腾讯设计团队原文转载） | 播放页与 MiniPlayer 都有旋转唱片；官方细节：**播放页唱片转速约 MiniPlayer 慢一倍，按线速度同步调角速度**（大盘角速度小、小盘角速度大，边缘线速度一致）；MiniPlayer↔播放页用分层形变动画衔接 | 两个可迁移参数：① 小盘面（76dp）角速度应按线速度折算、比大唱片快，与网易 40s/圈同量级不冲突；② 展开形变「分层不同轨迹」与 §12.5 容器形变同路 |
| **Apple Music（MiniPlayer）** | [Apple Support · MiniPlayer on Mac](https://support.apple.com/guide/music/use-music-miniplayer-mus71d7dcfce/mac) | 官方仅述悬停封面显控件；**无「播放中指示」公开证据**（不编造） | 反面参照：Apple 靠 hover+条内状态，触屏无 hover，故其路不可直接迁移（§12 已述） |
| **Media3 / Material 官方** | [Media3 MiniController API](https://developer.android.google.cn/reference/kotlin/androidx/media3/ui/compose/material3/MiniController.composable)；[M3 Transitions](https://m3.material.io/styles/motion/transitions/applying-transitions) | MiniController 以线性进度+控件成行表状态，无「无钮指示」条文；M3 减弱动效要求：reduced-motion 时以淡入淡出替代形变、关装饰动画（旋转属装饰） | 官方只给降级义务不给指示配方；降级口径以此为准（§13.2） |

**手法提炼（与用户诉求的对应）**：
1. **盘面慢转**：最有产品实证（网易 40s/圈、QQ 线速度同步）。与进度环关系：转的是封面层、环是独立静止层（顶起顺时针），两者角速度无关、互不干扰——误读风险是「用户把转动当进度」，缓解靠环的起止缺口（顶起）与转速恒定（进度是变速累积、旋转是匀速循环，节律不同）。
2. **环上/环内律动小柱**：YTM 官方动态均衡器有证。放在环**内侧**（封面边缘内圈）而非压在环线上：压线上会与已播弧端点混淆、误读进度；内侧小柱只表达「有声在播」。律动用相位错开的正弦脉动模拟律动感（不真采音频频谱，成本近零，与 YTM「随 tempo」的效果等价但不可宣称真同步）。
3. **进度环推进本身**：已播弧随播放单调增长，本身就是最弱但零成本的在播信号；暂停时弧停。单独用它不够（静置读设置时弧几分钟才动一格、易被读作静态轨道），须与 1/2 至少叠一层。
4. **呼吸缩放/光泽扫过**：无头部产品公开证据（Spotify Canvas 是内容层非控件层，不能冒充），本轮不采用，仅在对照表登记为「无实证，不推荐」。
5. **中心轴帽呼吸光点**：无产品公开证据。仅保留静态轴点（9dp，无呼吸）作唱片锚点；呼吸光点与「中央不要按钮」的诉求边界模糊（呼吸点易被读作可点），不推荐呼吸化。

### 13.2 推荐「播放中指示」组合（两层上限）与规格

**推荐组合：慢转（封面层）+ 环内律动小柱，两层叠加；轴点静态锚点不计层。**
- **慢转**：封面层 40s/圈线性匀速（9°/s，与网易实测同量级；QQ 线速度口径下 76dp 小盘可取 30–40s/圈区间，验收时以观感定）。暂停即停在当前角（`animation-play-state` 等价：`Animatable` 停在当前值，不回正）；展开形变开始时 150ms 内衰减回正到 upright（同 F 口径，只在指示层保留）。环与轴点独立不转。
- **律动小柱**：24 枚 3dp 宽小柱沿环内侧圆周均布（半径=环内沿再内收约 4dp），`primary` 色、不透明度 0.35↔0.95 相位错开（每枚延迟错开约 130ms 等效正弦），周期约 1s；暂停全部冻结在中位亮度。**冲突处理三条**：① 小柱全程不跨越环线（内收留白 ≥2dp），不与已播弧端点同位；② 小柱亮度脉动无方向性（不顺时针传播），避免被读作进度推进；③ 展开条内线性进度接管后，律动小柱随盘面淡出，不在条内留残影。
- **减弱动效降级**：系统 reduced-motion / 动画倍率 0 → 慢转停（封面静止）、律动冻结为静态半亮点阵，只剩环进度推进+轴点+封面压暗分档表状态（与展开条暂停态靠「有无中央钮」直接区分，降级后仍可辨）。后台/不可见/横屏快速滚动中暂停两层动画（网易 `useWindowShow` 经验直搬，建议口径）。
- **电量/晕动**：慢转是持续单节点旋转（Compose `graphicsLayer.rotationZ` 缓存层，代价远小于整页重组；网易 +6% CPU 是 Web CSS 全局动画口径，不直接等同 Compose，但仍须以三重关兜底：减弱关、后台关、不可见关）。9°/s 慢速旋转的晕动风险低，主要风险是阅读设置时的周边注意力分散——原型「慢转单独」开关可与律动对比后由用户拍板（§13.5-Q2）；若拍板不要转，只留律动一层亦成立。

**对照表**：

| 指示方式 | 可辨识度 | 与环进度冲突 | 动效成本 | 实现复杂度 |
|---|---|---|---|---|
| 慢转（封面层） | 高（整盘在动） | 低（环独立层、匀速 vs 进度累积节律不同） | 中（持续旋转，须三重关） | 中（旋转状态机+展开回正） |
| 环内律动小柱 | 中高（YTM 官方同纹样） | 中（须内收留白+无方向脉动防误读） | 低（24 枚_transform/opacity 合成层） | 小–中（相位脉动+冻结态） |
| 两者叠加（推荐） | 高 | 低（两层分工：转给氛围、柱给状态） | 中 | 中 |
| 仅环推进 | 低（长曲几乎不动） | 无 | 零 | 零（已是规格） |
| 呼吸缩放/光泽扫过 | 中 | 中（缩放读作选中态） | 中 | 中——**无产品实证，不推荐** |
| 中心呼吸光点 | 低 | 低 | 低 | 小——**易被读作按钮，与诉求相悖，不推荐**；静态轴点替代之 |

### 13.3 状态机图（文字版）与既有规格保留项

```
                    点盘面(非中央)                 条内点暂停
  ┌──────────────────┐  ───────────────►  ┌──────────────────┐
  │ 收起·播放          │                    │ 展开横条           │
  │ 中央无按钮(仅轴点)  │  ◄───────────────  │ 播/停·上下首(示意)  │
  │ 慢转+律动 在动      │   收起钮/切页收坨   │ 条底线性进度        │
  └────────┬─────────┘                    └────────┬─────────┘
           │ 条内暂停后收起(或展开态暂停收起)          │ 条内暂停
           ▼                                          │
  ┌──────────────────┐   点中央钮               ┌──────┴─────────┐
  │ 收起·暂停          │  ───────────────────►  │ 展开横条(暂停)   │
  │ 中央播放钮现身     │   直接恢复(默认口径)     │ 点条内播放恢复    │
  │ 慢转停·律动冻      │   或先展开再操作(开关)   └────────────────┘
  │ 封面压暗一档        │
  └──────────────────┘
```
- 点按分区（收起态）：播放时整盘点按=展开（中央只有轴点、无独立热区）；暂停时中央 48dp 热区=恢复（或先展开，按 Q1 开关）、盘面其余=展开；拖动过阈值=沿边纵拖（同现行 12dp 演示口径/系统 touchSlop 量级），拖后不触发点按。
- 模态打开：强制收起态+全禁（播放/暂停两态均适用，指示动画随禁交互停摆或定格，关闭后按打开前状态恢复）；切页签/切 destination：展开自动收坨回当前播放状态对应收起态。
- 保留规格：76dp 盘面+环画法（顶起顺时针、`primary`/轨道低透明）、贴边 8dp 间隙完整圆、展开形变与弹簧口径、1/8 吸附、clearance=0、会话内比例记忆、竖屏零影响、TalkBack 标签随状态分模板（播放模板不含播停动作、暂停模板含「播放」自定义动作、两态均含展开/上下移与 `progressBarRangeInfo`）。
- 与 §12.3 的差异点仅三处：① 中央钮由「常显双态」改为「仅暂停现身」；② 新增播放指示层（慢转+律动，可选一层）；③ 播放态点按语义由「中央=暂停」改为「整盘=展开」（暂停动作收敛至展开条）。

### 13.4 与现行代码的差异点与预计触及面（只估算，不写代码）

| 变更 | 触及面量级 |
|---|---|
| 坨本体改盘面（圆裁封面+自绘环+轴点） | `LandscapeMiniBlob.kt` 重构（同 §12.10-D 的量级） |
| 中央钮条件化（仅暂停组合、48dp 热区） | 同文件内节点拆分（轴点/中央钮两节点随状态切换），语义模板改两态文案 |
| 播放指示层（慢转状态机+律动小柱） | 新增 1 组件量级；慢转需播放态/可见性启停，律动走 drawPhase 相位，不新订阅播放进度（守 F4a 叶子纪律） |
| 展开条加上下首钮（若 Q3 拍板加） | `MiniPlayerBar.kt` 现无上下首钮（§10 已登记），加钮需与竖屏条口径一并议——本轮默认只在横屏展开态示意，落地与否按 Q3 |
| 政策纯函数 | 高度入参换盘面外径即可，吸附/展开顶距逻辑不变；慢转回正角为可选中纯函数（角度→upright 最短路径） |

### 13.5 待拍板问题（最多 3 题；推荐在前，拍板前均为备选）

1. **暂停时点中央：直接恢复播放（推荐）还是先展开再在条内恢复？** 推荐直恢：暂停是「误触/想继续」的最高频单点（来电打断、想接着听），一步恢复符合预期；「先展开」则两态点按完全统一（中央永远等于展开），一致性更好但多一步。原型已做开关（默认直恢），请在原型两种口径各点一次再定。
2. **播放指示偏好：慢转+律动两层（推荐）/ 只律动 / 只慢转 / 都不要只靠环推进？** 推荐两层：慢转给氛围、律动给状态可辨识度；只律动最安静省电（封面静止、构图完整）；只慢转最有唱片感但封面不可读。原型分段开关可直接对比三态，减弱动效下三态自动同降级。
3. **展开横条是否加上一首/下一首？** 现行竖屏宽屏条均无上下首钮（§10 登记）；加之则横屏展开条成为全站唯一带上下首的 mini 形态，与 Media3 MiniController 默认三钮口径同向（§12.1），但与竖屏条不一致。原型已备示意钮（点了只给 toast、不接真实切歌语义），拍板「加」时须连带议竖屏条是否同步，涉及产品语义、须用户明确认可。

备注（不单列拍板）：静态轴点（假设 B）若用户判定中央元素一律不要，删之即可、模型不变。

### 13.6 原型与验收增补

- **原型**：`docs/prototype-landscape-mini-v4/index.html`（单文件自包含，v3 原样保留）。舞台仍为横屏设置页，基底 D 盘面；控件含：播放指示分段（慢转/律动/两者）、暂停中央钮口径开关（默认直恢）、H/L、深/浅、进度滑杆、放慢×3、减弱动效、模态 sheet 模拟、切页自动收、重置位置。卡死修复四件套已带入（scrollbar-gutter、fit rAF 合并+宽度缓存、pointermove 零布局读+rAF 合并、后台跳过定时器+滑杆拖动不回写）。
- **状态机演示链（验收时照此点）**：播放无钮（轴点+指示动）→ 点盘面展开 → 条内暂停 → 收起见暂停钮 → 点中央恢复（直恢口径）→ 切指示三态对比 → 展开条内上下首示意 → 沿边拖动吸附 → 切页自动收 → 模态锁定 → 深/浅+H/L → 进度滑杆看环。
- **验收增补**：① 播放收起态中央无可点按钮（控件树仅轴点装饰节点）、暂停收起态中央钮热区≥48dp 且 TalkBack 动作集只在暂停模板出现「播放」；② 两层指示各自启停/冻结/展开回正/减弱降级四态实测，静置 60s 计帧率与发热（对照网易能耗警示）再定默认层数；③ 律动小柱不被误读为进度（5 名不知情者看图指认已播弧，无人把小柱脉动当进度端点为过）；④ 展开条暂停→收起回落的封面压暗与中央钮现身同帧完成、无闪烁。竖屏零影响按 §12.8 既有项回归。

---

## 14. 实施收尾（2026-12-29，用户三拍板后 v4 盘面落地；§1–§13 结论正文不变）

> 本节为终局收尾：§13.5 三题至此均被用户决议取代，保留作历史记录、不再作为待决口径。下文与 `docs/ADAPTIVE_REFLOW_PLAN.md` §9「横屏 mini v4 盘面」条及三关事实一致。§11 旧 A/B/C 否决注记（§12 卷首）与本节呼应：A/B/C 未复活，v4 以 D 基底 + §13 状态模型落地。

### 14.1 用户三拍板（原文口径）

1. **暂停中央直恢 + 其余展开**：收起-暂停时中央半透明播放钮现身、点它直接恢复播放；点盘面其余区域（含播放态整盘）= 展开横条。§13.5-Q1 就此关闭（原型开关默认直恢与决议一致，不再保留「先展开」备选）。
2. **慢转 + 律动两层、中央无钮**：收起-播放时封面中央不显示任何按钮（仅 9dp 静态轴点装饰节点），以慢转（40s/圈只转封面层）+ 环内 24 柱伪律动两层指示表示正在播放。§13.5-Q2 就此关闭。
3. **展开横条不加上下首**：§13.5-Q3 就此关闭——横屏展开条与竖屏条同口径只有播停 + 点面进播放页 + 收起钮，不新增上一首/下一首（全站一致优先于 Media3 三钮默认口径）。

### 14.2 落地终值（与 §13.2/§13.3 规格的对应与实现收敛）

- **本体**：`LandscapeMiniBlob.kt` 重写——76dp 圆盘（完整圆贴右缘）+ 5dp 环形进度（顶起顺时针，已播 `primary`/轨道 `onSurface` 0.16 角色色；无时长仅轨道、加载整环压暗 0.38 定格）+ 64dp 圆裁封面旋转层；竖屏 `MiniPlayerBar`/`MiniPlayerOverlay` 路径逐字不变（零影响）。
- **中央三态（单节点纪律）**：播放 = 9dp 轴点装饰节点（无语义、无热区）；暂停 = `MediaScrimSoft` 半透明 48dp 轴帽播放钮（`MediaOnScrim` 图标，独立可聚焦节点、键盘 Enter 播停，热区由中央分区单点消费防双触发）；加载 = 48dp 槽内 20dp 加载圈（加载模板替换中央区，动作集同步收敛）。盘面本体保持**单个进度语义节点**（`progressBarRangeInfo` 挂盘面节点、值 = position/duration 同步，展开态容器 `mergeDescendants=false` 沿现行审查结论）——首轮审查 P1「进度语义重复」即由此收敛关闭。
- **两层指示**：慢转只转封面层（`graphicsLayer.rotationZ`，40s/圈线性，暂停停当前角、展开 150ms 最短路径回正、环与轴点独立不转）；24 枚环内律动小柱独立静止层（不跨环线、黄金角错相无方向脉动，暂停冻结于 0.5 中位亮度帧）；减弱动效取**运行中监听**（设置变更即时生效，非一次性读取）：开则慢转恒 0、律动静止半亮、形变降级 120ms 淡入淡出类，关则恢复——首轮审查 P1「一次性伪降级」由此关闭。外层折返（形变中断按当前 progress 从现值折返）沿 §12.5 口径实现并有单测探针。
- **展开形变**：单容器 `Animatable` progress 插值（展开 300ms / 收起 240ms，`FastOutSlowInEasing`，内容前 40% 退盘面、后 60% 进横条，动画落定前条内播控由守卫吞下）；终高取 **`MiniPlayerBar` 本体固有高测量**（不限高、只测条本体防容器高反馈自锁）——首轮审查 P1「展开高自锁」由此关闭；圆角走 `createOutline` 公开 API 插值（终点 `TingBiliShapes.large` 16dp）。模态期间清子语义（子节点语义随强制坨态一并清除，触控零回调有单测）。
- **保留骨架**：沿边纵拖 + 1/8 吸附（松手仍现行 225ms tween，见 §14.4 偏差）、切页自动收坨、模态强制收坨禁交互、会话内 `rememberSaveable` 比例记忆、轨形态 clearance=0、内缩常量 0（相切不出血，集中政策文件一处可调）。

### 14.3 三关结论（事实汇总，与 REFLOW §9 本条一致）

- **GATE_PASS**：564 条单测全过（政策 24 条含慢转/律动纯函数与中央热区分区、UI 17 条含 morph reversal 探针/1x 87dp 与 2x 不裁/单进度节点/模态触控零回调/加载动作集、`NavigationTest` mini 13 条）+ `lintDebug` 0 新增 + `assemblePerfDebug` R8 过；中途三轮编译错（`Animatable` 类型参、`Constraints` 包名、`Outline.RoundedRect` 及 3 条 UI 断言连环错）已逐修（历史事实）。
- **DEVICE_PASS（核心直测）**：播放中央无钮（两帧角度差证慢转在转）、暂停中央 48dp 直恢直测 ×2、点盘面展开 320×76 无上下首、沿边拖吸附、模态 sheet 强制收坨、切页收坨、2x 展开终高 121.7dp 节点完整不裁、进度单节点静态读数、竖屏 mini 在场时盘面零命中。1x 真机展开终高 78dp vs 单测名义 87dp 差 −10.3% 记 P2 口径差（Robolectric 文本度量 72 vs 真机 63），不作失败项。C 减弱动效 0 倍率真机未直测（`settings put` animator 命令图案被工具权限拒），按政策 24/24 推定终判 PASS 记残余。
- **REVIEW_PASS**：首轮 BLOCK P1×3（展开高自锁 / 进度语义重复 / 减弱动效一次性伪降级）整改复核全关；新 P2×3 登记不阻塞（`p>0.4` 首测固有高台阶、`createOutline` 未 `remember` 每次重算、reversal 探针 271dp 阈值脆弱）；既有 P2 不重复登记。

### 14.4 P2 遗留与预期偏差（登记不阻塞）

1. **口径差**：1x 展开终高真机 78dp vs 单测名义 87dp（−10.3%，Robolectric 文本度量 72 vs 真机 63）；2x 真机 121.7dp 已直测不裁。
2. **新 P2×3**：`p>0.4` 首测固有高台阶（形变中段高度可能突跳一帧）；`createOutline` 未 `remember`（每次重算 Outline，量级小）；reversal 探针 271dp 阈值脆弱（改窗宽/字体后探针需复核）。
3. **既有偏差沿登记**：吸附仍 225ms tween 非弹簧速度继承；`onDragCancel` 瞬跳回原位（§10.4-5）；盘面间隙常量 0 非 §12.3 推荐 6–8dp（相切不裁切，一处可调，真机争指证后再议）。
4. **验收残余（真机未覆盖）**：TalkBack 全程未启；减弱动效 0 倍率真机未直测（仅政策推定）；律动帧级亮度、形变中间帧未直测；暂停偏心点按真人落点未测；竖屏顶层底栏形态直测未覆盖（竖屏本体零改、盘面零命中已测）；真实音频律动未接（确定性伪同步，不得宣称真同步）。

### 14.5 后续可选跟进（不阻塞签核）

- 固有高预测/预热：形变启动即测条本体固有高（消除 `p>0.4` 首测台阶的观感突跳）；
- `createOutline` 结果 `remember`（以尺寸+圆角插值值为键）；
- reversal 探针改相对阈值（按可用宽比例而非绝对 271dp）防窗宽/字体变动误报；
- TalkBack 真机一轮：两态动作集、中央独立焦点、`progressBarRangeInfo` 读数、1x/2x 热区不缩水；
- 减弱动效 0 倍率真机补测（权限放行后以系统设置直测运行中切换降级）。

