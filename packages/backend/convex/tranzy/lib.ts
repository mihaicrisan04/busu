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

  const response = await fetch(url, { headers });

  if (!response.ok) {
    throw new Error(
      `Tranzy API error (${options.endpoint}): ${response.status} ${response.statusText}`,
    );
  }

  return response.json();
}
