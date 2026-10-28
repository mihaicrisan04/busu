# Components (1080×1440 feed frame)

Implemented in `apps/composer/src/social/layouts.ts`; this file documents the values. Tokens come from the landing `@theme` (`--color-trolleybus`, `--color-tram`, `--color-ink`, …).

## Grid
- Margins 88 px. Top padding 150 px (CTA 170). Body column ≤ 760 px.
- Footer: 56 px from the bottom; `@busucluj` 24 px/600 in `--soft`; a 34 px arrow. It must clear the phone (620 px wide, centered, so x 230–850).
- Cover: no footer; a "swipe →" pill bottom-right (accent fill, white 32/700, 64 px from the bottom). Hidden in the TikTok frame.

## Type (SF Pro Rounded)
| Role | Size / weight | Leading | Tracking |
|---|---|---|---|
| Hook (cover) | 112 / 800 | 1.02 | -0.04em |
| Title | 76 / 800 | 1.04 | -0.035em |
| Kicker "01 · …" | 30 / 700, accent | — | +0.01em |
| Body | 34 / 500, `--body` | 1.3 | 0 |
| Setup lines | 40 / 500, `--fg` | 1.3 | 0 |
| Number | 300 / 800, accent (unit 110) | 0.9 | -0.05em |
| CTA keyword | 120 / 800, accent | 1 | -0.04em |

## Tones
| Tone | bg | fg | body | accent |
|---|---|---|---|---|
| light | `#FFFFFF` | ink `#131316` | `#3D3848` | trolleybus `#6D44B8` |
| brand | trolleybus `#6D44B8` | white | white | bus-dark `#D0C2F7` |
| dark | ink `#131316` | white | `#D6D3DE` | trolleybus-dark `#BCA6F0` |

## Visuals
- **phone**: 620 px wide, centered, 64 px under the title, bleeding off the bottom; real screens from `assets/app-store/raw/`.
- **glyph**: 300 px, tinted with the accent, centered in the remaining space.
- **icon**: the bu/su icon, 260 px, radius 58.
- **image**: a cutout, ≤ 560×520, no background or shadow.
