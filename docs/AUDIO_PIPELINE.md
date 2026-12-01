# TingBili 音频管线设计（DSP offload / 硬解 / 软解三级策略）

> 面向技术审核的纸面材料。实现映射见 §5；行为变更必须同步更新本文。
> 官方口径以 Android Developers（Media3 参考 + 电池/选轨指南）为准；
> SoC 差异 AOSP 未统一暴露，一律运行时探测，不写死厂商分支。

## 1. 背景与目标

- TingBili 是纯音频、锁屏/后台长播应用。官方明确指出：短音频或亮屏播放时音频省电可忽略，
  长播放 + 灭屏才值得做功耗优化。本应用正好落在高收益区。
- 目标 Already：按“为用户省资源”排序解码路径，不兼容时智能降级、不断播，CPU 软解永远兜底。

## 2. 三级路径（官方语义）

### L0 — DSP Audio Offload（功耗最低）

- 意愿三档：`AUDIO_OFFLOAD_MODE_DISABLED`（不考虑 offload 做选轨）、
  `ENABLED`（所选轨道与 renderer 兼容就启用）、`REQUIRED`（组不出兼容组合就无轨可选=无声）。
  本应用只用 `ENABLED`，禁用 `REQUIRED`（省电不能以无声为代价）。
- 两个约束的官方语义：`isGaplessSupportRequired=true` 时，只有设备支持 offload 下无缝
  或当前音频本来就不是 gapless 才启用；`isSpeedChangeSupportRequired=true` 时，
  只有设备支持 offload 下变速才启用。本应用配 `gapless=true / speedChange=false`：
  章节衔接不断、变速时自动回落不断播。
  > **注意 `speedChange=false` 的含义（2026-11-28 修正）**：它只是「不支持变速也照开 offload」的
  > 选轨约束，**不代表不支持变速**，也不会因此开启变速。真要变速时 Media3 仍会把请求下发给
  > AudioTrack（`AudioTrackAudioOutputProvider` 的 offload 分支强制 `usePlaybackParameters=true`），
  > 成不成取决于厂商 HAL。详见 §10。
- 下发位置是 `TrackSelectionParameters.AudioOffloadPreferences`，播放前必须下发；
  是否真正生效取决于 renderer + 所选轨道组合，`AudioOffloadListener.onOffloadedPlayback /
  onSleepingForOffload` 是唯一可信的“真进 DSP”信号（本应用已打点到
  `AudioPipelineMonitor`，logcat 搜 `TingBiliAudio`）。

### L1 — 硬件 MediaCodec（功耗居中）

- 从 Android 10 起用 `MediaCodecInfo.isHardwareAccelerated / isSoftwareOnly / isVendor`
  区分加速/纯软/vendor 属性；本应用选择器只按这三个标志排序，不写死厂商字符串。
- 高通（`OMX.qcom.*` / `c2.qti.*`）、联发科（`OMX.MTK.*` / `c2.mtk.*`）各有 vendor
  解码器，`OMX.google.*` / `c2.android.*` 为平台软解。厂商前缀只做日志定位，
  不做分支依据（两家都出过真实初始化/解码失败个案）。

### L2 — CPU 软解 + 扩展解码器（兼容性兜底，功耗最高）

- `DefaultRenderersFactory.setEnableDecoderFallback(true)`：解码器初始化失败时向低
  优先级解码器回落。本应用选择器“硬解在前、软解在后”的列表顺序依赖该机制，必须显式开启并锁单测。
- FFmpeg 扩展解码器（`EXTENSION_RENDERER_MODE_ON`=core 优先，`PREFER`=extension 优先）
  目前不引入：B 站音频（AAC/MP3 渐进式）平台自带解码器，引入 SO 包的体积与合规成本不划算。
  将来若出现平台缺失格式再评估，且只用 `ON`。

### 明确不做

- Tunneling：官方限定为“部分 TV 上的高分辨率视频”路径，纯音频应用不碰。
- `REQUIRED` offload：阉割机上会无声，禁用。

## 3. 平台差异：一律运行时探测，不预设 SoC

> **原则**：不在代码或决策逻辑里写死任何 SoC / 机型的能力结论。
> 用户换一台手机，结论可能完全不同；一律用 `OffloadProbe` 在运行时实测，
> 具体机型/格式的结论都以「本机实测结果」为准。
>
> **例外（2026-12-01）**：播放信息弹窗底部的科普段固定为一段跨机型背景知识：
> DSP 卸载比硬解省电、硬解比 CPU 软解省电；真机实测高通旗舰 SoC 一般同时支持
> DSP 卸载与音频硬解，联发科 SoC 一般只走软解。它是一般性经验说明，不用于判断
> 本机能力、也不参与任何选轨决策，本机实际能力仍以运行时探测（§3.1）为准。

