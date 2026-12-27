# 性能实测报告（内存 / CPU / 帧率）

> 设备：2311DRK48C（HyperOS，480dpi）；包：**`app-perfDebug.apk`（R8 压缩 + 资源收缩，6.71MB）**；
> 方法：`adb top` / `dumpsys meminfo` / `dumpsys gfxinfo` / `dumpsys cpuinfo` / `dumpsys power` / `dumpsys alarm` / logcat，全部为连续采样（非单点）。
> 时间：2026-11-01 16:20–16:35。

## 1. 内存

| 场景 | TOTAL PSS | Java Heap | Native Heap | Graphics | AppContexts | Views |
|---|---|---|---|---|---|---|
| 冷启动空闲 12s | **119.9 MB** | 17.3 MB | 37.6 MB | 34.7 MB | 6 | 10 |
| 播放中 | 131.8 MB | 14.8 MB | 39.3 MB | 35.0 MB | 6 | 10 |
| 4 轮 tab 切换 | 143.6 MB | — | — | — | 9 | 13 |
| **16 轮 tab 切换** | 146.5 MB | 18.0 MB | 53.0 MB | 35.1 MB | **6** | **13** |
| 触发 `am send-trim-memory RUNNING_LOW` 后 | **129.1 MB** | — | — | — | 6 | 13 |

**结论：无内存泄漏。** 判据不是「PSS 涨了 26MB」，而是：

- 16 轮切换后 PSS 只比 4 轮多 3MB（趋平，不是线性增长）；
- `AppContexts` 回落到 6、`Views` 稳定 13（每轮不累积）；
- 系统回收后掉回 129MB —— 涨的部分是**可回收的图片/位图缓存**，不是泄漏对象；
- GC 频率正常：观察窗口内 3 次显式 GC，Java 堆峰值 33MB、70% 空闲。

## 2. CPU

| 场景 | `top` 采样（5 次） | 结论 |
|---|---|---|
| App 空闲（前台/后台） | 0.0 / 0.0 / 0.0 / 0.0 / 0.0 % | 无后台轮询、无定时器 |
| 播放中（前台） | 14.2 / 14.2 / 22.2 / 7.1 / 11.1 % | 均值 ≈ 13% |
| **播放中（后台/桌面）** | 7.1 / 14.2 / 14.8 / 18.5 / 14.8 % | **均值 ≈ 14%，持续** |
| 暂停后 | 0.0 ×5 | 暂停即停 CPU |

### 发现：音频 offload 在这台机器上**没生效**，所以播放要走软件解码

三条独立证据：

1. 解码器日志：`TingBiliAudio: audioDecoder=c2.android.aac.decoder` → **软件 AAC 解码**（offload 下不应出现 MediaCodec 解码器日志）；
2. 系统音频策略：`EFFECT_CMD_OFFLOAD offload=0`、`EffectModule: setOffloaded_l offloaded 0` → **HAL 拒绝 offload**；原因也打出来了：`isNonOffloadableEffectEnabled: non offloadable effect DAP ... enabled on session 0`；
3. `dumpsys audio`：`Current active effect: dolby` → 系统级杜比音效处于开启状态，而**带非 offload 效果时整条管线不能走 DSP**。

也就是说：应用侧 `audioOffload=true` 的意愿已经正确下发给 ExoPlayer（`TingBiliAudio: audioOffload pref=true`），是**系统音效挡住了 offload**，不是代码 bug。

**影响**：后台播放持续约 14% 单核 CPU（相当于整机 2~4% 功耗），小时级听歌会明显多耗电；关掉系统音效后 offload 才有机会接管。

> 这一条是「性能优化」与「音质偏好」的冲突：杜比音效本身要消耗 CPU，而它又禁止 offload。属于用户可感知但不该由应用单方面决定的事。

## 3. 帧率与启动

| 指标 | 实测 |
|---|---|
| 首页连扫 5 次 | 922 帧，**Janky 0（0.00%）**，50th 6ms / 90th 8ms / 95th 9ms |
| 冷启动 `am start -W`（perfDebug，3 次） | **289 / 313 / 335 ms** |

## 4. 后台行为

| 检查项 | 结果 |
|---|---|
| 唤醒锁 | `dumpsys power`：暂停后 `Wake Locks: size=0`；播放期只有 `ExoPlayer:WakeLockManager`（预期），**无泄漏** |
| 闹钟 / JobScheduler | 无本应用注册的定时任务（只有系统侧 `TopAppTimer` 记账） |
| 网络 | 空闲时 0% CPU，无轮询；Wi-Fi 收发集中在播放/首屏 |

## 5. 结论与建议

**健康项**：内存无泄漏、帧率 0 掉帧、冷启动 < 350ms、暂停即 0% CPU、无后台定时器、无唤醒锁泄漏。

