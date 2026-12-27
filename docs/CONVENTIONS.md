# TingBili 团队约定（详细版）

根 `AGENTS.md` 是地图，本文件是细节。冲突时以根文件为准。
以下都是“默认去哪验证”，不是“每台机器必须一样”，动手前先对照仓库确认。

## 1. 工具链

- 版本以 `gradle/libs.versions.toml` 为唯一事实源（本文件不再抄版本号，避免两处跑偏）。升版本只改 toml。
- `gradle.properties`：`Xmx2g`、`parallel=true`、`caching=true`、`configureondemand=false`（为将来开配置缓存留路）。**所有构建一律 `--no-daemon`**（本机内存紧张，daemon 常驻 2.5GB+ 曾挤爆内存导致 OOM）。
- `compileSdk 37.2 / minSdk 29 / targetSdk 37`，`jvmTarget 25` + Gradle toolchain 25（构建 JDK 25）。改这些是正式 PR，不是修构建的手段。

## 2. 模块

`app` 聚合一切。`feature:*` 只能依赖 `core:*` + `data:bilibili`。`core` / `data:bilibili` 不依赖 `feature` / `app`。
新增 `feature:xxx` 四件套：`settings.gradle.kts` 注册 + `feature/xxx/build.gradle.kts` + `app` 依赖 + 路由注册。

## 3. 架构

`ViewModel(@HiltViewModel) → Repository/Dao → Result(Success/Error) → StateFlow → Compose`。
加注入前先看 `AppDataModule / MediaModule / ServicePlayerModule` 有没有现成绑定。JSON 只用 kotlinx-serialization。

## 4. 导航（B 方案）

Tab（`MainTabsRoute`：首页/听单/历史/设置，带底栏）与全屏页（搜索/播放/详情，无底栏）分离。
路由唯一在 `Routes.kt`（全 `@Serializable`）；宿主唯一 `AppRootNavHost`（全进程唯一调用点位于 `MainTabsScaffold` 内容区）；`isMainTabDestination()` 控制底栏（`isMainTabRoute`/`mainTabRouteOf` 已废弃）；全设备统一 `MainTabsScaffold`（`NavigationSuiteScaffold`：Compact→底栏、Medium+→收起导航轨 80dp），`BottomNavWithCenterPlayer` 仅保留悬浮 `MiniPlayerOverlay`；壳层内容区统一下发横向+底部安全区（`systemBars ∪ displayCutout`），页面底部避让使用 `MiniPlayerClearance`（壳层按实测条高与 fontScale 动态下发）。旧 `AppNavHost(innerPadding)` 已废弃。导航形态按窗口尺寸类单点决策（`navigation/WindowLayout.kt` 的 `rememberMainNavigationSuiteType()`：Compact→底栏、Medium+→收起导航轨 80dp；只有 4 个一级目的地，不用 220dp 展开宽轨），不要在页面里再读尺寸类。Manifest 不锁方向（API 36+ 在 sw≥600dp 本就会忽略方向锁），横竖屏都走同一套自适应。

## 5. 播放 / 数据

- 唯一真相源 `PlayerManager.state: StateFlow<PlaybackState>`，UI 不碰 ExoPlayer。经 `PlaybackConnection（MediaController → 播放 Service）` 间接驱动，ExoPlayer 归 Service 所有。历史一条 = 一个播单（主键 `sourceType + sourceId`，BV 播单与收藏夹播单各一条）、约 10s 节流；冷启动只恢复、不自动播。
- `Track` 去重键 `bvid+cid`；`BV → List<Track>` 走 `ViewDto.toTracks()`。Room `exportSchema=false`；**单人测试期允许破坏性升级**（`fallbackToDestructiveMigration`，DB 版本升即清库），对外发版前再补手写 `Migration`。改动实体必须同步补索引（查询/排序用到的列）。DataStore（`PreferencesRepository`）新增键要读写成对、给默认、做钳制。字幕只走 `SubtitleParser + LyricState`。
- 网络出口统一 `BiliRepository`，`feature` 不直调 `BiliApi`（现存违例见 `docs/REVIEW_REPORT.md` D-01，F5 修）。已实现登录（扫码/短信/密码/极验/Cookie）。不打 buvid / wbi 日志。
- 高频状态（`progressUi` 这类 1Hz / `player.state` 这类 500ms）**只在真正消费的叶子 Composable 里订阅**；页面顶层与导航壳订阅会让整页/整树重组（F4a 已修 `PlayerScreen` 与平板壳，别再写回去）。

## 6. 界面 / 测试 / Git

- 主题只用 `TingBiliTheme(dynamicColor)`；自适应走 `NavigationSuiteScaffold` + 窗口尺寸类；`enableEdgeToEdge() + innerPadding` 必处理。**重排式自适应（R0–R5 已完成，详见 `docs/ADAPTIVE_REFLOW_PLAN.md` 与 `docs/design/UI_DESIGN_SYSTEM.md`）**：页面消费 `core/ui` 的 `LocalWindowLayout`（容器宽/矮窗/fontScale），按页纯策略函数（`resolvePanePolicy` 与各页 `*LayoutPolicy`）在 Single/CompactSplit/Split 间切换，共享容器 `AdaptiveSplitLayout`/`AdaptiveCardGrid`/`PaneHeader`，不用方向/设备判断；文本类双栏仅 `fontScale≤1.3` 且 pane≥320dp，2x 回退单列；播放/视频详情可始终双栏（2x 压缩/隐藏次要）。`centeredContentWidth()` 仅作单列最大行宽（640–840dp），不再是宽屏唯一方案。视觉 Token（颜色/字阶/圆角/间距）一律走 `TingBiliTokens`/`MaterialTheme.typography`，feature 禁新增硬编码色/字号/圆角（白名单例外见 UI_DESIGN_SYSTEM §2.4）。分页抄 `HomeViewModel` 模板（pageSize 20、`cachedIn` + `WhileSubscribed(5000)`）。
- 测试在各模块 `src/test`（`*Test`）；时间逻辑用虚拟时间。跑受影响的层，不必每次全量。
- 提交前门禁三件套：`./gradlew assembleDebug lintDebug testDebugUnitTest --continue`；**lint 必须 0 条**（已从 105 条清零，新增告警就是回归）。Robolectric 模块统一 `src/test/resources/robolectric.properties` 钉 `sdk=36`。

