import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import { int, mapFeed, STATIC_FETCH, str, strOrNull, tranzyFetch } from "./lib";

export const fetchAgencies = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-agencies",
    async (ctx, { startedAt }): Promise<SyncResult> => {
      const agencies = mapFeed(
        "agency",
        await tranzyFetch({
          ctx,
          endpoint: "agency",
          requiresAgency: false,
          ...STATIC_FETCH,
        }),
        (a) => ({
          agency_id: int(a.agency_id, "agency_id"),
          agency_name: str(a.agency_name, "agency_name"),
          agency_url: strOrNull(a.agency_url, "agency_url"),
          agency_timezone: strOrNull(a.agency_timezone, "agency_timezone"),
          agency_lang: strOrNull(a.agency_lang, "agency_lang"),
        }),
        (a) => a.agency_id,
      );
      if (agencies.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

      const { held } = await ctx.runMutation(internal.agencies.updateAgencies, {
        agencies,
        runStartedAt: startedAt,
      });
      if (held) return { outcome: "degraded", reason: held };
      return { outcome: "accepted", count: agencies.length };
    },
  ),
});
