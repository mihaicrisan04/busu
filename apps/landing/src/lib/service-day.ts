// Shared by the build-time loader and the browser script. Cluj is the only
// city so far; its clock decides which timetable column is "today".
export const CITY_TIME_ZONE = "Europe/Bucharest";

export const SERVICE_DAYS = ["lv", "s", "d"] as const;
export type ServiceDay = (typeof SERVICE_DAYS)[number];

// a service day runs past midnight: night runs at 00:05 belong after 23:30
export const SERVICE_DAY_START_MINUTES = 3 * 60;

export function serviceMinutes(time: string): number {
  const [h, m] = time.split(":").map(Number);
  const minutes = h * 60 + m;
  return minutes < SERVICE_DAY_START_MINUTES ? minutes + 24 * 60 : minutes;
}
