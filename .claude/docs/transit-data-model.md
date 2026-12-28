# Transit data model (Tranzy / GTFS)

How the transit tables in `packages/backend/convex/schema.ts` relate, where the
data comes from, and the joins every feature is built on. Read this before
touching anything that reads or writes vehicles / routes / trips / shapes /
stops / stopTimes / schedules, or before designing a query the apps consume.
Timetables are not Tranzy data: see "Timetables (ctpcj.ro)" below.

The data is **GTFS-shaped**, synced from the [Tranzy API](https://api.tranzy.ai)
(`X-Agency-Id` scopes it to one operator — Cluj-Napoca / CTP). GTFS terms:
a **route** is a line (e.g. M43), a **trip** is one directional run of that line,
a **shape** is the trip's drawn path, **stops** are physical stations, and
**stopTimes** order stops along a trip.

## Entity relationships

```
                              ┌──────────────────┐
                              │     agencies     │   transit operators (6 rows;
                              │  agencyId  (PK)  │   Cluj data is one of them)
                              └─────────▲────────┘
                                        │ agencyId
                                        │ (routes.agencyId → agencies.agencyId)
                                        │
   ┌────────────────────┐    routeId   ┌┴─────────────────┐
   │      vehicles      │─────────────▶│      routes      │   169 lines
   │   (REALTIME, ~20s) │              │   routeId  (PK)  │
   │  routeId      (FK?)│              │   routeShortName │◀── map badge label
   │  tripId       (FK?)│              │   routeType      │    (NEVER vehicle.label)
   │  lat/lon, speed    │              │   routeColor     │
   └─────────┬──────────┘              └────────▲─────────┘
             │ tripId                           │ routeId
             │ (vehicles.tripId → trips.tripId) │ (trips.routeId → routes.routeId)
             │                                  │
             │                         ┌────────┴─────────┐  shapeId   ┌──────────────────┐
             └────────────────────────▶│      trips       │──────────▶│      shapes      │
                                       │   tripId   (PK)  │           │  shapeId         │
                                       │   routeId   (FK) │           │  shapePtSequence │◀─ polyline,
                                       │   shapeId   (FK) │           │  shapePtLat/Lon  │   ordered asc
                                       │   directionId    │           └──────────────────┘
                                       │   (0 outbound /  │
                                       │    1 inbound)    │
                                       └────────┬─────────┘
                                                │ tripId
                                                │ (stopTimes.tripId → trips.tripId)
                                                │
                                       ┌────────┴─────────┐  stopId    ┌──────────────────┐
                                       │    stopTimes     │──────────▶│      stops       │
                                       │   tripId    (FK) │           │  stopId    (PK)  │
                                       │   stopId    (FK) │           │  stopName        │
                                       │   stopSequence   │◀─ timeline │  stopLat/Lon     │
                                       │   arrivalTime    │   order    └──────────────────┘
                                       └──────────────────┘

   non-GTFS, app-local table (no FK into the graph above):
   ┌───────────────────────────────────────────────┐
   │   clientActivity (singleton)                  │
   │   lastSeenAt — heartbeat; gates realtime crons│
   └───────────────────────────────────────────────┘
```

## The canonical joins

| from → to | key | index used | gives you |
|---|---|---|---|
| `vehicles.routeId` → `routes.routeId` | routeId | whole `routes` table, mapped in memory | badge (`routeShortName`), color, type |
| `vehicles.tripId` → `trips.tripId` | tripId | whole `trips` table, mapped in memory (`network.ts`) | which directional run the bus is on |
| `trips.routeId` → `routes.routeId` | routeId | `trips.by_route` | the 2 trips (dir 0 / 1) of a line |
| `trips.shapeId` → `shapes.shapeId` | shapeId | `shapes.by_shape_sequence` | polyline (order by `shapePtSequence`) |
| `trips.tripId` → `stopTimes.tripId` | tripId | `stopTimes.by_trip_sequence` | stop order (by `stopSequence`) |
| `stopTimes.stopId` → `stops.stopId` | stopId | `stops.by_stop_id` | stop name + coordinates → timeline |

The backend does these joins server-side so the client renders ready-made data —
see `queries:liveVehicles` (enriched map subscription), `queries:liveFleet` (the
same rows as one array per field, a quarter of the size) and `queries:routeBundle`
(route + trips + active trip + shape + stops in one read). The apps ask it for
`encodedShapes` (one `polyline` string per shape, `convex/polyline.ts`) and, when
only drawing a line, `includeStops: false`. Without those it answers with the
full rows apps up to 1.4.0 decode.

## Tables

All transit tables are synced from Tranzy; never hand-edit. `_id` / `_creationTime`
are Convex system fields. GTFS ids (`routeId`, `stopId`, `tripId`, `shapeId`) are
the **business keys** used for joins — not the Convex `_id`.

- **agencies** — operators. `agencyId` (number|string), name, url, timezone, lang.
  No index. ~6 rows (Tranzy is multi-city; we filter by header).
- **routes** — the lines. `routeId` PK, `agencyId`, `routeShortName` (the badge,
  e.g. "M43"), `routeLongName`, `routeType`, `routeColor?`, `routeDesc?`.
  Indexes: `by_route_id`, `by_short_name`. 169 rows.
- **trips** — directional runs. `tripId` PK, `routeId`, `tripHeadsign`,
  `directionId` (0/1), `shapeId`, `blockId?`, `wheelchairAccessible?` **(number,
  GTFS 0/1/2)**, `bikesAllowed?`. Index: `by_route`.
  ~2 per route.
- **shapes** — polyline points. `shapeId`, `shapePtLat/Lon`, `shapePtSequence`,
  `shapeDistTraveled?`. Index: `by_shape_sequence`. ~110k rows /
  ~4.4 MB total — the heavy table; iOS caches each route’s shapes together in Caches.
- **stops** — stations. `stopId` PK, `stopName`, `stopLat/Lon`, `stopDesc?`,
  `locationType?` (0–4), `stopCode?`. Index: `by_stop_id`.
  ~913 rows. Both apps save the last good list (iOS a file in Caches, Android
  Room) and refresh it once a day, or sooner to find a station it lacks.
- **stopTimes** — stop ↔ trip ordering. `tripId`, `stopId`, `stopSequence`,
  `arrivalTime?` / `departureTime?` (`HH:MM:SS`), + GTFS extras. Indexes:
  `by_stop`, `by_trip_sequence`. ~4083 rows.
- **vehicles** — REALTIME positions, refreshed ~every 20s while clients are
  active. `vehicleId?`, `label?` (fleet number), `latitude?`, `longitude?`,
  `timestamp?`, `speed?`, `routeId?`, `tripId?`, `vehicleType?`,
  `bikeAccessible?` / `wheelchairAccessible?` **(string enums)**. No indexes:
  every reader takes the whole table. Mirrors the feed (one row per `label`;
  unlabeled vehicles are dropped). ~415 raw rows; ~210 with a route + coords, of
  which only those with a fix < 5 min old are displayed.

## Gotchas — read before building on this data

- **Badge = `routes.routeShortName`, never `vehicle.label`.** `label` is the
  fleet/inventory number ("851"); riders want the line number ("M23").
- **Every `vehicles` field is optional** — it's dirty realtime data. ~190 rows
  have `routeId == null` (parked / out of service); some `routeId`s (142, 143)
  don't exist in `routes`; ~22 have no coordinates. A displayable vehicle needs
  `routeId` present **and** resolvable in `routes` **and** coordinates present.
  `queries:liveVehicles` enforces all three so the client never sees junk.
- **The feed keeps reporting dead trackers.** Parked buses stay in Tranzy's
  vehicles response with their last fix, sometimes days old (on 2026-09-25 ~130
  of ~210 routed vehicles were > 5 min stale). `liveVehicles` and
  `stopArrivals` drop anything whose `timestamp` is older than 5 min
  (`isFresh` in `convex/vehicles.ts`); in-service buses report well under a
  minute apart.
- **Accessibility fields differ by table.** `vehicles.wheelchairAccessible` /
  `bikeAccessible` are **string enums** from Tranzy realtime
  (`WHEELCHAIR_ACCESSIBLE` | `WHEELCHAIR_INACCESSIBLE` | `UNKNOWN` | `NO_VALUE`;
  `BIKE_ACCESSIBLE` | `BIKE_INACCESSIBLE` | `UNKNOWN`). `trips.wheelchairAccessible`
  is a **GTFS number** (0/1/2). Don't compare either to `"1"`.
- **Cluj id conventions** (this agency only — don't assume across operators):
  `tripId` is `"{routeId}_{directionId}"` (e.g. `82_0`, `82_1`), and `shapeId`
  usually equals `tripId`. A changed route keeps its shape id, so a phone can't tell
  from the id: an opened line saves every direction's route and stops in one file
  (`LineCache`) and replaces them together each time it opens. A station's faint
  lines cache routes alone for 30 days and ask for points again if a later bundle
  names a missing shape.
- **`trip_id` is optional in Tranzy** — many vehicles have no `tripId`. Fall back
  to `directionId == 0` when resolving a route's "active" trip.
- **Tranzy's payloads drift**: new fields appear (`agency_fare_url`) and IDs
  flip between numbers and numeric strings (`agency_id: "2"`). Every fetcher
  maps rows through `mapFeed` and the field readers in `convex/tranzy/lib.ts`
  (`int`, `num`, `str`, `oneOf`, `…OrNull`), which keep only declared keys,
  coerce what's safe and fail the run with a `TranzyContractError` naming the
  field otherwise. Add new fields there if you want to persist them.
- **Realtime sync is heartbeat-gated.** `vehicles` (20s) and `trips` (5 min)
  crons only fetch while a client is active (`clientActivity.lastSeenAt`, set by
  `activity:heartbeat`); ~5 min after the last heartbeat their runs return
  `idle` without calling Tranzy. Schedule
  tables (`stops`/`stopTimes`/`agencies`) run on fixed hourly/daily clock slots
  and can be empty right after a fresh deploy until the first slot comes round —
  render an explicit empty state, not a spinner.
- **The Tranzy key is capped at 5000 requests/day and 5 requests/second**, which
  is what sets every interval in `crons.ts` — not what the UI could use.
  `vehicles` at 20s is 4320/day on its own, so it owns ~92% of the budget and
  nothing else is worth tuning. Static crons sit on distinct minutes so they
  never burst together, and `tranzyFetch` retries 429s with backoff.

## Sync layer

`convex/tranzy/*` holds one `fetch<Entity>` internal action per table (calls
`tranzyFetch` → Tranzy API → `mapFeed` → an `update<Entity>` mutation).
Every `update<Entity>` mutation **mirrors** the feed via `mirrorRows`
(`convex/sync.ts`): inserts new business keys, patches only rows whose fields
changed, and deletes rows whose key left the feed (plus duplicates). Static
tables and trips go through `mirrorSnapshot`, which holds the whole table when
a run would delete more than 20% of its rows, until the next run proposes the
identical change. Unchanged
rows are never written, so a sync tick where nothing moved doesn't re-run
subscribers. An empty feed is treated as an upstream glitch and changes
nothing. `stopTimes` is keyed by `(tripId, stopSequence)` across the full feed,
so shortened trips lose their tail. `shapes` syncs one whole shape per
mutation (`syncShape`) and lists stored shapes in `shapeCatalog`, so nothing
scans the ~120k-point table. A shape absent from the feed, or shrinking below
70% of its stored points, changes only when two consecutive runs agree.
Every job is a native cron in `crons.ts` (scheduled runs pass
`scheduled: true`, which gates the realtime jobs and Sentry check-ins), and
each run records its outcome in `syncHealth`. To seed a fresh deployment
manually: `bunx convex run tranzy/stops:fetchStops` (likewise `fetchStopTimes`,
`fetchAgencies`, `fetchRoutes`, `fetchTrips`, `fetchShapes`) — **data-mutating,
needs explicit user approval per CLAUDE.md.**

## Timetables (ctpcj.ro)

Tranzy has no Cluj schedule data. Timetables are scraped from the ctpcj.ro
CSVs by `ctp/schedules:fetchSchedules` (cron `sync-schedules`, hourly at :52,
`syncSchedules.ts`) and mirrored by `schedules:updateSchedules`.

- **schedules**: one row per line and service day. `routeShortName` (the join
  key to `routes`, equal to the CTP line code), `serviceDay` (`lv` Mon–Fri, `s`
  Saturday, `d` Sunday and public holidays, see `calendar.ts` `TIMETABLE_DAY`),
  `serviceStart` (valid from, `DD.MM.YYYY`), `inStopName` / `outStopName` and
  `inDepartures` / `outDepartures` (`HH:MM` lists from each terminal).
  Indexes: `by_short_name`, `by_short_name_service`, `by_service_day`.
- Rows are **oriented at ingest**: `in` is GTFS direction 0's terminal, matched
  against each trip's first stop (`schedules.ts`, `timetable.ts`).
- The lines fetched are the ones in `routes`; a timetable CTP stops serving is
  deleted, one whose fetch failed stays as stored. So does a weekday one that
  vanishes without "Nu circula" while the weekend stays. A changed timetable asks
  GitHub to rebuild the landing (`ctp/landingRebuild.ts`, prod only).
- A service day runs from 03:00 to 03:00 city time (`timetable.ts`).
- Readers: `queries:routeSchedule` (one line), `queries:daySchedules` (every
  line for one service day, the Schedules tab), `actions:getChangedSchedules`
  (what differs from a phone's saved copy, matched on `syncedAt`, so every
  content change must move it), `queries:stopTimetable` /
  `stopDayTimetable` (scheduled passes at a stop: terminal departures plus
  estimated travel time, `network.ts`).

## Other tables

Not transit data; listed so the schema has no surprises. Details are in the
comments in `schema.ts` and the file named.

- **shapeCatalog**: one row per stored shape, with a destructive change pending a second observation (`shapes.ts`).
- **clientActivity**: singleton heartbeat that gates the realtime syncs (`activity.ts`).
- **syncHealth**: latest outcome per sync job, incident state for alerts (`syncHealth.ts`).
- **tranzyUsage**: Tranzy requests per service day and the throttle level (`tranzy/usage.ts`).
- **segmentStats**: learned travel time between consecutive stops, per hour bucket (`etaLearning.ts`).
- **etaProgress**: per vehicle: last stop passed, the pending prediction, the run so far (`etaLearning.ts`).
- **etaErrors**: resolved predictions, predicted vs observed; raw rows go after 3 days here and stay in the history store (`etaAccuracy.ts`, `packages/history`).
- **etaAccuracyDaily**: prediction accuracy per service day, kept for months (`etaAccuracy.ts`).
- **tripRuns**: finished vehicle runs with each stop pass, matched to the scheduled departure; kept a week here, forever in the history store (`tripRuns.ts`, `packages/history`).
- **liveActivities**: push-updated iOS Live Activities, station or bus, leased per push (`liveActivities.ts`).
- **apnsTokens**: singleton APNs provider token, reused for ~50 minutes (`apns.ts`).
- **plusEvents**: every RevenueCat webhook event once (`plus/webhook.ts`).
- **plusCustomers**: Busu+ state per RevenueCat app user id (`plus/access.ts`).
- **plusDaily**: webhook counts per Cluj day and environment (`plus/stats.ts`).
- **waitlist**: the closed landing email waitlist; rows kept.
