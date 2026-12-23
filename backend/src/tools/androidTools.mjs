import { evaluateMathExpression } from "./calculatorTool.mjs";
import { fetchWeather } from "./weatherTool.mjs";
import { searchWeb } from "./webSearchTool.mjs";

export const ANDROID_SENSITIVE_ACTIONS = new Set([
  "make_call",
  "send_message",
  "send_email",
  "delete_data",
  "payment_action",
]);

/**
 * OpenAI tool schemas exposed to the reasoning model.
 */
export const MUSE_TOOL_DEFINITIONS = [
  {
    type: "function",
    function: {
      name: "execute_android_action",
      description:
        "Execute a real Android device action on the user's phone (open apps, control volume/flashlight/media, alarms/timers/reminders, battery check, read notifications, contacts, calls, messages, settings).",
      parameters: {
        type: "object",
        properties: {
          actionType: {
            type: "string",
            enum: [
              "open_app",
              "open_settings",
              "volume_up",
              "volume_down",
              "volume_set",
              "flashlight_on",
              "flashlight_off",
              "media_play_pause",
              "media_next",
              "media_previous",
              "set_alarm",
              "set_timer",
              "create_reminder",
              "check_battery",
              "read_notifications",
              "search_contacts",
              "make_call",
              "send_message",
            ],
          },
          target: {
            type: "string",
            description: "App name/package, contact name, settings panel, or query.",
          },
          text: {
            type: "string",
            description: "Message body, reminder title, or alarm label.",
          },
          value: {
            type: "number",
            description: "Numeric value such as volume percentage, timer seconds, or hour.",
          },
          extra: {
            type: "number",
            description: "Optional secondary numeric value such as alarm minute.",
          },
          requiresConfirmation: {
            type: "boolean",
            description: "True for sensitive actions like calling or sending messages.",
          },
        },
        required: ["actionType"],
      },
    },
  },
  {
    type: "function",
    function: {
      name: "inspect_or_act_on_screen",
      description:
        "Use Android Accessibility Service to read visible screen content, explain the active UI, fill a field, or tap/scroll inside the current app.",
      parameters: {
        type: "object",
        properties: {
          operation: {
            type: "string",
            enum: ["read_screen", "explain_screen", "click_text", "fill_field", "scroll_down", "scroll_up"],
          },
          targetText: {
            type: "string",
            description: "Visible button, label, or field hint text.",
          },
          inputText: {
            type: "string",
            description: "Text to fill when operation is fill_field.",
          },
          requiresConfirmation: {
            type: "boolean",
            description: "True if clicking/submitting could send data, delete items, or make purchases.",
          },
        },
        required: ["operation"],
      },
    },
  },
  {
    type: "function",
    function: {
      name: "get_weather",
      description: "Get real-time weather temperature, condition, humidity, and wind for a city.",
      parameters: {
        type: "object",
        properties: {
          city: { type: "string", description: "City name, e.g. Delhi, Mumbai, Bengaluru" },
        },
        required: ["city"],
      },
    },
  },
  {
    type: "function",
    function: {
      name: "web_search",
      description: "Search the web for factual information, definitions, news topics, or research.",
      parameters: {
        type: "object",
        properties: {
          query: { type: "string", description: "Search query" },
        },
        required: ["query"],
      },
    },
  },
  {
    type: "function",
    function: {
      name: "calculate",
      description: "Evaluate mathematical expressions accurately.",
      parameters: {
        type: "object",
        properties: {
          expression: { type: "string", description: "Arithmetic expression, e.g. (125 * 18) / 100" },
        },
        required: ["expression"],
      },
    },
  },
];

/**
 * Executes server-side tools directly and converts Android device tools into structured
 * client action commands that the Android device executes securely.
 */
export async function handleToolCall(name, args = {}, deps = {}) {
  if (name === "calculate") {
    try {
      return { kind: "server_result", result: evaluateMathExpression(args.expression) };
    } catch (err) {
      return { kind: "server_result", result: { error: err.message } };
    }
  }

  if (name === "get_weather") {
    try {
      const weather = await fetchWeather(args.city, deps.fetchImpl);
      return { kind: "server_result", result: weather };
    } catch (err) {
      return { kind: "server_result", result: { error: err.message } };
    }
  }

  if (name === "web_search") {
    try {
      const search = await searchWeb(args.query, deps.fetchImpl);
      return { kind: "server_result", result: search };
    } catch (err) {
      return { kind: "server_result", result: { error: err.message } };
    }
  }

  if (name === "execute_android_action") {
    const mustConfirm =
      Boolean(args.requiresConfirmation) || ANDROID_SENSITIVE_ACTIONS.has(args.actionType);
    const clientAction = {
      type: "android_action",
      actionType: args.actionType,
      target: args.target || null,
      text: args.text || null,
      value: args.value ?? null,
      extra: args.extra ?? null,
      requiresConfirmation: mustConfirm,
    };
    return {
      kind: "client_action",
      clientAction,
      result: {
        queuedOnDevice: true,
        requiresConfirmation: mustConfirm,
        action: clientAction,
      },
    };
  }

  if (name === "inspect_or_act_on_screen") {
    const mustConfirm = Boolean(args.requiresConfirmation);
    const clientAction = {
      type: "accessibility_action",
      operation: args.operation,
      targetText: args.targetText || null,
      inputText: args.inputText || null,
      requiresConfirmation: mustConfirm,
    };
    return {
      kind: "client_action",
      clientAction,
      result: {
        queuedOnDevice: true,
        requiresConfirmation: mustConfirm,
        action: clientAction,
      },
    };
  }

  return { kind: "server_result", result: { error: `Unknown tool: ${name}` } };
}
