import { MINUTE, RateLimiter } from "@convex-dev/rate-limiter";
import { v } from "convex/values";
import { components, internal } from "./_generated/api";
import { type ActionCtx, internalMutation } from "./_generated/server";

// One caller's IP can carry many people (an assistant's server, a campus
// network) and IPs can be spoofed: the per-client bucket stops a noisy caller,
// the global one guards the vps. /live.json sits behind the CDN, which asks
// once every few seconds per region, so its limits only bite callers going around it.
const rateLimiter = new RateLimiter(components.rateLimiter, {
  mcpGlobal: {
    kind: "token bucket",
    rate: 1200,
    period: MINUTE,
    capacity: 300,
    shards: 4,
  },
  mcpPerClient: {
    kind: "token bucket",
    rate: 120,
    period: MINUTE,
    capacity: 60,
  },
  liveGlobal: {
    kind: "token bucket",
    rate: 300,
    period: MINUTE,
    capacity: 60,
  },
  livePerClient: {
    kind: "token bucket",
    rate: 30,
    period: MINUTE,
    capacity: 15,
  },
});

// clients share 1024 buckets: rotating spoofed IPs can't grow the table past that
const CLIENT_BUCKETS = 1024;

function bucketOf(client: string) {
  let hash = 0;
  for (const char of client) hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  return String(hash % CLIENT_BUCKETS);
}

const surface = v.union(v.literal("mcp"), v.literal("live"));

// The caller's own bucket is checked before anything is spent, so a caller
// over its limit can't drain the global bucket for everyone else. Global is
// spent next, so a flood it already rejects writes nothing per client.
export const take = internalMutation({
  args: { surface, client: v.string(), count: v.number() },
  handler: async (ctx, { surface, client, count }) => {
    const mine = { key: bucketOf(client), count };
    const allowed = await rateLimiter.check(ctx, `${surface}PerClient`, mine);
    if (!allowed.ok) return { ok: false, retryAfter: allowed.retryAfter };
    const global = await rateLimiter.limit(ctx, `${surface}Global`, { count });
    if (!global.ok) return { ok: false, retryAfter: global.retryAfter };
    await rateLimiter.limit(ctx, `${surface}PerClient`, mine);
    return { ok: true, retryAfter: 0 };
  },
});

// the first X-Forwarded-For hop is the caller as the vps proxy saw it: for
// requests through busu-cluj.app that is a Cloudflare egress address
const clientOf = (request: Request) =>
  request.headers.get("x-forwarded-for")?.split(",")[0]?.trim() ||
  request.headers.get("x-real-ip") ||
  "unknown";

// Seconds the caller has to wait, or 0 when the request may go ahead. A burst
// hard enough to make the limiter's own writes conflict is over the limit too.
export async function secondsToWait(
  ctx: ActionCtx,
  surface: "mcp" | "live",
  request: Request,
  count = 1,
) {
  const limit = await ctx
    .runMutation(internal.limits.take, {
      surface,
      client: clientOf(request),
      count,
    })
    .catch(() => ({ ok: false, retryAfter: 1000 }));
  return limit.ok ? 0 : Math.max(1, Math.ceil(limit.retryAfter / 1000));
}