**唯一异常项**：offload 被系统杜比音效阻断 → 后台播放 14% CPU。

可选改进（需产品决策）：

1. **设置页给一句提示**：检测 `AudioOffloadListener` 从未收到 `onOffloadedPlayback(true)` 时，在「音频卸载」开关下加一行「当前系统音效/杜比已开启，卸载无法生效，可在系统声音设置里关闭音效」。应用侧无法自动关闭系统音效。
2. 不做：为省电去强制关效果/换解码策略，会改变音质与兼容性，收益不抵风险。

## 6. 复现命令

```bash
# 内存
adb shell dumpsys meminfo cn.debubu.tingbili | Select-String 'TOTAL PSS|AppContexts|Views'
# CPU（连续采样，别只看一次）
1..5 | % { adb shell top -b -n 1 -o PID,%CPU,NAME | Select-String tingbili }
# 帧率
adb shell dumpsys gfxinfo cn.debubu.tingbili reset ; <滑动若干次> ; adb shell dumpsys gfxinfo cn.debubu.tingbili
# 冷启动
adb shell am force-stop cn.debubu.tingbili ; adb shell am start -W -n cn.debubu.tingbili/.MainActivity
# offload 证据
adb logcat | Select-String 'TingBiliAudio|EFFECT_CMD_OFFLOAD|setOffloaded'
adb shell dumpsys audio | Select-String 'active effect'
```

---

## 7. 扩展实测（2026-11-01 16:30–16:55，perfDebug 包）

### 7.1 页面级内存（R8 包，冷启动后逐页前进）

| 页面 | TOTAL PSS | Graphics | Views | 增量 |
|---|---|---|---|---|
| 首页（收藏 tab） | **121 MB** | 35 MB | 9 | — |
| 搜索页（空态） | 119 MB | 35 MB | 11 | −2（首页释放） |
| 搜索结果列表 | **125 MB** | 36 MB | 14 | +6 |
| **BV 详情页** | **171 MB** | **81 MB** | 12 | **+46（Graphics +45）** |
| UP 主页 | 172 MB | 83 MB | 12 | +1 |
| 返回首页后 | 200 MB | 109 MB | 12 | 继续持有 GPU 缓存 |
| 10 轮「详情→返回」 | **220 MB** | **105 MB** | 12 | 与 5 轮相同（**平台期**） |
| 退到后台（UI_HIDDEN） | **107 MB** | **18 MB** | 12 | 缓存全部可回收 |

**结论**：

- 内存增长集中在 **Graphics（GPU 缓冲/硬件位图）**，不是 Java/Native 堆；
- 5 轮与 10 轮往返数值相同（106MB vs 105MB）→ **是缓存填到上限，不是泄漏**；
- 退到后台 Graphics 立即从 105MB 掉到 18MB → 系统层面可回收，无泄漏风险；
- 详情页单页 +45MB 偏大：封面 + 相关推荐封面 + 163 分P 列表（lazy，只组合可见项）+ Compose 过渡层缓冲。低端 4GB 机器会更早触发回收，值得做「图片内存缓存上限」。

### 7.2 debug 包 vs R8 包（同一台机、同场景）

| 构建 | 冷启动首页 | 详情页 |
|---|---|---|
| debug（无 R8） | **225 MB** | 292 MB |
| perfDebug（R8 压缩） | **121 MB** | 171 MB |

> 结论：**内存结论只能看 R8 包**。debug 包 Java 堆/Compose 调试开销会放大 ~1.8 倍，之前用 debug 测出的 224MB 不能当成用户侧数据。

### 7.3 为什么 AAC 只有软解（已查实）

设备 `MediaCodecList` 实测（临时打点，已回滚）：

```
c2.mtk.mp3.decoder            | hw=true  | sw=false | vendor=true   (audio/mpeg)
OMX.MTK.AUDIO.DECODER.MP3     | hw=true  | sw=false | vendor=true   (audio/mpeg)
c2.android.aac.decoder        | hw=false | sw=true  | vendor=false  (audio/mp4a-latm)
OMX.google.aac.decoder        | hw=false | sw=true  | vendor=false  (audio/mp4a-latm)
```

vendor 编解码器清单（`/vendor/etc/media_codecs*.xml`）同样显示：MTK 只注册了 **mp3 / alac / wma / adpcm** 的 `c2.mtk.*` 解码器，**没有 AAC 的 MTK 解码器**。

**这不是小米漏适配某个符号，而是 Android 的省电模型决定的**：

- MediaCodec 里的「硬件解码器」主要服务于视频；音频的省电路径是 **audio offload**（把压缩码流直接交给 DSP/ADSP，CPU 不参与解码）；
- 厂商通常只为少数格式注册音频硬解（此机是 MP3 / ALAC / WMA / ADPCM），AAC 一律走 offload 或 CPU 软解；
- 所以「关掉杜比后仍然软解」是**预期行为**——AAC 在这台机器上根本没有 MediaCodec 硬解可用，能省电的只有 offload。

