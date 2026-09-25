# Android: follow the iOS Flighty round

> **Status:** implemented, awaiting emulator check · **Updated:** 2026-09-25

## Goal

Android matched iOS at PR #30 (merge `345cbe3`). iOS has changed since then (`345cbe3..76ba943`, PR #33 `mihai/flighty-sheet-header`). The intent is in `.claude/plans/active/ios-flighty-ui-alignment.md`. This plan ports the product/UX intent to Android and keeps Android native. Material 3 is the idiom. Tonal surfaces replace glass, as already decided in `.claude/plans/review/android-parity-and-release.md`. No Liquid Glass, no SF look, no iOS detent mechanics.

All Android paths below are relative to `apps/android/app/src/main/`. Kotlin files live under `kotlin/com/mihaicrisan/busucluj/`, shortened here to `…/`.

## Already consistent (verified, no work)

- **`0c0c809` self-hosted Convex:** `ConvexService(deploymentUrl = BuildConfig.CONVEX_URL)` (`…/data/convex/ConvexService.kt:28`). The URLs are set per build type in `app/build.gradle.kts`: debug `https://api.dev.busu-cluj.app`, release `https://api.busu-cluj.app`. No `convex.cloud` URL is left anywhere in `apps/android`.
- **`8b4ee34` debug/release split:**
  - debug has `applicationIdSuffix = ".dev"`, `ENVIRONMENT` buildConfigField, and `src/debug/res/values/strings.xml` `app_name = Busu Dev`
  - `src/debug/res/values/colors.xml` overrides `ic_launcher_background` to `#0E7490`, and both the adaptive icon (`mipmap-anydpi-v26/ic_launcher.xml`) and the splash (`values/themes.xml`) read that colour
  - `mise run android:run` launches `com.mihaicrisan.busucluj.dev/…MainActivity`
  - the manifest has no hard-coded authorities or package names
  - The only gap is the iOS debug "Backend" row, covered in item 6.
- **In-place stop view:** Android already swaps stop arrivals in place under the same header, and back pops it (`RouteSheet.kt:168-171,193-229`). This is what iOS `ad3f06c` just adopted.
- **Tap-through fix `c8b708f`:** the bug doesn't exist on Android. `LazyColumn` clips to its bounds, and a `Box` overlay sibling with `pointerInput` wins hit-testing. Re-check it after item 5 moves the query bar over the list.

## Items, by priority

### 1. Stop clustering at street level — PORT

- **iOS (`4ea8511`, `Sources/ViewModels/VehicleClusterEngine.swift`):**
  - When the view is under `0.3` m of ground per screen point (about 100 m across the screen), clustering is skipped.
  - Every visible vehicle comes back as a solo marker, and the selected one is appended as before.
  - Clustering above that zoom is unchanged.
- **Android:** `…/map/cluster/VehicleClusterEngine.kt` always clusters. It is called from `…/map/MapboxTransitMap.kt:160-180` (`recluster`).
- **Implementation:**
  - `VehicleClusterEngine`:
    - Add the constructor param `soloBelowMetersPerUnit: Double = 0.3`.
    - Add `metersPerUnit: Double? = null` to `clusterItems`.
    - After building `points` (already culled to the viewport and without the selected vehicle), add: `if (metersPerUnit != null && metersPerUnit < soloBelowMetersPerUnit) return points.map { ClusterNode.Solo(it.first) } + listOfNotNull(selected?.let { ClusterNode.Solo(it) })`.
  - `recluster` in `MapboxTransitMap.kt`:
    - Compute metres per dp from the camera: `val cam = map.cameraState; val metersPerDp = 78271.517 * cos(Math.toRadians(cam.center.latitude())) / 2.0.pow(cam.zoom)`. Mapbox zoom uses 512-px tiles against logical px, the same convention as the existing comment at `:437`.
    - Pass that value to `clusterItems`. Screen units are already dp, so 1 unit is 1 pt.
    - The threshold works out to roughly zoom 17.45 over Cluj.
  - `src/test/.../map/cluster/VehicleClusterEngineTests.kt`, two new cases:
    - two items at the same coordinate with `metersPerUnit = 0.2` → 2 solos
    - the same items with `0.5` → 1 cluster

### 2. Locate button zooms to street level — ADAPT (retune)

- **iOS (`e4c6f31`, `Sources/Views/TransitMapView.swift`):**
  - Before entering follow or follow-with-heading, it sets a `500 m × 500 m` region on the current fix.
  - That shows about 500 m across a portrait phone.
