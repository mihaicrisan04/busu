import { type Infer, v } from "convex/values";
import { etaSourceValidator } from "../etaModel";
import schema from "../schema";

// What the public queries and actions return, checked by Convex on every
// call. The apps decode these by hand; fixtures/ holds a sample of each.

const { routes, stops, trips, shapes, schedules } = schema.tables;

export const routeDoc = v.object({
  _id: v.id("routes"),
  _creationTime: v.number(),
  ...routes.validator.fields,
});

export const stopDoc = v.object({
  _id: v.id("stops"),
  _creationTime: v.number(),
  ...stops.validator.fields,
});

const tripDoc = v.object({
  _id: v.id("trips"),
  _creationTime: v.number(),
  ...trips.validator.fields,
});

const shapePointDoc = v.object({
  _id: v.id("shapes"),
  _creationTime: v.number(),
  ...shapes.validator.fields,
});

export const scheduleDoc = v.object({
  _id: v.id("schedules"),
  _creationTime: v.number(),
  ...schedules.validator.fields,
});

export const changedSchedules = v.object({
  changed: v.array(scheduleDoc),
  removed: v.array(v.string()), // "line:serviceDay"
});
export type ChangedSchedules = Infer<typeof changedSchedules>;

export const liveVehicle = v.object({
  _id: v.id("vehicles"),
  label: v.optional(v.string()),
  latitude: v.number(),
  longitude: v.number(),
  timestamp: v.string(),
  speed: v.optional(v.number()),
  routeId: v.number(),
  tripId: v.optional(v.string()),
  routeShortName: v.string(),
  routeColor: v.optional(v.string()),
  routeType: v.number(),
  wheelchairAccessible: v.optional(v.string()),
  bikeAccessible: v.optional(v.string()),
});

// The arrays of `routes` line up with each other, and so do those of
// `vehicles`; `vehicles.routes` holds positions in the `routes` arrays.
export const liveFleetResult = v.object({
  routes: v.object({
    ids: v.array(v.number()),
    shortNames: v.array(v.string()),
    colors: v.array(v.nullable(v.string())),
    types: v.array(v.number()),
  }),
  newestFix: v.number(), // epoch ms
  vehicles: v.object({
    ids: v.array(v.id("vehicles")),
    labels: v.array(v.nullable(v.string())),
    latitudes: v.array(v.number()),
    longitudes: v.array(v.number()),
    secondsBeforeNewest: v.array(v.number()),
    routes: v.array(v.number()),
    tripIds: v.array(v.nullable(v.string())),
  }),
});

const stopRoute = v.object({
  routeId: v.number(),
  routeShortName: v.string(),
  routeType: v.number(),
});

export const stopRoutesRow = v.object({
  stopId: v.number(),
  routes: v.array(stopRoute),
});
export type StopRoutes = Infer<typeof stopRoutesRow>;

// [stopId, ...routeIds]: field names on every stop would double the answer
export const stopRouteIdsRow = v.array(v.number());
export type StopRouteIds = Infer<typeof stopRouteIdsRow>;

export const stopArrival = v.object({
  vehicleId: v.id("vehicles"),
  label: v.optional(v.string()),
  routeId: v.number(),
  routeShortName: v.string(),
  routeType: v.number(),
  routeColor: v.optional(v.string()),
  tripId: v.string(),
  headsign: v.string(),
  etaMinutes: v.number(),
  stopsAway: v.number(),
  positionAt: v.number(),
  etaSource: etaSourceValidator,
});

export const busStopEta = v.object({
  stopId: v.number(),
  etaMinutes: v.number(),
});
export type BusStopEta = Infer<typeof busStopEta>;

export const stopPass = v.object({
  routeId: v.number(),
  routeShortName: v.string(),
  routeType: v.number(),
  routeColor: v.optional(v.string()),
  tripId: v.string(),
  directionId: v.number(),
  headsign: v.string(),
  time: v.string(),
  at: v.number(),
  exact: v.boolean(),
});
export type StopPass = Infer<typeof stopPass>;

export const stopDayLine = v.object({
  routeShortName: v.string(),
  routeType: v.number(),
  directionId: v.number(),
  headsign: v.string(),
  exact: v.boolean(),
  passes: v.array(v.number()),
});

export const routeBundleResult = v.union(
  v.null(),
  v.object({
    route: routeDoc,
    trips: v.array(tripDoc),
    activeTrip: v.union(tripDoc, v.null()),
    shapes: v.array(
      v.object({
        tripId: v.string(),
        directionId: v.number(),
        shapeId: v.string(),
        points: v.array(shapePointDoc),
        // instead of `points`, when the caller asked for encodedShapes
        polyline: v.optional(v.string()),
      }),
    ),
    stops: v.array(
      v.object({
        ...stopDoc.fields,
        arrivalTime: v.optional(v.string()),
        sequence: v.number(),
      }),
    ),
  }),
);
export type RouteBundle = Infer<typeof routeBundleResult>;