> **但「两家都一样」是错的（2026-11-28 对照实测）**：高通 SM8735 上 AAC **有**硬解
> （`c2.qti.aac.hw.decoder`，`vendor=1 / hw-accelerated=1 / rank=256`），且 offload 也真接管；
> 联发科 MT6897 上 AAC **只有** `c2.android.aac.decoder`（`vendor=0 / software-only=1 / rank=8`）。
> 差异不仅在「有没有注册硬解」，还在效果链：高通用 `DAP_offload`（可随 offload 走），
> 联发科用 `DAP`（AP 侧实现，`EFFECT_CMD_OFFLOAD offload=0` 直接 veto）。
> 详见 `AUDIO_PIPELINE.md` §3。

### 7.4 offload 为什么仍然不生效（更新结论）

| 证据 | 结果 |
|---|---|
| `/vendor/etc/audio_policy_configuration.xml` | 存在 `compress_offload` mixPort（COMPRESS_OFFLOAD / DIRECT / GAPLESS_OFFLOAD）→ **平台支持** |
| 播放时 HAL 日志 | `EffectMiSound: MiSound_Command EFFECT_CMD_OFFLOAD` + `setOffloaded_l offloaded 0` → **小米 MiSound 音效仍在下发「禁止 offload」** |
| `dumpsys audio` | `Current active effect: none`（杜比已关，但 MiSound 属于另一条通路） |
| `AudioManager.getAudioOffloadSupport()` | 反射抛 `NoSuchMethodException` → 该 ROM 改过 framework（旁证，不影响 media3 判断） |

**结论**：关闭「杜比」不够，还需要关掉 MIUI 的「音效 / 耳机音效（MiSound）」总开关；若关掉后仍 `offloaded 0`，则属小米对三方应用的 offload 限制（常见策略），应用侧无法绕过。

## 8. 可选优化建议（未实施）

| 项 | 依据 | 预期收益 | 风险 |
|---|---|---|---|
| 给 Coil 内存缓存设显式上限 | 前台 Graphics 峰值 105MB，缓存填满才停 | 低端机峰值内存降 30~60MB | 滚动时图片重解码，略增 CPU |
| 详情页相关推荐用小档封面 | 详情页单页 +46MB | 详情页 −10~20MB | 视觉略糊 |
| offload 未生效时在设置页提示 | MiSound/杜比会静默阻止 offload | 用户可自主选择关音效换续航 | 需要检测 offload 是否真正生效 |

## 9. 补充：图片缓存与封面尺寸（2026-11-01 19:00）

### 9.1 Coil 内存缓存默认值

- 版本：**Coil 3.6.3**；我们只自定义了磁盘缓存（`ImageLoader.Builder.diskCache`），**没有显式设置内存缓存**。
- Coil 3 默认内存缓存 = `maxSizePercent(0.25)`，即 **应用可用内存的 25%**（按 `Runtime.maxMemory()` 计算）。
- 本机 `dalvik.vm.heapsize = 512m` → 默认上限约 **128MB**。这与实测 Graphics 平台期（~105MB）同量级，基本可以认定详情页那 +45MB 的 Graphics 主要就是**图片内存缓存被填满 + 页面切换缓冲**，不是单张封面。

> 若要压峰值：给 `ImageLoader` 显式设 `memoryCache { maxSizeBytes(64.memory) }`（或 `maxSizePercent(0.1)`），代价是滚动时少量重解码。

### 9.2 封面尺寸：详情页与播放页一致，单张只有 2MB

| 位置 | 档位 | 尺寸 | ARGB_8888 大小 |
|---|---|---|---|
| 详情页主封面 | `LargeCover` | 960×540 | **≈2.07MB** |
| 播放页主封面 | `LargeCover` | 960×540 | ≈2.07MB |
| 详情页相关推荐封面 | `ListThumb` | 480×270 | ≈0.52MB |
| UP 头像 | `Avatar` | 96×96 | ≈0.04MB |

所以「详情页 +45MB」不可能是一张封面造成的：单张 2MB，相关推荐可见项几张 0.5MB，剩余全是缓存填充与 Compose/SurfaceFlinger 的缓冲（全屏 1220×2712×4 ≈ 13MB/张）。

### 9.3 音效改「原声」后 offload 仍未生效

用户操作后确认：`UiAutomator` 抓到的 MiSound 页面文本为「音效选择 → **原声**」；HAL 侧 `MisoundEnable=0`。

但播放时日志仍是：

