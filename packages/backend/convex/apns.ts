import { v } from "convex/values";
import { internal } from "./_generated/api";
import type { Doc } from "./_generated/dataModel";
import {
  type ActionCtx,
  internalAction,
  internalMutation,
  internalQuery,
} from "./_generated/server";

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

// Apple accepts a provider token for an hour and answers 429
// TooManyProviderTokenUpdates to a new one within 20 minutes. Module state
// doesn't survive between action runs, so the token is kept in the database.
const TOKEN_TTL_MS = 50 * 60_000;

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

export async function signProviderToken(
  config: ApnsConfig,
  now: number,
): Promise<string> {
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
  return `${header}.${claims}.${base64url(new Uint8Array(signature))}`;
}

const freshToken = (
  token: Doc<"apnsTokens"> | null,
  keyId: string,
  now: number,
) =>
  token && token.keyId === keyId && now - token.issuedAt < TOKEN_TTL_MS
    ? token.jwt
    : null;

export const storedToken = internalQuery({
  args: { keyId: v.string(), now: v.number() },
  handler: async (ctx, { keyId, now }): Promise<string | null> =>
    freshToken(await ctx.db.query("apnsTokens").first(), keyId, now),
});

// Keeps a newly signed token unless another run stored a fresh one first;
// either way every run ends up presenting the same token.
export const keepToken = internalMutation({
  args: { keyId: v.string(), jwt: v.string(), issuedAt: v.number() },
  handler: async (ctx, token): Promise<string> => {
    const stored = await ctx.db.query("apnsTokens").first();
    const kept = freshToken(stored, token.keyId, token.issuedAt);
    if (kept) return kept;
    if (stored) await ctx.db.replace(stored._id, token);
    else await ctx.db.insert("apnsTokens", token);
    return token.jwt;
  },
});

export const dropToken = internalMutation({
  args: {},
  handler: async (ctx) => {
    const stored = await ctx.db.query("apnsTokens").first();
    if (stored) await ctx.db.delete(stored._id);
  },
});

export async function providerToken(
  ctx: ActionCtx,
  config: ApnsConfig,
  now: number,
): Promise<string> {
  const stored = await ctx.runQuery(internal.apns.storedToken, {
    keyId: config.keyId,
    now,
  });
  if (stored) return stored;
  return await ctx.runMutation(internal.apns.keepToken, {
    keyId: config.keyId,
    jwt: await signProviderToken(config, now),
    issuedAt: now,
  });
}

export type ApnsResult = { status: number; reason?: string };

export async function sendLiveActivity(
  config: ApnsConfig,
  jwt: string,
  push: { pushToken: string; priority: 5 | 10; payload: object },
): Promise<ApnsResult> {
  const response = await fetch(
    `https://${config.host}/3/device/${push.pushToken}`,
    {
      method: "POST",
      headers: {
        authorization: `bearer ${jwt}`,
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
  return { status: response.status, reason };
}

// the key, team or topic was refused: sign a new token next time
export const tokenRefused = ({ status }: ApnsResult) => status === 403;

// the activity is gone for good: stop pushing to it
export const tokenIsDead = ({ status, reason }: ApnsResult) =>
  status === 410 ||
  (status === 400 &&
    (reason === "BadDeviceToken" || reason === "ExpiredToken"));

// Ops check of the key and the HTTP/2 path without a device: a dummy token
// should come back 400 BadDeviceToken; 403 means the key, team or topic is off.
export const check = internalAction({
  args: { pushToken: v.optional(v.string()) },
  handler: async (ctx, { pushToken = "00".repeat(32) }) => {
    const config = apnsConfig();
    if (!config) return { inert: true };
    const now = Date.now();
    const seconds = Math.floor(now / 1000);
    const result = await sendLiveActivity(
      config,
      await providerToken(ctx, config, now),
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
    );
    if (tokenRefused(result))
      await ctx.runMutation(internal.apns.dropToken, {});
    return result;
  },
});
