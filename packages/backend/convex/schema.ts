import { defineSchema, defineTable } from "convex/server";
import { v } from "convex/values";
import { dayKindValidator } from "./calendar";
import { etaSourceValidator } from "./etaModel";
import {
  customerFields,
  environmentValidator,
  plusEventFields,
} from "./plus/state";
import { syncOutcomeValidator } from "./validators/syncOutcome";

// a stop a run passed: its index in the trip's stop chain and the seconds
// since the run's first pass
const passValidator = v.object({ i: v.number(), t: v.number() });

// a push-updated Live Activity, whatever it follows
const liveActivityFields = {
  platform: v.literal("ios"),
  pushToken: v.string(),
  stopId: v.number(),
  expiresAt: v.number(),
  lastSentHash: v.optional(v.string()),
  lastSentAt: v.optional(v.number()),
  leaseId: v.optional(v.string()),
  leaseUntil: v.optional(v.number()),
  endingSince: v.optional(v.number()),
  // the RevenueCat app user id: once the Busu+ gift ends, only entitled
  // activities get pushes
  appUserId: v.optional(v.string()),
};

// GTFS-shaped transit data synced from the Tranzy API.
// Ported from crud-project-mihaicrisan04 (history: .claude/docs/shipped/port-transit-backend.md).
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
  // independent per-terminal lists, oriented at ingest so `in` is GTFS
  // direction 0's terminal. Joined to `routes` by routeShortName.
  // See convex/ctp/ and ios-route-sheet-redesign.md (Track B).
  schedules: defineTable({
    routeShortName: v.string(), // join key to routes (== CTP line code)
    serviceDay: v.string(), // "lv" | "s" | "d"
    routeLongName: v.string(),
    serviceName: v.string(), // "Luni-Vineri" | "Sambata" | "Duminica"
    serviceStart: v.string(), // valid-from, "DD.MM.YYYY"
    inStopName: v.string(), // direction 0's terminal
    outStopName: v.string(), // direction 1's terminal
    inDepartures: v.array(v.string()), // "HH:MM" from direction 0's terminal
    outDepartures: v.array(v.string()), // "HH:MM" from direction 1's terminal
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

  // Learned travel time between consecutive stops of a shape (etaLearning.ts):
  // per hour bucket (etaModel.hourBucket) and once across all hours (-1)
  segmentStats: defineTable({
    routeId: v.number(),
    shapeId: v.string(),
    fromStopId: v.number(),
    toStopId: v.number(),
    bucket: v.number(),
    seconds: v.number(),
    samples: v.number(),
    updatedAt: v.number(),
  })
    .index("by_shape_bucket", ["shapeId", "bucket"])
    .index("by_updated", ["updatedAt"]),

  // per vehicle (fleet label): the last stop it was seen passing on its trip,
  // and at most one pending prediction checked when it passes that stop
  etaProgress: defineTable({
    label: v.string(),
    tripId: v.string(),
    passedIdx: v.optional(v.number()),
    passedAt: v.optional(v.number()),
    prediction: v.optional(
      v.object({
        stopIdx: v.number(),
        madeAt: v.number(),
        arrivesAt: v.number(),
        source: etaSourceValidator,
      }),
    ),
    // the farthest the run got, kept while the bus is back from it near a
    // stop: it may be turning around there
    reached: v.optional(v.object({ progressKm: v.number(), at: v.number() })),
    // the latest position learned from: older moves are already stale
    fixAt: v.optional(v.number()),
    // the stops this run passed so far, written to tripRuns when it ends
    run: v.optional(
      v.object({
        startedAt: v.number(),
        routeId: v.number(),
        shapeId: v.string(),
        passes: v.array(passValidator),
      }),
    ),
    updatedAt: v.number(),
  })
    .index("by_label", ["label"])
    .index("by_updated", ["updatedAt"]),

  // a resolved prediction: predicted vs observed pass, for etaAccuracy
  etaErrors: defineTable({
    source: etaSourceValidator,
    horizonSeconds: v.number(),
    errorSeconds: v.number(), // observed − predicted
    at: v.number(),
    routeId: v.optional(v.number()),
    stopId: v.optional(v.number()),
    // the predicted arrival's service day and half-hour (calendar.slotOf)
    serviceDate: v.optional(v.string()),
    slot: v.optional(v.number()),
  })
    .index("by_at", ["at"])
    .index("by_date", ["serviceDate"]),

  // a service day's prediction accuracy (etaAccuracy.ts), kept for months
  // while raw etaErrors go after 14 days
  etaAccuracyDaily: defineTable({
    serviceDate: v.string(),
    dayKind: dayKindValidator,
    source: etaSourceValidator,
    horizon: v.string(),
    samples: v.number(),
    maeSeconds: v.number(),
    p80Seconds: v.number(),
    biasSeconds: v.number(),
  }).index("by_date", ["serviceDate"]),

  // one finished vehicle run (tripRuns.ts): when it passed each stop. A run
  // belongs to the service day it started in; `scheduledDeparture` is the
  // ctpcj.ro departure it was matched to, when it was seen leaving its first
  // stop
  tripRuns: defineTable({
    serviceDate: v.string(),
    dayKind: dayKindValidator,
    routeId: v.number(),
    shapeId: v.string(),
    tripId: v.string(),
    label: v.string(),
    startedAt: v.number(),
    scheduledDeparture: v.optional(v.number()),
    passes: v.array(passValidator),
  }).index("by_shape_date", ["shapeId", "serviceDate"]),

  // push-updated Live Activities (liveActivities.ts); deleted when they end.
  // A push is claimed with a lease before it's sent; an end is retried from
  // its first claim (`endingSince`) until a deadline, then deleted.
  liveActivities: defineTable(
    v.union(
      v.object({
        kind: v.literal("station"),
        ...liveActivityFields,
      }),
      v.object({
        kind: v.literal("bus"),
        vehicleId: v.string(),
        ...liveActivityFields,
      }),
    ),
  )
    .index("by_expires", ["expiresAt"])
    .index("by_token", ["pushToken"])
    .index("by_stop", ["stopId"]),

  // singleton: the APNs provider token (apns.ts), reused for ~50 minutes
  apnsTokens: defineTable({
    keyId: v.string(),
    jwt: v.string(),
    issuedAt: v.number(),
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

  // Tranzy requests per service day (tranzy/usage.ts) and how far the
  // always-on syncs were throttled to stay in budget
  tranzyUsage: defineTable({
    serviceDate: v.string(),
    requests: v.number(),
    throttle: v.optional(
      v.union(v.literal("full"), v.literal("slow"), v.literal("off")),
    ),
  }).index("by_date", ["serviceDate"]),

  // every RevenueCat webhook event once (plus/webhook.ts), for history and
  // the daily counts
  plusEvents: defineTable(plusEventFields)
    .index("by_event_id", ["eventId"])
    .index("by_user", ["appUserId"]),

  // Busu+ per RevenueCat app user id now: from webhooks, or a REST lookup
  // trusted for a few hours (plus/access.ts)
  plusCustomers: defineTable({
    appUserId: v.string(),
    ...customerFields,
    source: v.union(v.literal("webhook"), v.literal("lookup")),
    updatedAt: v.number(),
  })
    .index("by_user", ["appUserId"])
    .index("by_kind", ["kind"]),

  // webhook events per Cluj day and environment (plus/stats.ts)
  plusDaily: defineTable({
    date: v.string(),
    environment: environmentValidator,
    purchases: v.number(),
    renewals: v.number(),
    cancellations: v.number(),
    refunds: v.number(),
    billingIssues: v.number(),
    expirations: v.number(),
    productChanges: v.number(),
    transfers: v.number(),
    revenueUsd: v.number(),
  }).index("by_date_env", ["date", "environment"]),

  // landing page email waitlist (apps/landing); missing platform = "ios"
  waitlist: defineTable({
    email: v.string(),
    locale: v.string(), // "ro" | "en"
    platform: v.optional(v.union(v.literal("ios"), v.literal("android"))),
  }).index("by_email", ["email"]),
});
