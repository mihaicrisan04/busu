import { v } from "convex/values";
import { internal } from "./_generated/api";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
  mutation,
} from "./_generated/server";
import { inServiceHours } from "./calendar";
import { hasLiveActivities } from "./liveActivities";
import { healthRow } from "./syncHealth";

// how long after the last heartbeat the realtime sync jobs keep fetching
export const CLIENT_IDLE_MS = 5 * 60_000;

// vehicles sync every 20s while anyone is active; older than this, positions
// are from before the sync went idle
const POSITIONS_STALE_MS = 60_000;

// Heartbeats closer together than this don't touch the activity row, so a
// crowd of clients costs at most one write a minute. Idle detection can then
// fire up to this much before CLIENT_IDLE_MS after the last real heartbeat.
const HEARTBEAT_WRITE_MS = 60_000;

async function recordHeartbeat(ctx: MutationCtx, now: number) {
  const existing = await ctx.db.query("clientActivity").first();
  const idle = !existing || now - existing.lastSeenAt >= CLIENT_IDLE_MS;
  if (idle) await syncVehiclesNow(ctx, now);
  if (!existing) {
    await ctx.db.insert("clientActivity", {
      lastSeenAt: now,
      activatedAt: now,
    });
    return;
  }
  if (now - existing.lastSeenAt < HEARTBEAT_WRITE_MS) return;
  await ctx.db.patch(existing._id, {
    lastSeenAt: now,
    activatedAt: idle ? now : (existing.activatedAt ?? existing.lastSeenAt),
  });
}

// The heartbeat that ends an idle stretch fetches vehicles at once: the next
// cron tick is up to 20s away. Not if the sync ran in the last minute, for a
// Live Activity or a deployment that collects always. A fetch thus only ever
// follows skipped ticks, so waking over and over costs no more Tranzy requests
// than staying active.
async function syncVehiclesNow(ctx: MutationCtx, now: number) {
  const health = await healthRow(ctx, "sync-vehicles");
  if (health && now - health.lastAttemptStartedAt <= POSITIONS_STALE_MS) return;
  await ctx.scheduler.runAfter(0, internal.tranzy.vehicles.fetchVehicles, {});
}

// clients call this on app-foreground and every ~60s while active
export const heartbeat = mutation({
  args: {},
  returns: v.null(),
  handler: async (ctx): Promise<null> => {
    await recordHeartbeat(ctx, Date.now());
    return null;
  },
});

async function positionsStale(ctx: MutationCtx, now: number) {
  const lastAcceptedAt = (await healthRow(ctx, "sync-vehicles"))
    ?.lastAcceptedAt;
  return (
    lastAcceptedAt === undefined || now - lastAcceptedAt > POSITIONS_STALE_MS
  );
}

// A heartbeat that also says whether positions were stale, so a widget knows
// to wait one sync tick before reading arrivals.
export const wake = mutation({
  args: {},
  returns: v.object({ wasIdle: v.boolean() }),
  handler: async (ctx): Promise<{ wasIdle: boolean }> => {
    const now = Date.now();
    const wasIdle = await positionsStale(ctx, now);
    await recordHeartbeat(ctx, now);
    return { wasIdle };
  },
});

// The MCP server's wake: the same answer, as a boolean.
export const wakeForAssistant = internalMutation({
  args: {},
  handler: async (ctx): Promise<boolean> => {
    const now = Date.now();
    const stale = await positionsStale(ctx, now);
    await recordHeartbeat(ctx, now);
    return stale;
  },
});

// A deployment collecting trip history (env ETA_COLLECT_ALWAYS=1) runs the
// realtime jobs all through service hours, client or not.
export const collectsAlways = (now: number) =>
  process.env.ETA_COLLECT_ALWAYS === "1" && inServiceHours(now);

// Live Activities count as clients: their pushes need the vehicles sync.
export const isClientActive = internalQuery({
  args: {},
  handler: async (ctx): Promise<boolean> => {
    const now = Date.now();
    const activity = await ctx.db.query("clientActivity").first();
    return (
      (activity !== null && now - activity.lastSeenAt < CLIENT_IDLE_MS) ||
      (await hasLiveActivities(ctx, now))
    );
  },
});
