# 「我的 + 设置」横屏/宽窗逻辑完整修复计划（Design Lead 留痕）

> 日期：2026-12-28｜维护：UI Design Lead｜状态：**用户已确认先 A 后评估 B、H 形态候选 A、三页归口、1.3/1.5 分工、全称统一、阶段顺序（见 §11）；A 档阶段 0–4 代码已由 compose-ui-dev 完成并自检通过，真机验收已 DEVICE_PASS、阶段 0 临时入口已于验收后删除闭环（见 §11「审查修复后续两轮」）；提交号待补（提交后补）**
> 依据：`docs/ADAPTIVE_REFLOW_PLAN.md`（§2/§3 页 5–16、24、26、27 与 §9）、`docs/design/UI_DESIGN_SYSTEM.md`（§5.2/§6/§7）、仓库内 `.agents/skills/adaptive/`（官方 adaptive skill：Step 3 Nav3 ListDetailSceneStrategy、Step 6 保态、Step 8 折叠）。
> 本文件只做设计，不改业务代码。真机证据来自主编排者既有走查（duchamp/Android 17，VC1 现装包）；下文代码证据为本轮只读复核（与图谱行号一致）。

---

## 0. 现状证据复核（本轮只读确认）

| # | 证据 | 位置 |
|---|---|---|
| E1 | 壳层单点正确：`resolvePanePolicy` 用官方 600/840/480（`WIDTH_DP_MEDIUM/EXPANDED_LOWER_BOUND`、`HEIGHT_DP_MEDIUM_LOWER_BOUND`），H 需 `fontScale≤1.3`（`COMPACT_SPLIT_MAX_FONT_SCALE` 私有常量）且宽 ≥2×minPane | `core/ui/.../adaptive/WindowLayoutPolicy.kt:53-82` |
| E2 | 工作区再叠一层字号门控：`resolveSettingsWorkspaceSplit = panePolicy!=Single && fontScale<=1.3`，左栏 232/320/360 | `feature/mine/.../SettingsWorkspace.kt:80-105` |
| E3 | 页面层再叠容器门控：720dp 宽内容 + `SETTINGS_CONTENT_MAX_FONT_SCALE=1.3f`；General 560、Quality 720 各一份判定 | `feature/mine/.../SettingsPageLayoutPolicy.kt:14-30,65-102` |
| E4 | 五处重复 1.3 常量（另加 E1 私有共 6 处）：Backup 640dp（`BackupLayoutPolicy.kt:13,17`）、Login 840/720dp（`LoginLayoutPolicy.kt:17-19`）、HomeKeywords 840/760dp（`HomeKeywordsLayoutPolicy.kt:10,25,31`） | 见左 |
| E5 | `adaptive 1.5.0` 仅引入 `adaptive-navigation-suite`；无 `adaptive-navigation3`、无 `ListDetailSceneStrategy`、无 Nav3 | `gradle/libs.versions.toml:23,46` |
| E6 | 导航仍 Nav2 手写：切分类 = 整段弹栈再 navigate；右栏详情恒有 `BackNavIcon(245)`（双栏也画返回箭头，违官方 list-detail「两栏时 detail 无返回箭头」） | `app/.../navigation/AppNavHost.kt:321-334`、`SettingsWorkspace.kt:241-258` |
| E7 | 11 设置页 wide/narrow 双分支各自 `rememberScrollState()`（非 Saveable，H→S 滚动回顶已由真机证实）；`SettingsNavPane` 左栏滚动同样非 Saveable | `SettingsWorkspace.kt:131` 等（grep 多处） |
| E8 | 「我的」单列/工作区双写：资料卡、四宫格、明暗切换钮两份实现；一级分类 5 项三处重复生成（单列设置行 / 左导航 / 概览卡） | 主编排者审计：`MeScreen.kt:182-219,352-496`、`MeWorkspace.kt:196-298,327-361` |
| E9 | 字号双标准：`DashboardGrid` 在 `fontScale≥1.5` 退 1 列（`MeScreen.kt:573`），工作区/页面用 1.3 退单列——两数并存且无文档说明关系 | `MeScreen.kt:554-573` |
| E10 | HomeKeywords / Backup / Login 三页绕开 `SettingsSubpageScaffold` 自建 `TingBiliScaffold`，横屏无设置左导航（HomeKeywords 已真机证实双卡全宽、无左栏） | `HomeKeywordsScreen.kt:73`、`BackupScreen.kt:173`、`AppNavHost.kt:160,169` |
| E11 | 真机已证（主编排者）：H 右栏≈591dp<720 故 5 一级页均为「左导航+返回箭头+单列内容」；短名（顶栏）与左栏全称不一致；关于页版本号重复两次；字幕二级页左栏直切不压栈、返回 1 次直达工作区；步长弹层横屏居中无裁剪（做对项，保留）；竖屏单列数值往返一致；Login 已登录态不可达未测、Backup 正式入口未找到未测、竖→横弹层草稿未测、浅色/2x/折叠未覆盖 | 主编排者走查报告 |

问题分级（沿用主编排者审计口径，UI Design Lead 复核认可）：**P0 无；P1×5**（三层判定叠加致 H 形态名不副实、双栏右栏仍画返回箭头且压栈语义混乱、滚动非 Saveable 回顶、Me 双写三重复制改一漏一、字号双标准无口径）；**P2×4**（三页绕统一外壳、短名/全称不一致、关于页版本号重复、五处 1.3 常量漂移风险）。本计划逐项对应修复，编号 R-1…R-9 见 §5 各阶段验收列。

---

## 1. 动手前确认关（5 行格式，实施前须由主编排者向用户复述确认）

- **目标形态**：设置域收敛为「官方 List-Detail 语义」——宽窗左一级分类常驻、右原地替换、无返回箭头；窄窗单窗列表→详情带返回；H 矮窗形态见 §3 推荐与候选（待拍板）。
- **点击路径**：我的 → 一级分类行/左栏项 → 右栏原地换页；一级页内二级行（字幕/音质/封面/随机/解码器；图片格式/推荐词/备份）→ 右栏换为二级页并在 pane 头显示面包屑回一级；概览卡点击等价于点对应左栏项。
- **返回路径**：双栏下系统返回/预测性返回先从二级页回一级页（面包屑层），再回「我的」概览，绝不整段弹栈丢滚动/草稿；单栏下二级→一级→我的逐层退（与现状压栈一致，仅栈内容收敛）。
- **明确不要**：① 不锁方向、不加 `configChanges`/`screenOrientation` 歪招（adaptive Step 6 明令禁止）；② 不为凑双栏把右栏压到 <320dp；③ 不新增设置项/改设置语义/改文案（短名统一见 §4.2，属一致性修正需在留痕写明）；④ 临时登录入口不进 release、不做真登录；⑤ 全量 Nav3 不在本计划内默认开工，须用户选档后另立迁移计划。
- **待确认**：导航档位（§8 A/B）、H 形态（§3 三候选）、三页归口（§6）、字号口径（§4.3）——问题清单见 §9，用户确认前只给备选方案。

---

## 2. 目标形态总览（与官方规范对应）

官方依据（adaptive skill Step 3 / Nav3 Material ListDetail recipe）：

- List-Detail 用 `ListDetailSceneStrategy`（`adaptive-navigation3`）+ `listPane`/`detailPane` metadata；**两栏时 detail 不显示返回箭头**；**Compact 时自动单窗、保留选中项**（窄窗点列表项进详情，旋转后选中不丢）。
- 窗式判定单点：`WindowSizeClass` 在壳层算一次，页面只消费结果或容器约束（本仓库已有 `LocalWindowLayout`，§4 收敛后即合规）。
- Step 6 保态：`rememberSaveable` 系列 + `rememberScrollState()`/`rememberLazyListState()` 等 saveable 工厂；禁止 `configChanges` 锁重建。

