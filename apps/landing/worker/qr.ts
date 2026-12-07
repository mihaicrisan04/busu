import { APP_STORE_URL, PLAY_STORE_URL } from "../src/site";

// App Analytics reports installs by campaign (ct) under the provider id (pt)
const APP_STORE_CAMPAIGN = { pt: "129667560", ct: "sticker", mt: "8" };

// Play Console reports installs by this referrer
const PLAY_REFERRER = {
  utm_source: "sticker",
  utm_medium: "qr",
  utm_campaign: "stickers",
};

const POSTHOG_BATCH_URL = "https://eu.i.posthog.com/batch/";

type Platform = "ios" | "android" | "other";

export type QrEnv = { POSTHOG_PROJECT_KEY?: string };
export type QrContext = { waitUntil(promise: Promise<unknown>): void };

const TARGETS: Record<Platform, string> = {
  ios: `${APP_STORE_URL}?${new URLSearchParams(APP_STORE_CAMPAIGN)}`,
  android: `${PLAY_STORE_URL}&referrer=${encodeURIComponent(new URLSearchParams(PLAY_REFERRER).toString())}`,
  other: "/",
};

// iPadOS Safari sends a Macintosh UA by default, so it lands on the home page
export function qrPlatform(userAgent: string): Platform {
  if (/iPhone|iPad|iPod/i.test(userAgent)) return "ios";
  if (/Android/i.test(userAgent)) return "android";
  return "other";
}

export const qrTarget = (userAgent: string) => TARGETS[qrPlatform(userAgent)];

async function recordScan(key: string, platform: Platform, host: string) {
  try {
    const response = await fetch(POSTHOG_BATCH_URL, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        api_key: key,
        batch: [
          {
            event: "sticker_scanned",
            distinct_id: "busu-sticker",
            properties: {
              platform,
              host,
              $process_person_profile: false,
              $geoip_disable: true,
            },
          },
        ],
      }),
      signal: AbortSignal.timeout(1_500),
    });
    if (!response.ok)
      console.error("PostHog sticker scan rejected:", response.status);
  } catch (error) {
    console.error("PostHog sticker scan failed:", String(error));
  }
}

export function qrRedirect(request: Request, env: QrEnv, ctx: QrContext) {
  const url = new URL(request.url);
  const platform = qrPlatform(request.headers.get("User-Agent") ?? "");
  if (env.POSTHOG_PROJECT_KEY)
    ctx.waitUntil(recordScan(env.POSTHOG_PROJECT_KEY, platform, url.hostname));
  return new Response(null, {
    status: 302,
    headers: {
      Location: new URL(TARGETS[platform], url).href,
      "Cache-Control": "no-store",
      Vary: "User-Agent",
    },
  });
}
