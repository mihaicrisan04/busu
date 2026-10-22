# Vehicle clustering — refinement & refactor

> **Status:** shipped · **Updated:** 2026-06-13 · **Branch:** `mihai/bus-vehicle-clustering-refactor` (PR pending)

## Goal

Make the map's vehicle clustering robust, smooth, and predictable — the way large
map/transit apps do it. Today clustering leans entirely on MapKit's *automatic*
`clusteringIdentifier` machinery, which was designed for **static** POIs, while we
feed it ~240 vehicles whose coordinates change on every live tick. That impedance
mismatch is the root of the bugginess: an intermittent crash, jumpy/stale cluster
bubbles, an arbitrary cluster-tap target, and a per-vehicle hack to switch
clustering off during route selection.

Ticket: TBD (`BUS-` to be assigned). Follow-up to the route-selection refactor
(PR #3, `.claude/docs/shipped/ios-route-selection-refactor.md`).

## Context — current implementation

All clustering lives in `apps/ios/Sources/Views/TransitMapView.swift`, a
`UIViewRepresentable` wrapping `MKMapView`. Data flow:

- `TransitDataRepository.startVehicleSubscription` (`Services/TransitDataRepository.swift:46`)
  pushes a fresh `[Vehicle]` whenever the Convex `liveVehicles` subscription emits
  (≈ every 20s, sometimes faster). ~240 in-service vehicles citywide.
- `MapViewModel.vehicles` (`ViewModels/MapViewModel.swift:79`) returns all vehicles,
  or — when a route is selected — only that route's vehicles.
- `ContentView` (`ContentView.swift:13`) feeds them into `TransitMapView`.

How clustering works today:

- `VehicleAnnotationView` sets `clusteringIdentifier = "vehicle-cluster"`
  (`TransitMapView.swift:321`, `:353`) so **MapKit auto-clusters** all vehicle dots
  that visually collide. MapKit emits `MKClusterAnnotation`s; we render them with a
  custom `ClusterAnnotationView` (`:389`) that draws 2-up / 3-up / grid+"+N" bubble
  layouts.
- `Coordinator.updateAnnotations` (`:66`) diffs incoming vehicles against
  `currentAnnotations`, then does removes + adds synchronously and **defers
  coordinate mutations one runloop turn** (`DispatchQueue.main.async`, `:101`) — a
  band-aid for the KVO crash below.
- Route selection turns clustering **off** by giving every vehicle a unique
  `clusteringIdentifier = "solo-\(vehicle.id)"` (`:353`, gated by `routeSelected`,
  `:74`) so the selected route's dots never merge.
- Cluster tap selects `cluster.memberAnnotations.first` — an arbitrary vehicle
  (`:225`).

### What's actually buggy (observed + latent)

1. **Intermittent crash (the big one).** `Collection <NSConcreteHashTable> was
   mutated while being enumerated` inside `MKAnnotationManager` — MapKit's cluster
   recompute (triggered by add/remove/coordinate-change) races with our KVO
   coordinate writes. Documented in the route-selection refactor plan; the
   two-phase deferral (`:98–125`) *shrinks* the window but the plan itself flags it
   as "Apple's bug, may still reproduce." **Moving vehicles + automatic clustering
   is the fundamental cause** — MapKit re-clusters on coordinate change, and we
   change coordinates constantly.
2. **Stale cluster bubbles.** The update pass refreshes `VehicleAnnotationView`
   labels in place (`:115`) but **never refreshes `ClusterAnnotationView`s** — a
   cluster's member badges / "+N" only re-render when MapKit happens to recreate
   the `MKClusterAnnotation`. Counts and route numbers can lag reality.
3. **Cluster tap is arbitrary.** Tapping a 12-vehicle cluster selects whichever
   vehicle is `memberAnnotations.first` (`:225`) — effectively random. Expected
   behavior in every major map app: tapping a cluster **zooms in to expand it**.
4. **Selection-mode hack.** Disabling clustering by minting a unique
   `clusteringIdentifier` per vehicle (`:353`) is a workaround layered on a
   workaround. The documented way to disable clustering is `clusteringIdentifier =
   nil`; the per-vehicle string defends against an earlier nil-related crash that
   was really the KVO race. When a route bunches up at a terminus, its dots overlap
   as a messy pile because clustering is fully off.
5. **Cluster layout caps at 3 badges.** `configureGrid` always draws
   `prefix(3)` + "+N" (`:481`), so a 4-vehicle cluster shows 3 dots + "+1" instead
   of a clean 2×2 — inconsistent with the 2-up/3-up cases that show everyone.
6. **Recompute is data-driven, not camera-driven.** Every subscription tick walks
   ~240 annotations and can retrigger clustering, even when the user hasn't touched
   the map. Big apps recompute clusters on **camera idle**, and only *move* markers
   on data ticks.
7. **No viewport culling.** All vehicles are added to the map regardless of whether
   they're on screen; off-screen vehicles still participate in diffing and
   clustering.
8. **Minor SwiftUI smells.** `shouldCenter` is reset via `DispatchQueue.main.async`
   inside `updateUIView` (`:39`); `regionDidChangeAnimated` writes `parent.region`
   on every frame of every pan (`:248`).

## How large apps do this

Researched patterns from production map/transit apps and the platform libraries:

- **Apple (MapKit, WWDC17 "What's New in MapKit").** `clusteringIdentifier`
  auto-clustering is explicitly framed for **points of interest that don't move**.
  Recompute is tied to zoom. Apple's own Transit/Maps render *moving* content
  (live transit vehicles) as a separate animated layer, not via POI clustering.
- **Google Maps / Android Maps Utils `ClusterManager`.** The canonical reference
  implementation: a pluggable **algorithm** (`NonHierarchicalDistanceBasedAlgorithm`
  — a screen-space grid/quadtree that groups markers within ~N dp of each other) is
  kept **separate** from a **renderer**. Clustering recomputes on **camera idle**
  (debounced), not on every data change. Marker moves animate independently of
  re-clustering.
- **Transit-first apps (Citymapper, Transit, Moovit).** At low zoom they show
  **route lines and stops**, not a swarm of individual vehicle pins; individual
  vehicles fade in only when you zoom in. Live vehicles animate smoothly along
  their line. They rarely cluster moving vehicles at all — clustering is reserved
  for *stops* (static).
- **Ride-hail (Uber/Lyft).** Cap visible density, cull to viewport + margin,
  animate existing markers between ticks, and interpolate position so updates look
  continuous rather than teleporting.

**The four principles every one of these shares:**

1. **Clustering is a pure function of (positions snapshot, zoom level)** — a model
   step, isolated and testable — separate from rendering.
2. **Recompute on camera idle (debounced/throttled), not on every data tick.**
   Position updates *move* markers; they don't re-cluster.
3. **Viewport culling** — only render what's on screen (+ a margin).
4. **Cluster tap zooms to fit its members** (de-clusters); it never silently picks
   one.

The current code violates 1, 2, 3, and 4 — which is exactly why it's fragile.

## Approach

**Take ownership of clustering instead of relying on MapKit's automatic mode.**
Stop setting `clusteringIdentifier`; compute clusters ourselves from the live
vehicle snapshot + current zoom, on a throttled/idle cadence, and render plain
annotations we fully control. Because *we* decide when annotations are added,
removed, and moved, the KVO recompute race disappears at the source — there's no
MapKit-managed cluster table being mutated mid-enumeration.

This is the Google-Maps-Utils architecture adapted to MapKit, and it directly
fixes bugs 1–7.

### Target architecture

```
MapViewModel  ──vehicles──▶  VehicleClusterEngine  ──[ClusterItem]──▶  TransitMapView
                             (pure model)                              (renderer only)
```

- **`VehicleClusterEngine`** (new, pure Swift, no MapKit-view deps — unit-testable):
  - Input: `[Vehicle]` and the current `MKMapRect`/zoom (screen-space cell size).
  - Output: `[ClusterItem]` where `ClusterItem` is either `.vehicle(Vehicle)` or
    `.cluster(id, coordinate, members: [Vehicle])`.
  - Algorithm: **screen-space grid** (~44pt cells, tuned). Project each vehicle to a
    grid cell at the current zoom; cells with one vehicle stay solo, cells with ≥2
    become a cluster at the members' centroid. Grid keying gives stable cluster
    identity across ticks (same cell → same cluster id), so clusters don't flicker.
    A grid is O(n), trivially fast for 240 points, and matches Google's default
    distance algorithm closely enough without a quadtree.
  - The engine **always clusters its input set** — there's no on/off flag. Route
    selection just feeds it a smaller set (that route's vehicles), so terminus
    pile-ups still cluster. The per-vehicle `"solo-\(id)"` identifier hack is gone.
- **`TransitMapView` becomes a renderer.** It holds plain `VehicleAnnotation` and a
  new `VehicleClusterAnnotation` (our own, not `MKClusterAnnotation`). It diffs the
  engine's `[ClusterItem]` against what's on the map and applies the **minimal**
  set of add / remove / move-with-animation operations — all on the main thread,
  all under our control. No `clusteringIdentifier` anywhere.
- **Recompute cadence:** run the engine on (a) route-selection change, (b) camera
  idle (`regionDidChangeAnimated`), and (c) a coalesced timer when zoomed out so
  live movement still regroups occasionally — throttled to ≤ once/second. While
  zoomed out, per-vehicle motion is sub-pixel, so a frozen grouping between
  recomputes is invisible; while zoomed in there are few/no clusters and vehicles
  animate individually.
- **Viewport culling:** the engine only emits items within the visible rect + a
  margin (e.g. 1.5×). Off-screen vehicles aren't rendered.

### Behavior changes (the "how it should be")

- **Cluster tap → zoom to fit members** via `setRegion`/`showAnnotations` on the
  members' bounding rect, instead of selecting an arbitrary vehicle. A single-member
  result (already de-clustered) still taps through to selection.
- **Cluster bubbles refresh in place** every recompute (fixes stale counts).
- **Clean cluster layouts:** show all members up to 4 (2×2), then "+N"; keep the
  2-up/3-up arrangements. Optionally collapse same-route members ("3× M43") since
  for transit the route matters more than vehicle identity — open question.
- **Selection mode** just narrows the engine's input to the selected route's
  vehicles; clustering stays on, so a terminus pile-up of the same route collapses
  into one bubble instead of an overlapping pile. No identifier juggling.
- **Smooth motion:** existing markers animate to new coordinates on each tick
  (keep the current `UIView.animate` slide); only genuinely new/removed vehicles
  add/remove.

### Why not the alternatives

- **Keep MapKit auto-clustering, just harden it more** (extend the two-phase
  deferral, throttle ticks). Lower effort, but leaves the root cause — MapKit
  re-clustering moving annotations — in place. The crash stays "Apple's bug we hope
  doesn't fire." Rejected as the target; **kept as a fallback** if the custom
  engine slips (see risks).
- **Migrate to SwiftUI `Map` (iOS 17+).** SwiftUI `Map` has *no* first-class custom
  clustering; we'd implement viewport clustering in the view model anyway and lose
  the mature `MKMapView` annotation reuse/animation we already have. Rejected.
- **Server-side / tile-based clustering.** Overkill for ~240 vehicles in one city;
  adds backend latency to a purely visual concern. Rejected.

## Implementation steps (commit-sized)

1. **`VehicleClusterEngine` + unit tests (pure, no UI).** New file
   `apps/ios/Sources/ViewModels/VehicleClusterEngine.swift` (or `Map/`). Define
   `ClusterItem`, the grid algorithm, viewport culling, and stable cell-based ids.
   Add tests: density → expected cluster counts, solo at high zoom, stable ids
   across ticks, culling. Build + test.
2. **Render from `[ClusterItem]`.** Rework `TransitMapView.Coordinator` to consume
   engine output: introduce `VehicleClusterAnnotation`, drop `clusteringIdentifier`
   from `VehicleAnnotationView`, replace `MKClusterAnnotation` handling with our own
   in `viewFor`. Diff/apply minimal add/remove/move. Remove the per-vehicle
   `"solo-\(id)"` hack and the two-phase `DispatchQueue` deferral (no longer needed
   — we own recompute timing). Build.
3. **Recompute cadence + culling wiring.** Drive the engine from camera idle, the
   coalesced timer, and selection change; thread the visible `MKMapRect` + a
   zoom-derived cell size in. Throttle to ≤1/s. Clean up the `shouldCenter` /
   `regionDidChangeAnimated` smells while here. Build.
4. **Cluster tap = zoom to members.** Implement bounding-rect zoom on cluster tap;
   keep single-vehicle tap-through. Build.
5. **Cluster view polish.** 2×2 for 4 members, "+N" beyond; refresh in place;
   (optional) same-route collapse if we adopt it. Reuse the existing `DotStyle`
   theming. Build.
6. **End-to-end verification + screenshots** (testing plan below). Soak test for
   the crash. Update this plan + open the PR.

## Progress (2026-06-13)

Steps 2–5 implemented on `mihai/bus-vehicle-clustering-refactor`; builds + runs.
`VehicleClusterEngine.swift` (pure grid + culling + stable cell ids) +
`TransitMapView` reworked as renderer. Step 1 (unit tests) deferred — no test
target in `project.yml` yet; add once the UX direction is confirmed.

**Engine is distance-based, not a grid.** Switched `VehicleClusterEngine` from a
screen-space grid to the canonical distance-based algorithm (greedy: walk
vehicles in id order, each untaken one seeds a cluster and absorbs others within
`clusterRadius` screen points). A grid only guarantees one item per *cell* — items
in adjacent cells can sit ~0pt apart, so bubbles overlapped when zoomed out. The
distance algorithm guarantees seeds end up >radius apart → real on-screen spacing.
Radius is screen-space (÷ zoomScale), default 76pt — the knob to tune. Cluster id =
`c-<lowest member id>` (unique per cluster, stable across ticks while membership
holds); a membership change to the lowest-id member re-keys the cluster (a quick
re-pop in place — acceptable, rare).

**Enhancement beyond original spec — animated cluster transitions.** The plan
said new/removed vehicles just add/remove; in testing that read as clusters
"popping" in/out. Now the renderer animates the full transition: a dot that
merges slides into its cluster's centroid + fades out; a dot that splits off
just **fades in where it lands** (sliding it out from the old centroid flung it
across the screen on a big zoom-in, since the zoom magnifies the spawn offset —
user feedback); cluster bubbles pop in / shrink out. Driven by a `renderedCentroidByVehicle` map (where each vehicle currently
shows — its dot or its cluster centroid). Non-obvious requirements that bit:
(1) all map mutation + `UIView.animate` must run off `updateUIView`'s view-update
pass (via `DispatchQueue.main.async`) or coordinate/view changes apply instantly
with no animation — this is also why the plain per-tick slide must be deferred;
(2) `addAnnotations` is done in that deferred block too, so viewFor's appear
animations animate; (3) the cluster pop scales the bubble's inner content view,
NOT the whole `MKAnnotationView` — the view's `centerOffset` makes a whole-view
scale grow from an off-center point (looked like it came "from below"). See
[[map-passive-marker-animation]].

## Risks / edge cases

- **Custom clustering is more code than the built-in.** Mitigated by keeping the
  engine small/pure and well-tested; the renderer shrinks because it no longer
  fights MapKit's automatic mode. Fallback: if it slips, ship the incremental
  hardening (throttle ticks + keep two-phase) as a stopgap.
- **Cluster identity flicker.** Grid-cell keying must be stable; verify clusters
  don't split/merge jitterily when a vehicle straddles a cell boundary — add
  hysteresis or snap to centroid if needed.
- **Zoom-level → cell-size mapping** needs tuning against the real Cluj fleet so
  city zoom clusters sensibly and street zoom shows individuals. Tune on device.
- **Selection-mode cluster contents** — since selection now clusters, a terminus
  bubble will hold several same-route vehicles; the bubble design must read well
  when all members share a route number (ties into open question on collapse).
- **Animation vs recompute interaction** — a marker that becomes a cluster member
  mid-animation; ensure add/remove during the move animation doesn't strand a view.
- **VoiceOver** — currently annotations have no accessibility; add labels for
  vehicles ("Bus M43") and clusters ("12 vehicles") as part of the renderer.

## Decisions & open questions

- **Scope** — RESOLVED (2026-06-13): full custom `VehicleClusterEngine`, fixing the
  root cause rather than hardening MapKit's auto-clustering.
- **Selection-mode clustering** — RESOLVED (2026-06-13): clustering stays on while a
  route is selected (input is just narrowed to that route), so terminus pile-ups
  collapse cleanly.

Still open:

1. **Same-route collapse in cluster bubbles** ("3× M43" instead of three M43 dots).
   Now more relevant since selection-mode clusters are mostly same-route.
   Recommendation: collapse identical route numbers with a count badge; decide the
   exact bubble design during step 5. Lean yes.
2. **Transit-first low zoom?** Big transit apps hide individual vehicles entirely at
   city zoom and show only route lines/stops. Out of scope here (no all-routes
   overlay yet), but flagged as the longer-term direction.

## Testing plan

- **Unit:** `VehicleClusterEngine` tests (densities, zoom thresholds, stable ids,
  culling) — `mise run ios:test` (or the project's test lane).
- **Build per chunk:** `mise run ios:build`; `mise run ios:format` before commits.
- **Simulator (`mise run ios:run`, see `ios-dev-loop`):**
  - cold open at city zoom → vehicles cluster cleanly; counts correct.
  - **soak ≥10 min** with live ticks while panning/zooming over the dense center →
    **no crash** (the primary acceptance criterion), no stale counts, no flicker.
  - pinch from city → street zoom → clusters smoothly resolve into individual
    animated dots and back.
  - tap a cluster → map zooms to fit its members (de-clusters), no arbitrary
    selection.
  - select a route → only its vehicles, as individual dots, animating; clear →
    full clustered map restores.
  - dark mode + appearance toggle → bubbles restyle (DotStyle).
- **Screenshots** for the PR via `ios-dev-loop`.
```
