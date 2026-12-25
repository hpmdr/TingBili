# 播放页自适应改造计划（活文档）

> 规则：本文件是本次改造的唯一计划与进度记录。每完成一步必须回写「进度记录」，
> 写明**改了什么、怎么改的、验证结果、对应提交**；执行中发现原方案不合理时，
> **先停止修改，把问题与备选方案写到这里并询问用户**，用户拍板后再继续。
>
> 范围：`feature/player` 播放页（重点 `PlayerScreen.kt`）的横竖屏自适应、文件拆分、
> 政策收口、无障碍与回归验证。不改数据库、网络层、播放器核心逻辑。

## 审计结论（2026-12-25）

当前 `PlayerScreen.kt` 共 3183 行，横竖屏不是按方向判断，而是按根容器约束分成三套布局骨架：

| 条件（`PlayerScreen.kt:308-313`） | 布局形态 | 代码位置 |
|---|---|---|
| 宽 ≥ 840dp 且 高 ≥ 480dp，非全屏歌词 | 宽屏双窗格：主窗格 62% + 右侧字幕 38% | `else` 分支 + `PlayerScreen.kt:839-923` |
| 宽 ≥ 840dp 且 高 < 480dp，非全屏歌词 | 矮窗沉浸横屏：隐藏状态栏，左封面/播控 + 右字幕/辅助 | `PlayerScreen.kt:314-605` |
| 其他（竖屏、窄窗、旧手机横屏、窄分屏等） | 单列竖排；全屏歌词时切全屏歌词分支 | `PlayerScreen.kt:607-838`、`724-760` |

共享叶子组件（进度条、辅助栏、字幕列表、播放按钮、收藏等）是复用的，但三套骨架各自组合，
其中矮窗沉浸分支重复手写了顶栏、封面、章节行、进度、播控与辅助栏。

### 已确认的问题

- **P1 覆盖缺口**：矮窗分支门槛是「宽 ≥ 840dp 且 高 < 480dp」。老款 16:9 手机横屏
  （如 640×360dp）、小屏横屏（568×320dp）、窄分屏会掉入普通单列非紧凑分支，封面不限高、
  Column 不滚动，存在溢出/裁切风险。`docs/ADAPTIVE_PLAN.md` 表格里这些设备被算作已覆盖，
  与实际条件不符。
- **P1 死代码**：`if (compactTwoPane) ... else ...` 的 `else` 分支中 `compactTwoPane` 恒为 false，
  `mainScrollState`、`verticalScroll`、`titleMaxLines`、多处紧凑间距与 `0.20f` 兜底均为不可达逻辑。
- **P1 决策源不统一**：壳层已用 `currentWindowAdaptiveInfoV2()` 做 `LocalCompactHeight` 单点决策，
  播放页又用原始 `maxWidth >= 840.dp` / `maxHeight < 480.dp` 自行判断，魔法数字散落且可能与壳层不一致。
- **P2 代码组织**：3183 行单文件内塞入三套布局 + 全部弹层 + 全部叶子组件；跨文件复用需处理
  `private` 可见性；布局维护容易改一处漏一处。
- **P2 Edge-to-edge**：只加了 `statusBarsPadding()` / `navigationBarsPadding()`，横屏挖孔/刘海位于
  左右侧时没有 `displayCutout` / `safeDrawing` 安全区处理。
- **P2 沉浸状态栏**：只按窗口形状隐藏状态栏，且退出时仅 `show(statusBars)`，未恢复之前的
  `systemBarsBehavior`；直接 `context as? Activity` 不如复用 `findActivity()` 稳。
- **P2 无障碍/大字体**：紧凑进度条触摸区 24dp（常态 32dp）、紧凑辅助按钮宽度可能小于 48dp；
  矮窗布局使用固定 `128.dp` 高度预算，大字体下可能挤压。
- **P3 状态保存**：各弹层开关用普通 `remember`，旋转会丢；`lyricFullscreen=true` 时旋转到矮窗
  会退出矮窗沉浸分支（`twoPane=false`）。

## 目标架构：按职责拆文件（保留同包，2026-12-25 复议为 7 个文件）

结论：**原 9 文件方案过细，没必要。** 官方没有规定文件数量：

