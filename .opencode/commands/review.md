---
description: 派 android-code-reviewer 独立审查当前 diff（只读）
agent: android-code-reviewer
subagent: true
---

审查当前 diff 或指定范围，按项目规范输出带文件行号的 P0/P1/P2 发现；只读不改文件、不操作真机；若 diff >150 行或跨模块尤其检查设计规范与留痕；最后一行必须输出 `STATUS: REVIEW_PASS` 或 `STATUS: REVIEW_BLOCK`：
$ARGUMENTS
