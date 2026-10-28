// A minimal Sentry client for the backend: events and cron check-ins, each one
// envelope POST. Sends nothing unless both SENTRY_DSN and SENTRY_ENVIRONMENT
// are set, so a deployment never reports under a guessed environment. Sends
// are best-effort: they never throw and give up after 3 s.

const SEND_TIMEOUT_MS = 3_000;

export const newId = () => crypto.randomUUID().replaceAll("-", "");

export type MonitorConfig = {
  schedule:
    | { type: "crontab"; value: string }
    | { type: "interval"; value: number; unit: "minute" };
  checkin_margin: number;
  max_runtime: number;
  failure_issue_threshold: number;
  recovery_threshold: number;
  timezone: "UTC";
};

export type CheckIn = {
  check_in_id: string;
  monitor_slug: string;
  status: "in_progress" | "ok" | "error";
  duration?: number;
  monitor_config?: MonitorConfig;
};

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

export function sendEvent(event: object) {
  return send("event", {
    event_id: newId(),
    timestamp: Date.now() / 1000,
    platform: "javascript",
    ...event,
  });
}

export function sendCheckIn(checkIn: CheckIn) {
  return send("check_in", checkIn);
}