### 3.1 能力判据：真建 offload AudioTrack

`AudioManager.isOffloadedPlaybackSupported()` / `getPlaybackOffloadSupport()` 都是
**声明层**查询，实测会与真实建流结果不一致（见过声明 false 但建流成功，也见过反之），
不能作判据。

正确的判据是照 Media3 的做法**真建一条 offload 模式的 AudioTrack**：

```kotlin
AudioTrack.Builder()
    .setAudioAttributes(mediaAttrs)
    .setAudioFormat(format)          // 目标编码 + 采样率
    .setTransferMode(MODE_STREAM)
    .setOffloadedPlayback(true)      // API 29+
    .build()
// 抛 UnsupportedOperationException -> 该格式不支持 offload
// 建成功且 isOffloadedPlayback == true -> 支持
```

实现见 `core/media/.../OffloadProbe.kt`：播放服务启动时在后台线程探测一次并缓存
（设备能力恒定），结果同时打到 logcat（搜 `TingBiliAudio`，前缀 `offload.detect`）。

### 3.2 探测的格式清单

覆盖本站实际会遇到的音频类型：

| 标签 | 编码 | 来源 |
|---|---|---|
| AAC 44.1kHz / 48kHz | `ENCODING_AAC_LC` | 普通档位（64K/132K/192K） |
| HE-AAC | `ENCODING_AAC_HE_V1` | 部分低码率档 |
| FLAC | `0x08000000`（@hide 常量） | Hi-Res 无损 |
| 杜比 EAC3 | `ENCODING_E_AC3` | 杜比全景声 |
| MP3 | `ENCODING_MP3` | 兜底/本地文件 |

### 3.3 结果的两种用途

1. **界面如实展示**：播放信息页显示「本机 DSP 卸载实测：支持 X、Y；不支持 Z」，
   设置页在「开关开了但没接管」时按本机能力给出对应原因
   （全部不支持 -> 说明是本机硬件/系统限制；部分支持 -> 提示可能是音效链拦住）。
2. **不做硬编码分支**：代码里没有任何按 SoC 厂牌/型号分叉的判断，
   一切以 `OffloadProbe.capability` 的实测值为准。

### 3.4 注意事项

- 探测要**真建 AudioTrack**，必须在后台线程执行，不要卡播放服务启动。
- 某些格式（如压缩编码）`getMinBufferSize` 会返回负值，必须兜底；
  且整个建流过程要 catch 全部 Throwable —— 探测失败只能返回「不支持」，
  绝不能让播放链路崩溃。
- `onSleepingForOffload=true` 只表示 AudioTrack 建成了 offload 模式，**不等于**
  HAL 真的在做压缩直通；最终是否省电以实测耗电/underrun 为准。

## 4. 优先级状态机（审核口径）

```
L0 DSP offload（ENABLED + gapless要求开 + 变速要求关）
 │  任一不满足 → 静默降 L1（不断播）
 ├─ 用户关 offload 开关
 ├─ 倍速 != 1.0（offload 开启时直接提示不支持倍速，见 §6）
 ├─ 蓝牙 A2DP 输出 / 有 AudioEffect / DRM / 非白名单格式
 └─ onOffloadedPlayback=false（renderer 明确没走 DSP）
L1 硬件 MediaCodec（vendor HW 优先，audio/ 限域）
 │  初始化失败 → 按序自动试下一个（decoderFallback=true）
 └─ 本机无 HW（列表全软解）→ 原样返回，天然就是 L2
L2 CPU 软解（OMX.google.* / c2.android.*）
    永远有声：这是兜底，不再降级；失败则走 Result.Error/UiState，不抛堆栈到界面
```

承诺口径：只承诺“相对排序 + 自动降级”，不承诺具体省电百分比
（官方自己也说因硬件/系统/内容而异，只作指导）。

## 5. 本仓库实现映射

