import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchAgencies = internalAction({
  args: {},
  handler: syncJob("sync-agencies", async (ctx) => {
    try {
      const agencies = await tranzyFetch<
        Array<{
          agency_id: number | string;
          agency_name: string;
          agency_url?: string | null;
          agency_timezone?: string | null;
          agency_lang?: string | null;
        }>
      >({ endpoint: "agency", requiresAgency: false });

      await ctx.runMutation(internal.agencies.updateAgencies, {
        agencies: pick(agencies, [
          "agency_id",
          "agency_name",
          "agency_url",
          "agency_timezone",
          "agency_lang",
        ]),
      });

      return { success: true, count: agencies.length };
    } catch (error) {
      console.error("Failed to fetch agencies:", error);
      throw error;
    }
  }),
});
