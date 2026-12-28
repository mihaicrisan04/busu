import { v } from "convex/values";

// How old a job's last accepted run may get before staticHealth.ts stops
// pinging: two failed runs in a row for hourly jobs, one for daily ones. Daily
// leaves room for shapes, which confirms a big change an hour after its run.
const HOURLY_STALE_MINUTES = 2.5 * 60;
const DAILY_STALE_MINUTES = 26 * 60;

// The always-on sync jobs and their UTC cronspecs. Fixed clock times rather
// than intervals: intervals deployed together fire in the same second, and
// Tranzy caps bursts at 5 requests/second. Distinct minutes keep them apart.
export const STATIC_JOBS = {
  "sync-routes": {
    upstream: "tranzy",
    cronspec: "7 * * * *",
    staleAfterMinutes: HOURLY_STALE_MINUTES,
  },
  "sync-stops": {
    upstream: "tranzy",
    cronspec: "17 * * * *",
    staleAfterMinutes: HOURLY_STALE_MINUTES,
  },
  "sync-stop-times": {
    upstream: "tranzy",
    cronspec: "27 * * * *",
    staleAfterMinutes: HOURLY_STALE_MINUTES,
  },
  "sync-shapes": {
    upstream: "tranzy",
    cronspec: "37 3 * * *",
    staleAfterMinutes: DAILY_STALE_MINUTES,
  },
  "sync-agencies": {
    upstream: "tranzy",
    cronspec: "47 3 * * *",
    staleAfterMinutes: DAILY_STALE_MINUTES,
  },
  // scraped from ctpcj.ro, not Tranzy; CTP publishes changes on the day they
  // start, often mid-day, and swaps in short-lived holiday timetables
  "sync-schedules": {
    upstream: "ctpcj.ro",
    cronspec: "52 * * * *",
    staleAfterMinutes: HOURLY_STALE_MINUTES,
  },
} as const;

// the realtime jobs' cron cadence (crons.ts), also what the Tranzy budget
// projects from (tranzy/usage.ts)
export const VEHICLES_EVERY_SECONDS = 20;
export const TRIPS_EVERY_SECONDS = 5 * 60;

export type StaticJob = keyof typeof STATIC_JOBS;

// How often a "M * * * *" or "M H * * *" cronspec (UTC) fires in [from, to).
export function cronFires(cronspec: string, from: number, to: number) {
  const [minute, hour, ...rest] = cronspec.split(" ");
  if (rest.some((field) => field !== "*") || minute === "*") {
    throw new Error(`unsupported cronspec: ${cronspec}`);
  }
  let fires = 0;
  const start = new Date(from);
  start.setUTCMinutes(Number(minute), 0, 0);
  for (let at = start.getTime(); at < to; at += 3600_000) {
    const matches = hour === "*" || new Date(at).getUTCHours() === Number(hour);
    if (at >= from && matches) fires++;
  }
  return fires;
}

// Tranzy requests the static jobs make in [from, to), one per run.
export const staticTranzyCalls = (from: number, to: number) =>
  Object.values(STATIC_JOBS)
    .filter((job) => job.upstream === "tranzy")
    .reduce((calls, job) => calls + cronFires(job.cronspec, from, to), 0);
const REALTIME_JOBS = ["sync-vehicles", "sync-trips"] as const;
export type RealtimeJob = (typeof REALTIME_JOBS)[number];
export type SyncJob = StaticJob | RealtimeJob;

export const syncJobValidator = v.union(
  ...[...(Object.keys(STATIC_JOBS) as StaticJob[]), ...REALTIME_JOBS].map(
    (job) => v.literal(job),
  ),
);

export const isStaticJob = (job: string): job is StaticJob =>
  job in STATIC_JOBS;
