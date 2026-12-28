import { api, internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { scheduleKey } from "../schedules";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import { requestLandingRebuild } from "./landingRebuild";
import {
  fetchSchedule,
  mapLimit,
  type ScheduleFetch,
  SERVICE_DAYS,
  type ServiceDay,
} from "./lib";

type ScheduleTask = { routeShortName: string; serviceDay: ServiceDay };

const FETCH_CONCURRENCY = 16;

// Scrape every line's day-split timetable from ctpcj.ro and mirror it.
// Lines come from our own `routes` table — routeShortName doubles as the CTP
// CSV code — so we only fetch (and trivially join) lines we actually display.
// A timetable CTP no longer serves (404, "Nu circula") is deleted; one whose
// fetch failed stays served and degrades the run. So does a weekday timetable
// that vanishes without "Nu circula" while the line's weekend is still there:
// that's a broken upload, not a line that stopped running. Manual run:
// `bunx convex run ctp/schedules:fetchSchedules` (writes data, needs approval
// per CLAUDE.md).
export const fetchSchedules = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-schedules",
    async (ctx, { startedAt }): Promise<SyncResult> => {
      const routes = await ctx.runQuery(api.queries.routes);
      const codes = [
        ...new Set(routes.map((r) => r.routeShortName.trim()).filter(Boolean)),
      ];
      const tasks: ScheduleTask[] = codes.flatMap((routeShortName) =>
        SERVICE_DAYS.map((serviceDay) => ({ routeShortName, serviceDay })),
      );

      const results = await mapLimit(
        tasks,
        FETCH_CONCURRENCY,
        async (task): Promise<ScheduleTask & { result: ScheduleFetch }> => ({
          ...task,
          result: await fetchSchedule(task.routeShortName, task.serviceDay),
        }),
      );

      const schedules = results.flatMap(
        ({ routeShortName, serviceDay, result }) =>
          result.kind === "ok"
            ? [{ routeShortName, serviceDay, ...result.schedule }]
            : [],
      );
      const storedWeekdays = new Set(
        (
          await ctx.runQuery(api.queries.daySchedules, { serviceDay: "lv" })
        ).map((s) => s.routeShortName),
      );
      // a weekend fetch that failed says nothing about the line having stopped
      const stillThere = new Set(
        results
          .filter(
            ({ result }) => result.kind === "ok" || result.kind === "failed",
          )
          .map((r) => r.routeShortName),
      );
      const failed = results.flatMap(({ result, ...task }) => {
        if (result.kind === "failed") {
          return [{ ...task, reason: result.reason }];
        }
        const vanished =
          result.kind === "noTimetable" &&
          task.serviceDay === "lv" &&
          storedWeekdays.has(task.routeShortName) &&
          stillThere.has(task.routeShortName);
        return vanished
          ? [{ ...task, reason: "weekday timetable vanished" }]
          : [];
      });
      for (const task of failed) {
        console.warn(`${scheduleKey(task)} failed: ${task.reason}`);
      }
      if (schedules.length === 0) {
        return { outcome: "degraded", reason: "no timetables" };
      }

      const { inserted, updated, deleted, held } = await ctx.runMutation(
        internal.schedules.updateSchedules,
        { schedules, kept: failed.map(scheduleKey), runStartedAt: startedAt },
      );
      console.log(
        `Schedules scrape: ${schedules.length}/${tasks.length} timetables (${inserted} inserted, ${updated} updated, ${deleted} deleted), ${failed.length} failed`,
      );
      if (inserted + updated + deleted > 0) {
        await requestLandingRebuild(
          `${inserted} inserted, ${updated} updated, ${deleted} deleted`,
        );
      }

      if (held) return { outcome: "degraded", reason: held };
      if (failed.length > 0) {
        return {
          outcome: "degraded",
          reason: `${failed.length} timetables failed: ${failed
            .slice(0, 5)
            .map((task) => `${scheduleKey(task)} (${task.reason})`)
            .join(", ")}`,
          count: schedules.length,
        };
      }
      return { outcome: "accepted", count: schedules.length };
    },
  ),
});