- **Android:**
  - `CameraBridge.applyTracking` (`MapboxTransitMap.kt:486-501`) builds `FollowPuckViewportStateOptions` without `.zoom()`.
  - It therefore uses Mapbox's `DEFAULT_FOLLOW_PUCK_VIEWPORT_STATE_ZOOM = 16.35` (checked in the mapbox-maps-android source). That shows about 260 m across a 400dp phone, twice as close as iOS.
  - So Android already zooms on locate; only the level differs.
- **Implementation:**
  - In `followPuckOptions`, add `.zoom(locateZoom())`.
  - Compute it inside `CameraBridge` so the result matches iOS on any width: `log2(78271.517 * cos(lat) * logicalWidth() / LOCATE_SPAN_METERS)`.
    - `private const val LOCATE_SPAN_METERS = 500.0`
    - `lat` comes from `map?.cameraState?.center`, falling back to `ClujCenter.latitude`.
  - This gives about 15.4 on a 400dp phone.
  - Pitch stays 0 and the bearing handling doesn't change. Both follow transitions apply it, as on iOS.

### 3. Line sheet header: identity, a two-line route title, solid — ADAPT

- **iOS (`ad3f06c`):**
  - Files: `Views/Components/SheetHeader.swift`, `Views/RouteSheet.swift`.
  - Header layout: leading `LineNumber` (28) · title · trailing close X.
  - Title:
    - reads "**Origin** to **Destination**": endpoints semibold, "to" in regular weight
    - `title2` semibold, up to **2 lines**, `minimumScaleFactor 0.85`
    - comes from `directionEndpoints(dir)`, i.e. the first and last stop, falling back to the schedule's in/out names and then to the headsign
  - For a route view with two directions, the whole title is the direction menu: a small secondary `chevron.down`, and the menu tick in the line colour.
  - The live-bus ETA ("N min") that sat in the header is **gone**.
  - Star moved to the bottom bar (item 4).
  - The header is opaque, with a 1-physical-pixel hairline that fades in (0.15 s) once content has scrolled.
  - While a stop is open: back button · stop name (2 lines) · X.
- **Android:**
  - `RouteSheetHeader`/`DirectionTitle` (`…/feature/map/sheet/RouteSheet.kt:505-662`) are already a pinned row above the list, so the header is already opaque.
  - The title is still the old iOS one: arrow icon + headsign in the line colour, truncated to 16 characters (`HeadsignLimit`, `middleTruncated`), + chevron + ETA `sheet_min`.
  - The star is in the header, and there is no hairline.
- **Skip:** glass circle buttons. Keep M3 `IconButton` with `ic_sheet_close`, the standard M3 sheet/app-bar close. Back uses the platform arrow (see below), not the iOS chevron.
- **Implementation:**
  - **Title.** Replace `DirectionTitle` with a route title:
    - `buildAnnotatedString`: origin `SemiBold`, `" ${stringResource(R.string.sheet_route_to)} "` `Normal`, destination `SemiBold`
    - `MaterialTheme.typography.titleLarge` (22sp) in `onSurface`, **not** the line colour
    - `maxLines = 2`, `overflow = Ellipsis`, `Modifier.weight(1f)`, start-aligned instead of centred
    - When switchable, append `ic_sheet_chevron_down` at 14dp in `onSurfaceVariant`. Make the whole title `clickable` and open the existing `DropdownMenu`, whose selected row stays in the line colour.
    - Fall back to the headsign when there are no endpoints.
    - Get endpoints from `directionEndpoints(...)`. It is in `DirectionSection.kt:59` today; move it (plus `DirectionEndpoints`) into `SheetCommon.kt` when item 4 deletes that file.
  - **Deletions:**
    - `HeadsignLimit`, `middleTruncated` (`SheetCommon.kt:102`, if it has no other users), `etaToDestination`
    - the `etaMinutes` param, and `sheet_min` if it ends up unused after item 7
    - the `ic_sheet_arrow_forward` usage
  - **Header row padding:** `start = DS.Space.l, end = DS.Space.s, top = DS.Space.m, bottom = DS.Space.card`, with `LineNumber(size = 28.sp)` leading.
  - **Stop open:**
    - Leading becomes `IconButton` with the M3 back arrow. Add `ic_sheet_arrow_back` (Material Symbols `arrow_back`) and drop `ic_sheet_chevron_left` if unused.
    - Title is the stop name with the same `titleLarge`, `maxLines = 2`.
    - Content description `sheet_back_to_line`; update EN to "Back to the line", RO is already "Înapoi la linie".
  - **Hairline:**
    - Hoist a `scrolled: Boolean` out of `RouteContent` and `StopArrivalsView`. Use `derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0 }`, reported through an `onScrolledChange` callback so it survives the `Crossfade`.
    - Draw `HorizontalDivider(thickness = Dp.Hairline, color = MaterialTheme.colorScheme.outlineVariant)` under the header with `animateFloatAsState(if (scrolled) 1f else 0f, tween(150))` alpha.
    - A hairline, not an M3 tonal app-bar lift: the sheet surface is `Busu.colors.screen`, and a tonal change there would read as a second surface.
  - **Station sheet** (`StationSheet.kt`): use the same header composable with no leading slot, the station name at `titleLarge`, `maxLines = 2`, the X, and the same hairline. Extract `SheetHeader(leading, title, trailing, scrolled)` into `SheetCommon.kt` so both sheets share it, as iOS does.
  - **New string** `sheet_route_to`: EN "to", RO "spre".