### 2.1 导航状态图（设置域唯一状态机，A/B 两档共用同一状态语义，仅实现机制不同）

```
                    ┌──────────────────────────────┐
                    │ 概览 OVERVIEW（「我的」）        │
                    │  资料卡+四宫格+5分类行+账号卡     │
                    └───────┬───────────────▲──────┘
                 点分类行   │               │ 系统返回（单栏）
                            ▼               │
┌───────────────────────────────────┐  ┌────┴─────────────────────────┐
│ 一级页 SECTION（外观/播放/存储/     │  │ 二级页 SUBPAGE                 │
│ 其他/关于），选中=当前分类          │─▶│ 字幕/音质/封面/随机/解码器     │
│                                   │  │ (属播放设置)                   │
│ 双栏: 返回先 SUBPAGE→SECTION      │  │ 图片格式/推荐词/备份 (属其他设置)│
│ 单栏: 返回 SECTION→OVERVIEW       │◀─│                                   │
└───────────────────────────────────┘  └──────────────────────────────┘
              ▲ 点左栏任意分类 = 直接跳该 SECTION（双栏原地替换右栏；
                单栏下左栏不存在，用 popUpTo 回工作区根后 navigate）
```

层级规则（写死，实施不得漂移）：

1. 一级分类只有 5 个：外观设置 / 播放设置 / 存储与缓存 / 其他设置 / 关于。二级页归属固定：字幕、默认音质、播放封面、随机与循环、本机音频解码器 → 播放设置；图片格式、首页推荐词、备份与恢复 → 其他设置。
2. 双栏形态：二级页在右栏原地替换一级页，pane 头以面包屑「播放设置 / 字幕设置」呈现，点「播放设置」或按返回回一级页；右栏**无返回箭头按钮**（返回由系统手势/键 + 面包屑承担，符合官方 list-detail）。
3. 单栏形态：维持压栈（OVERVIEW→SECTION→SUBPAGE），每层顶栏有返回箭头，返回逐层退。
4. 跨形态（旋转/折叠/分屏跨断点）：当前 SECTION/SUBPAGE 选中态保持；双栏→单栏自动进入当前页（单栏栈顶即该页）、单栏→双栏自动并排显示同一页，与收藏类页 2026-12-27 跨断点口径一致（只在确有选中且发生 split↔single 边沿时触发一次，冷启动在概览页不触发）。
5. 「我的」概览本身是一级列表页（list pane）：双栏时概览内容（资料+四宫格+分类行）既是左栏上半部分（紧凑版）也是单栏整页；概览右栏 = 摘要仪表盘卡片，点卡片 = 点对应分类（状态图中 OVERVIEW 的默认选中=None，右栏显示仪表盘占位）。

### 2.2 断点目标形态表（容器宽为扣 Rail/安全区后的内容区宽，与 E1 同口径）

| 窗口形态 | 内容宽（典型） | 壳层判定 | 设置工作区形态 | 右栏宽（典型） | 页面级宽内容重排 |
|---|---|---|---|---|---|
| S 竖屏 412dp | 412 | Compact / Single | 单列整页：资料卡→四宫格→5 分类行→账号卡 | 412 | 无（maxWidth 720 居中单列；实际满宽） |
| M 平板竖/分屏 720dp 窗 | ≈640（扣 80 Rail） | Medium 窗 / Single（官方 Medium 推荐单窗） | 单列 max 720 居中；四宫格可 4 列 | ≤720 | 容器 ≥720 的页在 M 顶格才可能触发预览双栏；默认单列 |
| H 手机横屏 904×407dp 窗 | 824 | Expanded 窗 / CompactSplit（高<480 且宽≥600、字号≤1.3） | **见 §3 三候选（待拍板）**；推荐候选 A：左紧凑栏 232 + 右 592 单列内容、无返回箭头 | ≈591 | 不触发 720 宽内容（维持单列分组）；General 560 入口卡在右栏 591 时触发 2+1（保留现状行为） |
| L 宽窗 960dp 窗 | ≈880 | Expanded / Split | 左栏 320 + 右栏 ≈560 | ≈560 | 560<720，大多单列；仅 General 入口卡触发 |
| L 宽窗 1280dp 窗 | ≈1200 | Expanded / Split | 左栏 320 + 右栏 ≈880 | ≈880 | ≥720 → 预览+控件/两列分组/双卡触发 |
| XL ≥1200dp 窗（如 1600） | ≈1520→整体封顶 1280 居中 | Expanded / Split | 左栏 360 + 右栏 ≈920（居中于 1280 整体） | ≈920 | 同 L 1280，行宽封顶防拉长 |
| 折叠外屏（<600） | <600 | Compact / Single | 同 S 单列 | <600 | 无 |
| 折叠内屏展开（≥840、高≥480） | ≥840 | Expanded / Split | 同 L；**铰链避让**：窗格分隔线不得压铰链区，若铰链位于内容中部则退单列或让右栏避开铰链偏移（Step 8 姿态原则；本轮先以单测纯函数覆盖「铰链落入左栏→Single」规则，真机折叠设备待补测，记未覆盖） | — | — |
| 字号 2.0（任意宽） | — | 文本类 Single（§4.3 口径） | 单列紧凑顶栏 40dp；所有行可滚达 | 全宽 | 全部回退单列；四宫格 1 列（1.5 口径） |

---

## 3. H 矮窗（手机横屏 904×407，内容 824、右栏≈591）形态决策（待用户拍板，给推荐）

官方约束：高度 Medium 下限 480dp 以下为 Compact 高；M3 明确「高 Compact 不要机械双栏」。但设置是 5 项短列表 + 表单详情的经典 list-detail（Android 系统 Settings 平板/横屏即左右两栏），与高密度文本页不同。

| 候选 | 形态 | 优点 | 缺点 | 与官方关系 |
|---|---|---|---|---|
| **A（推荐）双栏紧凑修正版** | 左 232 紧凑栏（图标+短标签可滚）+ 右 591 单列内容；**删除右栏返回箭头**，pane 头改标题+（二级时）面包屑；一级切换全部原地替换 | 与 S/L 状态机一致、旋转零心智切换；5 项导航在 407 高内可装（5×48+间距≈260dp）；改动最小（只改外壳+导航语义，不动页面内容判定） | 右栏 591 用不满 824 宽，两列预览用不上（现状本就如此） | 符合 list-detail 双栏无返回箭头；CompactSplit 已有字号门控 |
| B 关左栏+顶部 Tab | 一级分类变顶部可滚 Tab（5 项横排），详情占满 824 宽 | 右栏 824≥720，预览+控件页（外观/字幕/存储/封面等）在 H 也触发，空间利用率最高 | Tab 标签（存储与缓存 5 字）×5 在 824 宽 1.3x 下必横滚；与 S/L 的左栏心智不一致、旋转时导航位置跳变；二级页时 Tab 须显示父分类、层级表达弱 | 非 canonical list-detail，属于自创形态，官方无此推荐 |
| C 关左栏+保留压栈单列 | 横屏 = 单列 + 返回箭头（现状 E6 的单栏化） | 实现最省 | 放弃横屏并排、与宽窗逻辑分裂；每次切换多一次整页转场；824 宽单列 max 720 居中留白 | 等价「H 一律 Single」，与 E1 的 CompactSplit 设计意图冲突 |

