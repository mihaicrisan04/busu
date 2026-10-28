---
name: busu-design
description: Entry point for any Busu Cluj design work. Loads the brand contract and routes to the right surface: the iOS or Android app, the landing page, App Store art, or social media posts (Instagram, TikTok, Threads, Facebook, X). Use before designing, restyling or reviewing anything visual in this repo, or when unsure which design skill applies.
---

# Busu design

`docs/design.md` is the brand contract for every surface. Read it first: purple is the identity, SF Pro Rounded is the voice (bold included), surfaces are flat and calm, with no gradients on controls, no glows and no looping motion.

## Route by surface

| Surface | Read next |
|---|---|
| iOS app | `.claude/docs/design-ios.md`, skills `swiftui-expert-skill`, `mobile-ios-design` |
| Android app | `docs/design.md` + `apps/android` theme; mirror the iOS behaviour, use native Material idioms |
| Landing (busu-cluj.app) | `apps/landing/src/styles/global.css` `@theme` tokens |
| App Store / Play art | `assets/app-store/README.md`, manifest `apps/composer/src/store/slides.ts` |
| Social posts, carousels, stories | `busu-social-content` (what to say), then `busu-social-design` (how it looks and ships) |

## Rules for every surface

- Go through the tokens (`DS.*` in Swift, `@theme` vars on the web, the landing tokens in the composer). Never hardcode a value that has a token.
- One accent: trolleybus purple `#6D44B8` (light). Mode purples encode tram `#4B2E83`, trolleybus `#6D44B8`, bus `#9173D6`.
- Copy ships in RO and EN. Romanian voice is in memory `romanian-copy-voice`: the maker speaks in the singular, "reminder" never "memento", no em dashes.
- Exploring a new look is fine in Paper (file "Busu Cluj"). Anything repeatable ends up in code.