```
DlbVolumeListener: effectCommand :: Command EFFECT_CMD_OFFLOAD offload=0 ioHandle=21
EffectModule: setOffloaded_l offloaded 0 io 21 status 0
EffectMiSound: MiSound_Command EFFECT_CMD_OFFLOAD
TingBiliAudio: audioDecoder=c2.android.aac.decoder
```

即：**效果模块仍挂在输出流上并否决 offload**（原声 ≠ 移除效果模块）。CPU 实测 18.5%~29.6%（5 次采样），未下降。

**更正 §7.4 一处**：之前说「`AudioManager.getAudioOffloadSupport()` 反射不到」是我用错了签名——media3 在 SDK≥33 上用的是**两参重载** `getAudioOffloadSupport(AudioFormat, AudioAttributes)`，我反射的是一参版本。这条不能作为「ROM 删了 API」的证据，撤回。

**结论**：offload 被小米音频效果链阻塞，属系统侧限制；应用侧已正确下发 `AudioOffloadPreferences.ENABLED`。若要进一步确认，可做对照实验：用第三方播放器播同一首歌，看 HAL 是否同样 `offloaded 0`。

## 10. 结论：AAC「无硬解」是平台常态，不是本机/本应用缺陷（2026-11-01 19:10）

### 10.1 本机 SoC

```
ro.soc.model       = MT6897        (MediaTek Dimensity 8300)
ro.soc.manufacturer= Mediatek
```

### 10.2 联发科官方规格页没有「音频解码」这一项

抓取并比对了两代产品页：

- `mediatek.com/products/smartphones/mediatek-dimensity-8300`
- `mediatek.com/products/smartphones/mediatek-dimensity-9400-plus`

两页的规格表只列：CPU/GPU、**视频解码（HEVC/AVC/VP9/AV1）**、视频编码、显示、相机、AI、连接。**没有任何 Audio codec / 音频硬解 / AAC 条目**。

这正好解释了实测现象：音频硬解不由 SoC 规格承诺，MediaCodec 里的音频解码器由厂商按需注册（本机注册了 MP3/ALAC/WMA，没有 AAC），AAC 由 AOSP 软件解码器承担。

### 10.3 跨设备验证

用户另一台 **天玑 9400+** 手机播放同一类内容**同样只有软解**。结合 10.2，可确认：

> **Android 上「AAC 走 CPU 软解」是正常形态；省电只能靠 audio offload（把压缩流交给 DSP），而不是 MediaCodec 硬解。** 本机与 9400+ 表现一致，说明这不是小米/联发科对某个型号的缺陷，更不是 TingBili 的代码问题。

### 10.4 对本项目的可行动项

| 能做 | 说明 |
|---|---|
| 给 Coil 内存缓存设上限 | 压前台峰值内存（§9.1） |
| 设置页提示 offload 未生效 | 当前被 MiSound 效果链阻塞（§9.3），提示用户可关系统音效 |
| 不做 | 无法通过应用代码让 AAC 走「硬解」（硬件路径不存在）；也无法绕过 ROM 对 offload 的 veto |

## 11. 跨机型对照：高通能 offload、MTK 不能（2026-11-01 19:20）

### 11.1 用户侧观察

- 另一台**红米高通机型**：即使开着杜比全景声，也能 DSP offload；
- **多台红米联发科机型**（含本机 D8300、另一台 D9400+）：全部无法 offload，只能软解。

### 11.2 本机更细的证据（`dumpsys media.audio_flinger`）

我们播放会话（session 15497）上挂着**一个效果**：

```
Effect ID 18979
  UUID: 40f66c8b-5aa5-4345-8919-53ec431aaa98
  name: Music Listener
  implementor: Dolby Laboratories
  flags: 00C00290 (conn. mode: insert, insert pref: last, ..., offloadable)  ← 框架层标了 offloadable
  Session State: 15497 ... enabled = y
```

全局（session 0）另有：`Effect ID 43: implementor: MiSound Audio Effect`。

配置文件层面：`/vendor/etc/audio_effects.xml` **确实声明了** `<library name="proxy" path="libeffectproxy.so"/>`（Android 的「可 offload 效果」代理机制），也就是说框架具备「效果跑在 DSP 里、同时 offload」的能力。

但 HAL 实际下发的是：`EFFECT_CMD_OFFLOAD offload=0` → `setOffloaded_l offloaded 0`，即**效果链自报不支持压缩直通**。

### 11.3 为什么高通可以、联发科不行（机制推断）

| 环节 | 高通机型（可 offload） | 本机 MTK 机型（不可） |
|---|---|---|
| 效果位置 | Dolby 处理跑在 **ADSP**，通过 effectProxy 代理 | MiSound/Dolby 监听器实现在 **AP 侧**（`libmisoundfx.so` / `libswdap.so`） |
| EFFECT_CMD_OFFLOAD 回应 | 声明支持 → HAL 允许压缩直通 | 返回 0 → HAL 关闭 offload |
| 结果 | 效果 + offload 并存 | 只能 PCM 直通 + CPU 软解 |

