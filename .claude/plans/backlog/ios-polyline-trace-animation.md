# Animate the route polyline drawing on (trace head→tail)

> **Status:** needs-shaping · **Updated:** 2026-06-13

## Goal

When a bus is tapped and its route line appears, animate the **active** line
"drawing on" from the route's start to its end, instead of snapping in fully.
The points are already ordered by `shapePtSequence`, so `prefix(n)` is exactly
the head of the route — the trace flows in travel order for free.

Polish on top of the shipped both-directions polyline
(`.claude/docs/shipped/ios-route-polyline.md` once shipped, else
`.claude/plans/active/ios-route-polyline.md`).

## Context

- `apps/ios/Sources/Views/TransitMapView.swift` — `updateOverlays` builds one
  `ColoredPolyline` per direction; `mapView(_:rendererFor:)` returns a plain
  `MKPolylineRenderer`. `ColoredPolyline: MKPolyline` carries `color` + `isActive`.
- `apps/ios/Sources/ViewModels/MapViewModel.swift` — publishes
  `routeShapes: [RouteShape]` (each `{ coordinates, isActive }`), already in
  sequence order.

## Approach

MapKit has **no** built-in stroke animation (`MKPolylineRenderer` has no
`strokeEnd`). Use a custom **`MKOverlayPathRenderer`** with a `progress` property,
driven by a **`CADisplayLink`**. It strokes only up to `progress`, pans/zooms
correctly (it's a real overlay), and stays smooth for 300+ points.

```swift
final class TracingPolylineRenderer: MKOverlayPathRenderer {
    var progress: CGFloat = 1
    private let pts: [MKMapPoint]

    init(polyline: ColoredPolyline) {
        let buf = polyline.points()
        pts = (0..<polyline.pointCount).map { buf[$0] }
        super.init(overlay: polyline)
        lineWidth = 5; lineCap = .round
        strokeColor = polyline.color
    }

    override func createPath() {
        let path = CGMutablePath()
        guard pts.count > 1 else { self.path = path; return }
        let upTo = max(1, Int(CGFloat(pts.count - 1) * progress))
        path.move(to: point(for: pts[0]))
        for i in 1...upTo { path.addLine(to: point(for: pts[i])) }
        self.path = path
    }
}
```

Coordinator drives `progress` 0→1 over ~0.8s via `CADisplayLink`, calling
`renderer.setNeedsDisplay()` each tick; invalidate on completion.

- **Animate only the active line**; draw the dimmed inactive one statically —
  animating both reads as busy.
- **Trigger on selection change, not every `updateUIView`** — otherwise it
  re-traces on each vehicle-position tick (~20s). Needs a "did the selected
  route actually change" guard in the coordinator.

## Alternatives considered

- **Grow overlay with `coordinates.prefix(n)` on a timer** — ~5 lines but
  re-adds an overlay every frame; stutters at 300+ pts. Rejected.
- **`CAShapeLayer` + `strokeEnd`** — smoothest stroke, but you must project map
  coords to screen and re-sync the path on every pan/zoom. Too much plumbing for
  a one-shot reveal. Rejected unless we want a fully static map during the trace.

## Edge cases / risks

- Cancel/reset cleanly on deselect and on route swap (invalidate the displaylink).
- Re-trace guard so live vehicle updates don't restart the animation.
- 300+ points per frame: `createPath` is O(n) each tick — fine, but profile if
  janky; could cache projected points and only re-project on region change.
- Optional polish: interpolate the final partial segment so the head glides
  instead of snapping point-to-point.

## Testing (manual)

Tap a bus → active line traces from start to end over ~0.8s; inactive line shows
statically; swapping routes restarts cleanly; no re-trace on vehicle ticks.