- Kotlin 官方 Coding conventions（Source file organization）：语义紧密相关的多个声明鼓励放在同一文件，
  只要文件大小合理（不超过几百行）；文件命名描述内容，避免为了放扩展函数而单独建文件。
- Android Kotlin style guide：文件内容聚焦单一主题，不相关声明才拆开；不限制一个文件里声明数量；
  尽量减少同一文件里的 public 声明。
- Android 架构建议：约束的是 ViewModel 屏级使用、状态提升/无状态 Composable、UI 层分离，
  没有规定「一屏几文件 / 一布局一文件」。

用户提出的「主文件 + 三个布局文件」在结构上成立，但当前 `PlayerScreen.kt` 里除了三套布局，还有约
1100 行弹层正文、约 670 行共享控件、约 360 行歌词组件；如果只拆三个布局，这些要么继续塞在主文件
（主文件仍约 2000+ 行，不符合 Kotlin「几百行」建议），要么复制/跨文件暴露给三套布局（更差）。
因此推荐**折中 7 文件**（不追求 9 文件那样一个职责一个文件）：

| 文件 | 职责 |
|---|---|
| `PlayerScreen.kt` | 唯一公开入口：VM 状态收集、弹层开关、布局模式判定/分发、`SheetOverlayHost` 挂载；布局模式枚举与判定函数约几十行可先留在此文件，膨胀后再抽 |
| `PlayerLayoutSinglePane.kt` | 单列竖排布局（竖屏/窄窗/平板竖屏） |
| `PlayerLayoutSupportingPane.kt` | 宽屏双窗格布局（主窗格 + 字幕支撑窗格） |
| `PlayerLayoutCompactLandscape.kt` | 矮窗横屏沉浸布局；窄矮窗紧凑单列兜底（若体量小）先放同文件，本质同属「高 Compact」族 |
| `PlayerComponents.kt` | 共享控件：顶栏、章节头、收藏心、进度、播控行、辅助栏、播放按钮等 |
| `PlayerLyricsPanes.kt` | `MiniLyricCard`、`FullscreenLyricsList`、`UndoJumpHint` |
| `PlayerSheets.kt` | 播放页弹层内容（若拆后仍超 ~1000 行，再按领域拆两个，不一上来就碎拆） |

可选更少：若想再少一个文件，`PlayerLyricsPanes.kt` 可并入 `PlayerComponents.kt`，即 **6 文件**；
但 4 文件方案（主文件 + 3 布局）会让主文件仍然过大，不推荐。无论 6 还是 7 都**不需要 9 个**。

参数传递原则：先显式传参；参数确实过多时用内部 `PlayerLayoutArgs` 数据类聚合，
不引入全局可变状态，不把整个 `PlayerViewModel` 塞进布局文件（布局函数保持只读 UI）。

## 分阶段执行计划

### Phase 0：基线固化（已完成）
- [x] 完成静态审计并按上述结论归档。
- [x] 建立本活文档与进度记录格式。
- 验收：文档中的问题均可对应到当前代码位置。

### Phase 1：纯重构拆文件（行为不变，7 文件方案）
- [x] 保留当前三套判定原样在 `PlayerScreen.kt` 内（不改阈值、不改行为），暂不为几十行判定提前建策略文件。
- [x] 把矮窗分支、双窗格分支、单列分支分别抽到三个独立布局文件。
  实际：`PlayerLayoutCompactLandscape.kt`（含隐藏状态栏逻辑）、`PlayerLayoutSupportingPane.kt`、
  `PlayerLayoutSinglePane.kt`（含单列/双窗格共用的 `PlayerMainPane`，双窗格复用同一主窗格）。
- [x] 抽出 `PlayerComponents.kt`、`PlayerLyricsPanes.kt`、`PlayerSheets.kt`；跨文件共享的
  顶层声明按需从 `private` 调整为 `internal`（同包，不改 import 路径结构）。
- [x] 删除/标注无用导入，`PlayerScreen.kt` 只保留入口与状态编排；新增内部 `PlayerLayoutActions`
  聚合回调，避免把页面级状态/弹层开关分散进布局文件。
  实际文件情况：`PlayerScreen.kt` 435 行 + 6 个拆出文件（布局三件套、Components、LyricsPanes、Sheets）。
