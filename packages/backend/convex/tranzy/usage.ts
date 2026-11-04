import { v } from "convex/values";
import {
  internalMutation,
  internalQuery,
  type QueryCtx,
} from "../_generated/server";
import { cityTime } from "../calendar";
import { CITY } from "../city";
import { healthRow } from "../syncHealth";
import { TRIPS_EVERY_SECONDS, VEHICLES_EVERY_SECONDS } from "../syncSchedules";
import { SERVICE_DAY_END_SECONDS, serviceMinutes } from "../timetable";

// Tranzy allows 5000 requests a day per key; what's left over the budget
// covers clients at night
export const DAILY_BUDGET = 4700;
// routes, stops and stop times sync every hour of the day (syncSchedules.ts)
const HOURLY_CALLS = 3;
// the cron fires every 20 s, a little early or late
const CRON_SLACK_MS = 5_000;

// how the always-on vehicles sync runs today: a throttle only widens
export type Throttle = "full" | "slow" | "off";
const THROTTLES: Throttle[] = ["full", "slow", "off"];

const usageRow = (ctx: QueryCtx, serviceDate: string) =>
  ctx.db
    .query("tranzyUsage")
    .withIndex("by_date", (q) => q.eq("serviceDate", serviceDate))
    .unique();

const EVERY_SECONDS: Record<Throttle, number> = {
  full: VEHICLES_EVERY_SECONDS,
  slow: 2 * VEHICLES_EVERY_SECONDS,
  off: Infinity,
};

// Requests the day ends on if the always-on syncs keep running at `throttle`
// from `now`; the night's client use not included.
export function projectedRequests(
  used: number,
  now: number,
  throttle: Throttle = "full",
) {
  const { seconds } = cityTime(now);
  const serviceLeft = Math.max(
    0,
    serviceMinutes(CITY.serviceHours.to) * 60 - seconds,
  );
  const dayLeft = SERVICE_DAY_END_SECONDS - seconds;
  const realtime =
    throttle === "off"
      ? 0
      : Math.floor(serviceLeft / EVERY_SECONDS[throttle]) +
        Math.floor(serviceLeft / TRIPS_EVERY_SECONDS);
  return used + realtime + HOURLY_CALLS * Math.ceil(dayLeft / 3600);
}

// The fullest throttle that keeps the day within budget, never fuller than
// the one already set today.
export function throttleFor(
  used: number,
  now: number,
  current: Throttle = "full",
): Throttle {
  return (
    THROTTLES.slice(THROTTLES.indexOf(current)).find(
      (throttle) => projectedRequests(used, now, throttle) <= DAILY_BUDGET,
    ) ?? "off"
  );
}

// one per request attempt, retries included: each counts against the quota
export const countRequest = internalMutation({
  args: {},
  handler: async (ctx) => {
    const serviceDate = cityTime(Date.now()).date;
    const row = await usageRow(ctx, serviceDate);
    if (row) await ctx.db.patch(row._id, { requests: row.requests + 1 });
    else await ctx.db.insert("tranzyUsage", { serviceDate, requests: 1 });
  },
});

// Whether a realtime job may run with no client active. Past the budget the
// vehicles sync slows to every other tick, then stops; trips stop with it.
export const alwaysOnAllowed = internalMutation({
  args: { job: v.union(v.literal("sync-vehicles"), v.literal("sync-trips")) },
  handler: async (ctx, { job }): Promise<boolean> => {
    const now = Date.now();
    const serviceDate = cityTime(now).date;
    const row = await usageRow(ctx, serviceDate);
    const used = row?.requests ?? 0;
    const throttle = throttleFor(used, now, row?.throttle);
    if (throttle !== (row?.throttle ?? "full")) {
      console.warn("Tranzy budget: always-on vehicles sync", throttle, {
        serviceDate,
        used,
        projected: projectedRequests(used, now, throttle),
        budget: DAILY_BUDGET,
      });
      if (row) await ctx.db.patch(row._id, { throttle });
      else {
        await ctx.db.insert("tranzyUsage", {
          serviceDate,
          requests: 0,
          throttle,
        });
      }
    }
    if (throttle === "off") return false;
    if (throttle === "full" || job === "sync-trips") return true;
    const last = (await healthRow(ctx, job))?.lastAttemptStartedAt ?? 0;
    return now - last >= EVERY_SECONDS.slow * 1000 - CRON_SLACK_MS;
  },
});

// Today's Tranzy requests and where the day is heading.
export const today = internalQuery({
  args: {},
  handler: async (ctx) => {
    const now = Date.now();
    const serviceDate = cityTime(now).date;
    const row = await usageRow(ctx, serviceDate);
    const used = row?.requests ?? 0;
    const throttle = row?.throttle ?? "full";
    return {
      serviceDate,
      requests: used,
      projected: projectedRequests(used, now, throttle),
      budget: DAILY_BUDGET,
      throttle,
    };
  },
});
