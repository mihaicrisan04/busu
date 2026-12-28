// A minimal Sentry client for the backend: each event is one envelope POST.
// Sends nothing unless both SENTRY_DSN and SENTRY_ENVIRONMENT are set, so a
// deployment never reports under a guessed environment. Sends are best-effort:
// they never throw and give up after 3 s.

const SEND_TIMEOUT_MS = 3_000;

export async function sendEvent(event: object) {
  const dsn = process.env.SENTRY_DSN;
  const environment = process.env.SENTRY_ENVIRONMENT;
  if (!dsn || !environment) return;
  try {
    const { protocol, host, username, pathname } = new URL(dsn);
    const body = [
      { dsn, sent_at: new Date().toISOString() },
      { type: "event" },
      {
        event_id: crypto.randomUUID().replaceAll("-", ""),
        timestamp: Date.now() / 1000,
        platform: "javascript",
        ...event,
        environment,
      },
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
      console.error("Sentry rejected event:", response.status);
    }
  } catch (error) {
    console.error("Sentry event send failed:", String(error));
  }
}
