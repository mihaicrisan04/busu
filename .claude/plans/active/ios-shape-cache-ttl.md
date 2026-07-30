# Local shape cache with staleness refresh (TTL)

> **Status:** in-progress — implemented on `mihai/shape-cache-ttl` (30-day TTL,
> `areShapesFresh` replaces `areShapesCached` end-to-end), PR open, awaiting
> device test · **Updated:** 2026-07-30

## Goal

Keep fetched route shapes cached locally in SwiftData so the polyline paints
instantly and we don't refetch ~hundreds of points every tap. Shapes change very
rarely, so cache aggressively but refetch when a cached shape is older than a
TTL. Answers: "would it be better/faster to cache all shapes locally with a
refreshedAt and refetch when enough time passes?" — **yes, and most of it already
exists.**

Depends on / pairs with `ios-route-polyline.md`. Both are shape work split out of
the active refactor.

## Context — what already exists

The refactor already caches shapes permanently in SwiftData:

- `LocalShape` — one row per `(shapeId, sequence)` point (lat/lon/distTraveled).
- `ShapeCacheMetadata` — `@Attribute(.unique) shapeId`, **`downloadedAt: Date`**,
  `pointCount: Int`. The timestamp we need is **already stored**.
- `SyncManager.cacheShape(_:points:)` — deletes old points for the shapeId,
  inserts the new ones, upserts metadata with `downloadedAt = .now`.
- `SyncManager.isShapeCached(_:)` — returns true if metadata exists, **regardless
  of age** ← the only gap.
- `SyncManager.getCachedShape(_:)` — fetches points sorted by sequence.

So caching-all-fetched-shapes is done. The missing piece is **using
`downloadedAt` to decide when a cached shape is stale and should be refetched.**

## Approach

Introduce a TTL and treat "cached" as "cached AND fresh":

- Add `shapeCacheTTL` (recommend **30 days** — shapes are GTFS-stable; revisit if
  the agency reshapes routes often).
- `isShapeFresh(_ shapeId:)` → metadata exists AND
  `now - downloadedAt < shapeCacheTTL`.
- In `MapViewModel.loadDetails`, the cache probe uses `isShapeFresh` instead of
  `isShapeCached`: stale or missing → fetch with `includeShapes: true` and
  re-cache (which refreshes `downloadedAt`); fresh → serve from cache, skip the
  payload.
- **Both directions** (`ios-route-polyline.md`) → a route caches **2** shapes,
  one per direction; the probe must find **both** fresh to skip the payload,
  otherwise fetch shapes and re-cache. Each shape's `downloadedAt` is independent.
- `cacheShape` already overwrites points + bumps `downloadedAt`, so a refresh is
  just "fetch with shape, then cacheShape" — no new write path.

Keep it client-only; no backend change. Shapes are immutable per `shapeId` on the
backend, so a refetch returns the same data unless the agency genuinely changed
the route — exactly when we want the refresh.

## Alternatives considered

- **No TTL (current permanent cache)** — risk: a reshaped route shows a stale
  polyline forever until app reinstall. TTL is cheap insurance.
- **Version/etag from backend** — backend doesn't expose shape versions; TTL is
  simpler and good enough given how rarely shapes change.
- **Refresh-on-launch sweep** — unnecessary; lazy per-tap refresh is enough and
  avoids a startup cost.

## Implementation steps (commit-sized)

1. `SyncManager`: add `shapeCacheTTL` + `isShapeFresh(_:)`; keep `isShapeCached`
   or replace its callers.
2. `TransitDataRepository`: expose `isShapeFresh` (mirror of `isShapeCached`).
3. `MapViewModel.loadDetails`: probe with `isShapeFresh`; stale → include shape +
   re-cache. (Small diff; the refetch-with-shape branch already exists.)
4. Manual verify.

## Risks / edge cases

- Clock skew / device time change → a shape could read stale early; harmless
  (one extra fetch).
- TTL too short → defeats the cache; 30 days is conservative.
- Cache growth: ~110k points / 4.4 MB for all shapes is the ceiling and it's
  fine; no eviction needed. Note it, don't build eviction yet.

## Testing plan (manual)

- Tap a route → cached. Re-tap → no refetch (fresh).
- Force-stale (temporarily set TTL to seconds, or backdate `downloadedAt`) →
  re-tap triggers a refetch and `downloadedAt` updates.
- Airplane mode with a fresh cached shape → polyline still draws from cache.