### 4. Bottom action bar replaces the floating group and the header star — ADAPT

- **iOS (`ad3f06c`):**
  - The vertical `GlassGroup` is gone. In its place is a horizontal bottom bar that floats over the content at every detent, with 16pt side and bottom inset.
    - Left: one glass capsule of 44pt monochrome icon buttons, in this order and each only when it applies:
      - swap direction (`arrow.up.arrow.down`, route view with two directions)
      - view on map (`map.fill`, only when `source != .map`)
      - favourite (`star` / `star.fill`, **yellow** when on, always shown)
    - Right: when a timetable exists, one **solid line-colour capsule** "Next bus" with a clock icon, white `headline`, 44pt tall. It scrolls to the next departure, same behaviour as before.
  - The `floatingButtonLabels` setting is deleted.
  - The `DirectionSection` card (origin → destination strip + swap) is deleted, since the header carries direction now.
  - `StationPill` is deleted.
  - Content dissolves under the bar (`bottomFade`).
- **Android:**
  - `FloatingButtonGroup` sits bottom-end as a vertical tonal card, with optional labels (`RouteSheet.kt:231-340`).
  - The star is in the header, and `directionSection` is still in the list (`RouteSheet.kt:427-428,475`, `DirectionSection.kt`).
  - `design/StationPill.kt` is only referenced by its own preview, so it is dead.
- **Skip:**
  - glass capsule styling
  - the `bottomFade` mask: an iOS scroll-edge idiom, and M3 floating toolbars rely on elevation plus bottom content padding
- **Implementation:**
  - **Material 3 Expressive floating toolbar** (compose BOM `2026.06.00` has it):
    - `HorizontalFloatingToolbar(expanded = true, colors = FloatingToolbarDefaults.standardFloatingToolbarColors(), …)` holding `IconButton`s, under `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`.
    - Icons are `ic_sheet_swap_vertical`, `ic_sheet_map` and `ic_sheet_star`/`_filled`.
    - Tint is `onSurfaceVariant`; the favourite uses `Busu.colors.favorite` when on.
    - Content descriptions are the existing `sheet_swap_direction`, `sheet_view_on_map`, `sheet_add_favourite` / `sheet_remove_favourite`.
    - Fire a haptic `ContextClick` when favourite toggles.
  - **Primary action:** `ExtendedFloatingActionButton(text = sheet_next_bus, icon = ic_sheet_clock, containerColor = color (line colour), contentColor = Color.White)`. Use `height 48.dp` (the Android touch target, not 44) and `onClick = the existing onNextBus` (`day = ServiceDay.current(); nextBusRequest++`).
  - **Fallback:** if the expressive API is unavailable or unstable in the resolved material3, use a `Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 6.dp)` with a `Row` of `IconButton`s.
  - **Layout:**
    - `Row(Modifier.align(BottomCenter).fillMaxWidth().padding(horizontal = DS.Space.l).padding(bottom = DS.Space.l + navigationBars))`
    - toolbar, `Spacer(Modifier.weight(1f))`, primary
    - Show it only while `selectedStop == null` (keep the existing fade `AnimatedVisibility`).
    - The favourite shows even when no other icon applies.
  - **Header:** remove the star (`showFavorite` / `onToggleFavorite` params).
  - **List clearance:** in `sheetContentPadding()`, bottom = `DS.Space.l + 56.dp + DS.Space.s + navigationBars` for the route content, so the last row scrolls clear. `StopArrivalsView` keeps the plain padding because it has no bar.
  - **Delete:**
    - `FloatingButtonGroup`, `FloatingAction`, `floatingActions`
    - the `directionBlock` in `RouteContent`, plus `DirectionSection.kt` after moving `directionEndpoints` (item 3)
    - `design/StationPill.kt`
    - `floatingButtonLabels` in `UserSettings.kt`: key, flow and setter; the KDoc mentions it
    - the settings row (item 6)
    - strings `sheet_direction` (if unused after this), `sheet_map`, `settings_floating_labels*` in EN and RO
  - **Peek fit:** the peek anchor is 220dp (`AnchoredSheet.kt:78`). Header (about 64) + bar (48 + 16) must fit with the drag handle. Check on the emulator at peek. If it's tight, raise `peekHeight` to 240dp rather than shrinking the bar below 48dp.

