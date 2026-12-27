---
description: 派 android-device-tester 做真机验收/回归（离线则停下报 BLOCKED）
agent: android-device-tester
subagent: true
---

对当前改动做真机验收并记录状态轴与证据；遵循 `AGENTS.md` 真机纪律；若手机离线（锁屏/Wi‑Fi/无线调试断连）立即停止并输出 `STATUS: DEVICE_BLOCKED`，不要用旧证据或跳过；UI 验收需给截图路径与目视结论：
$ARGUMENTS
