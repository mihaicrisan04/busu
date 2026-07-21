---
paths:
  - "apps/ios/Sources/Views/**"
  - "apps/ios/Sources/DesignSystem/**"
---

# iOS UI work

- Read `.claude/docs/design-system.md` before building or changing any UI — palette/type/spacing tokens and the component catalog live there; never hardcode colors or fonts that have a token.
- Design language north star is the Transit app (transitapp.com). Rounded system font everywhere, including bold.
- Flat buttons only: no gradients, lit edges, or glows — CTAs are solid flat fills.
- No `repeatForever` decorative animations; entrance reveals are fine.
- Live numbers roll via `contentTransition(.numericText())`; no colored glow shadows anywhere.
- Map vehicle markers must glide to new positions on every data tick, not only on pan/zoom.
