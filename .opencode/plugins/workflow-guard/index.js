import fs from "node:fs"
import path from "node:path"
import { execFileSync } from "node:child_process"

/**
 * TingBili workflow-guard（OpenCode V2 本地插件）。
 *
 * 把 AGENTS.md 的分工阈值从“主智能体自觉”变成硬拦截：
 *  1. 只有主智能体（build / orchestrator）可以执行 git commit；
 *  2. 代码改动提交前，必须存在“本次改动之后”成功的 android-gate-verifier 且报告末尾为 STATUS: GATE_PASS；
 *  3. 涉及 UI 主源码（app/src/main、core/ui、core/bili-ui、feature/*\/src/main）的提交，
 *     还必须存在本次改动之后成功的 android-device-tester 且报告末尾为 STATUS: DEVICE_PASS；
 *  4. diff > 150 行或跨模块（>1 个模块）的提交，还必须存在 android-code-reviewer 且 STATUS: REVIEW_PASS。
 *
 * 文档/智能体配置/元数据提交（diff 中无 app/core/data/feature/gradle/.github 代码路径）直接放行，
 * 与 AGENTS.md 一致。真机离线时 device-tester 输出 DEVICE_BLOCKED，插件会持续拦截，直到重新真机验收通过。
 *
 * 证据判定基于 session.list(parentID) 的子会话 outcome + 最后一条 assistant 文本里的 STATUS 标记，
 * 并用 staged 文件 mtime 校验“验证发生在最后一次改动之后”，防止旧证据复用。
 */

const REVIEW_LINE_LIMIT = 150
const FRESHNESS_GRACE_MS = 1500

const VERIFIERS = {
  gate: { agent: "android-gate-verifier", token: "GATE_PASS", label: "门禁" },
  device: { agent: "android-device-tester", token: "DEVICE_PASS", label: "真机验收" },
  review: { agent: "android-code-reviewer", token: "REVIEW_PASS", label: "代码审查" },
}

function isGitCommitResources(resources) {
  for (const raw of resources ?? []) {
    if (typeof raw !== "string") continue
    const tokens = raw.trim().split(/\s+/)
    if (!tokens.length) continue
    const head = tokens[0]
    if (head !== "git" && !head.endsWith("/git")) continue
    let i = 1
    let subcommand = null
    while (i < tokens.length) {
      const t = tokens[i]
      if (["-C", "-c", "--git-dir", "--work-tree", "--namespace", "--config-env"].includes(t)) {
        i += 2
        continue
      }
      if (t.startsWith("-")) {
        i += 1
        continue
      }
      subcommand = t
      break
    }
    if (subcommand === "commit") return true
  }
  return false
}

function commandHasAllFlag(resources) {
  for (const raw of resources ?? []) {
    if (typeof raw !== "string") continue
    const tokens = raw.trim().split(/\s+/)
    if (!tokens.length || (tokens[0] !== "git" && !tokens[0].endsWith("/git"))) continue
    for (const t of tokens.slice(1)) {
      if (t === "--all") return true
      if (/^-[A-Za-z]+$/.test(t) && t.includes("a")) return true
    }
  }
  return false
}

function getChangedFiles(dir, includeUnstaged) {
  const args = includeUnstaged
    ? ["-C", dir, "diff", "HEAD", "--numstat"]
    : ["-C", dir, "diff", "--cached", "--numstat"]
  let out
  try {
    out = execFileSync("git", args, { encoding: "utf8", stdio: ["ignore", "pipe", "ignore"] })
  } catch {
    return []
  }
  const files = []
  for (const line of out.split("\n")) {
    if (!line.trim()) continue
    const parts = line.split("\t")
    if (parts.length < 3) continue
    const additions = parts[0] === "-" ? 0 : parseInt(parts[0], 10) || 0
    const deletions = parts[1] === "-" ? 0 : parseInt(parts[1], 10) || 0
    files.push({ file: parts.slice(2).join("\t"), additions, deletions })
  }
  return files
}

function codeArea(file) {
  if (file.startsWith("app/")) return "app"
  if (file.startsWith("core/")) return file.split("/").slice(0, 2).join("/")
  if (file.startsWith("data/")) return file.split("/").slice(0, 2).join("/")
  if (file.startsWith("feature/")) return file.split("/").slice(0, 2).join("/")
  if (file.startsWith(".github/")) return ".github"
  if (
    file === "settings.gradle.kts" ||
    file === "build.gradle.kts" ||
    file === "gradle.properties" ||
    file.startsWith("gradle/")
  ) {
    return "gradle"
  }
  return null
}

function isUiMainSource(file) {
  if (file.startsWith("feature/")) return /^feature\/[^/]+\/src\/main\//.test(file)
  if (file.startsWith("core/ui/src/main/")) return true
  if (file.startsWith("core/bili-ui/src/main/")) return true
  if (file.startsWith("app/src/main/")) return true
  return false
}

function maxMtime(dir, files) {
  let max = 0
  for (const f of files) {
    if (f.includes("=>")) continue
    try {
      const st = fs.statSync(path.join(dir, f))
      if (st.isFile()) max = Math.max(max, st.mtimeMs)
    } catch {
      // 删除的文件没有 mtime；仍要求存在同父会话的通过记录
    }
  }
  return max
}