- 验收：`git diff` 行为无变化（纯搬移/签名收敛）；`assembleDebug`、相关单测绿；
  真机手机竖屏/横屏、平板（若可用）布局与改造前一致。
  实际：`assembleDebug` + `:feature:player:testDebugUnitTest` + `:feature:player:lintDebug` 全绿；
  真机 duchamp（无线调试 `adb-OVZDKVDUSSHMUOIJ-JHcwVE`）验收通过：
  - 因旧安装包签名与本地 debug 签名不同，先卸载旧包（数据已清）后全新安装 debug 包；
  - 竖屏播放页：顶栏/封面章节/字幕卡/进度/播控/辅助栏完整，播放正常；
  - 横屏 2712×1220：进入矮窗沉浸布局，状态栏隐藏，左封面+章节/UP/收藏+进度+播控，
    右字幕+5 项辅助栏，控件树坐标对齐；打开「播放设置」页内浮层正常显示「内容/播放」两组，
    返回关闭弹层不退出播放页；
  - 旋转回竖屏后恢复竖屏布局；测试结束已暂停播放、恢复自动旋转与原方向并返回首页。
- 风险：一次性搬移过大；若单提交过大，拆成 2-3 个提交（先布局三文件，再组件/歌词/弹层）。

### Phase 2：收口布局判定 + 修复覆盖缺口 + 清死代码
- [x] 用统一 `PlayerLayoutMode` 替换播放页内散落的 `840.dp` / `480.dp` 判断；
  与壳层尺寸类口径对齐（优先官方 `WindowSizeClass` 常量/高度档）。
  实际：`PlayerScreen.kt` 新增 `PlayerLayoutMode`（SINGLE_PANE / SUPPORTING_PANE / COMPACT_LANDSCAPE /
  COMPACT_NARROW）与纯函数 `resolvePlayerLayoutMode(widthDp, heightDp, lyricFullscreen)`，使用官方
  `HEIGHT_DP_MEDIUM_LOWER_BOUND`(480) / `WIDTH_DP_MEDIUM_LOWER_BOUND`(600) / `WIDTH_DP_EXPANDED_LOWER_BOUND`(840)；
  `feature:player` 显式补 `androidx.window:window-core:1.5.0` 依赖（`libs.versions.toml` 新增 alias）。
- [x] 新判定覆盖：高 Compact（<480dp）时，宽 ≥ 600dp（官方 Medium）走矮窗横屏；
  宽 < 600dp 的矮窗走新增紧凑单列 + 滚动兜底（可放 `PlayerLayoutCompactLandscape.kt` 同文件）。
  实际：新增 `PlayerCompactNarrowLayout`（同文件）：紧凑顶栏/封面高度上限/章节行/紧凑进度/紧凑播控/
  限高字幕卡/紧凑辅助栏，垂直滚动兜底、保留状态栏；同时抽出紧凑顶栏、章节行、播控行三个私有 helper
  供 COMPACT_LANDSCAPE 与 COMPACT_NARROW 共用，消除重复。
- [x] 删除 `mainScrollState`、`else` 分支内不可达的 `compactTwoPane` 条件及旧兜底。
  实际：`PlayerLayoutSinglePane.kt` 删除 `compactTwoPane`/`mainScrollState`/`verticalScroll` 死逻辑，
  `PlayerMainPane` 去掉 0.20f 兜底与紧凑间距分支；`PlayerTopBar` 移除不再使用的 `titleMaxLines` 参数。
- [x] 为布局判定纯函数增加单测（可测试同文件的 `internal` 函数，不必为此单独建文件），覆盖：
  904×407、640×360、568×320、800×1280、1280×800、840×450、840×480、
  360×640、分屏/自由窗口典型尺寸、`lyricFullscreen=true/false`。
  实际：新增 `PlayerLayoutPolicyTest.kt` 5 组用例，含 600/599 宽边界、479/480 高边界、839/840 宽边界、
  1280×480、480×400、360×320 及全覆盖歌词分支。
