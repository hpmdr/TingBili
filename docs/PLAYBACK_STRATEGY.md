# 音频播放策略全流程（能力探测 → 选路 → 倍速）

> 本文描述 TingBili 从进程启动到出声的完整音频决策链，以及倍速与 offload 的关系。
> **核心原则：一切平台能力都运行时探测，禁止在代码/文案/文档里按 SoC 厂牌或型号分叉。**
> 换任何一台机器，结论都由本机实测得出。

## 1. 全景时序

```
① 进程启动  TingBiliApp.onCreate
     ├─ prefs.prime()                       IO 线程预热两个构造期常量（音频缓存上限、offload 开关）
     └─ OffloadProbe.loadCached + detectAndPersist  ★ 先读缓存(立即可用) → 按环境指纹决定是否重探 → 写盘

② 播放服务创建  TingBiliPlaybackService.onCreate
     ├─ Hilt 注入 Player → ServicePlayerModule.providePlaybackPlayer()
     │    ├─ prefs.audioOffloadNow()        读开关意愿（镜像优先，有界兜底）
     │    ├─ 读 OffloadProbe 结果            ★ 探测结果作为播放策略输入（不再只是展示）
     │    ├─ 组 AudioOffloadPreferences      按能力决定下发什么
     │    └─ DefaultRenderersFactory
     │         ├─ PreferHardwareAudioDecoderSelector   硬解优先重排（失败自动回落软解）
     │         └─ setEnableDecoderFallback(true)
     ├─ applyOffloadLive()                  监听开关变化，实时重下发（下一首生效）
     └─ addAudioOffloadListener             写 AudioPipelineMonitor（解码器名/offload 状态/underrun）

③ 定义音轨  PlayUrlPipeline + AudioUrlResolver
     ├─ 按偏好 qn/audioId 选档（rank 降级语义）
     ├─ 解析 CDN 直链（惰性，一次播放解析一次）
     └─ AudioBitrateRegistry.put(码率, 实际档位)   供播放信息页展示

④ 开始播放  ExoPlayer prepare → renderer 建解码路径
     选轨：DefaultTrackSelector 依 AudioOffloadPreferences 判断这轨能否 offload
     建流：AudioSink 依判定结果选 PCM 混音 / 压缩直通
     回调：onAudioDecoderInitialized（有 CPU 解码器）/ onSleepingForOffload / onOffloadedPlayback

⑤ 倍速请求  PlayerViewModel.cycleSpeed → PlayerManager.setSpeed → AudioPipelinePolicy.requestSpeed
```

## 2. 能力探测（OffloadProbe）

### 2.1 为什么必须实测

`AudioManager.isOffloadedPlaybackSupported()` 和 `getPlaybackOffloadSupport()` 都是
**声明层**查询，实测会与真实建流结果不一致（见过声明 false 但建流成功，也见过反之）。
`onSleepingForOffload=true` 也只表示 AudioTrack 建成了 offload 模式，**不等于** HAL 真在压缩直通。

### 2.2 判据：真建 offload AudioTrack

照 Media3 的做法直接用 offload 模式构造 AudioTrack（`core/media/.../OffloadProbe.kt`）：

```kotlin
AudioTrack.Builder()
    .setAudioAttributes(mediaAttrs)
    .setAudioFormat(format)          // 目标编码 + 采样率 + 立体声
    .setTransferMode(MODE_STREAM)
    .setOffloadedPlayback(true)      // API 29+
    .build()
// 抛 UnsupportedOperationException → 该格式不支持 offload
// 建成功且 isOffloadedPlayback == true → 支持
```

### 2.3 生命周期：持久化 + 后台校验

能力**不是**每次启动都重探。启动流程分两步（都在 Application 的 IO 线程）：

```
① loadCached()        读上次结果 → 立即 publish 给 capability
                      播放策略随即可用，不必等探测完成
② detectAndPersist()  算环境指纹 → 与上次比对
                      ├─ 指纹一致 → skip（省掉建 6 个 AudioTrack）
                      └─ 指纹不同 → 重探 + 写盘，结果变化时推给 capability
```