**推荐 A**：理由——设置域的价值在「分类常驻、原地切换」，H 的短板是高度而非宽度，232 左栏恰好只装分类（本就该如此，E11 已真机证明左栏装得下）；候选 B 的宽度收益只惠及预览型页，却要付出全新的 Tab 状态机与旋转跳变。**若用户选 B，须同步定义 Tab 横滚/2x 退单列的细则（本计划不预先设计，选后再补一节）**；选 C 则 §5 阶段 2 的文案改为「H 强制 Single」并删除 CompactSplit 中设置域分支。—— 本节不替用户拍板，见 §9-Q2。

短名/全称统一（附带 P2）：左栏现用 `SettingsSection.title` 全称（外观设置…），顶栏传入短名（外观…）导致不一致。归一为**全称单点**：顶栏标题直接用 `section.title`，删除各页传入短名参数（文案影响仅顶栏 2 字变化，留痕写明，见 §9-Q5 是否保留短名）。

---

## 4. 判定收敛设计（三层 → 两层 + 内容层，字号单点）

### 4.1 新链路（目标）

```
L1 壳层（core/ui adaptive，唯一读窗口/容器/fontScale 处）
    WindowLayoutPolicy.resolvePanePolicy() —— 600/840/480 官方断点（已对，保留）
    新增单点导出：TEXT_SPLIT_MAX_FONT_SCALE = 1.3f
    AppWindowLayout 新增派生：val allowsTextSplit = fontScale <= TEXT_SPLIT_MAX_FONT_SCALE
        （高窗 Split 是否也受字号门控由此一处决定，见 §4.3 取舍）
        ↓ LocalWindowLayout 下发（页面只读结果，不再自算 fontScale 比较）
L2 工作区（feature/mine SettingsWorkspace）
    只消费 panePolicy + allowsTextSplit：决定 split 与否、左栏宽(232/320/360)、面包屑/返回钮显隐
    删除 resolveSettingsWorkspaceSplit 内的二次 fontScale 比较（第 92-93 行）
        ↓ 传入右栏容器约束（BoxWithConstraints 实测宽）
L3 页面内容层
    只看容器宽：≥720 预览+控件/两列分组、≥640 双卡、≥560 入口卡（阈值保留，改名归口到
    SettingsPageLayoutPolicy 一处常量表）；不再自带 fontScale 参数——字号回退已在 L1/L2 完成，
    单栏形态下页面必为单列内容，双栏形态下必为 ≤1.3，L3 条件自动成立。
    例外独立工作流页（Login/Backup，§6）：容器宽判定保留，但 fontScale 比较改为读
    LocalWindowLayout.allowsTextSplit，删除各自的 1.3f 常量。
```

收敛结果：字号常量 **6 处 → 1 处**（E1 私有常量提升为公开单点，其余文件只引用）；断点判定 **三层叠加 → L1 一次 + L3 纯容器宽**；`isWide*` 函数签名收敛为 `isWide(containerWidth)`。

### 4.2 一级分类单点数据源

`SettingsSection` 枚举（`SettingsWorkspace.kt:68-78`，含 title/icon/accent）提升为设置域**唯一分类源**，新增派生属性（不依赖 app 层路由）：

- `shortTitle`：如需保留顶栏短名（待 §9-Q5），由此一处派生（去「设置/与缓存」后缀规则写明）；
- 概览仪表盘卡片、单列分类行、左导航行三处改为**同一份 `SettingsSection.values()` 循环渲染**（删除 E8 三份手写行）；
- section→route 的 `when` 映射只留在 app 层一处（`AppNavHost.workspaceRoute():336-342` 已是单点，保留并补 `matchesSection` 的二级页归属映射表，见 §5 阶段 2）。

### 4.3 字号口径取舍（1.3 vs 1.5 写明）

- **文本双栏门控 = 1.3**（L1 单点）：≤1.3 时右栏 591dp 单列文本与 232 左栏标签均可读；>1.3 退单列。此门控管的是「要不要分栏」，管辖对象是 pane 宽度。
- **四宫格退 1 列 = 1.5**（`MeScreen.kt:573`，保留）：管的是「格内文字装不装得下」，与分栏正交。两数并存但**分工不同**，在 `UI_DESIGN_SYSTEM.md §6.3` 补一行说明后即为统一口径，不强行合并成同一数值（合并成 1.3 会让 1.3–1.5 区间四宫格被迫单列、竖屏首屏变长；合并成 1.5 会让 1.3–1.5 的 H 双栏在 232 左栏放不下标签）。
- 高窗（L/XL）Split 现状 L1 不查字号、靠 L2 补查 1.3。收敛后把字号门控上提 L1：`Split` 亦要求 `allowsTextSplit`（2x 平板退单列的功能等价保留，行为与现状一致，仅判定点前移）。播放/视频详情的 `alwaysSplitInCompactHeight` 例外不动（不在设置域范围）。

### 4.4 保态（Step 6）统一规则

- 所有设置页滚动：`rememberScrollState()` 替代 `remember { ScrollState }`/`rememberScrollState` 的非 saveable 实例化逐页替换（E7 清单逐页点名，含左右分支共用一份逻辑：抽 `SettingsPageScrollColumn` 单渲染路径后只剩一处）。
- 草稿类状态：步长弹层草稿、取色 Hex/HSV、推荐词输入、备份开关等已在 VM 的保留 VM（旋转不丢天然成立）；页面级弹层开关/当前二级页在 VM 或 `rememberSaveable`，禁止新增裸 `remember { mutableStateOf }` 承载跨重组状态（审查按 CODING_STYLE §4.1 查）。
- 双分支去重：各页 `wide`/`narrow` 两套组合树收敛为「同一分组数据 → `SettingsGroup`/`SettingRow` 组件 → 按容器宽选排列方式（单列/两列/卡片）」单渲染路径；分支只允许在**排列层**（Row vs Column vs FlowRow），不允许在**内容层**复制行。

---

## 5. 「我的」去重设计（E8）

抽取共享组件（放 `feature/mine` 包内，不新增模块）：

| 组件 | 收敛来源 | 参数（无状态，狀態上行） |
|---|---|---|
| `MeProfileHeader(profile, compact)` | 单列头部 `MeScreen.kt:352-` + 工作区左栏资料卡 `MeWorkspace.kt:196-` | 头像/名/UID/时长/明暗切换回调；compact=true 时 40dp 紧凑行 |
| `MeQuickGrid(onNavigate, fontScale)` | 四宫格两份实现 | 内部含 1.5 退 1 列口径（§4.3）；lt/xl 排列由容器宽决定列数（2×2 ↔ 4 列） |
| `MeDarkToggle` | 明暗切换钮双写 | 单一组件，单列与左栏共用 |
| `MeSectionRows(onOpenSection)` | 单列 5 分类行 + 左栏导航行 + 概览卡 | 由 `SettingsSection.values()` 单循环生成（§4.2）；variant 枚举 ROW / NAV / CARD 三种皮肤，选中态仅 NAV 用 |
| `MeAccountCard` | 已有组件（`MeScreen.kt:646`） | 保留，工作区左栏 footer 与单列底部共用同一实现 |

验收：`grep` MeScreen/MeWorkspace 中标题字符串（外观设置等）只在一处枚举定义出现；改一处分类文案三形态同步变化（单测以枚举唯一性断言守卫）。

---

## 6. 三页归口决策（HomeKeywords / Backup / Login，E10）

