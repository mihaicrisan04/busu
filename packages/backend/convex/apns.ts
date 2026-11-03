import { v } from "convex/values";
import { internalAction } from "./_generated/server";

// APNs with token auth (an ES256 JWT signed by the team's .p8 key). Unset env
// leaves the sender inert: it logs once and nothing is sent.
export type ApnsConfig = {
  keyId: string;
  teamId: string;
  privateKey: string;
  topic: string;
  host: string;
};

const ENV = {
  keyId: "APNS_KEY_ID",
  teamId: "APNS_TEAM_ID",
  privateKey: "APNS_PRIVATE_KEY",
  topic: "APNS_TOPIC",
  host: "APNS_HOST",
} as const;

let warnedInert = false;

export function apnsConfig(): ApnsConfig | null {
  const entries = Object.entries(ENV).map(
    ([field, name]) => [field, process.env[name]] as const,
  );
  const missing = entries.filter(([, value]) => !value).map(([f]) => f);
  if (missing.length > 0) {
    if (!warnedInert) {
      console.warn(
        "APNs sender inert, env missing:",
        missing.map((f) => ENV[f as keyof typeof ENV]),
      );
      warnedInert = true;
    }
    return null;
  }
  return Object.fromEntries(entries) as ApnsConfig;
}

// Apple accepts a provider token for an hour and rejects refreshing it more
// than every 20 minutes.
const TOKEN_TTL_MS = 50 * 60_000;
let cachedToken: { jwt: string; keyId: string; issuedAt: number } | null = null;

const base64url = (bytes: Uint8Array) =>
  btoa(String.fromCharCode(...bytes))
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/, "");

const utf8 = (text: string) => new TextEncoder().encode(text);

export function pemToDer(pem: string): Uint8Array<ArrayBuffer> {
  const body = pem
    .replace(/\\n/g, "\n")
    .replace(/-----[^-]+-----/g, "")
    .replace(/\s+/g, "");
  return Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
}

export async function providerToken(
  config: ApnsConfig,
  now: number,
): Promise<string> {
  if (
    cachedToken &&
    cachedToken.keyId === config.keyId &&
    now - cachedToken.issuedAt < TOKEN_TTL_MS
  ) {
    return cachedToken.jwt;
  }
  const key = await crypto.subtle.importKey(
    "pkcs8",
    pemToDer(config.privateKey),
    { name: "ECDSA", namedCurve: "P-256" },
    false,
    ["sign"],
  );
  const header = base64url(
    utf8(JSON.stringify({ alg: "ES256", kid: config.keyId })),
  );
  const claims = base64url(
    utf8(JSON.stringify({ iss: config.teamId, iat: Math.floor(now / 1000) })),
  );
  // WebCrypto signs ECDSA as raw r‖s, which is what JWS ES256 wants
  const signature = await crypto.subtle.sign(
    { name: "ECDSA", hash: "SHA-256" },
    key,
    utf8(`${header}.${claims}`),
  );
  const jwt = `${header}.${claims}.${base64url(new Uint8Array(signature))}`;
  cachedToken = { jwt, keyId: config.keyId, issuedAt: now };
  return jwt;
}

export type ApnsResult = { status: number; reason?: string };

export async function sendLiveActivity(
  config: ApnsConfig,
  push: { pushToken: string; priority: 5 | 10; payload: object },
  now: number,
): Promise<ApnsResult> {
  const response = await fetch(
    `https://${config.host}/3/device/${push.pushToken}`,
    {
      method: "POST",
      headers: {
        authorization: `bearer ${await providerToken(config, now)}`,
        "apns-push-type": "liveactivity",
        "apns-topic": `${config.topic}.push-type.liveactivity`,
        "apns-priority": String(push.priority),
        "content-type": "application/json",
      },
      body: JSON.stringify(push.payload),
      signal: AbortSignal.timeout(10_000),
    },
  );
  if (response.ok) return { status: response.status };
  const reason = await response
    .json()
    .then((body: { reason?: string }) => body.reason)
    .catch(() => undefined);
  if (response.status === 403) cachedToken = null;
  return { status: response.status, reason };
}

// the activity is gone for good: stop pushing to it
export const tokenIsDead = ({ status, reason }: ApnsResult) =>
  status === 410 ||
  (status === 400 &&
    (reason === "BadDeviceToken" || reason === "ExpiredToken"));

// Ops check of the key and the HTTP/2 path without a device: a dummy token
// should come back 400 BadDeviceToken; 403 means the key, team or topic is off.
export const check = internalAction({
  args: { pushToken: v.optional(v.string()) },
  handler: async (_ctx, { pushToken = "00".repeat(32) }) => {
    const config = apnsConfig();
    if (!config) return { inert: true };
    const now = Date.now();
    const seconds = Math.floor(now / 1000);
    return await sendLiveActivity(
      config,
      {
        pushToken,
        priority: 5,
        payload: {
          aps: {
            timestamp: seconds,
            event: "update",
            "content-state": { rows: [], updatedAt: seconds },
          },
        },
      },
      now,
    );
  },
});
