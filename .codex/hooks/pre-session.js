#!/usr/bin/env node

const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync } = require("node:child_process");

const additionalContext = [
  "BACKEND PRE-SESSION ROUTING",
  "AGENTS.md와 프로젝트 로컬 Skill을 기준으로 작업한다.",
  "진행 순서가 불명확하면 .agents/skills/ask-matt/SKILL.md의 $ask-matt를 사용해 가장 작은 흐름을 선택한다.",
  "복합 백엔드 구현은 $backend-orchestrator를 사용한다.",
  "요구사항, 도메인 용어 또는 되돌리기 어려운 결정이 미해결일 때만 $grill-with-docs와 $domain-modeling을 먼저 사용한다.",
  "명확한 버그 수정과 국소 변경에는 설계 인터뷰를 생략한다.",
  "커밋, push, PR, Issue, 배포는 사용자 승인 없이 수행하지 않는다.",
].join("\n");

function readInput() {
  try {
    return JSON.parse(fs.readFileSync(0, "utf8") || "{}");
  } catch {
    return {};
  }
}

function resolveCwd(input) {
  const candidate = typeof input.cwd === "string" ? input.cwd : process.cwd();
  try {
    return fs.statSync(candidate).isDirectory() ? candidate : process.cwd();
  } catch {
    return process.cwd();
  }
}

function gitRoot(cwd) {
  try {
    return execFileSync("git", ["rev-parse", "--show-toplevel"], {
      cwd,
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
      timeout: 1500,
    }).trim() || cwd;
  } catch {
    return cwd;
  }
}

function stateDirectory(root, sessionId) {
  const codexHome = process.env.CODEX_HOME || path.join(os.homedir(), ".codex");
  const sessionKey = typeof sessionId === "string" && sessionId ? sessionId : "default";
  const key = crypto.createHash("sha256").update(`${path.resolve(root)}\0${sessionKey}`).digest("hex").slice(0, 16);
  return path.join(codexHome, "compact-state", key);
}

function readJson(file) {
  try {
    return JSON.parse(fs.readFileSync(file, "utf8"));
  } catch {
    return null;
  }
}

function preview(value, maxLines = 10, maxCharacters = 1600) {
  const text = String(value || "").split("\n").filter(Boolean).slice(0, maxLines).join("\n");
  return text.length > maxCharacters ? `${text.slice(0, maxCharacters)}\n[truncated]` : text;
}

function compactContext(input) {
  if (input.source !== "compact") return "";

  const root = gitRoot(resolveCwd(input));
  const directory = stateDirectory(root, input.session_id);
  const checkpointFile = path.join(directory, "latest.json");
  const receiptFile = path.join(directory, "needs-restore.json");
  const checkpoint = readJson(checkpointFile);
  const receipt = readJson(receiptFile);
  const sameSession = typeof input.session_id === "string"
    && checkpoint?.session_id === input.session_id
    && receipt?.session_id === input.session_id;

  if (!checkpoint || !receipt || !sameSession) return "";

  const git = checkpoint.git || {};
  const lines = [
    "COMPACTION RESTORE",
    "직전 대화가 compact되었습니다. 아래 체크포인트를 참고하되 현재 파일과 git 상태를 먼저 재검증합니다.",
    `checkpoint: ${checkpointFile}`,
    `trigger: ${receipt?.trigger || checkpoint.trigger || "unknown"}`,
    `branch: ${git.branch || "unknown"}`,
    `head: ${git.head || "unknown"}`,
  ];

  const status = preview(git.status, 10, 1600);
  const diffStat = preview(git.diff_stat, 6, 1200);
  const recentCommits = preview(git.recent_commits, 5, 1000);
  if (status) lines.push("pre-compaction git status:\n" + status);
  if (diffStat) lines.push("pre-compaction diff stat:\n" + diffStat);
  if (recentCommits) lines.push("recent commits:\n" + recentCommits);
  lines.push("체크포인트는 참고용입니다. 편집·실행 전에 현재 작업 트리와 테스트 상태를 확인합니다.");

  if (receipt) {
    try {
      fs.unlinkSync(receiptFile);
    } catch {
      // Keep the receipt if the next SessionStart needs to retry restoration.
    }
  }

  return lines.join("\n");
}

function createOutput(input = {}) {
  const restoredContext = compactContext(input);
  return {
    systemMessage: "BACKEND:PRE_SESSION",
    hookSpecificOutput: {
      hookEventName: "SessionStart",
      additionalContext: restoredContext ? `${additionalContext}\n\n${restoredContext}` : additionalContext,
    },
  };
}

if (process.argv.includes("--self-test")) {
  const output = createOutput();
  assert.equal(output.hookSpecificOutput.hookEventName, "SessionStart");
  assert.match(output.hookSpecificOutput.additionalContext, /\.agents\/skills\/ask-matt\/SKILL\.md/);
  assert.match(output.hookSpecificOutput.additionalContext, /\$backend-orchestrator/);
  assert.match(output.hookSpecificOutput.additionalContext, /\$grill-with-docs/);
  console.log("pre-session hook self-test passed");
  process.exit(0);
}

process.stdout.write(JSON.stringify(createOutput(readInput())));
