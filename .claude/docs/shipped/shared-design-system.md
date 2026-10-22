# Shared design system — cross-platform design.md + mirrored tokens

> **Status:** ready · **Updated:** 2026-07-22

## Research findings (2026-07-22, code audit)

- **Landing is still the untouched scaffold** — `app/globals.css` is one line
  (`@import "tailwindcss";`), no `@theme` vars, no dark mode, no `public/` dir.
  Step 2 (Tailwind mirror) is greenfield, not a merge. (Git-ignored `dist/` +
  `.astro/` leftovers from an abandoned Astro experiment contain purple CSS —
  ignore them.) Repo-root `docs/` doesn't exist yet either.
- **Canonical values to pin** (from code, the source of truth):
  - purples (light/dark): tram `4B2E83`/`A78BEA`, trolleybus `6D44B8`/`BCA6F0`,
    bus `9173D6`/`D0C2F7` (`TransitPalette.swift`)
  - `DS.Space` 4/8/12/14/16/24 · `DS.Radii` 8/14/17/21 · motion `.snappy`
  - card geometry: interior pad 14 / radius 17, frame inset 4 / radius 21
    (marked not-finalised in `Card.swift`); `cardInterior` is the *system*
    `.secondarySystemGroupedBackground`, not a fixed hex — doc accordingly
- **Doc split buckets**: agnostic → principles, purple table, type voice +
  monospaced digits, spacing/radii/motion, flatness + no-loop + numericText
  rules, dark-badge contrast caveat. iOS-only → nav-bar font config, `litCard`
  values (dark 0.18/0.04, light 0.5/0.08), surfaces/system greys, haptics
  idiom, component catalog, `DS.*`/`forRouteType` names.
- **Pointers to update**: `CLAUDE.md:38` + `AGENTS.md:38` (mirrored line) and
  `.claude/rules/ios-ui.md:9`. Keep `.claude/docs/design-system.md` as a
  redirect stub — several plan/shipped docs reference the old path.
- Goes hand in hand with `app-assets.md` (icon/mark colors come from the
  canonical palette).

## Goal

One canonical, platform-agnostic design contract (Vercel `design.md`-style —
https://vercel.com/design.md) that keeps UI consistent across the iOS app, the
landing page, and a future Android app — without building token machinery
before there's a third consumer. Agreed in conversation 2026-07-12.

## Context

- `.claude/docs/design-system.md` is already the markdown-contract idea, but
  iOS-flavored and buried in `.claude/` — web has no stake in it.
- Tokens live in code: `apps/ios/Sources/Extensions/DesignSystem.swift`
  (`DS.Space`/`DS.Radii`/`DS.Motion`), `TransitPalette.swift` (theme-aware mode
  purples), `Card.swift` (surfaces).
- `apps/landing` is Next.js 16 + Tailwind 4 (CSS-variable `@theme`), still a
  placeholder — `landing-page.md` will consume this.
- Locked design rules to carry over: purple identity (mode purples, light/dark
  sets), rounded-bold type voice, spacing `4/8/12/14/16/24`, radii
  `8/14/17/21`, `.snappy` motion, numbers roll via `numericText`, no looping
  decorative animation, flat buttons (no gradients/lit edges/glows on
  controls), no colored glow shadows.

## Approach

Two layers; code stays the per-platform source of truth, the doc is the
contract. **No token pipeline yet** (rejected for now: `packages/design-tokens`
+ Style Dictionary — overkill for two consumers; revisit at the third consumer
or when landing becomes a real product surface; migration stays mechanical if
the doc + Swift tokens stay clean).

Don't over-unify: the doc pins *brand* (color, type voice, spacing rhythm,
motion values); each platform keeps native components/navigation ("native &
minimal, Apple APIs first" stays the iOS principle).

## Steps

1. **Split `design-system.md`** into:
   - `docs/design.md` (repo root, canonical): principles, palette hexes (both
     themes, per mode), typography voice, spacing/radius/motion scales, the
     motion & flatness rules, do/don't. Platform-agnostic wording.
   - iOS-specific remainder (SwiftUI idioms: `litCard`, nav-bar rounded font
     config, `sensoryFeedback` idiom, component catalog) — either a section at
     the bottom or `.claude/docs/design-ios.md`; `.claude/docs/design-system.md`
     becomes a pointer (agents keep finding it).
2. **Tailwind mirror**: `apps/landing` `@theme` CSS variables for the purples
   (light + dark), spacing scale, radii (~20 lines, hand-mirrored). Comment
   links back to `docs/design.md`.
3. **Serve it**: copy/symlink `docs/design.md` into `apps/landing/public/` so
   it ships at `busucluj.app/design.md` (zero-cost Vercel-ism; do it when the
   landing page plan lands if the public dir doesn't exist yet).
4. **Update pointers**: CLAUDE.md / AGENTS.md reference `docs/design.md` as
   read-before-UI for *any* app, not just iOS.

## Edge cases / open questions

- Dark-theme badge contrast caveat (white text on light purples) — carry the
  caveat into the canonical doc; resolve separately.
- Web dark mode: landing must consume the *dark* purple set via
  `prefers-color-scheme`, mirroring `UIColor.forRouteType`'s trait switch.
- Keep `docs/design.md` and Swift/CSS values honest — drift check is manual
  (read one file); acceptable at two consumers.

## Testing

- Landing renders a swatch/sample using the variables in both color schemes;
  values eyeball-match the iOS sim side by side.
- Grep: no remaining references to the old doc path outside pointers.

## Refs

- https://vercel.com/design.md · `.claude/docs/design-system.md` ·
  `landing-page.md` · `.claude/docs/stack-decisions.md`
