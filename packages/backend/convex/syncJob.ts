import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { ActionCtx } from "./_generated/server";
import { collectsAlways } from "./activity";
import { type MonitorConfig, newId, sendCheckIn, sendEvent } from "./sentry";
import { isSuperseded, type Notify } from "./syncHealth";
import { isStaticJob, STATIC_JOBS, type SyncJob } from "./syncSchedules";
import {
  TranzyConfigError,
  TranzyContractError,
  TranzyUpstreamError,
} from "./tranzy/lib";

// Who alerts for what (everything else is a diagnostic tagged notify:"false"):
// - static jobs: their Sentry cron monitor, from the check-ins below;
// - realtime jobs running but failing: the incident kept in syncHealth;
// - realtime jobs not running at all: the realtime-health monitor.

export type SyncResult = {
  outcome: "accepted" | "degraded" | "idle";
  reason?: string;
  count?: number;
};

// Only the native crons pass `scheduled: true`; a manual `convex run` never
// checks in to a monitor and skips the realtime activity gate.
export const syncArgs = { scheduled: v.optional(v.boolean()) };

// What a handler knows about its run: `startedAt` identifies it to every
// sync write (see syncHealth.begin).
export type SyncRun = { startedAt: number };

type Problem = {
  kind: "upstream" | "degraded" | "contract" | "config" | "bug";
  fingerprint: string[];
};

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

function monitorConfig(job: SyncJob): MonitorConfig | undefined {
  if (!isStaticJob(job)) return undefined;
  const { cronspec, maxRuntimeMinutes, failureThreshold } = STATIC_JOBS[job];
  return {
    schedule: { type: "crontab", value: cronspec },
    checkin_margin: 5,
    max_runtime: maxRuntimeMinutes,
    failure_issue_threshold: failureThreshold,
    recovery_threshold: 1,
    timezone: "UTC",
  };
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
    const config = scheduled ? monitorConfig(job) : undefined;
    const checkInId = newId();
    // not awaited before the work: a slow Sentry never delays the sync
    const inProgress =
      config &&
      sendCheckIn({
        check_in_id: checkInId,
        monitor_slug: job,
        status: "in_progress",
        monitor_config: config,
      });
    const finish = async (status: "ok" | "error") => {
      if (!config) return;
      await inProgress;
      await sendCheckIn({
        check_in_id: checkInId,
        monitor_slug: job,
        status,
        duration: (Date.now() - startedAt) / 1000,
      });
    };

    let result: SyncResult;
    try {
      await ctx.runMutation(internal.syncHealth.begin, { job, startedAt });
      result = await handler(ctx, { startedAt });
    } catch (error) {
      // the replacement (usually a manual run) never checks in, so the
      // scheduled slot can't claim a success it didn't see
      if (isSuperseded(error)) {
        console.warn(`${job}: a newer run took over, this one stopped writing`);
        await finish("error");
        return { outcome: "idle", reason: "superseded" };
      }
      console.error(`${job} failed:`, error);
      const problem = classify(job, error);
      const notify = await recordHealth(ctx, job, startedAt, "failed", problem);
      await Promise.all([
        report(job, notify, problem, `${job} failed`, error),
        finish("error"),
      ]);
      throw error;
    }

    if (result.outcome === "idle") return result;
    if (result.outcome === "degraded") {
      console.warn(`${job} degraded:`, result.reason);
      const problem: Problem = {
        kind: "degraded",
        fingerprint: ["sync-degraded", job],
      };
      const notify = await recordHealth(
        ctx,
        job,
        startedAt,
        "degraded",
        problem,
      );
      await Promise.all([
        report(job, notify, problem, `${job} degraded: ${result.reason}`),
        finish("error"),
      ]);
      return result;
    }

    const notify = await recordHealth(ctx, job, startedAt, "accepted");
    await Promise.all([report(job, notify, null, ""), finish("ok")]);
    return result;
  };
}
