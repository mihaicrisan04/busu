import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { type SyncResult, syncArgs, syncJob } from "../syncJob";
import {
  int,
  mapFeed,
  num,
  oneOf,
  orNull,
  STATIC_FETCH,
  str,
  strOrNull,
  tranzyFetch,
} from "./lib";

const LOCATION_TYPES = [0, 1, 2, 3, 4] as const;
const locationType = orNull((value, field) =>
  oneOf(value, field, LOCATION_TYPES),
);

export const fetchStops = internalAction({
  args: syncArgs,
  handler: syncJob(
    "sync-stops",
    async (ctx, { startedAt }): Promise<SyncResult> => {
      const stops = mapFeed(
        "stops",
        await tranzyFetch({ ctx, endpoint: "stops", ...STATIC_FETCH }),
        (s) => ({
          stop_id: int(s.stop_id, "stop_id"),
          stop_name: str(s.stop_name, "stop_name"),
          stop_desc: strOrNull(s.stop_desc, "stop_desc"),
          stop_lat: num(s.stop_lat, "stop_lat"),
          stop_lon: num(s.stop_lon, "stop_lon"),
          location_type: locationType(s.location_type, "location_type"),
          stop_code: strOrNull(s.stop_code, "stop_code"),
        }),
        (s) => s.stop_id,
      );
      if (stops.length === 0) {
        return { outcome: "degraded", reason: "empty feed" };
      }

      const { held } = await ctx.runMutation(internal.stops.updateStops, {
        stops,
        runStartedAt: startedAt,
      });
      if (held) return { outcome: "degraded", reason: held };
      return { outcome: "accepted", count: stops.length };
    },
  ),
});
