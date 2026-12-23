import { buildMuseSystemPrompt } from "../prompts/musePersona.mjs";
import { MUSE_TOOL_DEFINITIONS, handleToolCall } from "../tools/androidTools.mjs";
import { runOfflineFallback } from "./offlineFallback.mjs";

/**
 * Parses OpenAI SSE chunks and collects text deltas + streamed tool_call deltas.
 */
async function consumeOpenAiStream(response, onTextDelta) {
  const reader = response.body.getReader();
  const decoder = new TextDecoder("utf-8");
  let buffer = "";
  let fullText = "";
  const toolCallsByIndex = new Map();

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    const lines = buffer.split("\n");
    buffer = lines.pop() ?? "";

    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line.startsWith("data:")) continue;
      const payload = line.slice(5).trim();
      if (!payload || payload === "[DONE]") continue;

      let parsed;
      try {
        parsed = JSON.parse(payload);
      } catch {
        continue;
      }

      const delta = parsed?.choices?.[0]?.delta;
      if (!delta) continue;

      if (typeof delta.content === "string" && delta.content.length > 0) {
        fullText += delta.content;
        onTextDelta?.(delta.content);
      }

      if (Array.isArray(delta.tool_calls)) {
        for (const tc of delta.tool_calls) {
          const idx = tc.index ?? 0;
          if (!toolCallsByIndex.has(idx)) {
            toolCallsByIndex.set(idx, {
              id: tc.id || `call_${idx}`,
              type: "function",
              function: { name: "", arguments: "" },
            });
          }
          const entry = toolCallsByIndex.get(idx);
          if (tc.id) entry.id = tc.id;
          if (tc.function?.name) entry.function.name += tc.function.name;
          if (tc.function?.arguments) entry.function.arguments += tc.function.arguments;
        }
      }
    }
  }

  return {
    content: fullText,
    toolCalls: Array.from(toolCallsByIndex.values()),
  };
}

/**
 * Streams an intelligent MUSE AI response using OpenAI Chat Completions with tool-calling.
 * Falls back gracefully to runOfflineFallback when no API key is configured.
 */
export async function streamMuseResponse({
  config,
  history = [],
  message,
  context = {},
  onToken,
  onAction,
  fetchImpl = fetch,
}) {
  if (!config.openAiApiKey) {
    const fallback = await runOfflineFallback({ message, context, fetchImpl });
    for (const action of fallback.actions) {
      onAction?.(action);
    }
    for (const chunk of fallback.reply.match(/.{1,18}/g) || [fallback.reply]) {
      onToken?.(chunk);
    }
    return { reply: fallback.reply, actions: fallback.actions, mode: fallback.mode };
  }

  const messages = [
    { role: "system", content: buildMuseSystemPrompt(context) },
    ...history.map((m) => ({ role: m.role, content: m.content })),
    { role: "user", content: message },
  ];

  const collectedActions = [];
  let finalReply = "";
  const maxToolRounds = 4;

  for (let round = 0; round < maxToolRounds; round++) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), config.requestTimeoutMs);

    let res;
    try {
      res = await fetchImpl(`${config.openAiBaseUrl}/chat/completions`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          Authorization: `Bearer ${config.openAiApiKey}`,
        },
        body: JSON.stringify({
          model: config.openAiModel,
          messages,
          tools: MUSE_TOOL_DEFINITIONS,
          tool_choice: "auto",
          temperature: 0.65,
          stream: true,
        }),
        signal: controller.signal,
      });
    } finally {
      clearTimeout(timer);
    }

    if (!res.ok) {
      const errorText = await res.text().catch(() => "");
      throw new Error(`OpenAI API error (${res.status}): ${errorText.slice(0, 240)}`);
    }

    const turn = await consumeOpenAiStream(res, (delta) => {
      finalReply += delta;
      onToken?.(delta);
    });

    if (turn.toolCalls.length === 0) {
      break;
    }

    messages.push({
      role: "assistant",
      content: turn.content || null,
      tool_calls: turn.toolCalls,
    });

    for (const call of turn.toolCalls) {
      let parsedArgs = {};
      try {
        parsedArgs = call.function.arguments ? JSON.parse(call.function.arguments) : {};
      } catch {
        parsedArgs = {};
      }

      const outcome = await handleToolCall(call.function.name, parsedArgs, { fetchImpl });
      if (outcome.kind === "client_action" && outcome.clientAction) {
        collectedActions.push(outcome.clientAction);
        onAction?.(outcome.clientAction);
      }

      messages.push({
        role: "tool",
        tool_call_id: call.id,
        content: JSON.stringify(outcome.result),
      });
    }
  }

  return {
    reply: finalReply.trim(),
    actions: collectedActions,
    mode: "openai",
  };
}
