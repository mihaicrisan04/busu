# Shared design system — cross-platform design.md + mirrored tokens

> **Status:** in-review · **Updated:** 2026-07-12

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
