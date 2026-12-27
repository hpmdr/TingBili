---
description: 派 android-gate-verifier 跑构建/单测/lint 门禁并回报结果
agent: android-gate-verifier
subagent: true
---

对当前工作区改动运行相关构建、单测、lint 门禁并提取失败摘要；命令一律 `--no-daemon --console=plain`；汇报执行任务、结果、失败文件行号/报告相对路径，并按规定在最后一行输出状态标记：
$ARGUMENTS