| 页 | 决策（推荐） | 理由与形态 |
|---|---|---|
| HomeKeywords | **接入统一设置外壳的单栏化变体**：双栏时左栏分类常驻、右栏双卡；单栏时现状单列 | 它是「其他设置」的三级页，层级上与图片格式同级，无理由独立；现无左栏与状态图冲突（主编排者已证横屏双卡全宽无左栏）。接入后 `TingBiliScaffold` 自建删除，改走 `SettingsSubpageScaffold(currentSection=GENERAL, …)` + 面包屑 |
| Backup | **同上接入**，双卡形态按容器宽 ≥640（保留现策略值，判定改读 L1 字号结果） | 同为三级页；接入后横屏可达左栏切换，解决「正式入口未找到未测」——入口本身在其他设置三级行，真机未找到属测试路径问题（§7 临时入口阶段顺带验入口可达性） |
| Login | **标独立工作流页，不接入设置外壳** | 登录无一级/二级层级、入口还可在 B站收藏未登录门禁等多处；接入左栏会与「登录独立顶栏+IME 隐藏左栏品牌」既有逻辑冲突。保留独立 `TingBiliScaffold`，仅做判定收敛（字号读 L1，§4.1 例外）与 H 品牌栏策略保留实测 |

替换选中不需要：三页的独立性仅 Login 成立（有据：工作流页原语 E 类，设计系统 §6.2）。

---

## 7. 分阶段实施计划（按档位 A/B 分叉处单独标注）

> 通用纪律：每阶段独立提交；门禁（`assembleDebug --no-daemon`、模块单测、`:app:lintDebug` 0 新增）+ 真机控件树 + §9 留痕四齐才进下一阶段；任一阶段可单独回退。

### 阶段 0：临时登录测试入口（用户已授权的临时件，测完即删）

- **目标**：在已登录态下可达 Login 页做横屏/IME/极验验证，不触碰凭证、不做真登录。
- **挂载点（推荐）**：`关于` 页底部（版本号行下方）加一行「登录页预览（临时）」；仅 debug 包可见——以 app 层 `BuildConfig.DEBUG`（或 `ApplicationInfo.FLAG_DEBUGGABLE` 运行时判断，由 dev 在实施时二选一并留痕）门控，release/perfDebug 不渲染该行。
- **触发行为**：点击直接 `navigate(LoginRoute)`（复用 `AppNavHost.kt:92` 既有路由，零业务逻辑、零 VM 改动）；登录页返回键回关于页。
- **删除清单（验收时 dev 逐项勾销并 grep 复核）**：① 关于页临时行 composable 与其调用处；② 对应 import 与 DEBUG 门控代码；③ 本计划文件 §7 阶段 0 勾销注记。验收标准：全仓 grep `临时登录入口|LoginPreviewTemp` 零命中 + release 构建无该行。
- **验证目标**：H 双栏 CompactWide（720 容器阈值）、L Wide（840）、品牌左栏、IME 弹出隐藏左栏且焦点不丢、极验弹层矮窗居中可取消、竖↔横 tab/输入保持（§8 用例 L-1…L-5）。
- **风险/回滚**：误入 release → 以 release 构建实测为准门禁；回滚 = 删挂载行（单文件级）。

### 阶段 1：判定收敛 + 保态 + 「我的」去重（A/B 两档共用，先行）

- **文件清单**：`core/ui/.../adaptive/WindowLayoutPolicy.kt`（+ `AdaptiveLayoutPolicyTest`）、`feature/mine/.../{SettingsWorkspace,SettingsPageLayoutPolicy,MeScreen,MeWorkspace,BackupLayoutPolicy,LoginLayoutPolicy,HomeKeywordsLayoutPolicy}.kt` 及 11 设置页（滚动替换面）、相关单测。
- **改动要点**：§4.1 新链路（字号单点、L3 去 fontScale 参数）；§4.4 全部滚动 saveable 化 + wide/narrow 单渲染路径；§5 五组件抽取；关于页版本号重复删一行（P2）；顶栏短名归一（待 §9-Q5）。
- **验收标准**：单测覆盖 412/824/880/1200×fontScale 1.0/1.3/1.5/2.0 的 panePolicy 与 allowsTextSplit 矩阵；H↔S 滚动中段往返保持（§8 S-1）；grep 1.3f 字面量只剩 L1 一处（验收目标；实施后最终口径见 §11「审查修复与 Lint 修复轮次」——L1 + Detail 密度阈值两处）；设置语文案无变化（除短名归一若批准）。
- **风险/回滚**：滚动状态容器变更可能引起首帧位置差异 → 以 saveable 工厂为唯一写法，逐页截图对比；回滚按文件 revert，滚动旧行为不丢数据。

### 阶段 2：导航语义最小修复（**仅 A 档**；选 B 档则跳过、由阶段 5 试点替代）

- **文件清单**：`SettingsWorkspace.kt`（`SettingsSubpageScaffold`）、`app/.../navigation/AppNavHost.kt`（`openSettingsSection` 及 workspace 判定）、`Routes` 不变、`NavigationTest`。
- **改动要点**：双栏时 `TingBiliTopAppBar` 不传 `navigationIcon`（无返回箭头）、pane 头加面包屑（二级页显示「父分类 / 本页」可点回父）；`openSettingsSection` 改为「目标路由不在栈→popUpTo 工作区根再 navigate；在栈（二级页回一级）→popBackStack 到该路由」，删除整段弹栈循环；单栏压栈语义不变。
- **验收标准**：双栏无返回箭头（控件树断言）；左栏切分类不丢右栏滚动（saveable 后成立）；二级→左栏点一级 = 替换不加深栈（返回次数断言：SUBPAGE 点左栏→SECTION→返回→OVERVIEW 共 2 次退）；预测性返回手势与系统键一致。
- **风险/回滚**：面包屑点击与系统返回双通道须同路（都走 popTo 父路由）；回滚 = 恢复整段弹栈版（单函数级）。

### 阶段 3：三页归口（A/B 共用）

- **文件清单**：`HomeKeywordsScreen.kt`、`BackupScreen.kt`、`AppNavHost.kt:160,169` 接线、`LoginLayoutPolicy.kt`（仅字号收敛）。
- **改动要点**：按 §6 接入统一外壳；保留各自容器阈值（840/760、640）与 VM 草稿逻辑。
- **验收标准**：HomeKeywords/Backup 横屏左栏可达且切分类面包屑正确；推荐词草稿横↔竖保持（§8 用例 K-1）；备份正式入口可达性留痕（关闭 E11 未测项）。
- **风险/回滚**：推荐词页 IME 在双栏下的焦点保持 → 复用既有 imePadding 实测；回滚 = 恢复自建 Scaffold 接线。

### 阶段 4（A 档收尾）：全量设置域回归 + 设计系统 §6.3 口径补注

按 §8 矩阵全跑；`UI_DESIGN_SYSTEM.md §6.3/§7` 补 1.3/1.5 分工行；REFLOW §9 留痕。**A 档至此结束**（不迁 Nav3）。

### 阶段 5（B 档才执行）：全量 Navigation3 迁徙（官方推荐路线）

- **改动面**：新增 `adaptive-navigation3` 依赖（对齐 1.5.0）；`Routes.kt` 全部路由改 Nav3 key（或保留 @Serializable 兼容层，dev 先做 PoC 验证）；`AppNavHost`（Nav2 `NavHost`）整体改写为 `NavDisplay` + `ListDetailSceneStrategy`；`MainTabsScaffold` 的 `NavigationSuiteScaffold` 与 Nav3 的 entry 组织方式对齐；预测性返回改 `NavigationEvent` handler；`NavigationTest` 全量重写。
- **分步**：5a 设置域试点（仅设置一域用 Nav3 SceneStrategy，概览=list、SECTION=detail、SUBPAGE=detail 替换，Compact 自动单窗）→ 真机验收 → 5b 按 canonical 逐域迁（收藏/评论 list-detail 次之，播放/详情 supporting pane，再其余）→ 5c 全量回归。
- **风险**：这是**一周级**工程（全量含 28 页回归与手势/深链/弹层状态兼容），与现在 Nav2 的 SavedStateHandle/VM 作用域、mini 避让、进程恢复行为差异面大；回滚只能以「保留 Nav2 分支代码至 5b 完成」为界，5b 后回滚成本陡增。
- **验收标准**：每域按 §2.1 状态图逐条断言（三形态下 list/detail/metadata 切换、Compact 自动单窗保留选中、双栏无返回箭头）；全量走查 §8 矩阵；恢复出厂级回退演练一次（切回 Nav2 分支构建可运行）。

