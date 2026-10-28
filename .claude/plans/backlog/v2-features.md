# v2 features — small improvements

> **Status:** in-progress: locate zoom, clustering, station markers, favourites star and language switch are implemented on `mihai/next-release-dev` (2026-10-28) and awaiting device testing · **Updated:** 2026-10-28

Small features and improvements for the updates after v1. Newest at the top. Bugs live in `ios-post-release-ui-bugs.md`. Pro features are in `monetization.md`. Loading/empty states are in `loading-empty-states.md`. Multi-city (parked) is in `multi-city.md`.

## Next-release triage (2026-10-28)

Mihai's 2026-10-28 list, investigated in code on both apps. Effort: XS < half a day, S about a day, M a few days.

| Item | Effort | Risk | Verdict |
|---|---|---|---|
| Zoom closer on the locate button | XS | low | next release |
| Bigger station markers | XS | low | next release |
| Clustering when zoomed in to street level | S | low–med | next release; ship it together with the locate zoom |
| Language switch in Settings | S (iOS XS) | low | next release |
| Move favourites inline next to the Timetable title | S | low | next release (placement decided) |
| Loading + empty states with illustrations | M | low | next release or the one after; see `loading-empty-states.md` |
| Widgets / Pro | L | med | the Pro update, see `monetization.md` |
| "What's new" screen + website changelog | M | low | someday (Mihai, 2026-10-28); see below |
| Multiple cities | XL | high | **parked, last in the backlog.** Only if Cluj gets traction and another city asks; see `multi-city.md` |

The five small ones fit in one update (about 3–4 days for both apps). Loading/empty states add about 4 days including the illustrations. The locate zoom and clustering items depend on each other: zooming the locate button in today lands inside the zoom band where buses still cluster (details below).

## "What's new" screen + changelog page (someday, Mihai 2026-10-28)

After an update, the first launch of the new version shows what changed, with a graphic or two. The same notes live on a public changelog page on the website.

- **One source for every surface.** Release notes are written once per version (RO + EN), for example as an Astro content collection at `apps/landing/src/content/changelog/<version>.md`. That one file feeds:
  - the website page `busu-cluj.app/changelog` (and `/en/changelog`);
  - the in-app sheet;
  - the App Store / Play "What's New" text and the TestFlight "What to Test".
  
  Today the notes are hand-copied between `release-x.y.md`, App Store Connect and Play, so a single source removes that.
- **In-app sheet:**
  - shown once, on the first launch after the version goes up (store the last seen version);
  - never on a fresh install, where onboarding covers it;
  - 3–5 items, each with a small stamp illustration or a cropped screenshot, and a "See all changes" link to the website page;
  - a "What's new" row in Settings reopens it.
- **Bundle vs fetch:** bundle the current version's notes into the build at build time (a script turns the markdown into JSON/strings), so the sheet works offline and matches the binary. The website keeps the full history.
- **Debug:** a Developer tools entry "Show What's new", same as the other states.
- **Both apps,** RO + EN, landing page included.
- Effort M (about 1 day for the website + content pipeline, ½–1 day per app), risk low. Best started at a release whose notes are worth showing, so the first sheet isn't an empty one.

## Vinerea Verde pill on the map (done on `mihai/next-release-dev`, 2026-10-28)

- On a Friday, the first time the map is visible that day, a pill shows "Vinerea Verde · Transportul public e gratuit azi".
  - Only during service hours, Cluj time, after the buses have loaded.
  - Same family as the live status pills.
- Closes with a tap, a swipe up or ✕, or after 5 s. The timer pauses while it's being touched.
- On both apps. Debug has Settings → Developer → "Show Vinerea Verde pill", plus a State gallery entry.
- Worth a line in What's New.

## Locate button zooms closer (2x)

Tapping the location button frames a 500 m square around the user. 2x closer means a 250 m span, which is one zoom level in.

