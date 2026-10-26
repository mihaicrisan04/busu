import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { ActionCtx } from "./_generated/server";
import { STATIC_CRONSPECS, type SyncJob } from "./syncSchedules";
import type { PersistedOutcome } from "./validators/syncOutcome";

// A minimal Sentry client for the sync actions: events and cron check-ins,
// each one envelope POST. Sends nothing unless both SENTRY_DSN and
// SENTRY_ENVIRONMENT are set, so a deployment never reports under a guessed
// environment.

// Realtime jobs run every 20s; a Tranzy outage must not become 4000 events a
// day. Best-effort — module state lives as long as the isolate does.
const REPORT_EVERY_MS = 30 * 60_000;
const SEND_TIMEOUT_MS = 3_000;
const lastReportedAt = new Map<string, number>();

const cronspecs: Partial<Record<SyncJob, string>> = STATIC_CRONSPECS;

export type SyncResult = {
  outcome: "accepted" | "degraded" | "idle";
  reason?: string;
  count?: number;
};

// Only the native crons pass `scheduled: true`; a manual `convex run` never
// checks in to a monitor.
export const syncArgs = { scheduled: v.optional(v.boolean()) };

const eventId = () => crypto.randomUUID().replaceAll("-", "");

async function send(type: "event" | "check_in", payload: object) {
  const dsn = process.env.SENTRY_DSN;
  const environment = process.env.SENTRY_ENVIRONMENT;
  if (!dsn || !environment) return;
  try {
    const { protocol, host, username, pathname } = new URL(dsn);
    const body = [
      { dsn, sent_at: new Date().toISOString() },
      { type },
      { ...payload, environment },
    ]
      .map((line) => JSON.stringify(line))
      .join("\n");
    const response = await fetch(
      `${protocol}//${host}/api${pathname}/envelope/`,
      {
        method: "POST",
        headers: {
          "Content-Type": "application/x-sentry-envelope",
          "X-Sentry-Auth": `Sentry sentry_version=7, sentry_key=${username}, sentry_client=busu-convex/1.0`,
        },
        body,
        signal: AbortSignal.timeout(SEND_TIMEOUT_MS),
      },
    );
    if (!response.ok) {
      console.error(`Sentry rejected ${type}:`, response.status);
    }
  } catch (error) {
    console.error(`Sentry ${type} send failed:`, String(error));
  }
}

function throttled(key: string): boolean {
  const now = Date.now();
  if (now - (lastReportedAt.get(key) ?? 0) < REPORT_EVERY_MS) return true;
  lastReportedAt.set(key, now);
  return false;
}

// Diagnostic events carry `notify: "false"`: the job's cron monitor already
// owns the alert, and the event only adds detail for debugging.
async function captureEvent(
  throttleKey: string,
  job: SyncJob,
  notify: boolean,
  event: object,
) {
  if (throttled(throttleKey)) return;
  await send("event", {
    event_id: eventId(),
    timestamp: Date.now() / 1000,
    platform: "javascript",
    tags: notify ? { job } : { job, notify: "false" },
    ...event,
  });
}

function captureException(error: unknown, job: SyncJob, notify: boolean) {
  const err = error instanceof Error ? error : new Error(String(error));
  return captureEvent(`exception:${job}`, job, notify, {
    level: "error",
    exception: { values: [{ type: err.name, value: err.message }] },
    extra: { stack: err.stack },
  });
}

function captureDegraded(reason: string, job: SyncJob) {
  return captureEvent(`degraded:${job}:${reason}`, job, false, {
    level: "warning",
    message: { formatted: `${job} degraded: ${reason}` },
  });
}

async function checkIn(
  job: SyncJob,
  status: "ok" | "error",
  startedAt: number,
) {
  const cronspec = cronspecs[job];
  if (!cronspec) return;
  await send("check_in", {
    check_in_id: eventId(),
    monitor_slug: job,
    status,
    duration: (Date.now() - startedAt) / 1000,
    monitor_config: {
      schedule: { type: "crontab", value: cronspec },
      checkin_margin: 5,
      max_runtime: 15,
      timezone: "UTC",
    },
  });
}

async function recordHealth(
  ctx: ActionCtx,
  job: SyncJob,
  startedAt: number,
  outcome: PersistedOutcome,
) {
  try {
    await ctx.runMutation(internal.syncHealth.record, {
      job,
      startedAt,
      outcome,
    });
  } catch (error) {
    console.error(`${job}: recording sync health failed:`, error);
  }
}

/** Wraps a sync action's handler. Every run persists its outcome first, then
 * reports it: scheduled static jobs check in to their cron monitor, degraded
 * runs and failures send an event, and failures still throw. Idle runs (no
 * active client) record and report nothing. */
export function syncJob(
  job: SyncJob,
  handler: (ctx: ActionCtx, scheduled: boolean) => Promise<SyncResult>,
): (ctx: ActionCtx, args: { scheduled?: boolean }) => Promise<SyncResult> {
  return async (ctx, { scheduled = false }) => {
    const startedAt = Date.now();
    const monitored = scheduled && job in cronspecs;
    let result: SyncResult;
    try {
      result = await handler(ctx, scheduled);
    } catch (error) {
      console.error(`${job} failed:`, error);
      await recordHealth(ctx, job, startedAt, "failed");
      await Promise.all([
        captureException(error, job, !monitored),
        monitored && checkIn(job, "error", startedAt),
      ]);
      throw error;
    }

    if (result.outcome === "idle") return result;
    await recordHealth(ctx, job, startedAt, result.outcome);
    if (result.outcome === "degraded") {
      console.warn(`${job} degraded:`, result.reason);
      await Promise.all([
        captureDegraded(result.reason ?? "unknown", job),
        monitored && checkIn(job, "error", startedAt),
      ]);
    } else if (monitored) {
      await checkIn(job, "ok", startedAt);
    }
    return result;
  };
}
