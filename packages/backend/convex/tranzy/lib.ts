// Tranzy's payloads drift: fields appear (agency_fare_url), and IDs flip
// between numbers and numeric strings (agency_id "2"). Each endpoint maps its
// rows through these readers, so mutations only ever receive the declared keys
// in their declared types, and anything that can't be coerced fails loudly.

import { internal } from "../_generated/api";
import type { ActionCtx } from "../_generated/server";

export type FeedRow = Record<string, unknown>;

export class TranzyContractError extends Error {
  constructor(
    readonly endpoint: string,
    readonly field: string,
    detail: string,
  ) {
    super(`Tranzy ${endpoint}: ${field} ${detail}`);
    this.name = "TranzyContractError";
  }
}

class FieldError extends Error {
  constructor(
    readonly field: string,
    readonly detail: string,
  ) {
    super(`${field} ${detail}`);
  }
}

const INT32_MIN = -(2 ** 31);
const INT32_MAX = 2 ** 31 - 1;
const isMissing = (value: unknown) => value === null || value === undefined;

export function int(value: unknown, field: string): number {
  const n =
    typeof value === "string" && /^-?\d+$/.test(value) ? Number(value) : value;
  if (
    typeof n !== "number" ||
    !Number.isInteger(n) ||
    n < INT32_MIN ||
    n > INT32_MAX
  ) {
    throw new FieldError(field, `is not an Int32: ${JSON.stringify(value)}`);
  }
  return n;
}

export function num(value: unknown, field: string): number {
  const n =
    typeof value === "string" && /^-?\d+(\.\d+)?$/.test(value)
      ? Number(value)
      : value;
  if (typeof n !== "number" || !Number.isFinite(n)) {
    throw new FieldError(field, `is not a number: ${JSON.stringify(value)}`);
  }
  return n;
}

// text fields: a number becomes its decimal string (stop_code 123 → "123")
export function str(value: unknown, field: string): string {
  if (typeof value === "string") return value;
  if (typeof value === "number" && Number.isFinite(value)) return String(value);
  throw new FieldError(field, `is not text: ${JSON.stringify(value)}`);
}

export function oneOf<const T extends number>(
  value: unknown,
  field: string,
  allowed: readonly T[],
): T {
  const n = int(value, field);
  if (!(allowed as readonly number[]).includes(n)) {
    throw new FieldError(field, `is out of range: ${n}`);
  }
  return n as T;
}

// missing and null both become null
export const orNull =
  <T>(read: (value: unknown, field: string) => T) =>
  (value: unknown, field: string): T | null =>
    isMissing(value) ? null : read(value, field);

export const intOrNull = orNull(int);
export const numOrNull = orNull(num);
export const strOrNull = orNull(str);

// missing and null both become absent, as an optional stored field
export const orAbsent =
  <T>(read: (value: unknown, field: string) => T) =>
  (value: unknown, field: string): T | undefined =>
    isMissing(value) ? undefined : read(value, field);

export const optInt = orAbsent(int);
export const optNum = orAbsent(num);
export const optStr = orAbsent(str);

// Maps a raw feed into mutation args, row by row. Rejects the whole feed on the
// first bad field or on a repeated business key: nothing is written.
export function mapFeed<T>(
  endpoint: string,
  feed: unknown,
  map: (row: FeedRow) => T,
  key?: (row: T) => string | number,
): T[] {
  if (!Array.isArray(feed)) {
    throw new TranzyContractError(endpoint, "response", "is not an array");
  }
  const rows = feed.map((row, index) => {
    try {
      return map(row as FeedRow);
    } catch (error) {
      if (!(error instanceof FieldError)) throw error;
      throw new TranzyContractError(
        endpoint,
        error.field,
        `${error.detail} (row ${index})`,
      );
    }
  });
  if (key) {
    const seen = new Set<string | number>();
    for (const row of rows) {
      const k = key(row);
      if (seen.has(k)) {
        throw new TranzyContractError(endpoint, "key", `repeats ${k}`);
      }
      seen.add(k);
    }
  }
  return rows;
}

// Tranzy answered, but not usefully: 5xx, 429 (quota or burst), a network
// error or a timeout. Worth retrying, and worth an alert only if it persists.
export class TranzyUpstreamError extends Error {
  readonly quota: boolean;
  readonly retryable: boolean;
  readonly retryAfterMs: number | null;

