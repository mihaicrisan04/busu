# 09 — Three together

A tiny top-down fleet: three modes sharing one map.

Three solid capsule vehicles replace the archive’s abstract three-arm network. The center vehicle is longer, like a tram, while flanking vehicles fan out.

## Composer layers

Solid canvas fill: default `#6D44B8`; dark `#131316`; mono/tinted `#242424`. Set the background in Icon Composer; no background SVG is needed. Import only the numbered foreground SVGs in ascending order, all at their original 1024 × 1024 position and scale. Each SVG is one proposed group; 3 foreground group(s).

| Group (back → front) | File | Content | Default | Dark | Mono/tinted |
|---|---|---|---|---|---|
| 1 | `foreground-1.svg` | left-vehicle | `#D0C2F7` | `#D0C2F7` | `#B8B8B8` |
| 2 | `foreground-2.svg` | right-vehicle | `#D0C2F7` | `#D0C2F7` | `#B8B8B8` |
| 3 | `foreground-3.svg` | center-vehicle | `#FFFFFF` | `#BCA6F0` | `#FFFFFF` |

All foreground files contain outlined, flat, solid vector paths on transparency. Apertures are real cutouts. No source mask, stroke, baked lighting, gradients, shadow, raster art, or live fonts. Meaning does not depend on color. Ink layers stay dark while the main silhouette turns lavender in dark mode; the table gives the exact fills.

## Review

- Refinement effort: **medium**. Design risk: More layers and weaker separation between the vehicles at tiny sizes.
- `preview-default-1024.png`, `preview-dark-1024.png`, and `preview-tinted-1024.png` are flat square composites, not native Liquid Glass renders.
- Every appearance also has **180 / 120 / 60 / 32 px** exports. `size-strip.png` combines all three at actual pixel sizes; CSS masking on the HTML page is only a review approximation of the system shape.
- Mono/tinted is a deliberately grayscale source study; the system chooses the final tint. Clear appearances and final glass settings need native Composer review after shortlisting.
- Start with an opaque silhouette; try Composer glass on the broad primary group, keep small detail/specular restrained, and use neutral shadow only if needed. The final material treatment is intentionally open for feedback.
