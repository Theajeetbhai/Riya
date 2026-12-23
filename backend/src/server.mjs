import http from "node:http";
import { pathToFileURL } from "node:url";
import { getConfig } from "./config.mjs";
import { SessionStore } from "./memory/sessionStore.mjs";
import { streamMuseResponse } from "./providers/openaiProvider.mjs";
import { fetchWeather } from "./tools/weatherTool.mjs";
import { searchWeb } from "./tools/webSearchTool.mjs";
import { evaluateMathExpression } from "./tools/calculatorTool.mjs";

function sendJson(res, statusCode, body) {
  const payload = JSON.stringify(body);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
  });
  res.end(payload);
}

function sendSse(res, event, data) {
  res.write(`event: ${event}\ndata: ${JSON.stringify(data)}\n\n`);
}

async function readJsonBody(req, limitBytes = 1024 * 1024) {
  const chunks = [];
  let total = 0;
  for await (const chunk of req) {
    total += chunk.length;
    if (total > limitBytes) {
      throw new Error("Request payload too large.");
    }
    chunks.push(chunk);
  }
  const raw = Buffer.concat(chunks).toString("utf8").trim();
  if (!raw) return {};
  return JSON.parse(raw);
}

export function createMuseServer(customConfig = null, deps = {}) {
  const config = customConfig || getConfig();
  const store = new SessionStore(config.maxHistoryMessages);
  const fetchImpl = deps.fetchImpl || fetch;

  const server = http.createServer(async (req, res) => {
    const reqUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);

    // CORS headers for optional web tools/dev clients
    res.setHeader("Access-Control-Allow-Origin", "*");
    res.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
    if (req.method === "OPTIONS") {
      res.writeHead(204);
      res.end();
      return;
    }

    // Optional bearer token check
    if (config.clientToken && reqUrl.pathname !== "/health") {
      const auth = req.headers.authorization || "";
      if (auth !== `Bearer ${config.clientToken}`) {
        sendJson(res, 401, { error: "Unauthorized client token." });
        return;
      }
    }

    if (req.method === "GET" && reqUrl.pathname === "/health") {
      sendJson(res, 200, {
        status: "ok",
        service: "muse-ai-backend",
        provider: config.provider || "openai",
        model: config.openAiModel,
        apiKeyConfigured: Boolean(config.openAiApiKey),
        geminiConfigured: Boolean(config.geminiApiKey),
        openAiConfigured: Boolean(config.openAiApiKey),
        timestamp: new Date().toISOString(),
      });
      return;
    }

    if (req.method === "GET" && reqUrl.pathname === "/v1/tools/weather") {
      const city = reqUrl.searchParams.get("city") || "";
      try {
        const result = await fetchWeather(city, fetchImpl);
        sendJson(res, 200, result);
      } catch (err) {
        sendJson(res, 400, { error: err.message });
      }
      return;
    }

    if (req.method === "GET" && reqUrl.pathname === "/v1/tools/search") {
      const q = reqUrl.searchParams.get("q") || "";
      try {
        const result = await searchWeb(q, fetchImpl);
        sendJson(res, 200, result);
      } catch (err) {
        sendJson(res, 400, { error: err.message });
      }
      return;
    }

    if (req.method === "POST" && reqUrl.pathname === "/v1/tools/calculate") {
      try {
        const body = await readJsonBody(req);
        sendJson(res, 200, evaluateMathExpression(body.expression));
      } catch (err) {
        sendJson(res, 400, { error: err.message });
      }
      return;
    }

    if (req.method === "DELETE" && reqUrl.pathname.startsWith("/v1/sessions/")) {
      const sessionId = decodeURIComponent(reqUrl.pathname.replace("/v1/sessions/", "")) || "default";
      store.clear(sessionId);
      sendJson(res, 200, { cleared: true, sessionId });
      return;
    }

    if (req.method === "POST" && reqUrl.pathname === "/v1/chat/stream") {
      let body;
      try {
        body = await readJsonBody(req);
      } catch (err) {
        sendJson(res, 400, { error: `Invalid JSON: ${err.message}` });
        return;
      }

      const message = typeof body.message === "string" ? body.message.trim() : "";
      if (!message) {
        sendJson(res, 400, { error: "Field 'message' is required." });
        return;
      }

      const sessionId = typeof body.sessionId === "string" && body.sessionId ? body.sessionId : "default";
      const session = store.getOrCreate(sessionId);
      if (body.preferences && typeof body.preferences === "object") {
        store.updatePreferences(sessionId, body.preferences);
      }

      res.writeHead(200, {
        "Content-Type": "text/event-stream; charset=utf-8",
        "Cache-Control": "no-cache, no-transform",
        Connection: "keep-alive",
      });

      try {
        const result = await streamMuseResponse({
          config,
          history: session.messages,
          message,
          context: {
            ...session.preferences,
            ...(body.context || {}),
          },
          fetchImpl,
          onToken: (delta) => sendSse(res, "token", { delta }),
          onAction: (action) => sendSse(res, "action", action),
        });

        store.appendMessage(sessionId, "user", message);
        store.appendMessage(sessionId, "assistant", result.reply);

        sendSse(res, "done", {
          reply: result.reply,
          actions: result.actions,
          mode: result.mode,
          sessionId,
        });
      } catch (err) {
        sendSse(res, "error", { message: err.message });
      } finally {
        res.end();
      }
      return;
    }

    sendJson(res, 404, { error: "Route not found." });
  });

  return { server, store, config };
}

const isMainModule =
  process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href;

if (isMainModule) {
  const { server, config } = createMuseServer();
  server.listen(config.port, config.host, () => {
    console.log(
      `[MUSE AI Backend] Listening on http://${config.host}:${config.port} (model=${config.openAiModel}, openAiConfigured=${Boolean(config.openAiApiKey)})`
    );
  });
}
