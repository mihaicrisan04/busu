type TranzyFetchOptions = {
  endpoint: string;
  requiresAgency?: boolean;
};

// The Tranzy API adds fields over time (e.g. agency_fare_url); mutation arg
// validators reject unknown fields, so strip responses to the declared keys.
export function pick<T extends object, K extends keyof T>(
  rows: T[],
  keys: K[],
): Pick<T, K>[] {
  return rows.map((row) => {
    const out = {} as Pick<T, K>;
    for (const key of keys) {
      if (key in row) out[key] = row[key];
    }
    return out;
  });
}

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

export async function tranzyFetch<T>(options: TranzyFetchOptions): Promise<T> {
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
