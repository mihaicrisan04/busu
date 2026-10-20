import { internal } from "../_generated/api";
import { internalAction } from "../_generated/server";
import { syncJob } from "../sentry";
import { pick, tranzyFetch } from "./lib";

export const fetchStops = internalAction({
  args: {},
  handler: syncJob("sync-stops", async (ctx) => {
    try {
      const stops = await tranzyFetch<
        Array<{
          stop_id: number;
          stop_name: string;
          stop_desc?: string | null;
          stop_lat: number;
          stop_lon: number;
          location_type?: 0 | 1 | 2 | 3 | 4 | null;
          stop_code: string | null;
        }>
      >({ endpoint: "stops" });

      await ctx.runMutation(internal.stops.updateStops, {
        stops: pick(stops, [
          "stop_id",
          "stop_name",
          "stop_desc",
          "stop_lat",
          "stop_lon",
          "location_type",
          "stop_code",
        ]),
      });

      return { success: true, count: stops.length };
    } catch (error) {
      console.error("Failed to fetch stops:", error);
      throw error;
    }
  }),
});
