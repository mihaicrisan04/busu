# Busu design

The canonical, platform-agnostic design contract for Busu Cluj — every surface
(iOS app, landing page, future Android/admin) draws from this. Values live in
code as the per-platform source of truth; this doc pins the brand so those
sources stay in agreement. Platform docs: iOS → `.claude/docs/design-ios.md`,
web → `apps/landing/src/styles/global.css`.

Served publicly at `busu-cluj.app/design.md`.

> North-star inspiration: the Transit app (transitapp.com) — bold rounded type,
> big colour-coded line badges, countdown-first departures, minimal chrome,
> content-forward.

## Principles

- **Purple is the identity** — Cluj's colour. Every transit line renders in a
  shade of purple; the shade marks night lines and trams (overriding feed colours). On
  Fridays (Vinerea Verde, free public transport) the purples turn green.
- **Rounded & friendly** — a rounded typeface is the voice, bold included.
- **Content-forward** — timetables, lines, and the map are the UI; chrome
  recedes. Native idiom on each platform; don't port one platform's chrome to
  another.
- **Flat & calm** — no gradients on controls, no glows, no looping decoration.

## Colour

### Line purples — theme-aware

Three shades, deep to soft. Night lines (CTP suffixes them with N: 5N, 25N,
54N) wear the deep shade whatever they run on, trams the mid one, and buses and
trolleybuses share the soft one. The set flips by theme so it stays readable
(darker purples on light, lighter on dark). Change hexes only in the platform
token sources, and keep all platforms in sync with this table.

| Shade | Lines | Light | Dark |
|---|---|---|---|
| Deep | Night | `#4B2E83` | `#A78BEA` |
| Mid | Tram | `#6D44B8` | `#BCA6F0` |
| Soft | Bus, trolleybus | `#9173D6` | `#D0C2F7` |

The single brand accent, where a surface needs just one purple (links, CTAs,
selected states), is the **mid purple** of the active theme.

> Contrast caveat: white text on the *dark-theme* (light) purples is
> low-contrast. Fine for accents (dots, lines, rails); avoid for text-bearing
> badges until resolved.

### Vinerea Verde greens — Fridays

All of Friday in Cluj time (00:00–23:59 Europe/Bucharest), the app wears
green: every line purple swaps for its green, the brand accent included, and an
open app flips live at midnight. Same structure and rules as the purples; each
green matches its purple's luminance, so every contrast ratio (against white,
black and the card surfaces) stays the same. The app icon, the in-app icon art
and the launch screen stay purple.

| Shade | Lines | Light | Dark |
|---|---|---|---|
| Deep | Night | `#154931` | `#33AF75` |
| Mid | Tram | `#1F6946` | `#41C889` |
| Soft | Bus, trolleybus | `#2B9664` | `#83DBB2` |

Ink on the light shades (dark text where white loses contrast): `#1B1030` in
purple, `#0B2217` in green. People can turn the Friday green off in Settings →
Appearance ("Green on Fridays", on by default, both apps). Debug builds can
force green on or off from Settings → Developer.

### Neutrals

Each platform uses its native neutral ramp (iOS system greys, web ink/paper
tokens). Screen backgrounds are soft neutrals, content sits on white/near-black
surfaces. Favourite star is system yellow.

## App identity

The app icon is the selected **bu / su** wordmark: two rows of heavy rounded,
outlined lettering, with the original proportions and 24 px row gap on a
1024 px canvas. Keep the rows as separate vector layers; do not retype them.

| Environment | Background | bu | su |
|---|---|---|---|
| Production | `#6D44B8` | `#FFFFFF` | `#D0C2F7` |
| Development | `#0E7490` | `#FFFFFF` | `#CFFAFE` |
| Production dark | `#131316` | `#BCA6F0` | `#D0C2F7` |
| Development dark (iOS) | `#083344` | `#CFFAFE` | `#A5F3FC` |

- iOS: editable `AppIcon.icon` and `AppIconDev.icon` under
  `apps/ios/Sources/Resources/AppIcons/`. Icon Composer supplies the native
  mask, Liquid Glass and appearance variants. SVG source layers have flat
  fills without baked lighting, gradients, shadows or corners.
- Android: flat adaptive foreground/background and a monochrome themed layer;
  Android supplies the mask and wallpaper tint. Keep the logo within the
  central 66 dp safe circle of the 108 dp layer. Launcher backgrounds stay
  purple/teal in light and dark; welcome imagery uses production light/dark
  with a circular clip.
- Web: use flat exports from the outlined master, without Composer lighting,
  edge highlights, borders or CSS icon shadows. Main pages use the rounded
  square; Android pages use the circular icon in hero, navigation and footer.
  Supply SVG/PNG/ICO favicons, an opaque touch icon and flat RO/EN social-card
  icon placements. Favicon URLs include content hashes to refresh cached art.
  The teal dev identity belongs to installed development apps.
- The dev display name is **Busu Dev**, without a DEV badge. Tinted/themed
  icons share the silhouette, so the label identifies the environment.

Canonical outlined sources and regeneration scripts live under
`assets/brand-kit/icon-exploration-2026-10/final/`; see `NATIVE-INTEGRATION.md`
and `busu-block/ICON-COMPOSER.md`. The older F route-mark kit is historical
supporting artwork, not the current app icon.

## Typography

- Rounded-first, and **bold rounded is encouraged** for emphasis: badges,
  numbers, headers.
- Apple devices: **SF Pro Rounded**, the system rounded face, in the iOS app
  and on the web (`ui-rounded`).
- Everywhere else: **Intern** (OFL), a rounded variable cut of Inter that sits
  very close to SF Pro Rounded. The Android app bundles it; the web self-hosts
  it (`apps/landing/public/fonts`) right after `ui-rounded` in the stack, so
  Apple devices never download it.
- Store and social art (`apps/composer`) is set in SF Pro Rounded.
- Non-rounded is an opt-out exception for dense secondary text, never a habit.
- Tabular/monospaced digits for any column of times.
- Big numbers first: countdowns and line numbers are the loudest thing on a
  surface.

## Spacing & radii

One scale everywhere; don't invent values outside it.

- **Space (pt/px):** 4, 8, 12, 14 (card padding), 16, 24.
- **Radii:** 8 (pill), 14 (badge), 17 (card), 21 (card frame), full (circular
  controls). The landing adds 40 (2.5rem, `--radius-section`) for its big
  section cards.

## Motion

- Short and snappy; animate entrances and state changes only.
- **Changing numbers roll, never blink** (numeric-text/odometer transitions).
- **No looping/decorative animation** — no pulse, drift, sonar, marquee.
- **No colored glow shadows.** Shadows are soft, neutral, and small.
- Controls are flat solid fills — no gradients, lit edges, or glows on buttons.
- Respect reduced-motion: reveals collapse to plain fades.

## Do / don't

- **Do** go through the platform token source (Swift `DS.*`/`forLine`,
  web `@theme` vars) — never hardcode a value that has a token.
- **Do** test every surface in both light and dark.
- **Don't** introduce new spacing/radius values without adding them here and
  in the platform tokens.
- **Don't** use per-route feed colours — lines map to the purple table (the
  green one on Fridays).
