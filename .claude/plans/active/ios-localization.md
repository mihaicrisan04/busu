# Multi-language support (Romanian + English)

> **Status:** in-progress (implemented, awaiting ro review + simulator check) · **Updated:** 2026-07-31

## Goal

Localise the iOS app for v1: Romanian is the primary audience (Cluj), English
the development language and fallback. Set it up so ongoing string work is
zero-hassle — new `Text("...")` literals get extracted automatically, and the
translation pass is a single reviewable file.

Branch: `mihai/ios-localization`, based on `mihai/vinerea-verde-notification`
(PR #17) so the Friday notification copy lands through the same catalog.

## Context

- `apps/ios` — SwiftUI, XcodeGen (`project.yml`, whole-directory
  `sources: Sources` glob, `GENERATE_INFOPLIST_FILE: YES`), iOS 17+, so String
  Catalogs (Xcode 15+) are fully supported.
- **Zero localization today**: no `.xcstrings`, no `String(localized:)`, no
  `KNOWN_REGIONS`/`CFBundleLocalizations` config anywhere.
- ~18 view files under `Sources/Views/` with hardcoded English UI strings
  (heaviest: `SettingsView`, `OnboardingView`, `TransitMapView`, `SearchView`).
- Notification copy in `Sources/Services/NotificationService.swift`
  (`content()`, ~line 88): `"Vinerea Verde 🌿"` / `"Buses, trams and
  trolleybuses are free in Cluj today."` — built with plain `String`, needs
  `String(localized:)`.
- Interpolation/plural cases that need care:
  - `StopArrivalsView.swift:144` `"\(arrival.stopsAway) stops away"` — plural.
  - `StopArrivalsView.swift:169` `"\(etaMinutes) minutes"` (accessibility) — plural.
  - `StopsView.swift:86` `eta == 0 ? "now" : "\(eta) min"` — returns `String`,
    needs `String(localized:)`.
  - Split-`Text` countdowns (`Text("\(etaMinutes)")` + `Text("min")`,
    `StopArrivalsView.swift:156-160`, `RouteSheet.swift:297`) with
    `contentTransition(.numericText())` — keep the number/unit split (the
    animation needs it); "min" abbreviates fine in both languages.
  - `accessibilityLabel("Line \(...) to \(...), \(...)")` at
    `StopArrivalsView.swift:137`.
- Landing (`apps/landing`, Astro) and App Store metadata are **out of scope**
  here — separate follow-ups; nothing to mirror (no i18n exists there yet).

## Approach

**String Catalog (`Localizable.xcstrings`), no extra tooling.**

- Xcode auto-extracts `LocalizedStringKey` call sites (`Text`, `Button`,
  `.navigationTitle`, labels…) into the catalog at build time — the vast
  majority of existing literals need no code change.
- No SwiftGen/type-safe keys: English literals *are* the keys; the compiler
  can't miss what the build auto-extracts. Fewer tools wins at this size.
- XcodeGen: the catalog under `Sources/` is picked up by the existing
  directory glob; add `developmentLanguage: en` at project level and
  `INFOPLIST_KEY_CFBundleLocalizations`-equivalent via the target's `info:`
  properties (`CFBundleLocalizations: [en, ro]`,
  `CFBundleDevelopmentRegion: en`). Regen with `mise run ios:generate`.
- Plurals: use catalog "Vary by plural" for `stops away` / `minutes` — no
  `.stringsdict` needed.
- Translation flow: Claude does the en → ro pass directly in the `.xcstrings`
  JSON (it's plain diffable JSON), Mihai reviews as a native speaker.
- Dates/times: keep using `FormatStyle`/formatters so ro comes free; audit any
  raw GTFS `HH:MM` slicing while sweeping.

Rejected: SwiftGen (extra tool, no real safety gain here), per-language
`Localizable.strings` (legacy, worse diffs), server-side notification copy
(notification is local, not push).

## Implementation steps (commit-sized)

1. **Wire up the catalog** — add empty `Sources/Resources/Localizable.xcstrings`,
   set `developmentLanguage` + `CFBundleDevelopmentRegion`/`CFBundleLocalizations`
   in `project.yml`, `mise run ios:generate`, build → catalog fills with
   auto-extracted English strings. Commit catalog + project.yml.
2. **Sweep non-extracted strings** — convert plain-`String` copy to
   `String(localized:)`: `NotificationService.content()`, `StopsView.eta`
   helper, accessibility strings in `StopArrivalsView`, any alert/menu strings
   built outside `LocalizedStringKey` contexts. Mark non-UI strings
   (identifiers, `dayStamp` formats, symbols) as "don't translate" in the
   catalog where extraction over-captures.
3. **Plural variants** — "stops away" and "minutes" via catalog plural
   variation.
4. **Romanian translation pass** — fill `ro` values in the catalog; Mihai
   reviews the diff.
5. **Verify** — build; run scheme with `-AppleLanguages (ro)` override /
   simulator set to Romanian; screenshot key screens (map, stop arrivals,
   settings, onboarding, notification). Check the Friday notification fires
   in Romanian.

## Edge cases / risks / open questions

- Route/stop names come from GTFS data — never localized (correct as-is).
- "Vinerea Verde" is a proper noun — same in both languages; only the body
  translates.
- Extraction over-capture: string literals in `Label(_, systemImage:)` etc.
  are keys; SF Symbol names and identifiers are not extracted, but verify the
  catalog after first build for junk entries.
- `contentTransition(.numericText())` rows must keep number and unit as
  separate `Text`s — don't merge them into one localized string.
- Open: do we want the app to force ro/en via an in-app setting, or follow
  the iOS per-app language setting (Settings.app) — recommend the latter
  (free once `CFBundleLocalizations` lists both).
- Depends on PR #17 (vinerea verde) merging first, or this PR stacks on it.

## Testing plan

- `mise run ios:build` after each step.
- Simulator in Romanian (or launch arg `-AppleLanguages (ro)`): walk
  onboarding, map, search, stop arrivals, schedules, settings; trigger the
  Friday notification debug path and check ro copy.
- Grep for remaining hardcoded copy: `grep -rn '"' Sources/Views` audit at
  the end of step 2.