### 单元测试的三个坑（症状是「卡死」而不是失败，很难查；死锁和 100% CPU 空转都遇到过）
1. `PlayerManager.play()` 会启动 `while(true){delay()}` 的历史节流与进度轮询，而 `runTest` 收尾自己会调一次 `advanceUntilIdle`，这些无限任务会让它永不返回。**凡触发过播放的测试，必须在 `finally` 里 `player.release()`** —— `@After` 太晚（它在 `runTest` 收尾之后才执行）。断言写在 `release()` 之前时，一旦断言失败就会跳过清理，「失败」就被伪装成「卡死」。
2. 测试里建 DataStore 要显式传 `scope = CoroutineScope(SupervisorJob() + 测试 dispatcher)`。用 `Dispatchers.Unconfined` 或默认 scope 时，读写发生在别的线程、不受虚拟时间控制：`runCurrent()` 等不到它，而节流任务在它上面阻塞时还会和测试线程**互等成死锁**（`SimpleActor.offer` 等待，线程转储里是 WAITING 且 CPU 为 0）。
3. `assertEquals(12345, fakePlayer.seekToPos)` 在 `seekToPos: Long?` 上只能匹配 `assertEquals(Object, Object)`，实际比较 `Integer` 与 `Long`，永远不等。Long 断言必须写 `12345L`；判空用 `assertNull`。
- **真机验证只看控件树，不靠截图**：`adb shell uiautomator dump /sdcard/ui.xml` + `adb exec-out cat /sdcard/ui.xml` 拿到 class/text/clickable/bounds，用 bounds 中心 `adb shell input tap x y` 操作，改完再 dump 校验文本与结构。截图仅用于给用户看最终视觉效果，不作为“验证通过”的依据，也不用来反推坐标。
- 单人开发，**直接提交 `master`**：不走分支、不开 PR，一次改动一个提交。提交信息 `feat/fix/docs/test/refactor/chore(范围): 简述`。提交前：门禁绿 + 相关单测绿 + `git status` 干净。大重构在 `docs/` 下留设计说明（历史 superpowers 目录已删除，不再新增）。
## 7. 真机验证（强制门，2026-10-24 起）

- UI / 文案 / 交互类改动，能装机验证的一律装机验证后再汇报完成，不拿"我检查过代码"代替。
- 流程：`./gradlew :app:assembleDebug` 打 fresh 包 → `adb install -r`（多设备必须加 `-s` 指定）→ `am start` 进应用 → `uiautomator dump` + `pull` 到本地逐屏核对文本与结构 → 过程文件（`ui_*.xml`）验完即删，保持 `git status` 干净。
- 弹窗/确认框点到出现即可；破坏性操作（清空缓存、退出登录、删歌单）点取消收场，不真执行。
- 难触发态（如播放器无在播空态）：先走正常路径验主分支；分支态以构建 + 逐行复核为准，并如实告知用户哪块没覆盖到，不报喜不报忧。

## 8. 签名与覆盖安装（2026-12-23 起）

- **本机 debug/perfDebug 用官方签名、无密钥回退 debug 签名**：`app/build.gradle.kts` 的 `hasReleaseKeystore`（`keystore.properties` 指向的 `app/release.keystore` 存在）为真时两者都用 release 签名，与 GitHub 发布包同一证书（SHA-256 `8540b272…d2584`，指纹可用 `apksigner verify --print-certs` 在已发布 APK 上核对），覆盖安装保留数据；CI 与无密钥电脑自动回退入库的 `debug.keystore`，行为不变。release 密钥仍只存本地 `keystore.properties` + GitHub Secrets，严禁入库或外发；本地 `app/release.keystore` 是唯一副本，须另行备份到密码管理器（GitHub Secrets 里的明文不可取回、无法迁移私钥，只能在 CI 里用它出包）。
- **覆盖官方包须带足 versionCode**：同签名也拒绝降级。本地默认 `versionCode=1`，官方包为 CI `run_number` 单调递增（v0.6.4 = 36），盖装前构建须传 `APP_VERSION_CODE >= 已装版本`（相等即可覆盖）。实测 Android 16 平板上 `adb install -d` / `android run --install-options=-d` 对官方非 debuggable 包的降级**不放行**，别绕这个弯；装回官方包同理（官方 vc < 本地测试包 vc 时只能卸载重装，或本地出同签名高 vc 包）。
- **本地 debug 包 = 官方签名 + debuggable，不得外发**：自动检查更新跳过、Room 删库 fallback 放行等都按 `FLAG_DEBUGGABLE` 分流（见根 `AGENTS.md` 规则节），误发等于官方签名带开发行为。正式发布仍只走 `release.yml` 的 tag 流程，包名与文件名不变。
