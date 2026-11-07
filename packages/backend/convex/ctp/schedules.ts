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
// fetch failed stays served and degrades the run. Manual run:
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
      const failed = results.flatMap(({ result, ...task }) =>
        result.kind === "failed" ? [{ ...task, reason: result.reason }] : [],
      );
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
          reason: `${failed.length} timetables failed: ${failed.slice(0, 5).map(scheduleKey).join(", ")}`,
          count: schedules.length,
        };
      }
      return { outcome: "accepted", count: schedules.length };
    },
  ),
});
