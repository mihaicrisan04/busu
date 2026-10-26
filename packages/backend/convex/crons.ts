import { cronJobs } from "convex/server";
import { internal } from "./_generated/api";
import { STATIC_CRONSPECS } from "./syncSchedules";

// Intervals are bounded by the Tranzy quota of 5000 requests/day per key, not
// by what the UI could use: vehicles at 20s alone is 4320/day. The realtime
// jobs skip the fetch while no client is active (see activity.ts).
const crons = cronJobs();
const scheduled = { scheduled: true };

crons.interval(
  "sync-vehicles",
  { seconds: 20 },
  internal.tranzy.vehicles.fetchVehicles,
  scheduled,
);
// trips only supply a headsign label; stopTimes is what actually gates a
// vehicle appearing in arrivals, so vehicle cadence here would buy nothing
crons.interval(
  "sync-trips",
  { minutes: 5 },
  internal.tranzy.trips.fetchTrips,
  scheduled,
);

crons.cron(
  "sync-routes",
  STATIC_CRONSPECS["sync-routes"],
  internal.tranzy.routes.fetchRoutes,
  scheduled,
);
crons.cron(
  "sync-stops",
  STATIC_CRONSPECS["sync-stops"],
  internal.tranzy.stops.fetchStops,
  scheduled,
);
crons.cron(
  "sync-stop-times",
  STATIC_CRONSPECS["sync-stop-times"],
  internal.tranzy.stopTimes.fetchStopTimes,
  scheduled,
);
crons.cron(
  "sync-shapes",
  STATIC_CRONSPECS["sync-shapes"],
  internal.tranzy.shapes.fetchShapes,
  scheduled,
);
crons.cron(
  "sync-agencies",
  STATIC_CRONSPECS["sync-agencies"],
  internal.tranzy.agencies.fetchAgencies,
  scheduled,
);
crons.cron(
  "sync-schedules",
  STATIC_CRONSPECS["sync-schedules"],
  internal.ctp.schedules.fetchSchedules,
  scheduled,
);

export default crons;