- **iOS:** `TransitMapView.swift:148`, `locateSpanMeters = 500` → `250`.
- **Android:** `MapboxTransitMap.kt:99`, `LOCATE_SPAN_METERS = 500.0` → `250.0`. Update the fallback `DEFAULT_LOCATE_ZOOM = 15.4` (`:100`) to about `16.4` as well.
- Leave the once-per-launch auto-centre (0.02°, about 2.2 km) alone. It is an overview, not "where am I".
- At 250 m the station layer is visible (threshold 0.02° latitude span), which is what we want.
- **Coupling:** at 250 m the map is about 0.64 m per point, but nothing stops clustering until 0.3 m/pt. Buses at the user's own stop would show as a bubble right after they tap "locate". Ship this with the clustering change below.
- Effort XS, risk low. Decide the final number on a device, trying both 250 and 300 m.

## Clustering when zoomed in to street level

Both apps run the same custom engine: distance-based, 76 pt/dp screen radius, no MapKit or Mapbox clustering.

- iOS: `ViewModels/VehicleClusterEngine.swift`
- Android: `map/cluster/VehicleClusterEngine.kt`

Problems found:

1. **The solo cut-off is too deep.** `soloBelowMetersPerPoint = 0.3` is about zoom 17.4 in Cluj, roughly 120 m across the screen. Above that, a 76 pt radius still merges buses that are 30–90 m apart (zoom 15.4 → ~93 m, 16 → ~62 m, 17 → ~31 m). Two buses at the same stop or terminus become a bubble even at street level.
2. **Cluster tap needs several taps.** `zoomToFit` floors the fitted span at 0.3× the current span, so each tap zooms in by about 1.7 levels at most. A pile-up at a terminus takes 2–3 taps (iOS `TransitMapView.swift:409`, Android `MapboxTransitMap.kt:530`).
3. **Buses that really share a spot stay stacked.** Once clustering is off they overlap exactly and only the top one can be tapped.

Proposed fix:

- Raise the solo cut-off to about 1.0–1.5 m/pt (about zoom 15.5–16, the new locate level). Past it every bus is its own marker.
- Shrink the radius as you zoom in: 76 pt zoomed out, tapering to about 44 pt (about one dot width) at the cut-off. Buses that only nearly touch then stop merging early.
- Cluster tap: if the members' bounding box is under about 60 m, jump straight past the solo cut-off instead of the 0.3× floor.
- Co-located solos: past the cut-off, fan out markers whose screen centres are within half a dot of each other. Spread them in a small ring of about 18 pt and draw the real position on the centroid. This is the step with the most risk, because the markers must still glide on every tick (memory: map passive marker animation). It can come in a second pass.
- The engine is pure on both apps, so add unit cases (`BusuTests`, `android:test`): two buses 40 m apart at zoom 16 → two solos; 10 buses at a terminus at zoom 13 → one cluster.
- Effort S (S+ with the fan-out), risk low–medium (marker animation).

## Bigger station markers

Stations show below a 0.02° latitude span (about zoom 14.2). Both apps draw a 14 pt/dp rounded square with a 7 pt glyph and no zoom-based sizing.

- iOS: `StopAnnotationView` at `TransitMapView.swift:735`. `size = 14`, `cornerRadius = 4`, glyph `pointSize: 7`, inset 2.5. Selected uses ×1.6.
- Android: `map/MarkerBadges.kt:19-27`, `BADGE_DP = 14f`. Selected uses `SELECTED_STATION_SCALE = 1.6` (`RouteOverlay.kt:172`).
- Proposal: 14 → 18, corner 4 → 5, glyph 7 → 9. Drop the selected scale to about 1.4 so a selected stop doesn't get huge (≈25 pt). Larger badges also give a bigger tap target.
- iOS route-stop pins use the same `StopAnnotationView` (`StationAnnotationView` subclasses it), so they grow too. Decide whether that's wanted. If not, give the class a size parameter.
- Optional: on Android, use an `interpolate(zoom)` `iconSize` for a gentle grow from zoom 14 to 17. MapKit has no equivalent, so keep both apps on a fixed size for parity.
- Effort XS, risk low (watch for crowding on dense boulevards: both apps let stations collide away).

