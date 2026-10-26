import { api, internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import {
  fetchSchedule,
  mapLimit,
  type ScheduleFetch,
  SERVICE_DAYS,
  type ServiceDay,
} from "./lib";

type ScheduleTask = { code: string; day: ServiceDay };

const FETCH_CONCURRENCY = 16;
const UPSERT_BATCH = 50;

const taskKey = ({ code, day }: ScheduleTask) => `${code}:${day}`;

// Scrape every line's day-split timetable from ctpcj.ro and upsert it.
// Lines come from our own `routes` table — routeShortName doubles as the CTP
// CSV code — so we only fetch (and trivially join) lines we actually display.
// A line with no CSV for a given service day (404) is simply skipped; many
// lines have no weekend file. Cheap enough to run on a weekly cron or manually
// (`bunx convex run ctp/schedules:fetchSchedules` — needs user approval per
// CLAUDE.md as it writes data).
//
// Upserts only, so a timetable that stops coming back stays served: the run is
// degraded whenever one we already store fails or 404s.
export const fetchSchedules = internalAction({
  args: syncArgs,
  handler: syncJob("sync-schedules", async (ctx): Promise<SyncResult> => {
    const baseline = new Set(
      await ctx.runQuery(internal.schedules.storedKeys, {}),
    );
    const routes = await ctx.runQuery(api.queries.routes);
    const codes = [
      ...new Set(routes.map((r) => r.routeShortName.trim()).filter(Boolean)),
    ];
    const tasks: ScheduleTask[] = codes.flatMap((code) =>
      SERVICE_DAYS.map((day) => ({ code, day })),
    );

    const results = await mapLimit(
      tasks,
      FETCH_CONCURRENCY,
      async (task): Promise<ScheduleTask & { result: ScheduleFetch }> => ({
        ...task,
        result: await fetchSchedule(task.code, task.day),
      }),
    );

    const rows = results.flatMap(({ code, day, result }) =>
      result.kind === "ok"
        ? [{ routeShortName: code, serviceDay: day, ...result.schedule }]
        : [],
    );
    let inserted = 0;
    let updated = 0;
    for (let i = 0; i < rows.length; i += UPSERT_BATCH) {
      const result = await ctx.runMutation(internal.schedules.updateSchedules, {
        schedules: rows.slice(i, i + UPSERT_BATCH),
      });
      inserted += result.inserted;
      updated += result.updated;
    }

    const failed = results.filter(({ result }) => result.kind === "failed");
    const lost = results.filter(
      (task) => task.result.kind !== "ok" && baseline.has(taskKey(task)),
    );
    console.log(
      `Schedules scrape: ${rows.length}/${tasks.length} timetables (${inserted} inserted, ${updated} updated), ${failed.length} failed, ${lost.length} stored ones missing`,
    );
    for (const task of failed) {
      if (task.result.kind === "failed") {
        console.warn(`${taskKey(task)} failed: ${task.result.reason}`);
      }
    }

    if (rows.length === 0) {
      return { outcome: "degraded", reason: "no timetables" };
    }
    if (lost.length > 0) {
      return {
        outcome: "degraded",
        reason: `${lost.length} stored timetables missing: ${lost.slice(0, 5).map(taskKey).join(", ")}`,
        count: rows.length,
      };
    }
    if (baseline.size === 0 && failed.length > 0) {
      return {
        outcome: "degraded",
        reason: `${failed.length} timetables failed on the first scrape`,
        count: rows.length,
      };
    }
    return { outcome: "accepted", count: rows.length };
  }),
});
