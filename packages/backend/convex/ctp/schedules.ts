import { api, internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { fetchSchedule, mapLimit, SERVICE_DAYS, type ServiceDay } from "./lib";

type ScheduleTask = { code: string; day: ServiceDay };

// annotated to break the api-type circularity (handler → api.queries → handler)
type ScrapeResult = {
  lines: number;
  linesWithData: number;
  timetables: number;
  inserted: number;
  updated: number;
};

const FETCH_CONCURRENCY = 16;
const UPSERT_BATCH = 50;

// Scrape every line's day-split timetable from ctpcj.ro and upsert it.
// Lines come from our own `routes` table — routeShortName doubles as the CTP
// CSV code — so we only fetch (and trivially join) lines we actually display.
// A line with no CSV for a given service day (404) is simply skipped; many
// lines have no weekend file. Cheap enough to run on a weekly cron or manually
// (`bunx convex run ctp/schedules:fetchSchedules` — needs user approval per
// CLAUDE.md as it writes data).
export const fetchSchedules = internalAction({
  args: {},
  handler: syncJob("sync-schedules", async (ctx): Promise<ScrapeResult> => {
    const routes = await ctx.runQuery(api.queries.routes);
    const codes = [
      ...new Set(routes.map((r) => r.routeShortName.trim()).filter(Boolean)),
    ];

    const tasks: ScheduleTask[] = codes.flatMap((code) =>
      SERVICE_DAYS.map((day) => ({ code, day })),
    );

    const rows = (
      await mapLimit(tasks, FETCH_CONCURRENCY, async ({ code, day }) => {
        const parsed = await fetchSchedule(code, day);
        if (!parsed) return null;
        return {
          routeShortName: code,
          serviceDay: day,
          routeLongName: parsed.routeLongName,
          serviceName: parsed.serviceName,
          serviceStart: parsed.serviceStart,
          inStopName: parsed.inStopName,
          outStopName: parsed.outStopName,
          inDepartures: parsed.inDepartures,
          outDepartures: parsed.outDepartures,
        };
      })
    ).filter((r): r is NonNullable<typeof r> => r !== null);

    let inserted = 0;
    let updated = 0;
    for (let i = 0; i < rows.length; i += UPSERT_BATCH) {
      const result = await ctx.runMutation(internal.schedules.updateSchedules, {
        schedules: rows.slice(i, i + UPSERT_BATCH),
      });
      inserted += result.inserted;
      updated += result.updated;
    }

    const linesWithData = new Set(rows.map((r) => r.routeShortName)).size;
    console.log(
      `Schedules scrape: ${linesWithData}/${codes.length} lines, ${rows.length} timetables (${inserted} inserted, ${updated} updated)`,
    );

    return {
      lines: codes.length,
      linesWithData,
      timetables: rows.length,
      inserted,
      updated,
    };
  }),
});
