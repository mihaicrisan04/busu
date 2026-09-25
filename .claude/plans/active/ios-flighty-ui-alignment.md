# iOS UI alignment with Flighty

> **Status:** in-progress (P0 header) · **Updated:** 2026-09-25

## Goal

Make the Busu iOS UI look and behave as close to Flighty (flight tracker, ADA 2023 Interaction winner, current v4.11.1) as possible. The trigger is the route sheet header: today content shows through it while scrolling, and Mihai wants it solid like Flighty's flight sheet. Beyond that fix, this plan lists every place where Flighty's patterns map onto Busu, in priority order, so the work can be picked up in any session.

Research was done 2026-09-25 by three agents (Flighty design language, a Flighty screen-by-screen teardown, and a Busu UI inventory). The findings are condensed below. Reference screenshots are in `flighty-ui-refs/` next to this file.

## Flighty design brief (what we're copying)

Sources are listed at the bottom. Hex values were sampled from compressed App Store JPEGs, so they are approximate.

- **Philosophy.** "Boringly obvious". Airport departure boards are the model: one line per item, the conclusion first and the evidence after. Every status is a plain sentence with the key number coloured, e.g. "Gate Departure in **1h 42m**". Data sits on calm, opaque surfaces.
- **Glass vs solid (iOS 26+).** Glass is only for *controls floating over the map*: tab bar, detached search button, bottom action toolbar, close button, map buttons, speed/altitude pill. Everything carrying data is **opaque**: the sheet background, the header, status banners, gate badges and cards.
- **Sheet over map.** Three detents (peek ~200pt / medium / ~95%). Background interaction is enabled up to medium. No visible grabber in current builds. Large continuous corners, opaque white fill.
- **Flight detail header** (`flighty-ui-refs/flight-detail-sheet.jpg`):
  - The leading edge has the airline logo mark (~36pt, no tile).
  - Next to it is a two-line title:
    - line 1 is small grey caps meta, "AA 238 • WED, 3 SEP"
    - line 2 is the semibold route, ~20pt, "Los Angeles to New York"
  - The trailing edge has an **X in a light grey filled circle** (~36pt). On iOS 26 it becomes a white glass circle with a soft shadow.
  - There is no star or share in the header.
  - The header is **solid**, with a hairline under it once content scrolls beneath. There is no collapsing large title. **Confirmed from real scrolled screenshots** (`detail-scrolled-header-pinned-light.jpg`, `-dark.jpg`): caption, title and X stay pinned; the tinted status band scrolls away with the content.
  - Dark mode surfaces (sampled): sheet `#181A1A`–`#1A191C`, cards `#1C1C1E` with a faint border — i.e. system grouped backgrounds, nothing custom.
  - iOS 26 bottom toolbar (live shot `detail-sheet-ios26-bottom-toolbar-light.jpg`): left glass pill with two monochrome icons (alternate flights, `···`), right solid blue `Share` pill; ~16pt inset, floats over the last cards. The `···` menu holds: Share · Alternate Flights · Contact Airline › · Open in Maps › · Live Activity › · Move to Friends · Report Data Issue · Delete (red).
  - Map controls on iOS 26: one vertical glass capsule top-right stacking map-type / route / weather buttons (`ios26-glass-bento-toolbar-overflow-menu.jpg`).
  - **From screen-recording frames (Feb–Sep 2026, `video-*.jpg`, full index in `VIDEO-FRAMES-INDEX.md`):** the header stays pinned at constant height, opaque, same fill as the sheet; **no hairline, shadow or blur is visible at 1080p** — a plain solid block. The tinted status band is content and scrolls away. Dragging at the medium detent grows the sheet to large first, then the content scrolls. The bottom toolbar (glass capsule: share · mute · `···`; solid purple primary) is present **at every detent and every scroll position**, never hides, and content blurs softly under it (iOS 26 scroll edge effect). Dark sheet body ≈ `rgb(16,15,23)` — near-black, not an elevated grey.
  - List rows (iOS 26.1, `my-flights-list-ios26-light.jpg`): a big countdown column on the left (`20` / `HOURS`, `1` / `DAY`), then grey flight number, bold route with a regular "to", time pairs green when active, grey otherwise; connection rows (`48m at JFK · Normal ›`) between legs; inset hairlines.
