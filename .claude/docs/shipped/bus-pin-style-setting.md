# Bus pin style setting (+ stop icon swap)

> **Status:** shipped (verified on simulator) · **Updated:** 2026-06-14

## Decisions (resolved)

- **Stop/station icon:** `door.garage.open` (tried signpost + a custom SVG; the
  garage-door glyph read best at the tiny pin size — final).
- **Trolleybus glyph:** `bus.fill` (colour-only distinction).
- **Settings copy:** "Detailed bus markers" toggle (default).
- **Branch:** continue on `develop`.
- **Also shipped alongside:** News tab hidden until that feature is built.

## Goal

Add the app's **first real user setting**: a toggle for the bus marker style on the
map.

- **Default (off):** the current pin — a circle with just the line number.
- **On:** a rounded-rectangle pin showing a **mode icon** (tram / trolleybus / bus)
  **+ the line number** beside it.

Keep it **purely local and in-memory** for now (no persistence — resets each
launch). Architect it so pin styles are **easily interchangeable** (add/replace a
style later with minimal churn). Because the detailed bus pin uses the bus glyph,
the **stop/station pins must switch off `bus.fill`** to a stop-like icon (finish
line / bus-stop sign).

Ticket: BUS-? (create in Linear). Work off `develop` (current working branch).

## Context (files)

