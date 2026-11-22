---
name: busu-design
description: Entry point for any Busu Cluj design work. Loads the brand contract and routes to the right surface: the iOS or Android app, the landing page, App Store art, or social media posts (Instagram, TikTok, Threads, Facebook, X). Use before designing, restyling or reviewing anything visual in this repo, or when unsure which design skill applies.
---

# Busu design

`docs/design.md` is the brand contract for every surface. Read it first: purple is the identity, rounded type is the voice (bold included), surfaces are flat and calm, with no gradients on controls, no glows and no looping motion.

## Route by surface

| Surface | Read next |
|---|---|
| iOS app | `apps/ios/AGENTS.md` (UI rules), `.claude/docs/design-ios.md` (components), `swiftui-expert-skill` for the code |
| Android app | `apps/android/AGENTS.md` (UI rules, Material mapping) |
| Landing (busu-cluj.app) | `apps/landing/AGENTS.md`, `@theme` tokens in `src/styles/global.css` |
| App Store / Play art | `apps/composer/AGENTS.md`, manifest `apps/composer/src/store/slides.ts`, notes in `assets/app-store/README.md` |
| Social posts | `busu-social-content` (what to say), then `busu-social-design` (how it looks and ships) |

## Rules for every surface

- Go through the tokens (`DS.*` in Swift, `Tokens.kt` on Android, `@theme` on the web and in the composer). Never hardcode a value that has a token.
- One accent: mid purple `#6D44B8` (light). Line purples: night lines (ending in N) deep `#4B2E83`, trams mid `#6D44B8`, buses and trolleybuses soft `#9173D6`.
- Copy ships in RO and EN, in the voice of `docs/copy.md`.
- Add nothing the request did not name: no helper text, separators, icons, labels or empty-state copy. If you think one is needed, say so and wait.
- A new screen or a restyle starts as options shown in the chat. Build after Mihai picks one.
- Exploring a new look is fine in Paper (file "Busu Cluj"). Anything repeatable ends up in code.