### A/B 两档对比（供用户选档）

| 维度 | A 最小可行版（阶段 0–4） | B 全量 Nav3 版（阶段 0–1、3、5） |
|---|---|---|
| 导航机制 | Nav2 保留，阶段 2 手工对齐官方语义 | Nav3 `ListDetailSceneStrategy` 原生实现 |
| 改动量 | 约 15–22 文件（设置域 + 壳层判定） | 全导航：Routes/NavHost/壳层/全部域 + 测试重写，50+ 文件面 |
| 工期估算 | 数天（含真机轮次） | 一周以上（5a 试点另计数天） |
| 风险 | 中低：语义对齐靠手工维护（面包屑/popTo 纪律），靠测试守卫 | 高：手势/深链/状态恢复的未知兼容面，28 页回归 |
| 收益 | H/L 形态、保态、去重全达成；Nav3 官方收益（自动单窗保留选中等）手工等价实现 | 官方自动行为、与后续 adaptive 升级同源；设置域之后其他 list-detail 页白捡 |
| 回滚 | 按阶段单文件级 | 5b 前可回退，之后整导航回退 |

**Design Lead 推荐：先 A 档拿下设置域 P1，再视其他 list-detail 页（收藏/评论）是否还有同类手工对齐成本，决定是否值得 B 档全量。** 但 §9-Q1 不替用户拍板。

---

## 8. 测试计划（截图/控件树矩阵 + 保态用例）

### 8.1 形态矩阵（每页至少 1.0 一轮，关键页加 1.3/2.0）

| 维度 | 取值 |
|---|---|
| 窗口 | S 412×904 竖；H 904×407 横 rot1 + rot3（cutout）；M 720×1280（分屏/模拟器，注明方式）；L 960 与 1280（分屏/模拟器）；XL 1600×1000（预览/模拟器）；折叠展开（如有设备） |
| 字号 | 1.0（全页）/ 1.3（设置域+我的全套）/ 2.0（设置域、我的、Login、HomeKeywords、Backup）/ 1.5（仅四宫格边界） |
| 主题 | 默认粉深色（主轮）+ 浅色/AMOLED/动态色抽查（我的、关于、外观预览） |

截图留存点位（供 device-tester 回归时逐一核 bounds）：左栏宽与选中指示、右栏首行、面包屑、顶栏无双返回箭头、弹层居中、mini 避让底边。

### 8.2 保态用例清单（任一 FAIL = 对应阶段不通过）

- S-1~S-4 滚动：11 设置页各滚至中段 → H→S、S→H、H rot1↔rot3、4 次连转，锚点行不回顶（布局单测先例：解码器锚点）。
- S-5 左栏滚动：双栏左栏滚至底 → 旋转 → 位置保持。
- D-1~D-3 草稿：步长弹层开着旋转（滑杆值保持、取消不落值）；取色浮层 Hex 输入中旋转（草稿保持）；推荐词输入中旋转（词保持）。
- K-1 推荐词：chips 删除/添加草稿横↔竖 4 次保持，IME 弹出输入行+保存可见。
- B-1 备份：含登录信息开关旋转保持；正式入口（其他设置→备份与恢复）可达并留痕；点导入只到选择器取消，不导入。
- N-1~N-3 导航返回：双栏 SUBPAGE→（系统返回）SECTION→（系统返回）OVERVIEW 恰 2 退；双栏点左栏切一级原地替换、返回栈深不增；单栏逐层退与现状一致。
- L-1~L-5 Login 临时入口：见阶段 0 验证目标（双栏/单列阈值、品牌栏、IME 隐藏左栏焦点、极验弹层矮窗、横↔竖 tab/输入保持）；测毕执行删除清单并 grep 复核。
- A-1 关于页：版本号只出现一次（控件树文本计数）。
- F-1 折叠：无设备时以策略单测代偿并注明未真机覆盖。

### 8.3 自动化

`AdaptiveLayoutPolicyTest` 扩 allowsTextSplit 矩阵；`SettingsWorkspacePolicyTest`/`SettingsPageLayoutPolicyTest` 更新签名；新增 `SettingsSection` 唯一性单测（文案只在枚举定义）；`NavigationTest`（A 档：面包屑 popTo 用例；B 档：重写）。

---

## 9. 待用户拍板的问题清单（原文转交，不代选）

- **Q1 导航档位**：设置域修复走「A 最小可行版（保留 Nav2、手工对齐官方 list-detail 语义，约数天）」，还是「B 全量 Navigation3 迁徙（官方 `ListDetailSceneStrategy` 原生实现，一周级、50+ 文件、28 页回归）」，或「先 A 后另行评估 B」？
- **Q2 H 矮窗形态**（904×407、右栏≈591dp）：选 A「左紧凑栏 232 + 右单列、无返回箭头（推荐）」、B「关左栏 + 顶部可滚 Tab（详情占满 824、预览页可用）」、还是 C「关左栏单列压栈（现状单栏化）」？
- **Q3 三页归口**：HomeKeywords 与 Backup 接入统一设置外壳（横屏带左栏）、Login 标独立工作流页保留独立顶栏——是否同意此分配？若 Login 也要进设置外壳，请指出期望形态。
- **Q4 字号口径**：文本双栏门控 1.3、四宫格退 1 列门控 1.5，两数分工保留（本计划推荐）还是统一为单一位数（请指定 1.3 或 1.5 及其影响范围）？
- **Q5 顶栏短名**：一级页顶栏与左栏统一用全称（「外观设置」）还是保留短名（「外观」）仅修左栏/顶栏不一致的另一侧？（涉及设置页文案微调，设计系统原则为尽量不改文案。）
- **Q6 临时登录入口挂载点**：同意挂「关于页底部仅 debug 可见行」直达 Login 预览（阶段 0），还是指定其他挂载点？确认后 dev 按删除清单执行、验收后删净。
- **Q7 阶段顺序**：是否同意「阶段 0（临时入口，真机测 Login）→ 阶段 1（收敛+保态+去重）→ 阶段 2/3」顺序，其中阶段 0 可与 Q1/Q2 的决定并行先行？

---

## 10. 留痕索引

- 本计划为 `docs/ADAPTIVE_REFLOW_PLAN.md` §3 页 5–16、24、26、27 的后续修复专项；§9 追加对应索引条目。
- 实施阶段每完成一阶段，按 REFLOW §8 模板回写本文件 §11（执行记录区）并同步 §9；未回写不得进下一阶段。
- 与 `UI_DESIGN_SYSTEM.md` 冲突处以本计划经用户确认的决策为准，确认后回写设计系统 §6.3。

## 11. 执行记录区（实施时逐阶段追加）

