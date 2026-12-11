# 字幕模块 + 播放页性能 修复计划（S1–S4 · 按批执行）

> 输入：2026-12-10 代码审查 + 真机实测（见 §0 基线）。
> 修订：2026-12-10 源码审计修订版（R2）。相对初版的变更见各条目【审计修订】；S1-1 已落地（`309618c`）。
> 设备：`25053RT47C`（Android 17）。无线序列号每次重连会变，开工前 `android devices --sdk=$SDK` 查现号，不要沿用本文示例值。SDK 路径读 `local.properties` 的 `sdk.dir`（CLI 不读该文件，传参时显式 `--sdk=`）。
> 口径：单人测试期允许破坏性升级（DB 版本可抬，`fallbackToDestructiveMigration`）；**一次逻辑改动一个提交**（`fix/perf/docs(范围): 简述`），一批含多项时拆多个提交，禁止“一批一个提交”混装；>300 行仅作提醒，拆分以逻辑完整可构建为准。
> 约定：每项开工前 `git rev-parse --short HEAD` 记锚点；每项结束必须过**门禁**（本批触及模块的单测 + assembleDebug）：
>
> ```bash
> nice -n 19 ./gradlew assembleDebug --no-daemon --stacktrace --console=plain
> # 按本批触及模块三选一/多选（初版只列 core:data/media 是漏的）：
> nice -n 19 ./gradlew :feature:player:testDebugUnitTest --no-daemon --stacktrace --console=plain
> nice -n 19 ./gradlew :data:bilibili:testDebugUnitTest --no-daemon --stacktrace --console=plain
> nice -n 19 ./gradlew :core:ui:testDebugUnitTest :core:data:testDebugUnitTest --no-daemon --stacktrace --console=plain
> ```
>
> 真机命令一律用新版 `android` CLI，禁止 `adb shell input tap`，禁止无用户明确要求时用 `screen capture` 做常规验证。
> 无线设备号以下用 `$D` 代指（每次现查）：
>
> ```bash
> export D=$(android devices --sdk=$SDK | head -1)   # 示例值见初版，勿硬编码
> export SDK=$(grep '^sdk.dir' local.properties | cut -d= -f2)
> ```
>
> 构建前说一句「要构建，约 N 秒」（用户可能在用机）；装包并启动：
>
> ```bash
> nice -n 19 ./gradlew :app:assembleDebug --no-daemon --console=plain
> android run --apks=app/build/outputs/apk/debug/app-debug.apk --device=$D --sdk=$SDK
> ```
---

## 0. 基线（2026-12-10 真机实测，已装包验证）

| # | 场景 | 手段 | 结果 |
|---|---|---|---|
| B-1 | 全屏字幕播放 20s | `dumpsys gfxinfo <pkg> reset → sleep 20 → framestats` | 658 帧，Janky 29（**4.41%**），Slow UI 29 / Slow draw 22，0 漏 Vsync；刷新率待补记 |
| B-2 | 拖动 + 恢复跟随 8s | `android input swipe … --dir=up` 后复测 | 380–430 帧，3~4%，无尖峰 |
| B-3 | 暂停 10s | gfxinfo | **0 帧**，静止零绘制 ✅ |
| B-4 | 离开播放页待机 30s | `/proc/pid/stat` 前后差值 | 6 jiffies ≈ **0%** ✅，无后台空转 |
| B-5 | 播放页 idle 快照 | `android layout` 不加 `--no-idle` | 暂停态可拿快照；播放中拿不到（1Hz 进度 + 扫光本来就一直在动，属正常） |
| B-6 | 冷启动恢复 | 杀进程重进 | session `STOPPED position=0`，UI 显示恢复位置 4:28；首次点播有 1~2s 静默（→ S4-1） |