### 5. Search: bigger bare keys, list fades into the pad, query floats — ADAPT

- **iOS (`4ea85a8`, `ae367f2`, `c8b708f`; `Views/DialPad.swift`, `Views/SearchView.swift`):**
  - Keys:
    - bare glyphs on the page, now **26pt in 52pt-tall cells** (was 22 / 46), 8pt gaps
    - a `systemFill` tile only while pressed, radius `DS.Radii.badge` (14)
    - function glyphs (hide chevron, backspace) in the secondary colour
  - The letter row (B M N P S) is **5 equal columns spanning the full grid width**; it used to be fixed 52pt keys, centred.
  - The `Divider` between the list and the query bar is gone. The query stays free text: 24pt semibold, placeholder "Type a line". It floats over the list's bottom edge in a 48pt bar with 8pt bottom inset.
  - Rows dissolve over 72pt and are fully gone from the bar's vertical middle down (tail = 48/2 + 8 = 32pt).
  - The list's bottom content padding is `tail + fade + 8`.
  - Hidden rows can't catch taps (`c8b708f`).
- **Android:**
  - `…/feature/search/DialPad.kt`: `KeyHeight 46.dp`, `22.sp`, `LetterKeyWidth 52.dp` centred, `.background(Busu.colors.screen)`.
  - The ripple is the Android press state already, clipped to `badge`, so it is equivalent to the iOS pressed tile.
  - `SearchScreen.kt:220-306`: `HorizontalDivider` + `QueryBar` + pad slot. The slot already clips and shrinks with the reveal, so the iOS "slides under the tab bar edge" behaviour is already there.
- **Skip:** a `systemFill` pressed tile. The M3 ripple already does the job and is the native press state.
- **Implementation:**
  - **`DialPad.kt`:**
    - `KeyHeight = 52.dp`, text `26.sp`
    - drop `LetterKeyWidth`; the letter row becomes a `DialRow` with `Modifier.weight(1f)` keys
    - remove the redundant `.background(Busu.colors.screen)`
    - icon keys get `tint = MaterialTheme.colorScheme.onSurfaceVariant`
    - update the KDoc
  - **`SearchScreen.kt`:**
    - Delete the `HorizontalDivider` (`:247`).
    - Put `QueryBar` inside the results `Box` with `Modifier.align(Alignment.BottomCenter)`. Give it a fixed `height(48.dp)`, `padding(bottom = DS.Space.s)`, horizontal padding unchanged, and no vertical `DS.Space.m`.
    - Add a `bottomFade` next to `topFade`, masking with `graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }` + `drawWithContent { drawContent(); drawRect(Brush.verticalGradient(...), blendMode = BlendMode.DstIn) }`. The mask is opaque down to `height - (72 + 32).dp`, fades to transparent over 72dp, and is transparent for the last 32dp. Use a real alpha mask, not a colour overlay, so it stays right in both themes.
    - Apply the fade to the `LazyColumn` only, not to the query bar.
    - `LazyColumn` bottom contentPadding = `32.dp + 72.dp + DS.Space.s`.
    - Keep the query bar's drag/tap `pointerInput`. Because it overlays the list, it wins hit-testing over the faded rows beneath it, which is the Android equivalent of `c8b708f`. Verify by tapping the bar area while rows are behind it.

### 6. Settings: Flighty structure, Android-native shell — ADAPT

- **iOS (`001f23f`, `11cbfca`; `Views/SettingsView.swift`, new `Views/Settings/NotificationSettingsView.swift`):**
  - Large title that collapses. Monochrome glyphs (no coloured icons). Plain rows on the page with hairlines, no card fill. Section order and content:
    - **Map:** "Detailed bus markers" switch + subtitle (unchanged).
    - **Appearance:** one "Theme" row with a menu picker (System/Light/Dark). The footer and "Floating button labels" are gone.
    - **Notifications:** a "Vinerea Verde" row that pushes a sub-page.
    - **Support:**
      - "Help" (opens `https://busu-cluj.app/help`)
      - "Send feedback" (mailto, subject "Busu Cluj feedback", body `\n\nApp version: X`)
      - "Report a bug" and the row subtitles are gone
    - **About:** Version · Privacy Policy · Terms of Service. The section footer is "Live data from Tranzy · CTP Cluj-Napoca". The icon/name/© footer is gone.
    - **Debug** (DEBUG builds only): Backend host, Filled line badge (A/B), Simulate Friday departure, Replay onboarding.
    - A closing line, "See you at the stop.", centred in the footnote style.
  - The sub-page has:
    - a "Free rides every Friday" headline and body text
    - a card with a green leaf, "Friday reminder" semibold, the delivery subtitle and a switch
    - a green privacy note about Always location