> 字段来源并列说明：本节按本计划 §11 模板记「阶段 / 日期 / 提交号 / 文件 / 验收结果 / 回滚点」；`ADAPTIVE_REFLOW_PLAN.md` §9 对应条目（2026-12-28「我的 + 设置横屏修复实施」）按其模板记「执行 / 阶段要点 / 验证（门禁·grep）/ 未决 / 回滚点」。两处为同一实施事实的双写：数字以 REFLOW §9 与 compose-ui-dev 自检报告为准，本节不另编验收数字；提交号未产生前写「待提交」，提交后由主编排者补齐。执行者：compose-ui-dev；设计留痕回写：UI Design Lead（本节与 `UI_DESIGN_SYSTEM.md` §6.3 字号门控分工行）。

- **用户拍板（2026-12-28）**：先 A 后评估 B、H 候选 A（左 232 + 右单列、无返回箭头）、三页归口（HomeKeywords/Backup 接外壳、Login 独立，见 §6）、1.3/1.5 分工保留（见 §4.3）、顶栏全称统一、阶段顺序照本计划 §7。§9 问题清单据此关闭为已决事项，仅「B 档阶段 5」保留为 A 档完成后的后续评估项。

### 阶段 0：临时登录测试入口（真机 DEVICE_PASS 后已删除，见 §11「审查修复后续两轮」删除闭环）

- **日期 / 提交号**：2026-12-28 / 待提交（提交后补；与阶段 1–4 同批 37 个已改文件 + 本计划文件，见阶段 4）。
- **文件**：`AboutScreen`（临时行 `LoginPreviewTempRow`）、`AppNavHost`（`navigate(LoginRoute)` 传参）；顺带删检查更新行重复版本号一行（关于页版本号只出现一次的目标，验收用例 A-1）。
- **验收结果（自检）**：仅 `FLAG_DEBUGGABLE` 时渲染「登录页预览（临时）」行，点击直达 LoginRoute，零业务逻辑、零 VM 改动；release/perfDebug 不渲染该行（真机/release 构建复核待 device-tester，见下「待删清单」第 ② 项）。
- **待删清单（真机 DEVICE_PASS 后执行；勾销状态见 §11「审查修复后续两轮」b 项删除闭环）**：① 删除 `AboutScreen` 中 `LoginPreviewTempRow` composable 及其调用处 ✅已勾销；② 删除对应 import 与 `FLAG_DEBUGGABLE` 门控代码 ✅已勾销；③ 删除本行勾销注记（本行随本次回写改为勾销状态，非删除）；④ 全仓 grep `LoginPreviewTemp|登录页预览（临时）|LoginPreviewTempRow` 零命中 ✅已勾销；⑤ release 构建实测无该行、不渲染（临时行整段删除后不含该行，未另跑 release 全量，见 REFLOW §9 删除条）；⑥ 复跑门禁确认删除后无残留引用 ✅已勾销。原纪律「临时入口在真机验收前不得删除」已因 DEVICE_PASS 通过而执行完毕（当前状态：已删）。
- **回滚点**：删挂载行即可（单文件级），不影响其余阶段。

### 阶段 1：判定收敛 + 保态 + 「我的」去重

- **日期 / 提交号**：2026-12-28 / 待提交。
- **文件**：`WindowLayoutPolicy.kt`（L1 单点，见 §4.1）、`SettingsWorkspace` / `SettingsPageLayoutPolicy` 及 11 设置页、`MeScreen` / `MeWorkspace`（五组件抽取，见 §5）、相关布局策略与单测。
- **验收结果（自检+grep）**：L1 单点导出 `TEXT_SPLIT_MAX_FONT_SCALE=1.3f` 与派生 `allowsTextSplit`（Split 同受门控；播放/详情 `alwaysSplitInCompactHeight` 例外保留：详情传 true 时按宽判定、新旧一致；Player 自有模式不查字号；Favorites/Comment 自带门控功能等价；Comment 后于审查修复轮次改为引用 L1 `allowsTextSplit`，设置页 `isWide*` 亦恢复该入参，见 §11「审查修复与 Lint 修复轮次」）；页面层改纯容器宽判定（字号比较不再页面自带、统一消费 L1 结果）；11 页滚动改为页面级共享 saveable 状态（裸 `remember` ScrollState 在 feature/mine 为 0 命中；`LazyListState()` 仅 `AudioDecodersViewModel:25` 为 VM 跨重建保留，合规）；抽 `MeProfileHeader`/`MeQuickGrid`/`MeDarkToggle`/`MeSectionRows`/`MeAccountCard` 五组件，分类标题字面量仅剩 `SettingsSection` 枚举一处；顶栏短名传参清零（仅剩二级页 `pageTitle`），顶栏标题统一全称。
- **回滚点**：按文件 revert；滚动旧行为不丢数据（saveable 工厂为唯一写法回滚面）。

### 阶段 2：导航语义最小修复（A 档）

- **日期 / 提交号**：2026-12-28 / 待提交。
- **文件**：`SettingsWorkspace.kt`（`SettingsSubpageScaffold` / pane 头）、`AppNavHost.kt`（`openSettingsSection`）。
- **验收结果（自检）**：双栏 pane 头不传返回箭头、二级页显示「父分类 / 本页」面包屑且可点回父级（`TingBiliTopAppBar.titleContent` 承载）；`openSettingsSection` 改为目标在栈则 `popBackStack` 到该路由、不在栈则 `popUpTo` 工作区根再 `navigate`，删除整段弹栈循环；单栏压栈语义不变。真机返回次数断言（§8 N-1~N-3）待 device-tester。
- **回滚点**：恢复整段弹栈版 `openSettingsSection`（单函数级）。

### 阶段 3：三页归口

- **日期 / 提交号**：2026-12-28 / 待提交。
- **文件**：`HomeKeywordsScreen.kt`、`BackupScreen.kt`、`AppNavHost.kt` 接线、`LoginLayoutPolicy.kt`（仅字号收敛，见 §4.1 例外、§6）。
- **验收结果（自检）**：HomeKeywords / Backup 接入 `SettingsSubpageScaffold(GENERAL)`（保留保存动作、IME、VM 草稿、备份弹层及各自容器阈值），横屏带左栏；Login 仅判定收敛、保留独立 `TingBiliScaffold`。推荐词草稿横↔竖保持（用例 K-1）与备份正式入口可达性待 device-tester 真机确认。
- **回滚点**：恢复自建 `TingBiliScaffold` 接线（文件级）。

### 阶段 4：全量设置域自测 + 设计系统口径补注（A 档收尾，不迁 Nav3）

- **日期 / 提交号**：2026-12-28 / 待提交（本批共 37 个已改文件 + 未跟踪的本计划文件，全部属本任务）。
- **文件**：全批代码文件（阶段 0–3 累计）+ `docs/design/UI_DESIGN_SYSTEM.md` §6.3 字号门控分工行（本节回写时由 Design Lead 落盘，锚点见 §4.3）。
- **验收结果（自检，数字与 REFLOW §9 一致）**：`assembleDebug` 通过（途中修 AboutScreen 缺 `Icons.Filled.Info` 导入、`AppNavHost` `currentBackStack` RestrictedApi 改公开 API `getBackStackEntry(route)` 两处残留）；单测共 301 条 0 失败（core/ui 62、feature/mine 83、feature/detail 28、feature/favorites 24、feature/player 74、app NavigationTest 30）；`:app:lintDebug` 0 新增（12 warnings 为存量）；grep（初版口径，已由下「审查修复与 Lint 修复轮次」更正）：主源码字号门控 `1.3f` 原称仅 `WindowLayoutPolicy.kt:65`，feature/mine 裸 `remember` ScrollState 0 命中，分类标题字面量仅 `SettingsSection` 枚举，顶栏短名传参清零。
- **未决（更新）**：真机验收（H/L 形态、旋转保态、Login 临时入口、HomeKeywords 草稿）已由 android-device-tester 执行并 **DEVICE_PASS**；其后已按阶段 0 待删清单删除 `LoginPreviewTemp` 并完成 grep 复核（临时行整段删除，release 不含该行，未另跑 release 全量，见 REFLOW §9 删除条）；B 档阶段 5 待 A 档真机通过后另行评估。详见 §11「审查修复后续两轮」真机摘录与未覆盖单列项。
- **回滚点**：按阶段文件级 revert；导航回滚 = 恢复整段弹栈版 `openSettingsSection`（单函数级）。

