// Tranzy's payloads drift: fields appear (agency_fare_url), and IDs flip
// between numbers and numeric strings (agency_id "2"). Each endpoint maps its
// rows through these readers, so mutations only ever receive the declared keys
// in their declared types, and anything that can't be coerced fails loudly.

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

type TranzyFetchOptions = {
  endpoint: string;
  requiresAgency?: boolean;
};

// Tranzy caps bursts at 5 requests/second. Without a retry a throttled tick is
// lost outright, since the fetch actions let the error propagate and the cron
// simply doesn't run again until its next slot.
const RETRYABLE_STATUSES = new Set([429, 500, 502, 503, 504]);
const BACKOFF_MS = [500, 1500];

async function fetchWithBackoff(
  url: string,
  headers: Record<string, string>,
): Promise<Response> {
  for (let attempt = 0; ; attempt++) {
    const response = await fetch(url, { headers });

    const outOfRetries = attempt >= BACKOFF_MS.length;
    if (
      response.ok ||
      outOfRetries ||
      !RETRYABLE_STATUSES.has(response.status)
    ) {
      return response;
    }

    const retryAfterSecs = Number(response.headers.get("retry-after"));
    const waitMs =
      retryAfterSecs > 0 ? retryAfterSecs * 1000 : BACKOFF_MS[attempt];
    await new Promise((resolve) => setTimeout(resolve, waitMs));
  }
}

export async function tranzyFetch(
  options: TranzyFetchOptions,
): Promise<unknown> {
  const tranzyBaseUrl = process.env.TRANZY_API_BASE_URL;
  const apiKey = process.env.TRANZY_API_KEY;
  const agencyId = process.env.TRANZY_AGENCY_ID;

  if (!apiKey) {
    throw new Error("TRANZY_API_KEY environment variable not set");
  }
  if (!tranzyBaseUrl) {
    throw new Error("TRANZY_API_BASE_URL environment variable not set");
  }
  if (options.requiresAgency !== false && !agencyId) {
    throw new Error("TRANZY_AGENCY_ID environment variable not set");
  }

  const url = `${tranzyBaseUrl}/${options.endpoint}`;
  const headers: Record<string, string> = {
    "X-API-KEY": apiKey,
    Accept: "application/json",
  };

  if (options.requiresAgency !== false && agencyId) {
    headers["X-Agency-Id"] = agencyId;
  }

  const response = await fetchWithBackoff(url, headers);

  if (!response.ok) {
    throw new Error(
      `Tranzy API error (${options.endpoint}): ${response.status} ${response.statusText}`,
    );
  }

  return response.json();
}