> 【审计修订】B-1 分子固定为 **Janky frames**（Slow UI/Draw 可能同帧双计，不得相加）；S3 对比必须同集同 position 起播、同亮度、杀后台、连跑 3 次取中位数，并记录 `dumpsys display` 刷新率。33fps（658/20s）偏低的原因（idle 帧计入 vs 真掉帧）S3 开工前先确认。
> 结论：待机零消耗已证（B-3/B-4），播放态 4% 掉帧是主要优化对象；B-1 即 S3 批次的对比基线。
> 复测（2026-12-10 晚，新包含 S3-1(2)，《请活到天明》AI 字幕全屏，三轮各 20s）：3.80% / 2.95% / 3.62%（中位数 3.62%，0 漏 Vsync）。
> 相对基线 4.41% 约 -0.8pp；注意基线是另一集单轮，位置也在漂，严格同集同位 3 轮留待 S3-2 后补。— 未达 ~2% 目标，瓶颈应在离屏层（S3-2）。

---

## 1. 批次总览

| 批次 | 主题 | 条目 | 改动面 | 预估 | 前置 | 状态 |
|---|---|---|---|---|---|---|
| **S1** | 正确性：行号 + 订阅开销 | S1-1 / S1-2 / S1-3 | feature:player | 40min | — | ✅ 全落地（S1-3 选方案 M，`d2ef560`） |
| **S2** | 数据层：缓存语义 + 分叉收口 | S2-1 / S2-2 / S2-3 / S2-4 | data:bilibili、core:data | 40min | S1（DB 版本若抬高，锚点记好） | ✅ 全落地（DB v24，`ef4f385`） |
| **S3** | 渲染层：帧循环 + 扫光绘制 | S3-1 / S3-2 | core:ui | 1h（先剖析后定） | S1（同屏回归基线） | S3-1 ✅；S3-2 ⏳ 待 Perfetto 剖析（复测中位数 3.62%，未到 ~2%） |
| **S4** | 体验：恢复态起播反馈 | S4-1 | feature:player、core:media | — | — | ✅ 关闭：冷启复现 B-6，点播 <1s 即 PLAYING，按钮 播放→暂停正常切换，无需加码 |

**执行原则**
1. 一逻辑一提交；拆分以可构建可回滚为准，与行数无关。
2. S3 的效果必须用 §0 修订口径真机量化（同集同位 3 次中位数），不只看“感觉顺了”。
3. S4 开工前先定交互（见 §5），不定不动。
---

## 2. S1 正确性：行号 + 订阅开销

### S1-1 `LyricState.indexFor` 开播前误高亮第一行（P0）——已落地 `309618c`

- **现象**：第一行 `timeMs=5000`、`position=0` 时，小卡/全屏提前点亮第一句，扫光钳在 0 像卡住。
- **根因**：`feature/player/.../LyricState.kt` —— `return ans.coerceAtLeast(0)` 把“还在第一行前面”（`ans=-1`）掰成 0。调用方（`buildLyricUi`、`SubtitleStage` SNAP 门控、`MiniLyricCard.getOrNull`）均已处理 `-1`。
- **改动**（已合入）：`return ans` + 注释；`LyricStateTest` 加 `before first line → -1` 与 `from() 透出 -1` 用例。
- ~~验证~~：`:feature:player:testDebugUnitTest` + `assembleDebug` 全绿。

### S1-2 `pipelineInfo` 上游被 500ms tick 拖跑 + `audioQualityLabel` 漏 distinct（P0）

