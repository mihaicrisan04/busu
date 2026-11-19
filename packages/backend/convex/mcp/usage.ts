// Counts MCP use in PostHog: which assistant connected and which tool it
// called, never the arguments or the caller's IP. Off without POSTHOG_PROJECT_KEY.

import { postBestEffort } from "../outbound";
import type { Outcome } from "./protocol";

const POSTHOG_BATCH_URL = "https://eu.i.posthog.com/batch/";

const eventOf = (o: Outcome) =>
  o.kind === "initialize"
    ? { event: "mcp_connected", properties: { client: o.client } }
    : o.kind === "tool"
      ? {
          event: "mcp_tool_called",
          properties: { tool: o.tool, ok: o.ok, duration_ms: o.ms },
        }
      : null;

export async function recordUsage(outcomes: Outcome[]) {
  const key = process.env.POSTHOG_PROJECT_KEY;
  const events = outcomes.map(eventOf).filter((e) => e !== null);
  if (!key || events.length === 0) return;
  await postBestEffort(
    "PostHog MCP usage",
    POSTHOG_BATCH_URL,
    {
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        api_key: key,
        batch: events.map((e) => ({
          event: e.event,
          distinct_id: "busu-mcp",
          properties: {
            ...e.properties,
            $process_person_profile: false,
            $geoip_disable: true,
            environment: process.env.SENTRY_ENVIRONMENT ?? "unknown",
          },
        })),
      }),
    },
    1_500,
  );
}