**为什么要重探而不是一次写死**：offload 可用性会随环境变化——用户开关系统音效
（杜比/MiSound）会改变 HAL 是否允许压缩直通。只持久化不校验，会出现
「用户关了音效却因为缓存显示不支持而永远用不上 offload」。

**环境指纹**（`OffloadProbe.fingerprint`）当前包含：

- `Build.VERSION.SDK_INT`：OTA 升级后能力可能变化
- `AudioManager.getParameters("offloadVariableRateSupported")`：HAL 的变速能力
- `AudioManager.getParameters("audioeffect_enabled")`：系统音效是否启用

指纹变化即缓存作废。

**存储位置**：`PreferencesRepository` 的 `audio_offload_caps`（JSON）+ `audio_offload_caps_fingerprint`。
解析失败视为无缓存，退化为重探。

**有界等待**：播放服务侧通过 `awaitCapability()` 读结果，最多等 120ms（读盘通常几毫秒）。
等不到按「未探测」处理——`ENABLED` 是尽力而为语义，回落代价远小于无限等。

### 2.4 探测清单

覆盖本站实际会遇到的格式：

| 标签 | 编码常量 | 对应内容 |
|---|---|---|
| AAC 44.1kHz / 48kHz | `ENCODING_AAC_LC` | 普通档位（64K/132K/192K） |
| HE-AAC | `ENCODING_AAC_HE_V1` | 部分低码率档 |
| FLAC | `0x08000000`（@hide） | Hi-Res 无损 |
| 杜比 EAC3 | `ENCODING_E_AC3` | 杜比全景声 |
| MP3 | `ENCODING_MP3` | 兜底/本地文件 |

### 2.5 结果形态与约束

- 结果是 `Map<String, Boolean>`（标签 → 是否支持），缓存在 `OffloadProbe.capability`
- **探测一次即可**：设备能力恒定，不随歌曲/切歌变化
- 必须在**后台线程**执行（要真建多个 AudioTrack）——挂在 `TingBiliApp.onCreate`，
  不阻塞播放服务启动
- 压缩编码的 `getMinBufferSize` 可能返回负值，需兜底；整个建流过程 catch 全部 Throwable
  ——探测失败只返回「不支持」，绝不能让播放链路崩溃
- 日志：logcat 搜 `TingBiliAudio`，前缀 `offload.detect`

## 3. 播放策略如何用探测结果

### 3.1 启动时机

探测放在 `TingBiliApp.onCreate`（早于任何播放），播放服务创建时直接读缓存结果。
这样避免「服务创建完才去探测、策略却已经按未探测路径走了」的时序错位。

### 3.2 按能力分档下发

| 本机能力 | 下发策略 | 说明 |
|---|---|---|
| 所有格式都不支持 | 不下发 offload 请求（用 `DEFAULT`） | 省掉每首歌都尝试一遍再回落，也避免无效的 sleeping 回调误导状态判断 |
| 至少一种格式支持 | `AUDIO_OFFLOAD_MODE_ENABLED` | 让 Media3 按轨判断，能走就走 |
| 用户关掉开关 | `DEFAULT` | 意愿优先，不因能力强弱改变 |

**探测未完成时**（极少数：用户开机秒播）：保守按「支持」下发 `ENABLED`。
理由：`ENABLED` 是尽力而为语义，不支持时 Media3 会自然回落，不会断播；
比反过来（能力支持却不下发）代价小得多。

### 3.3 gapless 与变速的参数取值

- `setIsGaplessSupportRequired(true)`：章节衔接不断音，保持不变。
- `setIsSpeedChangeSupportRequired(false)`：**继续保持 false**。
  理由：这个参数是「不支持变速就别开 offload」的选轨约束。
  我们希望在变速时自动回落、不断播，而不是因为变速能力缺失就放弃省电。

## 4. 倍速策略

### 4.1 决策优先级

