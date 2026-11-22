import type { Page } from "./pull";
import type { Row } from "./store";

// history:page (packages/backend/convex/history.ts) over the Convex HTTP API.
// The admin key may call internal functions; nothing public is exposed.
export function convexPage(url: string, adminKey: string): Page {
  return async (args) => {
    const response = await fetch(`${url}/api/query`, {
      method: "POST",
      headers: {
        authorization: `Convex ${adminKey}`,
        "content-type": "application/json",
      },
      body: JSON.stringify({ path: "history:page", args, format: "json" }),
      signal: AbortSignal.timeout(60_000),
    });
    const body = (await response.json().catch(() => null)) as {
      status?: string;
      value?: Row[];
      errorMessage?: string;
    } | null;
    if (!response.ok || body?.status !== "success" || !body.value) {
      throw new Error(
        `history:page ${args.table} → HTTP ${response.status}: ${body?.errorMessage ?? "no result"}`,
      );
    }
    return body.value;
  };
}
