# Busu brand kit

> **Status:** bu / su app icon integrated; historical F supporting pack retained · **Updated:** 2026-10-22

The current app icon is the selected **bu / su** wordmark. Its [production/dev documents and integration notes](icon-exploration-2026-10/final/NATIVE-INTEGRATION.md) cover iOS, [Android](icon-exploration-2026-10/final/android/README.md), and the deployed [website](https://busu-cluj.app), including the teal dev appearance. The palette and platform rules are recorded in the canonical [design contract](../../docs/design.md).

The following F assets are the historical supporting kit; they are retained for comparison and any later supporting-artwork rollout. The original F route mark has: two rounded
loops, a left interchange station, a lower station, and a small rightward
movement notch. The pack stays inside Busu's canonical purple palette and uses
flat, calm, rounded geometry.

## App icons

![F app icon themes](app-icons/contact-sheet.png)

Scale check at 160 px, 60 px, and 32 px:

![F app icon size test](app-icons/size-test.png)

Contact-sheet order, left-to-right and top-to-bottom:

1. `ios-default.png` — proposed default appearance
2. `ios-dark.png` — proposed dark appearance
3. `ios-tinted.png` — required grayscale source for iOS tinting
4. `ios-inverted-light.png` — optional warm light alternate
5. `ios-trolleybus.png` — optional mid-purple alternate
6. `ios-bus-soft.png` — optional pale-lavender alternate

`app-icons/Assets.xcassets/AppIcon.appiconset/` packages the required default,
dark, and tinted 1024 × 1024 sources in an Xcode asset-catalog structure. The
alternate theme PNGs stay alongside it for review and future alternate-icon
work.

## Branded in-app glyphs

Eight monochrome SVGs live in `in-app-icons/`. They inherit semantic platform
tints and are intended for branded feature cards, onboarding, empty states, and
marketing. Standard controls should continue using SF Symbols.

## Onboarding

![F onboarding family](onboarding/contact-sheet.png)

The top row is light theme and the bottom row is dark theme. Both rows follow
the app's four real pages: welcome, live vehicles, schedules/favourites, and
nearby location. Each deliverable is 1024 × 1024 with no generated text.

## Landing

![F landing family](landing/contact-sheet.png)

- `landing-hero-light.png` and `landing-hero-dark.png` — 1600 × 900
- `landing-feature-live.png` — 1024 × 1024
- `landing-feature-schedules.png` — 1024 × 1024
- `landing-feature-nearby.png` — 1024 × 1024
- `landing-social.png` — 1200 × 630

The wide heroes reserve visual breathing room for real localized HTML. The
social artwork intentionally contains no baked-in copy.

## Source and archive policy

- `reference/f-selected.png` is the historical F direction; the current selected
  outlined master is in `icon-exploration-2026-10/final/busu-block/`.
- `sources/` preserves the original generated exports.
- normalized, review-ready files live in their usage folders.
- prior batches are preserved at `../archive/2026-08-02-logo-exploration/`.

## Remaining supporting-artwork work

The selected app identity is integrated across iOS, Android and the live
landing page. The historical F feature illustrations above remain available
for a separately scoped supporting-artwork rollout. App Store screenshots and
release review remain tracked in `.claude/plans/active/app-assets.md`.
