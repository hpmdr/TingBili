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

## 3. 高通 vs 联发科差异（2026-11-28 真机实测 + 真实 Hi-Res 内容验证）

判据：`dumpsys media.player` 的 `vendor` / `software-only` / `hw-accelerated` / `rank`，
交叉核对 `/vendor/etc/media_codecs_c2*.xml`，**并用真实内容实播确认实际选中的 componentName**。

### 3.1 解码器清单（静态能力）

| 维度 | 高通 Snapdragon（SM8735） | 联发科 Dimensity（MT6897） |
|---|---|---|
| 音频解码器总数 | 27（厂商项 10） | 18（厂商项 4） |
| **AAC** | `c2.qti.aac.hw.decoder`（vendor=1, rank=**256**）+ 平台软解（rank=8） | **仅** `c2.android.aac.decoder`（vendor=0, software-only=1, rank=8） |
| **FLAC** | `c2.qti.flac.sw.decoder`（vendor=1, rank=256，名字带 `sw`） | `c2.android.flac.decoder`（唯一选项） |
| 厂商音频解码器覆盖 | AAC / ALAC / AMR-WB+ / APE / WMA / FLAC | **仅 MP3 / ALAC / ADPCM×2** |
| 杜比 AC3/EAC3/EAC3-JOC | `c2.dolby.*` | `c2.dolby.*`（同款，Dolby 提供） |

### 3.2 实播验证（三种真实内容，高通 SM8735 侧）

用用户提供的两个明确支持的 BV 实录：

| 内容 | 实际格式（播放信息页） | 实际选中解码器 | DSP offload |
|---|---|---|---|
| BV1CM1pzNEUs（Hi-Res） | `audio/flac` **2435 kbps** | `c2.qti.flac.sw.decoder`（UI 标「硬解」） | **回落，未接管** |
| BV1kX4y197P4（杜比全景声） | `audio/eac3` **1024 kbps / 6ch / 48kHz** | `c2.dolby.eac3.decoder.eac3`（UI 标「硬解」） | **回落，未接管** |
| 普通曲目（B 站 AAC） | `audio/mp4a-latm` **165 kbps / 44.1kHz** | 无 CPU 解码器日志（DSP 直解） | **生效** `sleepingForOffload=true` |

联发科 MT6897 侧：同一 Hi-Res BV 因该机档位只到 192K，实际拿到 AAC，
解码器 `c2.android.aac.decoder`，offload 从未接管。

### 3.3 由此得到的三条硬结论

1. **联发科播本站音频一定是软解**：B 站只用 AAC / FLAC / 杜比，而 MTK 这三个格式都没有
   自家解码器（AAC、FLAC 只有 `c2.android.*`；杜比用 Dolby 提供的 `c2.dolby.*`，
   两家同款）。它那 4 个厂商解码器（MP3/ALAC/ADPCM×2）对本站内容用不上。
2. **高通上 offload 只覆盖 AAC 这类可压缩直通的格式**。Hi-Res FLAC 与杜比 EAC3 虽然都被
   MediaCodec 厂商解码器接手（UI 显示「硬解」），但 **offload 一律不接管**。
3. 因此「Hi-Res / 杜比 更省电」是错的：它们走 MediaCodec 解码路径，功耗高于
   「普通 AAC + DSP offload」。**省电最优解是 1.0x 播 AAC 档位**，不是拉满音质。

> **测量陷阱（重要）**：
> - `hw-accelerated=1` 只代表「厂商实现」，**不等于真跑在硬件上**。MTK 的 `c2.mtk.mp3.decoder`
>   在 xml 里没有该声明，值是 Codec2 由 `software-only=0` 自动推导的。
> - 播放页的「Hi-Res」是**偏好档位标签**，不等于实际生效格式；且**能不能拿到 Hi-Res 取决于
>   账号会员与服务端返回**，同一 BV 在不同登录态下档位列表都不同（实测：一台有 Hi-Res 档，
>   另一台只有 192K/132K/64K）。判断实际格式只能看播放信息页的 `封装/编码` + `码率`。

> **实测底稿**：Redmi 25053RT47C（SM8735/Android 17）与 Redmi K70E（MT6897/Android 16）。
> 全量清单：高通 27 个音频解码器（厂商 10），联发科 18 个（厂商 4）。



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
