# Loading & empty states, with illustrations

> **Status:** in-progress: StatusView, skeletons, night and offline states are implemented on `mihai/next-release-dev` (2026-10-28) with SF Symbol / Material placeholders; the Paper illustrations are not started (Paper Desktop needed a reload) · **Updated:** 2026-10-28

## Goal

Every screen that can be waiting for data, or have none, gets a designed state instead of a bare spinner or a stock `ContentUnavailableView`. Empty states carry a small, subtle illustration in the Busu style. Both apps, RO + EN.

## Inventory (2026-10-28)

**Loading — today:**

| Where | iOS | Android |
|---|---|---|
| Schedules tab, first load | `ContentUnavailableView("Loading lines…", systemImage: "clock")`, `SchedulesView.swift:37` | `schedules_loading` |
| Station arrivals sheet | bare `ProgressView()`, `StopArrivalsView.swift:47` | `StopArrivalsView.kt` spinner |
| Route stops rail | `ProgressView()`, `Components/StopsSection.swift:30` | `RouteSheet.kt` |
| Schedule row | `ProgressView()`, `ScheduleRouteRow.swift:227` | `ScheduleRouteRow.kt` |
| Map, cold start | nothing: an empty map until the first vehicles arrive | same |

**Empty — today:**

| State | iOS | Android |
|---|---|---|
| Search, no line | `ContentUnavailableView` + magnifier, `SearchView.swift:196` | `search_no_line` |
| Station, no buses coming | SF `bus` glyph, `StopArrivalsView.swift:52` | `sheet_no_buses` |
| Line, no departures / no service that day / none left today / no timetable today | text | `sheet_no_departures`, `sheet_no_service_on`, `schedules_no_more_today`, `schedules_no_timetable_today` |
| No favourites yet | section just hidden | same |
| Night: no buses running | empty map, no explanation | same |
| Offline / backend unreachable | **no state at all** | **no state at all** |

## Approach

**One shared component per app**: `StatusView(illustration:title:message:action:)` (SwiftUI) and its Compose twin. It replaces every `ContentUnavailableView` and custom empty `VStack`. That's one place to tune spacing, type and motion, and new states only need content (the composability rule).

**Loading:**

- Lists (arrivals, stops, schedules) get **skeleton rows**: `.redacted(reason: .placeholder)` with the real row layout on iOS, and a placeholder modifier on Android. The layout doesn't jump when data lands.
- Spinners only for actions that really are indeterminate.
- Map cold start: a small "Se încarcă autobuzele… / Loading buses…" glass pill at the top that fades out on the first vehicle tick. If the backend is unreachable it turns into the offline state.
- **No looping decorative motion** (design rule): the illustrations are static. Entrance reveal only (fade + slight rise). System progress indicators are fine.

**Empty states, each with one illustration:**

1. **Night — buses sleeping.** Map overlay pill + sheet: "Buses are asleep. First one leaves at 05:12." Uses the first departure from the timetable.
2. **Station, nothing coming.** An empty bench at a stop sign.
3. **Search, no line.** A magnifier over a route line.
4. **No favourites.** A star on a stop pole, plus a hint ("Tap ☆ next to the timetable").
5. **No timetable / no service today.** A calendar page with a bus.
6. **Offline.** A bus with an unplugged cable. Comes with a "Try again" action.

## Illustration pipeline

Generate in **Paper**. It can produce editable SVG directly, so there's no background removal or vectorizing step.

1. **Style frame first.** In a Paper artboard, generate a single illustration (night bus) with `quiver-arrow-telos` (SVG, 4 usage).
   - Prompt the style explicitly: flat, minimal line art, rounded stroke caps matching SF Rounded, 2–3 flat colours, no gradients, no glows, no text, lots of negative space.
   - Iterate until Mihai approves it.
2. **The rest of the set, style-locked.** Use `quiver-arrow-edit-telos` with the approved frame as `reference_nodes`, so all six read as one family. A first pass costs about 6 × 4 = 24 usage. Generation only runs once Mihai asks for it: it spends his Paper usage.
3. **Tone-on-tone "metal stamp" look (decided, Mihai 2026-10-28).** No accent colour. The illustration is the surface's own background colour, a touch **darker in light mode** and a touch **lighter in dark mode**, like a shape stamped into a sheet of metal.
   - So each illustration is a single-colour silhouette (template image / tinted vector).
   - The relief is a subtle deboss: a 0.5–1pt highlight on one edge and a shadow on the other, neutral and tiny. It is not a glow, so it stays within the design rules.
   - Light and dark work from a single asset, since the tint is computed from the background token.
4. **Optimise.** Run `svgo`, then strip ids and metadata. Target a few KB each.
5. **Ship:**
   - iOS: `Assets.xcassets` imagesets with *Preserve Vector Data* and template rendering.
   - Android: convert to `VectorDrawable` (Android Studio importer, or `vd-tool`). Very complex paths bloat a VectorDrawable, which is another reason to keep the art simple.
6. Keep the Paper file + the exported SVGs under `assets/illustrations/` as the source of truth.

## Steps (commit-sized)

1. Mock all states in Paper, using real app frames from `assets/app-store/raw` as backdrops. Mihai reviews.
2. Style frame → approved → generate the set → recolour → export (`assets/illustrations/`).
3. iOS: `StatusView` + skeleton rows; replace the inventory above. `mise run ios:build`.
4. Android: the same. `mise run android:build`.
5. Night + offline states. These need logic, not just UI:
   - night: "no vehicles and outside service hours" + first departure;
   - offline: Convex connection state / last successful tick older than N seconds.
6. Strings RO + EN. Re-render store shots only if an empty state shows up in them.

## Device review notes (Mihai, 2026-10-28)

- The states and the developer tools are approved. **Keep the dev tools** (Settings → Developer, debug builds only) as permanent review tooling.
- The skeletons weren't polished enough. Mihai named that and the Schedules page not scrolling; the rest came from the follow-up screenshot review: real labels and icons leaked through, blocks were heavy and identical, and the Schedules page didn't scroll. They're being redone as dedicated row layouts with one stamp-toned primitive, varied widths and enough rows to scroll.

- **Custom illustrations (2026-10-28):** the "signage pictogram" set (style B) is generated in Paper (page "Illustrations", artboard "Set · Signage (B)"), with sources in `assets/illustrations/`. They're wired into iOS as template vector assets. Settings → Developer → "SF Symbol illustrations" switches back to compare. Mihai decides on device; if the custom set loses, delete the `status-*` imagesets. Android keeps Material glyphs for now: either an alternative there or the same SVGs as VectorDrawables. The Paper credits are used up.

- **Decision (Mihai, 2026-10-28):** the signage set (B) ships. Soft (A, hand-built, `assets/illustrations/soft/build.py`) and SF Symbols stay switchable in Settings → Developer → Illustrations (debug only) for future art direction. Release builds contain both vector sets (a few KB) but no picker.

## Open questions

- Offline detection threshold: how stale before we say "offline" instead of "loading"?
- Effort: about 1 day of design + generation, then about 1.5 days per app. Risk low. **Fits a feature update. The night and offline states give the most value; the rest is polish.**
