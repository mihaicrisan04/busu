# A2 — Soft stack

Heavy weight, more open counters, and a gently offset second row.

Uses actual SF Pro Rounded Heavy rather than thinning the Black outlines. Four separately saved letters allow independent material control; the rows shift by only 12 px each.

Parent: [round 1 / 05-busu-block](../../round-1/05-busu-block/NOTES.md).

## Composer layers

Solid canvas fill: default `#6D44B8`; dark `#131316`; mono/tinted `#242424`. Set the background in Icon Composer; no background SVG is needed. Import only the numbered foreground SVGs in ascending order, all at their original 1024 × 1024 position and scale. Each SVG is one proposed group; 4 foreground group(s).

| Group (back → front) | File | Content | Default | Dark | Mono/tinted |
|---|---|---|---|---|---|
| 1 | `foreground-1.svg` | letter-1-b | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |
| 2 | `foreground-2.svg` | letter-2-u | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |
| 3 | `foreground-3.svg` | letter-3-s | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |
| 4 | `foreground-4.svg` | letter-4-u | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |

All foreground files contain outlined, flat, solid vector paths on transparency. Apertures are real cutouts. No source mask, stroke, baked lighting, gradients, shadow, raster art, or live fonts. Meaning does not depend on color. The table gives the exact appearance fills, including the reverse-field treatment in A3.

## Review

- Refinement effort: **low**. Design risk: Softer at large sizes; thinner strokes need the 32 px check.
- `preview-default-1024.png`, `preview-dark-1024.png`, and `preview-tinted-1024.png` are flat square composites, not native Liquid Glass renders.
- Every appearance also has **180 / 120 / 60 / 32 px** exports. `size-strip.png` combines all three at actual pixel sizes; CSS masking on the HTML page is only a review approximation of the system shape.
- Mono/tinted is a deliberately grayscale source study; the system chooses the final tint. Clear appearances and final glass settings need native Composer review after shortlisting.
- Start with an opaque silhouette; try Composer glass on the broad primary group, keep small detail/specular restrained, and use neutral shadow only if needed. The final material treatment is intentionally open for feedback.
