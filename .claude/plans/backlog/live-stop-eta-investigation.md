# Live per-stop ETA — investigation note

> **Status:** needs-shaping (investigated 2026-07-30, parked by choice) · **Updated:** 2026-07-30

## Findings (2026-07-30)

- The public Tranzy opendata `stop_times` for Cluj carries **no times at all** —
  verified across all 4,105 rows in our synced table (arrivalTime /
  departureTime / timepoint all empty). It only orders stops along a trip.
- The physical station panels get their live minutes from **internal Wink/Tranzy
  endpoints**, not GTFS: `roclj.tranzy.wink.ro/stations/<id>` (per-station live
  arrival minutes) and `/api/realTime/all` (positions + time-left-to-next-stops),
  authenticated with a hardcoded JWT. Reverse-engineered by
  https://github.com/Liber-Darius/Live-Bus-CTPCJ — **unofficial, undocumented,
  ToS/stability risk**. Do not build product features on it without an explicit
  decision.
- Our sanctioned approximation stays `queries.ts stopArrivals`: vehicle position
  → along-route distance ÷ flat 18 km/h.

## If picked up later, options in order of preference

1. **Better own model** — learn per-segment travel times from our vehicle
   position history (we already sync positions continuously) instead of the
   flat 18 km/h. Legit, incremental, data we own.
2. **Ask Tranzy** for official access to the ETA endpoints.
3. **Use the wink endpoints** — only with the risk accepted explicitly.