```
倍速请求（钳 0.5x~3.0x）
  │
  ├─ ① offload 未生效（软解路径） → 直接应用，无需回读
  │
  ├─ ② offload 生效 + 本机已知不支持变速 → 拒绝（内存态回 1.0x，**不写盘**）
  │
  ├─ ③ offload 生效 + 本机已知支持变速  → 直接应用
  │
  └─ ④ offload 生效 + 变速能力未知     → 真发一次 + 轮询回读实际生效速度
       ├─ 回读收敛到目标 → 记为支持，放行
       └─ 超时未收敛     → 记为不支持，内存态回真实速度（**不写盘**），提示用户
```

### 4.2 「offload 生效」的判定

结合两个来源，缺一不可：

1. 用户开关为开（意愿）
2. 本机确实有格式支持 offload（`OffloadProbe` 能力）**且**当前轨被 DSP 接管
   （`AudioPipelineMonitor` 的运行时回调）

单纯依赖 `sleepingForOffload` 是不准的（它不代表 HAL 真在直通），
单纯依赖静态能力也不准（当前格式可能恰好不支持）。两者取交集。

### 4.3 关键约束：不能改写用户偏好

**倍速不支持时只把内存态回退，绝不写 `prefs.speed`。**

理由：用户设了 1.5x 是全局偏好。若因为播到一首不支持的格式就把盘上的偏好改成 1.0x，
用户下次播放会莫名发现「我的倍速丢了」，且永远不会恢复。

正确行为：内存态回 1.0x 让 UI 与实际声音一致 → 播到支持变速的格式时按 `prefs.speed` 恢复。

### 4.4 用户提示

- 不支持：Toast「本机 DSP 播放不支持调速，可在设置里关闭 DSP 省电」
- 不往 `state.errorMessage` 写内联错误（播放页字幕上方区域用户注意不到）

## 5. 解码器选择（与 offload 是两条独立路径）

| 路径 | 机制 | 备注 |
|---|---|---|
| L0 DSP offload | 压缩码流直接给 DSP/ADSP | 走 AudioTrack offload 通道，**绕过 MediaCodec** |
| L1 硬件 MediaCodec | vendor 解码器（`c2.qti.*` / `c2.mtk.*` 等） | 「优先硬件解码」开关控制是否重排到前面 |
| L2 CPU 软解 | `c2.android.*` / `OMX.google.*` | 永远兜底，硬解失败自动回落 |

`PreferHardwareAudioDecoderSelector` 只做**重排**，不改变兜底顺序；
`setEnableDecoderFallback(true)` 负责初始化失败时按序试下一个。

**注意**：offload 与硬解是两条独立路径。走 offload 时不经 MediaCodec，
所以「解码器名」为空是正常的（不是 bug）。

## 6. 可观测性

| 位置 | 内容 |
|---|---|
| logcat `TingBiliAudio` | `offload.detect[*]` 能力探测 / `audioOffload pref=` 意愿 / `audioDecoder=` 实际解码器 / `sleepingForOffload=` / `offloadedPlayback=` / `audioUnderrun` / `realign(...)` |
| 播放信息页 | 封装编码、码率、采样率、声道、解码器、解码方式、DSP 卸载状态、倍速、**本机能力实测清单** |
| 设置页 | 开关开了但没接管时，按本机能力给出对应原因（全不支持 → 本机限制；部分支持 → 可能是音效链拦截） |

界面一律展示**本机实测值**，不写「某某平台如何」的通说。

## 7. 验证矩阵

| 场景 | 预期 |
|---|---|
| 本机全不支持 offload | 开关打开但不下发 offload 请求；播放信息页显示「所有常见格式都不支持」；倍速可用 |
| 本机支持部分格式 | 播支持的格式时 offload 生效、解码器名为空；播不支持的格式自动回落、有解码器名 |
| offload 生效 + 点倍速（支持） | 正常变速，UI 与实际一致 |
| offload 生效 + 点倍速（不支持） | Toast 提示，保持 1.0x，**且 `prefs.speed` 不被改写** |
| 关掉开关 | 立即回落到软件解码路径，倍速可用 |
| 硬解初始化失败 | 自动回落软解，不断播 |
| 探测过程异常 | 播放正常进行，能力显示为「不支持」，无崩溃 |
