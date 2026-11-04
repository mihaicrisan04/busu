import { internal } from "./_generated/api";
import {
  internalAction,
  internalQuery,
  type QueryCtx,
} from "./_generated/server";
import { CLIENT_IDLE_MS, collectsAlways } from "./activity";
import { serviceHoursStart } from "./calendar";
import { newId, sendCheckIn } from "./sentry";
import { healthRow } from "./syncHealth";
import { syncArgs } from "./syncJob";
import type { RealtimeJob } from "./syncSchedules";
import { storedThrottle } from "./tranzy/usage";

// Owns "the realtime jobs aren't running": while they should run, a job with
// no accepted run within its allowance (counted from when they should have
// started) and no recently failing incident means its cron stopped. Failing runs
// are left to the job's own incident. Checks in ok while idle too, so a dead
// checker still shows up as a missed check-in.
const ALLOWANCE_MS: Record<RealtimeJob, number> = {
  "sync-vehicles": 3 * 60_000,
  "sync-trips": 15 * 60_000,
};
const RECENT_FAILURE_MS = 10 * 60_000;

// Better Stack heartbeat: pinged only when nothing is stale, so a dead backend,
// a dead cron and a stalled feed all end the same way, as a missed ping.
async function pingHeartbeat() {
  const url = process.env.HEARTBEAT_URL;
  if (!url) return;
  try {
    await fetch(url, { signal: AbortSignal.timeout(3_000) });
  } catch (error) {
    console.error("heartbeat ping failed:", error);
  }
}

// Since when the realtime jobs should be running, or null while they may
// idle: since clients came back, or since service hours began on a deployment
// that collects always and hasn't run out of Tranzy budget.
async function expectedSince(ctx: QueryCtx, now: number) {
  const starts: number[] = [];
  const activity = await ctx.db.query("clientActivity").first();
  if (activity && now - activity.lastSeenAt < CLIENT_IDLE_MS) {
    starts.push(activity.activatedAt ?? activity.lastSeenAt);
  }
  if (collectsAlways(now) && (await storedThrottle(ctx, now)) !== "off") {
    starts.push(serviceHoursStart(now));
  }
  return starts.length > 0 ? Math.min(...starts) : null;
}

export const staleJobs = internalQuery({
  args: {},
  handler: async (ctx): Promise<string[]> => {
    const now = Date.now();
    const since = await expectedSince(ctx, now);
    if (since === null) return [];

    const stale: string[] = [];
    for (const job of Object.keys(ALLOWANCE_MS) as RealtimeJob[]) {
      const health = await healthRow(ctx, job);
      const failingNow =
        health?.incidentOpen === true &&
        health.lastOutcome !== "accepted" &&
        now - (health.lastOutcomeAt ?? 0) < RECENT_FAILURE_MS;
      const freshSince = Math.max(health?.lastAcceptedAt ?? 0, since);
      if (!failingNow && now - freshSince > ALLOWANCE_MS[job]) stale.push(job);
    }
    return stale;
  },
});

export const check = internalAction({
  args: syncArgs,
  handler: async (ctx, { scheduled = false }): Promise<string[]> => {
    const stale = await ctx.runQuery(internal.realtimeHealth.staleJobs, {});
    if (stale.length > 0) console.warn("realtime jobs not running:", stale);
    if (scheduled) {
      if (stale.length === 0) await pingHeartbeat();
      await sendCheckIn({
        check_in_id: newId(),
        monitor_slug: "realtime-health",
        status: stale.length > 0 ? "error" : "ok",
        monitor_config: {
          schedule: { type: "interval", value: 5, unit: "minute" },
          checkin_margin: 5,
          max_runtime: 1,
          failure_issue_threshold: 1,
          recovery_threshold: 1,
          timezone: "UTC",
        },
      });
    }
    return stale;
  },
});