## Move favourites out of the main actions

Favouriting is a one-off per line. It doesn't need a spot in the row of most-used buttons.

- **Data (PostHog, since launch to 2026-10-28):** 29 `favorite_added` from 13 users against 386 `line_viewed` from 53 users. That's about 7.5% of line views, and most users never tap it.
- **Today the two apps already differ.** iOS has the star in the route sheet's bottom glass toolbar, next to swap direction / view on map (`RouteSheet.swift:252`). Android has it in the route sheet header (`feature/map/sheet/RouteSheet.kt:305`, wired in `ui/AppTabHost.kt:205`).
- **Decided (Mihai, 2026-10-28):** an inline star button, trailing, on the "Timetable" title row. It sits right of the title + "The next ⟨line⟩ leaves at:" lead-in, just above the Mon–Fri / Sat / Sun segmented switcher. The same spot on both apps.
  - iOS: `TimetableView.swift:33`. Make the title `VStack` an `HStack` with a trailing star button. Pass `isFavorite` / `onToggleFavorite` in from `RouteSheet`, and remove the star from `iconGroup` (`RouteSheet.swift:252`). Move `.sensoryFeedback(.selection, trigger: isFavorite)` along with it.
  - Android: `feature/map/sheet/TimetableView.kt:85` (`SectionTitle`). Remove the star from the header (`RouteSheet.kt:305`).
  - Style: a **rounded star** (soft points to match the rounded design system; SF Symbols' `star` is too sharp, so use a custom shape, the same geometry on both apps). Outline when off, yellow fill when on, at least a 44pt hit target, accessibility label "Add/Remove favourite". Explore a couple of variants (bare icon / soft circle chip / icon + "Favourite" capsule) and pick one on device.
- **Edge case (real, measured 2026-10-28 on dev):** 64 of 170 routes have no timetable at all: the TE school lines, the M7x/M8x metropolitan lines, and also 2, 49, 52, 30U, 8S. Another 36 lines have weekday-only (or Sat/Sun-only) timetables. `timetableSection` renders nothing when a line has no timetable (`RouteSheet.swift:502`), so the star would vanish. Keep the Timetable title row (and star) always rendered, and show a "no published timetable" state under it (live buses still work). Days without service already have their own message. Some of the missing lines (2, 49, 52) may just be scraper code mismatches; check separately.
- After the move the bottom toolbar holds swap direction, view on map and "Next bus".
- Reverse state: unfavourite stays in the same spot. The onboarding page "Schedules & favourites" (`OnboardingView.swift:283`) shows a starred row, which is still accurate.
- Store screenshots (`apps/store-shots`) show the star in the toolbar. Re-render on the next listing refresh.
- Effort S, risk low.

## Language switch in Settings

Today the app follows the system language. The only way to change it is the iOS Settings app, and users don't know about it. Add a "Language / Limbă" row in Settings on both apps.

- **iOS:** the Apple-native route. Keep `Localizable.xcstrings` as it is and add a row that opens `UIApplication.openSettingsURLString`. That page shows the per-app Language picker as soon as the app has more than one localization. A custom in-app picker (`AppleLanguages` + relaunch) is the fallback only if the system page proves too hidden. Effort XS.
- **Android:** per-app language via `locales_config.xml` (or AGP `androidResources.generateLocaleConfig = true`) + `android:localeConfig` in the manifest, so the app also appears in Android 13+ system settings.
  - Nothing exists yet. Only `values/` and `values-ro/` are in place.
  - `MainActivity` is a `ComponentActivity`, and AppCompat isn't a dependency (minSdk 26).
  - Choose between:
    - adding `androidx.appcompat` and moving to `AppCompatActivity`, so `AppCompatDelegate.setApplicationLocales` works on API 26–32;
    - using `LocaleManager` on 33+ only, and on older versions opening system settings or wrapping the context by hand.
  - AppCompat is the boring, well-trodden choice. Effort S.
- The website links (help/privacy/terms) already follow the app language, so they come along for free.
- Risk low.