- **Android:** `…/feature/settings/SettingsScreen.kt` is still the old iOS layout:
  - a custom `TitleBar` (back arrow + `headlineSmall`)
  - coloured icons
  - carded sections
  - a segmented appearance picker
  - the floating-labels row
  - Report a bug / Get help
  - an icon + © footer
  - It is pushed full-screen from `ui/BusuApp.kt:47-55`. That is already the right Android shell: back arrow, not X, so keep it.
- **Skip:**
  - the iOS close X / sheet presentation
  - Filled line badge A/B: an iOS-only experiment awaiting a verdict
  - Simulate Friday departure: Android has no leave-home path (`notifications/NotificationService.kt:17`)
  - the green privacy note: it is about Always location, which Android doesn't use
  - **`11cbfca` copy change:** it names iOS Always-location access. Android only delivers at 7:30, so keep Android's truthful `settings_vinerea_verde_footer` ("Delivered every Friday at 7:30 in the morning." / "Trimis în fiecare vineri la 7:30 dimineața.").
- **Implementation (M3 idioms):**
  - **Shell:**
    - `Scaffold` + `LargeTopAppBar(title = settings_title, navigationIcon = back IconButton)` with `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()` and `Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)`. This is the Android form of the collapsing large title.
    - Container colours = `Busu.colors.screen`.
  - **Rows:**
    - M3 `ListItem` with `colors = ListItemDefaults.colors(containerColor = Color.Transparent)`, straight on the screen with no card.
    - `leadingContent` icon 24dp, tint `onSurfaceVariant` (monochrome). Drop the `Green/Red/Blue/Gray/Teal/Purple` constants.
    - `HorizontalDivider(color = outlineVariant)` between rows, inset to start at the text (`start = 56.dp`).
  - **Section headers:** Android Settings style, `titleSmall` in `MaterialTheme.colorScheme.primary`, padding `start 16, top 24, bottom 8`. Existing strings.
  - **Theme row:**
    - Headline "Theme" (new `settings_theme`: EN "Theme", RO "Temă"); supporting text = the current value (existing `settings_appearance_*`).
    - Tap → `DropdownMenu` of the three options, the selected one with a check.
    - Delete `AppearancePicker`, `settings_appearance`, `settings_appearance_footer`.
  - **Vinerea Verde row:** `ic` leaf + "Vinerea Verde" (new `settings_vinerea_verde_row`, `translatable="false"`) + trailing `SettingsIcons.ChevronRight` → sub-page.
  - **Sub-page:**
    - Private `enum SettingsPage { Root, VinereaVerde }` state in `SettingsScreen`, `AnimatedContent` horizontal slide, `BackHandler` pops to Root.
    - Small `TopAppBar(title = "Vinerea Verde", back)`.
    - Headline "Free rides every Friday" / "Transport gratuit în fiecare vineri" (`headlineSmall`, Bold).
    - Body "Buses, trams and trolleybuses in Cluj are free on Fridays. Turn on the reminder and I'll nudge you before you head out." / "Autobuzele, tramvaiele și troleibuzele din Cluj sunt gratuite vinerea. Activează reminderul și te anunț eu înainte să pleci." in `bodyMedium`, `onSurfaceVariant`.
    - Then a card (`Busu.colors.cardInterior`, `RoundedCornerShape(DS.Radii.card)`, padding `DS.Space.card`) holding:
      - a leaf icon in green `0xFF34C759`
      - "Friday reminder" / "Reminder de vineri" SemiBold
      - subtitle = the existing `settings_vinerea_verde_footer`
      - a `Switch` in the mode purple (the existing `onVinereaVerdeChange` permission flow moves here unchanged)
    - Horizontal padding `DS.Space.l`.
  - **Support:**
    - "Help" / "Ajutor" + open-in-new.
    - "Send feedback" / "Trimite feedback" + open-in-new → `ACTION_SENDTO` with subject "Busu Cluj feedback" and the existing body format.
    - Rename `reportBug()` → `sendFeedback()`. Delete `settings_report_bug*` except the email/body strings, and delete `settings_get_help_subtitle`.
  - **About:** Version, Privacy Policy, Terms of Service, then `settings_footer_source` as a `bodySmall` `onSurfaceVariant` footer under the section. Delete the `Footer()` composable, `settings_footer_name`, `settings_footer_credit`.
  - **Signature:** "See you at the stop." / "Ne vedem în stație." as a centred `bodySmall` `onSurfaceVariant` line with `DS.Space.l` vertical padding.
  - **Debug section** (`if (BuildConfig.DEBUG)`), small but useful after `8b4ee34`:
    - "Backend" row with supporting text `Uri.parse(BuildConfig.CONVEX_URL).host`
    - "Replay onboarding" → `settings.setOnboarded(false)` + `onClose()`
    - Strings `translatable="false"`.
  - Delete `settings_done` if unused.

