# iOS onboarding

> **Status:** done — v1 merged to develop 2026-07-22 · **Updated:** 2026-07-22

## v1.1 polish (2026-07-22, after simulator test)

- welcome mark: stock `bus.fill` replaced with code-drawn `AppMark` (friendly
  front-facing bus on the trolleybus→tram gradient) — still a placeholder, real
  asset tracked in `app-assets.md`
- page 2 pins now mirror the real map chips (`MapVehicleChip` = scaled
  `VehicleAnnotationView` detailed style; "101" shown selected)
- location beacon inner circle is Liquid Glass on iOS 26 (flat purple fallback)
- CTA gained a heavy `arrow.right`
- exit transition: tried blur+scale and fullScreenCover-style slide (glitchy
  with the map zooming underneath) — settled on a plain 0.35s fade, driven by
  `.animation(value: onboarded)` on the container (withAnimation around the
  `@AppStorage` write didn't animate); Settings replay fades in the same way

## Goal

First-run onboarding (Kavsoft-style, animated) that introduces the app, primes +
requests permissions, and offers optional sign-in.

## v1 — built 2026-07-11

Scope decisions (user said "go with your recommendations"):

- **4 pages** (user upgraded from 3 on 2026-07-11, "bolder + location like
  Kavsoft"): identity (app mark + name + promise), live map (floating vehicle
  pins in the three mode purples), schedules + favourites (mini departure
  card), and a **location primer** — pulsing beacon visual, value copy, CTA
  fires the real when-in-use prompt (`LocationPrompter`, a `CLLocationManager`
  wrapper that only auto-finishes after an explicit request resolves — granted
  *or* denied both finish onboarding), with a "Maybe later" secondary. On
  replay with permission already determined the CTA reads "Get started". The
  `NSLocationWhenInUseUsageDescription` string already existed in `project.yml`.
  **No** notification primer and **no** sign-in step — those features don't
  exist yet; they slot in as pages when their plans land.
- **Bolder pass** (same date): heavy `.largeTitle` page titles, 44pt name,
  118pt app mark, bigger pins/rows, gradient CTA (trolleybus→tram hexes) with
  purple glow, bolder dots.
- **Motion language** (Emil Kowalski-style, minimal + intentional): staggered
  reveals — fade + 16pt rise + slight blur on one spring (`.spring(duration:
  0.6, bounce: 0.18)`), delays stepped ~0.1s; interactions stay `.snappy`
  (DS.Motion). Reduce Motion: reveals collapse to pure fade. **User feedback
  2026-07-11: no looping animations** — pin drift + beacon sonar pulse were
  built and removed; the beacon uses static halo circles instead. Also: **no
  gradients / lit edges / glows on buttons** (flat palette fill), and all
  accents go through `Color.forRouteType(0)`, not system `.purple` or hexes.
- **Persistence**: `@AppStorage("onboarded")` in `BusuApp` — per-device is right
  for onboarding; migrate to backend prefs only if ever needed.
- **Presentation**: not a sheet — an opaque overlay in `BusuApp`'s `ZStack`
  above `AppTabView` (`zIndex(1)`), so the app loads underneath during
  onboarding; "Get started" cross-fades it away with a slight 1.04 scale
  (`.smooth(duration: 0.5)`).
- **Design system**: rounded-heavy type, purple identity (app mark gradient =
  trolleybus→tram hexes), `DS.Space`/`DS.Radii` tokens, `litCard` edges,
  `cardInterior` surface, `LineNumber` reused for the departure rows,
  `.sensoryFeedback(.selection)` on page change / `.impact` on finish.
- Skip button (top-right, fades out on the last page) → same finish path.

Files: `apps/ios/Sources/Views/OnboardingView.swift` (new, self-contained),
`apps/ios/Sources/BusuApp.swift` (flag + overlay).

## Left for later

- ~~Location primer page~~ done (2026-07-11). The *map-side* location work —
  blue dot, recenter button, denied-state recovery — is still
  `ios-user-location.md`; onboarding only asks the question.
- Notification primer (arrival alerts / announcements) → optional.
- Optional account step → defer to `clerk-auth.md`; allow skip / anonymous.
- Decide: re-show after major updates / new tabs (e.g., Announcements launch)?
- Maybe a "replay intro" row in Settings once there's a reason.

## Testing

- Fresh install (or delete app / `defaults delete` the `onboarded` key) →
  onboarding shows; swipe + Continue both page; haptics fire; Skip and Get
  started both land in the app with the cross-fade.
- Both themes; Reduce Motion on (fade-only reveals, no pin drift); Dynamic Type
  sanity pass.
- Relaunch after finishing → straight to the app.

## Refs

- Kavsoft onboarding tutorials (user reference); animation taste: Emil Kowalski.
- ties to: `ios-user-location.md`, `clerk-auth.md`, `backend-user-preferences.md`,
  `ios-tab-navigation.md`.