- **Status banner** directly under the header: a full-width faint tint (green #F4F9F8 when fine, pink/red when late).
  - The title is a sentence with a coloured duration.
  - The body is a one-line reason ending in ›.
- **Departure/arrival blocks:**
  - airport line `⊙ LAX • Los Angeles Intl. ›`
  - **hero time** ~40pt semibold, coloured by status
  - `On Time • Departs in 1h 42m` beneath it, with the status word in colour and the rest grey
  - a changed time shows the old one small, grey and ~~struck through~~
  - a yellow signage badge `↗46C` (black bold on #FCC000) on the right, with `Terminal 4` in grey under it
  - a divider row `🕘 5h 30m • 2,469 mi` between the two blocks
- **Status colours:**

  | Status | Colour |
  |---|---|
  | On time / early | green #009A4E (#32FF9A on dark) |
  | Late / cancelled | red #EB0000 |
  | Tight / warning | orange (system orange) |
  | Action / live | system blue #0088FF |
  | Neutral / scheduled | grey |

  Status is shown as **coloured text** far more often than as filled pills. The only filled pill is `⚠ RUNNING LATE`, white on red, uppercase.
- **Predictions** get a ✦ sparkle mark, and a gradient in Flighty, to separate estimates from confirmed data.
- **Cards** (below the fold):
  - Each card has a semibold title, a one-line grey subtitle, and "…" at the top right. Examples: "Arrival Forecast / performance over the last 60 days", "Good to know / Information about this flight".
  - Cards are ~16–20pt radius, outlined or on light grey.
- **Timelines** (Where's My Plane, Connection Assistant):
  - a thin grey rail with small nodes and a vehicle glyph at the current position
  - each row has a title, a grey subtitle, and a right-aligned coloured delta ("52m Late", "~5–10m")
- **Lists** (`my-flights-list.jpg`):
  - The row meta is small grey: logo + "AA 1001".
  - The route line is "**Tokyo** to **San Francisco**", with the connecting word in regular weight.
  - Endpoint pairs follow, with status-coloured times.
  - The trailing edge has "Landing in **3h 30m**" in green, or a grey date.
  - Rows are plain on the sheet, split by **inset hairlines**, with no card per row.
- **Actions** moved from header chips into a **bottom floating glass toolbar** (v4.6, iOS 26): a glass capsule of secondary icons (timeline, •••) plus one **solid filled** primary capsule ("Share").
- **Other sheets:**
  - Connection Assistant / Airport show small outlined **monospace chips** at the top left ("LHR • JFK • AUS", "09:41 GMT").
  - Below them sits a big bold title, and a round X at the top right.
- **Map:**
  - a glass capsule pill for live telemetry ("790KM/H | 37,000FT")
  - other vehicles carry small dark label pills (logo + "LAS-SLC")
- **Type:** regular to bold, never thin or heavy. Monospace only for "technical" chips. (Research read the App Store shots as plain SF Pro; Mihai reads Flighty as SF Pro Rounded. Moot — we keep rounded either way.)
- **Copy:**
  - Durations are `1h 42m` / `45m`, never "min".
  - Notifications use "ROUTE ✈ • Event" plus one factual sentence.
- **Motion:** springy sheets. Numeric rolls and haptics are not documented, but fit.

## Current Busu state (context)

All paths are under `apps/ios/Sources/`. Deployment target is iOS 18. iOS 26 APIs are used behind `#available`.

- **Route sheet** (`Views/RouteSheet.swift`) is presented from `MapScreen.swift:142-189`:
  - detents `[.height(220), .medium, .large]`, drag indicator visible, background interaction up to medium, `interactiveDismissDisabled`
  - it is reused full-screen by `LineDetailView` (from Schedules and Search)
- **Header** is the native inline nav bar with toolbar items (`RouteSheet.swift:312-410`):
  - leading `LineNumber` (coloured heavy rounded text, glass capsule hidden via `.sharedBackgroundVisibility(.hidden)`)
  - principal direction `Menu` (`arrow.right.circle.fill` + headsign + `chevron.down`, plus a live ETA "N min")
  - trailing `ToolbarItemGroup` with star + X, which share one glass capsule on iOS 26
- **Why it's see-through:**
  - `BusuApp.swift:42-65` sets a global `UINavigationBarAppearance`, where `scrollEdgeAppearance = configureWithTransparentBackground()`.
  - On iOS 26 the bar has no solid fill even when scrolled; only the scroll-edge blur applies.
  - The ScrollView runs under the bar.
- **Sticky timetable header** (`TimetableView.swift:125-143`) is pinned via `scrollMetrics.top = contentOffset.y + contentInsets.top` (`RouteSheet.swift:179-183`). It must keep working with whatever header we build. It survives a `safeAreaInset` header because that header changes `contentInsets.top`.
- **Content order:** tickets → direction card → timetable → stops rail → "updated at" footer.
  - A floating `GlassGroup` with Next bus / Direction / Map sits bottom-trailing (`RouteSheet.swift:213-271`).
- **Other screens:**
  - `StopArrivalsView` (station sheet + pushed stop)
  - `SchedulesView` / `ScheduleRouteRow` (paged directions, 40pt countdown, route tint 0.08 background, `Divider()` rows)
  - `SearchView` + `DialPad`, `SettingsView` (insetGrouped), `OnboardingView`
- **Tokens** (`Extensions/DesignSystem.swift`):
  - `DS.Space`, `DS.Radii` (pill 8, badge 14, card 17, cardFrame 21), `DS.Motion.snappy`
  - mode purples in `TransitPalette.swift`
  - `litCard` gradient rim, still on `LineChip`, `LineCard`, `StationPill`, `DirectionSection`, `ArrivalRow` and ticket tiles
- **Design contract** is `docs/design.md` + `.claude/docs/design-ios.md` + `.claude/rules/ios-ui.md`. It currently names **Transit** as north star, with rounded type, purple identity, flat, no gradients or glows, and numbers roll.

## Decisions (Mihai, 2026-09-25)

Flighty is the **inspiration, not a template**: different app, different UX. Borrow the structure and restraint, not the pixels. Apple's rules stay on top: less is more, minimal and clean.

1. **Typeface:** keep rounded everywhere. (Mihai's read is that Flighty itself uses SF Pro Rounded — that's where the preference came from.)
2. **Status colours:** yes, but tasteful — green/orange/red only on time and state text and on banner tints, never on chrome. Purple stays the identity. If a screen starts looking like a clown, pull colour out.
3. **North star:** Flighty **alongside** Transit. Flighty = native feel, sheets/headers/status/timelines. Transit = the bits we already use: the cards and the bus markers on the map. Update `docs/design.md` accordingly.
4. **Favourite star:** move it down into the bottom toolbar (P2).
5. **Header line badge:** ship the coloured `LineNumber` text (expected to look best), but also build the filled purple tile variant behind a flag so Mihai can see both, then delete the loser.
6. **Durations:** `12m` / `1h 05m` (EN and RO).
7. **Schedules rows:** keep the horizontal direction swiping. Revisit only if the new row layout no longer fits it.
8. **Yellow gate badge:** skip. Doesn't apply to buses (stops were the only analogue, and they're already the timeline).
9. **Prediction gradient:** not adopted — solid colour + ✦ glyph only, per the no-gradients rule.

## Improvements, prioritised

### P0 — Solid route sheet header (the ask)

Replace the native nav bar on the route sheet root with a Flighty-style **custom pinned header**:

- **Leading:** the line badge (the airline-logo equivalent). Default `LineNumber` coloured text; a filled purple tile variant behind the Settings → Debug toggle "Filled line badge" for Mihai to compare, then remove the loser (decision 5).
- **Middle:** the route title only — "**Mănăștur** to **Piața Unirii**", `title3` semibold, **up to two lines** (Cluj stop names are long; a single truncated line was unreadable). The whole title is the direction `Menu` target with a small chevron. *No meta line*: "Tram 25 • Live" above the title was tried and rejected as clutter (2026-09-25 device review).
- **Trailing:** native **glass circle buttons** (`.buttonStyle(.glass).buttonBorderShape(.circle)` on iOS 26, `regularMaterial` circle below; shared `glassCircleButton()` in `DesignSystem.swift`, also used by the map's settings button), in a `GlassEffectContainer`. Grey filled circles were tried and rejected — the native glass X is the feel Mihai wants everywhere a sheet closes. The star (yellow tint when favourite) sits next to the X until P2 moves it down.
- **Background:** opaque `Color(.systemGroupedBackground)` (the sheet colour). A one-pixel `separator` hairline fades in once scroll offset > 0.
- **Same X everywhere:** `StationArrivalsSheet` uses the same `SheetHeader` (stop name, two lines, glass X); Settings swaps its "Done" text button for the toolbar X (native glass on iOS 26).
- **Concentric corners** (iOS 26 `.rect(cornerRadius:style: .concentric)` / `ConcentricRectangle`): not needed for circular buttons; keep in mind for the filled badge tile and any card nested near the sheet corner.
- **Implementation:**
  - Build it as `.safeAreaInset(edge: .top, spacing: 0) { RouteSheetHeader(...) }` on the ScrollView.
  - Hide the nav bar on the root with `.toolbar(.hidden, for: .navigationBar)`, and keep the `NavigationStack` so the pushed stop view still gets the native back button and bar.
  - This removes the iOS 26 "conditional ToolbarItem freezes siblings" workaround and the `.sharedBackgroundVisibility` hack.
- **Rejected alternatives:**
  - `.toolbarBackground(.visible)` + `.scrollEdgeEffectStyle(.hard, for: .top)` on the native bar is the cheaper route, but on iOS 26 toolbar items still get glass capsules and there is no two-line title. It isn't close enough to Flighty. It remains the fallback if the custom header fights the sheet.
  - Changing the global `UINavigationBarAppearance` would affect Schedules/Settings large titles, which should stay native.
- **Scope:** the header applies to both `MapScreen` (sheet) and `LineDetailView` (full-screen cover); both use `RouteSheet`. The pushed `StopArrivalsView` gets `.toolbarBackground(.visible)` + a solid background so it is also opaque.

### P1 — Status banner + hero "next departure" block

- **Banner** (live bus): full-width tinted strip under the header, with the tint from status tokens.
  - Live bus: "Next stop **Piața Mihai Viteazu** in **3m**" + "Bus 1234 is running on time ›"
  - Schedule only: "Next departure **14:32** from **Mănăștur** • in **12m**"
  - Nothing today: grey "Not running today"
  - The › opens the stop / scrolls to the timetable.
- **Hero block** (replaces or extends `DirectionSection`), per direction endpoint:
  - `⊙ Mănăștur ›`
  - the next departure as a hero time (~40pt semibold rounded, status colour)
  - `On time • in 12m` beneath
  - the old scheduled time struck through when live data deviates (depends on `live-stop-eta-investigation` — without it, show only the schedule)
  - a divider row: `🕘 38m • 22 stops` (trip duration from the timetable, stop count)
- **Copy:** switch durations from "N min" to `12m` / `1h 05m` everywhere, EN and RO (decision 6).

### P2 — Bottom action toolbar replaces header buttons + floating group

Reshape the existing `GlassGroup` (Next bus / Direction / Map) into Flighty's bottom toolbar:

- A **glass capsule** with icon buttons: favourite star, swap direction, map/focus.
- One **solid purple** primary capsule: "Next bus" (live) or "Timetable".
- Bottom-centred or trailing, following Flighty's layout (glass group left, primary right).
- The primary capsule's solid flat fill follows the flat-button rule.
- Drop the `floatingButtonLabels` setting if icons + one labelled primary make it redundant.

### P3 — Stops rail → Flighty timeline

`StopsTimeline` / `StopTimelineRow`:

- a thin grey 2pt rail (instead of the 8pt purple)
- small hollow nodes
- a filled purple segment for the passed portion, with a bus glyph at the live vehicle's position
- per row: stop name (semibold for the next stop), grey subtitle (connecting lines as a small chip row), right-aligned coloured delta (`in 4m`, `14:32`)
- same visual language as Where's My Plane (`flighty-ui-refs/`)

### P4 — Section cards with a title + subtitle header

Adopt "semibold title / grey one-line subtitle / trailing …" for route sheet sections:

| Section | Title | Subtitle |
|---|---|---|
| Tickets | "Tickets" | "SMS or 24pay • 3 lei" |
| Timetable | "Timetable" | "Weekday departures from Mănăștur" |
| Stops | "Stops" | "22 stops • 38m" |

- Cards are opaque with an 18–20pt radius and a faint 1pt border.
- **Drop `litCard`** (Flighty cards are plain; this also resolves the no-lit-edges conflict on the ticket tiles and `LineCard`).

### P5 — Schedules list rows → My Flights rows

`ScheduleRouteRow`:

- remove the route tint background
- row meta: small grey `35 • Autobuz`, with the line badge leading
- route line: "**Mănăștur** to **Piața Unirii**"
- endpoint pair: `⊙ Mănăștur 14:32  ⊙ P. Unirii 15:10`
- trailing: "Departs in **12m**" (green when soon), or grey "Tomorrow 05:10"
- inset hairlines starting at the text column instead of full `Divider()`
- keep the paged directions (decision 7); if the new row layout can't host the paging, flag it rather than silently dropping it
- Flighty's list has a big **countdown column on the left** (`20` / `HOURS`); our row already has a 40pt heavy countdown — moving it into a fixed leading column (number over a caps unit label) is the closest natural fit and keeps the paged directions on the right
- `ListSectionHeader` stays bold, Flighty-style large

### P6 — Station arrivals sheet + pushed stop view

- Same header component as P0:
  - line 1: grey mono-ish chips with the stop code / "3 lines" (Flighty airport chips)
  - line 2: big stop name
  - grey-circle X
- `ArrivalRow`:
  - line badge, then "**to** Piața Unirii"
  - right-aligned hero ETA `3m` in status colour, with `Live` / `Scheduled` beneath
  - drop `litCard`, use inset hairline rows

### P7 — Map overlays

- **Selected vehicle:** a glass capsule pill at the top (Flighty speed/altitude pill), showing "🚍 1234 • 24 km/h • updated 8s ago" (depends on what Tranzy gives: speed exists in GTFS-RT vehicle positions, verify in `.claude/docs/transit-data-model.md`).
- **Other vehicles** (optional): small dark label pills with the route number at higher zoom.
- **Map buttons** (settings, compass, location): a stacked glass capsule on one side, like Flighty's layer toggle. Currently settings is top-left and compass/location top-right.

### P8 — Sheet chrome polish

- Keep the grabber (`.presentationDragIndicator(.visible)`): Flighty hides it, but HIG says a resizable sheet should show one, and Apple's rules win.
- Check the peek detent 220 vs Flighty's ~200; make sure the header + banner fit the peek.
- `presentationCornerRadius` is the iOS 26 default; leave it.

### P9 — Search tab: dial pad + query bar (researched 2026-09-25)

**Why it feels off** (`Views/DialPad.swift`, `Views/SearchView.swift`):

- Keys have no surface: `DialKey` fills with `systemGroupedBackground`, the page colour, so the pad is bare digits in a grid. HIG Buttons: "Prefer buttons that have a discernible background shape and fill." Every Apple keypad (Phone, passcode, Calculator) is filled keys on the page.
- Press state is only the `.plain` label dim; HIG: "Always include a press state for a custom button."
- The pad is an opaque block under a hard `Divider()`; the results list stops dead instead of scrolling under the input surface.
- The query bar is bare 24pt text ("Type a line"), not a field. Flighty's entry point is a grey rounded search field ("Search to add flights") and then the system keyboard.
- The letter row (5 keys at a fixed 52pt) uses a different key width than the 3-column digit grid.
- On iOS 26 the opaque pad sits directly on the floating glass tab bar: a heavy bottom slab.

**Options**

| | (a) Filled keys on the page | (b) Keyboard mimic: tray + white keys | (c) Liquid Glass keys over the list |
|---|---|---|---|
| HIG | Best fit ("discernible fill"; Phone/passcode idiom) | Allowed, but a second opaque slab above the glass tab bar reads iOS 18 | Weakest: ~17 glass shapes in the content layer, next to the glass tab bar ("use sparingly", "avoid glass on glass") |
| Perf | none | none | untested at 16+ effects; Apple warns explicitly; needs Reduce Transparency fallback |
| Feel | native once keys have fill + press state | native only with exact radius/shadow (no published numbers) | striking, but "chrome"; Apple's own iOS 26 numberPad has legibility bugs |

**Direction (recommended): (a) + structure, no glass keys.**

- Key fill `Color.cardInterior` (`secondarySystemGroupedBackground`), pressed `systemFill`; 46pt tall (>= 44 minimum), 8pt gaps, continuous radius 12–14 (or capsule). Glyphs stay SF Rounded 22 medium. Letter row: 5 equal columns spanning the grid width, same fill, secondary label colour so it reads as "prefixes".
- Query bar becomes a Flighty-style search field: `tertiarySystemFill` rounded 12, magnifying glass, query in bold rounded, `xmark.circle.fill` clear. Field + keypad is the system idiom.
- Pad pinned as a bottom bar (`safeAreaBar` on iOS 26, `safeAreaInset` on 18) so results scroll under it with the soft scroll-edge effect / `bottomFade`; delete the `Divider`. This gives the "translucent" transition Mihai asked for without glass keys. Pad background stays the page colour (opaque), standard material at most.
- Glass stays in the navigation layer only (tab bar). `tabBarMinimizeBehavior(.onScrollDown)` optional to free height while scrolling results.

**Sources:** HIG Materials / Buttons / Virtual keyboards; WWDC25 219 + 356; Adopting Liquid Glass; `GlassEffectContainer` docs ("too many effects … can degrade performance"); iOS 26.1 Phone keypad glass (MacRumors 2025-09-22); Flighty help "Using search" (system keyboard, no custom pad); GlassNumPad (12pt radius, 8pt gaps, 16pt side padding).

### Later / separate plans (not in this plan's scope)

- **Live Activity + Dynamic Island for a tracked bus**, Flighty-style:
  - route row `Mănăștur ··🚍·· P. Unirii`, a progress line, a countdown with caps caption "UNTIL YOUR STOP"
  - compact: `⬈ 3m` + purple stop badge
  - Needs a widget extension + backend push, so it needs its own plan.
- **Notification copy** in Flighty style ("35 🚍 • Leaving Mănăștur" / "Departs in 5m from stop X"). Relevant to the Vinerea Verde reminder.
- **"Stats/Passport"-style yearly recap:** no data for it yet.

## Progress log

**2026-09-25** — on branch `mihai/flighty-sheet-header`, iterated on device with Mihai (uncommitted except the clustering commit `2af134e`):

- **P0 done.** `SheetHeader` + `HeaderGlassButton` (`Views/Components/SheetHeader.swift`); route sheet uses it via `safeAreaInset`, no `NavigationStack` at all any more. Header = `LineNumber` · "Origin to Destination" (`title2` semibold, up to 2 lines, the direction `Menu` tinted with the line colour so its open state isn't accent blue) · glass X. Meta line and grey circle buttons were tried and rejected. `DirectionSection`, `StationPill`, `String+Truncation` deleted. Badge tile A/B toggle lives in Settings → Debug.
- **Stop view is in-place, not pushed:** tapping a stop swaps the sheet content (slide from trailing) under the same header with a glass back chevron; `StationArrivalsSheet` (map station tap) shares the header. Decided against a custom back button on a pushed view (swipe-back risk) by removing the push entirely.
- **P2 done.** Horizontal bottom bar: glass capsule of monochrome icons (Direction, Map when off-map, Favourite — yellow when on) + solid line-purple "Next bus" capsule; 44pt so it fits the 220pt detent; `floatingButtonLabels` setting and `GlassGroup` removed. Mihai considered a `···` menu — keep icons for now, add `···` only once rarer actions (share, report…) exist. Also considered hiding "Next bus" for a live bus — decided not to, for now.
- **Bottom fade:** `bottomFade(height:floor:)` in DesignSystem — a mask that starts 56pt above the scroll edge, runs through the bottom safe area (`scrollClipDisabled` + `GeometryReader` for the inset) and bottoms out at 30% opacity, never fully transparent. An `ignoresSafeArea` overlay variant caused a sideways drag on the sheet — don't use that.
- **P6 partly done.** Arrival rows are plain rows with full-width `Hairline` bottom borders (a `Divider` inside `.overlay` renders vertically — hence the `Hairline` view). ETA as `4m` (`Int.shortMinutes`, RO added) in the line colour, heavy — same voice as the schedules countdown. A timeline rail variant and a green `Color.live` ETA were tried and reverted: green in one place only read as inconsistent; status green should land everywhere live times appear at once, if at all.
- **Settings redesigned** (subagent, Flighty root/sub-page structure): `.grouped` list with large title collapsing natively, monochrome glyph rows, caps section headers, `Button(role: .close)` X; new `Views/Settings/NotificationSettingsView.swift` (Vinerea Verde page in the "My Flight Alerts" card style). "Done" text button gone everywhere — the X is the one close idiom.
- **Map:** clustering off below 0.3 m/pt (~100 m across) — committed.

- **P9 done, on device.** Keys stay bare glyphs on the page (filled tiles were tried and reverted — Mihai preferred the open look), now 26pt in 52pt cells with a `systemFill` tile only while pressed; letter row spans the grid. Query bar is free text (a rounded search field and a frosted floating field were both tried and dropped) floating over the list: rows scroll under it and dissolve over 72pt to nothing by its middle. No divider. Pad hides inside a clipped full-width slot so every dismissal slides under the tab bar edge. Mihai: "bold, a push in the design world" — shipped.

Open for the next session: P1 (banner + hero block), P3 (stops rail — Mihai disliked a thin grey rail in the arrivals list; keep the Transit-style thick purple rail idea in mind), P4, P5, P7, P8; badge A/B verdict; commit the header work once Mihai signs off.

## Step-by-step (commit-sized)

1. **Status tokens + duration formatter.**
   - `DS.Status` colours (light/dark), plus `Duration.short` → `12m` / `1h 05m`.
   - Update `docs/design.md` + `design-ios.md` with the Flighty direction and the conflict resolutions.
2. **P0 header.**
   - New `Components/SheetHeader.swift` (reusable: leading badge, meta line, title/menu, trailing circle buttons, `showsDivider`).
   - Wire it into `RouteSheet`, hide the root nav bar, and delete the toolbar code.
   - Verify the sticky timetable header, direction crossfade, pushed stop back button, and the full-screen `LineDetailView`.
3. **P0 follow-up:** opaque bar on the pushed stop view + `StationArrivalsSheet` header migration (P6 header part).
4. **P1 banner + hero block.**
5. **P2 bottom toolbar** (move the star out of the header).
6. **P3 stops timeline.**
7. **P4 section headers + drop `litCard`.**
8. **P5 schedule rows.**
9. **P6 arrival rows.**
10. **P7 map pill + control stack.**
11. **P8 sheet polish.**

All decisions are in; steps 1–3 can start immediately.

## Apple guidance that shapes the implementation (HIG + WWDC25, verified 2026-09-25)

- **Glass is the navigation layer, never the content layer.** HIG Materials: "Don't use Liquid Glass in the content layer … use standard materials for elements in the content layer." WWDC25-219: "Liquid Glass is best reserved for the navigation layer that floats above the content." This is exactly Flighty's split and our rule: opaque header/cards, glass only for floating controls.
- **Never glass on glass.** WWDC25-219. An iOS 26 partial-detent sheet is itself glass, so a glass bottom toolbar floating inside it would stack. Our sheet root already paints `systemGroupedBackground.ignoresSafeArea()`, which makes it opaque at every detent; keep that (it's a deliberate choice against Apple's "let the material shine" default, same as Flighty).
- **No custom bar backgrounds; use a scroll edge effect or a custom header.** HIG Toolbars: "Reduce the use of toolbar backgrounds … use a ScrollEdgeEffectStyle." Adopting Liquid Glass: remove custom backgrounds on `NavigationStack`/`toolbar`. → We don't force the nav bar opaque; we replace it with a header in the content layer (`safeAreaInset`). The global transparent `UINavigationBarAppearance.scrollEdgeAppearance` in `BusuApp.swift` is exactly the kind of override Apple says to drop; the header makes it irrelevant for this sheet.
- **One prominent action, trailing.** HIG Toolbars: "Only specify one primary action, and put it on the trailing side." HIG Color: colour the background of a prominent button, "refrain from adding color to the background of multiple controls." → bottom toolbar = one glass group of monochrome icons + one solid purple primary on the right.
- **Don't mix text and icons in one glass group** (WWDC25-356). → icons only in the group; the primary may carry a label.
- **Standard close button.** HIG Toolbars: keep the `xmark`, no text label; a custom one "must still look the same." iOS 26 has `Button(role: .close)`; below that, `xmark` in a `tertiarySystemFill` circle (30–36pt visual, 44pt hit area).
- **Keep the grabber.** HIG Sheets: "Include a grabber in a resizable sheet." Flighty hides it, Apple says show it — Apple wins (P8 amended: keep `.presentationDragIndicator(.visible)`).
- **Scroll edge style:** `.hard` is for "pinned table headers that need extra clarity"; `.soft` is the iOS default. With a fully opaque header neither is visible, so one hairline code path serves iOS 18 and 26.
- **Reach:** HIG Designing for iOS: controls are easier to reach "in the middle or bottom area of the display" — supports moving the star and actions to the bottom.

### Implementation notes (from API research)

- Header: `ScrollView.safeAreaInset(edge: .top, spacing: 0) { header }` + `.toolbar(.hidden, for: .navigationBar)` on the **root only** (pushed stop view keeps its bar and back button). `safeAreaInset` raises `contentInsets.top`, so the timetable's sticky math (`contentOffset.y + contentInsets.top`) keeps working unchanged.
- Hairline: `Rectangle().fill(.separator).frame(height: 1 / displayScale)`, opacity driven by `onScrollGeometryChange(for: Bool.self) { $0.contentOffset.y + $0.contentInsets.top > 0 }` so the action only fires on flips.
- `safeAreaBar` (iOS 26) is the "proper" custom-bar API but has open FBs (behaves like `safeAreaInset`, mismatched backgrounds with `.searchable`). Use `safeAreaInset`.
- Bottom toolbar on iOS 26: **prefer `ToolbarItem(placement: .bottomBar)` items** inside the sheet's `NavigationStack` — system glass capsules, `ToolbarSpacer(.flexible)` between the icon group and the primary, `.buttonStyle(.glassProminent).tint(purple)` on the primary, automatic soft scroll-edge effect under the bar, and it survives programmatic detent changes (`$mapVM.routeDetent`) without the blink DTS reported for bottom `safeAreaInset` content. This is what Flighty's footage looks like (visible at every detent, content blurring beneath). iOS 18 fallback: an overlay `HStack` of `.regularMaterial` capsule + `.borderedProminent` capsule with bottom padding. Note the bar disappears on pushed views unless redeclared there — the stop view gets its own (or none).
- Header hairline: Flighty shows none. Ours is a subtle `.separator` at one physical pixel — the Apple pinned-header idiom. Keep it unless Mihai prefers the flat look on device; it's one line to remove.
- No API hides a bottom bar on scroll (iOS 27's `toolbarMinimizationBehavior` is nav-bar only). Keep it pinned.
- iOS 26 sheet bugs to watch: toolbar buttons flashing black on dark-mode presentation (FB22141183), `presentationBackground` + programmatic detent flash (workaround: pad the background by -1000 at the bottom). The custom header avoids the first entirely.

## Edge cases and risks

- **iOS 18 vs 26:** the custom header avoids most of the divergence. Test both (the simulator has 18.x runtimes? check `xcrun simctl list runtimes`).
- **Direction menu inside a custom header:** `Menu` must keep its tap target and the `.id(displayDirection)` crossfade. The live-bus case shows plain text (no menu).
- **Sticky timetable pin math** depends on `contentInsets.top`. A `safeAreaInset` header changes it, so test pinning at every detent.
- **Peek detent (220pt):** the header (~64pt) + banner (~56pt) must fit and still leave something useful. Maybe raise it to 240.
- **Dynamic Type:** the two-line header must wrap or truncate gracefully. Use `lineLimit(1)` + `minimumScaleFactor` on the title.
- **Status colour semantics:** Busu has no reliable "delay" data today (see `backlog/live-stop-eta-investigation.md`). Until it does, green means "live and soon" and grey means "scheduled". Don't invent lateness.
- **RO/EN localisation:** every new string goes into the xcstrings files. "to" becomes "spre"/"→"? Decide when writing copy (see memory: Romanian copy voice).
- **Dark mode:** Flighty's detail-sheet dark colours aren't documented. Derive them from the system grouped backgrounds and verify by eye.

## Open questions

None blocking — see Decisions above. Remaining judgement calls are made during implementation and shown to Mihai on device.

## Testing

- `mise run ios:build` after each step. Device build via `xcodebuild ... -destination id=<iphone udid> DEVELOPMENT_TEAM=QJLTVSB2G4 -allowProvisioningUpdates` + `xcrun devicectl device install app` (Mihai checks on his iPhone 13).
- **P0:**
  - scroll the route sheet at every detent and confirm nothing shows through the header
  - the hairline appears only when scrolled
  - the timetable header still pins right under the header
  - direction switch still crossfades
  - stop push/back works
  - the full-screen cover from Schedules/Search looks identical
- Light and dark mode screenshots, compared side by side with `flighty-ui-refs/`.

## Sources

- App Store listing + screenshots (v4.11.1, 2026-09-17): https://apps.apple.com/us/app/flighty-live-flight-tracker/id1358823008 · metadata: https://itunes.apple.com/lookup?id=1358823008
- Apple Developer interview (Ryan Jones, "boringly obvious", airport boards): https://developer.apple.com/news/?id=970ncww4
- ADA 2023: https://www.apple.com/newsroom/2023/06/apple-announces-winners-of-the-2023-apple-design-awards/
- Designer case study (Verena Ortlieb): https://www.verenaortlieb.com/projects/flighty/
- iOS 26 / Liquid Glass update: https://thriftytraveler.com/news/flighty-pro-app-ios26-update/ · https://techfortravel.co.uk/app-news-flighty-ios-26-update-glass-ui-carplay-smarter-tracking/
- Connection Assistant (2026-07): https://9to5mac.com/2026/07/07/flighty-update-adds-powerful-new-connection-assistant-feature/
- Airport Intelligence (2026-03): https://9to5mac.com/2026/03/24/flighty-launches-new-airport-intelligence-feature-heres-how-it-works/
- MacStories review (sheet detents): https://www.macstories.net/reviews/flighty-a-pro-level-ios-app-for-frequent-travelers/
- Where's My Plane: https://flighty.com/help/where-is-my-plane · Connection states: https://flighty.com/help/connection-assistant
- Community SwiftUI clone (2024, the pinned header + fading hairline pattern): https://github.com/chrisfree/flightySwiftUI
- **Don't trust:** blakecrosley.com "Flighty design" guide and `awesome-ios-design-md` Flighty DESIGN.md. Both are AI-generated and contradict the real screenshots.