- 验收：新增单测绿；debug 包真机竖屏/手机横屏回归；窄窗场景（若有分屏/自由窗口）人工验证。
  实际：`:feature:player:testDebugUnitTest`（含新增策略 5 用例）通过；真机 duchamp 验证：
  - 真实竖屏 407×904、横屏 904×407 回归通过；
  - `wm size 1080x1920` + 旋转 1 模拟旧 16:9 手机横屏 640×360dp：走 COMPACT_LANDSCAPE，
    沉浸双栏内容完整；
  - `wm size 1704x960`（568×320dp）验证 COMPACT_NARROW：紧凑单列，状态栏保留，`android input scroll`
    可滚到辅助栏并点开「播放信息」浮层；
  - **过程中发现并修复**：MainActivity 壳层在高度 Compact 时全局挂载 `enterAlwaysScrollBehavior`
    nestedScroll，但播放页无 M3 TopAppBar 设置 `heightOffsetLimit`（默认 -Float.MAX_VALUE），
    会把播放页内 `verticalScroll` 全部吃掉导致 COMPACT_NARROW 滚不动；改为播放目的地不创建/不挂该
    行为（`onPlayerRoute` 判断），修复后窄窗滚动正常，竖屏/横屏复验无回归；
  - 测试结束已 `wm size reset`、恢复自动旋转/方向、暂停播放、返回首页。`:app:lintDebug` + `assembleDebug` 通过。
- 行为变化点：老手机横屏与窄矮窗从「溢出单列」变为有明确紧凑布局——这是预期修复。

### Phase 3：沉浸、Insets 与状态健壮性
- [x] 横屏安全区补 `displayCutoutPadding` / `safeDrawingPadding`，验证左右挖孔不遮挡。
  实际：`PlayerComponents.kt` 新增 `Modifier.playerSafeInsetsPadding()`，统一应用
  `WindowInsets.systemBars.union(WindowInsets.displayCutout)` 到单列主窗格、宽屏双窗格、
  紧凑横屏与紧凑窄窗全部布局；不直接用 `safeDrawingPadding` 是因为它包含 IME，播放页基线无输入框，
  键盘由页内弹层根节点自己消费，避免定时弹层键盘弹起时底层页面跟着缩放；`SheetOverlayHost`
  内层容器同步补 `WindowInsets.navigationBars.union(WindowInsets.displayCutout)`，窄横屏弹层也不压挖孔。
  真机验证：横屏旋转 1 挖孔在左 120px，顶栏返回热区 x=168（120+16dp 边距），旋转 3 挖孔在右 120px，
  「播放设置」热区右缘 2544（2712-120-48）；568×320dp 窄窗挖孔左 75px 时弹层左缘 75、标题 x=210 不遮挡。
- [x] 状态栏隐藏策略：用 `findActivity()` 取窗口；保存并恢复原 `systemBarsBehavior`；
  评估隐藏状态栏是否只应在明确的沉浸播放形态生效（当前按矮窗形状隐藏）。
  实际：`core:ui` 的 `findActivity()` 改为公开复用；`PlayerLayoutCompactLandscapeLayout` 改用它取
  `window`，进入前保存 `controller.systemBarsBehavior`，设置为 `SHOW_TRANSIENT_BARS_BY_SWIPE` 并隐藏
  状态栏，`onDispose` 时先 `show(statusBars)` 再恢复原 `systemBarsBehavior`。
  评估结论：**维持现有产品策略不改**（仅 `COMPACT_LANDSCAPE`：高<480dp 且宽≥600dp 隐藏状态栏；
  窄矮窗 `COMPACT_NARROW` 保留状态栏；全屏歌词走单列保留状态栏），无需触发决策门。
  真机验证：紧凑横屏 `dumpsys window` 的 `mLastBehavior=SHOW_TRANSIENT_BARS_BY_SWIPE`、statusBars
  `visible=false`；退出/旋回竖屏恢复 `mLastBehavior=DEFAULT`、statusBars `visible=true`。
- [x] 检查状态栏临时呼出（swipe）时 `statusBarsPadding` 是否造成整体跳动。
  实际：横屏沉浸态从顶部下滑呼出瞬态状态栏时，systemui 状态栏节点出现，但播放页顶栏 bounds 保持
  `[168,0][312,144]` 不变（y 仍为 0），瞬态栏走 overlay 不改变 insets，无整体跳动；测试后等待自动收起。