### 7. Short duration voice: `4m`, `1h 05m` — PORT

- **iOS (`ad3f06c`, `Extensions/Int+ShortMinutes.swift`):**
  - `now` for ≤0, `"%dm"` under 60, `"%dh %02dm"` otherwise; RO uses the same format.
  - Used in stop arrivals (the ETA) and in the stops rail's live ETAs (`StopsView.swift:85`).
  - The schedules countdown is unchanged.
- **Android:** `sheet_min` "%1$d min" in `StopsTimeline.kt:119`; `ArrivalEta` in `StopArrivalsView.kt:185-214` shows a number + a "min" unit.
- **Implementation:**
  - **Helper.** Add `@Composable internal fun shortMinutes(minutes: Int): String` in `SheetCommon.kt`:
    - `sheet_now` for ≤0
    - `sheet_minutes_short` "%1$dm" under 60
    - otherwise `sheet_hours_minutes_short` "%1$dh %2$02dm"
    - Add both strings to EN and RO, with the same values.
  - **`StopsTimeline.kt:119`:** `shortMinutes(eta)`.
  - **`ArrivalEta`:** a single `Text(shortMinutes(minutes))`, Nunito ExtraBold, `20.sp` (iOS `title3.heavy`), line colour. Keep `RollingNumber` only if it can wrap the whole string; otherwise use an `AnimatedContent` fade on the value.
  - **Cleanup:** delete `sheet_min_unit`, and `sheet_min` once item 3 lands. Keep the accessibility plurals.

### 8. Arrival rows: plain rows with hairlines — PORT

- **iOS (`ad3f06c`, `StopArrivalsView.swift`):**
  - No card per arrival. Each row has a full-width hairline bottom border and 14pt vertical padding.
  - Content: `LineNumber` 26 in a 52pt column · headsign `headline` (1 line) over "N stops away" `subheadline` secondary · ETA.
  - The list has no inter-row spacing and ends with "Arrival times are estimates".
- **Android:** `ArrivalRow` (`StopArrivalsView.kt:123-183`) is a bordered card, and the `LazyColumn` has `spacedBy(DS.Space.m)`.
- **Implementation:**
  - Remove the background, border and clip shape from `ArrivalRow`. Keep `clickable` (full-width ripple) and use `padding(vertical = DS.Space.card)`.
  - Add `HorizontalDivider(thickness = Dp.Hairline, color = outlineVariant)` after each row.
  - Drop `spacedBy`.
  - Subtitle style: `bodyMedium` `onSurfaceVariant` (was `labelSmall`).
  - This also matches M3 list idiom.

## Skipped outright

- Liquid Glass anywhere: `glassCircleButton`, `GlassRow`, `HeaderGlassButton`, the map settings button restyle in `MapScreen.swift`. Android keeps tonal/M3 surfaces.
- `bottomFade` on the line sheet and stop view: iOS scroll-edge idiom. The search list fade (item 5) is kept, because a fading edge is also a native Android list idiom.
- Filled line badge A/B toggle: iOS experiment pending a verdict. Port the winner once Mihai picks.
- iOS 26 `Button(role: .close)`, sheet detent tweaks, `presentationDragIndicator`.
- Per-configuration iOS app icons (`be9a830`): Android already has its own dev icon colour.

## Implementation order (commit-sized)

1. `map: stop clustering buses at street level` (item 1 + tests)
2. `map: locate zooms to ~500 m like ios` (item 2)
3. `sheet: short minute voice and plain arrival rows` (items 7, 8)
4. `sheet: pinned route title header, hairline on scroll` (item 3, incl. station sheet)
5. `sheet: bottom toolbar, drop direction card and floating labels` (item 4)
6. `search: bigger bare keys, list fades under the query` (item 5)
7. `settings: m3 large-title list with vinerea verde sub-page` (item 6)

Each step ends with `mise run android:build` and `mise run android:test`, plus an emulator check (`mise run android:emulator` + `android:run`) in light and dark mode, in EN and RO.

## Risks / open questions