> 关键点：**「原声」只关掉音频处理，不卸载效果模块**。只要模块挂在播放流上且不支持 offload，HAL 就禁 offload —— 这解释了为什么关杜比/选原声都无效。

### 11.4 对 TingBili 的结论

- 这是 **ROM/平台效果链实现差异**，不是芯片没有 DSP（两家都有），也不是应用可配置项；
- 应用侧唯一能做的是**检测 + 告知**：`ExoPlayer.AudioOffloadListener` 若在一首歌内始终没有 `onOffloadedPlayback(true)`，说明本机 offload 不可用，可在设置页显示一行说明（避免用户误以为开关无效）。

## 12. 实施结果：offload 提示已上线，图片缓存上限经 A/B 撤回（2026-11-01 19:15）

### 12.1 已实现：设置页显示「offload 未生效」的真实原因

`feature:mine` 播放设置页在「省电播放（DSP 卸载）」开关下方新增状态行，数据来自 `AudioPipelineMonitor`（已有探针）：

- 条件：开关=开、本次会话 `offloadEverActive == false`、且已拿到解码器名；
- 文案（真机实测原样抓取）：

  > 本机暂未启用 DSP 卸载：系统音效链不支持压缩直通，当前为软件解码（c2.android.aac.decoder）。可在系统「声音与振动 → 音效」里关闭音效后重试；开关保持开启，条件满足时自动接管。

- 截图：`temp/setting-hint.png`（未入库）。

### 12.2 撤回：Coil 内存缓存上限（A/B 实测无收益）

先按「默认 25% ≈128MB 太大」把上限压到 64MB，然后做了同机同序列 A/B（debug 包，冷启动 → 5 轮「详情→返回」）：

| 配置 | Graphics | TOTAL PSS |
|---|---|---|
| 无上限（Coil 默认） | **106.3 MB** | 316.7 MB |
| 64MB 上限 | **104.8 MB** | 314.5 MB |

**差 1.5MB，等于没有。** 结论修正：详情页往返增长的 ~75MB Graphics **不是图片内存缓存**，而是窗口/SurfaceFlinger 的绘制缓冲（每次转场/页面合成都会申请，退到后台才释放）。

因此：**Coil 上限改动已回滚**（避免白白增加滚动重解码的 CPU 开销）。§8 表格里「给 Coil 内存缓存设上限」一条作废。

### 12.3 仍未解决 / 建议方向

- Graphics 增长属系统合成层行为，应用侧无法直接控制；若后续真要做，只能从「减少页面转场层级 / 降低详情页图片解码尺寸」入手，收益不确定；
- offload 不可用是 ROM 效果链限制（§11），应用侧只能提示（已做）。

## 13. 2026-12-27 全页面横竖屏性能复测（perfDebug · R8）

> 本节为 2026-12-27 全页面横竖屏性能复测记录（续 §7/§12，沿用 §1–§6 的测量方法）。原建议标题为 §8，因文档已有 §8，此处顺延编号为 §13。

### 13.1 环境与方法

- **包**：perfDebug（R8 + 资源收缩）`app/build/outputs/apk/perfDebug/app-perfDebug.apk`。
- **设备/状态**：红米 duchamp（904×407dp，横屏 rot1 左挖孔）；未充电 99–100%；23.5℃；`font_scale 1.0`；系统杜比音效开启（蓝牙输出）。
- **形态**：竖屏 S 与横屏 H。
- **方法**：`dumpsys gfxinfo` 逐页「reset → device-tester 操作 → 读取」（无并发，S2 首次采样因与 UI 操作并发作废并已重测）；`dumpsys meminfo`、`top -b -n 1` 连续采样、`am start -W` 冷启、logcat 查崩溃/ANR。

### 13.2 启动与空闲

| 指标 | 竖屏 S | 横屏 H |
|---|---|---|
| 冷启动 `am start -W` TotalTime（ms） | 294 / 286 / 303（中位 **294**） | 320 / 323 / 325（中位 **323**） |
| 冷启后空闲 PSS（MB） | 155 → **143**（Java 12.6 / Native 39.4 / Graphics 43.6） | 152 → **139**（Java 12.5 / Native 40.0 / Graphics 37.5） |
| 空闲 CPU（top） | 3.4 / 0 / 0% | 0 / 0% |
| 空闲 gfxinfo（冷启窗口） | 199 帧，Janky 3（1.51%），p95 24ms | 163 帧，Janky 3（1.84%），p95 61ms |

空闲对象：Views 9、AppContexts 7。

### 13.3 逐页交互帧率/内存（竖屏 S）

