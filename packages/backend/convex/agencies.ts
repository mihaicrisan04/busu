import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { mirrorSnapshot } from "./sync";
import { agencyApiValidator } from "./validators/agency";

export const updateAgencies = internalMutation({
  args: {
    agencies: v.array(agencyApiValidator),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { agencies, runStartedAt }) => {
    const counts = await mirrorSnapshot(
      ctx,
      "sync-agencies",
      runStartedAt,
      "agencies",
      await ctx.db.query("agencies").collect(),
      agencies.map((agency) => ({
        agencyId: agency.agency_id,
        agencyName: agency.agency_name,
        agencyUrl: agency.agency_url ?? undefined,
        agencyTimezone: agency.agency_timezone ?? undefined,
        agencyLang: agency.agency_lang ?? undefined,
      })),
      (row) => row.agencyId,
    );
    console.log("Agencies sync:", counts);
    return counts;
  },
});
