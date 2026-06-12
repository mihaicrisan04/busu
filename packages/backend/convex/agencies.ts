import { v } from "convex/values";
import { internalMutation } from "./_generated/server";
import { agencyApiValidator } from "./validators/agency";

export const updateAgencies = internalMutation({
  args: {
    agencies: v.array(agencyApiValidator),
  },
  handler: async (ctx, { agencies }) => {
    const existingAgencies = await ctx.db.query("agencies").collect();

    let updated = 0;
    let inserted = 0;

    for (const agencyData of agencies) {
      const existing = existingAgencies.find(
        (a) => a.agencyId === agencyData.agency_id,
      );

      if (existing) {
        await ctx.db.patch(existing._id, {
          agencyName: agencyData.agency_name,
          agencyUrl: agencyData.agency_url ?? undefined,
          agencyTimezone: agencyData.agency_timezone ?? undefined,
          agencyLang: agencyData.agency_lang ?? undefined,
        });
        updated++;
      } else {
        await ctx.db.insert("agencies", {
          agencyId: agencyData.agency_id,
          agencyName: agencyData.agency_name,
          agencyUrl: agencyData.agency_url ?? undefined,
          agencyTimezone: agencyData.agency_timezone ?? undefined,
          agencyLang: agencyData.agency_lang ?? undefined,
        });
        inserted++;
      }
    }

    console.log(`Agencies sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});
