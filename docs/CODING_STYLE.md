# TingBili 编码规则（项目参考）

> 用途：日常开发与评审时的 Kotlin / Jetpack Compose 风格与组织参考。
> 优先级：`AGENTS.md`（门禁与历史约定） > `docs/CONVENTIONS.md`（团队架构细节） > 本文件（编码风格）。
> 核心依据来自官方文档，详见文末「参考来源」；与官方不同的地方是本项目结合现状定下的约定。

## 1. 总体原则

- **语义相关的代码放一起，不相关的不硬塞。** 文件按「主题」组织，不按「一个函数一个文件」机械拆分。
- **文件保持可读规模。** 参考 Kotlin 官方建议：一个文件尽量不要超过「几百行」；超过时优先按职责拆，
  而不是继续往同一个文件追加。
- **可见性最小化。** 默认 `private`；仅同模块跨文件需要时 `internal`；只有对外入口/路由才 `public`。
- **贴合现有模块边界。** `feature:*` 只依赖 `core:*` / `data:bilibili`；不为了拆文件新增模块。
- **可验证。** 纯逻辑（布局判定、格式化、校验等）优先写成无副作用函数，方便单测。

## 2. 文件与目录组织

- 包结构跟随模块现有 `feature/<name>`；同功能文件放同一包，不为拆文件改包名。
- 文件名描述内容，PascalCase；避免 `Util`、`Manager`、`Misc` 这类无信息量命名。
- 同一文件可以放多个紧密相关的顶层声明（Composable / 私有 helper / 相关常量），这是 Kotlin 官方鼓励的；
  但以下情况应拆文件：
  - 文件已经包含多个明显不同的职责（例：页面骨架 + 全部共享控件 + 全部弹层正文）；
  - 出现多种界面变体（例：竖屏 / 宽屏双窗格 / 矮窗沉浸布局）；
  - 文件接近或超过约 500–600 行，继续追加已难阅读。
- 一个页面的推荐分层（视复杂度按需增加，不强制每页固定数量）：
  - `XxxScreen.kt`：入口，收集 ViewModel 状态、页面级开关、分发布局、挂弹层；
  - `XxxLayout*.kt`：不同窗口形态的布局骨架（仅当确实有多个变体时）；
  - `XxxComponents.kt`：页面内共享的控件；
  - `XxxSheets.kt`：页面弹层内容；
  - 纯业务状态留在 ViewModel / Repository，不放进 UI 文件。
- 跨文件共享的顶层声明从 `private` 调为 `internal` 即可；不要为了省 `internal` 把无关代码塞回主文件。
- 测试文件放对应模块 `src/test`，命名 `*Test.kt`；与被测包同包，优先测纯函数。

## 3. Kotlin 风格

- 命名：
  - 类/接口/对象/Composable：`PascalCase`；函数/变量：`camelCase`；
  - 常量：`const val UPPER_SNAKE_CASE`；测试方法可用反引号描述行为；
  - `@Composable` 返回 `Unit` 的函数可用 PascalCase（官方例外）。
- 优先不可变：`val` 优先于 `var`；UI 状态用不可变 `data class` / `StateFlow`。
- 避免 `!!`；必须非空时用 `?.let` / 明确兜底 / `requireNotNull` 并给出原因。
- `when` 尽量穷尽；分支含义不明显时写注释，不要只靠枚举顺序。
- 扩展函数放在主要使用它的代码旁边；不要新建只装扩展的「杂物文件」。
- 导入不用通配符；删除未使用 import；同名歧义时用 import alias 或全限定名。
- 注释解释「为什么 / 约束 / 实测原因」，不重复代码字面意思；保留关键历史取舍（如性能、系统行为原因）。
- 协程遵循结构化并发：在 Composable 用 `rememberCoroutineScope` / `LaunchedEffect`，在 ViewModel 用
  `viewModelScope`；不要自己泄漏裸 `GlobalScope`。

## 4. Jetpack Compose 规则

### 4.1 状态与职责

- **屏幕级状态在 Screen 入口收集**：ViewModel 只提供状态流与动作，不让布局/叶子组件持有 VM 引用（除非为了
  高频流就近订阅，见下条）。
- **可复用 UI 尽量无状态**：参数接收状态值和回调，状态由调用方提升（state hoisting）；不在可复用组件里
  直接 `hiltViewModel()`。
- **高频状态只在消费它的叶子组件里订阅**：如 500ms 进度、睡眠倒计时，只让进度条/辅助栏自己
  `collectAsStateWithLifecycle()`，禁止在页面顶层或导航壳订阅后向下传值导致整页重组。
- 页面级一次性 UI 状态（全屏模式、弹层开关等）放 Screen；需要在旋转/进程重建后保留的交互状态用
  `rememberSaveable`，大对象或可重新计算的数据不要硬塞。
- 事件用回调向上传；不在 Composable 内直接做导航/持久化，交给 Screen 或 ViewModel。

### 4.2 布局与组件