- **现象**：无可见异常（`StateFlow.stateIn` 按 equals 去重，顶层订阅本来就不会每 tick 重组），但 `combine(player.state 500ms, decoder, offload 三元组, format, …)` 每 tick 重跑一次 `PipelineInfo.of()`（含 `decoders` 线性查找），信息页关闭后 5s 内也在算（`WhileSubscribed(5000)`）。
- **【审计修订】初版“加 `.distinctUntilChanged()` 后 `of()` 不再调用”是错的**：distinct 挡的是下游下发，挡不住本次 `of()`。必须在上游按相关字段去重。
- **改动**：
  1. `PlayerViewModel`：`player.state.map { it.speed }.distinctUntilChanged()` 先提出来，再与其他稳定流 combine 进 `PipelineInfo.of()`（或 `distinctUntilChangedBy { speed+decoder+offload+format概要 }`）；
  2. `audioQualityLabel` 升为正式子项：同样上游按 `(bvid, cid)` + `AudioBitrateRegistry.version` 去重（该流被底栏常驻订阅，下沉不了，只能省上游重算）；
  3. `PlayerScreen`：`pipelineInfo` 的 `collect` 下沉到 `if (showInfoSheet)` 内部（抄 `SleepTimerSheetSection` 模式）。收益写实：省 sheet 打开期间 + 关闭后 5s 的 `of()+equals`，不是整页重组。
- **验证**：
  - 单测：`speed` 不变仅 `positionMs` 变时 `of()` 输入不变（计数 wrapper 或 `distinctUntilChangedBy` 单测，**禁止临时 log 提交前删**）；
  - 真机 B-1 同条件复测：不劣化（±1% 内）；暂停态仍可拿 idle 快照（B-5 回归）。

### S1-3 切集时字幕管线跑两遍（P1）

- **现象**：切到轨 1 再切集，先拉错轨正文（`(新track, 旧idx=1)`），重置 `idx=0` 后又跑第二遍。一次 wasted CDN + 磁盘 `store`。
- **根因**：`trackFlow.collect { selectedSubtitleIndex.value = 0 }` 与 `combine(track, idx, …)` 竞态，清零与管线启动不是原子操作（`PlayerViewModelTest.SlowSubtitleApi.subtitleCalls` 可复现窗口）。
- **【审计修订】初版 `Map<bvid:cid, idx>` 附带“记住每集上次选的轨”是新行为**（原来切集必回 0），属 UX 变更。二选一，定后再做：
  - 方案 M（记忆）：`combine(trackFlow, selectionMap, retryTick, isLoggedIn)`，`flatMapLatest` 内 `map[key] ?: 0`，`selectSubtitle()` 只更新当前 track 映射；Map 设 cap（与 `tracksCache=20` 对齐）+ 驱逐单测；
  - 方案 R（最小）：保持切集必回 0，把重置与启动做成原子快照语义。
- **验证**：`PlayerViewModel` 切集单测（真实 `SubtitleCache` + `FakeSubtitleDiskDao` + 计数 API）：切集 `subtitleCalls` 只涨 1 且 URL 是 0 号轨。
---

## 3. S2 数据层：缓存语义 + 分叉收口

### S2-1 磁盘快照 LRU 名存实亡 + 每次存全表裁剪（P2）

- **现象**：热集天天播也会被冷数据挤掉（50 集上限）；每次成功都跑全表 `DELETE … NOT IN (SELECT … LIMIT 50)`。
- **根因**：`prune()` 按 `fetchedAt DESC` 留 50，但 `fetchedAt` 只在 `store` 时写，从不因命中刷新。
- **【审计修订】初版“命中时 `UPDATE fetchedAt=now`”是错的**：`fetchedAt` 同时是 7 天 TTL（`isFresh()`）依据，热集天天刷新就永不走网络，字幕后补/改版永远捡不回。必须拆两列。
- **改动**：
  1. 新增 `lastAccess` 列（命中只刷它；`fetchedAt` 保持写入版本语义，TTL 只看它）→ DB `version 23→24` + `fallbackToDestructiveMigration`，`FakeSubtitleDiskDao` 同步加字段；
  2. `prune()` 改按 `lastAccess DESC`；`store()` 改 `if (count() > 55) prune(50)`（新增 `SubtitleDiskDao.count()`；55/50 hysteresis 防 50/51 边界每次全表删）；
  3. 50 行小表不补索引（AGENTS 索引规则的例外，写明理由）。
