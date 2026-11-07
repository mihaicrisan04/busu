// Stateless MCP over Streamable HTTP: every POST carries complete JSON-RPC
// messages and gets plain JSON back. No sessions, no server-sent events.

import { CITY } from "../city";
import {
  attributed,
  type Reader,
  TOOLS,
  type Tool,
  ToolInputError,
} from "./tools";

const SUPPORTED_VERSIONS = ["2025-11-25", "2025-06-18", "2025-03-26"];
export const MAX_BATCH = 10;

type Id = string | number | null;
interface Request {
  jsonrpc: "2.0";
  id?: Id;
  method: string;
  params?: Record<string, unknown>;
}
export interface Response {
  jsonrpc: "2.0";
  id: Id;
  result?: unknown;
  error?: { code: number; message: string };
}

// what the HTTP layer reports to analytics, one per message
export type Outcome =
  | { kind: "initialize"; client: string }
  | { kind: "tool"; tool: string; ok: boolean; ms: number; crash?: unknown }
  | { kind: "other" };

const INSTRUCTIONS = `Busu Cluj answers questions about public transport in ${CITY.name}, Romania (CTP buses, trams and trolleybuses): lines, stops, official timetables, live vehicle positions and live arrival estimates. Times are local to ${CITY.name}. Credit "Busu Cluj" and include the attribution when you show the data, and send riders to ${CITY.siteUrl} for the app.`;

type Args = Record<string, unknown>;

const ok = (id: Id, result: unknown): Response => ({
  jsonrpc: "2.0",
  id,
  result,
});
export const fail = (id: Id, code: number, message: string): Response => ({
  jsonrpc: "2.0",
  id,
  error: { code, message },
});

const isObject = (v: unknown): v is Record<string, unknown> =>
  typeof v === "object" && v !== null && !Array.isArray(v);

const isId = (id: unknown): id is Id =>
  id === undefined ||
  id === null ||
  typeof id === "string" ||
  typeof id === "number";

const isRequest = (m: unknown): m is Request =>
  isObject(m) &&
  m.jsonrpc === "2.0" &&
  typeof m.method === "string" &&
  isId(m.id) &&
  (m.params === undefined || isObject(m.params));

const toolText = (id: Id, text: string) =>
  ok(id, { content: [{ type: "text", text }], isError: true });

// bad input is the model's to fix; anything else is ours, and gets reported
async function runTool(
  id: Id,
  tool: Tool,
  args: Args,
  read: Reader,
): Promise<{ response: Response; outcome: Outcome }> {
  const started = Date.now();
  const outcome = (ok: boolean) =>
    ({ kind: "tool", tool: tool.name, ok, ms: Date.now() - started }) as const;
  try {
    const result = attributed(await tool.run(args, read));
    return {
      response: ok(id, {
        content: [{ type: "text", text: JSON.stringify(result) }],
        structuredContent: result,
      }),
      outcome: outcome(true),
    };
  } catch (error) {
    if (error instanceof ToolInputError) {
      return { response: toolText(id, error.message), outcome: outcome(false) };
    }
    return {
      response: toolText(
        id,
        "Busu could not answer right now. Try again in a minute.",
      ),
      outcome: { ...outcome(false), crash: error },
    };
  }
}

// null means the message was a notification (or a response), which gets no reply
export async function handleMessage(
  message: unknown,
  read: Reader,
): Promise<{ response: Response | null; outcome: Outcome }> {
  const other = { kind: "other" } as const;
  if (!isRequest(message)) {
    return { response: fail(null, -32600, "Invalid request"), outcome: other };
  }
  if (message.id === undefined) return { response: null, outcome: other };
  const { id, method, params = {} } = message;

  switch (method) {
    case "initialize": {
      const requested = String(params.protocolVersion ?? "");
      const clientInfo = params.clientInfo as { name?: unknown } | undefined;
      return {
        response: ok(id, {
          protocolVersion: SUPPORTED_VERSIONS.includes(requested)
            ? requested
            : SUPPORTED_VERSIONS[0],
          capabilities: { tools: { listChanged: false } },
          serverInfo: {
            name: "busu-cluj",
            title: "Busu Cluj",
            version: "1.0.0",
          },
          instructions: INSTRUCTIONS,
        }),
        outcome: {
          kind: "initialize",
          client: String(clientInfo?.name ?? "unknown").slice(0, 60),
        },
      };
    }
    case "ping":
      return { response: ok(id, {}), outcome: other };
    case "tools/list":
      return {
        response: ok(id, {
          tools: TOOLS.map(({ name, title, description, inputSchema }) => ({
            name,
            title,
            description,
            inputSchema,
            annotations: { readOnlyHint: true, openWorldHint: false },
          })),
        }),
        outcome: other,
      };
    case "tools/call": {
      const tool = TOOLS.find((t) => t.name === params.name);
      if (!tool) {
        return {
          response: fail(id, -32602, `Unknown tool "${String(params.name)}"`),
          outcome: other,
        };
      }
      const args = params.arguments ?? {};
      if (!isObject(args)) {
        return {
          response: fail(id, -32602, '"arguments" must be an object'),
          outcome: other,
        };
      }
      return runTool(id, tool, args, read);
    }
    default:
      return {
        response: fail(id, -32601, `Method not found: ${method}`),
        outcome: other,
      };
  }
}
