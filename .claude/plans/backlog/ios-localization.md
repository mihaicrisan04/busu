# Multi-language support (Romanian + English)

> **Status:** needs-shaping (stub — research pending) · **Updated:** 2026-07-31

## Goal

Localise the app for v1 — Romanian is the primary audience (Cluj), English the
fallback. Important for release; must be set up so ongoing string work is *not*
a hassle.

## Research to do before shaping

- **String Catalogs (`.xcstrings`)** — Apple's modern system (Xcode 15+):
  auto-extracts `Text("...")`/`String(localized:)` at build time, one editable
  catalog file, plural/device variants built in. Almost certainly the answer —
  verify it plays well with **XcodeGen** (catalog must be listed in
  `project.yml` sources; check codegen of type-safe keys).
- Whether we want type-safe key generation (SwiftGen? or Xcode's automatic
  extraction is enough — likely the latter, fewer tools).
- Interpolation/pluralisation cases we already have ("in 5 min", "No line “X”",
  countdowns with `contentTransition(.numericText())`).
- What's NOT localisable via catalog: notification copy (Friday plan), App
  Store metadata, landing page (Astro already has ro/en locale in waitlist —
  check how the site handles it).
- Locale-aware formatting we get free (dates/times) vs strings we hardcode.
- AI-assisted translation flow: en → ro pass reviewed by Mihai (native).

## Rough shape (to validate)

1. Adopt a String Catalog, wire into project.yml, let Xcode extract existing
   literals.
2. Sweep views for non-`Text` strings (accessibility labels, notification
   copy, `ContentUnavailableView` args) → `String(localized:)`.
3. Romanian translation pass; Mihai reviews.
4. Set development language + `CFBundleLocalizations`; test via scheme
   language override / device in Romanian.

## Notes

- Do this BEFORE the app grows more screens — retrofitting is the hassle.
- Friday notification plan (review/) should land its copy through the same
  catalog.
