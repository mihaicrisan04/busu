# Android parity with iOS + Play release

> **Status:** superseded by BUSU-6 (sections A–C shipped in #30) · **Archived:** 2026-10-29 (last updated 2026-09-03)

The Android POC (`apps/android`, PR #20) was merged into `develop` on 2026-09-03. It was ported from iOS at `b443ed5`; iOS has since taken 57 commits (`b443ed5..ec0c774`) and the two apps have diverged. This plan lists every gap found in a full audit (3 parallel agents, 2026-09-03) and what it takes to close it, then the Android release blockers. Post-merge build + unit tests are green.

## Goal

Bring `apps/android` to feature parity with `apps/ios` as of `ec0c774`, then ship it to Google Play alongside the iOS App Store release.

## Context

- iOS: `apps/ios/Sources` (RouteSheet.swift, BuyTicketsSection.swift, DirectionSection.swift, StationPill.swift, TimetableView.swift, SearchView.swift, SchedulesView.swift, MapViewModel.swift, TransitMapView.swift, SettingsView.swift, DesignSystem.swift, SyncManager.swift).
- Android: `apps/android/app/src/main/kotlin/com/mihaicrisan/busucluj/` — `feature/map/sheet/RouteSheet.kt`, `NextDeparturesSection.kt`, `TimetableView.kt`, `feature/search/SearchScreen.kt`, `DialPad.kt`, `feature/schedules/*`, `feature/map/MapViewModel.kt`, `MapScreen.kt`, `map/*`, `feature/settings/SettingsScreen.kt`, `data/local/SyncManager.kt`, `ui/AppTabHost.kt`, `design/Card.kt`.
- Backend contract: every Convex function Android calls exists with matching args. No backend changes needed. `userPreferences:get/set` + `DeviceIdentity` are dead code on Android (iOS dropped them in b50dba5).
- Strings: Android 117 keys with full RO parity; iOS 134. ~22 iOS keys missing on Android (listed under the features below).

## Gap list (all MISSING unless noted)

### A. Route sheet / line detail
1. **Buy-ticket tiles replace departure cards** (27835fd, e57d7b1, a641f99). New `feature/map/sheet/BuyTicketsSection.kt`; retire `NextDeparturesSection.kt` and `departuresBlock` in `RouteSheet.kt`. SMS → `ACTION_SENDTO smsto:7479` + `sms_body=<line>`; 24pay → `getLaunchIntentForPackage`, fallback Play Store URL. 24pay wordmark light/dark drawables. Strings: "Buy a ticket for", "SMS ticket", "24pay", "Send %@ to 7479" (+RO).
2. **Next bus scroll button** (27835fd). `RouteSheet.kt`: reset day to today, `animateScrollToItem` on `hour-$hour` key in `TimetableView.kt` (already a `LazyColumn`).
3. **Floating button group** (e0cd2e4, b07a6f8, ec0c774): vertical stack bottom-trailing with Next bus / Direction swap / Map rows, fixed 24dp icon column, optional labels from a `floatingButtonLabels` pref (`data/prefs/UserSettings.kt` + settings row). Tonal surface instead of glass.
4. **Direction section redesign** (4151f3b, c24ff85, 601049a, ec0c774). New `DirectionSection.kt` + station pill in `design/`: hollow ring origin, filled ring terminus, rounded down-arrow, swap button; port `directionEndpoints` incl. direction-1 swap of in/out stop names.
5. **litCard rims** (7686e11, b2cae5b, fce99ad). `design/Card.kt` is deliberately flat. Add a `litCard` modifier (vertical gradient inset stroke, per-theme opacities: dark 0.45/0.3, light 0.55/0.1, 1.5dp at intensity>1) for ticket tiles, direction card, station pill. **Open question:** follow iOS or keep Android flat.
6. **Sticky timetable header** (e0cd2e4, f554102): swap `item(key="timetable-columns")` for `stickyHeader` with opaque bg.
7. **Full-bleed timetable** (561b564): move `contentPadding` off the `LazyColumn` onto each non-timetable block.
8. **Map chips tinted for the viewed direction** (ec0c774): expose active-direction trip-id set from `MapViewModel.kt`, tint in `map/MarkerBadges.kt` / `MapMarkers.kt`.
9. **Schedule cache version purge** (c24ff85): add `scheduleCacheVersion = 2` + one-shot purge in `data/local/SyncManager.kt`.
10. **Tolerate scrambled cached times** (918e122): `data/model/ServiceDay.kt:38` plain `toIntOrNull` → harden like iOS.
11. Minor: headsign truncation helper absent; Android still branches section order on presentation (iOS dropped that).

### B. Search / schedules / navigation
12. **Schedules: fold lines with nothing left today** (6a7bfdd). Partition in `SchedulesViewModel.kt`, "Not running today (n)" toggle row, collapsed by default.
13. **Unified line tap → detail cover** (e3c9c57, 7514b97, 8bd2604). `SearchScreen.kt` presents `LineDetailScreen` in place; `RouteSheet.kt` gets nullable `onShowMap` (shown when presentation != Map); `AppTabHost.kt` routes it to select + tab switch. Same for schedules.
14. **Search layout** (1b2d891, 29f7651, fc391cb): delete `SearchHeader`, drop `statusBarsPadding` for the search tab, 64dp top fade brush over the list. `search_title`/`search_close` unused.
15. **Dial pad hide/show** (dad938d, 090c4f2, a263e1a, fe49177): chevron key bottom-left (`DialPad.kt`), hidden/drag state in `SearchScreen.kt`, tuck on scroll, restore on query-bar tap/clear, 1:1 drag with commit at half height or >500dp/s flick, 0.2s ease-out, haptics. Keys 46dp/8dp gaps vs Android 54/10. Strings: "Hide keypad", "Shows the keypad".
16. **View on map fits whole route + sheet starts low** (29f7651, 090c4f2): `fitToShapeOnLoad` flag in `MapViewModel.loadDetails`; handoff requests `SheetAnchor.Peek` instead of hardcoded `Half` in `AppTabHost.kt`.
17. **Detent-aware map centring + map restore on stop close** (4ca89e0, fe49177): thread sheet coverage (0.25 low / 0.5 else) into `MapViewModel` and `map/MapRegion.kt` `fitRegion`; add `reframeCurrentFocus()`.
18. **Settings / compass corners inverted** (7499a44): settings top-left, compass+location top-right in `MapScreen.kt` + Mapbox compass ornament in `MapboxTransitMap.kt`.
19. PARTIAL, leave as is: stop view is a crossfade in place (iOS nav push) — idiomatic on Android. Duplicate `sectionHeader` in search/schedules could move to `design/`.

### C. Settings / cleanup
20. Delete dead sync: `data/DeviceIdentity.kt`, `data/convex/dto/UserPreferences.kt`, `ConvexService.kt` userPreferences methods.
21. **Detailed bus markers** setting: `VehiclePinStyle` exists but hardcoded `MINIMAL` at `MapScreen.kt:60`; add pref + row.
22. **Floating button labels** setting (see 3).
23. `AppLinks.LIVE = false` (`SettingsScreen.kt:436`) → true; pages are live on busu-cluj.app. Play requires a live privacy policy.
24. ~~Support email mismatch~~ — resolved: `crisanmihai2004@gmail.com` on both apps + landing (decided 2026-09-25: `support@busu-cluj.app` bounces (no MX on the domain)). Android feedback mail now matches iOS exactly (subject "Busu Cluj feedback", English `App version:` body in every locale).
25. Friday footer copy: Android promises fixed 07:30, iOS promises leave-home + fallback. Android has no home inference, so Android copy is actually correct; keep.
26. Debug rows (replay onboarding) optional.

### D. Play release blockers (`apps/android/app/build.gradle.kts`)
- No `signingConfigs`; release buildType unsigned. Add keystore + `keystore.properties` read like `local.properties` (lines 12-15).
- `versionCode = 1` / `versionName = "0.1.0"` → 1.0.0 to match iOS.
- Launcher icon is placeholder (`res/mipmap-anydpi-v26/ic_launcher.xml`, flat #6B4FBB bg), no monochrome layer, no `android:roundIcon`, no 512px listing icon. Reuse the iOS mark from `assets/`.
- Mapbox token only in gitignored `local.properties`, lands in `BuildConfig` as plain string. Use a restricted public token; fail the build when missing instead of empty string. CI has no source.
- Convex URL hardcoded to one deployment; no dev/prod split.
- `proguard-rules.pro` keeps only JNA + `dev.convex`; serialization DTOs + Mapbox not kept → R8 likely breaks deserialization. A release build has never been run.
- No Play data-safety declaration, listing assets, screenshots. Cross-reference `.claude/plans/review/app-store-release-checklist.md` phases 0-2.

## Approach

Port feature-by-feature in the order above (A → B → C → D), one PR per numbered cluster, each verified with `mise run android:build` + `android:test` and an emulator check by Mihai. Keep the Android idioms already chosen (in-place stop crossfade, BackHandler grammar, tonal surfaces instead of glass). Decide litCard (item 5) before starting A.

## Suggested PR split

1. tickets + next-bus + floating group + labels pref (1,2,3,22)
2. direction section + station pill + litCard (4,5)
3. timetable sticky/full-bleed + cache purge + scrambled times (6,7,9,10)
4. direction-tinted chips (8)
5. schedules fold + unified line tap + view-on-map (12,13,16)
6. search layout + dial pad (14,15)
7. map centring/restore + corner swap (17,18)
8. settings cleanup + detailed markers + links live (20,21,23,24)
9. release config: signing, version, icon, token, proguard, release build smoke test (D)

## Testing

- `mise run android:build`, `mise run android:test` per PR.
- Emulator: RO locale, dark/light, live vehicles glide, sheet anchors, dial drag, ticket intents (SMS composer opens with body; 24pay falls back to Play when not installed).
- Release: `assembleRelease` with minify on, install on emulator, verify Convex subscriptions + schedules deserialize.

## Open questions

- litCard on Android: match iOS or stay flat?
- ~~Support email: which address is canonical?~~ — `crisanmihai2004@gmail.com` (see 24).
- Mapbox token strategy for CI (public restricted token committed vs secret).
