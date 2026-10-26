import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { syncOutcomeValidator } from "./validators/syncOutcome";

// Written once per run, before any telemetry, so Sentry being slow or down
// never loses the record. A run that finishes after a newer one started is
// stale and ignored. `consecutiveFailures` counts every run since the last
// accepted one, degraded included.
export const record = internalMutation({
  args: {
    job: v.string(),
    startedAt: v.number(),
    outcome: syncOutcomeValidator,
  },
  handler: async (ctx, { job, startedAt, outcome }): Promise<null> => {
    const existing = await ctx.db
      .query("syncHealth")
      .withIndex("by_job", (q) => q.eq("job", job))
      .unique();
    if (existing && existing.lastAttemptStartedAt > startedAt) return null;

    const accepted = outcome === "accepted";
    const fields = {
      lastAttemptStartedAt: startedAt,
      lastOutcome: outcome,
      lastAcceptedAt: accepted ? startedAt : existing?.lastAcceptedAt,
      consecutiveFailures: accepted
        ? 0
        : (existing?.consecutiveFailures ?? 0) + 1,
      failureSince: accepted
        ? undefined
        : (existing?.failureSince ?? startedAt),
    };
    if (existing) await ctx.db.patch(existing._id, fields);
    else await ctx.db.insert("syncHealth", { job, ...fields });
    return null;
  },
});