- **Expressive API opt-in:** `HorizontalFloatingToolbar` is `@ExperimentalMaterial3ExpressiveApi`. If it's missing in the resolved material3, use the `Surface` fallback (item 4).
- **Hoisting `scrolled` out of `Crossfade`:** both the route content and the stop view must report it. Reset it to false on direction or stop switch.
- **Peek height:** header + bar at 220dp (item 4). Adjust to 240 only if it clips.
- **Feedback recipient:** iOS mails `crisanmihai2004@gmail.com` (`AppLinks.supportEmail`); Android uses `support@busu-cluj.app`. Keep Android's unless Mihai says otherwise.
- **`metersPerDp` formula:** it assumes Mapbox's 512-tile logical-pixel zoom convention, the same one `MapRegion.cameraOptions` relies on. Sanity-check by logging it at a known zoom.

## Testing

- **Unit:** `VehicleClusterEngineTests` for the solo threshold. Run the existing `MapRegionTests` and `RouteMatchingTests` unchanged.
- **Emulator:**
  - zoom into a stop with 2+ buses → separate markers at street level, bubbles further out
  - tap locate → about 500 m across
  - scroll the line sheet → hairline appears
  - check long Cluj names wrap to 2 lines
  - the direction dropdown switches
  - the bottom bar is visible at every anchor
  - "Next bus" centres today's next departure
  - the favourite toggles and turns yellow
  - the map icon only shows from Schedules/Search
  - open a stop → back arrow, bar hidden, rows with hairlines, `4m` ETAs
  - search → query floats over fading rows, tapping the bar area never opens a row, 5 letter keys span the width
  - settings → large title collapses, Theme dropdown, Vinerea Verde sub-page and system back, "Backend" in debug shows `api.dev.busu-cluj.app`

## Progress log

2026-09-25 — all 8 items implemented in the working tree (not committed). `mise run android:build` and `mise run android:test` pass (VehicleClusterEngineTests 19/19, including the two new threshold cases). The emulator pass is **not done**: the app crashes at launch until the Mapbox token lands in `local.properties`.

- [x] **1 clustering:** `soloBelowMetersPerUnit` / `metersPerUnit` in the engine, and `CameraState.metersPerDp()` feeds `recluster`. Tests: `streetLevelKeepsEveryItemSolo` (the selected item is still appended) and `aboveStreetLevelStillClusters`.
- [x] **2 locate zoom:** `CameraBridge.followPuckOptions` sets `.zoom(locateZoom())` for a 500 m span. Width 0 falls back to 15.4.
- [x] **3 header:**
  - `SheetHeader`, `SheetTitle` and `ReportScrolled` live in `SheetCommon.kt`, shared with `StationSheet`.
  - The title is "**Origin** to **Destination**" at `titleLarge`, 2 lines, and the whole title is the direction menu.
  - Back uses the new `ic_sheet_arrow_back`, and the hairline fades in over 150 ms.
  - Deleted: `HeadsignLimit`, `middleTruncated`, `etaToDestination`, `sheet_min`, `sheet_direction`, and the drawables `ic_sheet_arrow_forward`, `ic_sheet_chevron_left` and `ic_sheet_arrow_down`.
- [x] **4 action bar:**
  - **Deviation:** the resolved material3 is **1.4.0**, which has no public `HorizontalFloatingToolbar` (only the tokens), so this uses the planned `Surface(CircleShape, shadowElevation 6dp)` fallback.
  - The toolbar colour is `colorScheme.surface` (= `cardInterior`), not `surfaceContainerHigh`. The Busu scheme doesn't override the container roles, so that one would be the stock M3 lavender.
  - Next bus is an `ExtendedFloatingActionButton`, 48dp, `CircleShape`, in the line colour.
  - Deleted: `DirectionSection.kt`, `StationPill.kt`, the `floatingButtonLabels` pref, and the strings `sheet_map` and `sheet_scroll_to_next_departure` (the FAB text is its label).
  - Peek is still 220dp. Without an emulator, worst case (3-button nav + 2-line title) is ~214dp of chrome. Check on device and bump to 240 if it clips.
- [x] **5 search:**
  - Keys are 52dp / 26sp, the letter row is 5 weighted keys, there's no key background, and function glyphs use `onSurfaceVariant`.
  - The query bar overlays the list at 48dp. Its 8dp bottom inset stays inside the hit area, so faded rows can't catch taps.
  - `bottomFade()` is a `DstIn` alpha mask. The divider is gone.