- **Settings UI:** `apps/ios/Sources/Views/SettingsView.swift` — already has a
  disabled "Map" section with placeholder toggles ("Show vehicle numbers", "Show
  stops on map"). The appearance picker shows the live-control pattern
  (`@AppStorage`). The new toggle goes here, **enabled**.
- **App / env objects:** `apps/ios/Sources/BusuApp.swift` injects `repository` +
  `favorites` as `@StateObject` → `.environmentObject`. Add an `AppSettings` the
  same way so both `MapScreen` (map) and `SettingsView` (toggle) share it.
- **Map plumbing:** `apps/ios/Sources/Views/MapScreen.swift` builds `TransitMapView`
  (a `UIViewRepresentable`). `apps/ios/Sources/Views/TransitMapView.swift` holds the
  annotation views.
- **Bus pin:** `VehicleAnnotationView` (TransitMapView.swift ~785) — circle
  (`circleView` + `innerView` + `labelView`), `DotStyle.background` fill, route-
  colour number, `applyLitRim`, `configure(vehicle:)`, `setSelected(_:routeColor:)`.
  Cluster bubbles (`createBubble`) stay circular — **out of scope**.
- **Stop pin:** `StopAnnotationView` (~700) — the rounded-rect chip we just built,
  currently shows `bus.fill` (shared by route-stop pins **and** the station layer
  via `StationAnnotationView`). This is the icon to change.
- **Type → colour:** `Color.forRouteType` / `UIColor.forRouteType` in
  `Extensions/TransitPalette.swift` (0 tram, 11 trolleybus, 3/default bus). The
  type → **icon** mapping is new and lives beside it.
- **Type label:** `RouteSelection.typeLabel` (Tram / Trolleybus / Bus) — reuse the
  same wording for the accessibility label.

## Approach

### The interchange seam: a `VehiclePinStyle` enum + a settings store

```swift
enum VehiclePinStyle: String, CaseIterable, Identifiable {
    case minimal   // circle + number (default)
    case detailed  // rounded rect + mode icon + number
    var id: String { rawValue }
    var label: String { self == .minimal ? "Number only" : "Icon + number" }
}

@MainActor
final class AppSettings: ObservableObject {
    @Published var vehiclePinStyle: VehiclePinStyle = .minimal
}
```

`AppSettings` is the single source of truth, injected at `BusuApp`
(`@StateObject` → `.environmentObject`). In-memory only — no `@AppStorage`, no
SwiftData. (When we want persistence later, swap the `@Published` for
`@AppStorage`-backed storage or a backend pref; nothing else changes.)

The **enum is the interchange point**: adding a style = one enum case + one layout
branch in the pin view + (free) it appears anywhere that iterates `allCases`.

### Why one annotation view, style-driven (not two subclasses)

`viewFor` and the cluster `apply()` diffing are tightly coupled to
`VehicleAnnotationView` (casts for `configure`, `setSelected`, appear animations).
Keeping **one** `VehicleAnnotationView` that renders either layout from a `style`
keeps that machinery untouched — a style change just **reconfigures existing
views** (no annotation wipe, no reuse-id juggling). It's the lowest-risk design and
still fully interchangeable via the enum.

*(Alternative considered: a `VehicleMarkerView` protocol with one subclass per
style, chosen by reuse-id in `viewFor`. More extensible for radically different
marker shapes, but it forces generalising the cluster/animation code. Overkill for
two close variants — revisit only if a future style can't fit the one-view model.)*

### Bus pin — detailed layout

A horizontal rounded-rect badge that hugs its content:
`[ mode icon ][ line number ]`, e.g. `🚆 25`.

- Background `DotStyle.background` (white / dark-grey), content in
  `UIColor.forRouteType` (the purple shade), `applyLitRim` + soft shadow — same
  visual language as the circle, so selection/colour code is reused.
- Height ~30; width sized to content; `cornerRadius` ~8 (continuous) — clearly a
  rounded rect, not a pill, not a circle.
- `centerOffset = (0, -height/2)` so the badge's bottom sits on the coordinate
  (matches the circle's anchor).
- **Selected:** background → route colour, icon+number → white, scale ~1.15,
  `zPriority = .max` (mirrors the circle's selected state).

### Mode → icon mapping (new helper, beside `forRouteType`)

```swift
extension UIImage {
    static func forRouteType(_ type: Int) -> UIImage? {
        let name = switch type {
            case 0: "tram.fill"        // tram
            case 11: "bus.fill"        // trolleybus — no trolley glyph in SF Symbols
            default: "bus.fill"        // bus
        }
        return UIImage(systemName: name)
    }
}
```

**Known limitation:** SF Symbols has no trolleybus glyph, so trolleybus reuses
`bus.fill`; the purple shade still distinguishes it. Flag in review if we'd rather
use a different glyph (e.g. `cablecar.fill`).

### Stop / station icon swap

`StopAnnotationView` (route stops + stations) drops `bus.fill`. Candidates:

- `signpost.right.fill` — reads as a bus-stop sign (recommended for "stop").
- `flag.checkered` — literal finish line, as the user suggested.
- `smallcircle.filled.circle.fill` — neutral target dot.

**Recommend `signpost.right.fill`**; confirm in review (the icon is one constant).
Could later distinguish route stops vs the generic station layer with different
glyphs, but keep them identical for now.

### Settings UI

In `SettingsView`'s Map section, add an **enabled** control above the existing
disabled placeholders. The user asked for a toggle:

```swift
Toggle("Detailed bus markers", isOn: $settings.detailedPins)  // bound to the enum
```

`detailedPins` is a computed `Bool` bridge over the enum
(`get: style == .detailed`, `set: style = $0 ? .detailed : .minimal`) so the UI is
a simple toggle while the model stays the extensible enum. Add a footer line
("Show the vehicle type and number on each bus.").

## Step-by-step (commit-sized)

1. **Settings store + enum** — `VehiclePinStyle` + `AppSettings`; inject in
   `BusuApp`; add the enabled toggle to `SettingsView` (`@EnvironmentObject`).
   Build. (Visible toggle, no map effect yet.)
2. **Detailed bus pin** — `UIImage.forRouteType` helper; extend
   `VehicleAnnotationView` with a `style` and a detailed layout; `configure(vehicle:
   style:)`; thread `settings.vehiclePinStyle` MapScreen → TransitMapView →
   coordinator → `viewFor`/configure; reconfigure existing pins on style change.
   Build + verify both styles + selection in each.
3. **Stop icon swap** — change `StopAnnotationView`'s glyph off `bus.fill`. Build.
4. **Verify** — toggle flips live; light/dark; selected state in both styles;
   number legibility / badge width for 3-char lines (e.g. "102", "24B"); cluster
   bubbles unaffected; stop icon legible at 14pt.

## Edge cases / risks

- **Live style switch must refresh on-screen pins** — the coordinator stores the
  style; on change, reconfigure every current vehicle view (and set it in
  `viewFor` for ones added later). No annotation wipe needed.
- **Badge width** — must fit 3-char short names ("102", "24B"); size to content,
  don't clip.
- **Trolleybus icon** — reuses `bus.fill` (no SF glyph); colour disambiguates.
- **Clusters unchanged** — only solo pins switch; cluster bubbles stay circular
  (a cluster can't show icon+number per member).
- **No persistence** — resets to `.minimal` each launch (intended now; note for the
  future-persistence follow-up).
- **Stop icon at 14pt** — keep it simple/legible; `flag.checkered` may be busy that
  small — part of why `signpost.right.fill` is recommended.

## Testing

- Simulator: Settings → toggle on → bus pins become icon+number rounded rects
  immediately; off → back to circles. Tram vs bus shows the right glyph; trolley
  uses the bus glyph (expected). Select a bus in each style → colour + scale.
  Dark mode. Stops show the new (non-bus) icon. Cluster bubbles unchanged.
- No backend changes; nothing to deploy.

## Open questions

1. **Stop icon:** `signpost.right.fill` (recommended) vs `flag.checkered` (your
   "finish line") vs something else?
2. **Trolleybus glyph:** keep `bus.fill` (colour-only distinction) or try an
   alternative?
3. **Settings copy:** toggle title "Detailed bus markers" ok? Footer wording?
4. **Branch/PR:** continue on `develop`, or a `mihai/bus-…` feature branch + PR?

## Links

`.claude/docs/design-system.md`, `.claude/docs/shipped/stop-arrivals.md` (the stop
pins + lit-rim chip this builds on), [[design-rounded-font]],
[[design-inspiration-transit]].
