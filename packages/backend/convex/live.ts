import { api } from "./_generated/api";
import { httpAction } from "./_generated/server";

type LiveVehicle = {
  label?: string;
  routeId: number;
  tripId?: string;
  latitude: number;
  longitude: number;
};

// 5 decimals is about a metre: finer than GPS, and it keeps the payload small
const coordinate = (degrees: number) => Math.round(degrees * 1e5) / 1e5;

// every vehicle on the map, with only what it takes to draw it
export function liveSnapshot(vehicles: LiveVehicle[]) {
  return {
    vehicles: vehicles.flatMap((v) =>
      v.label === undefined
        ? []
        : [
            {
              label: v.label,
              routeId: v.routeId,
              tripId: v.tripId ?? null,
              lat: coordinate(v.latitude),
              lon: coordinate(v.longitude),
            },
          ],
    ),
  };
}

// The landing's line pages poll this through busu-cluj.app/live.json, where
// the CDN keeps one copy for every visitor (BUSU-128). Reading never wakes the
// vehicle sync: positions older than the map's limit are simply absent.
const CDN_SECONDS = 5;

export const liveJson = httpAction(async (ctx) => {
  const vehicles = await ctx.runQuery(api.queries.liveVehicles, {});
  return new Response(JSON.stringify(liveSnapshot(vehicles)), {
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "public, max-age=0, must-revalidate",
      "CDN-Cache-Control": `max-age=${CDN_SECONDS}`,
    },
  });
});