- [x] **6 settings:**
  - The page is now `Scaffold` + `LargeTopAppBar` (exitUntilCollapsed) with plain `ListItem` rows, monochrome icons and Android-style section captions.
  - Theme is a `DropdownMenu` with a check mark.
  - Vinerea Verde has its own sub-page (`AnimatedContent` + `BackHandler`).
  - Support has Help and Send feedback (`support@busu-cluj.app`, subject "Busu Cluj feedback").
  - About ends with the source footnote, and a signature line closes the page.
  - A debug section shows the Backend host and has Replay onboarding.
  - The switches use the M3 default colours (primary = trolleybus purple).
  - Deleted: the coloured icon constants, `AppearancePicker`, `Footer`, the Bug/Capsule icons, and unused strings in EN and RO. The email and subject strings are now `translatable="false"`.
- [x] **7 short minutes:** `shortMinutes()` in `SheetCommon.kt` is used by the stops rail and `ArrivalEta` (`RollingText`, Nunito ExtraBold 20sp). `sheet_min_unit` is deleted.
- [x] **8 arrival rows:** plain full-width rows (14dp vertical padding), hairline dividers, a `bodyMedium` subtitle, and no `spacedBy`.
- Noticed, not touched: `sheet_service_day` was already unused before this work.


2026-09-25 — fixes after the first emulator screenshot pass (`.screenshots/android-parity/after/`). Build and tests pass again; not yet re-screenshotted.

- **Next bus contrast:** the container is still the line colour. `readableOn()` picks whichever of white or ink `#1B1030` contrasts more, by WCAG luminance. Dark purples get ink (≥7:1). Light tram/trolleybus get white (≥6.6:1). Light bus `#9173D6` gets ink (~4.8:1, where white would only reach ~3.7:1).
- **Bar covering content:**
  - The action bar now sits on a sheet-coloured strip with a 16dp fade on top. It owns its touches like a bottom app bar, so rows faded under it can't be opened by accident.
  - The list's bottom padding matches the strip.
  - The sheet no longer adds the navigation-bar inset. The tab bar under it already owns that inset, so it was counted twice (~24dp lost at peek).
  - Peek stays at 220dp.
- **Dark toolbar:** uses `surfaceVariant` plus a 1dp `outline` border in dark mode; still white with a shadow in light mode.
- **Header hairline:**
  - It now uses `outline`. `outlineVariant` is `cardBorder`, which is invisible in both themes.
  - It hides while the sticky Hour/Minutes legend is pinned, because the legend is already the divider (`ReportScrolled(dividerKey = TimetableLegendKey)`).
  - The arrival-row dividers also use `outline`.
- **Title chevron:** now inline after the last word (`InlineTextContent`, 20sp), and part of the title's click target.
- **Theme menu:** the current value is now a trailing value on the row, and the `DropdownMenu` drops from that value.
- **Vinerea Verde sub-page:** the reminder is now a plain `SwitchRow`, the same as the main list. The card and the green tint are gone.
- **Collapsed settings bar:** `scrolledContainerColor = colorScheme.surface`, so it lifts onto the card surface once content scrolls under it.
- **Clusters at locate zoom (real bug):**
  - Reclustering only ran on `mapIdleEvents`. While following the puck the map keeps repainting and may never go idle, so the solo markers from the previous street-level zoom stayed on screen after zooming out to 500 m.
  - Fix: settle (180ms debounce) on `merge(mapIdleEvents, cameraChangedEvents)`.
  - Clustering at the ~500 m locate framing (~1.2 m/dp) is intended. It only turns off below 0.3 m/dp (~100 m across), the same as iOS.

2026-09-25 — second re-shoot fixes. Build and tests pass; not yet re-screenshotted.

- **Route sheet peek is now 300dp** (`RouteSheetPeekHeight`). The station sheet keeps 220dp.
  - Measured from `05-line-sheet-expanded.png` (Pixel 8, 411dp wide): the bottom of the ticket tiles sits ~211dp below the top of the sheet with a two-line title.
  - The bar strip is 16 (fade) + 48 + 16 = 80dp, so 300dp leaves ~9dp between the tiles and the start of the fade.
- **Map framing:** peek coverage is no longer a hard-coded 0.25. It is `RouteSheetPeekHeight / measured map height` (MapScreen reports its height through `mapHeightChanged`), with a 0.4 fallback before the first layout. Half and Full stay at 0.5.
- **System bar icons:** they now follow the resolved theme, including the in-app override. `BusuApp` re-applies `enableEdgeToEdge(SystemBarStyle.auto(transparent, transparent) { darkTheme })` whenever the theme changes.
- **Settings status bar tint:** no code change. The `LargeTopAppBar` already draws behind the status bar (its default window insets), and both 12-settings-scrolled shots show the tint covering it. The dark-mode problem was only the dark icons, fixed above.