- [x] 评估弹层开关状态是否需要 `rememberSaveable`。
  实际：先改 `rememberSaveable` 真机验证时发现，手机旋转跨 600dp 时壳层在 `MainActivity` 的
  NavigationBar 分支与 `MainTabsScaffold` 的 Rail 分支（两处 NavHost 调用点）间切换，目标页的
  `rememberSaveable`（弹层开关、`lyricFullscreen`）会在客户端切到横屏时丢失；仅靠
  `rememberSaveable` 不够稳。改为把 `lyricFullscreen` 与 8 个弹层开关放进 backstack entry 作用域的
  `PlayerViewModel`（随配置变化与壳层分支切换存活；进程重建后回默认关闭），`PlayerScreen` 去掉对应
  `rememberSaveable`。真机验证：竖屏打开「更多操作」旋到横屏浮层仍在、返回只关浮层不退出播放页，
  旋回竖屏仍在；竖屏进全屏字幕旋到横屏仍保持全屏字幕单列；连拍两向旋转均正常。
  记录：壳层双 NavHost 调用点导致的通用 rememberSaveable 丢失属既有壳层结构问题，本阶段未改壳层，
  播放页自身状态已用 VM 规避；建议后续单独评估壳层 NavHost 调用点唯一化。
- 验收：真机横屏状态栏/挖孔/弹层交互无异常，竖屏与平板无回归。
  实际：真机 duchamp 验证通过：真实竖屏 407×904 回归；真实横屏 904×407 紧凑横屏（状态栏隐藏、
  左右挖孔安全区、弹层与临时呼出状态栏无跳动）；`wm size 960x1704` + 旋转模拟 568×320dp 窄窗
  弹层避开左侧挖孔；`wm density 320` + 横屏模拟 1356×610dp 宽屏双窗格（statusBars 可见、左挖孔
  安全区生效、右侧字幕窗格完整）。测试结束已 `wm size/density reset`、`wm user-rotation free`、
  恢复自动旋转与竖屏方向、暂停播放、返回桌面。

### Phase 4：无障碍与大字体
- [x] 进度条可点击区域提升到至少 48dp（可用透明命中区，不改变视觉线高度）。
  实际：`PlaybackProgressBar` 触摸/手势/语义盒由 32dp（紧凑 24dp）统一改为 48dp，
  Canvas 视觉线仍为 3dp 细线（常态贴底 5dp、紧凑居中）；紧凑时间行左侧文字 `weight(1f)` 单行省略、
  右侧剩余时间不收缩，避免大字体/窄栏下文字重叠。真机控件树验证 `android.widget.SeekBar`
  bounds 高度 144px（480dpi = 48dp），横屏紧凑、窄矮窗与竖屏一致。
  （2026-12-25 真机回看修正：紧凑时间行左侧改 `weight(1f)` 后文字不透明底色铺满整段剩余宽度，
  把中段 3dp 进度线盖住导致真机看起来「进度条消失」；改为外层 `Box(weight=1f)` 透明、内部 `Text`
  只按自身宽度铺底并保留单行省略，真机截图复验进度线恢复可见。）
- [x] 紧凑辅助栏/CC 芯片触摸目标补足 48dp（`minimumInteractiveComponentSize` 或等效方案）。
  实际：`AuxItem` 增加 `heightIn(min=48.dp).widthIn(min=48.dp)` + 垂直居中，5 个辅助项（含紧凑横屏/窄窗）
  可点 bounds 在 1.0x 为 144×144px（48×48dp），2.0x 随文字增长到 ≥48dp；`CompactTopBar` 可点多轨 CC 芯片
  同样加 `heightIn/widthIn(min=48.dp)`（当前测试曲目仅单轨字幕，可点多轨分支未在真机出现）。
- [x] 用系统字体 1.3x / 2.0x 检查矮窗布局，修正 `128.dp` 固定预算导致的挤压/裁切。
  实际：紧凑横屏取消写死 `128.dp` 预算：底部控件包一层 `onSizeChanged` 回填实测高度（首帧用线性字号
  估算兜底，兼容系统非线性字体缩放），封面高度按剩余高度计算；播控行 5 个 48dp 按钮最小需 240dp，
  左栏宽度至少 240dp、封面居中按 16:9 不拉伸；紧凑窄窗歌词卡最小高度随系统 fontScale 放大
  （`72dp*fontScale` 起），外层可滚动不挤掉控件。真机 duchamp 验证：
  - 1.3x + 真实横屏 904×407：底部控件起点实测后 SeekBar 932..1076、播控行 1076..1220 无重叠；
  - 2.0x + 真实横屏 904×407：SeekBar 932..1076、播控 1076..1220 无重叠，左栏约 314dp 容纳 5 个 48dp 按钮；
  - 2.0x + `wm size 1080x1920` 模拟 640×360dp：左栏强制 240dp，播控行 5 项恰好 720px 连续不溢出，
    封面 693px 宽居中 16:9，进度时间左右相邻不重叠；
  - 2.0x + `wm size 960x1704` 模拟 568×320dp 紧凑窄窗：歌词卡 432px（144dp）不裁切，可滚到辅助栏并点开
    「播放信息」浮层，辅助项 bounds ≥48dp；
  - 2.0x + 真实竖屏 407×904：辅助栏 y2484..2688 未裁切，进度/播控触摸高度均为 48dp。
