import { api, internal } from "../_generated/api";
import { type ActionCtx, httpAction } from "../_generated/server";
import { sendEvent } from "../sentry";
import { fail, handleMessage, MAX_BATCH, type Outcome } from "./protocol";
import type { Reader } from "./tools";
import { recordUsage } from "./usage";

const MAX_BODY_BYTES = 64 * 1024;

const CORS = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers":
    "Content-Type, Accept, Authorization, Mcp-Protocol-Version, Mcp-Session-Id",
};

const json = (
  body: unknown,
  status = 200,
  headers: Record<string, string> = {},
) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", ...CORS, ...headers },
  });

// the first X-Forwarded-For hop is the caller as Vercel or the proxy saw it
const clientOf = (request: Request) =>
  request.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ||
  request.headers.get("x-real-ip") ||
  "unknown";

const readerFor = (ctx: ActionCtx): Reader => ({
  routes: () => ctx.runQuery(api.queries.routes, {}),
  stops: () => ctx.runQuery(api.queries.allStops, {}),
  schedules: (routeShortName) =>
    ctx.runQuery(api.queries.routeSchedule, { routeShortName }),
  stopRoutes: (stopIds) => ctx.runQuery(api.queries.stopRoutes, { stopIds }),
  stopArrivals: (stopId) => ctx.runQuery(api.queries.stopArrivals, { stopId }),
  liveVehicles: () => ctx.runQuery(api.queries.liveVehicles, {}),
  wakeRealtime: () => ctx.runMutation(internal.activity.wakeForAssistant, {}),
  now: () => Date.now(),
});

function reportCrashes(outcomes: Outcome[]) {
  return Promise.all(
    outcomes.flatMap((o) =>
      o.kind === "tool" && o.crash !== undefined
        ? [
            sendEvent({
              level: "error",
              message: {
                formatted: `mcp ${o.tool} failed: ${String(o.crash)}`,
              },
              fingerprint: ["mcp", o.tool],
              tags: { job: "mcp", tool: o.tool },
            }),
          ]
        : [],
    ),
  );
}

export const mcpPost = httpAction(async (ctx, request) => {
  const body = await request.text();
  if (body.length > MAX_BODY_BYTES) {
    return json(fail(null, -32600, "Request too large"), 413);
  }
  let parsed: unknown;
  try {
    parsed = JSON.parse(body);
  } catch {
    return json(fail(null, -32700, "Parse error"), 400);
  }
  const messages = Array.isArray(parsed) ? parsed : [parsed];
  if (messages.length === 0 || messages.length > MAX_BATCH) {
    return json(fail(null, -32600, `Send 1 to ${MAX_BATCH} messages`), 400);
  }

  // a burst hard enough to make the limiter's own writes conflict is over the limit too
  const limit = await ctx
    .runMutation(internal.mcp.limits.take, {
      client: clientOf(request),
      count: messages.length,
    })
    .catch(() => ({ ok: false, retryAfter: 1000 }));
  if (!limit.ok) {
    const seconds = Math.max(1, Math.ceil(limit.retryAfter / 1000));
    return json(
      fail(null, -32000, `Too many requests, retry in ${seconds}s`),
      429,
      { "Retry-After": String(seconds) },
    );
  }

  const read = readerFor(ctx);
  // one broken message must not sink the rest of a batch
  const handled = await Promise.all(
    messages.map((m) =>
      handleMessage(m, read).catch((error) => ({
        response: fail(null, -32603, "Internal error"),
        outcome: {
          kind: "tool",
          tool: "unknown",
          ok: false,
          ms: 0,
          crash: error,
        } as const,
      })),
    ),
  );
  const outcomes = handled.map((h) => h.outcome);
  await Promise.all([recordUsage(outcomes), reportCrashes(outcomes)]);

  const responses = handled.flatMap((h) => (h.response ? [h.response] : []));
  if (responses.length === 0) {
    return new Response(null, { status: 202, headers: CORS });
  }
  return json(Array.isArray(parsed) ? responses : responses[0]);
});

export const mcpPreflight = httpAction(
  async () => new Response(null, { status: 204, headers: CORS }),
);

// no server-to-client stream: the spec's answer for that is 405
export const mcpGet = httpAction(
  async () =>
    new Response(null, {
      status: 405,
      headers: { ...CORS, Allow: "POST, OPTIONS" },
    }),
);
