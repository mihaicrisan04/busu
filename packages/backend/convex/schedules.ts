import { v } from "convex/values";
import type { Doc } from "./_generated/dataModel";
import { internalMutation } from "./_generated/server";
import { hasChanges, mirrorSnapshot } from "./sync";
import { scheduleValidator } from "./validators/schedule";

export const scheduleKey = ({
  routeShortName,
  serviceDay,
}: Pick<Doc<"schedules">, "routeShortName" | "serviceDay">) =>
  `${routeShortName}:${serviceDay}`;

// Mirrors one scrape: `schedules` are the timetables CTP serves now, `kept`
// the keys whose fetch failed this run, which stay as stored and out of the
// mirror. Every other stored timetable is gone from CTP and is deleted.
// `syncedAt` moves only when a timetable's content changes.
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
    const syncedAt = Date.now();

    const rows = schedules.map((schedule) => {
      const doc = byKey.get(scheduleKey(schedule));
      const unchanged = doc && !hasChanges(doc, schedule);
      return { ...schedule, syncedAt: unchanged ? doc.syncedAt : syncedAt };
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
