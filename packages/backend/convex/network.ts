import type { Doc, Id } from "./_generated/dataModel";
import type { QueryCtx } from "./_generated/server";
import {
  ALL_HOURS,
  buildChain,
  type Chain,
  type ChainStop,
  hourBucket,
  learnedSeconds,
  type SegmentEstimate,
  type SegmentLookup,
} from "./etaModel";
import {
  type ServiceClock,
  serviceClock,
  terminalDepartures,
} from "./timetable";

// The network as one transaction sees it at `now`: the static tables read
// once, and every trip model, segment set and stop's trips built from them.
// Stops left out of `loadNetwork` are read one by one when a trip calls there.
export type Network = {
  now: number;
  routes: Map<number, Doc<"routes">>;
  trips: Map<string, Doc<"trips">>;
  stops: Map<number, Promise<Doc<"stops"> | null>>;
  clocks: Map<number | string, ServiceClock>;
  models: Map<string, Promise<TripModel | null>>;
  segments: Map<string, Promise<Segments>>;
  serving: Map<number, Promise<string[]>>;
  schedules: Map<string, Promise<Doc<"schedules"> | null>>;
  vehicles?: Promise<Doc<"vehicles">[]>;
};

export async function loadNetwork(
  ctx: QueryCtx,
  now: number,
  { allStops = true } = {},
): Promise<Network> {
  const [routes, trips, stops, agencies] = await Promise.all([
    ctx.db.query("routes").collect(),
    ctx.db.query("trips").collect(),
    allStops ? ctx.db.query("stops").collect() : [],
    ctx.db.query("agencies").collect(),
  ]);
  return {
    now,
    routes: new Map(routes.map((r) => [r.routeId, r])),
    trips: new Map(trips.map((t) => [t.tripId, t])),
    stops: new Map(stops.map((s) => [s.stopId, Promise.resolve(s)])),
    clocks: new Map(
      agencies.flatMap((a) =>
        a.agencyTimezone
          ? [[a.agencyId, serviceClock(now, a.agencyTimezone)] as const]
          : [],
      ),
    ),
    models: new Map(),
    segments: new Map(),
    serving: new Map(),
    schedules: new Map(),
  };
}

export function memo<K, V>(
  cache: Map<K, Promise<V>>,
  key: K,
  load: () => Promise<V>,
) {
  let value = cache.get(key);
  if (!value) {
    value = load();
    cache.set(key, value);
  }
  return value;
}

export function networkVehicles(ctx: QueryCtx, network: Network) {
  network.vehicles ??= ctx.db.query("vehicles").collect();
  return network.vehicles;
}

// The trips that call at a stop.
export function servingTrips(
  ctx: QueryCtx,
  network: Network,
  stopId: number,
): Promise<string[]> {
  return memo(network.serving, stopId, async () => {
    const times = await ctx.db
      .query("stopTimes")
      .withIndex("by_stop", (q) => q.eq("stopId", stopId))
      .collect();
    return [...new Set(times.map((st) => st.tripId))];
  });
}

export type TripModel = {
  trip: Doc<"trips">;
  route: Doc<"routes">;
  clock: ServiceClock;
  bucket: number;
  stops: ChainStop[];
  chain: Chain;
};

// A trip with its route, its city's clock and its stops as a chain; null when
// any of that is missing or it has fewer than two stops.
export function tripModel(
  ctx: QueryCtx,
  tripId: string,
  network: Network,
): Promise<TripModel | null> {
  return memo(network.models, tripId, async () => {
    const trip = network.trips.get(tripId);
    const route = trip && network.routes.get(trip.routeId);
    const clock = route && network.clocks.get(route.agencyId);
    if (!trip || !route || !clock) return null;
    const times = await ctx.db
      .query("stopTimes")
      .withIndex("by_trip_sequence", (q) => q.eq("tripId", tripId))
      .collect();
    const calls = await Promise.all(
      times.map(({ stopId }) =>
        memo(network.stops, stopId, () =>
          ctx.db
            .query("stops")
            .withIndex("by_stop_id", (q) => q.eq("stopId", stopId))
            .first(),
        ),
      ),
    );
    const stops = calls.flatMap((stop): ChainStop[] =>
      stop
        ? [
            {
              stopId: stop.stopId,
              name: stop.stopName,
              lat: stop.stopLat,
              lon: stop.stopLon,
            },
          ]
        : [],
    );
    if (stops.length < 2) return null;
    return {
      trip,
      route,
      clock,
      bucket: hourBucket(clock),
      stops,
      chain: buildChain(stops),
    };
  });
}

// Departures from a trip's terminal in its line's ctpcj.ro timetable for
// `serviceDay`; null when the line has none that day.
export async function tripDepartures(
  ctx: QueryCtx,
  network: Network,
  { route, trip, stops }: TripModel,
  serviceDay: string,
) {
  const schedule = await memo(
    network.schedules,
    `${route.routeShortName}:${serviceDay}`,
    () =>
      ctx.db
        .query("schedules")
        .withIndex("by_short_name_service", (q) =>
          q
            .eq("routeShortName", route.routeShortName)
            .eq("serviceDay", serviceDay),
        )
        .first(),
  );
  return (
    schedule && terminalDepartures(schedule, stops[0].name, trip.directionId)
  );
}

export type SegmentEntry = {
  bucket: number;
  fromStopId: number;
  toStopId: number;
  estimate: SegmentEstimate;
  id?: Id<"segmentStats">;
  dirty?: boolean;
};

export type Segments = Map<string, SegmentEntry>;

export const segmentKey = (bucket: number, from: number, to: number) =>
  `${bucket}:${from}>${to}`;

// A shape's learned segments for one hour bucket and across all hours: two
// reads bounded by the shape's stops.
export async function loadSegments(
  ctx: QueryCtx,
  shapeId: string,
  bucket: number,
): Promise<Segments> {
  const rows = await Promise.all(
    [bucket, ALL_HOURS].map((b) =>
      ctx.db
        .query("segmentStats")
        .withIndex("by_shape_bucket", (q) =>
          q.eq("shapeId", shapeId).eq("bucket", b),
        )
        .collect(),
    ),
  );
  return new Map(
    rows
      .flat()
      .map(({ _id, bucket, fromStopId, toStopId, seconds, samples }) => [
        segmentKey(bucket, fromStopId, toStopId),
        {
          id: _id,
          bucket,
          fromStopId,
          toStopId,
          estimate: { seconds, samples },
        },
      ]),
  );
}

export function tripSegments(
  ctx: QueryCtx,
  model: TripModel,
  network: Network,
): Promise<Segments> {
  return memo(network.segments, `${model.trip.shapeId}:${model.bucket}`, () =>
    loadSegments(ctx, model.trip.shapeId, model.bucket),
  );
}

// The hour's estimate when it has enough samples, else the all-hours one.
export function segmentLookup(
  segments: Segments,
  bucket: number,
): SegmentLookup {
  return (from, to) =>
    learnedSeconds(
      segments.get(segmentKey(bucket, from, to))?.estimate,
      segments.get(segmentKey(ALL_HOURS, from, to))?.estimate,
    );
}