| 页面/操作 | 帧数 | Janky% / legacy% | UI p95/p99 | GPU p95 | PSS |
|---|---:|---:|---:|---:|---:|
| 首页搜索“罗翔 刑法”结果滚动×5 | 2254 | 2.97% / 4.35% | 12/14ms | 6ms | 159.8MB |
| 播放页（播放中 + 歌词滚动×3 + 章节滚动×2） | 4652 | 1.18% / 23.69% | 17/25ms | 6ms | 233.1MB（前台） |
| 收藏滚动×5 | 4698 | 0.32% / 5.96% | 11/12ms | 6ms | 205.0MB |
| 历史滚动×5 | 1012 | 0.79% / 15.61% | 13/15ms | 7ms | 219.7MB |
| 我的滚动×5 + 返回 | 1406 | 0.78% / 11.81% | 11/12ms | 6ms | 208.6MB |
| 播放设置滚动×5 + 返回 | 1234 | 0.73% / 14.75% | 12/13ms | 6ms | 214.3MB |
| 视频详情滚动×5 + 返回 | 1826 | 1.31% / 12.81% | 17/20ms | 9ms | 223.6MB（Slow UI 19） |
| 评论滚动×5 + 返回 | 1855 | 0.70% / 22.26% | 19/24ms | 12ms | 227.2MB（UI p90 17ms，16–24ms 档约 13.5%） |

### 13.4 逐页交互帧率/内存（横屏 H，904×407）

| 页面/操作 | 帧数 | Janky% / legacy% | UI p95/p99 | GPU p95 | PSS |
|---|---:|---:|---:|---:|---:|
| 首页 4 列滚动×5 | 896 | 1.56% / 11.16% | 12/13ms | 6ms | 163.9MB |
| 播放页（播放中 + 右栏歌词×3 + 章节×2 + 信息） | 5916 | 1.56% / 25.46% | 17/26ms | 6ms | 219.2MB |
| 收藏 List-Detail（切夹 2–3 次 + 右栏滚×5 + 左栏×1） | 1990 | 0.75% / 9.25% | 12/19ms | 6ms | 232.4MB（3 帧 73–81ms 为切夹重建） |
| 历史滚动×5 | 840 | 0.95% / 17.38% | 12/13ms | 6ms | 230.5MB |
| 我的 + 播放设置两列 | 1424 | 1.47% / 21.77% | 12/14ms | 6ms | 219.2MB（Slow draw 20） |
| 视频详情双栏 | 1370 | 1.09% / 7.88% | 11/20ms | 6ms | 222.5MB |
| 评论 List-Detail | 1531 | 1.05% / 16.53% | 13/25ms | 6ms | 224.6MB |

### 13.5 播放页专项 CPU / 内存

- **前台播放中 CPU（停在播放页无交互）**：S 57.6 / 84.6 / 53.8%；H 48.1 / 80.7%（其他页面空闲 0%）。
- **后台播放 CPU（HOME）**：11.5 / 22.2 / 7.6 / 15.3 / 15.3%，均值 **14.4%**（与 2026-11-01 结论一致：杜比/tab 音效阻止 offload，走软解）。
- **内存**：前台 PSS 233.1MB（Java 36.1 / Native 75.8 / Graphics 67.8）；后台回落 185.4MB；暂停后 CPU 0%。
- **慢帧**：S2 Slow UI 50 / Slow draw 45 / Missed Vsync 3；H2 Slow UI 66 / Slow draw 59；>16ms 帧约 6.8%，最大 40ms；GPU 非瓶颈（p95 6–8ms）。
- **内存趋势**：全程 PSS 峰值 233MB（S 播放页）；H 最高 232.4MB 后 H4/H5 回落约 219MB；AppContexts 恒 7、Views 13–14、Activities 1 → 无泄漏迹象。Native 峰值 83MB 后回落，属图片/封面缓存水位。与 2026-11-01 基线（冷启 ~120MB、播放 ~132MB、详情 ~171MB）偏高，因设备/系统/版本可能不同，建议对齐后评估图片缓存上限。
- **崩溃/ANR**：全程无（logcat crash 空，`am_anr`/`am_crash` 无记录）。

### 13.6 发现与建议

1. **播放页前台 CPU 持续偏高**：播放中前台 CPU 持续 54–85%（竖/横屏一致），后台仅 14.4%，且交互结束后仍持续渲染大量帧。代码线索：`core/ui/.../subtitle/SubtitleStage.kt:408-446` 非静态模式下 `while(true){ withFrameNanos { ... } }` 每帧外推时钟、刷新歌词权重与扫光，播放页常驻该循环（暂停有 park 机制）。建议方向：仅在必要时逐帧（无扫光/静态/当前行无活动时可降频或停循环）、减少每帧状态写入/重组、评估降帧到 30fps 或硬件层合成；后续用 Perfetto 线程栈与 A/B 验证。
2. **播放页交互慢帧**：UI p99 25–26ms、Slow UI 50–66 帧，与前台 CPU 高同源，待第 1 项优化后复测。
3. **长列表/图文页较弱**：视频详情 S（p95 17ms / Slow UI 19 / Native +12.6MB）与评论 S（UI p90 17ms / p95 19ms / GPU p95 12ms / legacy 22%）为当前帧率较弱页面，建议查 item 复杂度、稳定 key、图片位图尺寸。
4. **后台播放 ~14% CPU**：与系统杜比阻止 offload 有关（既有结论，见 §3/§7）。
5. **冷启动 294/323ms**：正常。