### 审查修复与 Lint 修复轮次（A 档阶段 0–4 后，REVIEW_BLOCK 2×P1+4×P2 + 门禁 lint 崩溃）

- **日期 / 提交号**：2026-12-28 / 待提交（提交后由主编排者补；与阶段 0–4 同批，勿另起提交）。
- **对应上游留痕**：`ADAPTIVE_REFLOW_PLAN.md` §9「审查修复轮次（REVIEW_BLOCK 2×P1+4×P2…）」条目（:2088-2095）；本节为其在设计侧的转录补齐，双方数字与口径以本节「1.3f 最终口径」与「与 REFLOW §9 对齐结论」两条为准。
- **文件（按项）**：`core/ui/.../adaptive/WindowLayoutPolicy.kt`（`AppWindowLayout.isMeasuredContent`）、`app/.../MainActivity.kt`（实测后标记）、`feature/detail/.../DetailLayoutPolicy.kt`（守卫+密度阈值注释）、`feature/mine/.../SettingsPageLayoutPolicy.kt` 及 11 设置页调用点、`feature/detail/.../CommentLayoutPolicy.kt`、`feature/space/.../SpaceLayoutPolicy.kt`、`feature/mine/.../MeWorkspace.kt`、`feature/mine/.../AudioDecoders*.kt`、测试 `SettingsPageLayoutPolicyTest.kt` / `NavigationTest.kt` 等。
- **P1 详情 2x**：`AppWindowLayout` 新增 `isMeasuredContent`（默认 `false`；`rememberAppWindowLayout` 与 MainActivity 内容实测后置 `true`，见 `WindowLayoutPolicy.kt:48-54,147`）；详情守卫仅在「未测量 Single」时跟随壳层回退，已测量内容不再因 2x 被误降单列，`alwaysSplitInCompactHeight` 例外不变；补 1280×800 / fontScale 2.0 已测量仍 Split 单测。Player 自有模式未动。
- **P1 设置页 2x 宽容器**：`isWide*` 恢复 `allowsTextSplit` 入参（读 `LocalWindowLayout.current.allowsTextSplit`，助手单点 `allowsSettingsTextSplit()`），11 页调用点全量更新；补 1200dp 容器 + 2x（`allowsTextSplit=false`）不宽单测。落地后 §4.1「L3 纯容器宽」以本项为准：宽判定 = 容器宽阈值 ∧ L1 字号结果，字号比较仍只在 L1 单点。
- **P2 四项**：① Comment 门控改用 `allowsTextSplit`（删本地字面量）；Space 常量改引用 L1 单点 `TEXT_SPLIT_MAX_FONT_SCALE`；Detail `H_DENSE_FONT_SCALE_THRESHOLD=1.3f` 保留字面量并注释写明「≥密度阈值、方向与 L1（≤ 通过）相反、仅数值对齐」（`DetailLayoutPolicy.kt:37-42`）。② 删 `MeWorkspace` 死导入。③ 面包屑加 `Role.Button` + 「返回X」语义（双栏无返回箭头下 TalkBack 仍可达回父级）。④ AudioDecoders 宽窄锚点偏移换算抽纯函数 + 单测（宽↔窄切换锚点不再回顶）。
- **NavigationTest 补覆盖**：播放页直推二级页、HomeKeywords / Backup 作根（覆写栈根）用例。
- **Lint 崩溃修复（gate-verifier GATE_FAIL 追加）**：根因 `:feature:mine:lintAnalyzeDebugUnitTest` 分析 `SettingsPageLayoutPolicyTest.kt` 时 KaFirResolver 解析崩溃——`Dp..Dp` 区间 `in` 判断与 `values()` 触发 FIR 问题；等价改写触发表达式（区间 `in` → 双边比较、`values()` → `entries`、命名实参 → 位置实参），断言覆盖不变、未删用例、**未加 suppressLint**；`:app:lintDebug` 完整复跑通过。
- **验收结果（compose-ui-dev 自检，本轮只读转录未复跑）**：`assembleDebug` 通过（29s）；相关单测 318 条 0 失败（core/ui 62、feature/mine 85、feature/detail 29、feature/favorites 24、feature/player 74、feature/space 13、`NavigationTest` 31）；`:app:lintDebug` 复跑通过 0 新增（12 条存量 warnings）。注：阶段 4 初版 301 条数字（mine 83/detail 28/NavigationTest 30、无 space 13）已被本轮 318 条取代。
- **1.3f 最终口径（本轮只读 grep 核对，与代码一致）**：全仓主源码中「字号门控语义」的 `1.3f` 字面量仅两处——L1 `TEXT_SPLIT_MAX_FONT_SCALE`（`core/ui/.../WindowLayoutPolicy.kt:72`，管分栏，≤1.3 通过）与 Detail 密度阈值 `H_DENSE_FONT_SCALE_THRESHOLD`（`feature/detail/.../DetailLayoutPolicy.kt:42`，管统计行收起，≥1.3 收起，方向相反，见上 P2 注释）。另 `core/data/.../PreferencesRepository.kt` 字幕缩放 `coerceIn(0.85f, 1.3f)`（:104,246,582）属字幕字号上限、非双栏门控，不计入本口径；测试代码字面量不计。阶段 1/4 条目中「仅 `WindowLayoutPolicy.kt:65`」为初版口径（行号亦已漂移至 :72），以本条为最终口径。
- **与 REFLOW §9 对齐结论**：REFLOW §9:2092（P2 条）已写明同一两处口径，为最终口径；REFLOW §9:2084「仅 `WindowLayoutPolicy.kt:65`」系初版行、由 §9:2092 supersede（REFLOW 本身本轮只读未改，引用时以 :2092 为准，:2084 勿再引用）。REFLOW §9:2085 原「§6.3 未回写」表述已由 dev 更正为已落盘——本轮核对 `UI_DESIGN_SYSTEM.md:303`「字号门控分工」行确已落盘，内容为 1.3 管分栏（`TEXT_SPLIT_MAX_FONT_SCALE`/`allowsTextSplit`，`alwaysSplit` 例外不变）、1.5 管四宫格退列、两数不合并，与本计划 §4.3 及上两条口径一致，无冲突。
- **临时入口状态（本轮时为未动，已被后续删除轮 supersede）**：本轮记录时 `LoginPreviewTempRow` 仍在 `AboutScreen.kt:149,187,377`，仅 `FLAG_DEBUGGABLE` 渲染（:379-380，release/perfDebug 不渲染）；真机 DEVICE_PASS 后阶段 0 待删清单已执行删除闭环——临时行、门控与 SettingRow `modifier` enabling 均已删，见 §11「审查修复后续两轮」b 项。本条为历史记录，以后续删除条为准。
- **回滚点**：按项 revert；`isMeasuredContent` 字段带默认值，旧构造点不受影响；Lint 改写为等价表达式，回滚不改变断言语义。

### 审查修复后续两轮（A 档收尾：备份按钮语义修复 + 阶段 0 删除闭环，真机 DEVICE_PASS 后）

