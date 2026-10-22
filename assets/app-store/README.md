# App Store screenshots

Composed from code by `apps/store-shots`: each image is a raw app screen in a
flat device frame with a headline, rendered at the 6.9" spec. TestFlight
doesn't need them; the App Store submission does.

## Layout

| Path | What |
|---|---|
| `raw/<locale>/<appearance>/NN-slug.png` | raw simulator captures, the composer's input |
| `ro/`, `en/` | composed store images, the composer's output (overwritten on every render) |
| `<locale>/contact-sheet.png` | review aid, **never upload** |

## Workflow

1. Edit `apps/store-shots/src/slides.ts`. Array order is upload order. Each
   slide has a slug, a screen per locale (paths under this folder), a
   `{ ro, en }` headline, an optional subline, a layout (`phone-low`,
   `phone-high`, `two-phones`) and a background token (`mist`, `paper`,
   `lilac`, `trolleybus`, `tram`, all from the landing's brand tokens).
2. Iterate on copy with `mise run store:preview` (http://localhost:4329 shows
   every slide in both locales; reload after saving).
3. `mise run store:render` writes `ro/NN-slug.png` and `en/NN-slug.png`,
   deletes stale PNGs from those folders, and writes both contact sheets. It
   fails if the rounded font or a screen is missing, and warns about screens
   narrower than 1320px.
4. Look at `ro/contact-sheet.png` and `en/contact-sheet.png`.
5. Upload `01`–`08` in numeric order per locale. **The first three show in
   search results**, so the order matters.

| Locale | Directory | App Store Connect localization |
|---|---|---|
| Romanian | `ro/` | Romanian (primary) |
| English | `en/` | English (U.S.) |

Only the 6.9" display slot is required, which is what these are. Staying
iPhone-only (`TARGETED_DEVICE_FAMILY: 1`) means no iPad screenshots are needed.

Rendering uses Playwright's WebKit with the system SF Pro Rounded
(`/System/Library/Fonts/SFNSRounded.ttf`), so it runs on macOS only.
Playwright's WebKit doesn't resolve `ui-rounded` on its own.

## Spec they meet

- 1320×2868 portrait, the valid 6.9" size alongside 1290×2796
- sRGB PNG, no alpha channel (flattened after capture)
- the real app in use, 09:41 status bar, no splash or login frames

## Copy rules

Romanian first, casual, in the maker's voice (singular "eu", "reminder" never
"memento"). English matches the tone. Headlines 2–5 words. Never agency names
or trademarks, prices, "beta/test/demo", other platforms, or "best/#1" claims.

## Capturing raw screens

Captures go in `raw/<locale>/light/`, 1320×2868, from an iPhone 6.9"
simulator with the status bar overridden:

```bash
xcrun simctl status_bar booted override --time 09:41 --cellularBars 4 \
  --batteryState charging --batteryLevel 100
```

Set `drawIsland` in `slides.ts` to `true` if the captures don't include the
Dynamic Island.

## Outstanding

The raw screens are placeholders copied from the 2026-08-14 set, which
predates the Sep–Oct UI work (Flighty-style sheet header, purple selected tab,
faded top edges, grayed-out opposite-direction buses). Recapture before
submitting, then repoint `slides.ts` if the names change.

- `raw/en/light/03-full-timetable.png` is 853×1844, so `en/03` is upscaled
  and soft. Scene to reproduce: line 25 toward Snagov Nord, ticket tiles and
  direction card visible, full weekday timetable, floating menu open
  (Next bus / Direction / Map).
- No screen shows the Vinerea Verde reminder yet; `08-vinerea-verde` uses
  the full-route map as a stand-in.
- `07-favourites` reuses the stops screen as its back phone.

## Changing them after release

Screenshots are not locked in at launch. Two routes:

- **Product Page Optimization** pushes new screenshots to a live product page
  without a new binary. Substantial changes can still trigger a review.
- **With any new version**, screenshots are part of that version's metadata. A
  metadata-only submission still goes through review.

So treat these as v1 assets, not permanent ones. Re-render whenever the UI moves.