- **验证**：`SubtitleDiskCacheTest` 加用例（store A → 命中 A → 存 50 个新集 → A 仍在；`fetchedAt` 久远但 `lastAccess` 新的快照仍判过期走网络）。

### S2-2 `invalidateBv` 内存清理 orphan（P2）

- **现象**：`linesCache`（key=URL）靠 `tracksCache` 反查待删 URL；轨列表被 LRU（20 条）挤掉后，对应正文永远清不掉。
- **改动**：`linesCache` 直接全清（仅 5 条，成本可忽略）。key 改 `bvid:cid:idx` 记 backlog（要改 `lines()/linesResult()` 签名 + 全部调用方，本批不做）。
- **【审计修订】代价写实**：全清会跨 BV 驱逐，连续听多集切回上一集时正文必重下。后续把 `MAX_LINE_ENTRIES=5` 与 `MAX_TRACK_ENTRIES=20` 的不对称纳入评估（轨命中而正文 miss = 额外下载）。
- **验证**：单测——填满 `tracksCache` 触发 evict → `invalidateBv` → `linesCache` 为空。

### S2-3 `BiliRepository.getSubtitle()` 分叉实现（P2）

- **现象**：它绕开 `SubtitleCache`（无 `store/cached`），与播放页实际链路（`tracksResult + linesResult`）对“空正文/失败”语义已分叉。已确认生产调用方 0 处。
- **【审计修订】先迁单测再删**：`BiliRepositoryTest` 6 个 `getSubtitle` 用例（两跳流程 / AI label / 人工优先且 AI 不被请求 / 空字幕 / 404 容忍 / 非零 code）逐条搬到 `SubtitleCacheTest`（`tracksResult+linesResult` 集成口径）后再删。薄 wrapper 方案不可行（`SubtitleCache` 已注入 `BiliRepository`，反向依赖成环）。
- **验证**：全模块编译 + 相关单测绿；`grep getSubtitle` 只剩定义/测试（删后应为 0）。

### S2-4 URL scheme 替换误伤 query（P2，小）——只做 URL，不动语言匹配

- **【审计修订】初版语言匹配改法是错的，必须撤回**：B 站 AI 中文轨 `lan="ai-zh"`，`contains("zh")` 恰是把它算进中文的设计（见 `SubtitleDtoTest.'chinese beats english...'` 期望 `zh-CN > ai-zh > en-US`）。改成 `lan=="zh"||startsWith("zh-")` 会把 `ai-zh` 踢到英文后面，现有单测变红。“中文 AI 是否优先于英文人工”是 UX 问题，另议。
- **改动**：只修 `normalizeSubtitleUrl()`：`startsWith("http://")` 判定后拼接（`"https://" + substring(7)`），不再 `replaceFirst` 全串替换。
- **验证**：`SubtitleDtoTest` 加带 query URL 用例。
---

## 4. S3 渲染层：帧循环 + 扫光绘制（先剖析，后动手）

> 基线 B-1（Janky 口径 4.41%），目标 ~2%。S3 开工前先跑 Perfetto 确认瓶颈在帧循环还是离屏层，不要凭 Slow UI/Draw 归因。

### S3-1 `SubtitleStage` 帧循环（P1）——(2)已落地 `71192b8`，(3)确认早已在代码中，(1)暂缓

- **现象**：B-1 中 Slow UI 29/658；logcat 约 13s 一次 sticky GC（是否与此循环有关待剖析确认）。
- **根因**（`core/ui/subtitle/SubtitleStage.kt` 的 `LaunchedEffect(listState, items.size)` 内 `while(true) + withFrameNanos`）：每帧 `HashSet(visible.size)`；`weights[idx].floatValue = e` 无条件写；`scrollDelta` 渐近收敛永不到 0，`scrollBy(ε)` 常驻。
- **【审计修订】`pitch` 缓存（初版第 1 条）暂缓**：visible ~10 行的 `filter+map+average` 是微秒级，比较集合本身也要分配，净收益可能为零。先剖析。
- **改动**：
  1. 权重 epsilon：`if (abs(e - old) > 0.005f)` 才写（对应 scale ~0.001、alpha ~0.004，低于视觉阈值；抽成常量 + 单测）；
  2. `|delta| < 0.5px` 视为 0（注：经 `followFactor(dt)≈0.125` 放大后死区实际 ~4px 锚点残留，可接受）；
  3. （已砍 2026-12-11：S3-2 零分配落地后，暂停期帧循环只剩算术无分配，`delay(250)` 省的只是 vsync 回调，收益≈0，不值得加状态机复杂度）暂停门控：不做。