| 决策 | 落点 |
|---|---|
| 音频限域硬解重排（HW > 未知 > SW，同组保系统原序） | `core/media/.../PreferHardwareAudioDecoderSelector.kt` |
| 开关实时镜像（硬解下一首生效；offload 由 Service 实时下发，下一首生效） | core/media/.../AudioPipelinePolicy.kt（镜像收集）+ PlayerManager.kt（facade 转发）+ TingBiliPlaybackService.kt |
| offload 意愿（ENABLED/gapless 开/变速关）+ decoderFallback 显式开 | `core/media/.../ServicePlayerModule.kt` |
| 真进 DSP / 真实解码器名 / 音频格式打点 | `TingBiliPlaybackService` → `AudioPipelineMonitor` |
| 两开关默认开（§6 决策 1；开关住播放与音频设置） | `PreferencesRepository`（缺省 `true`）+ `feature/mine/.../SettingsScreen.kt` / `SettingsViewModel.kt` |
| 音质偏好/面板/qn 下发/rank 精选（详见 AUDIO_QUALITY.md） | `data/bilibili/.../AudioQuality.kt` + `BiliRepository.getPlayUrl/getAudioOptions` + `PlayerManager.refreshCurrentUrl` + `feature/player/.../PlayerViewModel+PlayerScreen` |
| offload 下的倍速（实测回读判定，§10） | AudioPipelinePolicy.requestSpeed / awaitAppliedSpeed + PlayerManager.setSpeed + PlayerHandle.currentPlaybackSpeed |
| 播放页右上 ⋮ → 播放信息（解码器/方式/码率/采样率/声道/offload 态） | `feature/player/.../PlayerScreen.kt` + `PlayerViewModel.pipelineInfo` |
| 其他设置 → 本机音频解码器独立页（`AudioDecodersRoute`） | `core/media/.../AudioDecoderInspector.kt` + `feature/mine/.../AudioDecodersScreen.kt` / `AudioDecodersViewModel.kt` |

## 6. 已拍板的产品决策（2026-10-24）

1. `优先硬件解码` 与 `DSP 音频卸载` 默认开。
2. Offload 运行时生效（Service 侧监听开关 + 下一首生效），不再要求重启 App。
3. 先落本文档再动手。
4. ~~倍速不是刚需：offload 开启时倍速入口直接提示"DSP 省电开启时不支持倍速"，保持 1.0x。~~
   **已被 §10 取代（2026-11-28）**：改为运行时实测，支持 offload 变速的机型正常变速。
5. 播放页右上 ⋮ 增加“播放信息”。
6. 其他设置增加“本机音频解码器”实测列表。

## 7. 验证矩阵（审核演示用）

| 场景 | 预期 | 取证 |
|---|---|---|
| 骁龙 8 系 + 有线/扬声器 + 1.0x + offload 开 | `audioDecoder=c2.qti.*`（或 `OMX.qcom.audio.*`），`sleepingForOffload=true` | `adb logcat -s TingBiliAudio` + 播放信息页 |
| 天玑 9xxx 同条件 | `c2.mtk.*`；低端 MTK 允许回落 HW/SW | 同上 |
| offload 开 + 点倍速（本机 DSP 支持变速） | 正常变速，UI 与实际一致，保持 offload | 试听 + 播放信息页 |
| offload 开 + 点倍速（本机 DSP 不支持变速） | Toast「本机 DSP 播放不支持调速」，保持 1.0x | 录屏 |
| 任一机型 1.5x（offload 关） | 正常变速，不要求休眠 | 日志 `audioDecoder=...` 不中断 |
| 蓝牙耳机 | 不要求休眠，只要求不断播、无声道异常 | 试听记录 |
| 破坏测试：HW 初始化失败 / 无 HW 机型 / 关 offload / 来电打断 | 每次都有声 | `DecoderFallbackTest` 单测 + 真机记录 |

## 8. 参考

- `https://developer.android.com/reference/androidx/media3/common/TrackSelectionParameters.AudioOffloadPreferences`
- `https://developer.android.com/media/media3/exoplayer/battery-consumption`
- `https://developer.android.com/media/media3/exoplayer/track-selection`
- `https://developer.android.com/reference/androidx/media3/exoplayer/DefaultRenderersFactory`
- `https://developer.android.com/reference/android/media/MediaCodecInfo`

## 9. 真机实测记录（2026-10-24，重构后回归）

> **⚠ 本节结论的判据已过时**：下表用 `sleepingForOffload=true` 判定「真进 DSP」，
> 但该信号只表示 AudioTrack 建成了 offload 模式，不代表 HAL 真在做压缩直通。
> 现以 §3 的 `OffloadProbe`（真建 offload AudioTrack + 观察构建结果）为准，
> 并据此在界面上展示本机实测能力。本节保留作历史记录，具体的 SoC 结论不再作为依据。

包：app-debug.apk（5948080 之后）；两台红米测试机，同一 B 站 AAC 内容（mp4a.40.2 / 64kbps / 44.1kHz / 双声道）。

