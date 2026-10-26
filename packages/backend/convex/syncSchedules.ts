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
  // scraped from ctpcj.ro, not Tranzy; timetables change rarely (seasonal)
  "sync-schedules": {
    cronspec: "0 4 * * 1",
    maxRuntimeMinutes: 15,
    failureThreshold: 1,
  },
} as const;

export type StaticJob = keyof typeof STATIC_JOBS;
export type RealtimeJob = "sync-vehicles" | "sync-trips";
export type SyncJob = StaticJob | RealtimeJob;

export const isStaticJob = (job: string): job is StaticJob =>
  job in STATIC_JOBS;
