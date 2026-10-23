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

## Promo art

The same composer renders the art around the screenshots. Entries live in
`apps/store-shots/src/promo.ts` (listing subtitle, event copy and each image's
size and scene), scenes in `src/promo-template.ts`. `mise run store:render`
writes them to `promo/<kind>/[<locale>/]<slug>.png` after the slides, and
`mise run store:preview` shows them at http://localhost:4329/promos. Textless
art renders once and serves every locale. Every PNG is flattened (no alpha).

| Path | Size | What | Upload |
|---|---|---|---|
| `promo/search/<locale>/search-result.png` | 1206×2622 | App Store search on iPhone 17 Pro: icon, name, subtitle, Get, slides 01–03 | **never**, review aid |
| `promo/search/<locale>/search-result-event.png` | 1206×2622 | the same search while the event is live | **never**, review aid |
| `promo/event/vinerea-verde-card.png` | 3840×2160 | In-App Event card, textless | ASC → In-App Events, same file for RO and EN |
| `promo/event/vinerea-verde-details.png` | 2160×3840 | In-App Event details page, textless | same |
| `promo/featuring/universal-5244x2950.png` | 5244×2950 | featuring art: no copy, logo or device | only when Apple asks, placed in their PSD template |
| `promo/featuring/banner-4320x1080.png` | 4320×1080 | Apps tab / product page banner, same rules | same |
| `promo/featuring/header-3840x1646.png` | 3840×1646 | App Store Connect header image slot (also takes 5244×2950) | ASC promotional artwork → header |
| `promo/featuring/search-3840x2560.png` | 3840×2560 | App Store Connect search results image slot (also takes 5244×2950 or 1920×1280) | ASC promotional artwork → search results |
| `promo/header/<locale>/header-16x9.png` | 3840×2160 | icon, tagline and two phones, for landing, social and press | not a store asset |
| `promo/header/<locale>/header-3x1.png` | 3000×1000 | wide version of the same | not a store asset |
| `promo/play/<locale>/feature-graphic.png` | 1024×500 | Google Play feature graphic, no device frames | Play Console, at the Android launch |

### Specs they meet

- **Search results.** The search card shows the icon, name, subtitle and the
  first three screenshots. People who already have the app see a live event's
  card there instead
  ([overview of In-App Events](https://developer.apple.com/help/app-store-connect/offer-in-app-events/overview-of-in-app-events)).
  So the trio sells the app to new users, and the event card speaks to people
  who already have it.
- **In-App Event media.** The card is 16:9, between 1920×1080 and 3840×2160.
  The details page is 9:16, between 1080×1920 and 2160×3840. Both take JPG or
  PNG
  ([media specs](https://developer.apple.com/help/app-store-connect/reference/in-app-events/in-app-event-media-and-audio-specifications)).
  Apple asks you to avoid text and logos, especially the event or app name, and
  not to add borders or gradients, because it applies its own crop and gradient
  ([In-App Events](https://developer.apple.com/app-store/in-app-events/)).
  Apple publishes no safe-area numbers. Third-party guides put the card's side
  crop at about 75 px of 1920 and say the bottom ~510 px of the details page is
  blurred ([aso.dev](https://aso.dev/metadata/editor-in-app-events/)). That's
  why the focus sits in the top half. Check the result in ASC's preview before
  submitting.
- **In-App Event metadata.** Name up to 30 characters, short description up to
  50, long description up to 120. An event lasts up to 31 days and can be
  promoted up to 14 days ahead. Apple lists "repetitive activities such as daily
  tasks" as poor candidates, so present Vinerea Verde as one dated moment, not
  as a weekly loop ([In-App Events](https://developer.apple.com/app-store/in-app-events/)).
- **Featuring.** Nominations take no artwork. If Apple shortlists the app, it
  emails Admin, App Manager and Marketing users asking for assets, and they
  upload under *Promotional Artwork* in ASC. Every asset goes in Apple's
  Photoshop template, with each element as an embedded Smart Object, as a PSD or
  ZIP. The iOS sizes are Universal 5244×2950 and Apps and Games tabs / product
  page 4320×1080. The art can't include logos, copy of any kind, app icons, or
  any device, Apple's or anyone else's
  ([Getting featured](https://developer.apple.com/app-store/getting-featured/),
  [promotional artwork guidelines](https://help.apple.com/asc/appspromoart/)).
  The PNGs here are the source art for those templates.
- **Google Play feature graphic.** 1024×500, JPEG or 24-bit PNG with no alpha.
  Keep the focal point central. Leave out device imagery and branding that
  copies the icon, and avoid words like "free", "best" or "#1"
  ([Play preview assets](https://support.google.com/googleplay/android-developer/answer/9866151)).

The app icon in the mock and headers is built from the flat `AppIcon.icon`
layers, without Icon Composer lighting. The bus and tram glyphs are the
landing's (`apps/landing/public/glyph-*.png`).