- 验收：控件树/交互验证触摸仍准确，大字体下无控件不可达或重叠。
  实际：控件树 bounds / `android input tap` 验证通过（窄窗 2.0x 点开播放信息浮层）；上述 1.3x/2.0x 场景
  无重叠或控件不可达；测试结束已恢复 `font_scale=1.0`、`wm size/density reset`、自动旋转、竖屏、暂停播放并返回桌面。

### Phase 5：回归验证与收尾
- [x] `./gradlew assembleDebug --no-daemon --stacktrace`
  实际：通过（含 `:core:data:testDebugUnitTest`、`:core:media:testDebugUnitTest`、
  `:feature:player:testDebugUnitTest`、`:app:lintDebug` 同轮执行，BUILD SUCCESSFUL）。
- [x] 相关单测（含新增 `PlayerLayoutPolicyTest`）
  实际：`PlayerLayoutPolicyTest` 5 组用例包含在 `:feature:player:testDebugUnitTest` 中全绿；`core:data/core:media` 单测通过。
- [x] 真机安装验证：手机竖屏、手机横屏沉浸布局、弹层（更多/定时/章节/字幕/音质/信息）、
  播放/暂停/进度拖动/收藏；平板若连接则补宽屏双窗格回归。
  实际：真机 duchamp（无平板在线，平板宽窗用 `wm density 320` 模拟）：
  - 竖屏 407×904 单列：6 类弹层（更多/定时/章节/倍速/音质/信息）逐个打开/返回关闭正常；
  - 真实横屏 904×407 紧凑横屏：状态栏隐藏、挖孔安全区正确，6 类弹层全部可开可关，返回只关弹层；
  - 窄矮窗 `wm size 960x1704`（568×320dp）`COMPACT_NARROW`：可滚动到辅助栏并打开「播放信息」浮层；
  - 宽屏双窗格 `wm density 320`（横屏 1356×610dp）`SUPPORTING_PANE`：左右窗格与字幕完整，
    状态栏可见，「更多操作」浮层正常；
  - 播放/暂停切换正常（时间推进后暂停）、进度条拖动定位正常（从 40:15 拖到 44:49 再拖回 40:19）、
    收藏爱心双击切换并恢复；
  - 2.0x 字体横屏 904×407 复验：SeekBar 932..1076、播控 1076..1220 无重叠，进度时间文本不溢出；
  - **未覆盖说明**：当前测试视频仅单条 AI 字幕轨，「字幕切换」入口按设计不显示，多轨 CC 芯片分支
    仍无真机触发；收藏夹长按选择浮层因 CLI 无长按命令未实测，仅验证收藏点击切换；
  - 测试结束已恢复 `wm size/density`、`font_scale=1.0`、自动旋转/竖屏、暂停播放并返回桌面。
- [x] 回写本文件进度与最终验收记录；更新 `docs/ADAPTIVE_PLAN.md` 相关过时描述（如阈值/覆盖表）。
  实际：已重写 `docs/ADAPTIVE_PLAN.md`「二期 B」为当前四模式/断点/覆盖/安全区/大字体/状态保存口径，
  更新「总原则」尺寸决策单点说明，并在文末状态记录追加本次收尾记录（历史流水不删改）。
- [x] 按仓库规则提交（每个阶段一个提交，提交信息 `refactor/fix(feature-player): ...`）。
  实际：本阶段收尾提交见下方进度记录「本次提交」。

## 待用户拍板（2026-12-25 用户已让按我推荐逻辑执行；以下记录原确认点）

