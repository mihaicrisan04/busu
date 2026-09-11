import { Crons } from "@convex-dev/crons";
import type { SchedulableFunctionReference } from "convex/server";
import { components, internal } from "./_generated/api";
import {
  internalMutation,
  internalQuery,
  type MutationCtx,
} from "./_generated/server";

const crons = new Crons(components.crons);

type SyncCron = {
  name: string;
  schedule:
    | { kind: "interval"; ms: number }
    | { kind: "cron"; cronspec: string };
  fn: SchedulableFunctionReference;
};

// Intervals are bounded by the Tranzy quota of 5000 requests/day per key, not
// by what the UI could use: vehicles at 20s alone is 4320/day.

// only run while a client is active — armed by activity.heartbeat,
// disarmed by the fetch actions themselves once clients go idle
export const REALTIME_CRONS: SyncCron[] = [
  {
    name: "sync-vehicles",
    schedule: { kind: "interval", ms: 20_000 },
    fn: internal.tranzy.vehicles.fetchVehicles,
  },
  {
    // trips only supply a headsign label; stopTimes is what actually gates a
    // vehicle appearing in arrivals, so matching vehicle cadence here bought
    // nothing and cost half the realtime quota
    name: "sync-trips",
    schedule: { kind: "interval", ms: 300_000 },
    fn: internal.tranzy.trips.fetchTrips,
  },
];

// Always-on, so they use fixed clock times rather than intervals: registering
// six intervals in one mutation makes them all fire in the same second, and
// Tranzy caps bursts at 5 requests/second. Distinct minutes keep them apart.
export const STATIC_CRONS: SyncCron[] = [
  {
    name: "sync-routes",
    schedule: { kind: "cron", cronspec: "7 * * * *" },
    fn: internal.tranzy.routes.fetchRoutes,
  },
  {
    name: "sync-stops",
    schedule: { kind: "cron", cronspec: "17 * * * *" },
    fn: internal.tranzy.stops.fetchStops,
  },
  {
    name: "sync-stop-times",
    schedule: { kind: "cron", cronspec: "27 * * * *" },
    fn: internal.tranzy.stopTimes.fetchStopTimes,
  },
  {
    name: "sync-shapes",
    schedule: { kind: "cron", cronspec: "37 3 * * *" },
    fn: internal.tranzy.shapes.fetchShapes,
  },
  {
    name: "sync-agencies",
    schedule: { kind: "cron", cronspec: "47 3 * * *" },
    fn: internal.tranzy.agencies.fetchAgencies,
  },
  {
    // scraped from ctpcj.ro, not Tranzy; timetables change rarely (seasonal)
    name: "sync-schedules",
    schedule: { kind: "cron", cronspec: "0 4 * * 1" },
    fn: internal.ctp.schedules.fetchSchedules,
  },
];

export async function registerCrons(
  ctx: MutationCtx,
  list: SyncCron[],
): Promise<{ registered: string[] }> {
  const registered: string[] = [];
  for (const { name, schedule, fn } of list) {
    if ((await crons.get(ctx, { name })) === null) {
      await crons.register(ctx, schedule, fn, {}, name);
      registered.push(name);
    }
  }
  return { registered };
}

async function deleteCrons(
  ctx: MutationCtx,
  list: SyncCron[],
): Promise<{ deleted: string[] }> {
  const deleted: string[] = [];
  for (const { name } of list) {
    if ((await crons.get(ctx, { name })) !== null) {
      await crons.delete(ctx, { name });
      deleted.push(name);
    }
  }
  return { deleted };
}

export const registerAllSyncCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ registered: string[] }> =>
    registerCrons(ctx, [...REALTIME_CRONS, ...STATIC_CRONS]),
});

export const registerRealtimeCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ registered: string[] }> =>
    registerCrons(ctx, REALTIME_CRONS),
});

export const registerStaticDataCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ registered: string[] }> =>
    registerCrons(ctx, STATIC_CRONS),
});

export const deregisterRealtimeCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ deleted: string[] }> =>
    deleteCrons(ctx, REALTIME_CRONS),
});

export const deleteAllSyncCrons = internalMutation({
  args: {},
  handler: async (ctx): Promise<{ deleted: string[] }> =>
    deleteCrons(ctx, [...REALTIME_CRONS, ...STATIC_CRONS]),
});

export const listAllCrons = internalQuery({
  args: {},
  handler: async (ctx) => crons.list(ctx),
});
