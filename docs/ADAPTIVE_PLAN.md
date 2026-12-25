# 自适应布局开发计划（横版 / 平板 / 折叠内屏）

> 本文件是跨会话的计划存档：新会话先读本文件 + `docs/ACCEPTANCE_ADAPTIVE_PHASE1.md` 再动手，不要凭记忆重定方案。

## 总原则

> **本计划是活文档，不是定版图纸。** 开发过程中每完成一项、每遇到问题、每产生建议或变更方案（如 2B 内容划分、实现选型），都要当场回写更新本文件并随最近一次代码提交一并入库；下游分期内容允许被上游实测结论推翻改写，禁止按旧计划硬做到尾。文末「状态记录」为流水账，只追加不改写历史条目。
>
> 已定不再议的项（推翻须在状态记录写明理由）：

- 按**窗口尺寸类**布局，不按设备类型/方向判断（官方 Adaptive Apps 方案：developer.android.com/develop/adaptive-apps）。
- 断点：Compact <600dp / Medium 600–839 / Expanded 840–1199 / Large 1200–1599 / XL ≥1600；以宽为准。
- 导航：Compact 底部栏；≥600dp 收起轨 80dp。**不用 220dp 展开宽轨**（仅 4 个一级目的地，手机横屏 904dp 窗宽下展开轨占 1/4，2026-12-23 实测决定）。
- 不锁方向（Manifest 已删 `screenOrientation`；API 36+ 在 sw≥600dp 本就忽略方向锁）。
- 列表行类大屏限宽：`centeredContentWidth()` 居中封顶 840dp（core/ui，已有）。
- 尺寸类单点决策：`rememberMainNavigationSuiteType()`（WindowLayout.kt），页面禁再自行读尺寸类；叶子组件用自身约束（BoxWithConstraints）。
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

## 二期 B：播放页双窗格（已完成，2026-12-23）

最终划分（用户拍板，中途由「队列窗格」改「字幕窗格」）：

- 主窗格（62%）：顶栏 + 封面 + 章节行 + 进度/控件/辅助栏；章节/队列仍走原底部弹层。
- 支撑窗格（38%）：字幕——复用 `FullscreenLyricsList`（点行跳转+撤销同款逻辑，空白点击在窗格内无动作）；无字幕时退 `MiniLyricCard` 状态面。
- 触发：窗口宽 ≥840dp 且非全屏歌词；竖屏/窄窗退单窗格原样。
- 实现：手搓（BoxWithConstraints 判实际宽高），不引 adaptive-layout。章节弹层内容顺带抽为 `ChapterQueueContent` 与弹层共用一份逻辑（备用）。
- 矮窗问题（手机横屏高 407dp）：主窗格固定内容溢出、辅助栏出屏。初版解法 compactTwoPane 紧凑+滚动兜底（已被下方 D 三栏取代，代码保留为兜底路径）。
- **再版（用户实测选型 D，2026-12-23 已落 App）**：矮窗改三栏——左封面（正方形高度锁定）+章节、中栏字幕、右栏操作（进度+控制+辅助靠底，上方留空待定）；辅助栏窄栏紧凑模式（AuxItem 内边距 4dp/图标 18dp）解决 5 项溢出。
- 平板双窗格封面响应式：高度上限由 38% 窗高改 48%（实测 55% 时辅助栏被挤出半截，48% 时封面近全宽、章节/进度下推、辅助栏完整可见）。

验收：
- 平板横屏（Expanded+）：主窗格与支撑窗格同屏可见，比例约 2:1，内容不被铰链/边缘遮挡。
- 缩窗/竖屏：自动退回单窗格现状，封面、歌词、控件齐全，章节从原入口（章节按钮）到达。手机横屏（904dp）走紧凑双窗格，辅助栏可滚达。
- 旋转与折叠切换：播放不中断、队列与选中项不丢、返回行为正确（单窗格返回回列表、双窗格不误退）。
- 拖拽分隔条（如实现）：两窗格最小宽度有下限，不会出现 0 宽窗格。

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
