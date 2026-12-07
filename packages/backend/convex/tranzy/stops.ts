import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncArgs } from "../syncJob";
import { int, num, oneOf, optStr, orAbsent, STATIC_FETCH, str } from "./lib";
import { type Mirror, mirrorJob, mirrorMutation, type Written } from "./mirror";

const LOCATION_TYPES = [0, 1, 2, 3, 4] as const;
const locationType = orAbsent((value, field) =>
  oneOf(value, field, LOCATION_TYPES),
);

const mirror: Mirror<"stops"> = {
  job: "sync-stops",
  table: "stops",
  key: (row) => row.stopId,
};

export const updateStops = mirrorMutation(mirror);

export const fetchStops = internalAction({
  args: syncArgs,
  handler: mirrorJob(mirror, {
    endpoint: "stops",
    fetch: STATIC_FETCH,
    read: (s) => ({
      stopId: int(s.stop_id, "stop_id"),
      stopName: str(s.stop_name, "stop_name"),
      stopDesc: optStr(s.stop_desc, "stop_desc"),
      stopLat: num(s.stop_lat, "stop_lat"),
      stopLon: num(s.stop_lon, "stop_lon"),
      locationType: locationType(s.location_type, "location_type"),
      stopCode: optStr(s.stop_code, "stop_code"),
    }),
    write: (ctx, args): Promise<Written> =>
      ctx.runMutation(internal.tranzy.stops.updateStops, args),
  }),
});