1. **拆分粒度**：用户让按推荐逻辑执行 → 采用 **7 文件方案**（主文件 + 三布局 + 共享控件 + 歌词组件 + 弹层），取消 9 文件过度拆分。
2. **窄矮窗策略**：计划维持「高 <480dp 且宽 ≥600dp 走矮窗横屏；宽 <600dp 新增紧凑单列+滚动兜底」，
   Phase 2 实施前若发现需调整交互会先停下记录并询问用户。
3. **状态栏策略**：计划维持当前手机横屏「默认隐藏状态栏」，Phase 3 只修恢复逻辑与安全区；
   如果要改产品行为，先记录并询问用户。
4. **官方组件**：Phase 1-2 保留自定义自适应布局（播放页强定制），不引入 `SupportingPaneScaffold`；
   折叠屏仍按原计划搁置。

## 进度记录（只追加/更新状态，不删除历史）

| 日期 | 阶段 | 状态 | 改了什么 / 怎么修的 | 验证 | 提交 |
|---|---|---|---|---|---|
| 2026-12-25 | Phase 0 | 完成 | 完成播放页静态审计；建立本计划文档与进度格式；**尚未修改任何业务代码** | 只读审计，无构建 | — |
| 2026-12-25 | Phase 0 | 补充 | 按用户质疑复核拆文件粒度并查官方文档（Kotlin Coding conventions、Android Kotlin style guide、Android architecture recommendations）：官方无固定文件数要求，Kotlin 鼓励紧密相关声明同文件且文件不宜超几百行。将原 9 文件方案下调为推荐 7 文件（6 文件亦可），仍待用户拍板 | 文档调研，无构建 | — |
| 2026-12-25 | 编码规则 | 完成 | 新建 `docs/CODING_STYLE.md`：汇总官方 Kotlin/Android/Compose 规则为本项目编码参考（文件组织、可见性、Compose 状态提升、自适应、无障碍、验证门禁、官方来源链接） | 文档 | — |
| 2026-12-25 | Phase 1 | 完成 | 按 7 文件方案纯重构：新建 `PlayerLayoutCompactLandscape.kt`、`PlayerLayoutSinglePane.kt`（含共享 `PlayerMainPane`）、`PlayerLayoutSupportingPane.kt`、`PlayerComponents.kt`、`PlayerLyricsPanes.kt`、`PlayerSheets.kt`；`PlayerScreen.kt` 3183→434 行，只留入口/状态/弹层宿主/布局分发；新增内部 `PlayerLayoutActions` 聚合回调；跨文件共享声明改 `internal`；保留原阈值与布局结构（未改行为），从 `PlayerScreen.kt` 顶部移除已迁走代码对应的 `mainScrollState`；因布局需要补传 `qualityLabel`；`sleepLabel` 改 `internal`（Sheets 定时文案共用）；清理 3 处仅注释/全限定引用导致的未使用 import | `:feature:player:compileDebugKotlin` 通过；`assembleDebug :feature:player:testDebugUnitTest` 通过；`:feature:player:lintDebug` 通过；真机 duchamp 无线验证：全新安装（旧包签名不一致已卸载）→ 竖屏播放/布局正常 → 横屏进入沉浸双栏、状态栏隐藏、打开「播放设置」浮层正常/返回不漏退 → 旋回竖屏恢复；测试后已暂停播放、恢复自动旋转/方向、返回首页 | e847430f |
| 2026-12-25 | Phase 2 | 完成 | 新增 `PlayerLayoutMode` 纯函数判定（官方 WindowSizeClass 断点常量，`feature:player` 显式加 `window-core:1.5.0`）替换页面内 840/480 散落判断；新增 `PlayerCompactNarrowLayout`（窄矮窗单列+滚动，详见 Phase 2 节）并抽出紧凑顶栏/章节行/播控行共用 helper；清理 `PlayerMainPane` 的 compactTwoPane 死代码与 `mainScrollState`/`titleMaxLines`；新增 `PlayerLayoutPolicyTest` 5 组策略用例；修复真机发现的壳层 nestedScroll 在播放页吃掉滚动事件问题（MainActivity 播放目的地不挂 topbar scroll behavior） | `:feature:player:compileDebugKotlin`、`assembleDebug`、`:feature:player:testDebugUnitTest`（新增 5 用例全绿）、`:feature:player:lintDebug`、`:app:lintDebug` 通过；真机 duchamp：真实竖屏/横屏回归通过；`wm size 1080x1920` 旋转模拟 640×360 走 COMPACT_LANDSCAPE 完整；`wm size 1704x960` 模拟 568×320 走 COMPACT_NARROW 可滚动到辅助栏并打开播放信息浮层；修壳层滚动后复验正常；已恢复原显示尺寸/自动旋转/暂停播放/返回首页 | 本次提交 |
| 2026-12-25 | Phase 3 | 完成 | 播放页统一安全区 `playerSafeInsetsPadding()`（systemBars ∪ displayCutout，不含 IME）应用到四套布局；`SheetOverlayHost` 面板容器补 navigationBars ∪ displayCutout 避让；`findActivity()` 公开复用，紧凑横屏进入时保存并在退出时恢复原 `systemBarsBehavior`；状态栏隐藏策略维持仅紧凑横屏（评估无需改产品行为）；弹层/全屏歌词状态由 `rememberSaveable` 改为挂到 backstack entry 作用域的 `PlayerViewModel`（真机发现壳层跨 600dp 切换 NavHost 分支会丢 rememberSaveable，VM 可规避；壳层双 NavHost 记录为后续独立项） | `assembleDebug`、`:feature:player:testDebugUnitTest`、`:feature:player:lintDebug`、`:app:lintDebug` 通过；真机 duchamp：横屏 rot1/rot3 左右挖孔 120px 安全区实测顶栏 bounds 正确；瞬态状态栏呼出顶栏 y 不变无跳动；`dumpsys` 验证 `mLastBehavior` 进入为 SHOW_TRANSIENT_BARS_BY_SWIPE、退出恢复 DEFAULT，statusBars 隐藏/显示正确；竖屏更多弹层旋横屏/旋回仍在且返回只关弹层；全屏字幕跨旋转保持；568×320 窄窗弹层避让挖孔；`wm density 320` 宽屏双窗格回归正常；已恢复 wm size/density、自动旋转、竖屏、暂停播放、返回桌面 | 本次提交 |
| 2026-12-25 | Phase 4 | 完成 | 进度条触摸/语义盒统一 48dp（视觉线仍 3dp，紧凑时间行左侧省略防重叠）；`AuxItem` 与可点多轨 CC 芯片补 `min 48dp` 触摸目标；紧凑横屏移除 128dp 固定预算，改 `onSizeChanged` 实测底部控件高度 + 线性字号首帧兜底，左栏至少 240dp 并让封面居中保 16:9；紧凑窄窗歌词卡最小高度随系统 fontScale 放大；修正紧凑进度时间行左侧底色铺满导致进度线被盖住的问题（Box 透明 + 文字自身铺底） | `assembleDebug`、`:feature:player:testDebugUnitTest`、`:feature:player:lintDebug`、`:app:lintDebug` 通过；真机 duchamp：SeekBar/辅助项 bounds 验证 48dp 触摸目标；1.3x 横屏 904×407、2.0x 横屏 904×407/640×360dp 均无重叠或溢出；2.0x 窄窗 568×320dp 卡片不裁切且滚到底可点开播放信息；2.0x 竖屏 407×904 辅助栏未裁切；已恢复字体 1.0、wm size/density、自动旋转/竖屏、暂停播放、返回桌面 | 本次提交 |
| 2026-12-25 | Phase 5 | 完成 | 最终门禁与真机综合回归收尾；重写 `docs/ADAPTIVE_PLAN.md` 二期 B 当前口径（四模式/官方断点/覆盖/安全区/大字体/状态保存）、更新总原则单点决策说明并追加状态记录 | `assembleDebug`、`core:data/core:media/feature:player` 单测、`:app:lintDebug` 全绿；duchamp 竖屏 6 类弹层、横屏紧凑 6 类弹层、窄矮窗滚动+信息浮层、density 320 宽屏双窗格、播放/暂停/进度拖动/收藏切换、2.0x 横屏无重叠全部通过；已恢复 `wm size/density`、字体 1.0、自动旋转/竖屏、暂停播放并返回桌面；无平板在线（宽屏以 density 模拟），单轨字幕入口不可点多轨 CC 未真机触发 | 本次提交 |
