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

function createReceipt(input, root, directory) {
  return {
    version: 1,
    kind: "codex-compact-restore",
    created_at: new Date().toISOString(),
    session_id: typeof input.session_id === "string" ? input.session_id : null,
    turn_id: typeof input.turn_id === "string" ? input.turn_id : null,
    trigger: typeof input.trigger === "string" ? input.trigger : null,
    model: typeof input.model === "string" ? input.model : null,
    cwd: root,
    checkpoint_path: path.join(directory, "latest.json"),
  };
}

function writeReceipt(input) {
  const root = gitRoot(resolveCwd(input));
  const directory = stateDirectory(root, input.session_id);
  fs.mkdirSync(directory, { recursive: true, mode: 0o700 });
  atomicWrite(path.join(directory, "needs-restore.json"), `${JSON.stringify(createReceipt(input, root, directory), null, 2)}\n`);
}

if (process.argv.includes("--self-test")) {
  const receipt = createReceipt({ session_id: "session", trigger: "manual" }, "/tmp/looky", "/tmp/codex-state");
  assert.equal(receipt.kind, "codex-compact-restore");
  assert.equal(receipt.checkpoint_path, "/tmp/codex-state/latest.json");
  assert.match(stateDirectory("/tmp/looky", "session", "/tmp/codex"), /compact-state\/[0-9a-f]{16}$/);
  console.log("post-compact hook self-test passed");
  process.exit(0);
}

try {
  writeReceipt(readInput());
} catch (error) {
  process.stderr.write(`post-compact restore receipt skipped: ${error.message}\n`);
}
