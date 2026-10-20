import { STATIC_CRONSPECS, type SyncJob } from "./syncSchedules";

// A minimal Sentry client for the sync actions: exceptions and cron check-ins,
// each one envelope POST. No-op while SENTRY_DSN is unset (local, tests).

// Realtime jobs run every 20s; a Tranzy outage must not become 4000 events a
// day. Best-effort — module state lives as long as the isolate does.
const REPORT_EVERY_MS = 30 * 60_000;
const lastReportedAt = new Map<string, number>();

type Envelope = { endpoint: string; publicKey: string; dsn: string };

function envelopeTarget(): Envelope | null {
  const dsn = process.env.SENTRY_DSN;
  if (!dsn) return null;
  const { protocol, host, username, pathname } = new URL(dsn);
  return {
    endpoint: `${protocol}//${host}/api${pathname}/envelope/`,
    publicKey: username,
    dsn,
  };
}

const environment = () => process.env.SENTRY_ENVIRONMENT ?? "production";
const eventId = () => crypto.randomUUID().replaceAll("-", "");

async function send(type: "event" | "check_in", payload: object) {
  const target = envelopeTarget();
  if (!target) return;
  const body = [
    { dsn: target.dsn, sent_at: new Date().toISOString() },
    { type },
    payload,
  ]
    .map((line) => JSON.stringify(line))
    .join("\n");
  try {
    await fetch(target.endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/x-sentry-envelope",
        "X-Sentry-Auth": `Sentry sentry_version=7, sentry_key=${target.publicKey}, sentry_client=busu-convex/1.0`,
      },
      body,
    });
  } catch (error) {
    console.error("Sentry send failed:", error);
  }
}

function throttled(key: string): boolean {
  const now = Date.now();
  if (now - (lastReportedAt.get(key) ?? 0) < REPORT_EVERY_MS) return true;
  lastReportedAt.set(key, now);
  return false;
}

export async function captureException(error: unknown, job: SyncJob) {
  if (throttled(`exception:${job}`)) return;
  const err = error instanceof Error ? error : new Error(String(error));
  await send("event", {
    event_id: eventId(),
    timestamp: Date.now() / 1000,
    platform: "javascript",
    level: "error",
    environment: environment(),
    tags: { job },
    exception: { values: [{ type: err.name, value: err.message }] },
    extra: { stack: err.stack },
  });
}

export async function captureMessage(message: string, job: SyncJob) {
  if (throttled(`message:${job}:${message}`)) return;
  await send("event", {
    event_id: eventId(),
    timestamp: Date.now() / 1000,
    platform: "javascript",
    level: "warning",
    environment: environment(),
    tags: { job },
    message: { formatted: message },
  });
}

async function checkIn(
  job: SyncJob,
  status: "ok" | "error",
  startedAt: number,
) {
  const cronspec = (STATIC_CRONSPECS as Record<string, string>)[job];
  if (!cronspec) return;
  await send("check_in", {
    check_in_id: eventId(),
    monitor_slug: job,
    status,
    duration: (Date.now() - startedAt) / 1000,
    environment: environment(),
    monitor_config: {
      schedule: { type: "crontab", value: cronspec },
      checkin_margin: 5,
      max_runtime: 15,
      timezone: "UTC",
    },
  });
}

/** Wraps a sync action's handler: failures reach Sentry (and still throw), and
 * scheduled jobs check in to their cron monitor after every run. */
export function syncJob<Ctx, Result>(
  job: SyncJob,
  handler: (ctx: Ctx) => Promise<Result>,
): (ctx: Ctx) => Promise<Result> {
  return async (ctx) => {
    const startedAt = Date.now();
    try {
      const result = await handler(ctx);
      await checkIn(job, "ok", startedAt);
      return result;
    } catch (error) {
      await Promise.all([
        captureException(error, job),
        checkIn(job, "error", startedAt),
      ]);
      throw error;
    }
  };
}