- **日期 / 提交号**：2026-12-28 / 待提交，提交后补（与阶段 0–4 及审查修复轮次同批，勿另起提交）。
- **对应上游留痕**：`ADAPTIVE_REFLOW_PLAN.md` §9 末尾三条——备份按钮语义条（:2110-2112）、阶段 0 deletion 条（:2114-2118，含 SettingRowSemanticsTest/删除处置 :2117）；本节为其在设计侧的转录与勾销，双方口径以本节为准（REFLOW §9 本轮只读未改，引用时以末尾三条为准）。

- **(a) 备份页导出/导入按钮语义修复**：
  - **问题**：`BackupScreen` 导出卡 `BackupExportCard` 节头（如 `BackupCardTitle(title="导出备份")`）与底部 `Button` 内子 `Text("导出备份")` 同名，节头文本与子文本不可区分；真机选择器以 `text/clz`（含 `clz=Button,txt`、`txt+clickable` 复合）命中子文本按钮均 `no_matches`，按文字点选只命中节头文本、未触发导出（device-tester 实证）。导入钮 `Text("导入备份")` 与卡标题不同名，但同为子文本节点、复合选择器同型风险并存。
  - **修复（同 SettingRow 同节点写法）**：导出 `Button` 与恢复卡 `FilledTonalButton` 的 `modifier` **首位**各加 `semantics(mergeDescendants=true){ contentDescription="导出备份按钮"/"导入备份按钮"; role=Role.Button }`（`BackupScreen.kt:466` 导出、`BackupScreen.kt:574` 导入，本轮只读 grep 核对在位），语义直接挂按钮本体 modifier，与 Button 内部 `clickable` 合并为同一语义节点（挂外层容器会因 merge 不进子节点 `onClick` 而节点分裂）。两钮 `onClick`/`enabled`/高度/形状/图标/文案全不变，导出/导入逻辑与弹层「取消」等其余按钮未动；选择器改以 `desc=导出备份按钮`/`desc=导入备份按钮` 唯一命中。验收以 REFLOW §9:2112 为准（`assembleDebug` + mine 87 条 + `:app:lintDebug` 0 新增，本轮只读转录未复跑）。
  - **回滚点**：revert `BackupScreen.kt` 语义 hunk（两段 modifier + `contentDescription`/`role`/`semantics` 三个 import）。

- **(b) 阶段 0 删除闭环（真机 DEVICE_PASS 后执行）**：
  - **清单勾销**：§11 阶段 0 待删清单 ①（删 `LoginPreviewTempRow` 整段含 KDoc 及宽/窄两处调用）、②（删对应 import、`FLAG_DEBUGGABLE` 门控与 `onOpenLoginPreview` 参数/传参）、④（grep `LoginPreviewTemp|onOpenLoginPreview|登录页预览（临时）` 主源码零命中）、⑥（复跑门禁确认删除后无残留引用：`assembleDebug` + core/ui 62 + mine 87 + NavigationTest 31 全过、`lintDebug` 0 新增，数字以 REFLOW §9:2118 为准）均已勾销；③ 本注记随本次回写改为勾销状态；⑤ 临时行整段删除后 release 不含该行（未另跑 release 全量）。
  - **enabling 回退**：`SettingRow` 首参 `modifier` 已删，Row modifier 恢复原链 `Modifier.fillMaxWidth().clickable(enabled,onClick).heightIn(min=56.dp).padding(...)`（全仓 `SettingRow(` 调用核对：除临时行外无人传 `modifier=`）。
  - **调查测试处置**：调查轮新增的 `SettingRowSemanticsTest` 已删除（本轮只读核对文件不存在）；`core/ui/build.gradle.kts` 为该测试新增的测试依赖（`ui-test-junit4`/`ui-test-manifest`/`robolectric`）与 `isIncludeAndroidResources` 已回退（本轮只读 grep 该文件零命中；先行存在的 compose-bom/compose.ui/androidx.test.core 测试依赖行保留不动）。
  - **grep 复核（本轮 Design Lead 只读）**：`feature/mine/src/main` 与 `app/src/main` grep `LoginPreviewTemp` 均零命中；真实 `LoginRoute` 入口仍在（`AppNavHost` 接线/路由语义未动）。
  - **回滚点**：revert 本轮删除 hunk 恢复临时行与 modifier 形参/测试依赖（仅代码回退；设计侧本条勾销记录保留）。

## 12. 结构复审（06bfc77 提交后，2026-12-28）—— 常驻 split 壳

> 用户真机反馈「左右是一整个页面、左侧大选项应不变化」后做结构复审（只读源码）：**根因是每个二级目的地各建一份 `AdaptiveSplitLayout`+`SettingsNavPane`（组合身份绑目的地），而非组合树之下的 list 常驻**。阶段 0–4 的判定收敛/保态/去重结论不变；本轮 supersede 本计划 §2.1 规则 5、§7 阶段 2 的载体与手法（S1–S4 清单见复审 §8），目标改为「单个常驻 split 壳、目的地只换右栏」（A 档 Nav2 手工壳 / B 档 Nav3 `ListDetailSceneStrategy`，待用户选档）。完整还原、官方对照、组合树文字图、文件级改造点与验收断言见 `docs/design/MINE_SETTINGS_SPLIT_REVIEW.md`。


- **真机验收结论摘录（android-device-tester，DEVICE_PASS）**：横屏五页形态与面包屑两退、左栏直切栈深不变均通过；H→S 滚动中段未回顶（保态成立）；推荐词草稿横竖保持；备份页横屏左导航常驻、只读点选未误触发导出（语义修复后以 `desc` 复验，见 (a)）；登出态经临时行进入登录页通过——竖屏卡片、横屏品牌栏 + Tab 保持（该态下横屏 IME 未证、极验跳过，见未覆盖）；随后已合并导入恢复登录基线；j 竖屏单列逐项与基线一致；旋转收尾 `accelerometer_rotation=1`、`user_rotation=0`（已恢复）。
- **未覆盖（单列留痕，不构成 A 档阻塞）**：横屏 IME 弹出时品牌栏隐藏与焦点保持（未证）；极验弹层矮窗形态（跳过，未测）；f 竖开弹层旋转保留（未测）；k 2x 详情双栏（真机未测，单测已断言「1280×800 / fontScale 2.0 已测量仍 Split」）；解码器 loading/empty 锚（真机未测，单测已断言恒 0 偏移、见 REFLOW §9:2098 与本节上「审查修复轮次」）。
- **与 REFLOW §9 对齐结论**：本节 (a) 与 REFLOW §9:2110-2112 备份语义条、(b) 与 §9:2114-2118 删除条（含 :2117 SettingRowSemanticsTest/删除处置）逐项一致；§9:2117 原「内容已清空待主智能体物理删除」已由实际删除 supersede（文件不存在、测试依赖回退，本轮只读核对），差异仅为执行进度、以本节为最终口径。`UI_DESIGN_SYSTEM.md` §6.3:303「字号门控分工」行与本节一致（1.3 管分栏、1.5 管四宫格退列、两数不合并），1.3f 字面量口径维持「仅 L1 分栏门控（`TEXT_SPLIT_MAX_FONT_SCALE`）+ Detail 密度阈值两处」（见上「1.3f 最终口径」条）。
- **实施留痕索引（2026-12-28，A 档常驻壳已由 compose-ui-dev 实施）**：文件清单、组合树落地、转场/安全区/MiniPlayer 归壳与验收状态（构建/单测/lint 待 gate 复跑、真机 §5.6 八条待 device-tester，如实待验证）见 `docs/design/MINE_SETTINGS_SPLIT_REVIEW.md` §9；设计系统 §5.2/§6.3 已按其 §8 S1–S4 同步 supersede 修订。本节旧条目口径不变。
