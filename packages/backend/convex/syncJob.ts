import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { ActionCtx } from "./_generated/server";
import { collectsAlways } from "./activity";
import { sendEvent } from "./sentry";
import { isSuperseded, type Notify, type Problem } from "./syncHealth";
import { isStaticJob, type SyncJob } from "./syncSchedules";
import {
  TranzyConfigError,
  TranzyContractError,
  TranzyUpstreamError,
} from "./tranzy/lib";

// Who alerts for what (everything else is a diagnostic tagged notify:"false"):
// - static jobs: the static-health heartbeat (staticHealth.ts);
// - realtime jobs running but failing: the incident kept in syncHealth;
// - realtime jobs not running at all: the realtime-health heartbeat.

export type SyncResult = {
  outcome: "accepted" | "degraded" | "idle";
  reason?: string;
  count?: number;
};

// Only the native crons pass `scheduled: true`; a manual `convex run` never
// pings a heartbeat and skips the realtime activity gate.
export const syncArgs = { scheduled: v.optional(v.boolean()) };

// What a handler knows about its run: `startedAt` identifies it to every
// sync write (see syncHealth.begin).
export type SyncRun = { startedAt: number };

// Diagnostics from realtime jobs could otherwise repeat every 20s. Best-effort:
// module state lives as long as the isolate does.
const DIAGNOSTIC_EVERY_MS = 30 * 60_000;
const lastDiagnosticAt = new Map<string, number>();

function throttled(key: string): boolean {
  const now = Date.now();
  if (now - (lastDiagnosticAt.get(key) ?? 0) < DIAGNOSTIC_EVERY_MS) return true;
  lastDiagnosticAt.set(key, now);
  return false;
}

function classify(job: SyncJob, error: unknown): Problem {
  if (error instanceof TranzyContractError) {
    return {
      kind: "contract",
      fingerprint: ["sync-contract", error.endpoint, error.field],
    };
  }
  if (error instanceof TranzyConfigError) {
    return { kind: "config", fingerprint: ["sync-config", job] };
  }
  if (error instanceof TranzyUpstreamError) {
    return { kind: "upstream", fingerprint: ["sync-upstream", job] };
  }
  const name = error instanceof Error ? error.name : "Error";
  return { kind: "bug", fingerprint: ["sync-bug", job, name] };
}

async function recordHealth(
  ctx: ActionCtx,
  job: SyncJob,
  startedAt: number,
  outcome: "accepted" | "degraded" | "failed",
  problem?: Problem,
): Promise<Notify> {
  try {
    return await ctx.runMutation(internal.syncHealth.record, {
      job,
      startedAt,
      outcome,
      problem,
    });
  } catch (error) {
    console.error(`${job}: recording sync health failed:`, error);
    return null;
  }
}

function report(
  job: SyncJob,
  notify: Notify,
  problem: Problem | null,
  message: string,
  error?: unknown,
) {
  const err = error instanceof Error ? error : undefined;
  const body = {
    message: { formatted: message },
    exception: err && { values: [{ type: err.name, value: err.message }] },
    extra: err && { stack: err.stack },
    tags: {
      job,
      ...(problem && { problem: problem.kind }),
      ...(error instanceof TranzyUpstreamError &&
        error.quota && { quota: "true" }),
    },
  };

  if (notify?.kind === "recover") {
    return sendEvent({
      ...body,
      level: "info",
      message: { formatted: `${job} recovered` },
      fingerprint: notify.fingerprint,
    });
  }
  if (notify && problem) {
    const warning = problem.kind === "upstream" || problem.kind === "degraded";
    return sendEvent({
      ...body,
      level: warning ? "warning" : "error",
      fingerprint: notify.fingerprint,
    });
  }
  if (!problem || throttled(problem.fingerprint.join("|"))) return;
  return sendEvent({
    ...body,
    level: error ? "error" : "warning",
    fingerprint: problem.fingerprint,
    tags: { ...body.tags, notify: "false" },
  });
}

/** Wraps a sync action's handler. Scheduled realtime runs skip everything
 * while no client is active, unless the deployment collects always and the
 * day's Tranzy budget allows it. Every other run marks its start, persists its
 * outcome first, then reports it per the ownership above; failures still
 * throw. A run replaced by a newer one mid-way writes nothing and reports
 * nothing. */
export function syncJob(
  job: SyncJob,
  handler: (ctx: ActionCtx, run: SyncRun) => Promise<SyncResult>,
): (ctx: ActionCtx, args: { scheduled?: boolean }) => Promise<SyncResult> {
  return async (ctx, { scheduled = false }) => {
    if (
      scheduled &&
      !isStaticJob(job) &&
      !(await ctx.runQuery(internal.activity.isClientActive, {})) &&
      !(
        collectsAlways(Date.now()) &&
        (await ctx.runMutation(internal.tranzy.usage.alwaysOnAllowed, { job }))
      )
    ) {
      return { outcome: "idle" };
    }

    const startedAt = Date.now();

    // persists the outcome first, then reports it
    const settle = async (
      outcome: "accepted" | "degraded" | "failed",
      problem: Problem | null,
      message: string,
      error?: unknown,
    ) => {
      const notify = await recordHealth(
        ctx,
        job,
        startedAt,
        outcome,
        problem ?? undefined,
      );
      await report(job, notify, problem, message, error);
    };

    let result: SyncResult;
    try {
      await ctx.runMutation(internal.syncHealth.begin, { job, startedAt });
      result = await handler(ctx, { startedAt });
    } catch (error) {
      if (isSuperseded(error)) {
        console.warn(`${job}: a newer run took over, this one stopped writing`);
        return { outcome: "idle", reason: "superseded" };
      }
      console.error(`${job} failed:`, error);
      await settle("failed", classify(job, error), `${job} failed`, error);
      throw error;
    }

    if (result.outcome === "idle") return result;
    if (result.outcome === "degraded") {
      console.warn(`${job} degraded:`, result.reason);
      await settle(
        "degraded",
        { kind: "degraded", fingerprint: ["sync-degraded", job] },
        `${job} degraded: ${result.reason}`,
      );
      return result;
    }

    await settle("accepted", null, "");
    return result;
  };
}
