import type { Doc } from "./_generated/dataModel";
import type { QueryCtx } from "./_generated/server";
import { travelMinutes } from "./etaModel";
import { memo, type Network, servingTrips, tripModel } from "./network";
import { clockTime, nextPass, terminalDepartures } from "./timetable";

// For each trip serving the stop: today's departures from its terminal, the
// travel time to the stop, and how to turn service minutes into epoch ms.
export async function stopTripPlans(
  ctx: QueryCtx,
  network: Network,
  stopId: number,
) {
  const startOfMinute = network.now - (network.now % 60_000);
  const schedules = new Map<string, Promise<Doc<"schedules"> | null>>();
  const schedule = (routeShortName: string, serviceDay: string) =>
    memo(schedules, `${routeShortName}:${serviceDay}`, () =>
      ctx.db
        .query("schedules")
        .withIndex("by_short_name_service", (q) =>
          q.eq("routeShortName", routeShortName).eq("serviceDay", serviceDay),
        )
        .first(),
    );

  const plans = await Promise.all(
    (await servingTrips(ctx, network, stopId)).map(async (tripId) => {
      const model = await tripModel(ctx, tripId, network);
      if (!model) return null;
      const { route, trip, clock, stops, chain } = model;
      const day = await schedule(route.routeShortName, clock.serviceDay);
      const targetIdx = stops.findIndex((s) => s.stopId === stopId);
      // at its last stop a trip only ends; that's no departure to show
      if (!day || targetIdx === -1 || targetIdx === stops.length - 1) {
        return null;
      }
      const { departures, matched } = terminalDepartures(
        day,
        stops[0].name,
        trip.directionId,
      );
      return {
        route,
        trip,
        clock,
        departures,
        offset: travelMinutes(chain.cumKm[targetIdx]),
        exact: matched && targetIdx === 0,
        at: (pass: number) => startOfMinute + (pass - clock.minutes) * 60_000,
      };
    }),
  );
  return plans.filter((p) => p !== null);
}

// The next scheduled pass at a stop for every line+direction serving it.
export async function stopTimetablePasses(
  ctx: QueryCtx,
  network: Network,
  stopId: number,
) {
  const plans = await stopTripPlans(ctx, network, stopId);
  return plans
    .flatMap(({ route, trip, departures, offset, exact, clock, at }) => {
      const pass = nextPass(departures, offset, clock.minutes);
      if (pass === undefined) return [];
      return [
        {
          routeId: route.routeId,
          routeShortName: route.routeShortName,
          routeType: route.routeType,
          routeColor: route.routeColor,
          tripId: trip.tripId,
          directionId: trip.directionId,
          headsign: trip.tripHeadsign,
          time: clockTime(pass),
          at: at(pass),
          exact,
        },
      ];
    })
    .sort(
      (a, b) => a.at - b.at || a.routeShortName.localeCompare(b.routeShortName),
    );
}
