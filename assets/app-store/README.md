# App Store screenshots

Composed from code by `apps/store-shots`: each image is a raw app screen in a
flat device frame with a headline, rendered at both iPhone sizes App Store
Connect asks for. TestFlight
doesn't need them; the App Store submission does.

## Layout

| Path | What |
|---|---|
| `raw/<locale>/<appearance>/NN-slug.png` | raw simulator captures, the composer's input |
| `ro/`, `en/` | composed store images at 1320×2868, Dynamic Island (large display) |
| `ro/medium/`, `en/medium/` | the same images at 1206×2622, Dynamic Island (medium display), **required** |
| `<locale>/contact-sheet.png` | review aid, **never upload** |

## Workflow

1. Edit `apps/store-shots/src/slides.ts`. Array order is upload order. Each
   slide has a slug, a screen per locale (paths under this folder), a
   `{ ro, en }` headline, an optional subline, a layout (`phone-low`,
   `phone-high`, `two-phones`) and a background token (`mist`, `paper`,
   `lilac`, `trolleybus`, `tram`, all from the landing's brand tokens).
2. Iterate on copy with `mise run store:preview` (http://localhost:4329 shows
   every slide in both locales; reload after saving).
3. `mise run store:render` writes `ro/NN-slug.png` and `en/NN-slug.png` plus
   their `medium/` copies, deletes stale PNGs from those folders, and writes both contact sheets. It
   fails if the rounded font or a screen is missing, and warns about screens
   narrower than 1320px.
4. Look at `ro/contact-sheet.png` and `en/contact-sheet.png`.
5. Upload `01`–`07` in numeric order per locale. **The first three show in
   search results**, so the order matters.

| Locale | Directory | App Store Connect localization |
|---|---|---|
| Romanian | `ro/` | Romanian (primary) |
| English | `en/` | English (U.S.) |

Since 2026 the required slot is **iPhone with Dynamic Island (medium
display)**: upload `medium/` there, or ASC rejects the files with "File
Dimensions Invalid". Upload the large set in the Dynamic Island (large display)
slot (Media Manager → View All Sizes) so Pro Max phones get full resolution.
Staying iPhone-only (`TARGETED_DEVICE_FAMILY: 1`) means no iPad screenshots are needed.

Rendering uses Playwright's WebKit with the system SF Pro Rounded
(`/System/Library/Fonts/SFNSRounded.ttf`), so it runs on macOS only.
Playwright's WebKit doesn't resolve `ui-rounded` on its own.

## Spec they meet

- 1206×2622 (medium) and 1320×2868 (large) portrait; the medium set is a
  `sips` resample of the large one, same aspect ratio within 0.1%
  ([specs](https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications/))
- sRGB PNG, no alpha channel (flattened after capture)
- the real app in use, 09:41 status bar, no splash or login frames

## Copy rules

Romanian first, casual, in the maker's voice (singular "eu", "reminder" never
"memento"). English matches the tone. Headlines 2–5 words. Never agency names
or trademarks, prices, "beta/test/demo", other platforms, or "best/#1" claims.

## Capturing raw screens

The current library (90 captures, RO + EN, light + dark, 2026-10-22, live prod
data) is indexed in `raw/INDEX.md` with hero picks and known UI glitches. To
recapture: Release build on the iPhone 17 Pro Max simulator (`ONLY_ACTIVE_ARCH=YES
ARCHS=arm64`, since ConvexMobile ships arm64 only), analytics off before the first
launch, status bar overridden, every shot via `xcrun simctl io <udid> screenshot`:

```bash
xcrun simctl spawn <udid> defaults write com.mihaicrisan.busucluj pref.shareUsageData -bool false
xcrun simctl status_bar <udid> override --time 9:41 --dataNetwork wifi --wifiMode active \
  --wifiBars 3 --cellularMode active --cellularBars 4 --batteryState charged --batteryLevel 100
xcrun simctl location <udid> set 46.7712,23.6236
xcrun simctl launch <udid> com.mihaicrisan.busucluj -AppleLanguages "(ro)" -AppleLocale ro_RO
```

`simctl` captures mostly come without the Dynamic Island, so `drawIsland` in
`slides.ts` is on and draws it over every frame. Capture during Cluj service
hours (~05:00–23:00), or the map is empty.

## Changing them after release

Screenshots are not locked in at launch. Two routes:

- **Product Page Optimization** pushes new screenshots to a live product page
  without a new binary. Substantial changes can still trigger a review.
- **With any new version**, screenshots are part of that version's metadata. A
  metadata-only submission still goes through review.

So treat these as v1 assets, not permanent ones. Re-render whenever the UI moves.
