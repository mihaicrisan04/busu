// UTC cronspecs for the always-on sync jobs — shared by the cron registry and
// the Sentry cron monitors, so a run that fails or never happens gets noticed.
// Fixed clock times rather than intervals: registering six intervals in one
// mutation makes them all fire in the same second, and Tranzy caps bursts at
// 5 requests/second. Distinct minutes keep them apart.
export const STATIC_CRONSPECS = {
  "sync-routes": "7 * * * *",
  "sync-stops": "17 * * * *",
  "sync-stop-times": "27 * * * *",
  "sync-shapes": "37 3 * * *",
  "sync-agencies": "47 3 * * *",
  // scraped from ctpcj.ro, not Tranzy; timetables change rarely (seasonal)
  "sync-schedules": "0 4 * * 1",
} as const;

export type StaticSyncJob = keyof typeof STATIC_CRONSPECS;
export type SyncJob = StaticSyncJob | "sync-vehicles" | "sync-trips";
