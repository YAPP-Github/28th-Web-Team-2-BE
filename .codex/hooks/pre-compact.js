#!/usr/bin/env node

const assert = require("node:assert/strict");
const crypto = require("node:crypto");
const fs = require("node:fs");
const os = require("node:os");
const path = require("node:path");
const { execFileSync } = require("node:child_process");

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

function runGit(root, args, maxLength = 4096) {
  try {
    const output = execFileSync("git", args, {
      cwd: root,
      encoding: "utf8",
      stdio: ["ignore", "pipe", "ignore"],
      timeout: 1500,
    }).trim();
    return output.length > maxLength ? `${output.slice(0, maxLength)}\n[truncated]` : output;
  } catch {
    return "";
  }
}

function stateDirectory(root, sessionId, codexHome = process.env.CODEX_HOME || path.join(os.homedir(), ".codex")) {
  const sessionKey = typeof sessionId === "string" && sessionId ? sessionId : "default";
  const key = crypto.createHash("sha256").update(`${path.resolve(root)}\0${sessionKey}`).digest("hex").slice(0, 16);
  return path.join(codexHome, "compact-state", key);
}

function atomicWrite(file, value) {
  const temporaryFile = `${file}.${process.pid}.tmp`;
  fs.writeFileSync(temporaryFile, value, { encoding: "utf8", mode: 0o600 });
  fs.renameSync(temporaryFile, file);
}

function createCheckpoint(input, root) {
  return {
    version: 1,
    kind: "codex-compact-checkpoint",
    created_at: new Date().toISOString(),
    session_id: typeof input.session_id === "string" ? input.session_id : null,
    turn_id: typeof input.turn_id === "string" ? input.turn_id : null,
    trigger: typeof input.trigger === "string" ? input.trigger : null,
    model: typeof input.model === "string" ? input.model : null,
    cwd: root,
    git: {
      branch: runGit(root, ["branch", "--show-current"]),
      head: runGit(root, ["rev-parse", "--short", "HEAD"]),
      status: runGit(root, ["status", "--short"]),
      diff_stat: runGit(root, ["diff", "--stat"]),
      recent_commits: runGit(root, ["log", "-5", "--oneline"]),
    },
  };
}

function writeCheckpoint(input) {
  const root = gitRoot(resolveCwd(input));
  const directory = stateDirectory(root, input.session_id);
  fs.mkdirSync(directory, { recursive: true, mode: 0o700 });
  atomicWrite(path.join(directory, "latest.json"), `${JSON.stringify(createCheckpoint(input, root), null, 2)}\n`);
}

if (process.argv.includes("--self-test")) {
  const checkpoint = createCheckpoint({ session_id: "session", trigger: "auto" }, os.tmpdir());
  assert.equal(checkpoint.kind, "codex-compact-checkpoint");
  assert.equal(checkpoint.session_id, "session");
  assert.match(stateDirectory("/tmp/looky", "session", "/tmp/codex"), /compact-state\/[0-9a-f]{16}$/);
  console.log("pre-compact hook self-test passed");
  process.exit(0);
}

try {
  writeCheckpoint(readInput());
} catch (error) {
  process.stderr.write(`pre-compact checkpoint skipped: ${error.message}\n`);
}
