import { ConvexError, v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import {
  internalMutation,
  type MutationCtx,
  type QueryCtx,
} from "./_generated/server";
import { isStaticJob, type SyncJob } from "./syncSchedules";
import { syncOutcomeValidator } from "./validators/syncOutcome";

const RENOTIFY_MS = 6 * 3_600_000;

export const healthRow = (ctx: QueryCtx, job: string) =>
  ctx.db
    .query("syncHealth")
    .withIndex("by_job", (q) => q.eq("job", job))
    .unique();

type HealthFields = Partial<Omit<Doc<"syncHealth">, "_id" | "_creationTime">>;

export async function patchHealth(
  ctx: MutationCtx,
  job: SyncJob,
  fields: HealthFields,
) {
  const row = await healthRow(ctx, job);
  if (row) await ctx.db.patch(row._id, fields);
  else {
    await ctx.db.insert("syncHealth", {
      job,
      lastAttemptStartedAt: 0,
      consecutiveFailures: 0,
      ...fields,
    });
  }
}

// Thrown by a sync write from a run that a newer run of the same job has
// replaced: its transaction rolls back and syncJob treats the run as idle.
export const SUPERSEDED = "superseded";

export const isSuperseded = (error: unknown) =>
  error instanceof ConvexError && error.data === SUPERSEDED;

// Every run marks its start before doing anything else. This, not the
// best-effort record at the end, is what orders runs: writes check they come
// from the newest run, and a pending destructive change is confirmed only by
// the run right after the one that proposed it.
export const begin = internalMutation({
  args: { job: v.string(), startedAt: v.number() },
  handler: async (ctx, { job, startedAt }): Promise<null> => {
    const row = await healthRow(ctx, job);
    if (row && row.lastAttemptStartedAt >= startedAt) {
      throw new ConvexError(SUPERSEDED);
    }
    if (row) {
      await ctx.db.patch(row._id, {
        previousAttemptStartedAt: row.lastAttemptStartedAt,
        lastAttemptStartedAt: startedAt,
      });
    } else {
      await ctx.db.insert("syncHealth", {
        job,
        lastAttemptStartedAt: startedAt,
        consecutiveFailures: 0,
      });
    }
    return null;
  },
});

// Called by every sync write: aborts it unless `runStartedAt` is still the
// newest run of `job`. Returns the job's health row.
export async function currentRun(
  ctx: MutationCtx,
  job: SyncJob,
  runStartedAt: number,
) {
  const health = await healthRow(ctx, job);
  if (health && health.lastAttemptStartedAt !== runStartedAt) {
    throw new ConvexError(SUPERSEDED);
  }
  return health;
}

// A destructive change proposed at `observedAt` is confirmable only by the
// very next run: nothing, not even an empty or failed run, may sit between.
export const proposedByPreviousRun = (
  health: Doc<"syncHealth"> | null,
  observedAt: number,
) => health?.previousAttemptStartedAt === observedAt;

const problemValidator = v.object({
  // upstream and degraded wait for a streak; contract, config and bug don't
  kind: v.union(
    v.literal("upstream"),
    v.literal("degraded"),
    v.literal("contract"),
    v.literal("config"),
    v.literal("bug"),
  ),
  fingerprint: v.array(v.string()),
});

function streakOpens(
  job: string,
  consecutiveFailures: number,
  failureSince: number,
  startedAt: number,
) {
  return job === "sync-vehicles"
    ? consecutiveFailures >= 3 && startedAt - failureSince >= 60_000
    : consecutiveFailures >= 2;
}

export type Notify = {
  kind: "open" | "renotify" | "recover";
  fingerprint: string[];
} | null;

// Written once per run, before any telemetry, so Sentry being slow or down
// never loses the record. A run that finishes after a newer one started is
// stale and ignored. `consecutiveFailures` counts every run since the last
// accepted one, degraded included. Realtime jobs also keep an incident here
// and get told when a run should notify.
export const record = internalMutation({
  args: {
    job: v.string(),
    startedAt: v.number(),
    outcome: syncOutcomeValidator,
    problem: v.optional(problemValidator),
  },
  handler: async (
    ctx,
    { job, startedAt, outcome, problem },
  ): Promise<Notify> => {
    const existing = await healthRow(ctx, job);
    if (existing && existing.lastAttemptStartedAt > startedAt) return null;

    const accepted = outcome === "accepted";
    const consecutiveFailures = accepted
      ? 0
      : (existing?.consecutiveFailures ?? 0) + 1;
    const failureSince = accepted
      ? undefined
      : (existing?.failureSince ?? startedAt);
    const fields: HealthFields = {
      lastAttemptStartedAt: startedAt,
      lastOutcome: outcome,
      lastOutcomeAt: startedAt,
      lastAcceptedAt: accepted ? startedAt : existing?.lastAcceptedAt,
      consecutiveFailures,
      failureSince,
    };

    let notify: Notify = null;
    const now = Date.now();
    if (!isStaticJob(job)) {
      const open = existing?.incidentOpen === true;
      if (accepted) {
        if (open) {
          notify = {
            kind: "recover",
            fingerprint: existing?.incidentFingerprint ?? [],
          };
          Object.assign(fields, {
            incidentOpen: false,
            incidentClass: undefined,
            incidentFingerprint: undefined,
            lastNotifiedAt: now,
          });
        }
      } else if (problem) {
        // one incident per job until it recovers: a failure whose details
        // change (another field, another error) stays a diagnostic in between
        if (open) {
          if (now - (existing?.lastNotifiedAt ?? 0) >= RENOTIFY_MS) {
            notify = {
              kind: "renotify",
              fingerprint: existing?.incidentFingerprint ?? problem.fingerprint,
            };
            fields.lastNotifiedAt = now;
          }
        } else if (
          problem.kind === "contract" ||
          problem.kind === "config" ||
          problem.kind === "bug" ||
          streakOpens(
            job,
            consecutiveFailures,
            failureSince ?? startedAt,
            startedAt,
          )
        ) {
          notify = { kind: "open", fingerprint: problem.fingerprint };
          Object.assign(fields, {
            incidentOpen: true,
            incidentClass: problem.kind,
            incidentFingerprint: problem.fingerprint,
            lastNotifiedAt: now,
          });
        }
      }
    }

    if (existing) await ctx.db.patch(existing._id, fields);
    else {
      await ctx.db.insert("syncHealth", {
        job,
        lastAttemptStartedAt: startedAt,
        lastOutcome: outcome,
        consecutiveFailures,
        ...fields,
      });
    }
    return notify;
  },
});
