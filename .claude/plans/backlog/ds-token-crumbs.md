# Design-system token migration crumbs

> **Status:** needs-shaping (mechanical, low priority) · **Updated:** 2026-07-30

Leftovers from `docs/shipped/ios-design-system.md`:

- `DialPad.swift` (0 `DS.` refs) and `SearchView.swift` (2) still hardcode
  spacing/radii — migrate to `DS.*` tokens (`Extensions/DesignSystem.swift`).
- Type-role modifiers `.dsTime` / `.dsSecondaryText` never landed;
  `monospacedDigit()` is hand-written in ~8 view files. Add them next to
  `.dsSectionTitle()` and sweep.
