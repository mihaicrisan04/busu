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
  intervalMs: number;
  fn: SchedulableFunctionReference;
};

// Intervals are bounded by the Tranzy quota of 5000 requests/day per key, not
// by what the UI could use: vehicles at 20s alone is 4320/day.

// only run while a client is active — armed by activity.heartbeat,
// disarmed by the fetch actions themselves once clients go idle
export const REALTIME_CRONS: SyncCron[] = [
  {
    name: "sync-vehicles",
    intervalMs: 20_000,
    fn: internal.tranzy.vehicles.fetchVehicles,
  },
  {
    // trips only supply a headsign label; stopTimes (hourly) is what actually
    // gates a vehicle appearing in arrivals, so matching vehicle cadence here
    // bought nothing and cost half the realtime quota
    name: "sync-trips",
    intervalMs: 300_000,
    fn: internal.tranzy.trips.fetchTrips,
  },
];

// always-on; cheap enough to keep static data fresh for cold app-opens
export const STATIC_CRONS: SyncCron[] = [
  {
    // reference data that effectively never changes; 2 min cost 720 req/day
    name: "sync-routes",
    intervalMs: 3_600_000,
    fn: internal.tranzy.routes.fetchRoutes,
  },
  {
    name: "sync-stops",
    intervalMs: 3_600_000,
    fn: internal.tranzy.stops.fetchStops,
  },
  {
    name: "sync-stop-times",
    intervalMs: 3_600_000,
    fn: internal.tranzy.stopTimes.fetchStopTimes,
  },
  {
    name: "sync-shapes",
    intervalMs: 86_400_000,
    fn: internal.tranzy.shapes.fetchShapes,
  },
  {
    name: "sync-agencies",
    intervalMs: 86_400_000,
    fn: internal.tranzy.agencies.fetchAgencies,
  },
  {
    // scraped from ctpcj.ro, not Tranzy; timetables change rarely (seasonal)
    name: "sync-schedules",
    intervalMs: 604_800_000, // weekly
    fn: internal.ctp.schedules.fetchSchedules,
  },
];

export async function registerCrons(
  ctx: MutationCtx,
  list: SyncCron[],
): Promise<{ registered: string[] }> {
  const registered: string[] = [];
  for (const { name, intervalMs, fn } of list) {
    if ((await crons.get(ctx, { name })) === null) {
      await crons.register(
        ctx,
        { kind: "interval", ms: intervalMs },
        fn,
        {},
        name,
      );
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
