import { cronJobs } from "convex/server";
import { internal } from "./_generated/api";
import {
  STATIC_JOBS,
  TRIPS_EVERY_SECONDS,
  VEHICLES_EVERY_SECONDS,
} from "./syncSchedules";

// Intervals are bounded by the Tranzy quota of 5000 requests/day per key, not
// by what the UI could use: vehicles at 20s alone is 4320/day. The realtime
// jobs skip the fetch while no client is active, except through service hours
// on a deployment that collects always, within a daily request budget (see
// activity.ts and tranzy/usage.ts).
const crons = cronJobs();
const scheduled = { scheduled: true };

crons.interval(
  "sync-vehicles",
  { seconds: VEHICLES_EVERY_SECONDS },
  internal.tranzy.vehicles.fetchVehicles,
  scheduled,
);
// trips only supply a headsign label; stopTimes is what actually gates a
// vehicle appearing in arrivals, so vehicle cadence here would buy nothing
crons.interval(
  "sync-trips",
  { seconds: TRIPS_EVERY_SECONDS },
  internal.tranzy.trips.fetchTrips,
  scheduled,
);

crons.cron(
  "sync-routes",
  STATIC_JOBS["sync-routes"].cronspec,
  internal.tranzy.routes.fetchRoutes,
  scheduled,
);
crons.cron(
  "sync-stops",
  STATIC_JOBS["sync-stops"].cronspec,
  internal.tranzy.stops.fetchStops,
  scheduled,
);
crons.cron(
  "sync-stop-times",
  STATIC_JOBS["sync-stop-times"].cronspec,
  internal.tranzy.stopTimes.fetchStopTimes,
  scheduled,
);
crons.cron(
  "sync-shapes",
  STATIC_JOBS["sync-shapes"].cronspec,
  internal.tranzy.shapes.fetchShapes,
  scheduled,
);
crons.cron(
  "sync-agencies",
  STATIC_JOBS["sync-agencies"].cronspec,
  internal.tranzy.agencies.fetchAgencies,
  scheduled,
);
crons.cron(
  "sync-schedules",
  STATIC_JOBS["sync-schedules"].cronspec,
  internal.ctp.schedules.fetchSchedules,
  scheduled,
);

// owns "realtime jobs not running" (see realtimeHealth.ts)
crons.interval(
  "realtime-health",
  { minutes: 5 },
  internal.realtimeHealth.check,
  scheduled,
);

// owns every alert for the static jobs above (see staticHealth.ts)
crons.interval(
  "static-health",
  { minutes: 10 },
  internal.staticHealth.check,
  scheduled,
);

// ends Live Activities at expiry even while the vehicles sync is idle; the
// sync pushes their updates on its own ticks
crons.interval(
  "live-activities",
  { minutes: 1 },
  internal.liveActivities.push,
  {},
);
crons.cron("eta-cleanup", "30 2 * * *", internal.etaLearning.cleanup, {});
// 03:15 or 04:15 in Cluj, after the service day it rolls up has ended
crons.cron("eta-accuracy", "15 1 * * *", internal.etaAccuracy.rollupDay, {});

export default crons;