- **验证**：B-1 修订口径复测（3 次中位数）；切集/跳转 SNAP 归位肉眼确认；暂停 10s 依然 0 帧 + CPU 无增长。

### S3-2 `KaraokeSweep` + `edgeFade` 离屏（P1）——A/B 中止记

> 2026-12-10 晚尝试用设置开关做 A/B（扫光开/关 × 渐隐开/关，全屏 20s）：**中止，无效**。
> 原因：① 台词密度随位置漂移主导帧耗时（95th 在 12ms↔40ms 间跳），单轮对比会被内容污染；
> ② `gfxinfo Total frames` 在此机上非单调（疑似滚动窗口口径），reset 语义不可靠，跨轮可比性存疑。
> 有效做法：固定位置（点歌词行跳转到同一行开头）后各条件跑 3 轮，或 Perfetto 抓帧时间线直接归因。
> 附带发现：该机 FrameInterval 8.3ms（120Hz），预算比假设的 16.7ms 紧一半——95th 40ms 的伤害比预期大。
> 用户设置已原样恢复（扫光关、渐隐开），实验零残留。
>
> 2026-12-10 深夜 framestats 口径复测（同集、扫光关/渐隐开 vs 双关，n=120 帧环形窗口）：
> O（渐隐开）：18.6fps，p50 8.33ms / p95 399ms，>16.6ms 间隔占 33.6%；
> B（双关）：17.5fps，p50 8.33ms / p95 283ms，占比 37.0% —— 两条件无实质差异。
> 结论：p50 健康（vsync 锁定），伤害全在数百毫秒级周期性 stall（疑似 sticky GC，S3-1(1) 早有 logcat 佐证），
> 与逐帧 brush/edgeFade 成本无关。**S3-2 方向修正：砍掉 brush 缓存与 edgeFade 开关，改为 stall 猎杀（GC/分配热点）；**
> 固定行 A/B 因回跳手段缺失暂缓（scroll-to-find 走不通），待补 lyric tap 回跳或 Perfetto 再战。
>
> 2026-12-11 perfDebug 重测（`76358d1` 前）：帧保持 119fps 自锁（p95 8.33ms），但发现播放页暂停态
> 主线程空转约 28%/核、0 帧渲染——S3-1(4) 曾以“只剩算术、收益≈0”砍掉暂停门控，实测推翻。
> 同进程回首页即 0.1%，排除 ExoPlayer，锁定帧循环每 vsync 唤醒（120 次/s）。
> 修法（`76358d1`，S3-1(4) 复活）：暂停且收敛后 snapshotFlow park 到零唤醒，唤醒条件仅
> 恢复播放/切行/拖动/跟随态翻转；playing 时永不 park。复测暂停 20s 降至 0.2%/核，
> 起播/暂停态跳转/拖动 4s 恢复/重 park 全回归通过。全屏 vs 小卡播放态 CPU 无实质差异
> （91 vs 84~87%/核），音频管线约 56%/核，字幕 UI 不是播放态主导项。
>
> 2026-12-11 落地验证（新包，零分配帧循环：seen 复用 + 小卡 pitch 单遍手算，`c32f694`）：
> 同集三轮 framestats：118.1 / 118.1 / 114.3fps，p50 8.33ms，p95 8.33/8.33/8.5ms，掉帧 0.84/0.84/4.2% ——
> 数百毫秒 stall 消失（旧包同口径 p95 283~399ms、掉帧 ~35%）。注意集/位置与旧包不同，GC 日志在 user 包上无信号，
> 严格同位 3 轮中位数待补，但三轮自洽 + 量级变化（p95 399→8.3ms）超出内容漂移能解释的范围，判有效。

