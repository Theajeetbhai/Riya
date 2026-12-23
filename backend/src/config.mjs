import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT_DIR = path.resolve(__dirname, "..");

/**
 * Loads key=value pairs from backend/.env into process.env if not already defined.
 */
export function loadDotEnv(envPath = path.join(ROOT_DIR, ".env")) {
  if (!fs.existsSync(envPath)) return;
  const raw = fs.readFileSync(envPath, "utf8");
  for (const line of raw.split(/\r?\n/)) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;
    const eqIndex = trimmed.indexOf("=");
    if (eqIndex <= 0) continue;
    const key = trimmed.slice(0, eqIndex).trim();
    let value = trimmed.slice(eqIndex + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    if (process.env[key] === undefined) {
      process.env[key] = value;
    }
  }
}

loadDotEnv();

export function getConfig(env = process.env) {
  const geminiKey = (env.GEMINI_API_KEY || "").trim();
  const openAiKey = (env.OPENAI_API_KEY || "").trim();
  const explicitProvider = (env.AI_PROVIDER || "").trim().toLowerCase();

  const provider =
    explicitProvider === "openai" || explicitProvider === "gemini"
      ? explicitProvider
      : !geminiKey && openAiKey
        ? "openai"
        : "gemini";

  const isGemini = provider === "gemini";
  const activeKey = isGemini ? geminiKey : openAiKey;
  const activeBaseUrl = (
    isGemini
      ? env.GEMINI_BASE_URL || "https://generativelanguage.googleapis.com/v1beta/openai"
      : env.OPENAI_BASE_URL || "https://api.openai.com/v1"
  ).replace(/\/+$/, "");
  const activeModel = isGemini
    ? env.GEMINI_MODEL || "gemini-3.5-flash-lite"
    : env.OPENAI_MODEL || "gpt-4o-mini";

  return {
    port: Number(env.PORT || 8787),
    host: env.HOST || "0.0.0.0",
    provider,
    geminiApiKey: geminiKey,
    openAiApiKey: activeKey,
    openAiBaseUrl: activeBaseUrl,
    openAiModel: activeModel,
    clientToken: (env.MUSE_CLIENT_TOKEN || "").trim(),
    maxHistoryMessages: Number(env.MAX_HISTORY_MESSAGES || 24),
    requestTimeoutMs: Number(env.REQUEST_TIMEOUT_MS || 30000),
  };
}
