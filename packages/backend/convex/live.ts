import { api } from "./_generated/api";
import { httpAction } from "./_generated/server";
import { secondsToWait } from "./limits";

type LiveVehicle = {
  label?: string;
  routeId: number;
  tripId?: string;
  latitude: number;
  longitude: number;
};

// 5 decimals is about a metre: finer than GPS, and it keeps the payload small
const coordinate = (degrees: number) => Math.round(degrees * 1e5) / 1e5;

// Every vehicle running a trip, with only what it takes to draw it. One
// without a trip can't be placed in a direction, so the line pages leave it out (BUSU-129).
export function liveSnapshot(vehicles: LiveVehicle[]) {
  return {
    vehicles: vehicles.flatMap((v) =>
      v.label === undefined || v.tripId === undefined
        ? []
        : [
            {
              label: v.label,
              routeId: v.routeId,
              tripId: v.tripId,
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

// A query string would be a new CDN entry on every request, and the answer
// never depends on one, so those are turned away before any read (BUSU-130).
export const liveJson = httpAction(async (ctx, request) => {
  if (new URL(request.url).search) {
    return new Response("live.json takes no parameters", { status: 400 });
  }
  const seconds = await secondsToWait(ctx, "live", request);
  if (seconds > 0) {
    return new Response("Too many requests", {
      status: 429,
      headers: { "Retry-After": String(seconds) },
    });
  }
  const vehicles = await ctx.runQuery(api.queries.liveVehicles, {});
  return new Response(JSON.stringify(liveSnapshot(vehicles)), {
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "public, max-age=0, must-revalidate",
      "CDN-Cache-Control": `max-age=${CDN_SECONDS}`,
    },
  });
});