### 13.7 未覆盖 / 局限

- 单设备（无 L/XL/平板）；
- 仅字体 1.0、仅默认深色主题；
- 无 Perfetto/线程栈（本轮用 top / gfxinfo / 代码定位，后续专题补）；
- 未做 30min+ 后台长稳与精确电量；
- 竖屏首页为搜索“罗翔 刑法”结果态，非默认推荐流。

### 13.8 播放页 CPU 热点定位（A/B 与 Perfetto）

- **线程级采样**（`top -b -n 1 -H`，perfDebug 前台竖屏播放页播放中，PID 29859）：进程 CPU 50.0 / 60.7 / 53.5%；线程热点 `main` 33.3 / 38.4%、`ExoPlayer:Media` 3.7 / 3.8%、`MediaCodec_loop` 3.7 / 3.8%、`ExoPlayer:Playb` 3.7 / 3.8%、`RenderThread` 0 / 3.8% → **热点明确在 UI 主线程，非解码/GPU**。
- **系统 trace**：已采 8s，保存于 `/tmp/opencode/player_cpu.perfetto-trace`（命令：`android profiler systemtrace start --device=192.168.66.146:40465 --package=cn.debubu.tingbili --duration=8 --wait --output=/tmp/opencode/player_cpu.perfetto-trace`；`android profiler systemtrace` 仅有 prepare/start/stop，无内置 analyze，需外部 Perfetto 打开，**本轮未做 trace 内量化**）。
- **A/B 对照**（同一进程、同场景，只改字幕播放模式）：
  - 均衡（默认）：前台 CPU 50.0 / 60.7 / 53.5%，`main` 33–38%；
  - 省电（`staticMode`）：前台 CPU 21.4 / 17.8 / 14.2%（均值 ~17.8%），`main` 11.5%、`MediaCodec_loop` 7.6%、`RenderThread` 3.8%。
  - 省电后 CPU 降 **2.7–3.3 倍**，主线程热点由 ~0.35 核降至 ~0.12 核。
- **结论**：播放页播放中前台高 CPU 的主因是歌词渲染 `core/ui/src/main/java/cn/debubu/tingbili/core/ui/subtitle/SubtitleStage.kt:408-446` 的每帧 `while(true){ withFrameNanos { … } }` 循环（非静态模式下逐帧外推时钟、读 `layoutInfo`、刷新焦点占比权重/扫光/跟随滚动），在均衡/完整模式下常驻运行；静态模式（省电）不跑该循环故大幅下降。

### 13.9 优化方案（已实施（两轮）· 验证结果见 13.10/13.11）

1. **按需帧循环 / 收敛 park（核心）**：播放中仅当需要逐帧视觉时才逐帧（`config.sweep` 且当前行进行中；或焦点权重/跟随滚动有变化，如 `delta > 0.5px`、行切换、拖动/恢复动画）；几何与权重收敛、无扫光时像暂停态那样 park（以 `snapshotFlow` 等待：`currentIndex` 变化、`positionMs` 跨下一行、拖动/跟随状态变化、播放态变化）；**不要在均衡（无逐字扫光）静置跟随中常驻 60fps**。
2. **扫光按需与降频**：仅当前行活跃时段逐帧（可 30fps 节流或仅扫光层重绘），当前行未开始/结束后停止；完整模式以外不跑扫光时钟。
3. **隔离重组范围**：让每帧状态（`smoothClock`/`weights`）只影响叶子歌词行/Canvas 绘制，避免整块 `SubtitleStage` 每帧重组；`listState.layoutInfo`/密度换算等每帧读取降频或移出。
4. **验收指标**：播放页前台播放 CPU 从 50–61% 降到 **≤20%**（接近省电组 14–21%），`main` **≤12%**；歌词扫光/跟随滚动/拖动暂停恢复/切行/全屏与小卡在 S/H 视觉不回归；janky 不升（≤当前 1.18–1.56%）；S/H 真机 + gate + review + design 复核。

### 13.10 优化实施（两轮，仅 `core/ui/**`）