async function lastStatusToken(ctx, sessionID) {
  try {
    const res = await ctx.session.context({ sessionID })
    const msgs = res?.data ?? res ?? []
    for (let i = msgs.length - 1; i >= 0; i--) {
      const m = msgs[i]
      if (m?.type !== "assistant") continue
      const text = (m.content ?? [])
        .filter((c) => c?.type === "text")
        .map((c) => c.text ?? "")
        .join("\n")
        .trim()
      if (!text) continue
      const matches = [...text.matchAll(/STATUS:\s*([A-Z_]+)/g)]
      return matches.length ? matches[matches.length - 1][1] : null
    }
  } catch {
    return null
  }
  return null
}

async function findVerifierPass(ctx, parentID, dir, spec, notBeforeMs) {
  let rows = []
  try {
    const res = await ctx.session.list({ parentID, directory: dir, limit: 200 })
    rows = res?.data ?? res ?? []
  } catch {
    return { ok: false, detail: `${spec.agent} 子会话列表读取失败` }
  }
  const candidates = rows
    .filter((s) => s?.agent === spec.agent && s?.outcome === "succeeded")
    .filter((s) => (s?.time?.updated ?? 0) + FRESHNESS_GRACE_MS >= notBeforeMs)
    .sort((a, b) => (b?.time?.updated ?? 0) - (a?.time?.updated ?? 0))
  if (!candidates.length) return { ok: false, detail: `缺少本次改动后的 ${spec.agent} 通过记录` }
  const latest = candidates[0]
  const token = await lastStatusToken(ctx, latest.id)
  if (token === spec.token) return { ok: true, detail: "" }
  return {
    ok: false,
    detail: `最新的 ${spec.agent} 会话状态为 ${token ?? "缺少 STATUS 标记"}（需要 ${spec.token}）`,
  }
}

export default {
  id: "tingbili.workflow-guard",
  async setup(ctx) {
    const dir = ctx.location.directory

    await ctx.permission.hook("evaluate", async (event) => {
      if (event.action !== "shell") return
      if (!isGitCommitResources(event.resources)) return

      if (!["build", "orchestrator"].includes(event.agent)) {
        event.effect = "deny"
        event.message =
          "[workflow-guard] 只有主智能体（build）或主编排者（orchestrator）可以执行 git commit；子智能体请把结果交回主会话。"
        return
      }

      const changed = getChangedFiles(dir, commandHasAllFlag(event.resources))
      const codeChanges = changed.filter((c) => codeArea(c.file) !== null)
      if (!codeChanges.length) return

      const totalLines = changed.reduce((sum, c) => sum + c.additions + c.deletions, 0)
      const modules = new Set(codeChanges.map((c) => codeArea(c.file)))
      const uiChanges = codeChanges.filter((c) => isUiMainSource(c.file)).map((c) => c.file)
      const codeFilePaths = codeChanges.map((c) => c.file)
      const allFilePaths = changed.map((c) => c.file)

      const codeMtime = maxMtime(dir, codeFilePaths)
      const allMtime = maxMtime(dir, allFilePaths)

      const reasons = []

      const gate = await findVerifierPass(ctx, event.sessionID, dir, VERIFIERS.gate, codeMtime)
      if (!gate.ok) {
        reasons.push(
          `${VERIFIERS.gate.label}未通过：${gate.detail}。请运行 /gate（或派 ${VERIFIERS.gate.agent}）并确认报告最后一行是 STATUS: ${VERIFIERS.gate.token}`,
        )
      }

      if (uiChanges.length) {
        const device = await findVerifierPass(ctx, event.sessionID, dir, VERIFIERS.device, codeMtime)
        if (!device.ok) {
          reasons.push(
            `${VERIFIERS.device.label}未通过（UI 主源码改动 ${uiChanges.length} 个文件）：${device.detail}。请运行 /accept（或派 ${VERIFIERS.device.agent}）并确认最后一行是 STATUS: ${VERIFIERS.device.token}；若红米手机离线（锁屏或 Wi‑Fi/无线调试断开），请停下并请用户把手机解锁并连上线后重试，禁止跳过或用旧证据`,
          )
        }
      }

      const needReview = totalLines > REVIEW_LINE_LIMIT || modules.size > 1
      if (needReview) {
        const review = await findVerifierPass(ctx, event.sessionID, dir, VERIFIERS.review, allMtime)
        if (!review.ok) {
          reasons.push(
            `${VERIFIERS.review.label}未通过（改动 ${totalLines} 行 / ${modules.size} 个模块，触发 >${REVIEW_LINE_LIMIT} 行或跨模块规则）：${review.detail}。请运行 /review（或派 ${VERIFIERS.review.agent}）并确认最后一行是 STATUS: ${VERIFIERS.review.token}`,
          )
        }
      }

      if (reasons.length) {
        event.effect = "deny"
        event.message = `[workflow-guard] 提交被拦截：\n- ${reasons.join("\n- ")}\n请补齐真正缺失的验证并重跑对应子智能体后再提交，禁止绕过。`
      }
    })
  },
}
