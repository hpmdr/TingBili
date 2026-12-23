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

## 二期 B：播放页双窗格（需先定内容划分，再动手）

官方 SupportingPane 模式（主约 2/3 / 支撑约 1/3，Expanded+ 才双开，窄窗退单窗格）：

- 主窗格候选：封面/歌词 + 播放控制（PlayerScreen 现有主体）
- 支撑窗格候选：播放队列（UpNext）、简介/分P 列表 —— **划分待用户拍板后写回本节**
- 实现选型待定：官方 `SupportingPaneScaffold`（adaptive-layout 依赖，Experimental API、自带铰链避让）vs 手搓尺寸类分支（贴合现有 NavHost）。倾向手搓，除非铰链避让需求明确。

验收：
- 平板横屏（Expanded+）：主窗格与支撑窗格同屏可见，比例约 2:1，内容不被铰链/边缘遮挡。
- 缩窗/竖屏/手机：自动退回单窗格现状，封面、歌词、控件齐全，支撑内容可从原入口到达。
- 旋转与折叠切换：播放不中断、队列与选中项不丢、返回行为正确（单窗格返回回列表、双窗格不误退）。
- 拖拽分隔条（如实现）：两窗格最小宽度有下限，不会出现 0 宽窗格。

## 三期：折叠屏姿势（有设备再做）

- `currentWindowAdaptiveInfoV2().windowPosture` / `collectFoldingFeaturesAsState()` 感知铰链。
- Tabletop（半开横铰链）：视觉上半 + 控件下半（播放页优先）；双窗格避开竖铰链（`HingePolicy.AvoidSeparating` 思路）。
- 目前无折叠设备验证条件，模拟器（1:1 / 4:3 内屏）先行，真机后补。
- 验收：模拟器折叠/展开与桌面/书本姿势切换时，控件不压铰链、可点可达；展开横屏≈平板双窗格验收标准，折叠外屏≈手机 Compact 验收标准。

## 设备与安装约定

- 平板 HA2CK1JW（TB335FC）：官方包 vc36，本机包须 `APP_VERSION_CODE=36` 构建才可覆盖，数据保留。
- 手机 duchamp：新包为 release 签名，与旧 debug 签名包不兼容，覆盖须先卸载（会清数据，用户已备份）。
- 构建一律 `--no-daemon`；真机读状态用 `android layout`，操作用 `android input` 选择器（见 AGENTS.md）。

## 状态记录（流水账，只追加：日期 + 事项 + 结论/问题/建议）

- 2026-12-23：一期完成并提交（afabf42）；二期 A 为下一步。每个分期均已注明验收口径，验收以对应设备实测为准（控件树+截图），未过不进下一期。
- 2026-12-23：确立活文档规则（见总原则）——用户打算以 goal 模式一口气完成二三期；执行中须逐项回写：完成项勾选、实测问题、被推翻的方案及理由、新建议，不得只改代码不改记录。
- 2026-12-23：二期 A 完成（21 文件，lint+受影响模块单测绿）。平板横屏抽验外观/我的/B站收藏三页均 840dp 居中。问题记录：无。
