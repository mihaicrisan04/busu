import { internal } from "./_generated/api";
import { internalAction, internalQuery } from "./_generated/server";
import { pingHeartbeat } from "./realtimeHealth";
import { healthRow } from "./syncHealth";
import { syncArgs } from "./syncJob";
import { STATIC_JOBS, type StaticJob } from "./syncSchedules";

// Owns every alert for the static jobs: one with no accepted run within its
// allowance is failing, degraded or not running at all. It doesn't matter
// which, because in all three cases its data is getting old.
export const staleJobs = internalQuery({
  args: {},
  handler: async (ctx): Promise<StaticJob[]> => {
    const now = Date.now();
    const stale: StaticJob[] = [];
    for (const job of Object.keys(STATIC_JOBS) as StaticJob[]) {
      const health = await healthRow(ctx, job);
      const age = now - (health?.lastAcceptedAt ?? 0);
      if (age > STATIC_JOBS[job].staleAfterMinutes * 60_000) stale.push(job);
    }
    return stale;
  },
});

export const check = internalAction({
  args: syncArgs,
  handler: async (ctx, { scheduled = false }): Promise<StaticJob[]> => {
    const stale = await ctx.runQuery(internal.staticHealth.staleJobs, {});
    if (stale.length > 0) console.warn("static jobs out of date:", stale);
    else if (scheduled) await pingHeartbeat(process.env.SYNC_HEARTBEAT_URL);
    return stale;
  },
});
