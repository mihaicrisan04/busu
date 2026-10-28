import { v } from "convex/values";
import { internalMutation, internalQuery } from "./_generated/server";
import { scheduleValidator } from "./validators/schedule";

// Upsert by (routeShortName, serviceDay) — re-scraping a line replaces its row
// for that day in place.
export const updateSchedules = internalMutation({
  args: {
    schedules: v.array(scheduleValidator),
  },
  handler: async (ctx, { schedules }) => {
    const syncedAt = Date.now();
    let inserted = 0;
    let updated = 0;

    for (const schedule of schedules) {
      const existing = await ctx.db
        .query("schedules")
        .withIndex("by_short_name_service", (q) =>
          q
            .eq("routeShortName", schedule.routeShortName)
            .eq("serviceDay", schedule.serviceDay),
        )
        .first();

      if (existing) {
        await ctx.db.patch(existing._id, { ...schedule, syncedAt });
        updated++;
      } else {
        await ctx.db.insert("schedules", { ...schedule, syncedAt });
        inserted++;
      }
    }

    console.log(`Schedules sync: ${inserted} inserted, ${updated} updated`);

    return { inserted, updated };
  },
});

// "<routeShortName>:<serviceDay>" for every stored timetable
export const storedKeys = internalQuery({
  args: {},
  handler: async (ctx): Promise<string[]> =>
    (await ctx.db.query("schedules").collect()).map(
      (s) => `${s.routeShortName}:${s.serviceDay}`,
    ),
});
