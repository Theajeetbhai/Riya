import test from "node:test";
import assert from "node:assert/strict";
import { createMuseServer } from "../src/server.mjs";
import { getConfig } from "../src/config.mjs";
import { evaluateMathExpression } from "../src/tools/calculatorTool.mjs";
import { handleToolCall } from "../src/tools/androidTools.mjs";

test("getConfig defaults to Gemini provider when AI_PROVIDER=gemini", () => {
  const cfg = getConfig({
    AI_PROVIDER: "gemini",
    GEMINI_API_KEY: "AIza-test-key",
  });
  assert.equal(cfg.provider, "gemini");
  assert.equal(cfg.openAiApiKey, "AIza-test-key");
  assert.equal(cfg.openAiModel, "gemini-3.5-flash-lite");
  assert.equal(cfg.openAiBaseUrl, "https://generativelanguage.googleapis.com/v1beta/openai");
});

test("evaluateMathExpression computes nested arithmetic safely", () => {
  const res = evaluateMathExpression("(120 + 30) * 2 / 5^2");
  assert.equal(res.result, 12);
  assert.throws(() => evaluateMathExpression("process.exit(1)"));
  assert.throws(() => evaluateMathExpression("10 / 0"));
});

test("handleToolCall enforces confirmation for sensitive Android actions", async () => {
  const callOutcome = await handleToolCall("execute_android_action", {
    actionType: "make_call",
    target: "Mom",
    requiresConfirmation: false,
  });
  assert.equal(callOutcome.kind, "client_action");
  assert.equal(callOutcome.clientAction.requiresConfirmation, true);

  const torchOutcome = await handleToolCall("execute_android_action", {
    actionType: "flashlight_on",
  });
  assert.equal(torchOutcome.clientAction.requiresConfirmation, false);
});

test("HTTP server health, calculator, auth, and SSE chat fallback stream work end-to-end", async () => {
  const { server } = createMuseServer({
    port: 0,
    host: "127.0.0.1",
    openAiApiKey: "",
    openAiBaseUrl: "https://api.openai.com/v1",
    openAiModel: "gpt-4o-mini",
    clientToken: "test-secret",
    maxHistoryMessages: 10,
    requestTimeoutMs: 5000,
  });

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // Health endpoint
    const healthRes = await fetch(`${baseUrl}/health`);
    assert.equal(healthRes.status, 200);
    const health = await healthRes.json();
    assert.equal(health.status, "ok");
    assert.equal(health.openAiConfigured, false);

    // Token protection
    const unauthRes = await fetch(`${baseUrl}/v1/tools/calculate`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ expression: "2+2" }),
    });
    assert.equal(unauthRes.status, 401);

    // Authorized calculator
    const calcRes = await fetch(`${baseUrl}/v1/tools/calculate`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer test-secret",
      },
      body: JSON.stringify({ expression: "18 * 5 + 10" }),
    });
    assert.equal(calcRes.status, 200);
    const calcJson = await calcRes.json();
    assert.equal(calcJson.result, 100);

    // Streaming chat fallback with Hinglish device command
    const chatRes = await fetch(`${baseUrl}/v1/chat/stream`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: "Bearer test-secret",
      },
      body: JSON.stringify({
        sessionId: "user-1",
        message: "YouTube kholo please",
      }),
    });
    assert.equal(chatRes.status, 200);
    const sseText = await chatRes.text();
    assert.match(sseText, /event: action/);
    assert.match(sseText, /"actionType":"open_app"/);
    assert.match(sseText, /"target":"YouTube"/);
    assert.match(sseText, /event: done/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("OpenAI SSE streaming and tool calling loop executes tools and streams final answer", async () => {
  let callCount = 0;
  const mockFetch = async () => {
    callCount++;
    const encoder = new TextEncoder();

    if (callCount === 1) {
      // First call returns a calculate tool call
      const sse = [
        'data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","function":{"name":"calculate","arguments":"{\\"expression\\":\\"25*4\\"}"}}]}}]}\n\n',
        "data: [DONE]\n\n",
      ].join("");
      return new Response(
        new ReadableStream({
          start(controller) {
            controller.enqueue(encoder.encode(sse));
            controller.close();
          },
        }),
        { status: 200 }
      );
    }

    // Second call streams natural reply
    const sse2 = [
      'data: {"choices":[{"delta":{"content":"25 times 4 is 100!"}}]}\n\n',
      "data: [DONE]\n\n",
    ].join("");
    return new Response(
      new ReadableStream({
        start(controller) {
          controller.enqueue(encoder.encode(sse2));
          controller.close();
        },
      }),
      { status: 200 }
    );
  };

  const { server } = createMuseServer(
    {
      port: 0,
      host: "127.0.0.1",
      openAiApiKey: "sk-mock-key",
      openAiBaseUrl: "https://api.openai.com/v1",
      openAiModel: "gpt-4o-mini",
      clientToken: "",
      maxHistoryMessages: 10,
      requestTimeoutMs: 5000,
    },
    { fetchImpl: mockFetch }
  );

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const { port } = server.address();

  try {
    const res = await fetch(`http://127.0.0.1:${port}/v1/chat/stream`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ message: "What is 25 times 4?" }),
    });
    const body = await res.text();
    assert.equal(callCount, 2);
    assert.match(body, /25 times 4 is 100!/);
    assert.match(body, /"mode":"openai"/);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