- Composable 参数：`modifier: Modifier = Modifier` 放在可选参数首位（或按项目现有风格统一），调用方传入的
  modifier 不要被内部无条件覆盖。
- 布局函数只负责「怎么摆」，共享控件放 `Components`，弹层内容放 `Sheets`；不要让某个布局文件私自复制
  一份顶栏/进度条/播控行。
- 列表用 `LazyColumn` / `LazyRow` 并提供稳定 `key`；不要在大列表外层套会触发全部重组的可变状态。
- 副作用放 `LaunchedEffect` / `DisposableEffect` / `SideEffect`；注册与注销成对出现，退出时必须恢复
  系统状态（例如状态栏隐藏、行为标志）。
- 不滥用 `BoxWithConstraints`：只在确实需要内容级约束时用；窗口级断点优先用窗口尺寸类或壳层单点结果，
  避免在整页根部包一层 SubcomposeLayout 后又嵌套多层。

### 4.3 自适应与系统栏

- **按窗口尺寸类/容器约束适配，不按设备类型或横竖方向判断。** 官方断点：
  - 宽：Compact <600 / Medium 600–839 / Expanded 840–1199 / Large 1200–1599 / XL ≥1600dp；
  - 高：Compact <480 / Medium 480–899 / Expanded ≥900dp。
- 导航、全局 chrome 等壳层决策在单一入口计算并下发（现有 `WindowLayout.kt`），页面不重复散落魔法数字；
  页面内确实需要内容级断点时，集中到纯策略函数并补单测，断点常量尽量复用官方/统一常量。
- 布局变体（单列/双窗格/横幅沉浸等）拆到独立布局文件，共享控件复用，避免多份组合树长期漂移。
- Edge-to-edge 下必须处理安全区：`statusBarsPadding` / `navigationBarsPadding` 之外，横屏左右挖孔需
  `displayCutoutPadding` 或 `safeDrawingPadding`；使用 `WindowInsetsControllerCompat` 隐藏/显示系统栏时
  保存并恢复原有行为，优先复用 `findActivity()` 这类已有工具，不要假设 `LocalContext` 一定是 Activity。
- 触摸目标默认不小于 48dp（Material 可达性要求）；确有压缩需求时仅缩小视觉、保留透明命中区，或在代码
  注释与验收文档写明取舍。
- 大字体可访问性：不要只靠固定 dp 预算撑布局；关键页面至少检查系统字体 1.3x / 2.0x 不裁切、不重叠。

### 4.4 弹层与窗口

- 需要与页面共享系统栏状态的弹层用页内浮层（如 `SheetOverlayHost`）；独立 Dialog 窗口不继承宿主窗口的
  沉浸设置，容易闪状态栏。
- 浮层正文自己处理高度上限与滚动兜底；宽窗可按可用宽自动改双列/分栏，但保持同一份内容来源。

## 5. 测试与验证

- 纯逻辑必须可单测：布局判定、参数校验、时间/格式化、迁移等；测试覆盖边界值与典型设备尺寸。
- 单元测试避免真实无限协程/真实时间：用虚拟时间，遵循 `docs/CONVENTIONS.md` 里已记录的坑位。
- 提交前门禁按 `AGENTS.md`：`assembleDebug`、相关单测、`lintDebug`（0 条）；UI / 交互改动必须真机
  `android run` 安装并读控件树验证，测试完恢复手机原状态。
- 大范围重构用活文档记录计划与进度（示例：`docs/PLAYER_ADAPTIVE_REFACTOR_PLAN.md`）：每完成一步回写
  「改了什么、怎么改、验证结果、提交号」；发现原方案不合理时先停下、写入文档并询问用户。

## 6. 评审速查

- 文件是否聚焦单一主题、规模是否可读？相关声明是否放一起、无关的是否拆开？
- 是否出现页面内部复制粘贴布局造成漏改风险？
- 可见性是否最小（`private` / `internal` / `public`）？有无无用 import / 遗留死代码？
- 高频状态是否只在叶子订阅？副作用是否成对清理？
- 自适应是否基于窗口约束而非方向？断点是否集中、可测？
- 系统栏/挖孔/IME 安全区是否处理？触摸目标与字体放大是否可用？
- 新增逻辑是否有单测？真机是否验过？文档进度是否回写？

## 参考来源

- Kotlin Coding conventions — Source file organization / file names:
  https://kotlinlang.org/docs/coding-conventions.html#source-file-organization
- Android Kotlin style guide — Naming / top-level declarations:
  https://developer.android.com/kotlin/style-guide
- Android Architecture recommendations — UI layer / ViewModel / state:
  https://developer.android.com/topic/architecture/recommendations
- Android Adaptive apps / Window size classes（宽高断点与按尺寸类适配）:
  https://developer.android.com/develop/adaptive-apps
- Material 3 Accessibility / touch targets（48dp 可达性）:
  https://developer.android.com/develop/ui/compose/accessibility
