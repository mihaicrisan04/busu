# App assets

> **Status:** in-progress — **release-blocking for v1** (icon + screenshots gate App Store submission) · **Updated:** 2026-08-02

## Goal

Proper visual assets for the app — the onboarding welcome mark is a code-drawn
placeholder (`AppMark` in `OnboardingView.swift`) until the selected F route
mark and its supporting asset family are approved and integrated.

## Scope

- selected direction: archived batch 06 F, a compact two-loop route mark with
  two station nodes and a rightward movement cue
- iOS app icon appearances: default, dark, and grayscale tinted
- branded in-app feature symbols; keep SF Symbols for standard controls
- four onboarding assets: welcome, live map, schedules/favourites, location
- landing hero and supporting feature artwork based on the same route language
- onboarding welcome mark (replace `AppMark` with the approved real asset)
- App Store screenshots: 6.9" portrait (1290×2796), 1–10 per locale, RO-UI set
  for the RO locale + EN set; real app in use, first 3 are the search-visible
  ones (specs in `review/app-store-release-checklist.md` Phase 4)
- landing page / App Store variants once the icon lands

## Refs

- ties to: `ios-onboarding.md` (shipped with placeholder), `app-store-release-checklist.md`
