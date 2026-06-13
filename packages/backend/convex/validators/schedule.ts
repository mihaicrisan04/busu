import { v } from "convex/values";

// One (line, service day) timetable as built from a parsed ctpcj.ro CSV.
// `syncedAt` is stamped server-side by the mutation, not passed in.
export const scheduleValidator = v.object({
  routeShortName: v.string(),
  serviceDay: v.string(),
  routeLongName: v.string(),
  serviceName: v.string(),
  serviceStart: v.string(),
  inStopName: v.string(),
  outStopName: v.string(),
  inDepartures: v.array(v.string()),
  outDepartures: v.array(v.string()),
});