| 机型 | SoC | 解码器（播放信息页） | DSP 卸载 | 结论 |
|---|---|---|---|---|
| Redmi 25053RT47C | 骁龙 SM8735（Android 16） | 未初始化（DSP 接管后无 CPU 侧解码器） | 生效中（DSP 接管），sleepingForOffload=true | L0 真进 DSP，符合预期 |
| Redmi K70E 2311DRK48C | 天玑 8300（Android 16） | c2.android.aac.decoder（软解） | 已开启但未接管 | L0 静默降 L2，不断播，符合预期 |

天玑依据：本机音频解码器页共 34 项，有 MTK 硬解（MP3/ALAC/ADPCM/Dolby），唯独无 AAC 硬解。AAC 只有 c2.android.aac.decoder 可选，选软解是正确结果，不是选择器 bug，这正是第 3 节运行时探测的实证。
回归项（两台机）：倍速互斥提示并保持 1.0x / 睡眠定时倒计时 / 杀进程恢复（暂停态）/ 跨页进度同步 / 我的页累计收听分钟数，均正常；logcat 无崩溃、无 PlaybackException。
蓝牙 A2DP（两台机均接蓝牙音箱，dumpsys audio 确认 Devices: bt_a2dp）：骁龙仍 sleepingForOffload=true（高通 BT offload），天玑保持软解 c2.android.aac.decoder；两台 media_session 均为 PLAYING、无 error、进度推进，不断播。
待补：HE-AAC/MP3 硬解路径（需对应格式内容源）。

## 10. DSP offload 下能否变速（2026-11-28 调研 + 实现修正）

### 10.1 结论

**框架支持，机型相关，且失败是静默的。** 原来"offload 生效就拒绝倍速"的做法过于保守，
会误伤支持 offload 变速的机型；改为**运行时实测**：

- 用户点倍速 → 照常下发 → 短暂等待后**回读播放器的实际生效速度**；
- 回读与目标一致 → 放行（省电与变速兼得），`AudioPipelineMonitor.offloadSpeedSupported = 1`；
- 对不上 → 回 1.0x，`offloadSpeedSupported = 0`，UI 提示「本机 DSP 播放不支持调速」。

### 10.2 源码依据（Media3 1.11.1 / AOSP main）

| 环节 | 事实 |
|---|---|
| `AudioTrackAudioOutputProvider` | offload 分支里 `usePlaybackParameters = true`，注释写明 *"Offload requires AudioTrack playback parameters to apply speed changes quickly"* → **offload 下变速走 AudioTrack 快路径，不是 Sonic** |
| `AudioTrack.cpp` `setPlaybackRate` | `isOffloadedOrDirect_l()` 为真时把请求转给 `setPlaybackRateParameters`，**成功才更新内部状态** |
| `Tracks.cpp` `Track::setPlaybackRateParameters` | 只在 `isOffloadedOrDirect()` 时向 HAL stream 转发；HAL 返回 `EX_UNSUPPORTED_OPERATION` 即失败 |
| `DefaultAudioOffloadSupportProvider` | 判断"支持 offload 变速"读的是 HAL 参数 `AudioManager.getParameters("offloadVariableRateSupported")`，必须恰好 `=1` |
| `DefaultAudioSink.setAudioOutputPlaybackParameters` | 下发后执行 `playbackParameters = audioOutput.getPlaybackParameters()`，**用回读值覆盖**——这是本次判据的基础 |
| `DefaultMediaClock` | `setPlaybackParameters` 会 `playbackParameters = rendererClock.getPlaybackParameters()`，速度差异再回调 listener 上报给 App |

因此 `PlayerHandle.currentPlaybackSpeed`（= `mediaController.playbackParameters.speed`）
拿到的是 **AudioTrack 实际生效速度**，HAL 拒绝时仍为 1.0x，可以可靠区分"真变速"与"被丢弃"。

### 10.3 为什么以前观感是"不支持"

1. 代码主动拒绝（旧 `BlockedByOffload`），根本没试；
2. 即使试了，HAL 拒绝时 Media3 在 `AudioTrackAudioOutput.setPlaybackParameters` 里只 `Log.w` 吞掉
   `IllegalArgumentException`，**不回落 PCM**，表现为"UI 显示 2.0x、声音还是原速"，且无任何提示；
3. `offloadVariableRateSupported` 是可选 HAL 参数，厂商不做就恒为不支持，
   社区（Media3 #1110 / #2038 / #1101、just_audio #1526）报告的机型差异正是这个原因。

### 10.4 已知限制

- 回读验证需要 ~120ms，倍速点击后 UI 可能有极短延迟才落定（可接受，避免误判）。
- 蓝牙 A2DP + offload 变速行为更不确定，同样走实测路径，失败即提示。
- 判定为"不支持"后会记住（`offloadSpeedSupported = 0`），避免每次点击都去试；
  设备能力不随切歌变化，仅在进程重启后重新探测。