  constructor(
    readonly endpoint: string,
    detail: string,
    {
      quota = false,
      retryable = true,
      retryAfterMs = null as number | null,
    } = {},
  ) {
    super(`Tranzy ${endpoint}: ${detail}`);
    this.name = "TranzyUpstreamError";
    this.quota = quota;
    this.retryable = retryable;
    this.retryAfterMs = retryAfterMs;
  }
}

// Our side is wrong: missing env, a rejected key (401/403) or a bad endpoint
// (404). Retrying can't help.
export class TranzyConfigError extends Error {
  constructor(
    readonly endpoint: string,
    detail: string,
  ) {
    super(`Tranzy ${endpoint}: ${detail}`);
    this.name = "TranzyConfigError";
  }
}

type TranzyFetchOptions = {
  // counts each request against the daily quota (usage.ts)
  ctx: Pick<ActionCtx, "runMutation">;
  endpoint: string;
  requiresAgency?: boolean;
  // total budget across attempts, body reads included
  deadlineMs: number;
  retries: number;
};

// Realtime jobs fit in their 20s slot; static jobs can afford patience
export const VEHICLES_FETCH = { deadlineMs: 12_000, retries: 1 };
export const TRIPS_FETCH = { deadlineMs: 60_000, retries: 2 };
export const STATIC_FETCH = { deadlineMs: 120_000, retries: 2 };

const RETRYABLE_STATUSES = new Set([429, 500, 502, 503, 504]);
const CONFIG_STATUSES = new Set([401, 403, 404]);
const BACKOFF_MS = [500, 1500];

// Retry-After is either seconds or an HTTP date
function retryAfterMs(response: Response): number | null {
  const header = response.headers.get("retry-after");
  if (!header) return null;
  const seconds = Number(header);
  if (Number.isFinite(seconds)) return Math.max(0, seconds * 1000);
  const date = Date.parse(header);
  return Number.isNaN(date) ? null : Math.max(0, date - Date.now());
}

function env(name: string, endpoint: string): string {
  const value = process.env[name];
  if (!value) throw new TranzyConfigError(endpoint, `${name} is not set`);
  return value;
}

async function request(
  endpoint: string,
  url: string,
  headers: Record<string, string>,
  deadline: number,
): Promise<unknown> {
  // one signal for headers and body: a stalled body can't outlive the deadline
  const signal = AbortSignal.timeout(Math.max(1, deadline - Date.now()));
  let response: Response;
  try {
    response = await fetch(url, { headers, signal });
  } catch (cause) {
    throw new TranzyUpstreamError(endpoint, `request failed: ${cause}`);
  }

  const { status } = response;
  if (CONFIG_STATUSES.has(status)) {
    throw new TranzyConfigError(endpoint, `HTTP ${status}`);
  }
  if (!response.ok) {
    throw new TranzyUpstreamError(endpoint, `HTTP ${status}`, {
      quota: status === 429,
      retryable: RETRYABLE_STATUSES.has(status),
      retryAfterMs: retryAfterMs(response),
    });
  }

  let text: string;
  try {
    text = await response.text();
  } catch (cause) {
    throw new TranzyUpstreamError(endpoint, `body read failed: ${cause}`);
  }
  try {
    return JSON.parse(text);
  } catch {
    throw new TranzyContractError(endpoint, "response", "is not JSON");
  }
}

export async function tranzyFetch({
  ctx,
  endpoint,
  requiresAgency = true,
  deadlineMs,
  retries,
}: TranzyFetchOptions): Promise<unknown> {
  const url = `${env("TRANZY_API_BASE_URL", endpoint)}/${endpoint}`;
  const headers: Record<string, string> = {
    "X-API-KEY": env("TRANZY_API_KEY", endpoint),
    Accept: "application/json",
  };
  if (requiresAgency) {
    headers["X-Agency-Id"] = env("TRANZY_AGENCY_ID", endpoint);
  }

  const deadline = Date.now() + deadlineMs;
  for (let attempt = 0; ; attempt++) {
    await ctx.runMutation(internal.tranzy.usage.countRequest, {});
    try {
      return await request(endpoint, url, headers, deadline);
    } catch (error) {
      if (
        !(error instanceof TranzyUpstreamError) ||
        !error.retryable ||
        attempt >= retries
      ) {
        throw error;
      }
      const backoff = BACKOFF_MS[Math.min(attempt, BACKOFF_MS.length - 1)];
      const waitMs = error.retryAfterMs ?? backoff * (0.5 + Math.random());
      if (Date.now() + waitMs >= deadline) throw error;
      await new Promise((resolve) => setTimeout(resolve, waitMs));
    }
  }
}
