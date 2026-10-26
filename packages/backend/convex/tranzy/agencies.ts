import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchAgencies = internalAction({
  args: syncArgs,
  handler: syncJob("sync-agencies", async (ctx): Promise<SyncResult> => {
    const agencies = await tranzyFetch<
      Array<{
        agency_id: number | string;
        agency_name: string;
        agency_url?: string | null;
        agency_timezone?: string | null;
        agency_lang?: string | null;
      }>
    >({ endpoint: "agency", requiresAgency: false });

    if (agencies.length === 0) {
      return { outcome: "degraded", reason: "empty feed" };
    }

    await ctx.runMutation(internal.agencies.updateAgencies, {
      agencies: pick(agencies, [
        "agency_id",
        "agency_name",
        "agency_url",
        "agency_timezone",
        "agency_lang",
      ]),
    });

    return { outcome: "accepted", count: agencies.length };
  }),
});
