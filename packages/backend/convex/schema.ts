import { defineSchema, defineTable } from "convex/server";
import { v } from "convex/values";
import { syncOutcomeValidator } from "./validators/syncOutcome";

// GTFS-shaped transit data synced from the Tranzy API.
// Ported from crud-project-mihaicrisan04 — see .claude/plans for the full port plan.
export default defineSchema({
  vehicles: defineTable({
    vehicleId: v.optional(v.number()),
    label: v.optional(v.string()),
    latitude: v.optional(v.number()),
    longitude: v.optional(v.number()),
    timestamp: v.optional(v.string()),
    speed: v.optional(v.number()),
    routeId: v.optional(v.number()),
    tripId: v.optional(v.string()),
    vehicleType: v.optional(v.number()),
    bikeAccessible: v.optional(v.string()),
    wheelchairAccessible: v.optional(v.string()),
  })
    .index("by_label", ["label"])
    .index("by_route", ["routeId"])
    .index("by_trip", ["tripId"]),

  routes: defineTable({
    routeId: v.number(),
    agencyId: v.number(),
    routeShortName: v.string(),
    routeLongName: v.string(),
    routeType: v.number(), // GTFS: 0=tram, 3=bus, 11=trolleybus
    routeColor: v.optional(v.string()),
    routeDesc: v.optional(v.string()),
  })
    .index("by_route_id", ["routeId"])
    .index("by_agency", ["agencyId"])
    .index("by_type", ["routeType"])
    .index("by_short_name", ["routeShortName"]),

  trips: defineTable({
    routeId: v.number(),
    tripId: v.string(),
    tripHeadsign: v.string(),
    directionId: v.number(), // 0 or 1
    blockId: v.optional(v.number()),
    shapeId: v.string(),
    wheelchairAccessible: v.optional(v.number()),
    bikesAllowed: v.optional(v.number()),
  })
    .index("by_trip_id", ["tripId"])
    .index("by_route", ["routeId"])
    .index("by_shape", ["shapeId"]),

  shapes: defineTable({
    shapeId: v.string(),
    shapePtLat: v.number(),
    shapePtLon: v.number(),
    shapePtSequence: v.number(),
    shapeDistTraveled: v.optional(v.number()),
  })
    .index("by_shape_id", ["shapeId"])
    .index("by_shape_sequence", ["shapeId", "shapePtSequence"]),

  // one row per shape the sync stores (see shapes.ts); `pending` is a
  // destructive change waiting for a second identical observation
  shapeCatalog: defineTable({
    shapeId: v.string(),
    syncedAt: v.number(),
    pending: v.optional(
      v.object({
        kind: v.union(v.literal("remove"), v.literal("shrink")),
        fingerprint: v.string(),
        observedAt: v.number(),
      }),
    ),
  }).index("by_shape_id", ["shapeId"]),

  stops: defineTable({
    stopId: v.number(),
    stopName: v.string(),
    stopDesc: v.optional(v.string()),
    stopLat: v.number(),
    stopLon: v.number(),
    locationType: v.optional(v.number()), // 0-4 GTFS location type
    stopCode: v.optional(v.string()),
  })
    .index("by_stop_id", ["stopId"])
    .index("by_location_type", ["locationType"]),

  stopTimes: defineTable({
    tripId: v.string(),
    stopId: v.number(),
    stopSequence: v.number(),
    arrivalTime: v.optional(v.string()), // HH:MM:SS
    departureTime: v.optional(v.string()), // HH:MM:SS
    stopHeadsign: v.optional(v.string()),
    pickupType: v.optional(v.number()),
    dropOffType: v.optional(v.number()),
    shapeDistTraveled: v.optional(v.number()),
    timepoint: v.optional(v.number()),
  })
    .index("by_trip", ["tripId"])
    .index("by_stop", ["stopId"])
    .index("by_trip_sequence", ["tripId", "stopSequence"]),

  // Per-line departure timetables scraped from ctpcj.ro CSVs (Tranzy has no
  // schedule data). One row per (line, service day); departures are two
  // independent per-terminal lists. Joined to `routes` by routeShortName.
  // See convex/ctp/ and .claude/plans/review/ios-route-sheet-redesign.md (Track B).
  schedules: defineTable({
    routeShortName: v.string(), // join key to routes (== CTP line code)
    serviceDay: v.string(), // "lv" | "s" | "d"
    routeLongName: v.string(),
    serviceName: v.string(), // "Luni-Vineri" | "Sambata" | "Duminica"
    serviceStart: v.string(), // valid-from, "DD.MM.YYYY"
    inStopName: v.string(), // terminal A
    outStopName: v.string(), // terminal B
    inDepartures: v.array(v.string()), // "HH:MM" from terminal A
    outDepartures: v.array(v.string()), // "HH:MM" from terminal B
    syncedAt: v.number(),
  })
    .index("by_short_name", ["routeShortName"])
    .index("by_short_name_service", ["routeShortName", "serviceDay"])
    .index("by_service_day", ["serviceDay"]),

  agencies: defineTable({
    agencyId: v.union(v.number(), v.string()),
    agencyName: v.string(),
    agencyUrl: v.optional(v.string()),
    agencyTimezone: v.optional(v.string()),
    agencyLang: v.optional(v.string()),
  }).index("by_agency_id", ["agencyId"]),

  // singleton row — last time any client called activity.heartbeat;
  // gates the realtime sync jobs (see activity.ts). `activatedAt` marks the
  // heartbeat that ended the last idle stretch.
  clientActivity: defineTable({
    lastSeenAt: v.number(),
    activatedAt: v.optional(v.number()),
  }),

  // one row per sync job: the outcome of its latest run (see syncHealth.ts)
  syncHealth: defineTable({
    job: v.string(),
    lastAttemptStartedAt: v.number(),
    previousAttemptStartedAt: v.optional(v.number()),
    lastAcceptedAt: v.optional(v.number()),
    lastOutcome: v.optional(syncOutcomeValidator),
    // start of the run `lastOutcome` belongs to; begin moves
    // lastAttemptStartedAt ahead before a run has an outcome
    lastOutcomeAt: v.optional(v.number()),
    consecutiveFailures: v.number(),
    failureSince: v.optional(v.number()),
    pendingDestructive: v.optional(
      v.object({ fingerprint: v.string(), observedAt: v.number() }),
    ),
    // realtime jobs only: an open incident notifies on open, every 6h and on
    // recovery; everything in between is a diagnostic
    incidentOpen: v.optional(v.boolean()),
    incidentClass: v.optional(v.string()),
    incidentFingerprint: v.optional(v.array(v.string())),
    lastNotifiedAt: v.optional(v.number()),
  }).index("by_job", ["job"]),

  // landing page email waitlist (apps/landing); missing platform = "ios"
  waitlist: defineTable({
    email: v.string(),
    locale: v.string(), // "ro" | "en"
    platform: v.optional(v.union(v.literal("ios"), v.literal("android"))),
  }).index("by_email", ["email"]),

  // deviceId-based for now; moves to Clerk user IDs once auth lands
  // (see .claude/plans/backlog/clerk-auth.md)
  favorites: defineTable({
    deviceId: v.string(),
    routeId: v.number(),
  })
    .index("by_device", ["deviceId"])
    .index("by_device_route", ["deviceId", "routeId"]),

  // Per-user app settings — one document per user. Keyed by `deviceId` today
  // (anonymous, same model as `favorites`); `clerkUserId` is reserved for when
  // Clerk auth lands and becomes the primary key (deviceId → userId migration,
  // see .claude/plans/backlog/clerk-auth.md). Add a field per new synced
  // setting; the server normalises missing docs to defaults (userPreferences.ts).
  userPreferences: defineTable({
    deviceId: v.string(),
    clerkUserId: v.optional(v.string()),
    detailedBusMarkers: v.boolean(), // map: show vehicle type + line on each bus
    updatedAt: v.number(),
  })
    .index("by_device", ["deviceId"])
    .index("by_clerk_user", ["clerkUserId"]),
});
