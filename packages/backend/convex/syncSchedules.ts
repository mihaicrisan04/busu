// The always-on sync jobs: UTC cronspecs shared by crons.ts and their Sentry
// cron monitors, so a run that fails or never happens gets noticed. Fixed
// clock times rather than intervals: intervals deployed together fire in the
// same second, and Tranzy caps bursts at 5 requests/second. Distinct minutes
// keep them apart. Hourly jobs alert after 2 failed runs in a row, daily and
// weekly ones after 1; `maxRuntimeMinutes` sits well above observed runs.
export const STATIC_JOBS = {
  "sync-routes": {
    cronspec: "7 * * * *",
    maxRuntimeMinutes: 5,
    failureThreshold: 2,
  },
  "sync-stops": {
    cronspec: "17 * * * *",
    maxRuntimeMinutes: 5,
    failureThreshold: 2,
  },
  "sync-stop-times": {
    cronspec: "27 * * * *",
    maxRuntimeMinutes: 10,
    failureThreshold: 2,
  },
  "sync-shapes": {
    cronspec: "37 3 * * *",
    maxRuntimeMinutes: 15,
    failureThreshold: 1,
  },
  "sync-agencies": {
    cronspec: "47 3 * * *",
    maxRuntimeMinutes: 5,
    failureThreshold: 1,
  },
  // scraped from ctpcj.ro, not Tranzy; CTP publishes changes on the day they
  // start, often mid-day, and swaps in short-lived holiday timetables
  "sync-schedules": {
    cronspec: "52 * * * *",
    maxRuntimeMinutes: 15,
    failureThreshold: 2,
  },
} as const;

// the realtime jobs' cron cadence (crons.ts), also what the Tranzy budget
// projects from (tranzy/usage.ts)
export const VEHICLES_EVERY_SECONDS = 20;
export const TRIPS_EVERY_SECONDS = 5 * 60;

export type StaticJob = keyof typeof STATIC_JOBS;
export type RealtimeJob = "sync-vehicles" | "sync-trips";
export type SyncJob = StaticJob | RealtimeJob;

export const isStaticJob = (job: string): job is StaticJob =>
  job in STATIC_JOBS;
