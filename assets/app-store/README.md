# App Store screenshots

Captured 2026-08-14, after the `ec0c774` UI change. TestFlight doesn't need them;
the App Store submission does.

## What to upload

Upload `01`–`08` in numeric order, per locale. **First three are the ones that
show in search results**, so the order matters.

| Locale | Directory | App Store Connect localization |
|---|---|---|
| Romanian | `ro/` | Romanian (primary) |
| English | `en/` | English (U.S.) |

**Do not upload `contact-sheet.png`.** It is a review aid for looking at the set
at a glance, not a store asset, and it is not a valid screenshot size.

Only the 6.9" display slot is required, which is what these are. Staying
iPhone-only (`TARGETED_DEVICE_FAMILY: 1`) means no iPad screenshots are needed.

## Spec they meet

- 1320×2868 portrait — the valid 6.9" size, alongside 1290×2796
- sRGB, no alpha channel
- real app in use, 09:41 status bar, no splash or login frames

## Outstanding

**The whole set predates the Sep–Oct UI work** (Flighty-style sheet header, purple
selected tab, faded top edges, grayed-out opposite-direction buses), so recapture
all 16 before submitting. Apple doesn't reject slightly stale screenshots, but these
no longer show the app people will install.

`en/03-full-timetable.png` is **853×1844 and will be rejected.** It was captured
separately from the other seven. The Romanian counterpart `ro/03-orar-complet.png`
is correct, so the scene to reproduce is: line 25 toward Snagov Nord, ticket
tiles and direction card visible, full weekday timetable, floating menu open
(Next bus / Direction / Map).

There is no capture pipeline in the repo. Reproducing the styling by hand needs a
1320×2868 simulator with the status bar overridden to 09:41, full signal bars and
a charging battery:

```bash
xcrun simctl status_bar booted override --time 09:41 --cellularBars 4 \
  --batteryState charging --batteryLevel 100
```

## Changing them after release

Screenshots are not locked in at launch. Two routes:

- **Product Page Optimization** pushes new screenshots to a live product page
  without a new binary. Substantial changes can still trigger a review.
- **With any new version**, screenshots are part of that version's metadata. A
  metadata-only submission still goes through review.

So treat these as v1 assets, not permanent ones. Recapture whenever the UI moves.
