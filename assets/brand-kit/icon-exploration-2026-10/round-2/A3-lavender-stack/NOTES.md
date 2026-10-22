# A3 — Lavender stack

The A1 shape, flipped to deep purple lettering on soft lavender.

Exact A1 geometry and layer split: this is a controlled colour comparison. Dark mode uses a tram-purple field with pale lettering. Mono keeps the reverse-field polarity.

Parent: [round 1 / 05-busu-block](../../round-1/05-busu-block/NOTES.md).

## Composer layers

Solid canvas fill: default `#D0C2F7`; dark `#4B2E83`; mono/tinted `#E0E0E0`. Set the background in Icon Composer; no background SVG is needed. Import only the numbered foreground SVGs in ascending order, all at their original 1024 × 1024 position and scale. Each SVG is one proposed group; 2 foreground group(s).

| Group (back → front) | File | Content | Default | Dark | Mono/tinted |
|---|---|---|---|---|---|
| 1 | `foreground-1.svg` | bu | `#4B2E83` | `#D0C2F7` | `#303030` |
| 2 | `foreground-2.svg` | su | `#4B2E83` | `#D0C2F7` | `#303030` |

All foreground files contain outlined, flat, solid vector paths on transparency. Apertures are real cutouts. No source mask, stroke, baked lighting, gradients, shadow, raster art, or live fonts. Meaning does not depend on color. The table gives the exact appearance fills, including the reverse-field treatment in A3.

## Review

- Refinement effort: **low**. Design risk: A lighter home-screen presence; the default departs from the accent-purple field.
- `preview-default-1024.png`, `preview-dark-1024.png`, and `preview-tinted-1024.png` are flat square composites, not native Liquid Glass renders.
- Every appearance also has **180 / 120 / 60 / 32 px** exports. `size-strip.png` combines all three at actual pixel sizes; CSS masking on the HTML page is only a review approximation of the system shape.
- Mono/tinted is a deliberately grayscale source study; the system chooses the final tint. Clear appearances and final glass settings need native Composer review after shortlisting.
- Start with an opaque silhouette; try Composer glass on the broad primary group, keep small detail/specular restrained, and use neutral shadow only if needed. The final material treatment is intentionally open for feedback.