- **现象**：B-1 中 Slow draw 22/658。
- **根因**：`eraseAfter()` 每帧 `Brush.horizontalGradient(…)`；亮字层 `shadow(blurRadius=8) + Offscreen + DstIn`；**漏网：`edgeFadeModifier()` 全屏默认开，每帧全视口 Offscreen + DstIn，很可能比 Karaoke 更贵（初版未提，本次补上）**。
- **【审计修订】初版“Brush 按 `(width, cutX取整)` 缓存”必 miss**：cutX 每帧推进数像素，1px 取整命中率 ~0，还多一次查表。改走粗量化（≥4px，feather 本是 8% 行宽，误差不可见）或固定 brush + `clipRect(right=cut)` 硬切 + 固定羽化 overlay。辉光 8→4 可试，但“辉光独立开关（新 prefs + 设置页 + 单测）” scope 膨胀，本批不做。`screen capture` 对比需用户明确要求，默认肉眼确认。
- **改动**（剖析后二选一）：Karaoke brush 粗量化/clip 化；`edgeFade` 只在滚动时启用或降 cost。
- **验证**：全屏 + 字号拉满 20s 修订口径对比；辉光变化肉眼确认。
---

## 5. S4 恢复态起播反馈（开工前拍板：倾向 B）

- **现象**（B-6 真机确认）：杀进程重进后 session `STOPPED position=0`，UI 显示 4:28；首次点播走加载链路，1~2s 静默像“没反应”。
- **候选方案**（倾向 B）：
  - A. 按钮转菊花（复用 `isLoading` 语义，改动小，但与“缓冲中”菊花混淆）；
  - B. Toast“正在加载” + 按钮置灰防连点（抄 `_isRefreshing` 模式，语义清晰，推荐）。
- **【审计修订】判据只用 `playbackInfoStage()` 的 `Preparing`（`hasTrack && !hasParameters`）**：`transport.mediaItemCount == 0` 优先判据无效（冷启动恢复会 seeding 队列，count>0 但参数未就绪，正是 B-6 状态）。动手前先确认播放按钮在 `isLoading` 时是否已有菊花：若有，Toast 是重复反馈，只做置灰防连点（`toggle()` 在 loading 时直接 return）。Toast 经 `TingBiliMessageBus` 排队，“1s 内出现”验收指按钮态，不指 Snackbar。
- **验证**：真机杀进程 → 进播放页 → 点播放，1s 内按钮态反馈随后正常起播；正常暂停/恢复不受影响。
---

## 6. 不修的项（有记录，故意不做）

| 项 | 理由 |
|---|---|
| 播放中 `layout` 拿不到 idle 快照 | 正常现象（1Hz 进度 + 扫光本来就一直在动），已在 B-5 确认暂停态可拿快照；S3 后回归验证暂停态仍可拿 |
| `trackUi.distinctUntilChanged` 深比较 queue | 同实例引用直接 `true`，500ms 一次引用比较，无需改（已验证） |
| `progressUi sample(1000)` 前的 `map` | 500ms 跑一次 trivial 构造，可忽略 |
| legacy Janky 51% | 旧口径阈值问题，以 Janky 口径 4.41% 为准（§0 修订） |
| 暂停态主线程 50%（曾误报） | 测量方法污染，B-4 干净测量已证伪 |
| S3-1 pitch 缓存 / S3-2 辉光独立开关 | 证据不足 / scope 膨胀，见 §4 修订 |

> 待拍板：§5 选 A 还是 B（倾向 B，判据只用 Preparing）。拍板后按 S1 → S2 → S3 → S4 开工，S4 可与 S1 并行。
