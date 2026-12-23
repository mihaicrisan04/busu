---
name: busu-design
description: Route Busu design and visual reviews to the brand contract and relevant surface guides.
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

Use the platform design tokens. Keep RO and EN aligned with `docs/copy.md`. Avoid unrequested labels, helper text, icons or separators. For new screens and restyles, show options in chat before building unless Mihai already chose a direction. Explore in Paper and keep repeatable output in code.