- **第一轮**：新增 `SubtitleFramePolicy.kt`（`subtitleLoopAction` / `shouldWakeSubtitleLoop` / `sweepWindowPhase` / `sweepNeedsFrames` / `sweepStartDelayMs` 等纯策略）；重构 `SubtitleStage.kt` 帧循环——收敛即 park（暂停/播放都覆盖）、均衡模式不写扫光时钟/不读布局/不刷权重、完整模式仅当前行扫光活跃窗口逐帧、几何缓存与扫光窗口定时唤醒、`LyricFocus.sweepProgress` 与窗口判定同源；补 `SubtitleFramePolicyTest` 10+ 用例（后续补 backward/forward seek 2 例）。复审 P2 修复：扫光相位/窗口起点/延迟纳入 park 唤醒快照、几何快照类型收窄、KDoc 修正。
- **第二轮（针对切行尖峰，`LyricFocus.kt` / `SubtitleFramePolicy.kt` / `SubtitleStage.kt`）**：`FOLLOW_TIME_CONSTANT` 8f → 16f（收敛约 0.66s → 0.33s，单帧步进约 23%）；新增 `followWeightDue` 权重写回节流约 30fps（滚动仍 60fps 跟手；切行/拖动/`autoReturning`/`SNAP`/收敛帧强制精确刷新）；`LyricFocusMathTest` / `SubtitleFramePolicyTest` 增补用例。

### 13.11 优化验证结果与遗留

- **门禁**：`core:ui:testDebugUnitTest`、`app:assembleDebug`、`app:lintDebug`（新增 0 / 既有 3）、`app:assemblePerfDebug` 全 **PASS**（`STATUS: GATE_PASS`）。
- **代码复审**：两轮后最终 `STATUS: REVIEW_PASS`（无 P0/P1；余 P2：`FOCUS_EPSILON` 注释仍按旧常数 8 推算、`lineProgress` 既有未用；原“30fps 权重节流观感需真机确认”已由下方真机回归确认无台阶/跳位/残留偏移，不再列为遗留）。
- **真机功能/视觉回归**（perfDebug，竖屏均衡播放中 + 横屏 H）：
  - 歌词自动跟随正常；停稳当前行锚定视口第 3 行槽位（y≈1287–1354）且相邻行变暗，无台阶/跳位/残留偏移；拖动后等 6s 回正无残留；
  - 全屏字幕进入/切行/退出正常；点击歌词跳转、章节/信息切换正常；
  - 横屏右栏歌词跟随正常；无崩溃/ANR；
  - 证据文件：`opt2_S_settle.png`、`opt2_S_after_drag.png`、`opt2_H_1.png`~`opt2_H_3.png`（临时采样目录产物，未入库）。
- **CPU 复测**（perfDebug，前台播放页播放中，`top -b -n 9 -d 2` 忽略首轮取 2s 窗口）：
  - 竖屏均衡：优化前 50.0 / 60.7 / 53.5%（`main` 33–38%）；第一轮后 8 窗口均值 33.8%（低谷 `main` 0–7.5%、RT 0–5%，但每 2–10s 出现约 2s 切行尖峰 `main` 25–48%/RT 15–37%）；**第二轮后** 16 个 2s 窗口均值 **29.5%**（范围 18.0–36.5%，低谷 18%，峰值窗口进程 36.5%、`main` 峰值 10.5–18%、RT 6.5–11.5%）。
  - 横屏 H 均衡：优化前 48.1 / 80.7%；第二轮后 8 窗口均值 **30.4%**（范围 18.0–42.0%，TIME+ 复核 28.8%）。
  - 后台播放 ~14.4%（不变，杜比/软解口径）。
  - 内存两轮实测链（竖屏播放页）：优化前 **233MB** → 第一轮优化后 **192.7MB**（已播 10min+ 稳态）→ 第二轮优化后 **152.3MB**（新装 perfDebug 运行约 2 分钟，TOTAL PSS；Java 16.0 / Native 58.9 / Graphics 38.4）。需注明第二轮 152.3MB 处于启动初期、堆尚未久跑，该数值仍待长时复测确认；横屏稳态 PSS 未采到。
- **结论/遗留**：
  - 前台播放页 CPU 由 50–61% 降至 **~29–30%（约降 40–50%）**，主线程低谷 0–7.5%、切行尖峰减半；**未达 ≤20% 目标**——低谷 18% 接近音频解码底噪（后台 ~14%）+1Hz UI，切行约每 4s 一次的跟随动画尖峰仍在（峰值窗口 33–42%）。
  - 后续若需 ≤20%，可继续优化切行跟随开销（如更短/无动画的视觉折中或进一步节流）或降低音频解码底噪。
  - **未覆盖**：完整模式扫光复测（保持 60fps）、H 线程热点/PSS、长时稳态 PSS、2x 字体、浅色主题、L/XL；Perfetto 两相位 trace 未分析。
  - `FOCUS_EPSILON` 注释/`lineProgress` 旧代码为既有小 P2。
