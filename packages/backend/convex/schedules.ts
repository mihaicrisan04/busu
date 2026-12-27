import { v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import { internalMutation, type QueryCtx } from "./_generated/server";
import { hasChanges, mirrorSnapshot } from "./sync";
import { orientToDirections, type TripStart } from "./timetable";
import { scheduleValidator } from "./validators/schedule";

export const scheduleKey = ({
  routeShortName,
  serviceDay,
}: Pick<Doc<"schedules">, "routeShortName" | "serviceDay">) =>
  `${routeShortName}:${serviceDay}`;

async function lineTripStarts(
  ctx: QueryCtx,
  routeShortName: string,
): Promise<TripStart[]> {
  const routes = await ctx.db
    .query("routes")
    .withIndex("by_short_name", (q) => q.eq("routeShortName", routeShortName))
    .collect();
  const trips = (
    await Promise.all(
      routes.map((route) =>
        ctx.db
          .query("trips")
          .withIndex("by_route", (q) => q.eq("routeId", route.routeId))
          .collect(),
      ),
    )
  ).flat();
  const firstStops = await Promise.all(
    trips.map(async ({ tripId, directionId }) => {
      const first = await ctx.db
        .query("stopTimes")
        .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
        .first();
      const stop =
        first &&
        (await ctx.db
          .query("stops")
          .withIndex("by_stop_id", (q) => q.eq("stopId", first.stopId))
          .first());
      return stop ? [{ directionId, name: stop.stopName }] : [];
    }),
  );
  return firstStops.flat();
}

// Mirrors one scrape: `schedules` are the timetables CTP serves now, `kept`
// the keys whose fetch failed this run, which stay as stored and out of the
// mirror. Every other stored timetable is gone from CTP and is deleted.
// Each timetable is stored oriented to the line's GTFS directions.
// `syncedAt` moves only when a timetable's content changes, and a stored row's
// always moves up: `getChangedSchedules` tells two versions apart by it.
export const updateSchedules = internalMutation({
  args: {
    schedules: v.array(scheduleValidator),
    kept: v.array(v.string()),
    runStartedAt: v.number(),
  },
  handler: async (ctx, { schedules, kept, runStartedAt }) => {
    const keptKeys = new Set(kept);
    const existing = (await ctx.db.query("schedules").collect()).filter(
      (doc) => !keptKeys.has(scheduleKey(doc)),
    );
    const byKey = new Map(existing.map((doc) => [scheduleKey(doc), doc]));
    const lines = [...new Set(schedules.map((s) => s.routeShortName))];
    const tripStarts = new Map(
      await Promise.all(
        lines.map(
          async (line) => [line, await lineTripStarts(ctx, line)] as const,
        ),
      ),
    );
    const syncedAt = Date.now();

    const rows = schedules.map((scraped) => {
      const schedule = orientToDirections(
        scraped,
        tripStarts.get(scraped.routeShortName) ?? [],
      );
      const doc = byKey.get(scheduleKey(schedule));
      const unchanged = doc && !hasChanges(doc, schedule);
      if (unchanged) return { ...schedule, syncedAt: doc.syncedAt };
      return {
        ...schedule,
        syncedAt: Math.max(syncedAt, (doc?.syncedAt ?? 0) + 1),
      };
    });

    const counts = await mirrorSnapshot(
      ctx,
      "sync-schedules",
      runStartedAt,
      "schedules",
      existing,
      rows,
      scheduleKey,
    );
    console.log("Schedules sync:", counts);
    return counts;
  },
});
