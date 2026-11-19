import { MINUTE, RateLimiter } from "@convex-dev/rate-limiter";
import { v } from "convex/values";
import { components } from "../_generated/api";
import { internalMutation } from "../_generated/server";

// one assistant's server IP carries many people's chats, and IPs can be
// spoofed: the per-client bucket stops a noisy caller, the global one guards the vps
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
});

// clients share 1024 buckets: rotating spoofed IPs can't grow the table past that
const CLIENT_BUCKETS = 1024;

function bucketOf(client: string) {
  let hash = 0;
  for (const char of client) hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  return String(hash % CLIENT_BUCKETS);
}

// global first, so a flood the global bucket already rejects writes nothing per client
export const take = internalMutation({
  args: { client: v.string(), count: v.number() },
  handler: async (ctx, { client, count }) => {
    const global = await rateLimiter.limit(ctx, "mcpGlobal", { count });
    if (!global.ok) return { ok: false, retryAfter: global.retryAfter };
    const perClient = await rateLimiter.limit(ctx, "mcpPerClient", {
      key: bucketOf(client),
      count,
    });
    return perClient.ok
      ? { ok: true, retryAfter: 0 }
      : { ok: false, retryAfter: perClient.retryAfter };
  },
});
